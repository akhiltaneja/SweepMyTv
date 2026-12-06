"""Build a region-wide, self-contained portrait pack from the accepted library."""
import argparse
from concurrent.futures import ThreadPoolExecutor
import hashlib
import io
import json
from pathlib import Path
import re
import sqlite3
import sys
import urllib.request
from urllib.parse import urlsplit
import zipfile
from PIL import Image, ImageOps

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent / 'admin'))
from catalog_admin import PROVIDERS, TITLE_PATHS


def provider_id(row):
    link = urlsplit(row.get('link', ''))
    service = row['provider']
    if (link.scheme != 'https' or link.hostname not in PROVIDERS[service]
            or not re.fullmatch(TITLE_PATHS[service], link.path)):
        return ''
    last = link.path.rstrip('/').rsplit('/', 1)[-1]
    return last.split('-')[-1] if service == 'sony-liv' else last


def thumbnail(url, banner=False):
    req = urllib.request.Request(url, headers={'User-Agent': 'SweepTV-Catalog/1'})
    with urllib.request.urlopen(req, timeout=6) as response:
        raw = response.read(4 * 1024 * 1024 + 1)
    if len(raw) > 4 * 1024 * 1024:
        return None
    with Image.open(io.BytesIO(raw)) as img:
        if img.width * img.height > 20000000:
            return None
        img = ImageOps.exif_transpose(img)
        if img.width < 100 or (img.width < img.height * 1.2 if banner else img.width > img.height * .85):
            return None
        img.thumbnail((384, 216) if banner else (200, 300))
        out = io.BytesIO()
        img.convert('RGB').save(out, format='JPEG', quality=77)
        return out.getvalue(), img.size


def build(db, dest, *, include_chart=True):
    with sqlite3.connect(db.resolve().as_uri()+'?mode=ro', uri=True) as conn:
        rows = json.loads(conn.execute("select payload from libraries where region='IN'").fetchone()[0])['titles']
    records, urls = {}, {}
    for r in rows:
        key = (r['provider'], r['id'])
        record = records.setdefault(key, dict(provider=r['provider'], id=r['id'], kind=r['kind'],
                                             title=r['title'], year=r.get('year',''), providerIds=[]))
        pid = provider_id(r)
        if not re.fullmatch(r'tt\d+', r['id']) or not pid or not r.get('_metadata_tmdb_id') or r.get('_metadata_issue'):
            continue
        if r['kind'] == 'tv' and type(r.get('_portrait_final_season')) is int and r['_portrait_final_season'] > 0:
            record['finalSeason'] = r['_portrait_final_season']
        if pid not in record['providerIds']:
            record['providerIds'].append(pid)
        for role, field, chart in (('poster','poster','_stream_poster'),('banner','background','_stream_banner')):
            pool = urls.setdefault((r['id'], role), [])
            size = 'w500' if role == 'banner' else 'w342'
            path = r.get(chart, '')
            if re.fullmatch(r'/[A-Za-z0-9_-]+[.]jpg', path):
                pool.append((0, 'https://image.tmdb.org/t/p/'+size+path))
            url = r.get(field, '')
            if re.fullmatch(r'https://image[.]tmdb[.]org/t/p/(?:w[0-9]+|original)/[A-Za-z0-9_-]+[.]jpg', url):
                pool.append((1, re.sub(r'/p/[^/]+/', '/p/'+size+'/', url)))
    for r in json.loads((HERE/'supplements.json').read_text()):
        assert provider_id(dict(r,link=r['source'])) == r['providerId']
        key = r['provider'], r['id']
        record = records.setdefault(key, {k:r[k] for k in ('provider','id','kind','title','year')})
        record.setdefault('providerIds', [])
        if r['providerId'] not in record['providerIds']:
            record['providerIds'].append(r['providerId'])
        candidates = urls.setdefault((r['id'], 'poster'), [])
        if r.get('posterPath'):
            if not re.fullmatch(r'/[A-Za-z0-9_-]+[.]jpg', r['posterPath']):
                raise ValueError('Invalid canonical poster path')
            candidates.append((-1, 'https://image.tmdb.org/t/p/w342' + r['posterPath']))
    def fetch(key):
        identity, role = key
        candidates = sorted(urls[key], key=lambda item: item[0])
        if role == 'poster':
            candidates.append((2, 'https://images.metahub.space/poster/small/'+identity+'/img'))
        for url in dict.fromkeys(url for _, url in candidates):
            try:
                value = thumbnail(url, banner=role == 'banner')
                if value:
                    return key, value
            except (OSError, ValueError, Image.DecompressionBombError):
                pass
        return key, None
    dest.parent.mkdir(parents=True, exist_ok=True)
    temp = dest.with_suffix('.tmp')
    with zipfile.ZipFile(temp, 'w') as archive, ThreadPoolExecutor(max_workers=12) as workers:
        assets = {}
        seen = set()
        for identity, result in workers.map(fetch, urls):
            if result:
                blob, (w,h) = result
                digest = hashlib.sha256(blob).hexdigest()
                if digest not in seen:
                    archive.writestr(digest+'.jpg',blob)
                    seen.add(digest)
                assets[identity] = dict(sha256=digest,width=w,height=h)
        for role in ('poster', 'banner'):
            expected = sum(1 for (identity, kind), candidates in urls.items() if kind == role and (kind == 'poster' or candidates))
            actual = sum(1 for _, kind in assets if kind == role)
            if expected and actual < max(1, expected//2):
                raise ValueError('Insufficient verified '+role+' images to publish')
        for record in records.values():
            if not record['providerIds']:
                continue
            portrait = assets.get((record['id'], 'poster'))
            banner = assets.get((record['id'], 'banner'))
            if portrait:
                record.update(portrait)
            if banner:
                record['banner'] = banner
        if include_chart:
            sys.path.insert(0, str(HERE.parent / 'imdb'))
            from top_rated import chart_payload
            archive.writestr('imdb-top.json', chart_payload(db, records), compress_type=zipfile.ZIP_DEFLATED)
        archive.writestr('index.json',json.dumps(dict(version=1,region='IN',titles=list(records.values())),ensure_ascii=False).encode())
    if temp.stat().st_size > 24*1024*1024:
        raise ValueError('Pack exceeds TV budget')
    temp.replace(dest)
    print(len(records), 'provider/work identities;', len(assets), 'validated artwork roles')


if __name__ == '__main__':
    p = argparse.ArgumentParser()
    p.add_argument('--db', required=True,type=Path)
    p.add_argument('--output',required=True,type=Path)
    args = p.parse_args()
    build(args.db,args.output)

import importlib.util
import json
from pathlib import Path
import sqlite3
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch
import zipfile


class RegionalArtworkTest(unittest.TestCase):
    def test_chart_first_canonical_fallback_by_orientation(self):
        path = Path(__file__).resolve().parents[1] / 'catalog/portraits/build.py'
        try:
            from PIL import Image
        except ImportError:
            self.skipTest("Pillow is installed in the publication step")
        spec = importlib.util.spec_from_file_location('regional_artwork', path)
        publisher = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(publisher)
        seen = []
        def fetch(url, banner=False):
            seen.append(url.rsplit('/', 1)[-1])
            if url.endswith('chart-banner.jpg'):
                raise OSError('unavailable')
            return (b'banner', (320, 180)) if banner else (b'portrait', (200, 300))

        with TemporaryDirectory() as tmp:
            root = Path(tmp)
            (root/'supplements.json').write_text('[]')
            source = dict(id='tt123456', provider='netflix', kind='movie', title='Fixture', year='2021',
                          link='https://www.netflix.com/title/12345678', _metadata_tmdb_id=123,
                          _stream_poster='/chart-poster.jpg', _stream_banner='/chart-banner.jpg',
                          poster='https://image.tmdb.org/t/p/w780/default-poster.jpg',
                          background='https://image.tmdb.org/t/p/w1280/default-banner.jpg')
            with sqlite3.connect(root/'db') as db:
                db.execute('create table libraries(region text, payload text)')
                db.execute('insert into libraries values (?,?)', ('IN', json.dumps({'titles':[source]})))
            with patch.object(publisher,'HERE',root), patch.object(publisher,'thumbnail',fetch):
                publisher.build(root/'db',root/'IN.zip',include_chart=False)
            with zipfile.ZipFile(root/'IN.zip') as archive:
                row=json.loads(archive.read('index.json'))['titles'][0]
                self.assertEqual(archive.read(row['sha256']+'.jpg'),b'portrait')
                self.assertEqual(archive.read(row['banner']['sha256']+'.jpg'),b'banner')
            self.assertIn('chart-poster.jpg',seen)
            self.assertNotIn('default-poster.jpg',seen)
            self.assertLess(seen.index('chart-banner.jpg'),seen.index('default-banner.jpg'))

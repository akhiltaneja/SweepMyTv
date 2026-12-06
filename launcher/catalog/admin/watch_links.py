"""Resolve provider links from TMDB's public India watch page (availability by JustWatch)."""
import base64
from html import unescape
import json,re
from urllib.parse import urlsplit,parse_qs
from apple_catalog import fetch

HOSTS={'netflix':{'www.netflix.com','netflix.com'},'prime':{'www.primevideo.com','primevideo.com','app.primevideo.com'},
       'jiohotstar':{'www.hotstar.com','hotstar.com','www.jiohotstar.com','jiohotstar.com'},
       'sony-liv':{'www.sonyliv.com','sonyliv.com'}}

def extract(body, imdb, provider, provider_id):
    # A title page must corroborate the discovered IMDb identity. Related items do not supply offers.
    if not re.search(r'imdb\.com/title/'+re.escape(imdb)+r'(?:[/?"\s<])',body):return []
    found=[]
    for encoded in re.findall(r'href="(https://click\.justwatch\.com/a\?[^\"]+)"',body):
        query=parse_qs(urlsplit(unescape(encoded)).query)
        if query.get('uct_country',[''])[0].upper()!='IN':continue
        raw=query.get('cx',[''])[0]
        if len(raw)>16000:continue
        try:
            context=json.loads(base64.urlsafe_b64decode(raw+'='*(-len(raw)%4)))
        except (ValueError,UnicodeError):continue
        if not isinstance(context,dict):continue
        matched=False
        entries=context.get('data',[])
        if not isinstance(entries,list):continue
        for entry in entries:
            d=entry.get('data',{}) if isinstance(entry,dict) else {}
            if not isinstance(d,dict):continue
            if (d.get('providerId')==provider_id and str(d.get('monetizationType','')).lower()=='flatrate'
                    and d.get('currency')=='INR'):matched=True
        target=query.get('r',[''])[0];url=urlsplit(target)
        if not matched or url.scheme!='https' or url.username or url.password or url.netloc not in HOSTS[provider]:continue
        if provider=='netflix' and re.fullmatch(r'/(?:in/)?title/[0-9]+',url.path):
            target='https://www.netflix.com/in/title/'+url.path.rsplit('/',1)[-1]
        elif provider=='prime':
            target='https://www.primevideo.com'+url.path+('?' + url.query if url.query else '')
        else:target=url._replace(query='',fragment='').geturl()
        if target not in found:found.append(target)
    return found

def resolve(kind, tmdb_id, imdb, provider, provider_id, page_fetch=fetch):
    if kind not in {'tv','movie'} or type(tmdb_id) is not int or tmdb_id<=0:return ''
    target=f'https://www.themoviedb.org/{kind}/{tmdb_id}/watch?locale=IN'
    body,final=page_fetch(target)
    url=urlsplit(final)
    # The site may add a title slug, but must retain the same type and numeric identity.
    if url.scheme!='https' or url.netloc!='www.themoviedb.org' or not re.fullmatch('/'+kind+'/'+str(tmdb_id)+r'(?:-[^/]+)?/watch',url.path):return ''
    for link in extract(body,imdb,provider,provider_id):
        if provider!='prime':return link
        # GTI links can redirect to the exact season ASIN. Keep only its canonical title URL.
        _,dest=page_fetch(link)
        u=urlsplit(dest)
        if u.scheme=='https' and u.netloc=='www.primevideo.com' and re.fullmatch(r'/detail/[A-Z0-9]{10,32}',u.path):
            return u._replace(query='',fragment='').geturl()
    return ''

def verify_regional_offer(row, request):
    """Revalidate a discovery offer in India, independent of the runner's provider-page locale."""
    names={'netflix':{'Netflix'},'sony-liv':{'Sony Liv'}}
    provider=row.get('provider');ident=row.get('_metadata_tmdb_id')
    if provider not in names or type(ident) is not int or ident<=0:return False
    if not re.fullmatch(r'tt[0-9]{1,12}',row.get('id','')):return False
    data=request(f"/{row['kind']}/{ident}/watch/providers")
    if data.get('id')!=ident:return False
    for offer in data.get('results',{}).get('IN',{}).get('flatrate',[]):
        if offer.get('provider_name') not in names[provider] or type(offer.get('provider_id')) is not int:continue
        target=resolve(row['kind'],ident,row['id'],provider,offer['provider_id'])
        if target and target.rstrip('/')==row['link'].rstrip('/'):return True
    return False

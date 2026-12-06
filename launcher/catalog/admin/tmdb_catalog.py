"""Bounded discovery beyond charts: TMDB candidates, IMDb scores and verified India provider links."""
from concurrent.futures import ThreadPoolExecutor
from datetime import date,datetime
import json,time
from metadata_check import IMDB,artwork,request_from_config
from watch_links import resolve

PROVIDERS={'netflix':{'Netflix'},'prime':{'Amazon Prime Video'},'jiohotstar':{'JioHotstar','Hotstar'},'sony-liv':{'Sony Liv'}}
LANGUAGES=('hi','en')
MAX_CANDIDATES=100
PER_PROVIDER=25
CONCURRENCY=4
DISCOVERY_SECONDS=180

def provider_ids(request):
    found={}
    for kind in ('movie','tv'):
        for entry in request('/watch/providers/'+kind,watch_region='IN').get('results',[]):
            for provider,names in PROVIDERS.items():
                ident=entry.get('provider_id')
                if entry.get('provider_name') in names and type(ident) is int and ident>0:
                    if provider!='prime' or ident==119:found.setdefault(provider,ident)
    return found

def candidate_ids(request, providers, offset):
    pools=[]
    for language in LANGUAGES:
        for sort in ('popularity.desc','vote_average.desc'):
            for kind in ('tv','movie'):
                for provider,ident in providers.items():
                    for page in (1, offset%3+2):
                        data=request('/discover/'+kind,watch_region='IN',with_watch_providers=str(ident),
                                     with_watch_monetization_types='flatrate',with_original_language=language,
                                     include_adult='false',sort_by=sort,page=page,**{'vote_count.gte':20})
                        pools.append([(kind,row['id'],provider) for row in data.get('results',[])
                                      if type(row.get('id')) is int and row['id']>0 and not row.get('adult')])
    # Every provider and each language gets a chance within the bounded request budget.
    order={}
    for i in range(max((len(p) for p in pools),default=0)):
        for pool in pools:
            if i<len(pool):order.setdefault(pool[i],None)
    return list(order)

def candidate(key,request,today,provider_id,offer_lookup=resolve,rating_lookup=None):
    kind,ident,provider=key
    detail=request(f'/{kind}/{ident}',append_to_response='external_ids,credits,watch/providers')
    imdb=detail.get('external_ids',{}).get('imdb_id');lang=detail.get('original_language','')
    offers=detail.get('watch/providers',{}).get('results',{}).get('IN',{}).get('flatrate',[])
    if (detail.get('id')!=ident or detail.get('adult') or lang not in LANGUAGES
            or not isinstance(imdb,str) or not IMDB.fullmatch(imdb)
            or not any(o.get('provider_id')==provider_id for o in offers)):return None
    try:released=date.fromisoformat(detail.get('first_air_date' if kind=='tv' else 'release_date',''))
    except (TypeError,ValueError):return None
    title=detail.get('name' if kind=='tv' else 'title','');poster=artwork(detail.get('poster_path'),'w780');summary=detail.get('overview') or ''
    if released>today or not title or not poster or not summary:return None
    try:rating=float(rating_lookup(kind,imdb))
    except (TypeError,ValueError):return None
    if not 6<=rating<=10:return None
    link=offer_lookup(kind,ident,imdb,provider,provider_id)
    if not link:return None
    cast=[p.get('name','') for p in detail.get('credits',{}).get('cast',[])[:5]]
    row={'id':imdb,'kind':kind,'title':title,'provider':provider,'row':'provider','language':lang,
         'year':str(released.year),'released':released.isoformat(),'summary':summary[:1600],
         'cast':', '.join(p for p in cast if p),'poster':poster,'background':artwork(detail.get('backdrop_path'),'w1280'),
         'link':link,'rating':rating,'_metadata_tmdb_id':ident,'_tmdb_discovery':True,'_recommendation_policy':True}
    if provider=='netflix':row['_netflix_original']=True
    if provider=='sony-liv':row['_sony_original']=True
    return row

def discover(today,request,rating_lookup,known=(),offset=0):
    providers=provider_ids(request)
    keys=candidate_ids(request,providers,offset)
    known_ids={(r['kind'],r.get('_metadata_tmdb_id'),r['provider']) for r in known}
    keys=[k for k in keys if k not in known_ids][:MAX_CANDIDATES]
    # Corroborate ratings by exact IMDb identity; the candidate's TMDB score is never used as IMDb.
    deadline=time.monotonic()+DISCOVERY_SECONDS
    def one(key):
        if time.monotonic()>=deadline:return None
        try:return candidate(key,request,today,providers[key[2]],rating_lookup=rating_lookup)
        except (RuntimeError,OSError,ValueError):return None
    result=[];counts={}
    with ThreadPoolExecutor(max_workers=CONCURRENCY) as pool:
        for row in pool.map(one,keys):
            if row and counts.get(row['provider'],0)<PER_PROVIDER:
                result.append(row);counts[row['provider']]=counts.get(row['provider'],0)+1
    return result

def refresh_catalog(path):
    import catalog_admin as admin
    with admin.connect(path) as db:
        active=admin.snapshot(db);stored=db.execute("SELECT payload FROM libraries WHERE region='IN'").fetchone()
        if not active or not stored:raise ValueError('TMDB discovery requires a previously accepted catalogue')
        existing=json.loads(stored['payload'])['titles']
    run=admin.begin(path,active['source'])
    try:
        request=request_from_config()
        # Only qualified entries are considered known; a corrected independently verified offer can recover a held title.
        known=[r for r in existing if not admin.listing_issues(r)]
        clock=int(datetime.now(admin.IST).timestamp()//(6*3600))
        def score(kind,imdb):
            value=admin.streamradar_rating(kind,imdb)
            if value:return value
            # Independent metadata fallback, always matched to the exact IMDb identity.
            from apple_catalog import fetch
            body,final=fetch(f"https://v3-cinemeta.strem.io/meta/{'series' if kind=='tv' else kind}/{imdb}.json")
            if not body:return ""
            try:meta=json.loads(body).get("meta",{})
            except ValueError:return ""
            return meta.get("imdbRating","") if meta.get("imdb_id")==imdb else ""
        added=discover(datetime.now(admin.IST).date(),request,score,known,offset=clock)
        if added:
            added=admin.check_metadata(dict(version=1,region='IN',titles=added))['titles']
            feed=admin.check_prime_membership(dict(version=1,region='IN',titles=added))
            feed=admin.check_posters(feed)
            added=admin.check_netflix_pool(feed['titles']);added=admin.check_sony_pool(added)
        present={admin.identity(r) for r in existing}
        added=[r for r in added if admin.identity(r) not in present][:max(0,admin.LIBRARY_MAX_ROWS-len(existing))]
        rows=existing+added
        admin.store_catalog(path,run,dict(version=1,region='IN',titles=rows),active['source'],expanded=True,expected_active_run=active['run_id'])
        print('TMDB candidate import:',len(added),'checked listings',flush=True)
        return len(added)
    except (OSError,RuntimeError,ValueError) as error:
        admin.finish(path,run,'failed',type(error).__name__)
        raise

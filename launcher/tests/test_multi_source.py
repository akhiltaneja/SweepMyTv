"""Discovery sources remain separate from ratings, identity and playback-offer verification."""
import base64,json
from datetime import date
from pathlib import Path
import sys,unittest
sys.path.insert(0,str(Path(__file__).parents[1]/'catalog/admin'))
import prime_access as prime
import watch_links as links
import tmdb_catalog as tmdb

class StructuredPrimeTest(unittest.TestCase):
    def page(self,current='current',action_id='current',subscription='PRIME',benefit='Prime'):
        action={'actionMetadata':json.dumps({'actionType':'EXPAND_CARD_OPTION','subscriptionType':subscription,'benefitId':benefit})}
        data={'init':{'preparations':{'body':{'atf':{'state':{'pageTitleId':current,'action':{'atf':{action_id:{'primaryActions':[action]}}}}}}}}}
        return '<script id="dv-web-page-hydration-data" type="application/json">'+json.dumps(data)+'</script>'
    def test_exact_primary_title_prime_offer_is_recognised(self):
        self.assertEqual('membership',prime.page_access(self.page()))
    def test_related_titles_channels_and_rentals_do_not_prove_prime(self):
        self.assertEqual('unconfirmed',prime.page_access(self.page(action_id='related')))
        self.assertEqual('unconfirmed',prime.page_access(self.page(subscription='CHANNEL',benefit='Other')))
        paid='<span data-automation-id="text-component">Rent UHD</span>'
        self.assertEqual('paid',prime.page_access(self.page()+paid))
        self.assertEqual('unconfirmed',prime.page_access('<script>Watch with a Prime membership</script>'))

class WatchLinksTest(unittest.TestCase):
    def page(self,imdb='tt1234567',country='in',monetization='flatrate',provider=119,target='https://app.primevideo.com/detail?gti=example'):
        from urllib.parse import urlencode
        ctx={'data':[{'data':{'providerId':provider,'monetizationType':monetization,'currency':'INR'}}]}
        cx=base64.urlsafe_b64encode(json.dumps(ctx).encode()).decode().rstrip('=')
        return '<a href="https://www.imdb.com/title/'+imdb+'/"></a><a href="https://click.justwatch.com/a?'+urlencode({'r':target,'cx':cx,'uct_country':country})+'">Watch</a>'
    def test_only_matching_india_subscription_links_are_resolved(self):
        self.assertEqual(1,len(links.extract(self.page(),'tt1234567','prime',119)))
        for page in [self.page(country='us'),self.page(imdb='tt7654321'),self.page(monetization='rent'),self.page(provider=10),self.page(target='https://localhost/private'),self.page(target='https://www.primevideo.com:443/detail/EXAMPLE1234')]:
            self.assertEqual([],links.extract(page,'tt1234567','prime',119))
    def test_gti_redirect_is_saved_as_canonical_provider_title_url(self):
        def fetch(url):
            if 'themoviedb.org' in url:return self.page(),'https://www.themoviedb.org/tv/123-example/watch?locale=IN'
            return '', 'https://www.primevideo.com/detail/EXAMPLE1234?tracking=unwanted'
        self.assertEqual('https://www.primevideo.com/detail/EXAMPLE1234',links.resolve('tv',123,'tt1234567','prime',119,fetch))
        self.assertEqual('',links.resolve('tv',123,'tt1234567','prime',119,lambda _: (self.page(),'https://www.themoviedb.org/tv/999/watch?locale=IN')))

class TmdbCandidateTest(unittest.TestCase):
    def detail(self,**extra):
        return dict(id=123,name='Verified series',original_language='hi',first_air_date='2026-11-01',
                    external_ids={'imdb_id':'tt1234567'},credits={'cast':[]},poster_path='/poster.jpg',overview='Synopsis',
                    **{'watch/providers':{'results':{'IN':{'flatrate':[{'provider_id':119}]}}}},**extra)
    def candidate(self,detail=None,rating='7.4',offer='https://www.primevideo.com/detail/EXAMPLE1234'):
        return tmdb.candidate(('tv',123,'prime'),lambda *a,**k:detail or self.detail(),date(2026,11,30),119,
                              offer_lookup=lambda *a:offer,rating_lookup=lambda *a:rating)
    def test_metadata_and_imdb_are_checked_independently(self):
        self.assertEqual('hi',self.candidate()['language'])
        self.assertIsNone(self.candidate(rating='5.9'))
        self.assertIsNone(self.candidate(rating=''))
        self.assertIsNone(self.candidate(offer=''))
        d=self.detail();d['watch/providers']={'results':{'IN':{'rent':[{'provider_id':119}]}}}
        self.assertIsNone(self.candidate(d))
        d=self.detail();d['id']=999;self.assertIsNone(self.candidate(d))
        d=self.detail();d['first_air_date']='2099-01-01';self.assertIsNone(self.candidate(d))
    def test_discovery_is_region_language_and_subscription_scoped(self):
        calls=[]
        def request(path,**params):
            calls.append(params);return {'results':[{'id':123},{'id':456,'adult':True}]}
        result=tmdb.candidate_ids(request,{'prime':119},0)
        self.assertEqual([('tv',123,'prime'),('movie',123,'prime')],result)
        self.assertEqual({'hi','en'},{p['with_original_language'] for p in calls})
        self.assertEqual({1,2},{p['page'] for p in calls})
        self.assertTrue(all(p['watch_region']=='IN' and p['with_watch_monetization_types']=='flatrate' for p in calls))

class RegionalOfferTest(unittest.TestCase):
    def test_discovery_offer_requires_india_flatrate_and_exact_resolved_link(self):
        from unittest.mock import patch
        row={"id":"tt1234567","kind":"tv","provider":"netflix","_metadata_tmdb_id":123,
             "link":"https://www.netflix.com/in/title/12345678","_tmdb_discovery":True}
        offer={"id":123,"results":{"IN":{"flatrate":[{"provider_id":8,"provider_name":"Netflix"}]}}}
        with patch.object(links,"resolve",return_value=row["link"]):
            self.assertTrue(links.verify_regional_offer(row,lambda *a:offer))
            self.assertFalse(links.verify_regional_offer(row,lambda *a:{"id":123,"results":{"US":offer["results"]["IN"]}}))
        with patch.object(links,"resolve",return_value="https://www.netflix.com/in/title/87654321"):
            self.assertFalse(links.verify_regional_offer(row,lambda *a:offer))

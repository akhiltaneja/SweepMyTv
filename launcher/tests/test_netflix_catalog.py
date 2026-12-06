"""Hindi discovery uses the same identity, cast, rating and offer checks as English."""
from datetime import date
from pathlib import Path
import sys
import unittest
from unittest.mock import patch
sys.path.insert(0, str(Path(__file__).parents[1] / 'catalog/admin'))
import netflix_catalog as netflix

LINK='https://www.netflix.com/in/title/12345678'

class NetflixOriginalPoolTest(unittest.TestCase):
    def candidate(self, language='hi', included=True, actors=True, rating='7.2'):
        page={'@type':'TVSeries','name':'Example Original','actors':[{'name':'Example Actor'}]}
        def request(path, **params):
            if path=='/search/tv':
                return {'results':[{'id':123,'name':page['name'],'original_language':language,'first_air_date':'2026-11-01'}]}
            self.assertEqual('/tv/123',path)
            return {'id':123,'original_language':language,'external_ids':{'imdb_id':'tt1234567'},
                    'credits':{'cast':[{'name':'Example Actor' if actors else 'Other Actor'}]},
                    'watch/providers':{'results':{'IN':{'flatrate':[{'provider_name':'Netflix'}] if included else []}}},
                    'poster_path':'/poster.jpg','overview':'Example synopsis'}
        with patch.object(netflix,'title_page',return_value=page):
            return netflix.make_candidate(LINK,request,lambda *_:rating,date(2026,11,30))

    def test_hindi_and_english_originals_share_verification_rules(self):
        for language in ['hi','en']:
            row=self.candidate(language)
            self.assertEqual(language,row['language'])
            self.assertTrue(row['_netflix_original'])
            self.assertEqual(7.2,row['rating'])
        self.assertIsNone(self.candidate('ta'))
        self.assertIsNone(self.candidate(included=False))
        self.assertIsNone(self.candidate(actors=False))
        self.assertIsNone(self.candidate(rating='5.9'))

    def test_discovery_visits_both_collections_and_keeps_both_languages(self):
        english=LINK;hindi=LINK.replace('12345678','12345679')
        def fetch(url):return (english if url==netflix.COLLECTION else hindi),url
        def match(url,*_):return {'id':'tt'+url.rsplit('/',1)[-1],'kind':'tv','language':'en' if url==english else 'hi'}
        with patch.object(netflix,'fetch',side_effect=fetch),patch.object(netflix,'make_candidate',side_effect=match):
            rows=netflix.discover(date(2026,11,30),None,None)
        self.assertEqual({'en','hi'},{r['language'] for r in rows})

    def test_hindi_offer_must_be_reverified(self):
        row={'kind':'tv','id':'tt1234567','title':'Example Original','link':LINK,
             'language':'hi','_netflix_original':True,'_metadata_tmdb_id':123}
        with patch.object(netflix,'title_page',return_value={'name':'Example Original'}):
            checked=netflix.verify_pool([row],lambda *_:{'results':{'IN':{'rent':[{'provider_name':'Netflix'}]}}})
        self.assertEqual('unconfirmed',checked[0]['_netflix_access'])

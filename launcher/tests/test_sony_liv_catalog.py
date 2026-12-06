from datetime import date
from pathlib import Path
import sys
import unittest
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).parents[1] / "catalog/admin"))
import sony_liv_catalog as sony


LINK = sony.ORIGIN + "/shows/example-1700001473"
PAGE = (f'<link rel="canonical" href="{LINK}"><h1>Example</h1>'
        '<div class="contentMetadata">IMDb 7.8</div>'
        '<div class="contentMetadata"><span class="separator">•</span>2024</div>')


class SonyLivCatalogTest(unittest.TestCase):
    def test_combines_official_lists_deduplicates_and_does_not_stop_at_eight(self):
        links=[sony.ORIGIN+f"/shows/example-{1700000000+i}" for i in range(30)]
        def fetch(url):
            index=sony.LISTINGS.index(url)
            return ''.join(f'<a href="{path.removeprefix(sony.ORIGIN)}">Title</a>'
                           for path in links[index*10:(index+1)*10]+links[:2]),url
        def candidate(url,*args):
            i=links.index(url)
            return {"kind":"tv","id":f"tt{i}","link":url}
        with patch.object(sony,"fetch",side_effect=fetch),patch.object(sony,"make_candidate",side_effect=candidate),patch.object(sony,"REGIONAL_PATHS",()):
            rows=sony.discover(date(2026,11,20),None,None,known=[{"link":links[0],"_sony_original":True}])
        self.assertEqual(29,len(rows))
        self.assertEqual(29,len({row["link"] for row in rows}))
        self.assertNotIn(links[0],{row["link"] for row in rows})

    def test_india_movie_seeds_use_the_same_candidate_checks_as_live_listing_links(self):
        path="/movies/india-film-1700009999"
        def candidate(url,*args):
            return {"kind":"movie","id":"tt1"} if url==sony.ORIGIN+path else None
        with patch.object(sony,"fetch",side_effect=lambda url:(f'<a href="{LINK.removeprefix(sony.ORIGIN)}">Title</a>',url)), \
                patch.object(sony,"REGIONAL_PATHS",(path,)),patch.object(sony,"make_candidate",side_effect=candidate) as match:
            self.assertEqual([{"kind":"movie","id":"tt1"}],sony.discover(date(2026,11,20),None,None))
            self.assertIn(sony.ORIGIN+path,[call.args[0] for call in match.call_args_list])

    def test_a_repeated_display_year_is_normalized_without_removing_part_of_a_real_title(self):
        with patch.object(sony,"fetch",return_value=(PAGE.replace('<h1>Example</h1>','<h1>Example (2024)</h1>'),LINK)):
            self.assertEqual(("Example",2024,"7.8"),sony.title_page(LINK))
        with patch.object(sony,"fetch",return_value=(PAGE.replace('<h1>Example</h1>','<h1>Example (1997)</h1>'),LINK)):
            self.assertEqual("Example (1997)",sony.title_page(LINK)[0])

    def test_one_failed_listing_does_not_hide_the_other_official_catalogues(self):
        def fetch(url):
            return (PAGE,"") if url==sony.LISTINGS[0] else (f'<a href="{LINK.removeprefix(sony.ORIGIN)}">Title</a>',url)
        with patch.object(sony,"fetch",side_effect=fetch),patch.object(sony,"make_candidate",return_value={"kind":"tv","id":"tt99"}):
            self.assertEqual(1,len(sony.discover(date(2026,11,20),None,None)))
        with patch.object(sony,"fetch",return_value=("","")):
            with self.assertRaises(ValueError):sony.discover(date(2026,11,20),None,None)

    def test_discovery_requires_exact_sony_page_and_unique_india_subscription_match(self):
        search = {"results": [{"id": 12, "name": "Example", "first_air_date": "2024-08-02"}]}
        offer = {"provider_name": "Sony Liv"}
        offers = {"flatrate": [offer]}
        detail = {"id": 12, "external_ids": {"imdb_id": "tt99"}, "original_language": "te",
                  "first_air_date": "2024-08-02", "overview": "Synopsis", "poster_path": "/poster.jpg",
                  "watch/providers": {"results": {"IN": offers, "US": {"flatrate": [offer]}}}}

        def request(path, **params):
            return {"/search/tv": search, "/tv/12": detail}[path]

        def candidate():
            return sony.make_candidate(LINK, request, lambda *_: self.fail("Sony page has a rating"), date(2026, 11, 20))

        with patch.object(sony, "fetch", return_value=(PAGE, LINK)):
            row = candidate()
            self.assertEqual(("sony-liv", "te", "tt99", 7.8), (row["provider"], row["language"], row["id"], row["rating"]))
            offers["rent"] = offers.pop("flatrate")
            self.assertIsNone(candidate())
            offers["flatrate"] = offers.pop("rent")
            search["results"].append(dict(search["results"][0], id=13))
            self.assertIsNone(candidate())

        with patch.object(sony, "fetch", return_value=(PAGE, sony.ORIGINALS)):
            self.assertIsNone(candidate())

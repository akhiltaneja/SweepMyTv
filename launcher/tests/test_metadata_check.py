import importlib.util
from pathlib import Path
import unittest


SPEC = importlib.util.spec_from_file_location(
    "metadata_check", Path(__file__).parents[1] / "catalog/admin/metadata_check.py")
metadata = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(metadata)


class MetadataCheckTest(unittest.TestCase):
    def setUp(self):
        self.chart = {
            "title": "Obsession", "kind": "movie", "id": "tt39060004", "provider": "jiohotstar",
            "link": "https://www.hotstar.com/in/movies/obsession/1271707974",
            "poster": "", "background": "https://image.tmdb.org/t/p/w1280/horror.jpg",
            "summary": "Detroit police story", "cast": "A different cast",
        }
        self.responses = {
            "/find/tt39060004": {"movie_results": [{"id": 1}]},
            "/movie/1": {"id": 1, "external_ids": {"imdb_id": "tt39060004"}, "title": "Obsession",
                         "backdrop_path": "/detective.jpg", "overview": "Detroit police story"},
            "/find/tt37287335": {"movie_results": [{"id": 2}]},
            "/movie/2": {"id": 2, "external_ids": {"imdb_id": "tt37287335"}, "title": "Obsession",
                         "backdrop_path": "/horror.jpg", "poster_path": "/poster.jpg", "overview": "A dangerous wish",
                         "credits": {"cast": [{"name": "Michael Johnston"}, {"name": "Inde Navarrette"}]}},
        }

    def request(self, path, **_):
        return self.responses[path]

    def test_matching_title_text_and_id_do_not_excuse_mismatched_artwork(self):
        (row,) = metadata.verify_rows([self.chart], self.request)
        self.assertIn("artwork does not corroborate", row["_metadata_issue"])
        self.assertNotIn("_metadata_tmdb_id", row)

    def test_verified_match_replaces_wrong_synopsis_and_cast_together(self):
        (row,) = metadata.verify_rows([dict(self.chart, id="tt37287335")], self.request)
        self.assertEqual((2, "A dangerous wish", "Michael Johnston, Inde Navarrette"),
                         (row["_metadata_tmdb_id"], row["summary"], row["cast"]))

    def test_canonical_tv_languages_are_preserved_without_audio_dub_inference(self):
        detail = dict(self.responses["/movie/2"], original_language="hi", languages=["hi", "en"])
        detail["name"] = detail.pop("title")
        self.responses["/find/tt37287335"] = {"tv_results": [{"id": 2}]}
        self.responses["/tv/2"] = detail
        row, = metadata.verify_rows([dict(self.chart, id="tt37287335", kind="tv")], self.request)
        self.assertEqual("hi", row["language"])
        self.assertEqual(["en", "hi"], row["languages"])
        self.responses["/movie/2"]["original_language"] = "en"
        self.responses["/movie/2"]["spoken_languages"] = [{"iso_639_1": "hi"}]
        self.responses["/find/tt37287335"] = {"movie_results": [{"id": 2}]}
        row, = metadata.verify_rows([dict(self.chart, id="tt37287335")], self.request)
        self.assertEqual(["en"], row["languages"])

    def test_shared_provider_link_quarantines_both_identified_candidates(self):
        rows = metadata.verify_rows([self.chart, dict(self.chart, id="tt37287335")], self.request)
        self.assertTrue(all("multiple title identities" in row["_metadata_issue"] for row in rows))

    def test_alternates_belong_to_the_verified_title_and_favour_language_tagged_art(self):
        detail = self.responses["/movie/2"]
        def image(path, language="en", width=1000, height=1500):
            return dict(file_path=path, iso_639_1=language, width=width, height=height,
                        vote_count=4, vote_average=8)
        detail["images"] = {"posters": [image("/poster.jpg"), image("/neutral.jpg", None),
                                         image("/french.jpg", "fr"), image("/tiny.jpg", width=50),
                                         image("/alternate.jpg")],
                            "backdrops": [image("/horror.jpg", width=1280, height=720),
                                          image("/lettered.jpg", width=1280, height=720)]}
        (row,) = metadata.verify_rows([dict(self.chart, id="tt37287335",
                                          poster_alt="https://image.tmdb.org/t/p/w780/unrelated.jpg")], self.request)
        self.assertEqual("https://image.tmdb.org/t/p/w780/alternate.jpg", row["poster_alt"])
        self.assertEqual("https://image.tmdb.org/t/p/w1280/lettered.jpg", row["background_alt"])
        del detail["images"]
        (row,) = metadata.verify_rows([dict(row)], self.request)
        self.assertNotIn("poster_alt", row)
        self.assertNotIn("background_alt", row)

    def test_a_missing_or_untagged_alternate_does_not_invalidate_a_good_title(self):
        detail = self.responses["/movie/2"]
        detail["original_language"] = None
        detail["images"] = {"posters": [dict(file_path="/neutral.jpg", iso_639_1=None,
                                             width=1000, height=1500)]}
        (row,) = metadata.verify_rows([dict(self.chart, id="tt37287335")], self.request)
        self.assertNotIn("_metadata_issue", row)
        self.assertNotIn("poster_alt", row)


if __name__ == "__main__":
    unittest.main()

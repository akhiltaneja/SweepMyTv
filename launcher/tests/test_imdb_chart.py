import sys
from pathlib import Path
import unittest

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "catalog/imdb"))
from top_rated import chart_snapshot, select_offers


class TopRatedTest(unittest.TestCase):
    def test_complete_chart_and_full_library_eligibility(self):
        chart = chart_snapshot()
        first, second = chart["ids"][:2]
        row = dict(id=first, kind="movie", title="Fixture", provider="netflix", row="provider",
                   language="en", year="1994", summary="A film.", eligible=True, in_feed=False,
                   link="https://www.netflix.com/title/12345678?session=private",
                   poster="https://image.tmdb.org/t/p/w500/cover.jpg", credential="private")
        offers = [dict(row,id=second), row, dict(row,row="new"), dict(row,id="tt999999999"),
                  dict(row,id=chart["ids"][3],eligible=False), dict(row,id=chart["ids"][4],kind="tv"),
                  dict(row,id=chart["ids"][5],section_edit={"hidden":True})]
        out=select_offers(chart,offers,{})["titles"]
        self.assertEqual([(1,first),(2,second)],[(r["rank"],r["id"]) for r in out])
        self.assertNotIn("private",str(out))
        self.assertNotIn("credential",str(out))


    def test_tv_chart_joins_series_by_id(self):
        chart = chart_snapshot("chart-tv.json")
        row = dict(id=chart["ids"][0], kind="tv", title="Fixture", provider="netflix", row="provider",
                   language="en", summary="A series.", eligible=True,
                   poster="https://image.tmdb.org/t/p/w500/show.jpg",
                   link="https://www.netflix.com/title/12345678")
        rows = [row, dict(row, kind="movie"), dict(row, provider="prime", eligible=False)]
        selected = select_offers(chart, rows, {}, kind="tv")["titles"]
        self.assertEqual([(1, row["id"], "tv")], [(p["rank"], p["id"], p["kind"]) for p in selected])

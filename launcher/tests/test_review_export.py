import importlib.util
import json
from pathlib import Path
import sqlite3
from tempfile import TemporaryDirectory
import unittest

SPEC = importlib.util.spec_from_file_location("prepare_review", Path(__file__).parents[1] / "catalog/cloud/prepare-review.py")
review = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(review)


class ReviewExportTest(unittest.TestCase):
    def test_export_is_read_only_allowlisted_deduplicated_and_preserves_languages(self):
        from catalog_admin import SCHEMA
        with TemporaryDirectory() as temporary:
            path = Path(temporary) / "catalog.sqlite3"
            with sqlite3.connect(path) as db:
                db.executescript(SCHEMA)
                db.execute("INSERT INTO runs VALUES (1,?,?,?,?,?,?)", ("2026-11-30T08:00:00+00:00", "2026-11-30T08:01:00+00:00", "Sweep TV verified input", "success", 2, "private diagnostic"))
                db.execute("INSERT INTO titles VALUES (1,'tv','tt123','Example','en','2025','','Synopsis','')")
                db.execute("INSERT INTO titles VALUES (2,'tv','tt456','Historical','hi','2020','','','')")
                db.execute("INSERT INTO offers VALUES (1,'IN','netflix',?,?,?)", ("https://www.netflix.com/title/123?token=secret", "Verified public source", "2026-11-30T08:00:00+00:00"))
                row = dict(id="tt123", kind="tv", title="Example", language="en", languages=["en", "hi"], year="2025", summary="Synopsis", poster="https://image.tmdb.org/t/p/w500/example.jpg?token=secret", background="https://attacker.example/collect", link="https://www.netflix.com/title/123", provider="netflix", row="trending", rating=7.2, credential="must not be exported", viewing_history=["private"])
                feed = dict(version=1, region="IN", titles=[row, dict(row, row="new")])
                payload = json.dumps(feed)
                db.execute("INSERT INTO snapshots VALUES ('IN',1,?,'checksum')", (payload,))
                db.execute("INSERT INTO libraries VALUES ('IN',1,?)", (payload,))
                db.execute("INSERT INTO section_edits VALUES ('tv','tt123','netflix','new',1,NULL)")
            before = path.read_bytes()
            # Actual public membership is supplied independently of rotation time.
            raw = review.export(path, dict(titles=[]), "2026-11-30T09:00:00+00:00")
            data = json.loads(raw)
            self.assertEqual(before, path.read_bytes())
            self.assertEqual(2, len(data["titles"]))
            title = data["titles"][0]
            self.assertEqual(["en", "hi"], title["languages"])
            self.assertEqual(1, len(title["services"]))
            self.assertTrue(title["services"][0]["eligible"])
            self.assertFalse(title["services"][0]["onTv"])
            self.assertEqual("", title["background"])
            self.assertNotIn(b"must not be exported", raw)
            self.assertNotIn(b"viewing_history", raw)
            self.assertNotIn(b"private diagnostic", raw)
            self.assertNotIn(b"?token", raw)
            self.assertFalse(data["titles"][1]["current"])

    def test_url_and_text_guards_reject_credentials_and_unknown_hosts(self):
        for value in ("http://image.tmdb.org/unsafe", "https://secret@image.tmdb.org/image.jpg", "https://image.tmdb.org:444/image.jpg", "https://attacker.example/image"):
            self.assertEqual("", review.url(value, {"image.tmdb.org"}))
        self.assertEqual("[Sensitive diagnostic omitted]", review.clean("ghp_" + "a" * 36))
        self.assertEqual("[Sensitive diagnostic omitted]", review.clean("/Users/private/database"))


if __name__ == "__main__":
    unittest.main()

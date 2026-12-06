"""Recurring discovery policy and accepted-state publication guards."""
import importlib.util
from datetime import datetime, timezone
import json
import os
from pathlib import Path
import re
import sys
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch
from zoneinfo import ZoneInfo

SCRIPT = Path(__file__).parents[1] / "catalog/cloud/dry-run.py"
spec = importlib.util.spec_from_file_location("catalog_refresh", SCRIPT)
refresh_job = importlib.util.module_from_spec(spec)
spec.loader.exec_module(refresh_job)


class CatalogueRefreshTest(unittest.TestCase):
    def test_schedule_has_four_non_overlapping_runs_and_daily_expansion_at_six_ist(self):
        workflow = Path(__file__).parents[2] / ".github/workflows/catalog-dry-run.yml"
        if not workflow.is_file():
            workflow = SCRIPT.with_suffix(".yml")
        expressions = re.findall(r"- cron: ['\"]([^'\"]+)['\"]", workflow.read_text())
        self.assertIn(refresh_job.DAILY_EXPANSION_CRON, expressions)
        slots = []
        for expression in expressions:
            minute, hours, day, month, weekday = expression.split()
            self.assertEqual(("*", "*", "*"), (day, month, weekday))
            slots.extend((int(hour), int(minute)) for hour in hours.split(","))
        self.assertEqual(4, len(slots))
        self.assertEqual(4, len(set(slots)))
        local = {datetime(2026,11,20,h,m,tzinfo=timezone.utc).astimezone(ZoneInfo("Asia/Kolkata")).strftime("%H:%M")
                 for h,m in slots}
        self.assertEqual({"00:00", "06:00", "12:00", "18:00"}, local)

    def test_recurring_and_manual_triggers_select_the_intended_discovery_pools(self):
        initial = {"snapshot": {"checksum": "previous"}, "titles": [], "unique_titles": 0,
                   "issues": [], "tv_coverage": {}, "tv_entries": 1}
        cases = [(refresh_job.DAILY_EXPANSION_CRON, [], ["sony-liv","netflix","apple-tv-plus","tmdb"]),
                 ("30 6,12,18 * * *", [], ["sony-liv","tmdb"]),
                 ("", [], ["sony-liv","tmdb"]),
                 (refresh_job.DAILY_EXPANSION_CRON, ["--expand-providers","sony-liv"], ["sony-liv"])]
        for schedule, override, expected in cases:
            with self.subTest(schedule=schedule, override=override), TemporaryDirectory() as temporary:
                root = Path(temporary)
                arguments = [str(SCRIPT),"--db",str(root/"private.sqlite3"),"--output",str(root/"report"),*override]
                with patch.object(sys,"argv",arguments),patch.dict(os.environ,{"SWEEP_CATALOG_SCHEDULE":schedule}), \
                        patch.object(refresh_job,"initialize"),patch.object(refresh_job,"overview",return_value=initial), \
                        patch.object(refresh_job,"refresh"),patch.object(refresh_job,"refresh_provider") as discover, \
                        patch.object(refresh_job,"refresh_tmdb_catalog") as tmdb:
                    self.assertEqual(0,refresh_job.main())
                self.assertEqual([p for p in expected if p != "tmdb"],[call.args[1] for call in discover.call_args_list])
                self.assertEqual(int("tmdb" in expected),tmdb.call_count)
                report=json.loads((root/"report/comparison.json").read_text())
                self.assertEqual(expected,report["discovery_providers"])

    def test_recovery_freshness_allows_a_delayed_cycle_but_rejects_stale_or_future_state(self):
        import sqlite3
        from datetime import timedelta
        with TemporaryDirectory() as temporary:
            path=Path(temporary)/"state.sqlite3"
            with sqlite3.connect(path) as db:
                db.execute("CREATE TABLE runs(id INTEGER,status TEXT,finished_at TEXT)")
                db.execute("CREATE TABLE snapshots(region TEXT,run_id INTEGER)")
                db.execute("INSERT INTO snapshots VALUES('IN',1)")
                db.execute("INSERT INTO runs VALUES(1,'success','')")
            now=datetime.now(timezone.utc)
            for age,expected in [(timedelta(hours=7),True),(timedelta(hours=13),False),(timedelta(hours=-1),False)]:
                with sqlite3.connect(path) as db:db.execute("UPDATE runs SET finished_at=?",((now-age).isoformat(),))
                self.assertEqual(expected,refresh_job.recent_accepted_state(path))

    def test_base_failure_can_use_a_recent_accepted_catalogue_but_not_a_stale_one(self):
        initial={"snapshot":{"checksum":"previous"},"titles":[],"unique_titles":0,"issues":[],"tv_coverage":{},"tv_entries":1}
        for fresh in (True,False):
            with TemporaryDirectory() as temporary:
                root=Path(temporary)
                args=[str(SCRIPT),"--db",str(root/"state.sqlite3"),"--output",str(root/"report"),"--expand-providers","tmdb"]
                with patch.object(sys,"argv",args),patch.object(refresh_job,"initialize"), \
                        patch.object(refresh_job,"overview",return_value=initial), \
                        patch.object(refresh_job,"refresh",side_effect=ValueError("English coverage below target")), \
                        patch.object(refresh_job,"recent_accepted_state",return_value=fresh), \
                        patch.object(refresh_job,"refresh_tmdb_catalog") as discover:
                    self.assertEqual(0 if fresh else 1,refresh_job.main())
                    self.assertEqual(int(fresh),discover.call_count)

    def test_provider_failure_keeps_previous_accepted_state_out_of_the_publish_path(self):
        initial = {"snapshot": {"checksum": "previous"}, "titles": [], "unique_titles": 0,
                   "issues": [], "tv_coverage": {}, "tv_entries": 1}
        with TemporaryDirectory() as temporary:
            root = Path(temporary)
            accepted = root / "accepted/catalog.sqlite3"
            arguments = [str(SCRIPT), "--db", str(root / "private.sqlite3"), "--output", str(root / "report"),
                         "--save-state", str(accepted)]
            with patch.object(sys, "argv", arguments), patch.object(refresh_job, "initialize"), \
                    patch.object(refresh_job, "overview", return_value=initial), \
                    patch.object(refresh_job, "refresh"), \
                    patch.object(refresh_job, "refresh_provider", side_effect=ValueError("Sony catalogue unavailable")):
                self.assertEqual(1, refresh_job.main())
            self.assertFalse(accepted.exists())
            report = json.loads((root / "report/comparison.json").read_text())
            self.assertEqual("refresh_failed", report["result"])


if __name__ == "__main__":
    unittest.main()

"""Compare a hosted catalog refresh with a private SQLite seed."""

import argparse
from collections import Counter
from datetime import datetime,timedelta,timezone
import json
import os
from pathlib import Path
import sqlite3
import subprocess
import sys

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "admin"))
from catalog_admin import initialize, overview, refresh, refresh_provider
from tmdb_catalog import refresh_catalog as refresh_tmdb_catalog

DAILY_EXPANSION_CRON = "30 0 * * *"
EXPANSION_PROVIDERS = ("sony-liv", "netflix", "apple-tv-plus", "tmdb")


def scheduled_providers(schedule):
    return list(EXPANSION_PROVIDERS) if schedule == DAILY_EXPANSION_CRON else ["sony-liv", "tmdb"]


def summarize(state):
    feed = [row for row in state["titles"] if row["in_feed"]]
    checks = Counter((issue["provider"], issue["reason"]) for issue in state["issues"]
                     if issue["resolved_at"] is None)
    return {
        "titles": state["unique_titles"],
        "feed_listings": len(feed),
        "providers": dict(sorted(Counter(row["provider"] for row in feed).items())),
        "english": {provider: counts["titles"] for provider, counts in state["tv_coverage"].items()},
        "sections": dict(sorted(Counter(row["row"] for row in feed).items())),
        "checks": [{"provider": provider, "reason": reason, "count": count}
                   for (provider, reason), count in sorted(checks.items())],
    }


def recent_accepted_state(path):
    with sqlite3.connect(path) as db:
        row=db.execute("SELECT runs.finished_at FROM snapshots JOIN runs ON runs.id=snapshots.run_id WHERE region='IN' AND runs.status='success'").fetchone()
    if not row or not row[0]:return False
    checked=datetime.fromisoformat(row[0])
    now=datetime.now(timezone.utc)
    return timedelta(0)<=now-checked<=timedelta(hours=12)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--db", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--save-state", type=Path)
    parser.add_argument("--expand-providers", nargs="*", choices=EXPANSION_PROVIDERS,
                        help="Override recurring discovery: daily all supported pools, otherwise Sony LIV")
    args = parser.parse_args()
    initialize(args.db)
    initial = overview(args.db)
    if not initial["snapshot"]:
        raise SystemExit("The baseline must contain a previously validated private snapshot.")
    args.output.mkdir(parents=True, exist_ok=True)
    providers = (args.expand_providers if args.expand_providers is not None
                 else scheduled_providers(os.environ.get("SWEEP_CATALOG_SCHEDULE", "")))
    result = {"baseline": summarize(initial), "discovery_providers": list(dict.fromkeys(providers))}
    report = args.output / "comparison.json"
    try:
        result["active_stage"]="base_refresh"
        try:
            refresh(args.db)
        except (OSError,RuntimeError,ValueError,subprocess.TimeoutExpired) as unavailable:
            if not providers or not recent_accepted_state(args.db):
                raise
            result["base_refresh"]={"result":"retained_recent_accepted_catalogue","error_type":type(unavailable).__name__}
            print("Base refresh unavailable; retaining the recent accepted catalogue for independently verified imports.",flush=True)
        for provider in result["discovery_providers"]:
            result["active_stage"]="discovery:"+provider
            print(f"Discovering verified {provider} titles", flush=True)
            if provider == "tmdb":
                refresh_tmdb_catalog(args.db)
            else:
                refresh_provider(args.db, provider)
        updated = overview(args.db)
        result["cloud"] = summarize(updated)
        result["result"] = "ready_for_review" if updated["tv_entries"] else "empty_feed"
        if args.save_state and updated["tv_entries"]:
            args.save_state.parent.mkdir(parents=True, exist_ok=True)
            with sqlite3.connect(args.db) as source, sqlite3.connect(args.save_state) as destination:
                source.backup(destination)
    except (OSError, RuntimeError, ValueError, sqlite3.Error, subprocess.TimeoutExpired) as error:
        result["result"] = "refresh_failed"
        result["error_type"] = type(error).__name__
        # Only application-controlled messages make it into the artifact.
        if isinstance(error, ValueError):
            result["error"] = str(error)
    report.write_text(json.dumps(result, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(f"Private cloud comparison: {result['result']}")
    return 0 if result["result"] == "ready_for_review" else 1


if __name__ == "__main__":
    raise SystemExit(main())

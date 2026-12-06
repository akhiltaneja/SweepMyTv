#!/usr/bin/env python3
"""Export allowlisted catalogue evidence for the owner-private inspection site."""
import argparse
from collections import defaultdict
from datetime import datetime, timezone
import hashlib
import json
from pathlib import Path
import re
import sqlite3
import sys
from urllib.parse import urlsplit, urlunsplit
from urllib.request import Request, urlopen
import os

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent / "admin"))
from catalog_admin import ART_HOSTS, PROVIDERS, eligible_listing, identity, listing_issues

SITE = "https://sweep-tv-library-review.akhiltaneja04.chatgpt.site"
FEED = "https://sweep-tv-catalog.akhiltaneja04.workers.dev/catalog/IN.json"
PRIVATE = re.compile(r"-----BEGIN.*PRIVATE KEY|gh[pousr]_[A-Za-z0-9]{30,}|github_pat_[A-Za-z0-9_]{30,}|sk-proj-[A-Za-z0-9_-]{28,}|(?:AKIA|ASIA)[A-Z0-9]{16}|/Users/|/home/runner/|[?&](?:api_key|token|password|access_token)=", re.I)
MAX_BYTES = 4 * 1024 * 1024


def clean(value, limit=500):
    value = re.sub(r"[\x00-\x08\x0b\x0c\x0e-\x1f]", "", str(value or ""))[:limit]
    if PRIVATE.search(value):
        return "[Sensitive diagnostic omitted]"
    return value


def url(value, hosts):
    try:
        parts = urlsplit(str(value or ""))
        if parts.scheme != "https" or parts.hostname not in hosts or parts.username or parts.password or parts.port not in (None, 443):
            return ""
        return urlunsplit(("https", parts.netloc, parts.path, "", ""))
    except ValueError:
        return ""


def export(db_path, feed, now=None):
    now = now or datetime.now(timezone.utc).isoformat(timespec="seconds")
    with sqlite3.connect(f"file:{db_path.resolve()}?mode=ro", uri=True) as db:
        db.row_factory = sqlite3.Row
        db.execute("BEGIN")
        saved = db.execute("SELECT * FROM snapshots WHERE region='IN'").fetchone()
        if saved is None:
            raise ValueError("No accepted catalogue exists")
        accepted = db.execute("SELECT * FROM runs WHERE id=?", (saved["run_id"],)).fetchone()
        library = db.execute("SELECT payload FROM libraries WHERE region='IN' AND run_id=?", (saved["run_id"],)).fetchone()
        current = json.loads(library[0] if library else saved["payload"])["titles"]
        issues = defaultdict(list)
        for row in db.execute("SELECT * FROM catalog_issues WHERE resolved_at IS NULL"):
            issues[(row["kind"], row["external_id"], row["provider"], row["section"])].append(clean(row["reason"], 250))
        blocked = set(issues)
        hidden = {tuple(row) for row in db.execute("SELECT kind,external_id,provider,section FROM section_edits WHERE hidden=1")}
        offers = {(r["title_id"], r["provider"]): dict(r) for r in db.execute("SELECT * FROM offers WHERE region='IN'")}
        ratings = {r["title_id"]: r["score"] for r in db.execute("SELECT * FROM ratings WHERE source='imdb'")}
        titles = [dict(r) for r in db.execute("SELECT * FROM titles ORDER BY name COLLATE NOCASE")]
        runs = [dict(r) for r in db.execute("SELECT id,started_at,finished_at,status,entries,source FROM runs ORDER BY id DESC LIMIT 30")]
    by_title = defaultdict(list)
    for row in current:
        by_title[(row["kind"], row["id"])].append(row)
    live = {(r["kind"], r["id"], r["provider"], r["row"]) for r in feed["titles"]}
    output = []
    for title in titles:
        rows = by_title[(title["kind"], title["external_id"])]
        grouped = defaultdict(list)
        for row in rows:
            grouped[row["provider"]].append(row)
        for (title_id, provider), offer in offers.items():
            if title_id == title["id"]:
                grouped.setdefault(provider, [])
        services = []
        for provider, provider_rows in sorted(grouped.items()):
            offer = offers.get((title["id"], provider), {})
            reasons = set()
            eligible = False
            for row in provider_rows:
                key = identity(row)
                reasons.update(issues[key])
                reasons.update(clean(reason, 250) for reason in listing_issues(row))
                if key in hidden:
                    reasons.add("Hidden by an existing catalogue rule")
                valid = eligible_listing(row, accepted["source"], blocked) and key not in hidden
                eligible |= valid
                if not valid and not reasons:
                    reasons.add("Independent metadata or subscription evidence required")
            if not provider_rows:
                reasons.add("No evidence in the current accepted library; historical record only")
            services.append({"provider": provider, "eligible": eligible,
                "onTv": any(identity(r) in live for r in provider_rows),
                "sections": sorted({r["row"] for r in provider_rows}),
                "reasons": sorted(reasons), "source": clean(offer.get("source"), 180),
                "observedAt": clean(offer.get("observed_at"), 50),
                "link": url(offer.get("url"), PROVIDERS.get(provider, set()))})
        primary = next((r for r in rows if r.get("_metadata_tmdb_id")), rows[0] if rows else {})
        languages = sorted({clean(language, 15) for r in rows for language in (r.get("languages") or [r.get("language")]) if language})
        if not languages and title["original_language"]:
            languages = [clean(title["original_language"], 15)]
        rating = primary.get("rating") or ratings.get(title["id"])
        try:
            rating = float(rating) if rating is not None else None
        except (TypeError, ValueError):
            rating = None
        if rating is not None and not 0 <= rating <= 10:
            rating = None
        output.append({"id": clean(title["external_id"], 100), "kind": title["kind"],
            "title": clean(primary.get("title") or title["name"], 200), "year": clean(title["year"], 12),
            "languages": languages, "rating": rating, "summary": clean(primary.get("summary") or title["summary"], 700),
            "poster": url(primary.get("poster"), ART_HOSTS), "background": url(primary.get("background"), ART_HOSTS),
            "current": bool(rows), "services": services})
    result = {"version": 1, "region": "IN", "generatedAt": now,
        "acceptedAt": accepted["finished_at"], "acceptedRun": accepted["id"],
        "feedChecksum": hashlib.sha256(json.dumps(feed, sort_keys=True).encode()).hexdigest(),
        "source": clean(accepted["source"], 180), "titles": output,
        "runs": [{"id": r["id"], "startedAt": r["started_at"], "finishedAt": r["finished_at"],
            "status": clean(r["status"], 30), "entries": r["entries"], "source": clean(r["source"], 180)} for r in runs]}
    payload = json.dumps(result, ensure_ascii=False, allow_nan=False).encode()
    if len(payload) > MAX_BYTES or PRIVATE.search(payload.decode()):
        raise ValueError("Inspection export failed the size/privacy guard")
    return payload


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--db", required=True, type=Path)
    parser.add_argument("--feed", type=Path, help="Actual deployed public feed, for offline diagnostics")
    parser.add_argument("--output", required=True, type=Path)
    parser.add_argument("--upload", action="store_true")
    args = parser.parse_args()
    if args.feed:
        feed = json.loads(args.feed.read_bytes())
    else:
        with urlopen(Request(FEED, headers={"User-Agent": "SweepTV-private-library/1"}), timeout=30) as response:
            raw = response.read(512 * 1024 + 1)
        if len(raw) > 512 * 1024:
            raise ValueError("Public feed exceeds its size budget")
        feed = json.loads(raw)
    payload = export(args.db, feed)
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_bytes(payload)
    if args.upload:
        token = os.environ.get("SWEEP_REVIEW_SITE_TOKEN", "")
        if not token:
            raise ValueError("Private inspection site secret is not configured")
        request = Request(SITE + "/api/ingest", data=payload, method="POST", headers={
            "Content-Type": "application/json", "OAI-Sites-Authorization": "Bearer " + token})
        # Do not follow redirects with service credentials to another origin.
        from urllib.request import build_opener, HTTPRedirectHandler
        class NoRedirect(HTTPRedirectHandler):
            def redirect_request(self, *args, **kwargs):
                return None
        with build_opener(NoRedirect()).open(request, timeout=60) as response:
            result = json.loads(response.read(4096))
        if not result.get("ok"):
            raise ValueError("Private site did not accept the snapshot")
        print(f"Private inspection snapshot synced: {len(json.loads(payload)['titles'])} distinct titles")
    else:
        print(f"Sanitized inspection export: {len(json.loads(payload)['titles'])} distinct titles")


if __name__ == "__main__":
    main()

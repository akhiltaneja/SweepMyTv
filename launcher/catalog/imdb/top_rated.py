"""Join the dated IMDb charts to publishable India offers in the full library."""
import json
from pathlib import Path
import re
import sys
from importlib import import_module

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent / "admin"))
from catalog_admin import overview
sys.path.insert(0, str(HERE.parent / "cloud"))
published_snapshot = import_module("prepare-public").published_snapshot


CHART_SOURCES = {
    "chart.json": "https://www.imdb.com/chart/top/",
    "chart-india.json": "https://www.imdb.com/india/top-rated-indian-movies/",
    "chart-tv.json": "https://www.imdb.com/chart/toptv/",
}


def chart_snapshot(name="chart.json"):
    chart = json.loads((HERE / name).read_text())
    ids = chart["ids"]
    if (chart["source"] != CHART_SOURCES[name] or len(ids) != 250
            or len(set(ids)) != 250 or not all(re.fullmatch(r"tt[0-9]{7,12}", key) for key in ids)):
        raise ValueError("Expected the complete ordered IMDb Top 250 chart")
    return chart


def select_offers(chart, library, portraits, kind="movie"):
    ranks = {key: i for i, key in enumerate(chart["ids"], 1)}
    offers = {}
    for row in library:
        key = (row["provider"], row["id"])
        if (row["kind"] != kind or row["id"] not in ranks or key in offers
                or not row["eligible"] or (row.get("section_edit") or {}).get("hidden")):
            continue
        # Only public TV fields survive. Never export review notes or source metadata.
        public = json.loads(published_snapshot({"version": 1, "region": "IN", "titles": [row]}))["titles"][0]
        allowed = ("id", "kind", "title", "provider", "row", "language", "languages",
                   "year", "summary", "cast", "rating", "poster", "link")
        item = {field: public[field] for field in allowed if field in public}
        item["rank"] = ranks[row["id"]]
        art = portraits.get(key, {})
        if art.get("sha256"):
            item["portrait"] = {k: art[k] for k in ("sha256", "width", "height")}
        offers[key] = item
    return {"version": 1, "region": "IN", "chart_date": chart["checked"],
            "titles": sorted(offers.values(), key=lambda r: (r["rank"], r["provider"]))}


def chart_payload(db, records):
    library = overview(db)["titles"]
    shelf = select_offers(chart_snapshot(), library, records)
    india = select_offers(chart_snapshot("chart-india.json"),
                          [row for row in library if row["language"] == "hi"], records)
    shelf["india_chart_date"] = india["chart_date"]
    shelf["hindi_titles"] = india["titles"]
    tv = select_offers(chart_snapshot("chart-tv.json"), library, records, kind="tv")
    shelf["tv_chart_date"] = tv["chart_date"]
    shelf["tv_titles"] = tv["titles"]
    return json.dumps(shelf, ensure_ascii=False, separators=(",", ":")).encode()

"""Verify popular Sony LIV shows and films from its public India catalogue pages."""

from concurrent.futures import ThreadPoolExecutor
from datetime import date
from html import unescape
import re
from urllib.parse import urlsplit

from apple_catalog import fetch
from metadata_check import IMDB, artwork, title_key

ORIGIN = "https://www.sonyliv.com"
ORIGINALS = ORIGIN + "/custompage/originals-7851"
LISTINGS = (ORIGINALS, ORIGIN + "/custompage/originals-5193", ORIGIN + "/custompage/premium-2264")
# Public movie links observed on Sony LIV India Premium, 20 November 2026.
# Regional listing pages differ by location; every seed still passes the normal title checks.
REGIONAL_PATHS = (
    '/movies/pani-1090428925',
    '/movies/pani-1590013158',
    '/movies/bougainvillea-malayalam-1500006258',
    '/movies/sisu-1090467614',
    '/movies/resident-evil-the-final-chapter-1590013149',
    '/movies/spider-man-into-the-spider-verse-1590013148',
    '/movies/bahubali-2-the-conclusion-1000007714',
    '/movies/piku-1000007677',
    '/movies/mumbai-express-1500004267',
    '/movies/the-pope-s-exorcist-1500005989',
    '/movies/whitney-houston-i-wanna-dance-with-somebody-1000274403',
    '/movies/seven-pounds-1500005525',
    '/movies/the-longest-yard-2005-1500005531',
    '/movies/bodies-bodies-bodies-1500005510',
    '/movies/bicentennial-man-1500005527',
    '/movies/my-best-friend-s-wedding-1997-1500005526',
    '/movies/the-book-of-eli-1500005528',
    '/movies/big-fish-1500005530',
    '/movies/where-the-crawdads-sing-1500005481',
    '/movies/the-karate-kid-2010-1000257948',
    '/movies/bullet-train-1500005328',
    '/movies/the-fabelmans-1000231194',
    '/movies/american-underdog-1000225580',
    '/movies/spider-man-no-way-home-1000224331',
)
TITLE_PATH = re.compile(r"/(?:movies|shows)/[a-zA-Z0-9_-]+-[0-9]{10}")
TITLE_LINK = re.compile(r'href="(' + TITLE_PATH.pattern + r')"')
CANONICAL = re.compile(r'<link\b[^>]*\brel="canonical"\s+href="([^"]+)"')
HEADING = re.compile(r"<h1\b[^>]*>([^<]+)</h1>")
YEAR = re.compile(r'class="contentMetadata"><span class="separator">•</span>((?:19|20)[0-9]{2})</div>')
RATING = re.compile(r'class="contentMetadata">IMDb ([0-9.]+)</div>')
POOL_SIZE = 120
MAX_LINKS = 160
CONCURRENCY = 5


def available_page(url):
    page = fetch(url)
    return page if page[0] and page[1] else fetch(url)


def title_page(url):
    path = urlsplit(url).path
    if not TITLE_PATH.fullmatch(path) or url != ORIGIN + path:
        return None
    body, final = available_page(url)
    canonical = CANONICAL.search(body)
    heading = HEADING.search(body)
    if final != url or not canonical or canonical[1] != url or not heading:
        return None
    metadata = body[heading.end():heading.end() + 2000]
    year = YEAR.search(metadata)
    rating = RATING.search(metadata)
    name = unescape(heading[1]).strip()
    if year:
        # Sony sometimes repeats the release year in its display title, e.g. Film (1997).
        name = re.sub(r"\s+\(" + year[1] + r"\)$", "", name).strip()
    return (name, int(year[1]), rating[1] if rating else "") if title_key(name) and year else None


def included(availability):
    india = availability.get("results", {}).get("IN", {})
    return any(offer.get("provider_name") == "Sony Liv" for offer in india.get("flatrate", []))


def make_candidate(url, request, rating_lookup, today):
    page = title_page(url)
    if not page:
        return None
    name, year, score = page
    kind = "movie" if "/movies/" in url else "tv"
    date_key = "release_date" if kind == "movie" else "first_air_date"
    names = ("title", "original_title") if kind == "movie" else ("name", "original_name")
    matches = request(f"/search/{kind}", query=name, include_adult="false").get("results", [])
    matches = [item for item in matches if type(item.get("id")) is int
               and str(item.get(date_key, ""))[:4] == str(year)
               and title_key(name) in {title_key(item.get(field)) for field in names}]
    if len(matches) != 1:
        return None
    tmdb_id = matches[0]["id"]
    detail = request(f"/{kind}/{tmdb_id}", append_to_response="external_ids,credits,watch/providers")
    imdb = detail.get("external_ids", {}).get("imdb_id")
    language = detail.get("original_language", "")
    summary = (detail.get("overview") or "").strip()
    poster = artwork(detail.get("poster_path"), "w780")
    if (detail.get("id") != tmdb_id or not included(detail.get("watch/providers", {})) or not isinstance(imdb, str)
            or not IMDB.fullmatch(imdb) or not re.fullmatch(r"[a-z]{2}", language) or not poster or not summary):
        return None
    try:
        released = date.fromisoformat(detail[date_key])
        rating = float(score or rating_lookup(kind, imdb))
    except (KeyError, TypeError, ValueError):
        return None
    if released.year != year or released > today or not 6 <= rating <= 10:
        return None
    cast = [member.get("name", "") for member in detail.get("credits", {}).get("cast", [])[:5]]
    return {"id": imdb, "kind": kind, "title": name, "row": "provider", "provider": "sony-liv",
            "language": language, "link": url, "year": str(year), "released": released.isoformat(),
            "summary": summary[:1600], "cast": ", ".join(name for name in cast if name), "poster": poster,
            "background": artwork(detail.get("backdrop_path"), "w1280"), "rating": rating,
            "_sony_original": True, "_metadata_tmdb_id": tmdb_id}


def discover(today, request, rating_lookup, known=()):
    # The Originals rails overlap, but each exposes popular titles absent from the other.
    # Premium adds licensed films; this legacy marker means a verified Sony entry, not ownership.
    with ThreadPoolExecutor(max_workers=len(LISTINGS)) as pool:
        pages = list(pool.map(available_page, LISTINGS))
    links = {}
    for expected, (body, final) in zip(LISTINGS, pages):
        if final == expected:
            for path in TITLE_LINK.findall(body):
                links.setdefault(ORIGIN + path, None)
    if not links:
        raise ValueError("Sony LIV's public catalogue pages were unavailable")
    for path in REGIONAL_PATHS:
        links.setdefault(ORIGIN + path, None)
    known_links = {row["link"] for row in known if row.get("_sony_original")}
    links = [url for url in links if url not in known_links][:MAX_LINKS]

    def match(url):
        try:
            return make_candidate(url, request, rating_lookup, today)
        except RuntimeError:
            return None

    rows = {}
    with ThreadPoolExecutor(max_workers=CONCURRENCY) as pool:
        for offset in range(0, len(links), CONCURRENCY):
            for row in pool.map(match, links[offset:offset + CONCURRENCY]):
                if row:
                    rows.setdefault((row["kind"], row["id"]), row)
            if len(rows) >= POOL_SIZE:
                break
    return list(rows.values())[:POOL_SIZE]


def verify_pool(rows, request):
    def verify(row):
        if row.get("_tmdb_discovery"):
            from watch_links import verify_regional_offer
            try:valid=verify_regional_offer(row,request)
            except (OSError,RuntimeError,ValueError):valid=False
            return dict(row, _sony_access="included" if valid else "unconfirmed")
        page = title_page(row["link"])
        tmdb_id = row.get("_metadata_tmdb_id")
        valid = False
        if page and title_key(page[0]) == title_key(row["title"]) and str(page[1]) == row.get("year") and tmdb_id:
            try:
                info = request(f"/{row['kind']}/{tmdb_id}/watch/providers")
                valid = info.get("id") == tmdb_id and included(info)
            except RuntimeError:
                pass
        return dict(row, _sony_access="included" if valid else "unconfirmed")

    with ThreadPoolExecutor(max_workers=CONCURRENCY) as pool:
        checked = iter(pool.map(verify, (row for row in rows if row.get("_sony_original"))))
        return [next(checked) if row.get("_sony_original") else row for row in rows]

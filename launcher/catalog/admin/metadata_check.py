"""Match private recommendations to a canonical title before copying synopsis and cast."""

from concurrent.futures import ThreadPoolExecutor
import os
from pathlib import Path
import re
import runpy
import subprocess
import unicodedata
from urllib.parse import urlsplit

PILOT = Path(__file__).resolve().parents[1] / "pilot-english.py"
IMDB = re.compile(r"tt[0-9]{1,12}")
IMAGE = re.compile(r"/[A-Za-z0-9_.-]+\.(?:jpg|jpeg|png|webp)")


def request_from_config():
    credential = os.environ.get("SWEEP_TMDB_TOKEN", "").strip()
    if not credential:
        try:
            result = subprocess.run(
                ["security", "find-generic-password", "-s", "Sweep TV Catalog TMDB",
                 "-a", os.environ.get("USER", ""), "-w"],
                capture_output=True, text=True, timeout=10)
            credential = result.stdout.strip() if result.returncode == 0 else ""
        except (OSError, subprocess.TimeoutExpired):
            pass
    if not re.fullmatch(r"[A-Za-z0-9_.-]{12,2048}", credential):
        raise ValueError("Metadata verification requires the private catalog TMDB credential")
    tmdb = runpy.run_path(str(PILOT))["tmdb"]
    return lambda path, **params: tmdb(credential, path, **params)


def title_key(name):
    if not isinstance(name, str):
        return ""
    text = unicodedata.normalize("NFKC", name).casefold()
    return "".join(char for char in text if char.isalnum())


def canonical_title(request, key):
    kind, imdb = key
    matches = request(f"/find/{imdb}", external_source="imdb_id").get(f"{kind}_results", [])
    if len(matches) != 1 or type(matches[0].get("id")) is not int:
        return {}
    languages = ["en", "null"]
    original = matches[0].get("original_language")
    if isinstance(original, str) and re.fullmatch(r"[a-z]{2}", original) and original not in languages:
        languages.append(original)
    detail = request(f"/{kind}/{matches[0]['id']}", append_to_response="external_ids,credits,images",
                     include_image_language=",".join(languages))
    if detail.get("external_ids", {}).get("imdb_id") != imdb or detail.get("id") != matches[0]["id"]:
        return {}
    return detail


def matches_artwork(row, detail):
    for field, group, default in (("poster", "posters", "poster_path"),
                                  ("background", "backdrops", "backdrop_path")):
        url = urlsplit(row[field])
        if url.hostname != "image.tmdb.org":
            continue
        path = "/" + url.path.rsplit("/", 1)[-1]
        images = detail.get("images", {}).get(group, [])
        if path == detail.get(default) or any(path == image.get("file_path") for image in images):
            return True
    return False


def artwork(path, size):
    return "https://image.tmdb.org/t/p/" + size + path if isinstance(path, str) and IMAGE.fullmatch(path) else ""


def alternate_artwork(detail, group, primary, language):
    """One distinct, language-tagged image from the independently matched title.

    Language tags favour artwork with lettering, but are not OCR verification.
    Text-free/unknown-language images and unsuitable dimensions are skipped.
    """
    languages = {"en"}
    if isinstance(language, str) and re.fullmatch(r"[a-z]{2}", language):
        languages.add(language)
    candidates = []
    for image in detail.get("images", {}).get(group, []):
        if not isinstance(image, dict) or image.get("iso_639_1") not in languages:
            continue
        path, width, height = (image.get(key) for key in ("file_path", "width", "height"))
        if not artwork(path, "w780") or path == primary:
            continue
        if type(width) is not int or type(height) is not int or height <= 0:
            continue
        ratio = width / height
        if group == "posters":
            if width < 500 or not 0.55 <= ratio <= 0.8:
                continue
        elif width < 780 or not 1.5 <= ratio <= 2.0:
            continue
        votes = image.get("vote_count", 0)
        score = image.get("vote_average", 0)
        votes = votes if type(votes) is int and votes >= 0 else 0
        score = score if type(score) in (int, float) and 0 <= score <= 10 else 0
        candidates.append((image.get("iso_639_1") == "en", votes > 0, score, votes, width, path))
    if not candidates:
        return ""
    path = max(candidates)[-1]
    return artwork(path, "w780" if group == "posters" else "w1280")


def verify_rows(rows, request):
    keys = sorted({(row["kind"], row["id"]) for row in rows if row["link"] and IMDB.fullmatch(row["id"])})

    def check(key):
        try:
            return canonical_title(request, key)
        except RuntimeError:
            return None

    with ThreadPoolExecutor(max_workers=6) as pool:
        canonical = dict(zip(keys, pool.map(check, keys)))
    if keys and all(match is None for match in canonical.values()):
        raise RuntimeError("TMDB was unreachable for the entire catalog")
    offers = {}
    for row in rows:
        if row["link"]:
            link = urlsplit(row["link"])
            key = (row["provider"], link.path.rstrip("/").rsplit("/", 1)[-1])
            offers.setdefault(key, set()).add((row["kind"], row["id"]))
    verified = []
    for source in rows:
        row = dict(source)
        row.pop("_metadata_issue", None)
        row.pop("_metadata_tmdb_id", None)
        row.pop("_portrait_final_season", None)
        row.pop("poster_alt", None)
        row.pop("background_alt", None)
        key = row["kind"], row["id"]
        result = canonical.get(key, {})
        detail = result or {}
        names = {title_key(detail.get(field)) for field in ("title", "original_title", "name", "original_name")}
        link = urlsplit(row["link"])
        offer_key = (row["provider"], link.path.rstrip("/").rsplit("/", 1)[-1])
        poster = artwork(detail.get("poster_path"), "w780")
        synopsis = (detail.get("overview") or "").strip()
        if len(offers.get(offer_key, ())) > 1:
            row["_metadata_issue"] = "Provider link is assigned to multiple title identities"
        elif result is None:
            row["_metadata_issue"] = "TMDB title check unavailable"
        elif not detail:
            row["_metadata_issue"] = "No independently matched title ID"
        elif title_key(row["title"]) not in names - {""}:
            row["_metadata_issue"] = "Chart title disagrees with the matched title ID"
        elif not matches_artwork(row, detail):
            row["_metadata_issue"] = "Chart artwork does not corroborate the matched title ID"
        elif not synopsis or not poster:
            row["_metadata_issue"] = "Matched title is missing a synopsis or portrait"
        else:
            cast = [entry.get("name") for entry in detail.get("credits", {}).get("cast", [])[:5]]
            if row["kind"] == "tv" and detail.get("status") in ("Ended", "Canceled"):
                seasons = [s.get("season_number") for s in detail.get("seasons", []) if isinstance(s, dict)]
                regular = [n for n in seasons if type(n) is int and n > 0]
                if regular and max(regular) == detail.get("number_of_seasons"):
                    row["_portrait_final_season"] = max(regular)
            # Retain a chart image only when the canonical gallery independently
            # matches this exact work, orientation and path.
            if row.pop("_streamradar_art", False):
                for field, group, primary, saved in (
                    ("poster", "posters", "poster_path", "_stream_poster"),
                    ("background", "backdrops", "backdrop_path", "_stream_banner"),
                ):
                    row.pop(saved, None)
                    url = urlsplit(row.get(field, ""))
                    path = "/" + url.path.rsplit("/", 1)[-1]
                    paths = [image.get("file_path") for image in detail.get("images", {}).get(group, [])]
                    if url.hostname == "image.tmdb.org" and (path == detail.get(primary) or path in paths):
                        row[saved] = path
            row.update(_metadata_tmdb_id=detail["id"], summary=synopsis[:1600],
                       cast=", ".join(name for name in cast if isinstance(name, str)),
                       poster=poster, background=artwork(detail.get("backdrop_path"), "w1280"))
            language = detail.get("original_language", row.get("language", ""))
            codes = detail.get("languages", []) if row["kind"] == "tv" else []
            if not isinstance(codes, list):
                codes = []
            codes = [code for code in codes if isinstance(code, str) and re.fullmatch(r"[a-z]{2}", code) and code != "xx"]
            if isinstance(language, str) and re.fullmatch(r"[a-z]{2}", language) and language != "xx":
                row["language"] = language
                codes.append(language)
            row["languages"] = sorted(set(codes))[:16]
            released = detail.get("first_air_date" if row["kind"] == "tv" else "release_date", "")
            if isinstance(released, str) and re.fullmatch(r"[0-9]{4}-[0-9]{2}-[0-9]{2}", released):
                row["released"] = released
                row["year"] = released[:4]
            for field, group, primary in (("poster_alt", "posters", "poster_path"),
                                          ("background_alt", "backdrops", "backdrop_path")):
                alternate = alternate_artwork(detail, group, detail.get(primary), language)
                if alternate:
                    row[field] = alternate
        verified.append(row)
    return verified

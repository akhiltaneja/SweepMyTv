# TMDB recommendations restored

Requested 2026-11-02; build `1.2.4-base-f1.3` (code 40).
Adds a Recommended for you row below F1, before the app-published channels.
The original Talkies layout, time-of-day background, Continue Watching controls,
F1, and existing Home mapping are retained.

The earlier local recommendation engine is reused. It combines movie and series
picks from both regional TMDB catalog tabs, across installed streaming providers
(including Prime Video, in addition to Apple TV, Netflix and JioHotstar). Regional
subscription availability and installed-app checks are inherited from Trending.
Up to 12 unique movie/series IDs are ranked; provider quotas keep variety. Local
recent activity influences provider/genre ranking when a catalog title matches,
and matching recent titles are omitted. No streaming-account profile is accessed.
The recommendation ranking does not upload viewing history.

Cards show existing catalog artwork, title and provider. OK opens year, synopsis,
selection reason, explicitly labelled TMDB rating and an Open [app] action. That
action opens the provider app; it does not claim to deep-link to the exact title.
TMDB/JustWatch attribution appears beside the row and in details. No sharpening,
full-screen banner, or dock-specific recommendation shelf is reintroduced.

Talkies settings → Recommendations switches the row between Shown and Hidden.
Without a key or eligible cached titles, the row is omitted. Older catalog caches
still load; optional synopsis/year/rating fields are added on the next successful
refresh. The cache version change requests a refresh using the configured key;
requests and downloads stay on the existing background worker and refresh limits.

References:
- https://developer.themoviedb.org/reference/discover-movie
- https://developer.themoviedb.org/reference/discover-tv
- https://developer.themoviedb.org/reference/movie-watch-providers

Validation is recorded in `dist/tmdb-recommendations-validation.json`.


## English discovery, new releases and portrait cards (code 43)

Build `1.2.4-base-f1.6` adds separate Recommended for you and New releases rows,
both with 2:3 poster cards (140 × 210 dp) and independent Shown/Hidden settings.
They follow F1 and precede app-published channels. The card layout, scroll offsets,
All apps placement, focus and Back handling account for the taller rows.
500 px TMDB posters are decoded to the focused TV card size to bound memory use.
If a poster is missing, landscape art is letterboxed rather than stretched tall.

The catalog adds a dedicated English discovery feed, using original_language=en,
and actual weekly TMDB trending film/TV candidates. Each candidate still must
have regional subscription availability on an installed app. English discovery
is independent of the original top-tab Picks languages filter. Ranking boosts
verified weekly trends and recent debuts, while retaining local genre/provider
affinity and filtering recently watched titles. Each row reserves up to six of
its twelve slots for available English titles, with provider diversity among the
remaining selections. A quota cannot remove the English representation.

New releases uses movie primary release dates and TV first-air dates from the
last 90 days. It excludes future, missing and older dates; a new episode does not
make a long-running series a new launch. The row says Premiered [date] and does
not claim the date a service added it. English-specific and global queries are
combined. Rows prefer distinct titles; shared entries are allowed only when
needed to populate a small new-release pool or keep English represented there.

Extra catalog tabs and release/trending metadata are cached alongside the existing
TMDB cache. Artwork downloads are shared by filename across overlapping feeds.
The original Continue/Trending/New in India tabs, full time-of-day theme, F1,
YouTube-off Continue and title-art preferences are retained.

Official API references:
- https://developer.themoviedb.org/reference/trending-movies
- https://developer.themoviedb.org/reference/trending-tv
- https://developer.themoviedb.org/reference/discover-tv
- https://developer.themoviedb.org/reference/discover-movie

Validation: `dist/portrait-discovery-validation.json`.

The initial code-42 TV refresh hit a transient TLS reset. Code 43 retries transient API/network errors up to three attempts with short backoff; permanent authentication/client errors are not retried. Existing catalog data stays visible during a refresh.


## Provider coverage during rotation, Sweep TV 1.3.0-sweep.158

A contiguous slice of the combined ranking could exclude providers before the final provider quotas ran, especially under a single-language filter. The rotating candidate window now groups candidates by provider, rotates each provider’s ranked titles, and takes turns across providers within the existing language allocation. It does not duplicate scarce titles or add titles outside the selected languages or eligible apps. Remaining providers fill unused places when a provider has fewer candidates. Editorial pins retain their existing priority.

Regression coverage exercises 48 consecutive six-hour windows with the live Hindi catalogue proportions (SonyLIV 17, ZEE5 15, JioHotstar 7, Netflix 5), a one-title provider against a larger SonyLIV pool, and SonyLIV as the only eligible provider. Actual device cache and installation checks remain separate.


## Our Recommendations, Sweep TV 1.3.0-sweep.186

The row rotates up to 16 distinct films and series in six-hour windows. Each
title needs a known debut date between today and three calendar years ago,
inclusive, and still has to meet the active profile's language, app and rating
settings. A smaller eligible pool produces a shorter row.

## App recommendations, Sweep TV 1.3.0-sweep.188

Each app row has up to 12 distinct titles. It leads with debuts from the last
90 days, then fills with titles from the past two years and the preceding
year. Each group puts titles with a
trending signal first and orders the rest by release date, then rating. When a
row has fewer than 12 recent titles, Sweep checks any cached fallback available
for that app. Older titles fill remaining slots. Six-hour rotation selects
among titles of equal priority when a group has more titles than slots.

## Home carousel

The top Home carousel contains Continue Watching entries, Trending titles, then Recently Released titles. Right moves through the three sections and wraps to the first Continue Watching title. Left traverses the same carousel in reverse. The highlighted tab follows the current card. Empty or disabled sections are skipped.

Trending and Recently Released rotate in six-hour local windows. Trending leads with charting titles released within the last 365 days, then fills with other recent recommendations. When room remains, it can include up to three older chart titles, with at least three recent titles for each older one. Recently Released uses dated releases from the past 90 days, and each title appears in only one of the two discovery tabs per rotation. Continue Watching follows the apps’ playback history.

While the top of Home is on screen, the carousel advances one title every 20 seconds, including while a card or tab has focus. Remote input restarts the timer. Focus follows the next card when browsing the reel. Continue Watching uses the device's resume entries and applies the selected app and language filters.

## Minimum IMDb rating

Settings → Content settings → Minimum IMDb rating starts at 6+. Choose Any rating or a minimum from 5+ through 10+. The setting applies to IMDb scores in the discovery carousel, recommendation rows and IMDb Top Rated. The published Sweep feed currently starts at 6.0, so a lower setting can show lower-scored titles when a source supplies them.

### IMDb Top Rated

The regional publisher joins the ordered movie IDs in `catalog/imdb/chart.json` against eligible offers in the full India library on each catalogue publication. The chart verification date travels with the offers. To update membership, replace the ordered 250 IDs and date together after checking IMDb’s movie chart. The publisher rejects incomplete lists and duplicate IDs.

Home checks installed, visible providers and the viewer’s content languages before deduplicating films. The first eligible film retains its original chart rank. Visible chart cards and the open details panel can upgrade a small regional preview using the same catalogue poster at TMDB’s 780 px width. The loader reuses shared artwork first and holds at most 12 MiB of additional poster files in the app cache. The section can be hidden in Home content settings.

When Hindi is selected, IMDb Top Rated adds eligible Hindi originals from the ranked India chart in `catalog/imdb/chart-india.json`. Global ranks appear first. Indian chart ranks appear as “on IMDb India”. Provider, language and rating filters apply before duplicate offers are removed.

IMDb Top TV Shows uses the ordered series IDs in `catalog/imdb/chart-tv.json`. Your provider, language and minimum rating settings apply. The row has its own visibility switch in Content settings.

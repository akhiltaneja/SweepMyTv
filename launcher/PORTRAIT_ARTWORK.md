# Portrait artwork consistency

## Continue Watching card rule, Sweep TV 1.3.0-sweep.169

Compact Continue Watching cards require portrait-oriented artwork. The renderer
checks the decoded dimensions even when a provider or cached record calls the
image a poster. A valid poster fills the compact role. If a poster is unavailable,
the compact card shows its title, provider and progress. Landscape art can appear
when the card expands. The renderer applies this rule on every size change.

Sweep TV looks up missing posters using a provider and title match. A small set
of confirmed show identities covers titles missing from the rotating catalogue.
The Grand Tour has two editions with the same title. Sweep TV can use its 2026
poster when the Prime Video identifier or a known cover verifies the edition.

## Original artwork matching, build 67

Continue Watching, Recommended for you and New releases validate the actual image
orientation before treating a file as a portrait poster. The name of the provider
field, cached role or filename is not proof that the image is portrait. Landscape
fallbacks in portrait slots are contained rather than cropped. Image header sizes
are cached by path, modification time and byte length to avoid repeatedly reading
them during remote navigation. The cache is bounded to 128 entries.

For episodic Continue Watching entries, title lookup uses TMDB's TV search endpoint,
matching exact title/original-title only. If 2–4 same-named series remain, a watched
season of 2 or above can rule out series with too few seasons. Every candidate must
have a verified positive season count, and exactly one must support the watched
season. Ambiguous or incomplete metadata never selects a show by popularity.
There are no hardcoded Modern Family or other show IDs.

Unresolved artwork caches from the previous matching rules are retried once with
the new matching version rather than waiting through the old failure backoff.
Complete current artwork remains cached. Successful catalog caches record the
matched ID and matching state locally; no API key or playback link is logged.
The existing source quality, YouTube choice, language-independent Continue
Watching list, resume data and provider-specific Apple episode-scene guard stay
in place. No new permission, cleanup or remote mapping is introduced.

Physical-TV validation is required in addition to the role-selection and title
matching tests. Source files: HomeActivity.java, ArtworkAssets.java, TitleArtwork.java.

References:
- https://developer.themoviedb.org/reference/search-tv
- https://developer.themoviedb.org/reference/tv-series-details
- https://developer.themoviedb.org/reference/tv-series-images

## Optional catalogue artwork, Sweep TV 1.3.0-sweep.157

The producer can publish `poster_alt` and `background_alt`, at most one of each,
from the same independently matched TMDB title. Candidates must have suitable
dimensions and an English or original-language tag. This favours lettered art;
the language tag does not prove text readability. Unavailable or unsuitable
alternates are omitted without removing an otherwise eligible title. Ratings,
provider availability and title identity keep their existing checks.

The hosted-feed reader ignores these optional fields on older launcher versions.
The new reader chooses between cached variants with a random device-local seed
and the six-hour recommendation window. A title has the same choice across its
rows. Choices remain stable within the window, including when an alternate
finishes downloading. A new launcher process can choose a different variant.
An evicted or invalid alternate falls back to the primary image.

All primary portraits and backgrounds download before optional images. At most
96 unique optional images are considered per refresh, in shelf/provider order.
Optional files live in a separate directory, pruned during warming to 128 files
and 48 MiB, independently of primary art and the existing decoded bitmap cache.
No timer swaps images under the remote's focus. Artwork rotation does not change
release dates, the recommendation identity, or the Recently released category.
No impression/click tracking or user data upload is introduced. Rotation alone
does not establish which picture a person prefers.

## Profile choices and scrolling in .213

Hold OK on a recommendation and choose **Remove from recommendations**.
To undo it, go to **Content settings → Hidden titles** and select the title.
This affects the active Sweep profile on this TV. Actual Continue Watching
entries still use **Remove from Continue**, independently of recommendations.

**Change poster** switches between two locally available portrait variants.
A manual choice overrides automatic rotation for that profile. If the preferred
file is evicted, an available portrait can stand in until it returns. Clearing
the image cache leaves the profile choices intact. Clearing app data removes them.

Visible reels prepare up to two adjacent posters on either side. With a 1 MiB
cache and at least 96 MiB available, only the focused reel prepares one per
side. The launcher stops speculative decoding on a memory trim. Network chart
upgrades still require visible cards. Replacing a preview keeps its image up
until the same title's new poster decodes. Recycled cards clear unrelated art.

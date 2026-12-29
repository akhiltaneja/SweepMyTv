# One Sweep TV release

From .206, Home checks official Sweep TV releases at most once every six hours
after a successful check. The bell and **Settings → System** offer verified
updates. Android 12 and later expose an opt-in automatic install switch.
Android controls install-source access and any installer confirmation. Earlier
public builds need one manual upgrade to receive this flow.

Upstream checks, source review, integration and tests happen on the maintenance
computer. Compatible changes ship in the signed Sweep TV package.

`app/src/main/assets/sweep-release.json` is the bundled release record. Keep its
version and version code equal to `app/build.gradle`. Its notes describe the
actual changes in this release. Included components retain original source and
license credits; do not invent upstream versions for unpinned adaptations.

Before each TV release:

1. Check official upstream releases here. For each directly adapted component,
   review changes against its pinned source. Add further versioned dependencies
   to the review inventory and release notes as they are integrated.
2. Port applicable maintenance changes while preserving Sweep TV's interface,
   profiles, settings and artwork behavior. Keep licenses and rollback artifacts.
3. Update source locks and hashes only after review. Record the actual scope:
   newly merged changes, unchanged reviewed components, and deferred changes.
4. Update the single Sweep TV version and bundled release notes. Run the online
   upstream gate, relevant Android tests, release build and lint. Package the APK,
   exact source, release JSON/notes, verification report and checksums together.
5. Install the signed Sweep TV bundle and verify actual-TV behavior, package state,
   accessibility, grants and the TMDB key. Avoid interrupting playback.
6. New cleanup rules, permissions, TV services and remote mappings still require
   approval. The user's paused physical volume-hold work stays paused.

The CleanYourTV lock is reviewed through v3.4.0, commit
`fc148d5a9707b30e8f49f489625947421740dc55` (10 November 2026). ServiceRepair is
byte-identical at v3.2.0 and v3.4.0; the existing Sweep TV adaptation is retained.
This is a shared-component review, not an import of all upstream launcher themes,
addons or cleanup rules. The bundled component notes state that scope explicitly.

Talkies v1.3.0, commit `7559a35fdc8eeb973e60fd8e5e992a5994dd858a`, was
reviewed on 13 November 2026. Sweep TV adapted the single playback-state read
from `25706c5934c7` and the package-change tracking from `17f389802f34`.
The reconnect portion of `280c5ba5916a` adds an artwork reread to Sweep TV's
existing startup retries. The upstream UI, remote behavior and device-specific
settings are outside these adaptations. Talkies source remains credited under MIT.
The Sweep TV AQI update (1.3.0-sweep.41) rechecked this same stable Talkies release
and the same CleanYourTV v3.4.0 lock. The settings update (1.3.0-sweep.42)
and the home header update (1.3.0-sweep.43) confirmed the same stable releases.
The screensaver update (1.3.0-sweep.44) rechecked those same releases.
These changes are local to Sweep TV.
The All apps shortcut (1.3.0-sweep.45) reviewed Talkies v1.3.0's Home gesture
at the pinned commit above. Sweep TV uses event timestamps with its existing
Home mapping and opens its own All apps popup. CleanYourTV remains at v3.4.0.
The icon grid and header widget updates (1.3.0-sweep.46 and 1.3.0-sweep.47)
rechecked the same pinned releases. The shelf caption update (1.3.0-sweep.48)
and the compact header controls update (1.3.0-sweep.49) use the same reviewed upstream versions.
The app drawer updates (1.3.0-sweep.50 and 1.3.0-sweep.51) keep those upstream versions.
The branding update (1.3.0-sweep.52) checked the same releases and changed only
branding comments in ServiceRepair. The local hash was refreshed. The backup
format is unchanged. To restore an older exported file, place it under the new
name `sweep-tv-backup.json` in the app's files directory.

The Home transition update (1.3.0-sweep.53) retains the same pinned upstream
versions and changes Sweep TV’s gesture dispatch.

The appearance update (1.3.0-sweep.54) rechecked both stable releases at
the same pinned commits. Its theme picker and colour palettes are Sweep TV
changes. It imports no theme assets or cleanup rules. The theme icon update
(1.3.0-sweep.55) rechecked the same pinned releases and adds original icons.
The preview update (1.3.0-sweep.56) retains those pins and uses the existing
Sweep TV backdrop renderer in the theme picker. Sweep TV 1.3.0-sweep.59
retains both pins and adds Sweep TV settings and artwork colour extraction.
Its screen-saver chooser discovers installed services and links to Aerial Views
as a separate app. No source or media from Aerial Views or Plume is bundled.
Sweep TV 1.3.0-sweep.60 rechecks the same pins and groups related settings.
Sweep TV 1.3.0-sweep.61 retains those pins. Aerial Views 1.8.5 was reviewed
for its quality enums and user-confirmed settings import. Sweep TV sends only
quality preferences using that import format. Sweep TV 1.3.0-sweep.62 retains
both upstream pins and consolidates the Sweep TV settings interface.
Sweep TV 1.3.0-sweep.63 rechecks those pins and expands the market widget.
Sweep TV 1.3.0-sweep.64 rechecks CleanYourTV v3.4.0 at
`fc148d5a9707b30e8f49f489625947421740dc55` and Talkies v1.3.0 at
`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`. The settings layout, dock
membership, Continue Watching app selection, and remote setup UI are Sweep TV
changes. No upstream changes apply to this release.

Sweep TV 1.3.0-sweep.65 rechecks the same pinned releases. The Dock settings
filter is local to Sweep TV and changes neither upstream adaptation.
Sweep TV 1.3.0-sweep.66 rechecks those pins and makes the Dock picker on demand.
Sweep TV 1.3.0-sweep.67 retains those pins and moves the picker entry to the end of Dock settings.
Sweep TV 1.3.0-sweep.68 rechecks the same pins and puts quick controls in the existing anchored menu.
Sweep TV 1.3.0-sweep.69 retains those pins. Live theme previews, the settings layout,
and Bing UHD selection are local Sweep TV changes.
Sweep TV 1.3.0-sweep.70 rechecks the same pins and updates Sweep TV content
settings, Apple TV resume caching and playback logging.
Sweep TV 1.3.0-sweep.71 rechecks CleanYourTV v3.4.0 at
`fc148d5a9707b30e8f49f489625947421740dc55` and Talkies v1.3.0 at
`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`. The Settings focus and
Dock layout changes are local to Sweep TV. The reviewed adaptations are unchanged.
Sweep TV 1.3.0-sweep.72 rechecks CleanYourTV v3.4.0 at
`fc148d5a9707b30e8f49f489625947421740dc55` and Talkies v1.3.0 at
`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`. The selected styling and aligned
Dock preview are local to Sweep TV. The reviewed adaptations are unchanged.


`build-preview.sh` runs ten gate tests and `check-upstream.py` before Gradle.
The gate verifies the official latest stable release and tag commit, upstream and
local source hashes, the bundled component record, and the APK version. It fails
closed when the lock or release record is stale. Its report is
`build/upstream-verification.json`. Offline diagnostics never count as a verified
TV release. The gate never executes an upstream APK or installer.

Use `python3 launcher/package-release.py` after tests/build/lint. It reruns the
release-gate tests and fresh online source verification, checks the APK's embedded
release record and signature, then writes `dist/releases/<version>/` and a single
`sweep-tv-<version>.zip`. The local release pointer is `dist/latest-release.json`.
After device QA, rerun with `--tv-validation <validation.json>` to include the
physical-TV evidence in the same bundle. A failed or missing TV check must never
be described as an installed/verified release. Packaging does not publish or
install anything by itself.

## Sweep TV 1.3.0-sweep.73

CleanYourTV v3.5.0 was reviewed at `d11bd68c9ac45b2fb38480941586d17930137e9d`.
Its ServiceRepair change retries recovery when the accessibility master switch
reads zero and the helper is still listed. Sweep TV already checks for and rebinds
listed but stopped helpers on Home. Its recovery behavior and existing remote
mappings are retained. Talkies v1.3.0 remains at
`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`. The Dock controls, split Settings
layout, and quote rotation are Sweep TV changes.

## Sweep TV 1.3.0-sweep.74

CleanYourTV v3.5.0 at `d11bd68c9ac45b2fb38480941586d17930137e9d` passed the online
shared-component check. Talkies v1.3.0 at `7559a35fdc8eeb973e60fd8e5e992a5994dd858a`
is still the latest stable release. Both are the pinned sources reviewed in .73.
This release changes Sweep TV's content settings, published channel editor, and
Home focus rendering using the performance measurements from the Redmi.

## Sweep TV 1.3.0-sweep.75

CleanYourTV v3.5.0 at `d11bd68c9ac45b2fb38480941586d17930137e9d` passed the online
shared-component check. Talkies v1.3.0 at `7559a35fdc8eeb973e60fd8e5e992a5994dd858a`
remains the latest stable release. The pinned scope reviewed in .73 remains
current. Dock placement, icon masks, and the Dock menu are integration changes
in Sweep TV.

## Sweep TV 1.3.0-sweep.76

Verified CleanYourTV v3.5.0 at `d11bd68c9ac45b2fb38480941586d17930137e9d` and
Talkies v1.3.0 at `7559a35fdc8eeb973e60fd8e5e992a5994dd858a` against the previously
reviewed stable versions. The changes are in Sweep TV's settings screens, Home
wallpaper rotation, and the existing phone dashboard.

## Sweep TV 1.3.0-sweep.77

The latest stable releases remain CleanYourTV v3.5.0 at
`d11bd68c9ac45b2fb38480941586d17930137e9d` and Talkies v1.3.0 at
`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`. The previously reviewed shared
components remain pinned. This release changes Sweep TV's Continue Watching
card artwork and catalog poster retrieval.

## Sweep TV 1.3.0-sweep.78

Checked the existing stable CleanYourTV v3.5.0 pin
(`d11bd68c9ac45b2fb38480941586d17930137e9d`) and Talkies v1.3.0 pin
(`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`). This release changes the theme
picker in Sweep TV to show the active theme first.

## Sweep TV 1.3.0-sweep.79

CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`) passed the
online shared-component check. Talkies v1.3.0
(`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`) remains the latest stable
release. The previously reviewed source scope remains current. Sweep TV
now shows provider badges on app-published and Spotify recommendation cards,
unifies settings selection marks, and groups controls under Aerial Views.

## Sweep TV 1.3.0-sweep.80

CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`) passed the online
shared-component check. Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`)
remains the latest stable release. The shared-source review scope carries forward.
This release changes Sweep TV's Home card title routing.

## Sweep TV 1.3.0-sweep.81

CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`) passed the online
shared-component check. Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`)
remains the latest stable release. The shared-source review scope carries forward.
Sweep TV adds a title details dialog and limits thumbnail badges to mixed-provider rows.

## Sweep TV 1.3.0-sweep.82

Rechecked CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`)
and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`). The existing
shared-source review scope carries forward. Sweep TV hides empty title shelves
and keeps app-published recommendations available without a catalog key.

## Sweep TV 1.3.0-sweep.83

Rechecked CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`)
and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`). The existing
shared-source review scope carries forward. Sweep TV removes the inherited
startup permissions prompt and makes Watch Next access an explicit setup action.

## Sweep TV 1.3.0-sweep.84

Rechecked CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`)
and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`). The existing
shared-source review scope carries forward. Sweep TV updates Netflix and Prime
Video title routing and checks whether the TV app handles a title link.

## Sweep TV 1.3.0-sweep.85

Rechecked CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`)
and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`). The existing
shared-source review scope carries forward. Sweep TV updates AQI card sizing
and background tint in the rotating header.

## Sweep TV 1.3.0-sweep.86

Rechecked CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`)
and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`). The existing
shared-source review scope carries forward. Sweep TV groups and simplifies the
Continue Watching settings.

## Sweep TV 1.3.0-sweep.87

Rechecked CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`)
and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`). The existing
shared-source review scope carries forward. Sweep TV adds episode context to
Continue Watching and combines its app choices in one grid.

## Sweep TV 1.3.0-sweep.88

Rechecked CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`)
and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`). The existing
shared-source review scope carries forward. Sweep TV removes the TV Profiles
page and refreshes the remote controls warning while Android reconnects the helper.

## Sweep TV 1.3.0-sweep.89

Rechecked CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`)
and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`). The existing
shared-source review scope carries forward. Sweep TV simplifies its weather location settings.

## Sweep TV 1.3.0-sweep.90

Rechecked CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`)
and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`). The existing
shared-source review scope carries forward. Sweep TV moves TMDB setup to Content
settings and adds a switch for choosing whether to use a saved key.

## Sweep TV 1.3.0-sweep.91

Rechecked CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`)
and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`). The existing
shared-source review scope carries forward. Sweep TV combines market rotation
and currency controls on one card per asset.

## Sweep TV 1.3.0-sweep.92

Rechecked CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`)
and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`). The existing
shared-source review scope carries forward. Sweep TV redesigns the phone
customization QR shortcut and panel.

## Sweep TV 1.3.0-sweep.93

Rechecked CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`)
and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`). The existing
shared-source review scope carries forward. Sweep TV simplifies Content settings
and renames its main recommendation row.

## Sweep TV 1.3.0-sweep.94

Rechecked CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`)
and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`). The existing
shared-source review scope carries forward. Sweep TV removes the language info button.

## Sweep TV 1.3.0-sweep.95

Rechecked CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`)
and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`). The existing
shared-source review scope carries forward. Sweep TV groups compact market cards
alongside their category names. When the REST API hits its quota, the release
check uses GitHub's official latest release link and verifies the remote tag and
pinned source hashes online.

## Sweep TV 1.3.0-sweep.96

Rechecked CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`)
and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`). The existing
shared-source review scope carries forward. Sweep TV simplifies the Header widgets
switches and adds a dedicated News sources screen.

## Sweep TV 1.3.0-sweep.97

Rechecked CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`)
and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`). The existing
shared-source review scope carries forward. Sweep TV updates the settings sidebar
and phone QR panel.

## Sweep TV 1.3.0-sweep.98

Rechecked CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`)
and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`). The existing
shared-source review scope carries forward. Sweep TV simplifies device metrics
and the greeting and removes repeated headings.

## Sweep TV 1.3.0-sweep.99

Rechecked CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`)
and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`). The existing
shared-source review scope carries forward. Sweep TV simplifies screen saver
selection and groups Aerial Views controls with the active choice.

## Sweep TV 1.3.0-sweep.100

Rechecked CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`)
and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`). The existing
shared-source review scope carries forward. Sweep TV reduces the size of its
main settings popup.

## Sweep TV 1.3.0-sweep.101

Rechecked CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`)
and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`). The existing
shared-source review scope carries forward. Sweep TV simplifies System settings,
adds sidebar shortcuts and checks published releases inline.

## Sweep TV 1.3.0-sweep.102

Rechecked CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`)
and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`). The existing
shared-source review scope carries forward. Sweep TV constrains publisher title
links to their provider app, removes unreachable menu code, and reuses the
wallpaper drawing bounds.

## Sweep TV 1.3.0-sweep.103

Rechecked CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`)
and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`). The existing
shared-source review scope carries forward. Sweep TV excludes YouTube by default
in Continue Watching, reserves Watch Next slots for different apps, and adds a
shortcut to optional Notification access in Content settings.

## Sweep TV 1.3.0-sweep.104

Rechecked CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`)
and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`). The existing
shared-source review scope carries forward. Sweep TV opens Apps settings with
directions when the TV does not expose a direct Notification access shortcut.

## Sweep TV 1.3.0-sweep.105

Rechecked CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`)
and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`). The existing
shared-source review scope carries forward. Sweep TV adds a list of installed
Home apps to open, uses regular-weight sidebar labels, and simplifies the
Continue Watching caption.

## Sweep TV 1.3.0-sweep.106

Rechecked CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`)
and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`). The existing
shared-source review scope carries forward. Sweep TV makes the Watch Next
permission visible in Content settings until granted and explains Android’s
denial when a permission prompt is unavailable.

## Sweep TV 1.3.0-sweep.107

Rechecked CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`)
and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`). Adapted the
application-context portion of CleanYourTV Home memory fix
[#3804](https://github.com/Gathin23/cleanyourtv/pull/3804) (`a4311e8`).
Sweep TV has no corresponding decor-view listener. The ServiceRepair source
and lock entry remain the same. No additional Talkies source was ported.

Quick Settings uses the existing Matinee-derived speed test. Return to original
Home follows Free My TV’s recovery idea using the TV’s settings. Settings shortcut
checks follow GlassLauncher’s compatibility approach. The HDMI recognition tests
follow Luma’s device-fixture approach. These changes do not import any additional
cleanup rules, package changes or remote mappings.

## Sweep TV 1.3.0-sweep.108

Rechecked CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`)
and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`). Reviewed the
pinned wallpaper menu and public ESPN scoreboards. Sweep TV retains its local
picture and folder picker, exposes the existing Picture of the day fallback,
and implements its own compact scoreboard with existing Sweep TV card and
streaming support. Talkies’ football league editor, NBA and NFL were outside
this change. The reviewed CleanYourTV source is the same; the local Home hash
reflects the settings changes.

## Sweep TV 1.3.0-sweep.109

Rechecked CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`)
and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`).
This local visual follow-up retains the same upstream adaptations.

## Sweep TV 1.3.0-sweep.110

Verified CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`)
and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`).
Restored Sweep TV’s cycling Dock controls and removed the Home score strip.
Sports cards and these pinned upstream adaptations are retained.

## Sweep TV 1.3.0-sweep.111

Verified CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`)
and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`).
Sweep TV reorganizes content preferences and Home widgets. The pinned upstream
adaptations and existing recommendation providers carry forward.

## Sweep TV 1.3.0-sweep.112

Rechecked the same stable CleanYourTV and Talkies source pins from .111.
The Home Page Widgets panel now marks rows that open another settings page.

## Sweep TV 1.3.0-sweep.113

Verified CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`)
and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`).
Quick Settings links to the existing Home app picker and starts the active
screen saver on supported TVs. The pinned upstream adaptations carry forward.

## Sweep TV 1.3.0-sweep.114

Rechecked CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`)
and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`).
The stable source pins and reviewed adaptations carry forward. Sweep TV fixes
the empty sports row crash that stopped Home and its accessibility helper,
removes the duplicate Watch Next row, and moves recommendation credits to About.

## Sweep TV 1.3.0-sweep.115

Rechecked CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`)
and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`).
The pinned adaptations carry forward. Sweep TV grows the Dock when adding an
app and shows capacity in Edit Dock apps. The optional editorial row has no
Rotten Tomatoes snapshot bundled in this build.

## Sweep TV 1.3.0-sweep.116

Rechecked CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`)
and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`).
The pinned adaptations carry forward. Sweep TV marks the active recommendation
engine with a tick and indents the key actions under TMDB.

## Sweep TV 1.3.0-sweep.117

Rechecked CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`)
and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`).
The pinned adaptations carry forward. Header widgets opens from the first row
of Home Page Widgets.

## Sweep TV 1.3.0-sweep.118

Rechecked CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`)
and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`).
The pinned adaptations carry forward. Sweep TV redirects the specific PatchWall
Home activities when the owner has hidden PatchWall in Sweep TV.

## Sweep TV 1.3.0-sweep.119

Rechecked CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`)
and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`).
The pinned adaptations carry forward. Sweep TV simplifies shortcut setup,
adds a working route to TV settings when the Accessibility shortcut is
unavailable, and opens Home automatically after wake.

## Sweep TV 1.3.0-sweep.120

Rechecked CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`)
and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`).
Shortcut setup accepts keys delivered directly to the dialog as well as keys
sent to the Home button helper.

## Sweep TV 1.3.0-sweep.121

Rechecked CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`)
and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`).
The pinned adaptations carry forward. Sweep TV keeps glow on in App colours
and adds Black glow with a near-black backdrop and softer colour.

## Sweep TV 1.3.0-sweep.122

Rechecked CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`)
and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`).
The pinned adaptations carry forward. Sweep TV prioritizes installed entertainment
apps in the default Dock, uses Play Store if there is room, sizes tiles to the
visible app count, and crops the packaged Sony LIV banner in rectangular Dock tiles.

## Sweep TV 1.3.0-sweep.123

Rechecked CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`)
and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`).
The pinned adaptations carry forward. Sweep TV updates Continue Watching
metadata matching and recommendation captions, adds championship styling
to Formula 1, and replaces the sports score strip cards with match centers.

## Sweep TV 1.3.0-sweep.124

The same stable CleanYourTV v3.5.0 and Talkies v1.3.0 pins carry forward.
Sweep TV uses Watch Next media types, canonical genres and release date hints
to display or match title metadata when the initial catalog search is incomplete.

## Sweep TV 1.3.0-sweep.125

CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`) and
Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`) carry forward.
Sweep TV adjusts typography and score sizing based on the Redmi match-center check.

## Sweep TV 1.3.0-sweep.126

CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`) and
Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`) carry forward.
Sweep TV rotates the Home tabs while idle and preserves the active Continue
Watching selection through playback and card actions.

## Sweep TV 1.3.0-sweep.127

CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`) and
Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`) carry forward.
Sweep TV adds an optional Dock button for All Apps and moves the existing
double-press Home setting to Remote buttons.

## Sweep TV 1.3.0-sweep.128

CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`) and
Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`) carry forward.
Sweep TV moves Home app to the bottom of Quick Settings and marks the
launcher that handles Home separately from the Android default.

## Sweep TV 1.3.0-sweep.129

CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`) and
Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`) carry forward.
Sweep TV adds hourly theme rotation and palette variations, and decodes
wallpapers off the UI thread. The existing wallpaper and palette choices
are retained for manual use.

## Sweep TV 1.3.0-sweep.130

CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`) and
Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`) carry forward.
Sweep TV adds explanatory copy above the content language grid.

## Sweep TV 1.3.0-sweep.131

CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`) and
Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`) carry forward.
Sweep TV redesigns Cricket as a fixed, three-card scoreboard for ongoing and
upcoming matches, and removes Football from Home and sports settings.

## Sweep TV 1.3.0-sweep.132

CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`) and
Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`) carry forward.
Sweep TV corrects provisional live flags and strengthens Cricket scorecard typography.

## Sweep TV 1.3.0-sweep.133

Checked stable CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`)
and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`) against
the existing shared-component review. No upstream baseline or adaptation changes.
Sweep TV adds bundled keyless catalog support and original-language enrichment.

## Sweep TV 1.3.0-sweep.134

Rechecked stable CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`)
and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`). The pinned
shared components are unchanged. Sweep TV expands its keyless catalog and
fixes short and duplicate recommendation rows.

## Sweep TV 1.3.0-sweep.135

Rechecked stable CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`)
and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`). The pinned
shared components are unchanged. This private candidate tests a supplemental
English title in its provider row and leaves the regional Trending charts in place.

## Sweep TV 1.3.0-sweep.136

Rechecked stable CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`)
and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`). The pinned
shared components are unchanged. The managed catalog uses original poster
variants and keeps ratings separate in the title details.

## Sweep TV 1.3.0-sweep.137

Online preflight verified CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`).
Talkies stable remains v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`), the
previously reviewed pin. The shared maintenance baseline carries forward. This
candidate changes catalog selection, offline discovery cards and private source comparison.

## Sweep TV 1.3.0-sweep.138

Retains the reviewed CleanYourTV v3.5.0 and Talkies v1.3.0 commits above.
The Redmi comparison revealed overlapping app logos in offline cards.
This candidate gives offline discovery and missing Continue Watching
artwork a readable title card.

The lock's local HomeActivity checksum now covers the catalog changes. The
adapted application-context network lookup and both upstream pins are unchanged.

## Sweep TV 1.3.0-sweep.139

Rechecked the same stable CleanYourTV v3.5.0
(`d11bd68c9ac45b2fb38480941586d17930137e9d`) and Talkies v1.3.0
(`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`) releases against the previous
review. No shared source changes. The managed catalog records and withholds
incomplete listings, and the launcher waits for a usable portrait.

## Startup performance candidate

The stable releases reviewed for this candidate are CleanYourTV v3.5.0
(`d11bd68c9ac45b2fb38480941586d17930137e9d`) and Talkies v1.3.0
(`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`). The reviewed shared source and
the adapted application-context network lookup match the existing pins.
Sweep TV now prepares cached home rows before background refreshes and
reports managed recommendation artwork as portraits become available.

## Sweep TV 1.3.0-sweep.140 private comparison

Rechecked CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`)
and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`).
The pinned shared source is unchanged. This candidate updates Home startup
artwork, the local Watch Next cache, and the private StreamRadar and TMDB modes.

## Sweep TV 1.3.0-sweep.141 private comparison

Rechecked CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`)
and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`).
The pinned upstream source is unchanged. The local Home integration adds
same-provider discovery fallback to the private comparison modes and raises
the provider row capacity to 12.

## Sweep TV 1.3.0-sweep.142 private comparison

Rechecked CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`)
and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`).
The pinned upstream source is unchanged. This local Home change overlays
existing IMDb ratings on title cards.

## Sweep TV 1.3.0-sweep.143 private comparison

Rechecked CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`)
and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`).
The pinned upstream source is unchanged. The Home shelf now prefers managed
title posters over unclassified background images.

## Sweep TV 1.3.0-sweep.144 private comparison

Rechecked CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`)
and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`).
The pinned upstream source is unchanged. The local change reduces the visual
weight and removes the source name from the Home rating badge.

## Sweep TV 1.3.0-sweep.145 private comparison

Rechecked CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`)
and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`).
The pinned upstream source is unchanged. The local Home recommendation row
rotates its expanded catalogue pool every six hours. When testing another
engine, the row can also draw from the verified Sweep TV catalogue.
Rectangular Sony LIV Dock tiles use the higher-resolution logo supplied by
the installed Sony LIV app when available.

## Sweep TV 1.3.0-sweep.146 private comparison

Rechecked CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`)
and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`).
The pinned upstream source is unchanged. The default catalogue URL now uses
Cloudflare HTTPS hosting, populated by the existing private GitHub workflow.

## Sweep TV 1.3.0-sweep.147 private comparison

Rechecked CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`)
and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`).
The pinned upstream source is unchanged. Local startup changes restore enabled
sports sections before recommendation preparation, coalesce pending row work
without discarding valid completed rows, and reduce repeated artwork metadata
work. Cricket score snapshots are stored locally and labelled Cached on restore.

## Sweep TV 1.3.0-sweep.148 private comparison

Rechecked CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`)
and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`) online on
19 November 2026. The pinned upstream source remains unchanged. These local
Home and CardArtwork changes decode only visible title cards at normal worker
priority, release scrolled-off card images, and store display-sized thumbnails
in a 32 MiB / 192-file internal cache. Original artwork is retained. The selected
top tab rebinds arriving artwork without replacing its cards or moving focus.

## Sweep TV 1.3.0-sweep.149 private comparison

Rechecked CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`)
and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`) online on
19 November 2026. Their reviewed source pins remain unchanged. The local Home
navigation change wraps title carousels in both directions, including the top
content shelf, discovery rows and app-published horizontal rows. Boundary
crossings reuse the existing cards and snap the horizontal offset to avoid a
long reverse pan. Sports mosaics, the Dock and app grid keep their current
navigation. Existing install-count code is disabled in this private comparison
build; this update adds no reporting or permissions.

## Sweep TV 1.3.0-sweep.150 distribution candidate

Rechecked CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`)
and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`).
Finish setup adds separate Formula 1 and Cricket switches, both off by default.
This is a Sweep TV settings change. The local HomeActivity hash was updated
after reviewing the diff. The pinned upstream adaptation is unchanged.

## Sweep TV 1.3.0-sweep.151 — continuous title reels

Rechecked the official stable CleanYourTV v3.5.0 commit
`d11bd68c9ac45b2fb38480941586d17930137e9d` and Talkies v1.3.0 commit
`7559a35fdc8eeb973e60fd8e5e992a5994dd858a` online on 19 November 2026.
No newer stable source changes required integration. The shared HomeActivity
network-manager adaptation is unchanged; its local hash records the reviewed
Sweep TV navigation diff. Title rows now use a bounded circular layout instead
of a finite strip with end-to-start snapping. Short rows reuse a fixed number
of repeated card views to fill the viewport; catalogue contents and artwork
cache bounds do not grow during navigation. Sports mosaics, Dock, app grid,
permissions, services and remote mappings retain their existing behavior.
This is Sweep TV carousel work, not a full upstream merge.

## Sweep TV 1.3.0-sweep.152

Rechecked stable CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`)
and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`) on
19 November 2026. Both stable source pins are unchanged and no new compatible
fixes were available at those pins. The HomeActivity hash covers local work
for Android Home role selection, settings previews, and focus updates in the
title shelf and All Apps. The existing shared network-manager adaptation
and component credits are retained.

## Sweep TV 1.3.0-sweep.153

Stable CleanYourTV v3.5.0 (`d11bd68c9ac45b2fb38480941586d17930137e9d`)
and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`) remain
unchanged. The reviewed local changes keep the existing horizontal reel and
update only affected header controls when focus moves. Vertical transitions
set the focus directly. Static wallpaper rendering uses a hardware layer
where available, bounded to 1080p. Settings, artwork and shared upstream
integrations retain their existing data and credits.

### Local follow-up, 20 November 2026

Rechecked the same stable CleanYourTV and Talkies commits online. The
HomeActivity hash includes the local Continue Watching language filter,
the existing artwork fallback for Continue cards, and the Aerial Views picker
guidance. App Sections matches publisher cards against the regional catalog
and refreshes its availability labels when Home rows change. The reviewed
application-context network-manager code is unchanged.

## Sweep TV 1.3.0-sweep.154

Rechecked CleanYourTV v3.5.0 at `d11bd68c9ac45b2fb38480941586d17930137e9d`
and Talkies v1.3.0 at `7559a35fdc8eeb973e60fd8e5e992a5994dd858a`.
Sweep TV adapts the start, verify and rollback sequence from CleanYourTV’s
`launcher/build-and-install.sh`. Android must resolve the requested Home and
bring it to the foreground from Settings. Recovery records preserve the exact
previous Home and any configured screensaver values for the same Android user.
Stock Home stays enabled by default. The explicit fallback accepts only the
current known stock launcher with Sweep TV as the sole other claimant.

The review covered the launcher startup report on TCL (#1101), the Google TV
stock Home and background-launch conflict (#1274), and the SetupWraith, Xiaomi
remote, TCL accessibility and ColorOS cases described in pinned upstream
setup and recovery sources. The optional helper opens Sweep as a normal app
when another launcher retains Android Home. The installer does not import
cleanup lists or grant vendor app-ops. The bundled clock uses Android's
DreamService. No new Talkies changes are needed at the existing stable pin.

On the Xiaomi MiTV-MOOQ3, read the complete WindowManager dump to check
foreground ownership. The window-list subcommand omits the focus field
on this firmware.
If the Android Home role changes while resolution stays on stock Home, rollback
restores the role as well as verifying the previous launcher's foreground.

### Home button setup review, 21 November 2026

Reviewed CleanYourTV v3.6.0 at `f63a1ebcdcd63aae1ec1b6f62aa4d2a6858c116b`
against the three pinned shared components. ServiceRepair is unchanged and the
shared application-context network lookup is intact. The MainActivity diff
concerns upstream dock editing. The installer’s list of Home candidates is
already covered by Sweep TV’s diagnostics. Sweep TV still requires both a
resolved launcher and a foreground check before it reports a successful
handover. Its key filter is already configured separately from window watching.
Talkies v1.3.0 at `7559a35fdc8eeb973e60fd8e5e992a5994dd858a` remains the
stable release. No new Talkies source applies to this change.

Sweep TV now links to a physical Home button check from Finish setup and Home
app settings. A user can choose to run the existing shortcut learner, confirm
the detected button as Home, and retest from TV Settings. The shortcut remains
editable in Remote buttons.

## Sweep TV 1.3.0-sweep.155

Rechecked CleanYourTV v3.6.0 (`f63a1ebcdcd63aae1ec1b6f62aa4d2a6858c116b`)
and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`). The reviewed
shared source pins and scope above still apply. The HomeActivity hash records
Sweep TV changes to show Finish setup on a fresh install, link it in Quick
Settings, and route the Sweep TV row to Android's Home selection or a guided
remote check. Android's resolved Home determines the displayed default.

### Sweep TV .156 — first launch and setup checklist

Rechecked stable CleanYourTV v3.6.0 (`f63a1ebcdcd63aae1ec1b6f62aa4d2a6858c116b`) and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`). The verified Home handover and optional access guidance still apply. The first-launch choice, checklist and completion styling are Sweep TV changes.


## Sweep TV 1.3.0-sweep.157

Rechecked stable CleanYourTV v3.6.0 (`f63a1ebcdcd63aae1ec1b6f62aa4d2a6858c116b`) and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`) online on 21 November 2026. The three pinned shared components and the existing Talkies title-row/media-session adaptations are unchanged. No additional upstream source was imported. This local change adds optional canonical-title artwork variants to the producer and hosted-feed reader; a device-local choice is stable during a recommendation window. Primary downloads retain priority. Optional images have their own bounded cache and never carry user identifiers or viewing history. The existing component locks and license credits are retained.


## Sweep TV 1.3.0-sweep.158

Rechecked stable CleanYourTV v3.6.0 (`f63a1ebcdcd63aae1ec1b6f62aa4d2a6858c116b`) and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`) online on 21 November 2026. The three pinned shared components and existing Talkies adaptations are unchanged. This Sweep TV ranking fix rotates candidates within providers before selecting the smaller recommendation window. It preserves language and installed-app eligibility, title identity, editorial pins, and the existing one-app fallback. No additional upstream source or permissions are introduced.

## Sweep TV 1.3.0-sweep.159

Verified the stable tags for CleanYourTV v3.6.0 (f63a1ebcdcd63aae1ec1b6f62aa4d2a6858c116b) and Talkies v1.3.0 (7559a35fdc8eeb973e60fd8e5e992a5994dd858a). This Sweep TV settings fix reads the Android Home role for the launcher's selection. The upstream Home handover verification and remote-button handling are unchanged.

## Sweep TV 1.3.0-sweep.160

Rechecked stable CleanYourTV v3.6.0 (f63a1ebcdcd63aae1ec1b6f62aa4d2a6858c116b) and Talkies v1.3.0 (7559a35fdc8eeb973e60fd8e5e992a5994dd858a). The Quick Settings progress row and Watch Next suggestions are local Sweep TV changes. The reviewed shared components retain their existing source pins.

### Watch Next presentation in the combined .159 build

Rechecked stable CleanYourTV v3.6.0 (`f63a1ebcdcd63aae1ec1b6f62aa4d2a6858c116b`) and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`). The HomeActivity diff adds only the local short-Continue shelf cache, labels, refresh/focus preservation and suggestion-specific context handling. Both shared application-context ConnectivityManager lookups remain identical to the prior reviewed Sweep TV source. The local Home hash includes this presentation change; shared source pins, Home-role maintenance and source/license credits are retained. No additional upstream code or permission is imported.

## Sweep TV 1.3.0-sweep.161

Rechecked CleanYourTV v3.6.0 (f63a1ebcdcd63aae1ec1b6f62aa4d2a6858c116b) and Talkies v1.3.0 (7559a35fdc8eeb973e60fd8e5e992a5994dd858a). This local checklist update uses Android’s notification listener grant, verifies Aerial Views, and exposes two independent sports switches. Shared source pins, network-manager context and license credits are unchanged.

## Sweep TV 1.3.0-sweep.162

Rechecked CleanYourTV v3.6.0 (f63a1ebcdcd63aae1ec1b6f62aa4d2a6858c116b) and Talkies v1.3.0 (7559a35fdc8eeb973e60fd8e5e992a5994dd858a). The dock layout and Sony LIV artwork rendering are local Sweep TV changes. The Home component retains the reviewed application-context network lookups. Source pins and licences remain unchanged.

## Sweep TV 1.3.0-sweep.163

Rechecked CleanYourTV v3.6.0 (f63a1ebcdcd63aae1ec1b6f62aa4d2a6858c116b) and Talkies v1.3.0 (7559a35fdc8eeb973e60fd8e5e992a5994dd858a). Sweep TV now hides the completed setup checklist shortcut in Quick Settings. The HomeActivity change is confined to local menu rendering and refresh.

## Sweep TV 1.3.0-sweep.164

Rechecked CleanYourTV v3.6.0 (f63a1ebcdcd63aae1ec1b6f62aa4d2a6858c116b) and Talkies v1.3.0 (7559a35fdc8eeb973e60fd8e5e992a5994dd858a). This local Content settings change enables Sweep TV and personal-key TMDB in the distribution picker. StreamRadar uses the private comparison snapshot.

## Sweep TV 1.3.0-sweep.165

Rechecked CleanYourTV v3.6.0 (`f63a1ebcdcd63aae1ec1b6f62aa4d2a6858c116b`) and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`). This local update changes only Sony LIV dock artwork. Both Sony LIV packages on the Xiaomi declare a landscape banner. The wide dock uses that banner and the compact layouts fit the installed mark inside the tile.

### Xiaomi Home installer pilot, 22 November 2026

Reviewed the Home handover script and the Redmi MiTV-MOOQ3 community report at the same CleanYourTV commit. The host installer checks Android's explicit set-home acknowledgement and saves the previous Home before installing. The locally added remote check exercises single and double physical presses from Settings. The profile's PatchWall observation is scoped to the reported device and Android version. No cleanup list or remote mapping is applied. Talkies remains at the commit above.

Compared the current HomeActivity with the previously locked .165 source. Its two edits concern multilingual content lookup and retention of a pick's languages. Both shared network-manager lookups are unchanged. This installer update does not require a new launcher APK.

The release-review workflow checks the latest stable CleanYourTV commit every six hours once active on the default branch. It opens one review issue per new release commit. Source integration and device testing remain separate steps before shipping.

On the Redmi MiTV-MOOQ1 with Sweep TV .153, Android accepted Sweep TV as the role holder but continued resolving Home to Android TV Home. The pilot detected the mismatch and restored the original role. With the previously enabled Sweep TV helper, the owner observed both single and double Home presses go directly to Sweep TV. The double-press foreground check also ended on Sweep TV. With the owner's permission, temporarily suspending only the helper let stock Home open from Settings and stay visible. The original accessibility state and service list were restored and the helper rebound. A repeat rollback verified the original preference and the pre-existing redirect. This was an existing installation.

This Redmi included a stale Settings window in the window manager's previous ANR report. The installer and discovery tool now read live display focus first and exclude that history when using the full dump.

### Finish setup on first launch, 22 November 2026

The isolated .166 test build uses the verified .165 Android source plus the setup flow. The checklist opens on fresh installs, Quick Settings marks incomplete setup in red, and the launcher can remind users once after 09:00 and once after 18:00 local time. Sweep TV only shows these reminders while Home is visible.

Reviewed CleanYourTV v3.6.0 (f63a1ebcdcd63aae1ec1b6f62aa4d2a6858c116b) and Talkies v1.3.0 (7559a35fdc8eeb973e60fd8e5e992a5994dd858a). This change is local to Sweep TV. Both application-context network lookups match the reviewed .165 source.

The .166 in-place test on the Redmi MiTV-MOOQ1 preserved the installed app identity, the existing Home preference and services, playback permissions and TMDB key state. Quick Settings showed the red 3-of-4 row and opened the checklist by remote input. Fresh-launch routing and the reminder schedule passed automated tests. The release build, lint, and 22 targeted Android tests passed. The full suite stalled and was stopped.

### Continue Watching portraits, 24 November 2026

The staged .167 build uses a same-provider catalogue poster when a Continue Watching entry has no usable portrait. Landscape artwork fits within the small cards, and the focused card keeps its expanded layout. This build also includes the multilingual catalogue matching already in the local launcher source.

Rechecked CleanYourTV v3.6.0 (f63a1ebcdcd63aae1ec1b6f62aa4d2a6858c116b) and Talkies v1.3.0 (7559a35fdc8eeb973e60fd8e5e992a5994dd858a). These are local launcher changes. Online shared-source verification, the signed release build, lint and 40 targeted tests passed.

On the Redmi MiTV-MOOQ1, the in-place update preserved app identity, the Home preference and shortcut, existing grants, the Accessibility and playback listeners, and the TMDB key state. The Continue row showed the portrait for Koffee With Karan and uncropped landscape artwork for The Grand Tour, Kaun Banega Crorepati and Modern Family.

### Portrait-only compact Continue Watching cards, 24 November 2026

Rechecked stable CleanYourTV v3.6.0 (`f63a1ebcdcd63aae1ec1b6f62aa4d2a6858c116b`) and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`). The reviewed shared components and the existing Talkies adaptations retain those source pins. Both Home network-manager context calls retain the reviewed implementation. The Sweep TV changes cover card rendering and exact poster selection.

The signed .169 build passed the online upstream preflight, release build, lint and 37 targeted tests. It was installed in place on the Redmi MiTV-MOOQ1. The install check verified existing app identity, Home preference, shortcut, permissions, Accessibility and playback listeners, and TMDB key state. The Continue row showed native portraits for The Grand Tour, Kaun Banega Crorepati, Koffee With Karan and Modern Family. Moving focus from VisionQuest to The Grand Tour switched the expanded card to The Grand Tour's wide art. Dupahiya used the title-and-progress fallback.

### Startup artwork test build, 1 December 2026

Rechecked CleanYourTV v3.6.0 (`f63a1ebcdcd63aae1ec1b6f62aa4d2a6858c116b`) and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`). The selected CleanYourTV components and current Talkies adaptations retain their reviewed sources. Both shared Home network lookups still use the application context.

The .170 test build prioritizes visible artwork and caches display-sized thumbnails. Watch Next now fills verified portraits before saving Home's resume snapshot, so the next launch can use the portraits from disk. The signed release build, lint, online preflight, 33 targeted Android tests and 11 upstream preflight tests passed.

Installed .170 in place on the Redmi MiTV-MOOQ1 with the same signer and manifest permissions. App identity, the Home selection, shortcut, grants and TMDB key state matched .169. The Accessibility helper did not immediately reconnect after installation. Both the helper and playback listener were bound after reboot, without changing their settings.

Across two restarts the app logged its first visible artwork 40 ms and 100 ms after Android reported Home displayed. The first usable Continue Watching capture showed its portraits by 15 seconds after ADB observed Home. Early screen captures timed out, so the time for the entire row remains inconclusive against the .169 baseline.


### Hindi recommendation variety preparation, 30 November 2026

Rechecked stable CleanYourTV v3.6.0 (`f63a1ebcdcd63aae1ec1b6f62aa4d2a6858c116b`) and Talkies v1.3.0 (`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`). The online CleanYourTV shared-source gate passed. These changes concern Sweep TV's recommendation selection and private catalogue producer; no additional upstream component is imported and the existing source/license pins are retained.

App rows select their rotating window from the full eligible provider pool every six hours, retaining primary picks when filling a short row from fallbacks. The combined row advances by a larger provider-balanced window. Hindi originals gain Netflix India discovery and reserved catalogue space. Canonical TV language arrays are retained through publication; movie dubbed-audio metadata does not redefine original language. India subscription checks, IMDb quality checks and public-feed limits remain in place. Local verification and any future device/publication results are recorded separately under `research/managed-catalog/hindi-fix-2026-11-30/`; this preparation is not an installed TV release.

## Sweep TV .171 · December 1, 2026

Built from the Redmi's signed .170 release source. The online preflight confirmed CleanYourTV v3.6.0 at `f63a1ebcdcd63aae1ec1b6f62aa4d2a6858c116b`. The stable Talkies v1.3.0 tag still resolves to `7559a35fdc8eeb973e60fd8e5e992a5994dd858a`. Neither upstream baseline advanced. This release adds Sweep TV's regional portrait lookup, bundled India pack, and snapshot integration. The pinned shared Home component and its lock match .170.

## Sweep TV .172 · December 1, 2026

Reviewed the Home diff against the installed .171 source and the pinned CleanYourTV v3.6.0 MainActivity at `f63a1ebcdcd63aae1ec1b6f62aa4d2a6858c116b`. Its application-context network lookup is intact. The Sweep change applies proportional cover scaling to Continue Watching during compact and focused display. The Home component digest records this local rendering change. The stable Talkies v1.3.0 source remains `7559a35fdc8eeb973e60fd8e5e992a5994dd858a`. Both upstream pins and their licensed components carry forward.

## Sweep TV .173 · December 1, 2026

Reviewed the shared Home component against the installed .172 source and CleanYourTV v3.6.0 at `f63a1ebcdcd63aae1ec1b6f62aa4d2a6858c116b`. The application-context service lookup is intact. Sweep’s reel can size individual unfocused entries to their verified wide covers. Reviewed Talkies v1.3.0 WatchNext and HomeActivity at `7559a35fdc8eeb973e60fd8e5e992a5994dd858a`. Talkies reads app poster/thumbnail fields, merges app Continue rows and retries missing art after boot. Sweep uses matching app-owned preview programs as artwork sources, preserves its own playback/history rules, and adds regional chart and TMDB artwork.

## Sweep TV .174 · December 1, 2026

The online preflight confirmed CleanYourTV v3.6.0 at `f63a1ebcdcd63aae1ec1b6f62aa4d2a6858c116b`. Talkies v1.3.0 still resolves to `7559a35fdc8eeb973e60fd8e5e992a5994dd858a`; the reviewed Watch Next reader and startup retry behavior carry forward. This Sweep release changes app preview lookup caching and local regional index matching. No pinned shared component changed.

## Sweep TV .175 · December 1, 2026

Rechecked stable CleanYourTV v3.6.0 at `f63a1ebcdcd63aae1ec1b6f62aa4d2a6858c116b` and Talkies v1.3.0 at `7559a35fdc8eeb973e60fd8e5e992a5994dd858a`. This release joins Sweep TV's Home sections into one carousel and removes the Watch Next recommendation filler. The Home digest records the local changes. Both shared network-manager calls still use the reviewed application context.

The signed build, lint, online upstream gate, eight targeted Android tests and eleven preflight tests passed. Installed .175 over .174 on the Redmi and verified the existing app identity, Home selection, remote shortcut, permissions, services and key state. D-pad checks confirmed the three section boundaries and the wrap back to Continue.

## Sweep TV .176 · December 1, 2026

Reviewed the Home changes against the Redmi’s .175 reel release. The pinned CleanYourTV v3.6.0 application-context network lookup is preserved at upstream commit `f63a1ebcdcd63aae1ec1b6f62aa4d2a6858c116b`. The stable Talkies v1.3.0 source remains `7559a35fdc8eeb973e60fd8e5e992a5994dd858a`. The IMDb row reuses Sweep’s recommendation reel, title opening and artwork. Neither upstream has a newer stable release to port.

## Sweep TV .177 · December 1, 2026

Rechecked CleanYourTV v3.6.0 at `f63a1ebcdcd63aae1ec1b6f62aa4d2a6858c116b` and Talkies v1.3.0 at `7559a35fdc8eeb973e60fd8e5e992a5994dd858a`. The Home digest covers local changes for the minimum IMDb setting and recommendation filters. Both shared network-manager calls use the reviewed application context.

The signed .177 candidate passed lint, the online preflight, 21 targeted Android tests and 11 preflight tests. Installed it over .175 on the Redmi with matching signing identity and manifest permissions. Checked that app identity, Home selection, grants, remote shortcut and TMDB key state carried over. Android reconnected both enabled Sweep TV helpers after a restart.

On the Redmi, 6+ was selected by default. Selecting 10+ hid Trending and Recently Released in the current catalogue while preserving Continue Watching. The app-published Apple TV and Prime Video channels each displayed one title. Restoring 6+ brought discovery back.

## Sweep TV .178 · December 1, 2026

Rechecked stable CleanYourTV v3.6.0 at `f63a1ebcdcd63aae1ec1b6f62aa4d2a6858c116b` and Talkies v1.3.0 at `7559a35fdc8eeb973e60fd8e5e992a5994dd858a`. Sweep TV sizes its local metrics view to the enabled stats and preserves the full width for other rotating cards. Both CleanYourTV network lookups still use the reviewed application context. The upstream pins and licensing are unchanged.

The signed build passed lint, the online preflight, three targeted Android tests and eleven preflight tests. Installed .178 over .177 on the Redmi and verified that app identity, Home, existing grants, services, the remote shortcut and the TMDB key carried over. Toggled Uptime on and back off in Header widgets. The live card expanded for Uptime and then contracted to fit RAM and Storage while the controls to its right stayed in place.

## Sweep TV .179 · December 1, 2026

Checked CleanYourTV v3.6.0 at `f63a1ebcdcd63aae1ec1b6f62aa4d2a6858c116b` and Talkies v1.3.0 at `7559a35fdc8eeb973e60fd8e5e992a5994dd858a`. The Home change routes chart artwork to the visible-card loader. The pinned application-context network lookups and Talkies adaptations carry forward from .178.

On the Redmi, the signed .179 update preserved Home, app identity, grants, services and the TMDB key. Before-and-after screenshots of The Fellowship of the Ring showed the preview replaced by the sharper poster in the details panel. Release lint, 27 targeted Android tests and the online release gate passed.

## Sweep TV .180 · December 1, 2026

Reviewed the IMDb shelf layout change against .179. CleanYourTV v3.6.0 remains pinned at `f63a1ebcdcd63aae1ec1b6f62aa4d2a6858c116b` and stable Talkies v1.3.0 at `7559a35fdc8eeb973e60fd8e5e992a5994dd858a`. Both application-context network lookups and the existing Talkies adaptations carry forward. A short IMDb shelf uses one card per eligible title, with bounded remote navigation.

The signed .180 build passed release lint, 23 targeted Android tests and the online release gate. Installed it on the living room Xiaomi. The Hindi IMDb shelf showed both films once, and the remote stopped at each end.

## Sweep TV .181 · December 1, 2026

Verified CleanYourTV v3.6.0 at `f63a1ebcdcd63aae1ec1b6f62aa4d2a6858c116b` and Talkies v1.3.0 at `7559a35fdc8eeb973e60fd8e5e992a5994dd858a`. The release adds a verified Hindi supplement to IMDb Top Rated using Sweep’s existing publisher, regional archive and portrait renderer. The pinned shared source and its lock carry forward.

The signed .181 build passed lint, 26 targeted Android tests and the online preflight. Installed it on the living room Xiaomi. Its Hindi IMDb shelf showed ten distinct films and wrapped from Dil Chahta Hai back to 12th Fail. The published archive contained 19 distinct eligible Hindi films for the TV’s streaming apps, with posters verified by hash.

## Sweep TV .182 · December 1, 2026

Reviewed the IMDb shelf additions against .181. The pinned CleanYourTV v3.6.0 source at `f63a1ebcdcd63aae1ec1b6f62aa4d2a6858c116b` retains both application-context network lookups in Home. The stable Talkies v1.3.0 source at `7559a35fdc8eeb973e60fd8e5e992a5994dd858a` and its existing adaptations carry forward. Sweep adds a separately configurable Top TV Shows row and displays the eligible Hindi movie selection in full.

Release lint, 30 targeted Android tests and the online preflight passed. The published archive matched both IMDb movie charts and the TV chart by ID and rank. All published chart portraits passed digest verification.

## Sweep TV .183 · December 1, 2026

Reviewed the IMDb visibility rule against .182. CleanYourTV v3.6.0 at `f63a1ebcdcd63aae1ec1b6f62aa4d2a6858c116b` still uses the reviewed application-context network lookups in Sweep Home. Stable Talkies v1.3.0 remains at `7559a35fdc8eeb973e60fd8e5e992a5994dd858a`. Both IMDb shelves check their filtered counts against the number of distinct posters needed for one screen.

Release lint, 25 targeted Android tests and the online preflight passed. The live catalogue yields 19 Hindi movies and four Hindi series for the living room TV’s installed providers at the default rating threshold. The TV was offline during installation checks.

## Sweep TV .184 · December 2, 2026

Reviewed the top reel changes against .183. CleanYourTV v3.6.0 at `f63a1ebcdcd63aae1ec1b6f62aa4d2a6858c116b` retains the reviewed application-context lookups in Sweep Home. Stable Talkies v1.3.0 remains pinned at `7559a35fdc8eeb973e60fd8e5e992a5994dd858a`. The top reel reselects six-hour windows and uses verified provider offers for a short Trending pool.

Installed signed .184 over .181 on the living room Xiaomi and verified the Hindi Trending and Recently Released tabs and Our Recommendations. The 27 focused Android tests, release lint and online preflight passed. The broader Home suite reproduced the same 16 failures with the previous reel code and with .184.

## Sweep TV .185 · December 2, 2026

Reviewed Home’s idle carousel against .184. CleanYourTV v3.6.0 remains pinned at `f63a1ebcdcd63aae1ec1b6f62aa4d2a6858c116b` with both application-context network lookups intact. Stable Talkies v1.3.0 remains pinned at `7559a35fdc8eeb973e60fd8e5e992a5994dd858a`. The Sweep carousel now advances with card or tab focus after remote inactivity.

Installed the signed .185 build on the living room Xiaomi. The focused poster stayed in place after a remote input and advanced on each of the next two twenty-second idle intervals. Release lint, 24 targeted Android tests and the online preflight passed.

## Sweep TV .186 · December 2, 2026

Rechecked CleanYourTV v3.6.0 at `f63a1ebcdcd63aae1ec1b6f62aa4d2a6858c116b` and Talkies v1.3.0 at `7559a35fdc8eeb973e60fd8e5e992a5994dd858a`. The reviewed Home network lookups and the Talkies playback-state and package tracking adaptations carry forward at the same source commits. Sweep's Our Recommendations row now selects up to 16 distinct films and series with a debut date within the last three years.

Release lint, 26 targeted Android tests and the online preflight passed. Installed signed .186 over .185 on the living room Xiaomi and verified 16 distinct Hindi titles across JioHotstar, Netflix, SonyLIV and Prime Video. Cross-checked the displayed titles and release dates against the India feed. The app UID, Home selection, configured services, grants and TMDB key state were preserved.

## Sweep TV .187 · December 2, 2026

Rechecked CleanYourTV v3.6.0 at `f63a1ebcdcd63aae1ec1b6f62aa4d2a6858c116b` and Talkies v1.3.0 at `7559a35fdc8eeb973e60fd8e5e992a5994dd858a`. Sweep Home now places both IMDb chart rows after the app recommendation rows. The reviewed application-context network lookups are unchanged. The lock records the new local Home source hash at the same upstream revision. Talkies adaptations carry forward.

Release lint, 24 targeted Android tests and the online preflight passed. Installed signed .187 over .186 on the living room Xiaomi and verified that IMDb Top Rated appears immediately after SonyLIV, the last app recommendation row on that profile. The app UID, Home selection, configured services, grants and TMDB key state were preserved.

## Sweep TV .188 · December 2, 2026

Rechecked CleanYourTV v3.6.0 at `f63a1ebcdcd63aae1ec1b6f62aa4d2a6858c116b` and Talkies v1.3.0 at `7559a35fdc8eeb973e60fd8e5e992a5994dd858a`. The existing reviewed adaptations carry forward. Sweep app recommendations rank titles by age and chart presence, with older offers filling unused slots. The source locks remain at the same reviewed revisions.

Release lint, 25 targeted Android tests and the online preflight passed. Installed signed .188 over .187 on the living room Xiaomi and verified the leading titles in all four app rows under the Hindi profile. Prime Video put its two recent titles first, while SonyLIV put all five recent titles ahead of older picks. The app UID, Home selection, configured services, grants and TMDB key state were preserved.

## Sweep TV .189 · December 2, 2026

Rechecked CleanYourTV v3.6.0 at `f63a1ebcdcd63aae1ec1b6f62aa4d2a6858c116b` and Talkies v1.3.0 at `7559a35fdc8eeb973e60fd8e5e992a5994dd858a`. Sweep filters the generic Prime Video app-published preview channel when listing Android TV channels. The managed Prime Video recommendation row is independent of those channels. Existing upstream adaptations and their pinned source reviews carry forward.

Release lint, 23 focused Android tests and the online preflight passed. The separate keyless Home startup test reproduced its existing visibility assertion failure. Installed signed .189 over .188 on the living room Xiaomi and verified that Prime Video Recommendations still appears and Spotify now leads directly to All apps. The app UID, Home selection, configured services, grants and TMDB key state were preserved.

## Sweep TV .190 · December 2, 2026

Rechecked CleanYourTV v3.6.0 at `f63a1ebcdcd63aae1ec1b6f62aa4d2a6858c116b` and Talkies v1.3.0 at `7559a35fdc8eeb973e60fd8e5e992a5994dd858a`. The reviewed Home network lookups and Talkies adaptations carry forward. The lock records the new local Home hash for the top reel artwork change. Sweep uses the regional artwork archive to expand the focused card for visually reviewed title-bearing banners.

Release lint, 48 focused Android tests and the online preflight passed. Installed signed .190 over .189 on the living room Xiaomi. Ali Baba aur 40 Bhoot expanded to show its full title-bearing banner on focus and returned to its portrait when focus moved to Hunkkaar: The Roar. The app UID, Home selection, configured services, grants and TMDB key state were preserved.

## Sweep TV .191 · December 2, 2026

Rechecked stable CleanYourTV v3.6.0 at `f63a1ebcdcd63aae1ec1b6f62aa4d2a6858c116b` and Talkies v1.3.0 at `7559a35fdc8eeb973e60fd8e5e992a5994dd858a`. Sweep Home expands the selected card across the three top tabs and falls back to matching landscape assets or a wide portrait-and-title card. The lock records the local Home hash. The two reviewed application-context network lookups and the Talkies adaptations carry forward.

The signed build passed release lint, 44 focused Android tests and the online preflight. Installed .191 over .190 on the living-room Xiaomi. Tested focused landscape artwork in Continue Watching, Trending and Recently Released. The app identity, Home selection, configured services, existing app-op entries and TMDB key state were preserved.

## Sweep TV .192 · December 2, 2026

CleanYourTV v3.6.0 at `f63a1ebcdcd63aae1ec1b6f62aa4d2a6858c116b` and Talkies v1.3.0 at `7559a35fdc8eeb973e60fd8e5e992a5994dd858a` remain the latest stable sources. The reviewed adapters and pins carry forward. During the .191 TV check Chaar Yaar displayed a corrupt cached background. The fallback now checks the matched, hash-verified regional archive before the cached catalogue background.

The signed build passed lint, 44 focused Android tests and the online preflight. Updated the living-room Xiaomi in place and confirmed Chaar Yaar now shows its landscape cover. Existing app identity, Home selection, configured services, app-op entries and TMDB key state were preserved.

## Sweep TV .194 · December 2, 2026

Rechecked CleanYourTV v3.6.0 at `f63a1ebcdcd63aae1ec1b6f62aa4d2a6858c116b` and Talkies v1.3.0 at `7559a35fdc8eeb973e60fd8e5e992a5994dd858a`. Sweep TV uses portrait-only movie and TV cards across Home and in title details. The shared reel scrolls with constant card dimensions through focus changes. The local Home digest records the changes and the upstream pins carry forward.

The signed build passed lint, 45 targeted Android tests and the online preflight. Installed .194 on the living-room Xiaomi and checked portrait dimensions across all three top tabs and the lower recommendation rows while moving focus. The app identity, Home choice, configured services, app-op entries and TMDB key state carried over.

## Sweep TV .195 · December 2, 2026

Rechecked stable CleanYourTV v3.6.0 at `f63a1ebcdcd63aae1ec1b6f62aa4d2a6858c116b` and Talkies v1.3.0 at `7559a35fdc8eeb973e60fd8e5e992a5994dd858a`. This release adjusts Sweep TV’s ranking for the top Trending and Recently Released tabs. The reviewed shared components and pinned source revisions carry forward.

The signed build passed lint, 32 targeted Android tests, and the online preflight. Against the December 2 India catalogue, all 12 Trending picks were within 365 days in both the all-language and Hindi samples. Recently Released contained 12 titles in the all-language sample and nine in the Hindi sample, all within 90 days.

## Sweep TV .196 · December 4, 2026

Rechecked CleanYourTV v3.6.0 at `f63a1ebcdcd63aae1ec1b6f62aa4d2a6858c116b` and Talkies v1.3.0 at `7559a35fdc8eeb973e60fd8e5e992a5994dd858a`. Home defers applying background row changes while the user navigates and avoids replaying a backlog of vertical arrow events. Artwork visibility checks run together before the next frame. The local digest records the Home changes, including the two preserved network-manager lookups. Both upstream pins carry forward.

The signed build passed release lint, 12 focused Android tests and the online preflight, including 11 upstream gate tests. The two navigation regressions failed on the .195 source and passed with the fix. Two other Home preview tests failed in both runs. Installed .196 over .194 on the living-room Xiaomi and reached the same section after eight Down presses. Across three runs per build, median 90th-percentile frame time was 20 ms on .194 and 18 ms on .196. The first .196 run reached 30 ms, so the runs do not establish a consistent improvement in frame timing. The app identity, Home choice, configured services, existing app-op entries and TMDB key state carried over.

## 1.3.0-sweep.197 · 10 December 2026

Reviewed CleanYourTV v3.7.0 at `e48b61303a96f5b1af30b9b879355d3d8863c72a`
against v3.6.0. ServiceRepair is identical. The application-context network
lookup still matches. The installer changes for alternate package names and
stock-launcher disabling do not apply to Sweep TV's in-place update.
Adapted WallpaperPlayer's sRGB decode and the stopped-Home pressure check
in MainActivity/MemoryTrimPolicy to Sweep TV's wallpaper and thumbnail cache.
The user's visible posters, Home choices and remote settings are preserved.
The immediate vertical focus transition is specific to Sweep TV.
Talkies v1.3.0 still resolves to `7559a35fdc8eeb973e60fd8e5e992a5994dd858a`,
the previously reviewed source for the media-session and title-row adaptations.

The .198 device test uses the same CleanYourTV and Talkies pins. It additionally skips full-screen artwork glow fades on vertical moves and retains poster placeholder layout during loading.

Sweep TV .199 rechecked CleanYourTV v3.7.0 (e48b61303a96f5b1af30b9b879355d3d8863c72a) and Talkies v1.3.0 (7559a35fdc8eeb973e60fd8e5e992a5994dd858a). Both resolve to the previously reviewed source. This release restores bounded-duration, interruptible Sweep TV Home transitions.

Sweep TV .200 rechecked stable CleanYourTV v3.7.0 at `e48b61303a96f5b1af30b9b879355d3d8863c72a` and Talkies v1.3.0 at `7559a35fdc8eeb973e60fd8e5e992a5994dd858a`. The reviewed upstream sources are unchanged. This Sweep-specific update limits off-screen shelf rendering, avoids redundant reel layout, prepares poster textures and removes the two publisher shelves identified on the Xiaomi.

Sweep TV .201 uses the verified CleanYourTV v3.7.0 source at `e48b61303a96f5b1af30b9b879355d3d8863c72a` and Talkies v1.3.0 at `7559a35fdc8eeb973e60fd8e5e992a5994dd858a`. Both stable releases match the existing review. Sweep-specific change: Opaque posters cover the card in one pass. Missing and transparent artwork retains the theme background.

Sweep TV .202 uses the verified CleanYourTV v3.7.0 source at `e48b61303a96f5b1af30b9b879355d3d8863c72a` and Talkies v1.3.0 at `7559a35fdc8eeb973e60fd8e5e992a5994dd858a`. Both stable releases match the existing review. Sweep-specific change: Long poster shelves reuse a screenful of cards and a small navigation buffer while keeping every title accessible.

Sweep TV .203 uses the verified CleanYourTV v3.7.0 source at `e48b61303a96f5b1af30b9b879355d3d8863c72a` and Talkies v1.3.0 at `7559a35fdc8eeb973e60fd8e5e992a5994dd858a`. Both stable releases match the existing review. Sweep-specific change: Shelf animation repositions already-bound cards. Rating and provider badges are reused as new titles enter the buffer.

Sweep TV .204 uses the verified CleanYourTV v3.7.0 source at `e48b61303a96f5b1af30b9b879355d3d8863c72a` and Talkies v1.3.0 at `7559a35fdc8eeb973e60fd8e5e992a5994dd858a`. Both stable releases match the existing review. Sweep-specific change: Home content now glides into place when returning from an app. You can navigate immediately.

Sweep TV .205 uses the verified CleanYourTV v3.7.0 source at `e48b61303a96f5b1af30b9b879355d3d8863c72a` and Talkies v1.3.0 at `7559a35fdc8eeb973e60fd8e5e992a5994dd858a`. Both stable releases match the existing review. Sweep-specific change: Returning Home starts a more visible upward glide after the launcher window gains focus.

Sweep TV .206 uses the verified CleanYourTV v3.7.0 source at `e48b61303a96f5b1af30b9b879355d3d8863c72a` and Talkies v1.3.0 at `7559a35fdc8eeb973e60fd8e5e992a5994dd858a`. Both stable releases match the existing review. Sweep-specific change: Sweep TV checks for official updates on Home. Install from the bell or System settings. Compatible TVs can opt into automatic updates.

The .206 companion review covered Free My TV v2.0.0 (`eb943afe`, Spring and
phone setup), Matinee v1.6.25 (`07a9e892`, speed test and update bell), Luma
v2.8.1 (`25d6c828`, devices), GlassLauncher v2.3 (`144851f9`, tile artwork)
and tv-vibehack's control-center branch (`da480b10`). The new installer uses
Android PackageInstaller and Sweep TV's official release metadata. GlassLauncher's
high-density icon approach is already present. Sweep now keeps unaffected app
artwork when packages change. Aerial Views 1.9.1 (`0baa5ac8`) contains its own
DreamService and updater fixes and remains independently distributed.

## .207 • 19 December 2026

CleanYourTV stable v3.7.0 at `e48b61303a96f5b1af30b9b879355d3d8863c72a`
and Talkies v1.3.0 at `7559a35fdc8eeb973e60fd8e5e992a5994dd858a` remain
at the reviewed revisions. Retained service recovery, Home handover, the
network application context, portrait rendering and playback integration.
CleanYourTV examples for MOOQ0, MOOQ2 and MOOQ3 are comparison material.
No exact MOOQ1 profile was found. No cleanup or key changes were imported.

Matinee v1.6.28 at `ebe93e482138b36167e0decc12e15495659fa8a4` follows
v1.6.25. Adapted the off-main memory query from
`10f573a1d4003fb9d89e6952f62fd6147f2028d3` and permission availability
from `0f6180fa42af1524015a488aa77b9c2aee6ea93c`. WatchNext already trims
titles and omits repeated episode names as in `6c4bda570ddc9a6d9b64a77abe7c2fe561229817`.
Retained the existing speed test, HDMI device names and update flow.

Other reviewed pins remain unchanged. Luma v2.8.1 (HDMI) `25d6c82810b6f6832fc7c139d7ddeb0dfe8671f0`,
GlassLauncher v2.3 (tiles) `144851f9f28fd823897aff17da8424396d54410c`,
Free My TV v2.0.0 (springs and phone setup) `eb943afe0b713b2b947c096ee1e7ff0ee0430a40`,
tv-vibehack pr/control-center (sleep timer) `da480b1011f239b887902a6a2565a79372c40bcd`.
The alarm fallback is local. Aerial Views 1.9.1 `0baa5ac8a3afcb788c0b5d477063828f3415c432`
remains independent. Twemoji v17.0.3 `b6b55fef1e8636b540a6d016a4729ca8cdf2e60b`
is an artwork reference. No new artwork was imported.

## .208 • 19 December 2026

Rechecked CleanYourTV v3.7.0 at `e48b61303a96f5b1af30b9b879355d3d8863c72a`
and Talkies v1.3.0 at `7559a35fdc8eeb973e60fd8e5e992a5994dd858a` for
Home lifecycle, poster loading and cache management. The companion releases
and control-center branch reviewed above remain unchanged. The suspend,
pressure trim and visible poster rebind changes are local to Sweep TV.
No new shared components, services, device profiles or artwork were added.

## .209 • 19 December 2026

The online source check confirmed CleanYourTV v3.7.0 at
`e48b61303a96f5b1af30b9b879355d3d8863c72a`. Rechecked the verified Home
handover, network context and service recovery adaptation. No stock package
changes are bundled. Talkies stable v1.3.0 is still
`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`. Reviewed session capture,
Home and row preparation. Its main branch at
`ec7b1d089465989a0d8f7490f7458798a9d3a1fe` has five additional changes
around Recents cards, double Home, clock, menu application and remote power.
These are outside the stable pin. Delaying single Home to distinguish a double
press and adding heavier Recents artwork would change Sweep's interaction
and memory tradeoffs. Kept the existing gestures, portrait shelves and dock.

Matinee v1.6.28, Luma v2.8.1, Free My TV v2.0.0, GlassLauncher v2.3,
Aerial Views 1.9.1 and tv-vibehack pr/control-center
`da480b1011f239b887902a6a2565a79372c40bcd` remain at the .207 review
revisions. No screensaver integration or shared artwork changes. The
adaptive poster budget, queued session saves, shelf coordinator and setup
state checks are local changes. Retained all existing licenses.

## .210 • 19 December 2026

Repeat checks verified CleanYourTV v3.7.0
`e48b61303a96f5b1af30b9b879355d3d8863c72a`, Talkies v1.3.0
`7559a35fdc8eeb973e60fd8e5e992a5994dd858a`, Talkies main
`ec7b1d089465989a0d8f7490f7458798a9d3a1fe` and the companion versions
listed in .209. Reviewed the Home activity launch path, Home handover and
helper. The two-task fix is specific to Sweep running first as an app and
then as Android Home. There are no new upstream imports or device rules.

## Sweep .211 · local recommendation delivery candidate

CleanYourTV v3.7.0 at `e48b61303a96f5b1af30b9b879355d3d8863c72a` remained the latest stable version in the online preflight. Reviewed Home and the poster cache and decoding paths against the existing Sweep adaptations. Kept the existing upstream pin, refreshed the local Home digest and retained separate regional assets with verified identity and dimensions.

Talkies v1.3.0 at `7559a35fdc8eeb973e60fd8e5e992a5994dd858a` couples some poster availability to backdrop retrieval. Sweep keeps usable portraits when a wide image fails. Reviewed main at `ec7b1d089465989a0d8f7490f7458798a9d3a1fe`. Its Recents, sleep and remote work falls outside this update.

Checked the remaining credited sources for applicable changes to shared components.

- Free My TV v2.0.0 at `eb943afe0b713b2b947c096ee1e7ff0ee0430a40`
- Matinee v1.6.28 at `ebe93e482138b36167e0decc12e15495659fa8a4`
- Luma 2.8.1 at `25d6c82810b6f6832fc7c139d7ddeb0dfe8671f0`
- GlassLauncher v2.3 at `144851f9f28fd823897aff17da8424396d54410c`
- tv-vibehack, branch `pr/control-center`, at `da480b1011f239b887902a6a2565a79372c40bcd`
- Twemoji v17.0.3 at `b6b55fef1e8636b540a6d016a4729ca8cdf2e60b`

No additional upstream files or licenses changed. Aerial Views, device services, remote handling and system permissions are unchanged. Local Android unit and replay tests, release assembly, lint and the online upstream check passed. This is a local candidate using the development signing setup. No TV installation or device test was performed.

## Sweep .212 · 26 December 2026

Sweep now paces held horizontal arrows by delivery time, discards stale repeats
and bounds the remaining scroll to one card on looping shelves. The selection
still advances for every fresh tap. These changes are local to Sweep Home.

Reviewed CleanYourTV v3.8.0 at `2e51b2920d3c1162cdc1cbbcb760ff745a34e29a`
against v3.7.0. ServiceRepair is unchanged. The application-context network
lookup is intact. CPU sampling, power menu and seasonal layout changes do
not change horizontal navigation. The new Hisense boot option and multi-user
guard for disabling the stock launcher do not apply to Sweep's handover,
which leaves the stock package enabled. Refreshed the verified source hashes.

Reviewed Talkies v1.4.0 at `cf6fe7e5b765edd3d074698607779648667ca471`.
Its focus dimming, Recents changes and shared scan-code handling do not pace
D-pad repeats. Main at `143be54d4c8f75502add4f43af881b58e875d4a4` adds
build changes. Free My TV v2.1.0 at `758da1dffdfc43bbc4fc4917284c0747545bfd95`
leaves the shared spring unchanged. Matinee v1.6.29 at
`3d0196d93d5d18552af450ea3f6a71443b52d9f6` has no relevant speed-test
or navigation changes. Luma, GlassLauncher, Twemoji and the tv-vibehack
`pr/control-center` branch remain at the .211 revisions. No new source
imports, permissions, system services, remote mappings or screensaver changes.

## Sweep .213 · 26 December 2026

Rechecked the CleanYourTV v3.8.0 lock at `2e51b2920d3c1162cdc1cbbcb760ff745a34e29a`
and Talkies v1.4.0 at `cf6fe7e5b765edd3d074698607779648667ca471`
with main at `143be54d4c8f75502add4f43af881b58e875d4a4`. Reviewed the
Home changes for poster loading and long-press actions. Neither supplies a
fix for the recycled cards or profile-specific recommendations in Sweep.
Free My TV v2.1.0 (`758da1dffdfc43bbc4fc4917284c0747545bfd95`) changes
photo handling separately. Matinee v1.6.30 (`428e0192bb6869fc44eec3e0dcf4172da678e0e6`)
changes Philips tuner selection and labels. Luma v2.8.1, GlassLauncher v2.3,
Twemoji v17.0.3 and tv-vibehack pr/control-center are unchanged at the .211
revisions. No new imports, permission changes or screensaver changes.

Sweep preloads local portraits beside visible reels and bounds background
thumbnail writes. Holding OK opens profile-specific hide and cached poster
choices. Continue Watching keeps its separate playback controls.

Local verification passed 274 Android tests and 127 Python checks, release
assembly and the online preflight. Release lint reported 0 errors and 74
warnings. The signed local candidate (version code 259) updated the bedroom
Redmi in place. Its installed APK hash matched. The Home resolver, accessibility
and notification listeners, app-op modes and screensaver were unchanged.
The TMDB key is in private storage and could not be independently checked.

Rapid D-pad batches in both directions showed populated portraits in three
top-row and two lower-row samples. Long-press menus offered removal on both
rows and a poster switch on a title with two local posters. The test exited
without editing the viewer's choices. Hide, restore, poster replacement and
profile isolation were tested locally. These samples cannot rule out transient
frames. The first visible thumbnail log recorded 8749 ms from artwork-loader
creation after installation, including time before any cards are bound. This
is separate from scrolling and does not measure decode time alone.

## Sweep .214 · 27 December 2026

Reverified CleanYourTV v3.8.0 at `2e51b2920d3c1162cdc1cbbcb760ff745a34e29a`.
Its Home and firmware updates have no matching self-install change.
Reviewed the installer checks and pending-action handling in Talkies v1.4.0
at `cf6fe7e5b765edd3d074698607779648667ca471` and Free My TV v2.1.0 at
`758da1dffdfc43bbc4fc4917284c0747545bfd95`. Talkies main
`143be54d4c8f75502add4f43af881b58e875d4a4` changes build documentation and
the release script. Matinee, Luma, GlassLauncher, Twemoji and tv-vibehack
pr/control-center are unchanged at the .213 review revisions.

Sweep keeps its own published-preview selection, APK hash and strict signer
checks. Home now remembers reminders per version and binds pending approval
to the exact requested release. Android retains control over installation.
No new third-party code, grants, cleanup or screensaver changes.

The online gate, 277 Android tests, 150 Python tests and release build passed.
Release lint reported 0 errors and 74 warnings. On the Android 11 living-room
MiTV-MOOQ3, .206 → .213 → .214 preserved the package UID, Home resolver,
accessibility and notification registrations, TV listings grant, app ops,
screensaver and disabled-package list. The installed .214 APK matched SHA-256
`81e89666ef6fbd0309f188e0cdadb688b505fa3773803822a96cd90abcbc9ce6`.
The private TMDB key could not be independently verified. System → Updates
reported the installed build was newer than public .196. The newer-release
dialog and declining install access were tested locally. No public rollout
or on-device install via the updater was attempted. A VisionQuest Continue
card still showed a text fallback on this TV.

## Sweep .215 · 27 December 2026 · local candidate

Checked CleanYourTV v3.8.0 at `2e51b2920d3c1162cdc1cbbcb760ff745a34e29a`
against the existing lock. Checked Talkies v1.4.0 at
`cf6fe7e5b765edd3d074698607779648667ca471` and main at
`143be54d4c8f75502add4f43af881b58e875d4a4`. Main changes build documentation
and the release script. No new applicable poster fixes or shared imports.

The other reviewed sources retain their previous revisions.

- Free My TV v2.1.0 `758da1dffdfc43bbc4fc4917284c0747545bfd95`
- Matinee v1.6.30 `428e0192bb6869fc44eec3e0dcf4172da678e0e6`
- Luma v2.8.1 `25d6c82810b6f6832fc7c139d7ddeb0dfe8671f0`
- GlassLauncher v2.3 `144851f9f28fd823897aff17da8424396d54410c`
- Twemoji v17.0.3 `b6b55fef1e8636b540a6d016a4729ca8cdf2e60b`
- tv-vibehack pr/control-center `da480b1011f239b887902a6a2565a79372c40bcd`

Sweep now selects cached portraits by local calendar day, respects profile
choices and prepares optional portraits for visible recommendations. The
six-hour recommendation refresh, shared source lock, Aerial Views, TV services,
permissions and remote controls remain unchanged.

Local checks passed for version code 261. All 281 Android tests passed,
including a staged India catalogue replay (192 initial and 96 extra entries).
All 150 Python checks passed. Release assembly and the online source gate
passed. Release lint found 0 errors and 74 warnings. No TV access, device
validation or publication took place.

## Sweep .216 · 30 December 2026

Rechecked CleanYourTV v3.8.0 `2e51b2920d3c1162cdc1cbbcb760ff745a34e29a`
against the lock. Reviewed pause, trim and banner handling. Development
`bd19f087e7cad689bceea9c2f1d95c7c92c11d82` changes banner sizing, theme
storage and OEM Home routing. Sweep already fits banners. No forced GC,
unreleased service changes, or new cleanup rules were imported.

Reviewed Talkies v1.4.0 `cf6fe7e5b765edd3d074698607779648667ca471`
for Lite effects, hidden memory handling and foreground refresh, plus main
`1b44e57eb76ce6ebf496a09484960178f49d049b` for missing-row and input guards.
Free My TV, Matinee, Luma, GlassLauncher, Twemoji and tv-vibehack
pr/control-center remain at the .215 review revisions. No new upstream
code or permissions. Sweep keeps the existing layout by default and adds
an Apps only setting. Suspend catalogue work behind playback, limit image
concurrency, release hidden images on low-RAM TVs and reduce service work
during ordinary arrow input and playback position callbacks.

The online CleanYourTV preflight passed. The signed .216 candidate (code
262) passed 290 Android tests and 150 tooling tests. Release lint reported
0 errors and 74 warnings. Updated only the living-room MiTV-MOOQ3 in place
from .214 and verified the installed APK digest, package UID, service bindings,
grants and disabled package list. Private TMDB storage was inaccessible.
See PERFORMANCE.md for the device comparison. No public rollout.

## Sweep .217 · 30 December 2026

Reviewed the Home layout, theme, artwork and foreground work against the
same pinned component sources as .216. CleanYourTV v3.8.0
`2e51b2920d3c1162cdc1cbbcb760ff745a34e29a` and main
`bd19f087e7cad689bceea9c2f1d95c7c92c11d82`, Talkies v1.4.0
`cf6fe7e5b765edd3d074698607779648667ca471` and main
`1b44e57eb76ce6ebf496a09484960178f49d049b` have no new changes since
that review. Rechecked the Free My TV, Matinee, Luma, GlassLauncher, Twemoji
and tv-vibehack pr/control-center revisions listed under .215. All match.
Aerial Views 1.9.1 `0baa5ac8a3afcb788c0b5d477063828f3415c432` is installed.
Main `bd191c124a78bf8df8f7f80afc5b410a2585b9e9` adds videos, with no
change needed to the independent screensaver integration.

The optional Essential layout uses the existing Sweep ranking and one
portrait row. Both light layouts support downsampled wallpapers. No
upstream code, permissions, remote mappings or cleanup rules added.

The signed candidate (code 263) passed the online preflight, 291 Android
tests and 150 tooling tests. Release lint reported 0 errors and 74 warnings.
The living-room Xiaomi received an in-place update. The installed APK SHA-256
matched `9502c7f3c83b9ab9640941b6208002938313fd786bed407b9e04ef20e30f32f0`.
Both services were running. Package UID, grants, resolver, screensaver and
disabled package list matched the pre-update audit. Private TMDB key state
was inaccessible. No publication or other TV update.

## Sweep .218 · 30 December 2026

Reviewed Home setup, layout selection and poster spacing against the .217
baseline. CleanYourTV v3.8.0 `2e51b2920d3c1162cdc1cbbcb760ff745a34e29a`
and main `bd19f087e7cad689bceea9c2f1d95c7c92c11d82`, Talkies v1.4.0
`cf6fe7e5b765edd3d074698607779648667ca471` and main
`1b44e57eb76ce6ebf496a09484960178f49d049b` are unchanged. Rechecked
the .215 Free My TV, Matinee, Luma, GlassLauncher, Twemoji and tv-vibehack
pr/control-center revisions. Aerial Views 1.9.1 and its main branch match
the .217 review. No new upstream changes apply to these components.

The first launch offers Apps only, Essential and Full before Finish setup.
Upgrades keep the current layout. Quick settings and Appearance use the same
picker. Poster spacing is 12 dp and the top shelf and dock sit closer to the
header. No changes to playback, screensaver integration or TV permissions.

Signed .218 (264) passed the online preflight, 293 Android tests and
150 tooling tests. Release lint completed with 0 errors and 74 warnings.
First-launch paths were tested locally. The living-room Xiaomi retained
Full on upgrade, then switched back to its original Essential layout via
Quick settings. The installed APK matched SHA-256
`574754006c26b401699e5563856d888c057c329650e190de5d64be245dbee071`.
The UID, grants, Home resolver, disabled packages and screensaver matched
the previous audit. Both services ran. The private TMDB key could not be
verified. In one 16-key Essential navigation sample, Android recorded 418
frames, 0 janky frames, 8 ms p95, 9 ms p99 and 15 high input latency events.
This checks launcher rendering only. No other device or public rollout.

## Sweep .219 · 30 December 2026

Rechecked the header and feed paths against CleanYourTV v3.8.0
`2e51b2920d3c1162cdc1cbbcb760ff745a34e29a` and main
`bd19f087e7cad689bceea9c2f1d95c7c92c11d82`, Talkies v1.4.0
`cf6fe7e5b765edd3d074698607779648667ca471` and main
`1b44e57eb76ce6ebf496a09484960178f49d049b`. These match .218. Free My TV,
Matinee, Luma, GlassLauncher, Twemoji and tv-vibehack pr/control-center
match the .215 review. Aerial Views 1.9.1 and main are unchanged.
No applicable upstream change or new dependency.

Essential shows AQI and one stock or index at a time. It uses the existing
Yahoo Finance chart source for equities and indices. A separate AQI cache
keeps headline and calendar data out of the light layout, without resetting
the Full cache or marking its feeds current. Apps only still skips widgets.

Signed .219 (265) passed the online preflight, 295 Android tests and 150
tooling tests. Release lint reported 0 errors and 74 warnings. Installed in
place on the living-room Xiaomi with matching SHA-256
`692415ac8af9c91b0fda611ae2fe298e525f372d94b773a09af24db061d41be5`.
The package UID, grants, app ops, Home resolver, disabled package list and
screensaver matched the pre-update audit. Both services ran. Private TMDB
key presence could not be independently verified. Confirmed the NVIDIA and
New Delhi AQI tiles on Essential. One 16-key navigation sample recorded 417
frames, 0 janky frames, 0 high input latency events and 8 ms p95. No recent
Sweep crash or ANR events were found. No publication or other TV update.

## Sweep .220 · 30 December 2026

Rechecked CleanYourTV v3.8.0 `2e51b2920d3c1162cdc1cbbcb760ff745a34e29a`
and main `bd19f087e7cad689bceea9c2f1d95c7c92c11d82`, Talkies v1.4.0
`cf6fe7e5b765edd3d074698607779648667ca471` and main
`1b44e57eb76ce6ebf496a09484960178f49d049b`. The remaining .215 references
(Free My TV, Matinee, Luma, GlassLauncher, Twemoji, tv-vibehack pr/control-center)
and Aerial Views 1.9.1 and main match .219. The layout picker is local to
Sweep. No new upstream code or changes to service or permissions are needed.

Build 266 passed online preflight, Android unit tests, release build and lint
(0 errors, 74 warnings) and 150 tooling tests. The signed test APK SHA-256
`04802a9e545e0fb2520ba9210bfb4492f6f3c0a3d21753e955ad39b77e8bcc88`
matched the in-place installation on the living-room Xiaomi. Confirmed the
left switch and check on Essential, switched to Full with the remote and
reopened the picker to verify Full. First run was tested locally. The UID,
Home resolver, grants, app ops, screensaver and disabled packages were
unchanged. Both services ran. Private TMDB key status was inaccessible.

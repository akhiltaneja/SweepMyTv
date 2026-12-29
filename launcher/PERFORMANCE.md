# Launcher performance, build 50

The TV benchmark uses the physical Redmi/MiTV-MOOQ1 (Android 10, 1080p UI) with the same arrows-only sequence before and after. It never opens a title or changes Android display settings, disabled apps, permissions, launcher defaults, or home-section choices.

## Changes

- `CardArtwork` decodes photos to the actual card's pixel dimensions, including focus enlargement. It reads bounds first, subsamples before allocating, and never enlarges/sharpens the source. Downloaded source files are unchanged. Portrait fallback artwork keeps its existing fit behavior.
- An 8 MiB decoded-image cache reuses artwork during navigation. Decode work has a dedicated background worker, so provider queries, image downloads and update checks cannot queue ahead of visible card decoding. Replaced rows invalidate old image requests, and Activity destruction closes the worker.
- `PicksRow` measures only children whose widths change and lays them out locally during its spring, instead of requesting a whole-page layout every animation frame. Progress bars use a width-independent fill transform. Rebuilding or detaching a row cancels its old animation callback.
- The unresolved physical Volume hold issue has limited diagnostics for Volume Up/Down events only: action, scan code, repeat count and delivery delay. No other keys, screen content, credentials or text are logged. No new speculative volume mapping is applied in this build.

## Verification

`dist/performance-validation.json` holds the measured before/after results and device-preservation checks. `research/performance-2026-11-03/` contains private raw frame and memory captures. The warm-navigation baseline on build 49 was 97 janky frames out of 1779 (5.45%), with a 17 ms 95th percentile. This is distinct from the older mixed startup frame history (21.39%); that older sample is not a controlled cold-start comparison.

Frame timing and memory vary with other TV apps, provider publication and GPU caches. The benchmark measures the launcher's UI, not streaming playback or the whole TV firmware. A physical volume hold still needs a matching remote event sample; injected keys do not prove that path.

Reference: [Android bitmap loading guidance](https://developer.android.com/topic/performance/graphics/load-bitmap).

## F1 drawing and warm-resume work — builds 69–70

- F1 photos, logos and circuit assets load on one background-priority worker.
  Cards hold prepared images, so drawing and the countdown tick perform no asset
  I/O or bitmap decoding. Images are subsampled before allocation and sized for
  their displayed role: small avatars, circuit outline, car image or leader photo.
  Avatar allocations cover the visible face crop of the tall body-portrait assets,
  and leader photos retain their original display coverage. Android's
  `prepareToDraw()` hint runs after decoding on the worker. Original bundled
  source assets and the existing layout remain unchanged.
- The shared F1 bitmap cache remains bounded at 4 MiB. Detached cards cancel queued
  work, drop their image references and reject callbacks from older attachments.
  Missing bundled keys are remembered for the process rather than reopened during
  redraws. No network or new library is involved in this rendering change.
- Build 70 preserves full theme setup on the first resume. Later Home returns
  within the same cached sky-palette minute retain theme objects
  and surfaces. A new minute, changed weather sample/timezone, or appearance choice
  still refreshes the theme. Existing Home-return row deferral stays in place.
- Regression checks cover real asset preparation and dimensions, repeated draws
  without cache misses, detach/reattach callback isolation, unchanged-theme reuse,
  changed solar colours, row retention and navigation.

The physical-TV comparison protocol and raw captures are in
`research/performance-2026-11-10/`. The final comparison belongs to
`dist/performance-pass-validation.json` once the candidate has passed device QA.
No Android settings, grants, packages, cleanup state or remote mappings are changed.
The physical volume-hold investigation remains paused.

References: [Bitmap threading](https://developer.android.com/develop/ui/views/graphics)
[display-sized bitmap decoding](https://developer.android.com/topic/performance/graphics/load-bitmap),
and [early texture preparation](https://developer.android.com/topic/performance/issues/render).

### Final physical-TV result (build 70)

The completed candidate uses about 13.34 MiB less total launcher PSS than the
freshly reinstalled build-68 control after the same route (223,671 vs 237,336 KiB).
This is a post-route sample without forcing GC; it is not whole-device free RAM.
Final scrolling trials reported 10.55% and 0.71% janky frames (18 and 13 ms p95),
versus 11.29% and 2.61% (19 and 14 ms p95) for the fresh previous-build control.
The longer-warmed initial baseline was 6.11% and 2.74%, illustrating variability.
Home-return frame results were mixed and do not establish a consistent gain.
Do not market this as a universal FPS improvement or claim all stutter is fixed.

The final size/crop/render checks ran six focused Android tests plus ten release
checks, with release build/lint passing. The preceding build-70 startup/theme
candidate passed twelve relevant tests before the face-crop sizing correction;
build 69 passed twenty-one relevant tests earlier. Actual-TV checks confirmed
sharp driver faces, logos, navigation, saved resume/progress, and original title
artwork. App/grant/accessibility/key preservation checks passed. No Android
settings, ART compilation mode or paused volume behavior were changed.

## Living-room Xiaomi Home navigation, December 10, 2026

The same Xiaomi MiTV-MOOQ3 ran two passes on each signed build. Each pass started at Home and sent four Down and four Up presses with the same pacing. Android gfxinfo and frame timestamps were sampled with screen recording off.

| Build and pass | Frames marked janky / rendered | Median frame | 90th percentile | Slow bitmap uploads |
| --- | ---: | ---: | ---: | ---: |
| .199, first | 61 / 85 | 19.2 ms | 24.6 ms | 7 |
| .199, second | 59 / 75 | 19.9 ms | 26.3 ms | 8 |
| .200, first | 21 / 93 | 14.4 ms | 23.2 ms | 0 |
| .200, second | 8 / 81 | 13.5 ms | 19.3 ms | 0 |

Median time from render-thread sync to swap fell from 13.5–13.7 ms to 8.9–9.2 ms. The patch keeps the vertical slide and focus animations, skips drawing off-screen shelves, prepares poster textures after decoding, and skips redundant reel layout. It also removes two publisher shelves. The combined test measures all these changes together. Some frames still miss their deadlines.

### Poster rendering and long shelves, builds .201–.203

On the same Xiaomi, each pass sent four Down and four Up presses on Home with recording off. Measurements below use a new .200 baseline from the same session. Each cell lists the first and second pass separately.

| Build | Median frame (ms) | 90th-percentile frame (ms) | Frames marked janky / rendered |
| --- | --- | --- | --- |
| .200, baseline | 14.6 / 13.6 | 31.4 / 19.9 | 19/83 and 9/76 |
| .201, skip covered poster backgrounds | 14.4 / 12.8 | 35.9 / 16.5 | 23/81 and 7/77 |
| .202, bounded poster views | 12.3 / 11.6 | 30.1 / 16.4 | 15/93 and 6/88 |
| .203, bind on navigation and reuse badges | 12.0 / 11.5 | 21.9 / 14.1 | 14/88 and 3/85 |

The poster-only change had mixed timing. The combined .203 build used 750 Home views and 805 kB of render nodes, compared with 1,087 views and 1,171 kB on .201. Long title shelves retain the full list of titles and bind a screenful plus four buffer slots. Short shelves, music and sports layouts keep their existing geometry. Two passes on one TV establish a device result only. In the early horizontal trials, Home could preserve the Continue selection and a subsequent Up press could focus the header, so those timings are excluded from comparisons.

For a visual check on .203, focus started on Koffee With Karan in Continue. Thirteen Right presses selected Batman: Knightfall Part 1 in Trending, and thirteen Left presses restored Koffee With Karan. The TV captures showed the corresponding caption, selected poster, progress and provider badge.

With the starting focus reset before each horizontal trial, 14 Right and 14 Left presses on .203 produced 8/1,007 and 5/986 janky frames. Both runs recorded zero slow bitmap uploads. The most recent frame samples per run had 90th-percentile durations of 12.5 ms and 10.8 ms.

### Bedroom Redmi MiTV-MOOQ1, 19 December 2026

Android 10, 1,841,840 KiB physical RAM. On each pass, reset Sweep's gfxinfo,
send Down ×4, Up ×4, Right, Left three times with 350 ms sleeps between
ADB key commands, wait two seconds and read gfxinfo. Screen recording was
off. Values are from the first aggregate block. PSS is a snapshot of
proportional memory in KiB after navigation.

| Build | Janky / rendered | Rate | p50 / p90 / p95 / p99 ms | Deadline misses | Slow bitmap uploads | PSS KiB |
| --- | --- | --- | --- | --- | --- | --- |
| .179 original | 319 / 1200 | 26.58% | 13 / 19 / 20 / 25 | 28 | 3 | 136746 |
| .207 | 20 / 459 | 4.36% | 9 / 13 / 15 / 28 | 14 | 1 | 152909 |
| .207 after app switches | 9 / 453 | 1.99% | 9 / 12 / 14 / 22 | 5 | 0 | 102327 |
| .208 | 15 / 439 | 3.42% | 9 / 13 / 15 / 26 | 9 | 0 | 158809 |
| .208 after switches and trim | 16 / 444 | 3.60% | 10 / 14 / 15 / 22 | 13 | 2 | 158993 |

The number of rendered frames differs between versions. These are short
device observations across many changes, with varying content and cache
state. They do not isolate any single patch. The .208 first pass had higher
PSS than .179. Android flagged high input latency on 320 of the 439 frames.
A physical remote-to-display measurement is still needed. Frame timing
alone cannot certify remote response.

#### Opening and leaving apps

Activity Manager wait times in ms on .208 were YouTube 560, JioHotstar 4006,
Netflix 1616, Prime Video 1963 and Sony LIV 1941. Each reached the correct
foreground package, and the same Sweep PID survived all five transitions.
These are mixed cold and warm launches. They do not measure playback startup.
No new app crash or ANR appeared in the observed test window. At 14:54:07–08
IST, after the Hotstar Home return, Android explicitly killed the background
YouTube, stock Home and Hotstar processes for memory. Keep the original
playback incident open until long playback and seek tests on the living-room
Xiaomi can reproduce it or provide comparable evidence.

On .208, the stock Home to Sweep resume gaps after YouTube, JioHotstar,
Prime Video and Sony LIV were 4.968, 4.571, 4.987 and 4.989 seconds. The
Netflix transition lacked a matching stock resume event. The injected key
is Android Home. A Xiaomi shortcut button can follow a different path.

#### Pressure recovery

With Sweep covered by Settings, a RUNNING_CRITICAL notification to Sweep
alone reduced observed PSS from 94,300 to 83,830 KiB over five seconds.
Native heap fell from 44,264 to 35,500 KiB. Graphics stayed at 21,588 KiB.
The same process returned directly from Settings in 18 ms of Activity
Manager wait time. A capture five seconds later showed intact portrait
art, ratings, provider badges, the dock and selected YouTube tile. A single
sample includes normal garbage collection and background activity.

### Bedroom Redmi MiTV-MOOQ1, builds .209 and .210

Repeated the .208 navigation sequence with screen recording off. PSS is a
point-in-time reading in KiB. Each trial rendered a different number of frames.

| Build | Janky / rendered | Rate | p50 / p90 / p95 / p99 ms | Misses | PSS KiB |
| --- | --- | --- | --- | --- | --- |
| .208 first | 15 / 439 | 3.42% | 9 / 13 / 15 / 26 | 9 | 158809 |
| .208 after switches and trim | 16 / 444 | 3.60% | 10 / 14 / 15 / 22 | 13 | 158993 |
| .209 first | 22 / 456 | 4.82% | 9 / 13 / 16 / 34 | 14 | 123335 |
| .209 after trim | 7 / 476 | 1.47% | 9 / 12 / 13 / 17 | 6 | 161293 |
| .210 direct Home | 20 / 460 | 4.35% | 9 / 12 / 16 / 22 | 10 | 151292 |
| .210 direct Home repeat | 12 / 468 | 2.56% | 9 / 12 / 14 / 18 | 10 | 176265 |

The .209 pressure test behind Settings measured 94,674 to 94,430 KiB over
five seconds. The same process resumed and the TV capture showed the visible
portraits and badges. Sweep's new limits affect only its artwork cache. The
navigation readings do not demonstrate consistently lower total PSS or a
clear frame-rate improvement over .208. In particular, .210's repeat PSS
was higher. The .210 trials used Android Home with stock Home disabled.
The earlier trials used explicit activity launches.

With .209, direct Home after the approved stock package change took 4 ms
and 3 ms between Settings pause and Sweep resume on single and double ADB
Home input respectively. These are Android lifecycle events. The old
approximately five-second secondary launcher stage was absent. On .210
Android logged an app-requested finish for the redundant task, followed
by destruction at 15:41:01.789. One HomeActivity remained.

#### Living-room playback check

On the MiTV-MOOQ3 with Sweep .206, Hotstar was paused at 24:30. The
screensaver started before the test. Waking it restored the player and
temporarily showed buffering. After playback resumed, 26 samples over
307 seconds all reported playing, with advancing SurfaceFlinger video
timestamps and the same Hotstar PID. Issued media rewind at about 66
and 186 seconds. Across those intervals, the playback clock advanced
about 7.45 and 6.42 seconds less than elapsed time respectively. This
is consistent with short backward seeks. It does not reproduce continuous
manual timeline scrubbing. Confirmed paused at 29:46 after the test.

The maximum sampled video presentation gap during the timed run was
150.8 ms. Samples contain only the most recent surface frames at each
poll, so gaps between samples are unobserved. Android reported low memory
at 15:42:34.890. There was no new Hotstar process exit, crash or ANR in
the observed run. This is a baseline on .206 and cannot establish what
.210 would do on the living-room TV.

## Living-room Xiaomi, 30 December 2026 · .216 candidate

MiTV-MOOQ3, Android 11, 1,740,488 KiB RAM and 7.3 GB available storage.
In-place signed update from .214. Use **Quick settings → Apps only** to
switch between the existing full layout and a clock, dock and app grid.
The switch preserves the configured sections, profiles and watch history.
Playback tracking remains available. The release checker stays enabled.

### Home navigation

On the physical TV, reset Android gfxinfo counters, then inject Up,
4 Right, 4 Left, 4 Down, 3 Up with 230 ms sleeps plus the input shell
overhead. These are UI frame times. They do not measure remote transport
delay. Layouts differ in how many animations each key triggers.

| Home | Janky frames | p95 / p99 ms | Post-run PSS KiB | Views |
| --- | ---: | ---: | ---: | ---: |
| .214 full, settled | 8 / 417 (1.92%) | 12 / 18 | 157937 | 741 |
| Android TV Home | 316 / 772 (40.93%) | 32 / 150 | — | — |
| .216 full, loading rows after install | 66 / 440 (15.00%) | 24 / 150 | 150560 | 726 |
| .216 full, settled | 8 / 420 (1.90%) | 12 / 17 | 201015 | 726 |
| .216 Apps only | 0 / 202 (0%) | 7 / 8 | 130795 | 97 |
| .216 Apps only, after app switches | 1 / 215 (0.47%) | 7 / 14 | 71528 | 97 |

The first full .216 run started with 100 views and ended with 726.
Immediately after the layout switch the old window was still counted.
It was gone at the end of that run. PSS also changes with Android reclaim
and swapping. No clear settled improvement for full Home. The lightweight
layout consistently drew fewer views and had shorter high-percentile frames.

### App launches and return to Home

Ran YouTube, JioHotstar, Netflix, Prime Video, YouTube in that order,
opening Home explicitly between apps. Values are Android am start -W
WaitTime in ms. Hotstar, Netflix and Prime were marked COLD. Android
marked YouTube UNKNOWN with TotalTime zero, so its timings cannot be
used as cold starts. Repeated use, playback and RAM pressure affect these
numbers. One sequence per layout, without clearing app data or rebooting.

| Home | Hotstar | Netflix | Prime | Return waits in order | Median return |
| --- | ---: | ---: | ---: | --- | ---: |
| .214 full | 3317 | 2443 | 3287 | 1535, 294, 218, 320, 428 | 320 |
| Android TV Home | 4733 | 3700 | 2501 | 458, 3173, 639, 922, 553 | 639 |
| .216 Apps only | 5457 | 2850 | 3319 | 116, 657, 241, 126, 169 | 169 |

The first .214 return was warm, the rest were hot. Hotstar resumed playback
on stock Home and Apps only, so those two runs paused to stop playback.
Home waits exclude the cost of a physical key and the time until all content
is interactive. Android also logged low memory and background process exits
with stock Home. There is no evidence of universally faster cold app launches.
Stock here means the installed Google Android TV Home, with the Sweep Home
helper stopped. Android restarted the notification listener. CleanYourTV
was reviewed as upstream source only.

### Player and controls

The original and lightweight Sweep processes measured 106862 and 68942 KiB
PSS behind Hotstar at the sampled points. During the first .216 rewind and
fast-forward run, the player stayed alive. Android counted 376 / 533 janky
Hotstar UI frames. Three video surface samples each covered about 5.2 seconds,
with a maximum observed interval of 67.6 ms. UI counters measure a different
surface from the video. The rolling sample windows can miss stalls, especially
during seeks. The test used discrete media keys, not a long timeline drag.

A second controlled run kept the same Hotstar process and episode playing.
Measured the largest SurfaceFlinger video presentation interval in the
rolling samples surrounding each seek.

| Condition | Rewind | Forward | Hotstar UI p95 | Janky UI frames |
| --- | ---: | ---: | ---: | ---: |
| .216 Apps only behind Hotstar | 1684 ms | 1118 ms | 57 ms | 446 / 516 |
| Sweep Home and helper stopped | 1101 ms | 1450 ms | 57 ms | 237 / 255 |

The listener restarted in the second condition with 0 views and 12541 KiB
PSS. A seek can itself interrupt video presentation. These gaps occurred
near the commands and are not exact measurements of button-to-picture time.
The player did not crash during the observed seeks. Removing Home did not
eliminate the gaps. The trials used different playback positions and ran
in a fixed order. They cannot separate decoder, network, OEM and app costs.
Android reported low memory and background exits with both Home choices.
The hot return median excludes rebuilding Home after a deliberate force-stop,
which took 5209 ms. Keep Home resident instead of repeatedly killing it.

After the last deliberate stop Android listed the helper as enabled but
crashed. Rebinding the original helper restored Bound services and cleared
Crashed services. Both Sweep services were running and the final package,
grants, disabled package list, screensaver and Home resolver matched the
post-install audit. Google Android TV Home remains the system resolver.
The existing helper handles routing. Private TMDB storage was inaccessible.

## Essential layout, 30 December 2026 · .217

Measured on the same living-room Xiaomi with the 16 directional inputs above.
The saved theme rotation was showing a daily photo. Apps only with wallpaper
and Essential were first tested on the initial candidate. The final .217
also snaps the focus ring after a late row layout and reports the rotating
background correctly. The last row below is that final candidate.

| Layout | Janky frames | p95 / p99 ms | Post-run PSS KiB | Views |
| --- | ---: | ---: | ---: | ---: |
| .216 Apps only, after app switches | 1 / 215 | 7 / 14 | 71528 | 97 |
| .217 Apps only with photo | 1 / 201 | 7 / 10 | 84064 | 97 |
| .217 Essential with photo, first run | 0 / 447 | 8 / 11 | 106332 | 163 |
| .217 Essential with photo, final run | 0 / 413 | 9 / 10 | 99038 | 163 |

The two Essential runs used about 97–104 MiB after scrolling. Compared
with the settled .216 full layout, fewer views and less rendering work
coincided with lower p95 frame time. Memory reclaim, caches and the different
animations make these directional comparisons. They do not assign an exact
cost to any particular widget. The .217 trial measured Home and the
screensaver, without a new streaming-app cold launch or seek benchmark.

Quick settings → Home layout switches between Apps only, Essential and
Full. Background opens Appearance in the two lighter layouts. Essential
keeps the existing fast dock and stretches the space above it only when
recommendations are available. The reel uses the regional catalogue and
existing discovery ranking with a 12-title limit, language filters, IMDb
threshold and profile exclusions. Managed artwork refresh uses a single
worker for those portraits, skipping supplemental shelves and alternate
artwork. The full metadata feed is still read and cached. Photo decode is
limited to 921600 pixels on the two lighter layouts.

Aerial Views 1.9.1 was already enabled. Both preview cycles played and
returned to the same Sweep process after Back. Maximum observed video
frame intervals were 149.7 ms over 85 frames in the first sample and
33.3 ms over 127 frames in the final sample. Clips and network conditions
can differ. The catalogue and screensaver configuration were unchanged.

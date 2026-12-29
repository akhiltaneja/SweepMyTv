<div align="center">
  <img src="docs/media/sweep.svg" alt="" width="54">
  <h1>SweepMyTV</h1>
  <p><strong>A fast, lightweight launcher for Android TV and Google TV.</strong></p>
  <p>Choose Apps only, Essential or Full. Switch layouts at any time without reinstalling.</p>
  <p><a href="https://sweepmytv.com/">SweepMyTV.com</a> · <a href="#feature-tour">Feature tour</a> · <a href="#tested-tvs">Tested TVs</a> · <a href="docs/building.md">Build from source</a> · <a href="https://github.com/akhiltaneja/SweepMyTv/releases">Releases</a></p>
</div>

![Full layout showing Trending, header widgets and the app dock on a Xiaomi TV](website/dist/assets/full/full.jpg)

## Install

For Android TV or Google TV running Android 8.0 or newer with APK installation enabled.

1. [Enable wireless debugging](https://sweepmytv.com/tutorials/wireless-debugging/) on the TV. Connect your computer to the same Wi-Fi.
2. Paste the [setup prompt](prompt.md) into **Claude Code or Codex** on your computer. It asks the assistant to find the TV, verify the newest preview and install it with ADB.
3. Open **Sweep TV**, choose your layout and follow [Finish setup](https://sweepmytv.com/tutorials/first-time-setup/).

[Install from Android or iPhone](https://sweepmytv.com/tutorials/phone/) · [Manual computer setup](https://sweepmytv.com/tutorials/laptop-adb/) · [All install methods](docs/INSTALL.md)

## Feature tour

### One app, three Home layouts

| Layout | What you see |
| --- | --- |
| Apps only | Your wallpaper, clock and app dock. No title rows. |
| Essential | The light default. One row of up to 12 picks, local AQI and a rotating stock or index. |
| Full | Continue Watching, Trending, Recently released, custom widgets and sports. |

Open **Quick settings → Home layout** or **Sweep TV settings → Appearance → Home layout**. Move the highlight with the D-pad and press OK. The tick on the left marks the active choice. Existing installs keep their layout.

![Three switches with Full selected](website/dist/assets/full/switches-full.jpg)

### Sweep Recommendation Engine v1 Beta

The hosted catalogue works without a personal API key. Sweep filters by supported installed apps, original language and minimum IMDb rating, then ranks eligible titles on your TV. The default rating is 6+. Choose another threshold or select Any rating in **Content settings**. You can also switch engines there and use TMDB with your own key.

- Trending gives priority to releases from the past year. Recently released focuses on the past 90 days.
- Hold OK to hide a recommendation for your profile. Restore it in **Content settings → Hidden titles**.
- Choose another portrait poster where available. Full can rotate artwork daily while keeping your manual choices.
- Home prepares nearby posters, adjusts its cache to device memory and pauses recommendation work while another app is open.

[Try the filters and explore local ranking](https://sweepmytv.com/recommendation-engine/). Provider coverage varies by region and plan.

| Content settings | Hold OK on a recommendation |
| --- | --- |
| ![Engine, languages, minimum IMDb rating and hidden titles](website/dist/assets/full/content-full.jpg) | ![Title actions for hiding a pick or changing the poster](website/dist/assets/full/title-options.jpg) |

### Continue Watching

In Full, move right through Continue, Trending and Recently released to loop back to the start. Resume entries depend on what supported apps share through Android TV listings and playback sessions. See [playback permissions](https://sweepmytv.com/tutorials/first-time-setup/#continue-watching).

![Continue Watching in the Full layout](website/dist/assets/full/continue-reel.jpg)

### Formula 1 and cricket

**Formula 1** shows the next race countdown, published session results, and championship standings. The free-data mode includes published results and session updates.

[![Formula 1 Race Center with Grand Prix countdown, driver standings, and race result cards](docs/media/formula-1.webp)](docs/media/formula-1.webp)

**Cricket** shows up to three scorecards, with live matches prioritized when the feed has them.

[![Three cricket scorecards with teams, scores, and match status](docs/media/cricket.webp)](docs/media/cricket.webp)

### Dock, themes, widgets and screensaver

Pin apps and adjust their size and shape. Use a wallpaper, follow daylight or draw colours from artwork. Full offers additional header widgets and sports controls. Formula 1 and cricket both start off.

![Appearance and Home layout in Full](website/dist/assets/full/settings-full.jpg)

[Browse settings](https://sweepmytv.com/tutorials/settings/) or [set up Aerial Views](https://sweepmytv.com/tutorials/settings/#screen-saver). The independent screensaver has its own installation and device requirements.

## Tested TVs

On a **Xiaomi MiTV-MOOQ3** running Android TV 11, we tested an in-place update from local build 219 to 220, changed layouts, verified the selector and checked the per-title options. The public preview was built separately on GitHub. [Browse the device reports](https://sweepmytv.com/tvs/).

The **Redmi MiTV-MOOQ1** running Android TV 10 is our reference device. On 17 November 2026, we observed Home navigation, Formula 1, cricket, and one exact Apple TV title handoff on development build `1.3.0-sweep.132`. Fresh installation, the physical Power button, and sleep and wake were outside that test pass.

Trying a different model or firmware? **[Report your TV](https://github.com/akhiltaneja/SweepMyTv/issues/new?template=tv-test.yml)** with the model, firmware, SweepMyTV version, and what you tested. The form covers installation, physical buttons, standby, restart, streaming, and HDMI.

## Optional cleanup and recovery

Install Sweep TV by itself or review cleanup separately for your exact device and firmware. On the Redmi, a separate review covered selected Xiaomi promotional services, recommendations, and analytics. Disabling unused services can free resources, with results depending on the device and packages. [CleanYourTV’s model profiles](https://cleanyour.tv/tvs) are a starting point for a device-specific review.

Before disabling anything, keep the stock launcher installed and save a record of the changes. To return to stock Home, turn off Sweep TV’s Home helper if enabled and select your original launcher in the TV’s Home app picker where available. Use the saved recovery record to restore packages changed during cleanup.

## Updates and troubleshooting

Recent builds check for updates while Home is active. Choose **Update now**, **Later** for a one-day reminder, or **System → Updates**. Builds before 206 need a one-time manual update. Automatic installation is opt-in on Android 12 and newer and remains subject to Android confirmation. [How updates work](docs/INSTALL.md#updating-sweep-tv).

Use [GitHub Releases](https://github.com/akhiltaneja/SweepMyTv/releases) for signed APKs, checksums, and component notes. An update must use the same signing certificate as the installed APK to preserve app data.

| What you see | What to check |
| --- | --- |
| APK fails to install | Check the Android version, free storage, the permission to install from the file app, and whether an existing build has a different signature. |
| Home opens the stock launcher | Check your TV’s Home picker and the optional helper under Finish setup. Sideloaded apps may need extra steps before Android lets you enable Accessibility. |
| ADB won't connect | Confirm the TV is awake, both devices are on the same network, and the IP and port match the TV’s settings. Some TVs require wireless pairing first. |
| Continue Watching is empty | Check the optional permissions in Finish setup and whether the streaming app publishes playback metadata. |
| Volume changes only one step when held | This remains an open issue on some remote setups. Include the model, firmware, and enabled remote options in your TV report. |

## Build and check

The [build guide](docs/building.md) covers tool setup, Gradle commands, installing a local APK on a test TV, signing, and the maintainer release workflow.

For the static [companion website](website/README.md), run `npm run check` and `npm run dev` from `website/`.

## Credits and licenses

- **[CleanYourTV](https://github.com/Gathin23/cleanyourtv)** contributed selected components, including accessibility service recovery. The Control Center includes code from the earlier [tv-vibehack branch](https://github.com/samdegan2311/tv-vibehack/tree/pr/control-center).
- **[Talkies](https://github.com/rajupp/talkies)** contributed code retained in parts of the title row and media-session listener.
- **[Free My TV](https://github.com/simbasjungles/free-my-tv)** and **[Project Nayuki](https://www.nayuki.io/page/qr-code-generator-library)** contributed focus motion, phone setup, and QR code generation. **[Matinee](https://github.com/Jarvis322/matinee)** contributed speed-test code, **[Luma](https://github.com/0xProbabillity/luma-tv)** helped identify HDMI devices, and **[GlassLauncher](https://github.com/tlfares/GlassLauncher)** contributed app tiles for apps without TV banners.
- **[Aerial Views](https://github.com/theothernt/AerialViews)** is the independent project behind the optional screensaver.

See the [MIT license](LICENSE) and [third-party notices](launcher/THIRD_PARTY_NOTICES.md) for copyright notices and credits for code, artwork, data feeds, and fonts.

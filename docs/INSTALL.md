# Install SweepMyTV

[Claude Code or Codex](#install-with-claude-code-or-codex) · [Android or iPhone](#install-from-your-phone) · [Laptop](#install-from-a-laptop) · [First launch](#first-launch)

SweepMyTV requires an **Android TV or Google TV device running Android 8.0 or newer** that allows APK installation. Check **Settings → About** on the device receiving the app. An Android TV streaming box connected to a Samsung or LG television can qualify even when the television itself runs a different OS.

<a name="install-with-claude-code"></a>

## Install with Claude Code or Codex

**Recommended.** A local coding assistant can download the signed SweepMyTV preview, verify its checksum, and install it over Wi-Fi.

1. Put your computer and TV on the same Wi-Fi. [Enable wireless or network debugging on the TV](https://sweepmytv.com/tutorials/wireless-debugging/).
2. Open Claude Code or Codex on your computer. In the ChatGPT desktop app, select **Codex** and start a local session. You can also use one of the other local tools below.
3. Paste the [SweepMyTV setup prompt](../prompt.md). The assistant looks for the TV on your Wi-Fi first. If prompted, choose your TV and enter its pairing code in your terminal. You only need to enter the TV’s local address if discovery fails. Once Sweep TV opens, follow the [first-launch steps](#first-launch).

### Which AI assistants can I use?

| Local tool | Account options |
| --- | --- |
| [Claude Code](https://code.claude.com/docs/en/quickstart) | Included with paid Claude plans such as Pro and Max. Claude Console billing also works. |
| [Codex CLI](https://learn.chatgpt.com/docs/codex/cli) or [ChatGPT desktop in Codex mode](https://learn.chatgpt.com/docs/app) | Sign in with **ChatGPT Free** or a paid plan. [Usage limits vary by plan.](https://help.openai.com/en/articles/11369540-using-codex-with-your-chatgpt-plan) |
| [Gemini CLI](https://geminicli.com/docs/get-started/installation/) | [Free tier](https://geminicli.com/plans/) with a personal Google account, subject to usage limits. |
| [GitHub Copilot CLI](https://docs.github.com/en/copilot/get-started/cli-quickstart) | Available with [Copilot Free](https://docs.github.com/en/copilot/get-started/plans) and paid plans. |

**Using ChatGPT or Gemini in a browser?** Paste the same prompt and add “Give me one step at a time and wait for my result.” Run the commands it gives you in your computer’s terminal.

<a name="install-from-an-android-phone"></a>

## Install from your phone

Follow the [phone install guide](https://sweepmytv.com/tutorials/phone/) for Android and iPhone. Download the signed installer, open [LocalSend](https://localsend.org/download) on both your phone and TV, and send the file over the same Wi-Fi. On the TV, open **Install unknown apps** in Settings and enable **Allow from this source** for your file manager. Then use the file manager to open the APK from Downloads and install SweepMyTV. Follow the [first-launch steps](#first-launch).

If the TV shows **App blocked to protect your device**, leave Play Protect enabled and [report the TV model and exact message](https://github.com/akhiltaneja/SweepMyTv/issues/new?template=tv-test.yml).

## Install from a laptop

1. Download and extract [Android Platform Tools](https://developer.android.com/tools/releases/platform-tools) for macOS, Windows, or Linux. Open a terminal in the extracted directory. The examples use `adb`. Use `./adb` on macOS or Linux, or `.\adb.exe` in PowerShell if it is outside your PATH.
2. Download `sweep-tv.apk` and `SHA256SUMS` from the Assets section of the [newest published preview](https://github.com/akhiltaneja/SweepMyTv/releases). Verify the APK’s SHA-256 against the matching line in `SHA256SUMS`. Run `shasum -a 256 sweep-tv.apk` on macOS, `sha256sum sweep-tv.apk` on Linux, or `Get-FileHash .\sweep-tv.apk -Algorithm SHA256` in PowerShell. Run the check from the APK’s download folder or use its full path.
3. Put the laptop and TV on the same Wi-Fi. On the TV, open **Settings → About** and select **Build** seven times, or until Developer options appear. Enable **Wireless debugging** or the **Network/ADB debugging** option your TV provides.

### Connect to the TV

Check for an existing connection with `adb devices -l`. If your TV is listed as `device`, use its listed identifier and skip to installation. If several devices appear, match the model or identifier to your TV.

For a new connection, open **Pair device with pairing code** on the TV if available. Run `adb mdns services` on the laptop. Use the endpoint marked `_adb-tls-pairing._tcp` for your TV with `adb pair` and enter the code in your terminal. After pairing, check `adb devices -l` again. If it hasn’t connected automatically, use your TV’s `_adb-tls-connect._tcp` endpoint with `adb connect`. A TV advertising legacy `_adb._tcp` uses `adb connect` and may ask for approval on the TV.

If nothing appears or you can’t identify your TV, use the address and port shown on the TV. The values below are examples.

**If the TV shows a pairing code**, select **Pair device with pairing code** and use the address from that dialog. When pairing finishes, use the connection address from the main Wireless debugging screen, which may have a different port.

```sh
adb pair 192.168.1.100:37123
adb connect 192.168.1.100:42189
```

**If the TV offers network debugging without a pairing code**, use its debugging address and accept its authorization prompt when shown.

```sh
adb connect 192.168.1.100:5555
```

Check that your TV appears as `device` under `adb devices -l`. See [Android’s wireless debugging instructions](https://developer.android.com/tools/adb#connect-to-a-device-over-wi-fi) if your menu differs.

### Install the APK

Replace the device address with the entry from `adb devices -l`. Use the full path to the APK if it is in a different folder.

```sh
adb -s 192.168.1.100:5555 install -r sweep-tv.apk
```

Wait for `Success` and open Sweep TV from Apps. The `-r` flag preserves data when updating an existing copy signed with the same key. If Android reports a signing conflict, check how the existing copy was installed before removing it.

### Set and verify Android Home

From the repository root with Python 3.8 or newer, use [the Sweep TV setup script](../launcher/setup-tv.py). To include installation, supply `--apk sweep-tv.apk --sha256 APK_SHA256` using the published digest. After an earlier install, run:

```sh
python3 launcher/setup-tv.py --tv TV_ADDRESS --set-home
```

Add `--screensaver` to select and enable the built-in Sweep TV Clock, or pass it on its own to change only the screensaver. The clock requires a build that includes it. On Windows use `py -3` and pass the full ADB executable path with `--adb` if needed.

The script saves your previous Home before installing, opens Sweep TV, then checks which launcher Android opens from Settings. In an interactive terminal on Xiaomi and Redmi TVs, it also asks you to press the **physical Home button** once and then twice quickly. For each check, wait for the screen to settle. Answer **no** if you saw PatchWall, Live TV, or a black flash. A failed handover restores the saved Home and checks that it opens.

If you already use Sweep TV as Home, you can test your remote without changing your default launcher:

```sh
python3 launcher/setup-tv.py --tv TV_ADDRESS --test-remote
```

For an assisted installation, combine `--set-home --test-remote` in a terminal where you can answer both prompts. Keep the printed recovery record from the original handover. Use `--restore PATH_TO_RECORD` with the same TV and Android user to switch back. Leave debugging on until the checks finish.

| TV behavior | Setup path |
| --- | --- |
| Android TV, Google TV, or another launcher is already selected | Use `--set-home`. If Android shows the launcher chooser, choose a working default first so setup can save a recovery target. |
| The physical Home button opens PatchWall, Live TV, or another launcher | In Sweep TV, open **Finish setup → Check your Home button → Fix remote button**. If prompted, enable the helper and test Home again. If needed, use **Fix remote button**, press the button, and confirm **Use as Home**. Try a spare remote button if the TV keeps the original button for itself. On earlier builds, use **Remote buttons → Set up a shortcut button** and choose **Sweep TV**. |
| Google TV Setup also claims Home | Keep the stock launcher enabled. Use `--diagnose` to see which activities claim Home. |
| TCL starts with a previous app or HDMI showing | Verify Home from that screen and again after restart. If you use the optional helper, check Accessibility after reboot. |
| ColorOS TV rejects a replacement Home | Keep the stock Home and open Sweep TV from Apps. |

The advanced `--disable-stock PACKAGE` option requires your specific choice of the current supported stock Home. It only retries with that launcher disabled after a failed handover, and only if Sweep TV is the sole other Home app. Test the remote, inputs and Assistant before turning off debugging.

## First launch

Follow the [first-time setup guide](https://sweepmytv.com/tutorials/first-time-setup/) after installing.

Open **Apps → Sweep TV**. On a fresh install, choose a Home layout with the D-pad and press **OK**. The checked switch on the left marks the active layout.

- **Apps only** keeps your clock, wallpaper and dock.
- **Essential** is the light default with up to 12 picks, air quality and a market quote.
- **Full** adds Continue Watching, Trending, Recently released, more widgets and sports.

![Home layout menu with Full selected](../website/dist/assets/full/switches-full.jpg)

Switch later in **Quick settings → Home layout** or **Sweep TV settings → Appearance → Home layout**. Changing layouts keeps your preferences. Existing installs keep their layout on update.

- **Set Home.** Use **Finish setup** to select Sweep TV as Home where Android allows it. Confirm any system prompt on your TV.
- **Check Home.** Press the physical Home button from another app. If it opens PatchWall or Live TV, choose **Quick Settings → Finish setup → Home button opens another app?** for help with your remote.
- **Review your checklist.** Open **Quick settings → Finish setup** while tasks remain. Reopen it from **Sweep TV settings → System** after completion. A green row with a check and crossed-out text marks a completed step. You can open completed steps again.
- **Choose features when you want them.** In Full, TV listings can add supported Continue Watching entries. For playback from more apps, enable **Sweep TV: recently watched** under Android’s **Notification access**. Select **Set up Aerial Views** to configure the screensaver. Under **Sports on Home**, switch **Formula 1** and **Cricket** on or off independently. Both start off.
- **Make it yours.** Choose your dock apps and theme in Sweep TV settings. You can install and use the launcher without a catalog key. Open **Content settings** to choose your engine, original languages and minimum IMDb rating. [See how recommendations work](https://sweepmytv.com/recommendation-engine/).
- **Check your TV.** Try the physical remote, streaming playback, and any inputs you use. [Report your TV](https://github.com/akhiltaneja/SweepMyTv/issues/new?template=tv-test.yml) with its model and firmware if you can share your results.

Builds with install reporting enabled automatically send a randomly generated installation ID and the app version after you open Sweep TV. The service keeps a hash of the ID to count each installation once. Check the release notes for availability.

See the [troubleshooting notes](../README.md#updates-and-troubleshooting) for installation or remote problems, and the [recovery guide](../README.md#optional-cleanup-and-recovery) to return to stock Home.

## Updating Sweep TV

Check your installed build in **Settings → System → Updates**.

- **Before .206**, install a newer official build with the updater over your
  existing copy once. Keep the app installed to preserve your profiles and settings.
- **From .206**, Sweep checks published GitHub releases about every six hours while
  Home is active. You can also check in **System → Updates**. When an update is
  available, choose **Install update** there or use the bell on Home.
- **From .214**, Home offers **Update now** and **Later** after a few seconds
  without remote input. **Later** postpones that version’s prompt for 24 hours.
  You can still update from the bell.

If Android asks for install access, allow Sweep TV if you want it to install the
update. On .214 or later, returning within five minutes can resume the same
request. Otherwise select **Install update** again. Confirm the Android installer
when prompted. Declining leaves your current version installed.

On Android 12 and later, you can turn on **Settings → System → Install updates
automatically**. It starts off. Sweep can then try to install while Home is
visible and audio is idle. Android can still ask for confirmation. Android 8–11
requires confirmation for normal sideloaded updates.

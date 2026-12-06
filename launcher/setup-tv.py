#!/usr/bin/env python3
"""Install Sweep TV and verify or restore Android Home on one authorized ADB target."""

import argparse
import hashlib
import json
from pathlib import Path
import re
import shlex
import subprocess
import sys
import tempfile
import time

PACKAGE = "com.sweepmytv.launcher"
HOME = PACKAGE + "/" + PACKAGE + ".HomeActivity"
DREAM = PACKAGE + "/" + PACKAGE + ".SweepDream"
HOME_INTENT = ("-a", "android.intent.action.MAIN", "-c", "android.intent.category.HOME")
STOCK = {"com.google.android.tvlauncher", "com.google.android.apps.tv.launcherx",
         "com.google.android.leanbacklauncher", "com.mitv.tvhome", "com.mitv.tvhome.atv"}
BLOCKED_HOME = {"android", "com.google.android.tungsten.setupwraith", "com.android.tv.settings",
                "com.android.settings", "com.android.provision"}
COMPONENT = r"[A-Za-z0-9_.]+/[A-Za-z0-9_.$]+"
DREAM_SETTINGS = ("screensaver_components", "screensaver_enabled")
UPSTREAM_PROFILES = "https://github.com/Gathin23/cleanyourtv/tree/f63a1ebcdcd63aae1ec1b6f62aa4d2a6858c116b/examples/"


class SetupError(Exception):
    pass


def component(value):
    if not isinstance(value, str) or not re.fullmatch(COMPONENT, value):
        return None
    package, activity = value.split("/", 1)
    return package + "/" + (package + activity if activity.startswith(".") else activity)


def components(output):
    return [match for line in output.splitlines() if (match := component(line.strip()))]


def usable_home(activity):
    return (bool(activity) and activity.split("/")[0] not in BLOCKED_HOME
            and not re.search(r"FallbackHome$|factory_?test|factorymode|RecoveryActivity$", activity, re.I))


def verify_apk(path, expected):
    if not re.fullmatch(r"[a-fA-F0-9]{64}", expected):
        raise SetupError("Supply the APK SHA-256 published with the release.")
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for block in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(block)
    if digest.hexdigest() != expected.lower():
        raise SetupError("APK checksum mismatch.")


class Tv:
    def __init__(self, adb, target):
        self.argv = [adb, "-s", target]
        if self.run("get-state").strip() != "device":
            raise SetupError("ADB target is offline or unauthorized.")
        self.serial = self.device_serial()
        self.user = self.active_user()
        if not re.fullmatch(r"[a-zA-Z0-9._:-]+", self.serial) or not self.user.isdecimal():
            raise SetupError("Could not verify the TV identity and active Android user.")

    def run(self, *args, timeout=15):
        try:
            result = subprocess.run(self.argv + list(args), capture_output=True, text=True, timeout=timeout)
        except subprocess.TimeoutExpired:
            raise SetupError("The TV did not respond to ADB.") from None
        if result.returncode != 0:
            raise SetupError((result.stdout + result.stderr).strip() or "ADB command failed.")
        return result.stdout

    def shell(self, *args, timeout=15):
        return self.run("shell", shlex.join(args), timeout=timeout)

    def device_serial(self):
        return self.shell("getprop", "ro.serialno").strip()

    def active_user(self):
        return self.shell("am", "get-current-user").strip()

    def home(self, query="resolve-activity"):
        found = components(self.shell("cmd", "package", query, "--brief", "--user", self.user, *HOME_INTENT))
        if query == "query-activities":
            return found
        return found[-1] if found else None

    def home_role(self):
        # Android 8 and some vendor builds do not expose a Home role here.
        try:
            output = self.shell("dumpsys", "role")
        except SetupError:
            return None
        users = re.split(r"^\s*user_id=(\d+)\s*$", output, flags=re.M)
        for user, state in zip(users[1::2], users[2::2]):
            if user != self.user:
                continue
            match = re.search(r"^\s*name=android\.app\.role\.HOME\s*\n\s*holders=([A-Za-z0-9_.]+)\s*$",
                              state, re.M)
            return match[1] if match else None
        return None

    def set_home(self, activity):
        output = self.shell("cmd", "package", "set-home-activity", "--user", self.user, activity)
        if output.strip() != "Success":
            raise SetupError("Android did not confirm the Home change. " + output.strip())

    def start(self, activity=None):
        self.launch(*("-n", activity) if activity else HOME_INTENT)

    def start_settings(self):
        output = self.launch("-a", "android.settings.SETTINGS")
        match = re.search(r"^Activity:\s*(\S+)\s*$", output, re.M)
        opened = component(match[1]) if match else None
        # OEM Settings can redirect to another activity in its own package.
        actual = self.foreground()
        if not actual or actual == HOME or not (
                opened and opened.split("/")[0] == actual.split("/")[0]
                or actual.split("/")[0] in {"com.android.settings", "com.android.tv.settings"}):
            raise SetupError("Could not confirm that Android Settings opened for the Home test.")

    def launch(self, *args):
        output = self.shell("am", "start", "-W", "--user", self.user, *args)
        if "Status: ok" not in output or re.search(r"^Error", output, re.M | re.I):
            raise SetupError("Android could not open the requested activity.")
        return output

    def foreground(self):
        window = self.shell("dumpsys", "window", "displays")
        if "mCurrentFocus=" not in window:
            # Some releases only include focus in the full dump. Its LAST ANR section
            # can contain a complete historical display dump before the live sections.
            window = self.shell("dumpsys", "window")
            if "WINDOW MANAGER LAST ANR" in window:
                window = window.partition("WINDOW MANAGER POLICY STATE")[2]
        for line in window.splitlines():
            if "mCurrentFocus=" not in line:
                continue
            match = re.search(r"\bu(\d+) (" + COMPONENT + r")(?=[}\s])", line)
            if match and match[1] == self.user:
                return component(match[2])
        return None

    def verify_home(self, activity, foreground=None):
        for attempt in range(5):
            resolved = self.home()
            if resolved == activity:
                break
            if attempt < 4:
                time.sleep(.4)
        else:
            raise SetupError(f"Android resolves Home to {resolved or 'no activity'}.")
        self.start_settings()
        self.start()
        if not self.wait_for(foreground or activity) or self.home() != activity:
            raise SetupError("Opening Android Home did not bring the expected launcher to the foreground.")

    def verify_remote(self):
        failures = []
        for gesture in ("once", "twice quickly"):
            self.start_settings()
            try:
                answer = input(f"Press physical Home {gesture}. Once the screen settles, did Sweep TV open "
                               "directly without PatchWall, Live TV or a black flash? [y/n] ")
            except EOFError:
                raise SetupError("Physical Home check interrupted.") from None
            actual = self.foreground()
            if answer.strip().lower() in {"y", "yes"} and actual == HOME:
                print(f"Physical Home pressed {gesture}: confirmed on the TV.")
            else:
                failures.append(f"Physical Home pressed {gesture} was not verified. Foreground: {actual or 'unknown'}.")
                print(failures[-1])
        if failures:
            raise SetupError(" ".join(failures) + " Open Sweep TV → Finish setup → Check your Home button.")

    def wait_for(self, activity):
        for attempt in range(5):
            if self.foreground() == activity:
                return True
            if attempt < 4:
                time.sleep(.4)
        return False

    def get_setting(self, key):
        return self.shell("settings", "--user", self.user, "get", "secure", key).strip()

    def set_setting(self, key, value):
        action = ("delete", "secure", key) if value == "null" else ("put", "secure", key, value)
        self.shell("settings", "--user", self.user, *action)
        actual = self.get_setting(key)
        if key == "screensaver_components" and value != "null":
            matches = [component(part) for part in actual.split(",")] == [component(part) for part in value.split(",")]
        else:
            matches = actual == value
        if not matches:
            raise SetupError(f"The TV did not retain {key}.")


def diagnose(tv):
    home = tv.home()
    models = [tv.shell("getprop", key).strip() for key in ("ro.product.manufacturer", "ro.product.model")]
    claimants = tv.home("query-activities")
    print("TV", *models, "· Android user", tv.user)
    print("Android Home:", home or "Unavailable")
    print("Home apps:", ", ".join(claimants) or "Unavailable")
    if any(activity.startswith("com.google.android.tungsten.setupwraith/") for activity in claimants):
        print("Google TV Setup also claims Home. Keep its stock launcher enabled.")
    label = " ".join(models).lower()
    xiaomi = any(brand in label for brand in ("xiaomi", "redmi", "mitv"))
    if xiaomi:
        print("Xiaomi: test the physical Home key. PatchWall and Live TV can have separate firmware shortcuts.")
        if models[1].casefold() == "mitv-mooq3":
            device = tv.shell("getprop", "ro.product.device").strip()
            android = tv.shell("getprop", "ro.build.version.release").strip()
            print(f"CleanYourTV model report: {UPSTREAM_PROFILES}redmi-mitv-mooq3")
            if device.casefold() == "tarzan" and android == "11":
                print("This model, device and Android version match a community report of a dedicated "
                      "PatchWall key (scan code 150). Verify what your own remote opens.")
            else:
                print(f"The report covers tarzan on Android 11. This TV reports {device}, Android {android}.")
        elif models[1].casefold() == "mitv-mooq1":
            print("The MiTV-MOOQ3 community report is for a different model. "
                  "Use this TV's Home candidates and physical remote results.")
    if "tcl" in label:
        print("TCL: verify Home from an app or HDMI after a restart. Check Accessibility if the Home helper stops binding.")
    if home and home.startswith("com.heytap.tv.launcher/"):
        print("ColorOS TV: keep the stock launcher enabled. Firmware may reject a replacement.")
    return home, claimants, xiaomi


def save_recovery(directory, state):
    with tempfile.NamedTemporaryFile(mode="w", dir=directory, prefix="sweeptv-recovery-",
                                     suffix=".json", delete=False) as output:
        json.dump(state, output, indent=2)
        output.write("\n")
        return Path(output.name).resolve()


def record_stock_fallback(path, tv, state, package):
    if tv.device_serial() != tv.serial or tv.active_user() != tv.user:
        raise SetupError("The TV or active Android user changed during setup.")
    rows = tv.shell("dumpsys", "package", package)
    match = re.search(r"^\s*User " + tv.user + r": [^\n]*\benabled=([01])\b", rows, re.M)
    if not match:
        raise SetupError("Could not verify the stock launcher's enabled state.")
    state["stock"] = package
    state["stock_original"] = "default-state" if match[1] == "0" else "enable"
    save_recovery(path.parent, state).replace(path)


def restore(tv, state):
    if not isinstance(state, dict) or state.get("serial") != tv.device_serial() or state.get("user") != tv.active_user():
        raise SetupError("Recovery belongs to a different TV or Android user.")
    previous = state.get("home")
    previous_screen = state.get("home_foreground", previous)
    stock = state.get("stock")
    stock_original = state.get("stock_original")
    dream = state.get("dream", {})
    if (previous is not None and (component(previous) != previous or not usable_home(previous))
            or stock is not None and (not isinstance(stock, str) or stock not in STOCK or not previous or previous.split("/")[0] != stock
                                      or stock_original not in {"enable", "default-state"})
            or previous_screen != previous and (not previous or previous_screen != HOME)
            or not isinstance(dream, dict) or set(dream) - set(DREAM_SETTINGS)):
        raise SetupError("Invalid recovery record.")
    for key, value in dream.items():
        if key == "screensaver_components":
            valid = value == "null" or isinstance(value, str) and all(component(part) for part in value.split(","))
        else:
            valid = value in ("null", "0", "1")
        if not valid:
            raise SetupError("Invalid screensaver value in the recovery record.")
    errors = []
    if previous:
        try:
            if stock:
                tv.shell("pm", stock_original, "--user", tv.user, stock)
            previous_package = previous.split("/", 1)[0]
            role = tv.home_role()
            if tv.home() != previous or role is not None and role != previous_package:
                tv.set_home(previous)
            if role is not None and tv.home_role() != previous_package:
                raise SetupError("Android did not restore the previous launcher's Home role.")
            try:
                tv.verify_home(previous, previous_screen)
            except SetupError as error:
                if tv.home() == previous:
                    raise SetupError(f"Android's original Home preference is restored ({previous_package}), "
                                     f"but the foreground check failed: {tv.foreground() or 'unknown'}.") from error
                raise
            if previous_screen != previous:
                print("Original Android Home preference restored. Opening Home still reaches Sweep TV, "
                      "as it did before setup.")
        except (OSError, SetupError) as error:
            errors.append(str(error))
    for key, value in dream.items():
        try:
            tv.set_setting(key, value)
        except (OSError, SetupError) as error:
            errors.append(str(error))
    if errors:
        raise SetupError("Recovery incomplete. " + " ".join(errors))


def select_home(tv, recovery, state, disable_stock):
    try:
        tv.set_home(HOME)
        tv.verify_home(HOME)
    except SetupError:
        if not disable_stock or tv.home() is None:
            raise
        candidates = tv.home("query-activities")
        if HOME not in candidates or {a.split("/")[0] for a in candidates} != {disable_stock, PACKAGE}:
            raise SetupError("Home candidates changed. The stock launcher must remain enabled.")
        record_stock_fallback(recovery, tv, state, disable_stock)
        tv.shell("pm", "disable-user", "--user", tv.user, disable_stock)
        tv.set_home(HOME)
        tv.verify_home(HOME)


def open_sweep(tv, apk):
    if apk:
        installed = tv.run("install", "--user", tv.user, "-r", str(apk.resolve()), timeout=120)
        if not re.search(r"^Success\s*$", installed, re.M):
            raise SetupError("APK installation did not report Success. " + installed.strip())
    tv.start(HOME)
    if not tv.wait_for(HOME):
        raise SetupError("Sweep TV did not reach the foreground.")


def configure(tv, args):
    previous, claimants, xiaomi = diagnose(tv)
    if args.diagnose:
        return
    if args.test_remote and not args.set_home:
        tv.verify_remote()
        return
    if args.apk:
        verify_apk(args.apk, args.sha256)
    if args.set_home and (not usable_home(previous) or previous not in claimants):
        raise SetupError("Choose a working default Home on the TV first so setup has a known recovery target.")
    if args.disable_stock and (
            not previous or previous.split("/")[0] != args.disable_stock
            or any(activity.split("/")[0] not in {PACKAGE, args.disable_stock} for activity in claimants)):
        raise SetupError("Stock Home fallback requires the named launcher to be the current Home and the only other Home app.")

    if not args.set_home and not args.screensaver:
        open_sweep(tv, args.apk)
        print("Sweep TV opened. Use Android Home settings or rerun with --set-home to configure Home.")
        return

    state = {"serial": tv.serial, "user": tv.user, "home": previous if args.set_home else None,
             "dream": {key: tv.get_setting(key) for key in DREAM_SETTINGS}
             if args.screensaver else {}}
    if args.set_home and HOME in claimants and previous != HOME:
        listeners = tv.get_setting("enabled_accessibility_services").split(":")
        if PACKAGE + "/" + PACKAGE + ".SleepService" in map(component, listeners):
            # Record an existing redirect before touching the preference. A role and the
            # screen opened by that role can legitimately differ on Xiaomi firmware.
            tv.start_settings()
            tv.start()
            if tv.wait_for(HOME) and tv.home() == previous:
                state["home_foreground"] = HOME
    recovery = save_recovery(args.recovery_dir, state)
    print(f"Recovery record: {recovery}", flush=True)
    try:
        open_sweep(tv, args.apk)
        if args.set_home:
            test_remote = args.test_remote or (xiaomi and sys.stdin.isatty())
            try:
                select_home(tv, recovery, state, args.disable_stock)
            except SetupError as error:
                if test_remote:
                    print(f"Android Home check failed: {error} Testing physical keys separately before rollback.")
                    try:
                        tv.verify_remote()
                    except SetupError as remote_error:
                        raise SetupError(f"{error} {remote_error}") from error
                    print("Both physical gestures reached Sweep TV. The system Home handover failed; "
                          "restoring your previous Home preference.")
                raise
            print("Android Home resolves to Sweep TV and opens its activity.")
            if test_remote:
                tv.verify_remote()
            else:
                print("Physical remote untested. Run setup-tv.py with --tv TV_ADDRESS --test-remote to check it.")
        if args.screensaver:
            services = tv.shell("cmd", "package", "query-services", "--brief", "--user", tv.user,
                                "-a", "android.service.dreams.DreamService", PACKAGE)
            if DREAM not in components(services):
                raise SetupError("This Sweep TV build does not expose the Sweep TV screensaver.")
            tv.set_setting("screensaver_components", DREAM)
            tv.set_setting("screensaver_enabled", "1")
            print("Android saved Sweep TV as the selected screensaver. Check it with Start screen saver now.")
    except (OSError, SetupError, KeyboardInterrupt) as error:
        try:
            restore(tv, state)
        except (OSError, SetupError, KeyboardInterrupt) as recovery_error:
            raise SetupError(f"{error} {recovery_error} Reconnect and run setup-tv.py with --restore {recovery}.") from None
        advice = ""
        if xiaomi and args.set_home:
            advice = (" If your physical button opens another app, open Sweep TV from Apps, then "
                      "Quick Settings → Finish setup → Check your Home button.")
        raise SetupError(f"Setup did not complete. Previous settings verified after rollback. {error}{advice}") from None


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--tv", required=True, help="Exact authorized device from adb devices -l")
    parser.add_argument("--adb", default="adb", help="Path to Android Platform Tools adb")
    parser.add_argument("--apk", type=Path, help="Sweep TV release APK; omit if already installed")
    parser.add_argument("--sha256", help="SHA-256 published with the APK")
    parser.add_argument("--set-home", action="store_true", help="Set, launch and verify Android Home")
    parser.add_argument("--test-remote", action="store_true", help="Verify single and double physical Home presses from Settings")
    parser.add_argument("--disable-stock", choices=sorted(STOCK), help="Allow disabling this exact stock Home if needed")
    parser.add_argument("--screensaver", action="store_true", help="Select and enable the built-in Sweep TV screensaver")
    parser.add_argument("--diagnose", action="store_true", help="Inspect the TV without changing it")
    parser.add_argument("--recovery-dir", type=Path, default=Path.cwd(), help="Directory for the local recovery record")
    parser.add_argument("--restore", type=Path, help="Restore a previous setup using its recovery record")
    args = parser.parse_args()
    if (not re.fullmatch(r"[A-Za-z0-9][A-Za-z0-9._:\[\]-]*", args.tv)
            or bool(args.apk) != bool(args.sha256) or args.disable_stock and not args.set_home
            or args.test_remote and not args.set_home and (args.apk or args.screensaver)
            or (args.restore or args.diagnose) and (args.apk or args.set_home or args.screensaver or args.test_remote)
            or args.restore and args.diagnose):
        parser.error("Choose --diagnose, --restore, or setup options. Supply --apk with --sha256.")
    try:
        tv = Tv(args.adb, args.tv)
        if args.restore:
            restore(tv, json.loads(args.restore.read_text()))
            print("Previous settings restored and verified.")
        else:
            configure(tv, args)
    except (OSError, SetupError, ValueError) as error:
        parser.exit(1, f"{error}\n")


if __name__ == "__main__":
    main()

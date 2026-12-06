import hashlib
from io import StringIO
import json
from pathlib import Path
import runpy
from tempfile import TemporaryDirectory
from types import SimpleNamespace
import unittest
from unittest.mock import Mock, patch


script = runpy.run_path(str(Path(__file__).parents[1] / "setup-tv.py"))
configure, restore = script["configure"], script["restore"]
SetupError, Tv = script["SetupError"], script["Tv"]
HOME, DREAM = script["HOME"], script["DREAM"]
STOCK = "com.google.android.tvlauncher"
ORIGINAL = STOCK + "/" + STOCK + ".MainActivity"
WIZARD = "com.google.android.tungsten.setupwraith/com.google.android.tungsten.setupwraith.RecoveryActivity"


class FakeTv:
    serial, user = "test-tv", "10"
    verify_home = Tv.verify_home
    verify_remote = Tv.verify_remote

    def __init__(self):
        self.resolved = self.focused = ORIGINAL
        self.claimants = [ORIGINAL, HOME]
        self.role = STOCK
        self.writes = []
        self.stock_disabled = False
        self.implicit_bug = False
        self.dream = {"screensaver_components": "null", "screensaver_enabled": "0"}

    def device_serial(self):
        return self.serial

    def active_user(self):
        return self.user

    def shell(self, *args):
        if args[:2] == ("dumpsys", "package"):
            return "  User 10: installed=true enabled=0\n"
        if args[:3] == ("cmd", "package", "query-services"):
            return DREAM
        if args[0] == "getprop":
            return "Redmi"
        self.writes.append(args)
        if args[:2] == ("pm", "disable-user"):
            self.stock_disabled = True
        if args[:2] == ("pm", "default-state"):
            self.stock_disabled = False
        return ""

    def home(self, query="resolve-activity"):
        return self.claimants if query == "query-activities" else self.resolved

    def home_role(self):
        return self.role

    def set_home(self, activity):
        self.writes.append(("set-home", activity))
        self.resolved = activity
        self.role = activity.split("/", 1)[0]

    def start(self, activity=None):
        self.focused = activity or (ORIGINAL if self.resolved == HOME and self.implicit_bug and not self.stock_disabled
                                    else self.resolved)

    def wait_for(self, activity):
        return self.focused == activity

    def start_settings(self):
        self.focused = "com.android.tv.settings/com.android.tv.settings.MainSettings"

    def foreground(self):
        return self.focused

    def get_setting(self, key):
        return self.dream.get(key, "null")

    def set_setting(self, key, value):
        self.dream[key] = value


class SetupTvTest(unittest.TestCase):
    def setUp(self):
        self.directory = TemporaryDirectory()
        self.addCleanup(self.directory.cleanup)
        self.root = Path(self.directory.name)
        self.tv = FakeTv()
        self.args = SimpleNamespace(diagnose=False, apk=None, sha256=None, set_home=True, test_remote=False,
                                    disable_stock=None, screensaver=False, recovery_dir=self.root)
        tty = patch("sys.stdin.isatty", return_value=False)
        tty.start()
        self.addCleanup(tty.stop)

    def record(self):
        return json.loads(next(self.root.glob("sweeptv-recovery-*.json")).read_text())

    def test_success_leaves_stock_enabled_and_has_device_bound_recovery(self):
        self.args.screensaver = True
        configure(self.tv, self.args)
        self.assertEqual(HOME, self.tv.home())
        self.assertEqual([("set-home", HOME)], self.tv.writes)
        self.assertEqual(DREAM, self.tv.dream["screensaver_components"])
        restore(self.tv, self.record())
        self.assertEqual(ORIGINAL, self.tv.home())
        self.assertEqual({"screensaver_components": "null", "screensaver_enabled": "0"}, self.tv.dream)

    def test_role_resolution_without_foreground_sweep_rolls_back(self):
        self.tv.implicit_bug = True
        with self.assertRaisesRegex(SetupError, "verified after rollback"):
            configure(self.tv, self.args)
        self.assertEqual(ORIGINAL, self.tv.home())
        self.assertEqual(ORIGINAL, self.tv.focused)
        self.assertFalse(self.tv.stock_disabled)

    def test_opt_in_stock_fallback_records_and_restores_default_enabled_state(self):
        self.tv.implicit_bug = True
        self.args.disable_stock = STOCK
        configure(self.tv, self.args)
        self.assertTrue(self.tv.stock_disabled)
        self.assertEqual("default-state", self.record()["stock_original"])
        restore(self.tv, self.record())
        self.assertFalse(self.tv.stock_disabled)
        self.assertEqual(ORIGINAL, self.tv.home())

    def test_google_setup_claimant_blocks_stock_fallback(self):
        self.tv.claimants.append(WIZARD)
        self.args.disable_stock = STOCK
        with self.assertRaisesRegex(SetupError, "only other Home app"):
            configure(self.tv, self.args)
        self.assertEqual([], self.tv.writes)

    def test_recovery_rejects_a_different_tv_and_invalid_home(self):
        with self.assertRaisesRegex(SetupError, "different TV"):
            restore(self.tv, {"serial": "another-tv", "user": "10", "home": ORIGINAL})
        with self.assertRaisesRegex(SetupError, "Invalid recovery"):
            restore(self.tv, {"serial": "test-tv", "user": "10", "home": WIZARD})
        self.assertEqual([], self.tv.writes)

    def test_rollback_restores_the_role_even_when_the_resolver_never_switched(self):
        self.tv.role = HOME.split("/", 1)[0]
        restore(self.tv, {"serial": "test-tv", "user": "10", "home": ORIGINAL})
        self.assertEqual([("set-home", ORIGINAL)], self.tv.writes)
        self.assertEqual(STOCK, self.tv.home_role())

    def test_install_checksum_mismatch_is_stopped_before_home_change(self):
        self.args.apk = self.root / "sweep-tv.apk"
        self.args.apk.write_bytes(b"unexpected")
        self.args.sha256 = hashlib.sha256(b"published").hexdigest()
        with self.assertRaisesRegex(SetupError, "checksum mismatch"):
            configure(self.tv, self.args)
        self.assertEqual([], self.tv.writes)

    def test_foreground_reads_the_full_window_dump_and_requires_current_user(self):
        tv = Tv.__new__(Tv)
        tv.user = "10"
        tv.shell = Mock(side_effect=["", "WINDOW MANAGER LAST ANR\n"
            "  mCurrentFocus=Window{000 u10 com.android.tv.settings/.MainSettings}\n"
            "WINDOW MANAGER POLICY STATE\n"
            "  mCurrentFocus=Window{111 u0 com.example/.Other}\n"
            "  mCurrentFocus=Window{222 u10 com.sweepmytv.launcher/com.sweepmytv.launcher.HomeActivity}\n"])
        self.assertEqual(HOME, tv.foreground())
        self.assertEqual(2, tv.shell.call_count)

    def test_home_role_uses_only_the_current_android_user(self):
        tv = Tv.__new__(Tv)
        tv.user = "10"
        tv.shell = Mock(return_value=
            "user_id=0\nname=android.app.role.HOME\nholders=com.example.other\n"
            "user_id=10\nname=android.app.role.HOME\nholders=com.google.android.tvlauncher\n")
        self.assertEqual(STOCK, tv.home_role())

    def test_single_and_double_press_each_start_in_settings(self):
        self.args.test_remote = True
        self.args.set_home = False
        self.tv.resolved = HOME
        def press(prompt):
            self.assertIn("com.android.tv.settings/", self.tv.focused)
            self.tv.focused = HOME
            return "yes"
        with patch("builtins.input", side_effect=press) as presses:
            configure(self.tv, self.args)
        self.assertEqual(2, presses.call_count)
        self.assertEqual([], self.tv.writes)
        self.assertEqual([], list(self.root.iterdir()))

    def test_misdirected_double_press_rolls_back_even_if_user_answers_yes(self):
        self.args.test_remote = True
        def press(prompt):
            self.tv.focused = ORIGINAL if "twice" in prompt else HOME
            return "y"
        with patch("builtins.input", side_effect=press), self.assertRaisesRegex(SetupError, "twice quickly"):
            configure(self.tv, self.args)
        self.assertEqual(ORIGINAL, self.tv.resolved)
        self.assertEqual(ORIGINAL, self.tv.focused)

    def test_reported_flash_fails_even_when_final_focus_is_home(self):
        self.args.test_remote = True
        def report_flash(prompt):
            self.tv.focused = HOME
            return "n"
        with patch("builtins.input", side_effect=report_flash), self.assertRaisesRegex(SetupError, "verified after rollback"):
            configure(self.tv, self.args)
        self.assertEqual(ORIGINAL, self.tv.resolved)

    def test_set_home_checks_android_command_output(self):
        tv = Tv.__new__(Tv)
        tv.user = "10"
        tv.shell = Mock(return_value="Failure\n")
        with self.assertRaisesRegex(SetupError, "did not confirm"):
            tv.set_home(HOME)

    def test_fresh_install_has_recovery_before_android_registers_sweep(self):
        self.tv.claimants = [ORIGINAL]
        self.args.apk = self.root / "test.apk"
        self.args.apk.write_bytes(b"local test")
        self.args.sha256 = hashlib.sha256(b"local test").hexdigest()
        def install(*args, **kwargs):
            self.assertEqual(ORIGINAL, self.record()["home"])
            self.tv.claimants.append(HOME)
            return "Success\n"
        self.tv.run = install
        configure(self.tv, self.args)
        self.assertEqual(HOME, self.tv.resolved)
        restore(self.tv, self.record())
        self.assertEqual(ORIGINAL, self.tv.focused)

    def test_cannot_claim_remote_success_if_settings_never_opened(self):
        tv = Tv.__new__(Tv)
        tv.launch = Mock(return_value="Status: ok\nActivity: com.android.tv.settings/.Main\n")
        tv.foreground = Mock(return_value=HOME)
        with self.assertRaisesRegex(SetupError, "Settings"):
            tv.verify_remote()

    def test_related_redmi_model_does_not_claim_the_mooq3_key_mapping(self):
        self.tv.shell = Mock(side_effect=["Xiaomi", "MiTV-MOOQ1"])
        with patch("sys.stdout", new_callable=StringIO) as output:
            script["diagnose"](self.tv)
        self.assertIn("different model", output.getvalue())
        self.assertNotIn("scan code 150", output.getvalue())

    def test_remote_only_can_measure_keys_even_when_stock_resolves_home(self):
        self.args.set_home = False
        self.args.test_remote = True
        def redirect(prompt):
            self.tv.focused = HOME
            return "y"
        with patch("builtins.input", side_effect=redirect):
            configure(self.tv, self.args)
        self.assertEqual(ORIGINAL, self.tv.resolved)
        self.assertEqual([], self.tv.writes)

    def test_restore_verifies_existing_helper_redirect_without_changing_it(self):
        self.tv.dream["enabled_accessibility_services"] = "com.sweepmytv.launcher/.SleepService"
        self.tv.start = lambda activity=None: setattr(self.tv, "focused", activity or HOME)
        configure(self.tv, self.args)
        self.assertEqual(HOME, self.record()["home_foreground"])
        restore(self.tv, self.record())
        self.assertEqual(ORIGINAL, self.tv.resolved)
        self.assertEqual(HOME, self.tv.focused)

    def test_checker_recognizes_connected_tv_after_address_change(self):
        checker = runpy.run_path(str(Path(__file__).parents[1] / "check-tv.py"))
        def adb_output(adb, *args):
            if args == ("devices",):
                return "List of devices attached\nother:5555 device\nnew:5555 device"
            if args == ("mdns", "services"):
                return ""
            if args == ("-s", "other:5555", "shell", "getprop", "ro.serialno"):
                return "other-serial"
            if args == ("-s", "new:5555", "shell", "getprop", "ro.serialno"):
                return "expected-serial"
            self.fail(f"Unexpected ADB call {args}")
        find_tv = checker["find_tv"]
        with patch.dict(find_tv.__globals__, adb_output=adb_output):
            self.assertEqual("new:5555", find_tv("adb", "expected-serial", "old:5555"))

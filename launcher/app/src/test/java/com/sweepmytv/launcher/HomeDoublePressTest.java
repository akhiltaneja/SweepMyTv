package com.sweepmytv.launcher;

import android.app.AlertDialog;
import android.app.role.RoleManager;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.os.Looper;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.time.Duration;
import java.util.List;
import org.robolectric.Robolectric;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowAlertDialog;
import org.robolectric.shadows.ShadowRoleManager;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 29)
public class HomeDoublePressTest {
    private final HomeDoublePress gesture = new HomeDoublePress();

    @Test public void firstSetupUsesInstallStateEvenWithExistingPreferences() throws Exception {
        var controller = Robolectric.buildActivity(HomeActivity.class).create();
        HomeActivity activity = controller.get();
        var prefs = HomeOptions.prefs(activity);
        prefs.edit().putBoolean("for_you", true).remove("first_setup_opened").apply();
        PackageInfo installed = activity.getPackageManager().getPackageInfo(activity.getPackageName(), 0);
        installed.firstInstallTime = 1000L;
        installed.lastUpdateTime = 1000L;
        var packages = Shadows.shadowOf(activity.getPackageManager());
        packages.installPackage(installed);
        Method shouldOpen = HomeActivity.class.getDeclaredMethod("shouldOpenFirstSetup");
        shouldOpen.setAccessible(true);
        assertEquals(true, shouldOpen.invoke(activity));
        prefs.edit().putBoolean("first_setup_opened", true).apply();
        assertEquals(false, shouldOpen.invoke(activity));
        prefs.edit().remove("first_setup_opened").apply();
        installed.lastUpdateTime = 2000L;
        packages.installPackage(installed);
        assertEquals(false, shouldOpen.invoke(activity));
        controller.destroy();
    }

    @Test public void freshLaunchOffersLayoutBeforeSetupWithoutRequestingPermissions() throws Exception {
        var app = RuntimeEnvironment.getApplication();
        var prefs = HomeOptions.prefs(app);
        prefs.edit().putBoolean("for_you", false).apply();
        PackageInfo installed = app.getPackageManager().getPackageInfo(app.getPackageName(), 0);
        installed.firstInstallTime = 1000L;
        installed.lastUpdateTime = 1000L;
        Shadows.shadowOf(app.getPackageManager()).installPackage(installed);

        var controller = Robolectric.buildActivity(HomeActivity.class).setup();
        HomeActivity activity = controller.get();
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        Field heading = HomeActivity.class.getDeclaredField("settingsHeading");
        heading.setAccessible(true);
        assertEquals("Choose your Home layout", heading.get(activity));
        assertFalse(prefs.getBoolean("first_setup_opened", false));
        HomePreviewTest.call(activity, "back", new Class[]{});
        assertTrue(prefs.getBoolean("home_essential", false));
        assertEquals("Finish setup", heading.get(activity));
        assertTrue(prefs.getBoolean("first_setup_opened", false));
        assertNull(Shadows.shadowOf(activity).getLastRequestedPermission());
        controller.pause().stop().destroy();
    }

    @Test public void selectingSweepInHomeAppRequestsTheAndroidRole() throws Exception {
        var controller = Robolectric.buildActivity(HomeActivity.class).create();
        HomeActivity activity = controller.get();
        RoleManager roles = activity.getSystemService(RoleManager.class);
        ShadowRoleManager shadowRoles = Shadow.extract(roles);
        shadowRoles.addAvailableRole(RoleManager.ROLE_HOME);
        var packages = Shadows.shadowOf(activity.getPackageManager());
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        var stock = new android.content.pm.ActivityInfo();
        stock.packageName = "com.google.android.tvlauncher";
        stock.name = stock.packageName + ".MainActivity";
        stock.applicationInfo = new android.content.pm.ApplicationInfo();
        stock.applicationInfo.packageName = stock.packageName;
        stock.exported = true;
        stock.enabled = true;
        var resolved = new android.content.pm.ResolveInfo();
        resolved.activityInfo = stock;
        resolved.isDefault = true;
        packages.addResolveInfoForIntent(home, resolved);
        Method openHome = HomeActivity.class.getDeclaredMethod("openHomeSetup");
        openHome.setAccessible(true);
        openHome.invoke(activity);
        Field actions = HomeActivity.class.getDeclaredField("menuActions");
        actions.setAccessible(true);
        ((Runnable) ((List<?>) actions.get(activity)).get(0)).run();
        var requested = Shadows.shadowOf(activity).getNextStartedActivityForResult();
        assertNotNull(requested);
        assertEquals(roles.createRequestRoleIntent(RoleManager.ROLE_HOME).getAction(), requested.intent.getAction());
        Intent picker = new Intent(android.provider.Settings.ACTION_HOME_SETTINGS);
        packages.addResolveInfoForIntent(picker, resolved);
        activity.onActivityResult(requested.requestCode, android.app.Activity.RESULT_CANCELED, null);
        var fallback = ShadowAlertDialog.getLatestAlertDialog();
        assertNotNull(fallback);
        var openPicker = fallback.getButton(AlertDialog.BUTTON_POSITIVE);
        assertEquals("Open Home settings", openPicker.getText().toString());
        openPicker.performClick();
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertEquals(picker.getAction(), Shadows.shadowOf(activity).getNextStartedActivityForResult().intent.getAction());
        // Xiaomi keeps the stock resolver even when the system picker grants Sweep TV the role.
        shadowRoles.addHeldRole(RoleManager.ROLE_HOME);
        activity.onActivityResult(requested.requestCode, android.app.Activity.RESULT_OK, null);
        assertEquals("Sweep TV", HomePreviewTest.call(activity, "currentHomeName", new Class[]{}));
        assertEquals(false, HomePreviewTest.call(activity, "needsHomeSetup", new Class[]{}));
        HomePreviewTest.call(activity, "openFinishSetup", new Class[]{});
        var firstStep = (android.view.View) ((List<?>) HomePreviewTest.field(activity, "menuItems")).get(0);
        assertTrue(firstStep.getContentDescription().toString().contains("Done"));
        shadowRoles.removeHeldRole(RoleManager.ROLE_HOME);
        assertEquals(true, HomePreviewTest.call(activity, "needsHomeSetup", new Class[]{}));
        controller.destroy();
    }

    @Test public void guidedHomeShortcutRequiresConfirmationAndOffersARetest() throws Exception {
        var controller = Robolectric.buildActivity(HomeActivity.class).create();
        HomeActivity activity = controller.get();
        int button = KeyEvent.KEYCODE_BUTTON_5;
        RemoteKeys.set(activity, button, RemoteKeys.INPUTS);
        Method confirmShortcut = HomeActivity.class.getDeclaredMethod("confirmHomeShortcut", int.class);
        confirmShortcut.setAccessible(true);
        confirmShortcut.invoke(activity, button);
        AlertDialog confirm = ShadowAlertDialog.getLatestAlertDialog();
        assertTrue(Shadows.shadowOf(confirm).getMessage().toString().contains("Inputs"));
        assertEquals(RemoteKeys.INPUTS, RemoteKeys.action(activity, button));
        confirm.getButton(AlertDialog.BUTTON_NEGATIVE).performClick();
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertEquals(RemoteKeys.INPUTS, RemoteKeys.action(activity, button));

        confirmShortcut.invoke(activity, button);
        ShadowAlertDialog.getLatestAlertDialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertEquals(RemoteKeys.HOME, RemoteKeys.action(activity, button));
        assertTrue(SleepService.watchButtons(activity));
        AlertDialog retest = ShadowAlertDialog.getLatestAlertDialog();
        assertEquals("Check your Home button", Shadows.shadowOf(retest).getTitle());
        retest.dismiss();
        controller.destroy();
    }

    @Test public void secondTapIsConsumedForNativeAndMappedHome() {
        for (int code : new int[]{KeyEvent.KEYCODE_HOME, KeyEvent.KEYCODE_BUTTON_1}) {
            gesture.clear();
            assertFalse(gesture.handle(event(1000, 1000, KeyEvent.ACTION_DOWN, code, 0)));
            assertFalse(gesture.handle(event(1000, 1050, KeyEvent.ACTION_UP, code, 0)));
            assertTrue(gesture.handle(event(1250, 1250, KeyEvent.ACTION_DOWN, code, 0)));
            assertTrue(gesture.handle(event(1250, 1300, KeyEvent.ACTION_UP, code, 0)));
            assertFalse(gesture.handle(event(1400, 1400, KeyEvent.ACTION_DOWN, code, 0)));
        }
    }

    @Test public void holdsCanceledReleasesAndMissedKeyUpsDoNotArmAnotherPress() {
        int code = KeyEvent.KEYCODE_HOME;
        assertFalse(gesture.handle(event(1000, 1000, KeyEvent.ACTION_DOWN, code, 0)));
        assertFalse(gesture.handle(event(1000, 1700, KeyEvent.ACTION_UP, code, 0)));
        assertFalse(gesture.handle(event(1800, 1800, KeyEvent.ACTION_DOWN, code, 0)));
        assertFalse(gesture.handle(event(1800, 1850, KeyEvent.ACTION_UP, code, KeyEvent.FLAG_CANCELED)));
        assertFalse(gesture.handle(event(1900, 1900, KeyEvent.ACTION_DOWN, code, 0)));
        assertFalse(gesture.handle(event(1980, 1980, KeyEvent.ACTION_DOWN, code, 0)));
        assertFalse(gesture.handle(event(1980, 2000, KeyEvent.ACTION_UP, code, 0)));
        assertFalse(gesture.handle(event(2500, 2500, KeyEvent.ACTION_DOWN, code, 0)));
    }

    @Test public void mappedHomeWaitsForSecondPressAndOpensOnlyTheDrawer() {
        SleepService service = mappedHomeService();
        int code = KeyEvent.KEYCODE_BUTTON_1;
        tap(service, code);
        assertNull(Shadows.shadowOf(service).getNextStartedActivity());
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(150));
        tap(service, code);
        Intent drawer = Shadows.shadowOf(service).getNextStartedActivity();
        assertNotNull(drawer);
        assertEquals(RemoteKeys.APP_DRAWER_GESTURE, drawer.getStringExtra(RemoteKeys.EXTRA_OPEN));
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1));
        assertNull(Shadows.shadowOf(service).getNextStartedActivity());
    }

    @Test public void mappedSingleHomeOpensAfterTheWindow() {
        SleepService service = mappedHomeService();
        tap(service, KeyEvent.KEYCODE_BUTTON_1);
        assertNull(Shadows.shadowOf(service).getNextStartedActivity());
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(HomeDoublePress.WINDOW_MS + 1));
        Intent home = Shadows.shadowOf(service).getNextStartedActivity();
        assertNotNull(home);
        assertEquals(HomeActivity.class.getName(), home.getComponent().getClassName());
        assertTrue(home.hasCategory(Intent.CATEGORY_HOME));
        assertNull(home.getStringExtra(RemoteKeys.EXTRA_OPEN));
    }

    @Test public void homeHelperUsesAnAppLaunchWhenStockHomeRetainsTheRole() {
        SleepService service = mappedHomeService();
        String stock = "com.google.android.tvlauncher";
        android.content.pm.ActivityInfo activity = new android.content.pm.ActivityInfo();
        activity.packageName = stock;
        activity.name = stock + ".MainActivity";
        activity.applicationInfo = new android.content.pm.ApplicationInfo();
        activity.applicationInfo.packageName = stock;
        activity.applicationInfo.flags = android.content.pm.ApplicationInfo.FLAG_SYSTEM;
        activity.exported = true;
        android.content.pm.PackageInfo installed = new android.content.pm.PackageInfo();
        installed.packageName = stock;
        installed.applicationInfo = activity.applicationInfo;
        org.robolectric.shadows.ShadowPackageManager packages = Shadows.shadowOf(service.getPackageManager());
        packages.installPackage(installed);
        packages.addOrUpdateActivity(activity);
        android.content.IntentFilter filter = new android.content.IntentFilter(Intent.ACTION_MAIN);
        filter.addCategory(Intent.CATEGORY_HOME);
        filter.addCategory(Intent.CATEGORY_DEFAULT);
        filter.setPriority(2);
        packages.addIntentFilterForActivity(new android.content.ComponentName(stock, activity.name), filter);

        tap(service, KeyEvent.KEYCODE_BUTTON_1);
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(HomeDoublePress.WINDOW_MS + 1));
        Intent launch = Shadows.shadowOf(service).getNextStartedActivity();
        assertNotNull(launch);
        assertEquals(HomeActivity.class.getName(), launch.getComponent().getClassName());
        assertFalse(launch.hasCategory(Intent.CATEGORY_HOME));
    }

    @Test public void hiddenPatchWallReturnsHomeWithoutInterceptingXiaomiControls() {
        SleepService service = Robolectric.buildService(SleepService.class).create().get();
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(10));
        String patchWall = "com.mitv.tvhome.atv";
        AccessibilityEvent event = AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED);
        event.setPackageName(patchWall);
        event.setClassName(patchWall + ".app.PatchWallActivity");
        service.onAccessibilityEvent(event);
        assertNull(Shadows.shadowOf(service).getNextStartedActivity());

        HomeOptions.prefs(service).edit().putString("hidden_apps", patchWall).apply();
        for (String control : new String[]{".app.settings.MainSettingsActivity", ".app.tv.InputSourcePopupActivity"}) {
            event.setClassName(patchWall + control);
            service.onAccessibilityEvent(event);
            assertNull(Shadows.shadowOf(service).getNextStartedActivity());
        }
        for (String home : new String[]{".app.PatchWallActivity", ".app.BannerLogoA"}) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2));
            event.setClassName(patchWall + home);
            service.onAccessibilityEvent(event);
            Intent returned = Shadows.shadowOf(service).getNextStartedActivity();
            assertNotNull(returned);
            assertEquals(HomeActivity.class.getName(), returned.getComponent().getClassName());
        }
    }

    @Test public void savedAppDrawerActionLaunchesTheDrawerOnPressAndRespectsPause() {
        SleepService service = mappedHomeService();
        int button = KeyEvent.KEYCODE_BUTTON_5;
        RemoteKeys.set(service, button, RemoteKeys.APP_DRAWER);
        tap(service, button);
        Intent drawer = Shadows.shadowOf(service).getNextStartedActivity();
        assertNotNull(drawer);
        assertEquals(RemoteKeys.APP_DRAWER, drawer.getStringExtra(RemoteKeys.EXTRA_OPEN));

        HomeOptions.prefs(service).edit().putBoolean("remote_keys_on", false).apply();
        tap(service, button);
        assertNull(Shadows.shadowOf(service).getNextStartedActivity());
    }

    private static SleepService mappedHomeService() {
        SleepService service = Robolectric.buildService(SleepService.class).create().get();
        service.getSharedPreferences("home", 0).edit().putBoolean("remote_keys_on", true).apply();
        RemoteKeys.set(service, KeyEvent.KEYCODE_BUTTON_1, RemoteKeys.HOME);
        return service;
    }

    private static void tap(SleepService service, int code) {
        long now = SystemClock.uptimeMillis();
        service.onKeyEvent(event(now, now, KeyEvent.ACTION_DOWN, code, 0));
        service.onKeyEvent(event(now, now, KeyEvent.ACTION_UP, code, 0));
    }

    private static KeyEvent event(long down, long at, int action, int code, int flags) {
        return new KeyEvent(down, at, action, code, 0, 0, 1, 12, flags);
    }
}

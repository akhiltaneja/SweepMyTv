package com.sweepmytv.launcher;

import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.View;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

import static com.sweepmytv.launcher.HomePreviewTest.call;
import static com.sweepmytv.launcher.HomePreviewTest.field;
import static com.sweepmytv.launcher.HomePreviewTest.menuLabels;
import static com.sweepmytv.launcher.HomePreviewTest.selectSetting;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 29)
public class SetupChecklistTest {
    private static void assertLayoutChoices(HomeActivity home, int active) throws Exception {
        List<?> rows = (List<?>) field(home, "menuItems");
        assertEquals(3, rows.size());
        for (int i = 0; i < rows.size(); i++) {
            View row = (View) rows.get(i);
            assertEquals(i == active, row.isSelected());
            assertTrue(row.getContentDescription().toString().endsWith(i == active ? ", on" : ", off"));
            android.widget.TextView label = row.findViewById(R.id.input_label);
            assertNotNull(label.getCompoundDrawablesRelative()[0]);
            assertNull(row.findViewWithTag("selection-tick"));
        }
    }

    @Test public void firstHomePickerPersistsAppsOnlyAndIsReachableFromAppearance() throws Exception {
        var app = RuntimeEnvironment.getApplication();
        var installed = app.getPackageManager().getPackageInfo(app.getPackageName(), 0);
        installed.firstInstallTime = installed.lastUpdateTime = 1000L;
        Shadows.shadowOf(app.getPackageManager()).installPackage(installed);
        try (var controller = Robolectric.buildActivity(HomeActivity.class).setup()) {
            HomeActivity home = controller.get();
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertEquals("Choose your Home layout", field(home, "settingsHeading"));
            assertLayoutChoices(home, 1);
            call(home, "focusMenu", new Class[]{int.class}, 2);
            assertLayoutChoices(home, 1);
            selectSetting(home, "Apps only");
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            home = controller.get();
            assertEquals("Finish setup", field(home, "settingsHeading"));
            assertEquals(true, field(home, "appsOnly"));
            assertNull(Shadows.shadowOf(home).getLastRequestedPermission());
        }
        try (var controller = Robolectric.buildActivity(HomeActivity.class).setup()) {
            HomeActivity home = controller.get();
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertFalse((boolean) field(home, "firstSetupPending"));
            assertEquals(true, field(home, "appsOnly"));
            call(home, "openAppearance", new Class[]{});
            selectSetting(home, "Home layout");
            assertEquals("Home layout", field(home, "settingsHeading"));
            assertEquals(0, field(home, "menuIdx"));
            assertLayoutChoices(home, 0);
            selectSetting(home, "Essential");
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            home = controller.get();
            assertEquals(true, field(home, "essential"));
            assertEquals(false, field(home, "appsOnly"));
            assertFalse((boolean) field(home, "firstSetupPending"));
        }
    }

    static void installListingsPermission() {
        android.content.pm.PermissionInfo info = new android.content.pm.PermissionInfo();
        info.name = "android.permission.READ_TV_LISTINGS";
        info.packageName = "com.android.providers.tv";
        info.protectionLevel = android.content.pm.PermissionInfo.PROTECTION_DANGEROUS;
        Shadows.shadowOf(RuntimeEnvironment.getApplication().getPackageManager()).addPermissionInfo(info);
    }

    @Test public void unavailableTvListingsDoesNotBlockCompletionOrLeaveANumberingGap() throws Exception {
        var controller = Robolectric.buildActivity(HomeActivity.class).setup();
        try {
            HomeActivity activity = controller.get();
            call(activity, "openFinishSetup", new Class[]{});
            List<String> rows = menuLabels(activity);
            assertFalse(rows.stream().anyMatch(label -> label.contains("Read TV listings")));
            assertTrue(rows.contains("2. Notification access"));
            assertTrue(rows.contains("3. Set up Aerial Views"));
            assertEquals(3, call(activity, "setupStepCount", new Class[]{}));
            assertNull(Shadows.shadowOf(activity).getLastRequestedPermission());
        } finally {
            controller.pause().stop().destroy();
        }
    }

    @Test public void firstLaunchShowsChecklistAndRequestsPermissionsOnlyOnSelection() throws Exception {
        installListingsPermission();
        String watchNext = "android.permission.READ_TV_LISTINGS";
        var app = RuntimeEnvironment.getApplication();
        HomeOptions.prefs(app).edit().clear().commit();
        assertEquals("Sweep TV Clock", ScreenSavers.available(app).get(new ComponentName(app, SweepDream.class)));
        var installed = app.getPackageManager().getPackageInfo(app.getPackageName(), 0);
        installed.firstInstallTime = installed.lastUpdateTime = 1000L;
        Shadows.shadowOf(app.getPackageManager()).installPackage(installed);
        Shadows.shadowOf(RuntimeEnvironment.getApplication()).denyPermissions(
                android.Manifest.permission.ACCESS_FINE_LOCATION, watchNext);
        var controller = Robolectric.buildActivity(HomeActivity.class).setup();
        try {
            HomeActivity activity = controller.get();
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            var shadow = Shadows.shadowOf(activity);
            assertNull(shadow.getLastRequestedPermission());
            assertEquals("Choose your Home layout", field(activity, "settingsHeading"));
            assertEquals(java.util.Arrays.asList("Apps only", "Essential", "Full"), menuLabels(activity));
            assertEquals(1, field(activity, "menuIdx"));
            selectSetting(activity, "Essential");
            assertNull(shadow.getLastRequestedPermission());
            assertEquals("Finish setup", field(activity, "settingsHeading"));
            assertTrue(menuLabels(activity).contains("1. Make Sweep TV my Home"));
            assertTrue(menuLabels(activity).contains("4. Set up Aerial Views"));
            selectSetting(activity, "2. Read TV listings");
            assertArrayEquals(new String[]{watchNext}, shadow.getLastRequestedPermission().requestedPermissions);
            var grants = Shadows.shadowOf(RuntimeEnvironment.getApplication());
            grants.grantPermissions(watchNext);
            activity.onRequestPermissionsResult(shadow.getLastRequestedPermission().requestCode,
                    new String[]{watchNext}, new int[]{android.content.pm.PackageManager.PERMISSION_GRANTED});
            View done = (View) ((List<?>) field(activity, "menuItems")).get(1);
            assertTrue(done.getContentDescription().toString().contains("Done"));
            grants.denyPermissions(watchNext);
            controller.pause().resume();
            View pending = (View) ((List<?>) field(activity, "menuItems")).get(1);
            assertFalse(pending.getContentDescription().toString().contains("Done"));
        } finally {
            controller.pause().stop().destroy();
        }
    }

    @Test public void alreadyDefaultOnFreshInstallStillOpensTheChecklist() throws Exception {
        installListingsPermission();
        var app = RuntimeEnvironment.getApplication();
        var packages = app.getPackageManager();
        var component = new ComponentName(app, HomeActivity.class);
        var home = new ResolveInfo();
        home.activityInfo = packages.getActivityInfo(component, 0);
        home.isDefault = true;
        var installed = packages.getPackageInfo(app.getPackageName(), 0);
        installed.firstInstallTime = installed.lastUpdateTime = 1000L;
        Shadows.shadowOf(packages).installPackage(installed);
        Shadows.shadowOf(packages).addResolveInfoForIntent(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), home);
        Shadows.shadowOf(app).denyPermissions("android.permission.READ_TV_LISTINGS");
        var controller = Robolectric.buildActivity(HomeActivity.class).setup();
        try {
            HomeActivity activity = controller.get();
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertEquals(false, call(activity, "needsHomeSetup", new Class[]{}));
            assertEquals("Choose your Home layout", field(activity, "settingsHeading"));
            selectSetting(activity, "Full");
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            activity = controller.get();
            assertEquals(false, field(activity, "essential"));
            assertTrue(HomeOptions.prefs(activity).getBoolean("first_setup_opened", false));
            assertEquals("Finish setup", field(activity, "settingsHeading"));
            assertTrue(menuLabels(activity).contains("2. Read TV listings"));
            call(activity, "closeMenu", new Class[]{});
            call(activity, "focusTabs", new Class[]{int.class}, 0);
            activity.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER));
            activity.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_CENTER));
            assertEquals("Continue Watching", field(activity, "settingsHeading"));
            assertTrue(menuLabels(activity).contains("Read TV listings"));
            assertNull(Shadows.shadowOf(activity).getLastRequestedPermission());
        } finally {
            controller.pause().stop().destroy();
        }
    }

    @Test public void quickSettingsUsesListenerGrantAndEnabledAerialForProgress() throws Exception {
        installListingsPermission();
        var controller = Robolectric.buildActivity(HomeActivity.class).setup();
        try {
            HomeActivity activity = controller.get();
            var roles = activity.getSystemService(android.app.role.RoleManager.class);
            org.robolectric.shadows.ShadowRoleManager shadowRoles = org.robolectric.shadow.api.Shadow.extract(roles);
            shadowRoles.addAvailableRole(android.app.role.RoleManager.ROLE_HOME);
            shadowRoles.addHeldRole(android.app.role.RoleManager.ROLE_HOME);
            Shadows.shadowOf(RuntimeEnvironment.getApplication()).grantPermissions("android.permission.READ_TV_LISTINGS");
            var manager = activity.getSystemService(android.app.NotificationManager.class);
            var listener = new ComponentName(activity, WatchService.class);
            android.provider.Settings.Secure.putString(activity.getContentResolver(), "enabled_notification_listeners", "");
            Shadows.shadowOf(manager).setNotificationListenerAccessGranted(listener, true);
            ComponentName aerial = new ComponentName(ScreenSavers.AERIAL, ScreenSavers.AERIAL + ".Dream");
            var packages = Shadows.shadowOf(activity.getPackageManager());
            var service = packages.addServiceIfNotPresent(aerial);
            service.permission = android.Manifest.permission.BIND_DREAM_SERVICE;
            service.exported = true;
            packages.addOrUpdateService(service);
            packages.addIntentFilterForService(aerial, new android.content.IntentFilter("android.service.dreams.DreamService"));
            android.provider.Settings.Secure.putString(activity.getContentResolver(), "screensaver_components", aerial.flattenToString());
            android.provider.Settings.Secure.putInt(activity.getContentResolver(), "screensaver_enabled", 0);
            call(activity, "openQuickSettings", new Class[]{int.class}, 3);
            View row = activity.findViewById(R.id.quick_setup_action);
            assertNotNull(row);
            android.widget.TextView status = row.findViewById(R.id.input_status);
            assertEquals("3 of 4", status.getText().toString());
            assertEquals(0xFF46252B, ((android.graphics.drawable.GradientDrawable) row.getBackground()).getColor().getDefaultColor());
            call(activity, "focusMenu", new Class[]{int.class}, 1);
            assertEquals(0xFFFF929F, ((android.graphics.drawable.GradientDrawable) row.getBackground()).getColor().getDefaultColor());
            controller.pause();
            android.provider.Settings.Secure.putInt(activity.getContentResolver(), "screensaver_enabled", 1);
            controller.resume();
            assertFalse(menuLabels(activity).contains("Finish setup"));
            assertTrue(menuLabels(activity).contains("Sweep TV settings"));
            call(activity, "openSystemSettings", new Class[]{});
            selectSetting(activity, "Finish setup");
            selectSetting(activity, "4. Set up Aerial Views");
            assertEquals("Aerial Views settings", field(activity, "settingsHeading"));
            Shadows.shadowOf(manager).setNotificationListenerAccessGranted(listener, false);
            android.provider.Settings.Secure.putString(activity.getContentResolver(), "enabled_notification_listeners", listener.flattenToString());
            assertEquals(false, call(activity, "notificationAccess", new Class[]{}));
            call(activity, "openQuickSettings", new Class[]{int.class}, 3);
            assertTrue(menuLabels(activity).contains("Finish setup"));
        } finally {
            controller.pause().stop().destroy();
        }
    }

    @Test public void finishSetupLetsUsersOptIntoEachSport() throws Exception {
        var prefs = HomeOptions.prefs(RuntimeEnvironment.getApplication());
        prefs.edit().remove(FormulaOne.KEY).remove("scores").apply();
        var controller = Robolectric.buildActivity(HomeActivity.class).setup();
        try {
            HomeActivity activity = controller.get();
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            call(activity, "openQuickSettings", new Class[]{int.class}, 3);
            selectSetting(activity, "Finish setup");
            assertTrue(menuLabels(activity).containsAll(List.of("Formula 1", "Cricket")));
            assertFalse(prefs.getBoolean(FormulaOne.KEY, false));
            assertFalse(prefs.getBoolean("sport_cricket", false));
            selectSetting(activity, "Formula 1");
            assertTrue(prefs.getBoolean(FormulaOne.KEY, false));
            assertFalse(prefs.getBoolean("sport_cricket", false));
            selectSetting(activity, "Cricket");
            assertTrue(prefs.getBoolean("sport_cricket", false));
            selectSetting(activity, "Formula 1");
            assertFalse(prefs.getBoolean(FormulaOne.KEY, false));
            assertTrue(prefs.getBoolean("sport_cricket", false));
            assertEquals("Finish setup", field(activity, "settingsHeading"));
        } finally {
            controller.pause().stop().destroy();
        }
    }

    @Test public void remindersAreLimitedToTwoLocalWindowsAndDoNotCatchUp() {
        var prefs = RuntimeEnvironment.getApplication().getSharedPreferences("setup_reminders", 0);
        var day = LocalDateTime.of(2026, 11, 22, 8, 59);
        assertFalse(SetupReminders.takeSlot(prefs, day));
        assertTrue(SetupReminders.takeSlot(prefs, day.plusMinutes(1)));
        assertFalse(SetupReminders.takeSlot(prefs, day.withHour(16)));
        assertTrue(SetupReminders.takeSlot(prefs, day.withHour(18)));
        assertFalse(SetupReminders.takeSlot(prefs, day.withHour(23)));
        assertFalse(SetupReminders.takeSlot(prefs, day.withHour(10)));
        assertTrue(SetupReminders.takeSlot(prefs, day.plusDays(1).withHour(22)));
        assertFalse(SetupReminders.takeSlot(prefs, day.plusDays(1).withHour(12)));
    }

}

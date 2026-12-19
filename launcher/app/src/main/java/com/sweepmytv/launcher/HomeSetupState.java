package com.sweepmytv.launcher;

import android.app.role.RoleManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Build;
import android.provider.Settings;
import java.util.EnumSet;

/** Read-only setup checks. A granted Home role and the actual Home resolver may differ. */
final class HomeSetupState {
    static final String WATCH_NEXT_PERMISSION = "android.permission.READ_TV_LISTINGS";
    enum SetupStep { HOME, LISTINGS, NOTIFICATIONS, AERIAL }
    private final Context context;

    HomeSetupState(Context context) { this.context = context; }

    private Boolean listingsOffered;

    boolean offersListingsPermission() {
        if (listingsOffered == null) {
            try {
                context.getPackageManager().getPermissionInfo(WATCH_NEXT_PERMISSION, 0);
                listingsOffered = true;
            } catch (PackageManager.NameNotFoundException unavailable) {
                listingsOffered = false;
            }
        }
        return listingsOffered;
    }

    int setupStepCount() {
        return SetupStep.values().length - (offersListingsPermission() ? 0 : 1);
    }

    boolean watchNextPermissionMissing() {
        return offersListingsPermission() && context.checkSelfPermission(WATCH_NEXT_PERMISSION) != PackageManager.PERMISSION_GRANTED;
    }

    boolean notificationAccess() {
        ComponentName listener = new ComponentName(context, WatchService.class);
        if (Build.VERSION.SDK_INT >= 27) {
            android.app.NotificationManager manager = context.getSystemService(android.app.NotificationManager.class);
            if (manager != null) {
                try {
                    return manager.isNotificationListenerAccessGranted(listener);
                } catch (SecurityException ignored) { /* Fall back on TVs that restrict this lookup. */ }
            }
        }
        String on = Settings.Secure.getString(context.getContentResolver(), "enabled_notification_listeners");
        if (on == null) return false;
        for (String name : on.split(":")) if (listener.equals(ComponentName.unflattenFromString(name))) return true;
        return false;
    }

    EnumSet<SetupStep> completedSetupSteps() {
        EnumSet<SetupStep> done = EnumSet.noneOf(SetupStep.class);
        if (!needsHomeSetup()) done.add(SetupStep.HOME);
        if (offersListingsPermission() && !watchNextPermissionMissing()) done.add(SetupStep.LISTINGS);
        if (notificationAccess()) done.add(SetupStep.NOTIFICATIONS);
        ComponentName saver = ScreenSavers.active(context);
        if (saver != null && ScreenSavers.AERIAL.equals(saver.getPackageName())
                && Settings.Secure.getInt(context.getContentResolver(), "screensaver_enabled", 1) != 0
                && ScreenSavers.available(context).containsKey(saver))
            done.add(SetupStep.AERIAL);
        return done;
    }

    ResolveInfo resolveHome() {
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        return context.getPackageManager().resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY);
    }

    String selectedHomePackage(ResolveInfo resolved) {
        String target = resolved == null || resolved.activityInfo == null ? "" : resolved.activityInfo.packageName;
        if (Build.VERSION.SDK_INT >= 29) {
            RoleManager roles = context.getSystemService(RoleManager.class);
            if (roles != null && roles.isRoleAvailable(RoleManager.ROLE_HOME)) {
                // Some TVs resolve HOME to a higher-priority stock activity even after selecting Sweep TV.
                if (roles.isRoleHeld(RoleManager.ROLE_HOME)) return context.getPackageName();
                if (context.getPackageName().equals(target)) return "";
            }
        }
        return target;
    }

    boolean needsHomeSetup() {
        return !context.getPackageName().equals(selectedHomePackage(resolveHome()));
    }

    String currentHomeName() {
        ResolveInfo home = resolveHome();
        String selected = selectedHomePackage(home);
        if (context.getPackageName().equals(selected)) return context.getString(R.string.app_name);
        if (selected.isEmpty()) return "See Android settings";
        if ("android".equals(home.activityInfo.packageName)) return "Android chooser";
        return String.valueOf(home.loadLabel(context.getPackageManager()));
    }

    static boolean supersededTask(int previous, int current, int previousDisplay, int currentDisplay) {
        return previous >= 0 && current >= 0 && previous != current && previousDisplay == currentDisplay;
    }

    String routingLabel(ResolveInfo resolved) {
        if (resolved == null || resolved.activityInfo == null) return "Check Home button";
        return context.getPackageName().equals(resolved.activityInfo.packageName)
                ? "Android default" : "Selected · Check Home button";
    }
}

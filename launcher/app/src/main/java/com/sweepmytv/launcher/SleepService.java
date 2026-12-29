package com.sweepmytv.launcher;

// Adapted from tv-vibehack's launcher (SleepService.java, pr/control-center), MIT License,
// Copyright (c) 2026 Gathin. See THIRD_PARTY_NOTICES.md.

import android.accessibilityservice.AccessibilityService;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.util.Log;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.List;

/**
 * Puts the TV in standby for "Turn off now" and the sleep timer. This TV has no device-admin support,
 * so lockNow() isn't available; the accessibility "lock screen" global action does the same job.
 *
 * Also types a match into JioHotstar's search when a Cricket card has no direct link: JioHotstar's search
 * links open an empty search page. It only acts for 30 s after you pick a card and looks for nothing but the search box.
 *
 * And keeps Sweep TV as the home screen while the TV's own launcher stays enabled (on Google TV the Assistant needs
 * it: results such as "show me action movies" open on its home screen), though Android may send Home to it. So the
 * Home key opens Sweep TV, and so does the built-in launcher's home screen appearing on its own (after a restart,
 * or backing out of its pages), except within a few seconds of the Assistant, when it is showing results. The
 * built-in launchers are found at start: system apps that can be the home screen (launchers you installed, like
 * Projectivy, are left alone). The approach follows Matinee's HomeKeyService (MIT). Events come only from JioHotstar,
 * those launchers and the Assistant.
 *
 * Keys: it filters Home (above), OK while the sleep warning is up ("15 more minutes"), and remote buttons you've
 * given a job in Sweep TV settings → Remote keys (RemoteKeys); every other key passes through untouched. A button with a
 * hold job does it when held for HOLD_MS, and its press job when let go sooner.
 *
 * Sweep TV also returns after standby while it handles Home (adapted from CleanYourTV, MIT).
 * The sleep warning is a small card drawn as an accessibility overlay, so no "display over other apps" permission.
 * You switch it on yourself in Settings → Device Preferences → Accessibility; if a force stop switches it off,
 * ServiceRepair can put it back (see there).
 */
public class SleepService extends AccessibilityService {
    private static final String TAG = "GlassSleep";
    private static final String SEARCH_BAR = Cricket.HOTSTAR + ":id/search_bar";
    private static final long SEARCH_WAIT_MS = 30_000;
    private static SleepService running;
    private static String pendingSearch;
    private static long pendingUntil;
    private static final String ASSISTANT = "com.google.android.katniss";
    private static final String PATCHWALL = "com.mitv.tvhome.atv";
    /** The built-in launchers' home screens (package/class), found at start. */
    private final java.util.Set<String> stockHomes = new java.util.HashSet<>();
    private final java.util.Set<String> stockPackages = new java.util.HashSet<>();
    private static final long ASSISTANT_GRACE_MS = 8_000, BOOT_WINDOW_MS = 2 * 60_000, REOPEN_GUARD_MS = 1_000;
    private long assistantAt, openedAt, keyAt;
    private static final long HOLD_MS = 600, WAKE_DELAY_MS = 800;
    /** The held button's hold job, waiting for HOLD_MS; null once it ran or the button came up. */
    private Runnable holding;
    private boolean held;
    /** Home held for HOLD_MS: Google TV's dashboard (Android's notification panel), as Home does without Sweep TV. */
    private final Runnable homeHold = () -> { homeHeld = true; performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS); };
    private boolean homeHeld;
    private final HomeDoublePress homeDoublePress = new HomeDoublePress();
    private final Runnable singleHome = () -> {
        homeDoublePress.clear();
        if (!otherLauncherChosen()) launchHome();
    };
    private BroadcastReceiver screenOn;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final VolumeRepeater volume=new VolumeRepeater(main,direction->{
        android.media.AudioManager audio=getSystemService(android.media.AudioManager.class);
        if(audio!=null)try{audio.adjustVolume(direction,android.media.AudioManager.FLAG_SHOW_UI);}catch(RuntimeException e){Log.w(TAG,"Volume adjustment unavailable: "+e.getClass().getSimpleName());}
    });

    /** Remote keys: the next button pressed is reported here instead of doing anything (null when not learning). */
    interface KeyListener { void onKey(int keyCode, String device); }
    private static KeyListener learning;

    static boolean isRunning() { return running != null; }

    static boolean handlesHome(android.content.pm.ResolveInfo androidHome) {
        SleepService service = running;
        return service != null && !service.otherLauncherChosen(androidHome);
    }

    static boolean lock() {
        return Sleep.SUPPORTED && running != null && running.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN);
    }

    /** The TV's own power menu (Restart, and Power off on most TVs); it asks before it acts. */
    static boolean powerMenu() {
        return running != null && running.performGlobalAction(GLOBAL_ACTION_POWER_DIALOG);
    }

    /** Types {@code text} into JioHotstar's search box once it shows up. False if the service is off. */
    static boolean searchHotstar(String text) {
        if (running == null) return false;
        pendingSearch = text;
        pendingUntil = SystemClock.uptimeMillis() + SEARCH_WAIT_MS;
        return true;
    }

    @Override protected void onServiceConnected() {
        running = this;
        findStockHomes();
        ServiceRepair.connected(this, SleepService.class);
        // After a restart the Google TV home screen is up before this service binds: take over once.
        if (SystemClock.elapsedRealtime() < BOOT_WINDOW_MS) openHome();
        // After Sweep TV updates itself (or the service comes back for any other reason), Android shows the built-in
        // launcher while this service is unbound, so the window event that would bring Sweep TV back is missed: if
        // that launcher is what's in front now, take over once.
        main.postDelayed(() -> {
            AccessibilityNodeInfo root = getRootInActiveWindow();
            if (root != null && root.getPackageName() != null && stockPackages.contains(root.getPackageName().toString())) openHome();
        }, 500);
        // Xiaomi and other TVs may restore the last input or app before Sweep TV opens.
        if (screenOn == null) {
            screenOn = new BroadcastReceiver() {
                @Override public void onReceive(Context c, Intent i) {
                    if (Intent.ACTION_SCREEN_OFF.equals(i.getAction())) {
                        volume.stop();
                        cancelHomeGesture();
                        return;
                    }
                    long on = SystemClock.elapsedRealtime();
                    main.postDelayed(() -> {
                        PowerManager power = getSystemService(PowerManager.class);
                        if (screenOn != null && power != null && power.isInteractive()
                                && keyAt < on && !otherLauncherChosen()) openHome();
                    }, WAKE_DELAY_MS);
                }
            };
            IntentFilter screens=new IntentFilter(Intent.ACTION_SCREEN_ON);screens.addAction(Intent.ACTION_SCREEN_OFF);registerReceiver(screenOn,screens);
        }
    }

    @Override protected boolean onKeyEvent(KeyEvent event) {
        int code = event.getKeyCode();
        boolean up = event.getAction() == KeyEvent.ACTION_UP && !event.isCanceled();
        if (code != KeyEvent.KEYCODE_POWER && code != KeyEvent.KEYCODE_TV_POWER && code != KeyEvent.KEYCODE_WAKEUP) {
            keyAt = SystemClock.elapsedRealtime();
        }
        if((code==KeyEvent.KEYCODE_VOLUME_UP||code==KeyEvent.KEYCODE_VOLUME_DOWN)
                &&(event.getRepeatCount()==0||event.getAction()==KeyEvent.ACTION_UP))
            Log.i(TAG,"Volume input code="+code+" action="+event.getAction()+" scan="+event.getScanCode()
                    +" repeat="+event.getRepeatCount()+" ageMs="+(SystemClock.uptimeMillis()-event.getEventTime())
                    +" filtering="+filtering+" repair="+getSharedPreferences("home",MODE_PRIVATE).getBoolean("volume_repeat_repair",true));
        if(filtering&&getSharedPreferences("home",MODE_PRIVATE).getBoolean("volume_repeat_repair",true)) {
            if(volume.handle(event))return true;
        } else volume.stop();
        if (code == KeyEvent.KEYCODE_HOME) {
            // You chose a launcher you installed yourself (Projectivy…) as the home app: Home is its, not ours.
            if (otherLauncherChosen()) {
                cancelHomeGesture();
                return false;
            }
            // Android's own Home also switches the TV to this device's input over HDMI-CEC (One Touch Play), which an
            // app can't do: let it through where that matters. With Sweep TV the default home app, Android opens
            // Sweep TV itself; on a streaming box, it opens Google TV's home and the window watcher below brings
            // Sweep TV back over it. Only a TV with another default home has Home caught here.
            if (isDefaultHome() || streamingBox()) return false;
            if (consumeDrawerGesture(event)) return true;
            // Pressed: Sweep TV. Held: the dashboard, which catching Home would otherwise take away.
            if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                homeHeld = false;
                main.postDelayed(homeHold, HOLD_MS);
            } else if (event.getAction() == KeyEvent.ACTION_UP) {
                main.removeCallbacks(homeHold);
                if (up && !homeHeld) pressHome(event);
                homeHeld = false;
            }
            return true;
        }
        int id = RemoteKeys.id(event);
        KeyListener l = learning;
        // Navigation and transport-independent system keys cannot have shortcuts.
        // Avoid loading the shortcut map on each key repeat in a video app.
        String action = l == null && RemoteKeys.learnable(id) && watchButtons(this) ? RemoteKeys.action(this, id) : null;
        if (RemoteKeys.HOME.equals(action)) {
            if (consumeDrawerGesture(event)) return true;
        } else if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
            // Break the double press sequence while letting a pending single press finish.
            homeDoublePress.clear();
        }
        if (warning != null && (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER)) {
            if (up) { hideWarning(); Sleep.extend(this); }
            return true;
        }
        if (l != null && event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
            // What the remote sent, for anyone checking with adb logcat why a button can't be changed (a button the
            // TV's software handles itself never shows up here at all).
            Log.i(TAG, "Remote keys: " + KeyEvent.keyCodeToString(code) + " scan " + event.getScanCode()
                    + (RemoteKeys.learnable(id) ? "" : " (can't be changed)"));
        }
        if (l != null && RemoteKeys.learnable(id)) {
            if (up) {
                learning = null;
                android.view.InputDevice input = event.getDevice();
                String name = input == null || input.isVirtual() ? "" : input.getName();
                applyButtonWatching();
                main.post(() -> l.onKey(id, name));
            }
            return true;
        }
        if (action == null) return false;
        String hold = RemoteKeys.holdAction(this, id);
        if (hold == null) {
            if (up) runRemotePress(event, action);
            return true;
        }
        // Held buttons repeat their down event: only the first starts the wait.
        if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
            if (holding != null) main.removeCallbacks(holding);
            held = false;
            holding = () -> { holding = null; held = true; RemoteKeys.run(this, hold); };
            main.postDelayed(holding, HOLD_MS);
        } else if (event.getAction() == KeyEvent.ACTION_UP) {
            if (holding != null) { main.removeCallbacks(holding); holding = null; }
            if (up && !held) runRemotePress(event, action);
            held = false;
        }
        return true;
    }

    private void runRemotePress(KeyEvent event, String action) {
        if (RemoteKeys.HOME.equals(action)) pressHome(event);
        else RemoteKeys.run(this, action);
    }

    private void pressHome(KeyEvent event) {
        if (drawerGestureEnabled() && HomeDoublePress.isShortRelease(event)) {
            main.removeCallbacks(singleHome);
            main.postAtTime(singleHome, event.getEventTime() + HomeDoublePress.WINDOW_MS);
        } else {
            openHome();
        }
    }

    private boolean drawerGestureEnabled() {
        return watchButtons(this) && RemoteKeys.doubleHomeDrawer(this);
    }

    private boolean consumeDrawerGesture(KeyEvent event) {
        if (!drawerGestureEnabled() || !homeDoublePress.handle(event)) return false;
        if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
            main.removeCallbacks(singleHome);
            // A missing release still lets the original tap finish.
            main.postAtTime(singleHome, event.getEventTime() + HOLD_MS);
        } else if (event.getAction() == KeyEvent.ACTION_UP) {
            main.removeCallbacks(singleHome);
            if (HomeDoublePress.isShortRelease(event)) {
                openedAt = SystemClock.elapsedRealtime();
                RemoteKeys.run(this, RemoteKeys.APP_DRAWER_GESTURE);
            } else {
                singleHome.run();
            }
        }
        return true;
    }

    private void cancelHomeGesture() {
        main.removeCallbacks(singleHome);
        homeDoublePress.clear();
    }

    /** Reports the next remote button to {@code l} (or stops listening, with null). False if the service is off. */
    static boolean learn(KeyListener l) {
        learning = l;
        applyButtonWatching();
        return running != null;
    }

    // ---------------------------------------------------------------- sleep timer warning

    private LinearLayout warning;
    private TextView warningText;
    private long warningEnds;
    private final Runnable tick = this::tick;

    /** A minute before the sleep timer: a card counting down, "Press OK for 15 more minutes". */
    static void warn(long at) {
        SleepService s = running;
        if (s != null) s.main.post(() -> s.showWarning(at));
    }

    static void cancelWarning() {
        SleepService s = running;
        if (s != null) s.main.post(s::hideWarning);
    }

    private void showWarning(long at) {
        warningEnds = at;
        if (warning == null) {
            float dp = getResources().getDisplayMetrics().density;
            warning = new LinearLayout(this);
            warning.setOrientation(LinearLayout.VERTICAL);
            warning.setPadding(Math.round(22 * dp), Math.round(16 * dp), Math.round(22 * dp), Math.round(16 * dp));
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(0xEB1C1C1E);
            bg.setCornerRadius(18 * dp);
            bg.setStroke(Math.round(dp), 0x33FFFFFF);
            warning.setBackground(bg);
            warningText = new TextView(this);
            warningText.setTextColor(0xFFF5F5F7);
            warningText.setTextSize(20);
            warningText.setTypeface(getResources().getFont(R.font.outfit));
            warningText.setFontVariationSettings("'wght' 600");
            TextView hint = new TextView(this);
            hint.setText("Press OK for 15 more minutes");
            hint.setTextColor(0xFFA1A1A6);
            hint.setTextSize(14);
            hint.setTypeface(getResources().getFont(R.font.outfit));
            warning.addView(warningText);
            warning.addView(hint);
            WindowManager.LayoutParams lp = new WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT);
            lp.gravity = Gravity.BOTTOM | Gravity.END;
            lp.x = Math.round(40 * dp);
            lp.y = Math.round(40 * dp);
            try {
                getSystemService(WindowManager.class).addView(warning, lp);
            } catch (RuntimeException e) {
                Log.w(TAG, "Couldn't show the sleep warning: " + e);
                warning = null;
            }
            updateKeyFilter();  // OK has to reach the warning
        }
        tick();
    }

    private void tick() {
        main.removeCallbacks(tick);
        long left = warningEnds - System.currentTimeMillis();
        if (left <= 500) {
            hideWarning();
            Sleep.fire(this);
            return;
        }
        if (warningText != null) warningText.setText("Turning off in " + ((left + 999) / 1000) + " s");
        main.postDelayed(tick, Math.max(50, left % 1000 == 0 ? 1000 : left % 1000));
    }

    private void hideWarning() {
        main.removeCallbacks(tick);
        if (warning == null) return;
        try {
            getSystemService(WindowManager.class).removeView(warning);
        } catch (RuntimeException ignored) {
            // Already gone.
        }
        warning = null;
        warningText = null;
        updateKeyFilter();
    }

    /**
     * System apps that can be the home screen, other than Sweep TV and the boot-time fallbacks (negative priority):
     * Google TV's launcher, Android TV's, or the TV maker's. Window events are then limited to them, JioHotstar and
     * the Assistant.
     */
    private void findStockHomes() {
        stockHomes.clear();
        stockPackages.clear();
        android.content.pm.PackageManager pm = getPackageManager();
        for (android.content.pm.ResolveInfo ri : pm.queryIntentActivities(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), android.content.pm.PackageManager.MATCH_ALL)) {
            android.content.pm.ActivityInfo ai = ri.activityInfo;
            if (ri.priority < 0 || ai.packageName.equals(getPackageName())) continue;
            if ((ai.applicationInfo.flags & android.content.pm.ApplicationInfo.FLAG_SYSTEM) == 0) continue;
            stockHomes.add(ai.packageName + "/" + ai.name);
            stockPackages.add(ai.packageName);
        }
        java.util.Set<String> watched = new java.util.HashSet<>(stockPackages);
        watched.add(PATCHWALL);
        watched.add(Cricket.HOTSTAR);
        watched.add(ASSISTANT);
        android.accessibilityservice.AccessibilityServiceInfo info = getServiceInfo();
        if (info != null) {
            info.packageNames = watched.toArray(new String[0]);
            setServiceInfo(info);
        }
        updateKeyFilter();
        Log.i(TAG, "Built-in home screens: " + stockHomes);
    }

    /**
     * Sweep TV settings → Remote keys, On or Off. Unless you chose, it's on once you've given a button a job. Off, the
     * service doesn't watch the remote's buttons, because on some TVs any service that does stops a held Volume button
     * repeating, in every app. Home still reaches Sweep TV, through the window watcher (Google TV's home may show for a
     * moment). The sleep warning's OK and choosing a button for a remote key turn watching on while they need it.
     */
    static boolean watchButtons(Context c) {
        android.content.SharedPreferences p = c.getSharedPreferences("home", MODE_PRIVATE);
        return p.contains("remote_keys_on") ? p.getBoolean("remote_keys_on", true) : !RemoteKeys.all(c).isEmpty();
    }

    /** After Remote keys changes: the running service starts or stops watching buttons now. */
    static void applyButtonWatching() {
        if (running != null) running.main.post(running::updateKeyFilter);
    }

    private boolean filtering;

    /** Watches the buttons while remote keys are on, the sleep warning is up, or a button is being chosen. */
    private void updateKeyFilter() {
        boolean want = watchButtons(this) || warning != null || learning != null;
        android.accessibilityservice.AccessibilityServiceInfo info = getServiceInfo();
        if (info == null) return;
        boolean has = (info.flags & android.accessibilityservice.AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS) != 0;
        if (has == want && filtering == want) return;
        info.flags = want ? info.flags | android.accessibilityservice.AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS
                : info.flags & ~android.accessibilityservice.AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS;
        setServiceInfo(info);
        filtering = want;
        if (!want) {
            volume.stop();
            cancelHomeGesture();
        }
        Log.i(TAG, want ? "Watching the remote's buttons" : "Remote's buttons left to the TV");
    }

    private boolean isDefaultHome() {
        android.content.pm.ResolveInfo r = getPackageManager().resolveActivity(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), android.content.pm.PackageManager.MATCH_DEFAULT_ONLY);
        return r != null && r.activityInfo != null && getPackageName().equals(r.activityInfo.packageName);
    }

    /** A box or stick plugged into a TV (Google TV Streamer, Shield…) rather than a TV: it has no HDMI inputs of its own. */
    private boolean streamingBox() {
        android.media.tv.TvInputManager tim = getSystemService(android.media.tv.TvInputManager.class);
        if (tim == null) return true;
        for (android.media.tv.TvInputInfo i : tim.getTvInputList()) if (i.getType() == android.media.tv.TvInputInfo.TYPE_HDMI) return false;
        return true;
    }

    /**
     * Whether the default home app is a launcher you installed (not Sweep TV, not one the TV came with, not Android's
     * "which app?" chooser). Then Sweep TV stays out of the way of the Home button.
     */
    private boolean otherLauncherChosen() {
        return otherLauncherChosen(getPackageManager().resolveActivity(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), android.content.pm.PackageManager.MATCH_DEFAULT_ONLY));
    }

    private boolean otherLauncherChosen(android.content.pm.ResolveInfo r) {
        if (r == null || r.activityInfo == null) return false;
        String pkg = r.activityInfo.packageName;
        return !pkg.equals(getPackageName()) && !pkg.equals("android") && !stockPackages.contains(pkg)
                && (r.activityInfo.applicationInfo.flags & android.content.pm.ApplicationInfo.FLAG_SYSTEM) == 0;
    }

    void openHome() {
        long now = SystemClock.elapsedRealtime();
        if (now - openedAt < REOPEN_GUARD_MS) return;  // the key and the window it brings up arrive together
        if (otherLauncherChosen()) return;
        launchHome();
    }

    private void launchHome() {
        openedAt = SystemClock.elapsedRealtime();
        try {
            Intent home = new Intent(Intent.ACTION_MAIN).setClass(this, HomeActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            // Keep the system Home task alive when the helper is only opening Sweep as an app (CleanYourTV #1274).
            if (isDefaultHome()) home.addCategory(Intent.CATEGORY_HOME);
            startActivity(home);
        } catch (Exception e) {
            Log.w(TAG, "Couldn't open Sweep TV: " + e);
        }
    }

    @Override public boolean onUnbind(Intent intent) {
        // Unbound while still running: you switched it off, so don't put it back (a force stop never gets here).
        ServiceRepair.disconnected(this, SleepService.class);
        hideWarning();
        if (screenOn != null) {
            try { unregisterReceiver(screenOn); } catch (RuntimeException ignored) { }
            screenOn = null;
        }
        cancelHomeGesture();
        volume.stop();running = null;
        return super.onUnbind(intent);
    }

    private boolean isHiddenPatchWallHome(CharSequence pkg, CharSequence activity) {
        return PATCHWALL.contentEquals(pkg)
                && ((PATCHWALL + ".app.BannerLogoA").contentEquals(activity)
                    || (PATCHWALL + ".app.PatchWallActivity").contentEquals(activity))
                && HomeOptions.hiddenApps(this).contains(PATCHWALL);
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        boolean windowChanged = event.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED;
        if (!windowChanged && pendingSearch == null) return;
        CharSequence pkg = event.getPackageName();
        if (windowChanged && pkg != null) {
            CharSequence activity = event.getClassName();
            if (ASSISTANT.contentEquals(pkg)) {
                assistantAt = SystemClock.elapsedRealtime();
            } else if (activity != null && ((stockPackages.contains(pkg.toString())
                    && (stockHomes.contains(pkg + "/" + activity) || activity.toString().endsWith("ProfileChooserActivity")))
                    || isHiddenPatchWallHome(pkg, activity))) {
                // A built-in launcher's home screen, or the "Choose an account" screen Google TV puts up when it starts.
                if (SystemClock.elapsedRealtime() - assistantAt > ASSISTANT_GRACE_MS) openHome();
                else assistantAt = SystemClock.elapsedRealtime();  // browsing the results: keep them
            }
        }
        String text = pendingSearch;
        if (text == null) return;
        if (SystemClock.uptimeMillis() > pendingUntil) { pendingSearch = null; return; }
        if (pkg != null && !Cricket.HOTSTAR.contentEquals(pkg)) return;
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null || !Cricket.HOTSTAR.contentEquals(root.getPackageName())) return;
        List<AccessibilityNodeInfo> found = root.findAccessibilityNodeInfosByViewId(SEARCH_BAR);
        if (found.isEmpty()) return;
        Bundle args = new Bundle();
        args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text);
        if (found.get(0).performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) {
            pendingSearch = null;
            Log.i(TAG, "Searched JioHotstar for " + text);
        }
    }

    @Override public void onInterrupt() {volume.stop();}
    @Override public void onDestroy(){cancelHomeGesture();volume.stop();super.onDestroy();}
}

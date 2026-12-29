package com.sweepmytv.launcher;

import android.content.ComponentName;
import android.graphics.Bitmap;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import android.service.notification.NotificationListenerService;
import android.util.Log;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Records what video apps play, for the "Recently watched" tab: Android only hands media sessions to an app that holds
 * notification access, so this listener exists to hold that access. Of the notifications themselves it reads only the
 * Play Store's "updates available" ones, for the bell (Updates); everything else is ignored unread.
 * Any app is recorded if it reports a real title; apps that send none (Netflix) or only their own name (Prime Video
 * sends "PrimeVideo") are skipped by that rule, and music apps by the list below.
 * Event-driven (session callbacks), no polling. A title is saved after it has played for 20 seconds, which skips
 * ads, trailers and autoplay previews.
 */
public class WatchService extends NotificationListenerService {
    /** Music and system sessions: not "watched". */
    static final String[] SKIP = {"com.spotify.tv.android", "com.google.android.youtube.tvmusic",
            "com.android.bluetooth", "com.google.android.katniss", "com.sweepmytv.launcher"};
    private static final long MIN_PLAY_MS = 20_000;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Map<MediaController, Watch> watching = new HashMap<>();
    private MediaSessionManager sessions;
    private final MediaSessionManager.OnActiveSessionsChangedListener onChange = this::onSessions;

    /** One app's session: what it's playing and the pending "it's been playing 20 s" check. */
    private final class Watch extends MediaController.Callback {
        final MediaController c;
        final String pkg;
        String appName;
        boolean playing;
        String reportedTitle = "";
        String title = "";
        final Runnable save = this::save;

        Watch(MediaController c, String pkg) { this.c = c; this.pkg = pkg; }

        // Position updates can arrive many times per second. Use the event payload
        // instead of querying the player and PackageManager on the remote's main looper.
        @Override public void onMetadataChanged(MediaMetadata m) {
            String next = mediaTitle(m);
            if (reportedTitle.equals(next)) return;
            reportedTitle = next;
            update();
        }

        @Override public void onPlaybackStateChanged(PlaybackState s) {
            boolean next = isPlaying(s);
            if (playing == next) return;
            playing = next;
            update();
        }
        @Override public void onSessionDestroyed() { stop(this); }

        void update() {
            String next = playing ? reportedTitle : "";
            if (!next.isEmpty()) {
                if (appName == null) appName = appLabel(pkg);
                String normalized = squash(next);
                // Non-Latin titles can normalize to an empty string. Keep them.
                if (!normalized.isEmpty() && appName.contains(normalized)) next = "";
            }
            if (next.equals(title)) return;
            title = next;
            main.removeCallbacks(save);
            if (!title.isEmpty()) main.postDelayed(save, MIN_PLAY_MS);
        }

        void save() {
            if (watching.get(c) != this || title.isEmpty() || !isPlaying(c.getPlaybackState())) return;
            MediaMetadata m = c.getMetadata();
            if (!title.equals(mediaTitle(m))) return;
            String sub = text(m, MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE, MediaMetadata.METADATA_KEY_ARTIST,
                    MediaMetadata.METADATA_KEY_ALBUM);
            Bitmap art = art(m);
            RecentStore.record(WatchService.this, pkg, title, sub, art);
        }
    }

    @Override
    public void onListenerConnected() {
        Log.i("GlassRecent", "Notification access on; watching video apps");
        attachSessions();
        scanUpdates();
    }

    /**
     * Starts following media sessions. Just after a reinstall Android can bind this listener before it has confirmed
     * its access, and refuse the sessions; it then tries again every 30 seconds until they're allowed (before this,
     * the refusal crashed the whole app, home screen included, on start).
     */
    private void attachSessions() {
        main.removeCallbacks(retryAttach);
        MediaSessionManager m = getSystemService(MediaSessionManager.class);
        ComponentName me = new ComponentName(this, WatchService.class);
        try {
            m.addOnActiveSessionsChangedListener(onChange, me, main);
            sessions = m;
            onSessions(m.getActiveSessions(me));
        } catch (SecurityException e) {
            Log.w("GlassRecent", "Media sessions not allowed yet, trying again in 30 s: " + e.getMessage());
            main.postDelayed(retryAttach, 30_000);
        }
    }

    private final Runnable retryAttach = this::attachSessions;

    @Override public void onNotificationPosted(android.service.notification.StatusBarNotification sbn) { if (Updates.relevant(sbn)) scanUpdates(); }

    @Override public void onNotificationRemoved(android.service.notification.StatusBarNotification sbn) { if (Updates.relevant(sbn)) scanUpdates(); }

    private void scanUpdates() {
        try { Updates.update(getActiveNotifications()); } catch (Exception e) { Log.w("GlassUpdates", "Couldn't read: " + e); }
    }

    @Override
    public void onListenerDisconnected() {
        main.removeCallbacks(retryAttach);
        if (sessions != null) sessions.removeOnActiveSessionsChangedListener(onChange);
        for (Watch w : watching.values().toArray(new Watch[0])) stop(w);
    }

    private void onSessions(List<MediaController> list) {
        if (list == null) list = java.util.Collections.emptyList();
        java.util.HashSet<android.media.session.MediaSession.Token> active = new java.util.HashSet<>();
        for (MediaController c : list) active.add(c.getSessionToken());
        for (Watch w : watching.values().toArray(new Watch[0])) {
            if (!active.contains(w.c.getSessionToken())) stop(w);
        }
        for (MediaController c : list) {
            boolean known = false;
            for (MediaController k : watching.keySet()) if (k.getSessionToken().equals(c.getSessionToken())) known = true;
            if (known) continue;
            String pkg = c.getPackageName();
            if (pkg == null || !watched(pkg)) continue;
            Log.i("GlassRecent", "Listening to " + pkg);
            Watch w = new Watch(c, pkg);
            watching.put(c, w);
            c.registerCallback(w, main);
            w.onMetadataChanged(c.getMetadata());
            w.onPlaybackStateChanged(c.getPlaybackState());
        }
    }

    private void stop(Watch w) {
        main.removeCallbacks(w.save);
        w.c.unregisterCallback(w);
        watching.remove(w.c);
    }

    static boolean watched(String pkg) {
        for (String a : SKIP) if (a.equals(pkg)) return false;
        return true;
    }

    private static String mediaTitle(MediaMetadata m) {
        return text(m, MediaMetadata.METADATA_KEY_DISPLAY_TITLE, MediaMetadata.METADATA_KEY_TITLE);
    }

    private static boolean isPlaying(PlaybackState state) {
        return state != null && state.getState() == PlaybackState.STATE_PLAYING;
    }

    /** Used to ignore app-name placeholders such as Prime Video's "PrimeVideo". */
    private String appLabel(String pkg) {
        try {
            return squash(getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(pkg, 0)).toString());
        } catch (Exception e) {
            return "";
        }
    }

    private static String squash(String s) { return s.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]", ""); }

    static String text(MediaMetadata m, String... keys) {
        if (m == null) return "";
        for (String k : keys) {
            CharSequence v = m.getText(k);
            if (v != null && v.toString().trim().length() > 0) return v.toString().trim();
        }
        return "";
    }

    static Bitmap art(MediaMetadata m) {
        for (String k : new String[]{MediaMetadata.METADATA_KEY_ART, MediaMetadata.METADATA_KEY_ALBUM_ART,
                MediaMetadata.METADATA_KEY_DISPLAY_ICON}) {
            Bitmap b = m.getBitmap(k);
            if (b != null) return b;
        }
        return null;
    }
}

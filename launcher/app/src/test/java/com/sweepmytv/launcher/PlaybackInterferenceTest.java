package com.sweepmytv.launcher;

import static org.junit.Assert.*;

import android.content.SharedPreferences;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import java.io.File;
import java.nio.file.Files;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import org.json.JSONArray;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.LooperMode;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowMediaController;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 29)
@LooperMode(LooperMode.Mode.PAUSED)
public class PlaybackInterferenceTest {
    private static PlaybackState state(int state, int position) {
        return new PlaybackState.Builder().setState(state, position, 1f).build();
    }

    private static MediaMetadata title(String name) {
        return new MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, name).build();
    }

    private static JSONArray history(WatchService service) throws Exception {
        var writer = RecentStore.class.getDeclaredField("writer");
        writer.setAccessible(true);
        ((ExecutorService) writer.get(null)).submit(() -> {}).get(5, TimeUnit.SECONDS);
        File history = new File(service.getExternalFilesDir(null), "recent/recent.json");
        return history.isFile() ? new JSONArray(new String(Files.readAllBytes(history.toPath()), java.nio.charset.StandardCharsets.UTF_8)) : new JSONArray();
    }

    @Test public void positionCallbacksKeepTheOriginalDeadlineAndTheSaveRechecksPlayback() throws Exception {
        WatchService service = Robolectric.buildService(WatchService.class).create().get();
        RecentStore.clear(service);
        MediaSession session = new MediaSession(service, "test playback");
        try {
            MediaController controller = session.getController();
            ShadowMediaController player = Shadow.extract(controller);
            player.setPackageName("example.player");
            var sessions = WatchService.class.getDeclaredMethod("onSessions", List.class);
            sessions.setAccessible(true);
            sessions.invoke(service, List.of(controller));
            var watch = player.getCallbacks().get(0);
            var main = Shadows.shadowOf(Looper.getMainLooper());
            // Leave the controller getters stale to exercise the supplied callback payloads.
            watch.onMetadataChanged(title("पहला"));
            watch.onPlaybackStateChanged(state(PlaybackState.STATE_PLAYING, 0));
            main.idleFor(Duration.ofSeconds(19));
            for (int n = 1; n < 60; n++) {
                watch.onPlaybackStateChanged(state(PlaybackState.STATE_PLAYING, n * 300));
            }
            watch.onMetadataChanged(title("पहला"));
            assertEquals(0, history(service).length());
            player.setMetadata(title("पहला"));
            player.setPlaybackState(state(PlaybackState.STATE_PLAYING, 20000));
            main.idleFor(Duration.ofSeconds(1));
            assertEquals("पहला", history(service).getJSONObject(0).getString("title"));

            player.setMetadata(title("Second"));
            watch.onMetadataChanged(title("Second"));
            player.setPlaybackState(state(PlaybackState.STATE_PAUSED, 35000));
            main.idleFor(Duration.ofSeconds(21));
            assertEquals(1, history(service).length());
            watch.onPlaybackStateChanged(null);
            watch.onPlaybackStateChanged(state(PlaybackState.STATE_PLAYING, 35000));
            player.setPlaybackState(state(PlaybackState.STATE_PLAYING, 35000));
            main.idleFor(Duration.ofSeconds(10));
            watch.onPlaybackStateChanged(state(PlaybackState.STATE_PAUSED, 45000));
            main.idleFor(Duration.ofSeconds(11));
            assertEquals(1, history(service).length());
        } finally {
            service.onListenerDisconnected();
            session.release();
        }
    }

    public static class CountingHelper extends SleepService {
        int mappings, roots;
        @Override public SharedPreferences getSharedPreferences(String name, int mode) {
            if ("remote_keys".equals(name)) mappings++;
            return super.getSharedPreferences(name, mode);
        }
        @Override public AccessibilityNodeInfo getRootInActiveWindow() { roots++; return null; }
    }

    @Test public void arrowsAndBackPassThroughWithoutMappingLookups() {
        CountingHelper helper = Robolectric.buildService(CountingHelper.class).create().get();
        RemoteKeys.set(helper, KeyEvent.KEYCODE_BUTTON_1, RemoteKeys.HOME);
        helper.mappings = 0;
        for (int code : new int[]{KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_LEFT,
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_BACK}) {
            assertFalse(helper.onKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, code)));
            assertFalse(helper.onKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, code)));
        }
        assertEquals(0, helper.mappings);
        assertTrue(helper.onKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BUTTON_1)));
        assertTrue(helper.mappings > 0);
    }

    @Test public void onlyAnActiveHotstarSearchNeedsContentLookups() throws Exception {
        CountingHelper helper = Robolectric.buildService(CountingHelper.class).create().get();
        var running = SleepService.class.getDeclaredField("running");
        running.setAccessible(true);
        running.set(null, helper);
        try {
            var event = AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED);
            event.setPackageName(Cricket.HOTSTAR);
            helper.onAccessibilityEvent(event);
            assertEquals(0, helper.roots);
            assertTrue(SleepService.searchHotstar("test"));
            event.setPackageName("other.player");
            helper.onAccessibilityEvent(event);
            assertEquals(0, helper.roots);
            event.setPackageName(Cricket.HOTSTAR);
            helper.onAccessibilityEvent(event);
            assertEquals(1, helper.roots);
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(31));
            helper.onAccessibilityEvent(event);
            assertEquals(1, helper.roots);
        } finally {
            running.set(null, null);
        }
    }
}

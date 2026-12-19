package com.sweepmytv.launcher;

import static org.junit.Assert.*;
import android.content.Context;
import android.content.pm.ActivityInfo;
import android.content.pm.ResolveInfo;
import android.os.Looper;
import java.io.File;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;
import org.json.JSONArray;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.LooperMode;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=29)
@LooperMode(LooperMode.Mode.PAUSED)
public class PerformanceRegressionTest {
    @Test public void impossibleVendorRamAndPressureGetConservativeBudgets() {
        int mb = ArtworkBudget.MIB;
        ArtworkBudget impossible = ArtworkBudget.from(1740488L * 1024, 973042036L * 1024, 0, false, false);
        assertEquals(-1, impossible.available());
        assertEquals(2 * mb, impossible.cacheBytes());
        assertEquals(mb, ArtworkBudget.from(4096L * mb, 512L * mb, 0, true, false).cacheBytes());
        assertEquals(mb, ArtworkBudget.from(4096L * mb, 175L * mb, 0, false, false).cacheBytes());
        assertEquals(4 * mb, ArtworkBudget.from(1800L * mb, 700L * mb, 0, false, false).cacheBytes());
        assertEquals(8 * mb, ArtworkBudget.from(4096L * mb, 700L * mb, 0, false, false).cacheBytes());
        assertEquals(2 * mb, ArtworkBudget.from(4096L * mb, 700L * mb, 0, false, true).cacheBytes());
    }

    @Test public void supersededAndDestroyedShelvesCannotPublish() throws Exception {
        ThreadPoolExecutor worker = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS, new LinkedBlockingQueue<>());
        List<String> renders = new ArrayList<>();
        try (HomeRows rows = new HomeRows(worker)) {
            rows.enqueue(() -> new ChannelSnapshot(List.of()), value -> renders.add("stale"));
            drain(worker);
            rows.enqueue(() -> new ChannelSnapshot(List.of()), value -> renders.add("current"));
            drain(worker);
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertEquals(List.of("current"), renders);
            rows.enqueue(() -> new ChannelSnapshot(List.of()), value -> renders.add("late"));
            drain(worker);
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertEquals(List.of("current"), renders);
        assertTrue(worker.isShutdown());
    }

    @Test public void onlyDifferentTasksOnTheSameDisplayCanSupersedeEachOther() {
        assertTrue(HomeSetupState.supersededTask(2906, 2907, 0, 0));
        assertFalse(HomeSetupState.supersededTask(2907, 2907, 0, 0));
        assertFalse(HomeSetupState.supersededTask(2906, 2907, 0, 1));
        assertFalse(HomeSetupState.supersededTask(-1, 2907, 0, 0));
    }

    @Test public void selectedHomeAndActualHomeHaveDistinctLabels() {
        Context app = RuntimeEnvironment.getApplication();
        HomeSetupState state = new HomeSetupState(app);
        ResolveInfo result = new ResolveInfo();
        result.activityInfo = new ActivityInfo();
        result.activityInfo.packageName = "com.google.android.tvlauncher";
        assertTrue(state.routingLabel(result).contains("Check Home"));
        result.activityInfo.packageName = app.getPackageName();
        assertEquals("Android default", state.routingLabel(result));
    }

    private static ThreadPoolExecutor writer() throws Exception {
        Field field = RecentStore.class.getDeclaredField("writer");
        field.setAccessible(true);
        return (ThreadPoolExecutor) field.get(null);
    }

    private static void drain(ExecutorService worker) throws Exception {
        worker.submit(() -> {}).get(5, TimeUnit.SECONDS);
    }

    private static JSONArray history(Context app) throws Exception {
        File file = new File(app.getExternalFilesDir(null), "recent/recent.json");
        return file.exists() ? new JSONArray(new String(Files.readAllBytes(file.toPath()), java.nio.charset.StandardCharsets.UTF_8)) : new JSONArray();
    }

    @Test public void removalAndClearCancelPendingHistoryAndAllowLaterPlayback() throws Exception {
        Context app = RuntimeEnvironment.getApplication();
        RecentStore.clear(app);
        ThreadPoolExecutor writer = writer();
        CountDownLatch release = new CountDownLatch(1), running = new CountDownLatch(1);
        writer.execute(() -> {
            running.countDown();
            try { release.await(5, TimeUnit.SECONDS); }
            catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        });
        try {
            assertTrue(running.await(2, TimeUnit.SECONDS));
            RecentStore.record(app, "tv.example", "A", "", null);
            RecentStore.clear(app);
            RecentStore.record(app, "tv.example", "B", "", null);
            RecentStore.remove(app, "tv.example", "B");
            RecentStore.record(app, "tv.example", "C", "old", null);
            RecentStore.record(app, "tv.example", "C", "latest", null);
            assertEquals(0, history(app).length());
        } finally { release.countDown(); }
        drain(writer);
        JSONArray result = history(app);
        assertEquals(1, result.length());
        assertEquals("latest", result.getJSONObject(0).getString("subtitle"));
        RecentStore.record(app, "tv.example", "B", "later", null);
        drain(writer);
        assertEquals("B", history(app).getJSONObject(0).getString("title"));
        RecentStore.clear(app);
    }
}

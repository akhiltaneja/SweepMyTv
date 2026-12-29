package com.sweepmytv.launcher;

import static org.junit.Assert.*;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Looper;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.LooperMode;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 29)
@LooperMode(LooperMode.Mode.PAUSED)
public class TrendingLifecycleTest {
    private Trending trending;
    private ExecutorService worker;
    private SharedPreferences prefs;
    private final AtomicInteger deliveries = new AtomicInteger();

    @Before public void setup() throws Exception {
        Context context = RuntimeEnvironment.getApplication();
        Keys.setCatalogEngine(context, "sweep");
        prefs = context.getSharedPreferences("trending", Context.MODE_PRIVATE);
        trending = new Trending(context);
        var field = Trending.class.getDeclaredField("worker");
        field.setAccessible(true);
        worker = (ExecutorService) field.get(trending);
    }

    @After public void close() { trending.close(); }

    private void drain() throws Exception {
        worker.submit(() -> {}).get(10, TimeUnit.SECONDS);
        Shadows.shadowOf(Looper.getMainLooper()).idle();
    }

    @Test public void hiddenHomeNeverStartsARefreshAndDefersOnlyTheLatestRead() throws Exception {
        trending.setHomeActive(false);
        trending.refreshIfStale(p -> fail("Unexpected refresh"));
        trending.readCached(p -> fail("Superseded read"));
        trending.readCached(p -> deliveries.incrementAndGet());
        drain();
        assertFalse(prefs.contains("try_at"));
        assertEquals(0, deliveries.get());
        trending.setHomeActive(true);
        trending.setHomeActive(true);
        drain();
        assertEquals(1, deliveries.get());
        trending.setHomeActive(false);
        trending.setHomeActive(true);
        drain();
        assertEquals(1, deliveries.get());
    }

    @Test public void aQueuedResultCannotArriveAfterAQuickRoundTrip() throws Exception {
        trending.readCached(p -> deliveries.incrementAndGet());
        worker.submit(() -> {}).get(10, TimeUnit.SECONDS);
        // A cached result is already waiting on the paused UI looper.
        trending.setHomeActive(false);
        trending.setHomeActive(true);
        drain();
        assertEquals(1, deliveries.get());
    }

    @Test public void cancellingAQueuedFetchKeepsBackoffWithoutClaimingSuccess() throws Exception {
        CountDownLatch gate = new CountDownLatch(1);
        worker.submit(() -> { gate.await(); return null; });
        try {
            trending.refreshIfStale(p -> deliveries.incrementAndGet());
            assertTrue(prefs.contains("try_at"));
            trending.setHomeActive(false);
        } finally {
            gate.countDown();
        }
        drain();
        long attempted = prefs.getLong("try_at", 0);
        assertTrue(attempted > 0);
        assertFalse(prefs.contains("ok_at"));
        assertFalse(Trending.recommendationFetchDue(attempted + 1, 0, attempted));
        assertEquals(0, deliveries.get());
        trending.setHomeActive(true);
        drain();
        assertEquals(1, deliveries.get());
        assertFalse(prefs.contains("ok_at"));
        assertEquals(attempted, prefs.getLong("try_at", 0));
    }
}

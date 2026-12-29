package com.sweepmytv.launcher;

import static org.junit.Assert.*;
import android.graphics.Bitmap;
import java.io.File;
import java.io.FileOutputStream;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 29)
public class ArtworkRotationTest {
    private static File image(boolean portrait) throws Exception {
        File file = File.createTempFile("rotation-", ".jpg"); file.deleteOnExit();
        Bitmap bitmap = Bitmap.createBitmap(portrait ? 200 : 300, portrait ? 300 : 200, Bitmap.Config.RGB_565);
        try (FileOutputStream out = new FileOutputStream(file)) { bitmap.compress(Bitmap.CompressFormat.JPEG, 80, out); }
        bitmap.recycle(); return file;
    }

    @Test public void anUncachedAlternateCannotHidePrimaryOrChangeWhenTheDownloadFinishes() throws Exception {
        File primary = image(true), alternate = image(true);
        byte[] data = java.nio.file.Files.readAllBytes(alternate.toPath()); alternate.delete();
        long now = System.currentTimeMillis();
        assertEquals(primary, ArtworkRotation.portrait(primary, alternate, now));
        java.nio.file.Files.write(alternate.toPath(), data);
        assertEquals(primary, ArtworkRotation.portrait(primary, alternate, now));
    }

    @Test public void localMidnightChangesPortraitAcrossRowsAndColdReads() throws Exception {
        File primary = image(true), alternate = image(true);
        java.util.TimeZone original = java.util.TimeZone.getDefault();
        try {
            java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Asia/Kolkata"));
            long day = java.time.Instant.parse("2026-12-26T18:30:00Z").toEpochMilli();
            assertTrue(alternate.setLastModified(day));
            for (int hour : new int[]{0, 6, 12, 18, 23})
                assertEquals(primary, ArtworkRotation.portrait(primary, alternate, day + hour * 3600000L));
            assertEquals(primary, ArtworkRotation.portrait(primary, alternate, day + 86399999L));
            assertEquals(alternate, ArtworkRotation.portrait(primary, alternate, day + 86400000L));
            assertEquals(alternate, ArtworkRotation.portrait(new File(primary.getPath()),
                    new File(alternate.getPath()), day + 86400000L + 3600000L));
            assertEquals(primary, ArtworkRotation.portrait(primary, alternate, day + 2 * 86400000L));
            assertEquals(alternate, ArtworkRotation.portrait(null, alternate, day));
        } finally { java.util.TimeZone.setDefault(original); }
    }

    @Test public void aManualChoiceOverridesDailyRotationAcrossRebuiltRows() throws Exception {
        Trending.Pick p = new Trending.Pick();
        p.sweep = true; p.title = "Example"; p.kind = "movie"; p.id = 17;
        p.catalogPoster = p.poster = image(true);
        p.alternatePoster = image(true);
        long day = p.alternatePoster.lastModified();
        var context = org.robolectric.RuntimeEnvironment.getApplication();
        var titles = new TitlePreferences(context);
        assertEquals(p.catalogPoster, titles.poster(p, day));
        assertEquals(p.alternatePoster, titles.poster(p, day + 86400000L));
        assertTrue(titles.changePoster(p));
        var copy = Recommendations.copy(p, "", "another");
        assertEquals(p.alternatePoster, new TitlePreferences(context).poster(copy, day + 2 * 86400000L));
        assertTrue(titles.changePoster(copy));
        assertEquals(p.catalogPoster, new TitlePreferences(context).poster(copy, day + 86400000L));
    }

    @Test public void unchangedOfflineShelfRefreshesOnlyWhenTheDisplayedPosterChanges() throws Exception {
        var pick = new Trending.Pick();
        pick.sweep = true;
        pick.catalogPoster = pick.poster = image(true);
        pick.alternatePoster = image(true);
        long now = java.time.LocalDate.now().atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli();
        assertTrue(pick.alternatePoster.setLastModified(now));
        var row = new Channels.Channel();
        row.items.add(pick);
        String today = ChannelSnapshot.signature(row, now);
        assertEquals(today, ChannelSnapshot.signature(row, now + Recommendations.WINDOW_MS));
        assertNotEquals(today, ChannelSnapshot.signature(row, now + 26 * 3600000L));
        assertEquals(today, ChannelSnapshot.signature(row, now + 50 * 3600000L));
    }

    @Test public void invalidDimensionsAndEvictedImagesFallBackToPrimary() throws Exception {
        File primary = image(true), landscape = image(false);
        assertEquals(primary, ArtworkRotation.portrait(primary, landscape, System.currentTimeMillis()));
        File alternate = image(true);
        long now = System.currentTimeMillis();
        File selected = ArtworkRotation.portrait(primary, alternate, now);
        if (selected.equals(primary)) selected = ArtworkRotation.portrait(primary, alternate,
                now += 86400000L);
        assertEquals(alternate, selected);
        alternate.delete();
        assertEquals(primary, ArtworkRotation.portrait(primary, alternate, now));
    }
}

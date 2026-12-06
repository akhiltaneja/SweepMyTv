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
        assertEquals(primary, ArtworkRotation.choose("missing-fixture", primary, alternate, true, now));
        java.nio.file.Files.write(alternate.toPath(), data);
        assertEquals(primary, ArtworkRotation.choose("missing-fixture", primary, alternate, true, now));
    }

    @Test public void rotationChangesAcrossWindowsAndStaysConsistentAcrossDuplicateRows() throws Exception {
        File primary = image(true), alternate = image(true);
        long now = System.currentTimeMillis();
        File first = ArtworkRotation.choose("same-title", primary, alternate, true, now);
        assertEquals(first, ArtworkRotation.choose("same-title", primary, alternate, true, now));
        File next = ArtworkRotation.choose("same-title", primary, alternate, true, now + Recommendations.WINDOW_MS);
        assertNotEquals(first, next);
        assertFalse(ArtworkRotation.alternateFirst("same-title", 1, 2)
                == ArtworkRotation.alternateFirst("same-title", 1, 3));
    }

    @Test public void invalidDimensionsAndEvictedImagesFallBackToPrimary() throws Exception {
        File primary = image(true), landscape = image(false);
        assertEquals(primary, ArtworkRotation.choose("bad-shape", primary, landscape, true, System.currentTimeMillis()));
        File alternate = image(true);
        long now = System.currentTimeMillis();
        File selected = ArtworkRotation.choose("eviction", primary, alternate, true, now);
        if (selected.equals(primary)) selected = ArtworkRotation.choose("eviction", primary, alternate, true,
                now += Recommendations.WINDOW_MS);
        assertEquals(alternate, selected);
        alternate.delete();
        assertEquals(primary, ArtworkRotation.choose("eviction", primary, alternate, true, now));
    }
}

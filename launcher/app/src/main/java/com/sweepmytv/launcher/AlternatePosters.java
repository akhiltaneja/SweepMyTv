package com.sweepmytv.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.SystemClock;
import android.util.LruCache;
import java.io.File;
import java.io.IOException;
import java.util.HashSet;
import java.util.Set;

/** Shared by the background catalogue refresh and the visible-card queue. Worker threads only. */
final class AlternatePosters {
    private static final Set<File> active = new HashSet<>();
    private static final LruCache<File, Long> retryAfter = new LruCache<>(256);
    private static final long MAX_BYTES = 2L << 20;

    static boolean candidate(Trending.Pick pick) {
        return pick != null && pick.sweep && pick.catalogPoster != null && pick.alternatePoster != null
                && pick.posterPath != null && pick.alternatePosterPath != null;
    }

    static boolean warm(Context context, Trending.Pick pick, ImdbPosters.Download download) {
        if (!candidate(pick) || !"sweep".equals(Keys.catalogEngine(context))) return false;
        String url = ManagedCatalog.alternate(pick.alternatePosterPath, pick.posterPath);
        File target = pick.alternatePoster;
        if (url == null || !target.getName().equals(ArtworkAssets.hash(url) + ".jpg")
                || target.equals(pick.catalogPoster)) return false;
        synchronized (active) {
            Long retry = retryAfter.get(target);
            if (retry != null && SystemClock.elapsedRealtime() < retry) return false;
            if (!active.add(target)) return false;
        }
        File temp = null;
        try {
            if (CatalogStorage.usable(target, true) || !CatalogStorage.room(context)
                    || !CatalogStorage.usable(pick.catalogPoster, true)) return false;
            retryAfter.put(target, SystemClock.elapsedRealtime() + ArtworkAssets.RETRY);
            File dir = target.getParentFile();
            if (dir == null || !dir.isDirectory() && !dir.mkdirs() && !dir.isDirectory()) return false;
            temp = File.createTempFile("alternate-", ".part", dir);
            download.write(url, temp, MAX_BYTES);
            if (!CatalogStorage.usable(temp, true) || !distinct(pick.catalogPoster, temp)
                    || Thread.currentThread().isInterrupted() || !temp.renameTo(target)) return false;
            retryAfter.remove(target);
            return true;
        } catch (IOException unavailable) {
            return false;
        } finally {
            if (temp != null) temp.delete();
            synchronized (active) { active.remove(target); }
        }
    }

    // Different TMDB filenames can still contain the same design at different resolutions.
    // Compare a small, normalized RGB grid, never decode a full-size poster here.
    static boolean distinct(File first, File second) {
        Bitmap a = sample(first), b = sample(second);
        try {
            if (a == null || b == null) return false;
            int difference = 0;
            for (int y = 1; y < 48; y += 2) for (int x = 1; x < 32; x += 2) {
                int p = a.getPixel(x * a.getWidth() / 32, y * a.getHeight() / 48);
                int q = b.getPixel(x * b.getWidth() / 32, y * b.getHeight() / 48);
                for (int shift = 0; shift <= 16; shift += 8)
                    difference += Math.abs(((p >> shift) & 255) - ((q >> shift) & 255));
            }
            return difference >= 12 * 16 * 24 * 3;
        } finally {
            if (a != null) a.recycle();
            if (b != null) b.recycle();
        }
    }

    private static Bitmap sample(File file) {
        int[] size = ArtworkAssets.size(file);
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = 1;
        while (Math.max(size[0], size[1]) / options.inSampleSize > 96) options.inSampleSize *= 2;
        return BitmapFactory.decodeFile(file.getPath(), options);
    }

    private AlternatePosters() {}
}

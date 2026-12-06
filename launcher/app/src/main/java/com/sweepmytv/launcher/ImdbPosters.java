package com.sweepmytv.launcher;

import android.content.Context;
import android.os.SystemClock;
import android.util.LruCache;
import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.Comparator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Full-size chart art is fetched only for a visible card or its open details panel. */
final class ImdbPosters {
    private static final Pattern TMDB = Pattern.compile("https://image[.]tmdb[.]org/t/p/(?:w[0-9]+|original)/([A-Za-z0-9_-]+[.]jpg)");
    private static final long BUDGET = 12L << 20, MAX_IMAGE = 2L << 20;
    private static final LruCache<String,Long> failures = new LruCache<>(128);

    static String source(Trending.Pick pick) {
        if (!ImdbTopRated.isRow(pick.tab) || pick.posterPath == null) return null;
        Matcher match = TMDB.matcher(pick.posterPath);
        return match.matches() ? "https://image.tmdb.org/t/p/w780/" + match.group(1) : null;
    }

    interface Download { void write(String url, File target, long limit) throws IOException; }

    static synchronized File resolve(Context context, String url, File preview, int displayWidth, Download download) {
        int current = ArtworkAssets.portrait(preview) ? ArtworkAssets.size(preview)[0] : 0;
        if (current > 0 && current >= Math.min(displayWidth, 780)) return preview;
        String name = ArtworkAssets.hash(url) + ".jpg";
        File shared = new File(context.getExternalFilesDir(null), "trending/sweep/" + name);
        if (better(shared, current)) return shared;
        File dir = new File(context.getCacheDir(), "imdb-posters");
        File poster = new File(dir, name);
        if (better(poster, current)) {
            poster.setLastModified(System.currentTimeMillis());
            return poster;
        }
        long now = SystemClock.elapsedRealtime();
        Long retry = failures.get(url);
        if (retry != null && now < retry) return null;
        failures.put(url, now + 30L*60*1000);
        if ((!dir.isDirectory() && !dir.mkdirs()) || dir.getUsableSpace() < (32L << 20) + MAX_IMAGE) return null;
        File[] existing = dir.listFiles();
        if (existing == null) return null;
        Arrays.sort(existing, Comparator.comparingLong(File::lastModified).reversed());
        long used = 0;
        int kept = 0;
        for (File file : existing) {
            if (!file.isFile()) continue;
            if (file.getName().endsWith(".part") || kept >= 31 || used + file.length() > BUDGET - MAX_IMAGE) {
                if (!file.delete()) return null;
            } else {
                used += file.length();
                kept++;
            }
        }
        try {
            download.write(url, poster, MAX_IMAGE);
            if (better(poster, current)) {
                failures.remove(url);
                return poster;
            }
            poster.delete();
        } catch (IOException unavailable) {
            // The already displayed preview remains available during retries or offline use.
        }
        return null;
    }

    private static boolean better(File file, int width) {
        return ArtworkAssets.portrait(file) && ArtworkAssets.size(file)[0] > width;
    }

    private ImdbPosters() {}
}

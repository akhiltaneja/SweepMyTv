package com.sweepmytv.launcher;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.media.tv.TvContract;
import android.util.Log;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * App channels: the rows apps publish to Android TV ("Top Picks For You" from JioHotstar, "Netflix", "Recommended
 * for you" from YouTube…). You choose which show and their order
 * (Sweep TV settings → App sections); that is kept in the "channels" preferences. Until you do, the rows
 * each app asked Android TV to show on the home screen are shown. Artwork is cached in files/channels/.
 * Reading programs and downloading artwork is blocking: call off the main thread.
 */
final class Channels {
    private static final String TAG = "GlassChannels";
    private static final String PRIME_VIDEO = "com.amazon.amazonvideo.livingroom";
    private static final int MAX_ITEMS = 15, ART_W = 440;  // cards are 400 px on screen (424 focused)
    /**
     * The first rows Sweep TV ever had (its author's, from Projectivy): kept for TVs that installed Sweep TV before the
     * general default, so their rows don't change under them. New installs start from the browsable rows instead.
     */
    private static final String[] FIRST_SHOWN = {"in.startv.hotstar|Top Picks For You",
            "com.google.android.youtube.tv|Recommended for you"};

    static final class Channel {
        String key, pkg, name, title;
        long id = -1;
        int count;
        boolean shown;
        final List<Trending.Pick> items = new ArrayList<>();
    }

    private Channels() { }

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("channels", Context.MODE_PRIVATE); }

    /** Every channel that has something in it, in your order, each marked shown or not. Without items. */
    static List<Channel> list(Context c) {
        PackageManager pm = c.getPackageManager();
        Map<String, Channel> found = new LinkedHashMap<>();
        String[] cols = {TvContract.Channels._ID, TvContract.Channels.COLUMN_PACKAGE_NAME,
                TvContract.Channels.COLUMN_DISPLAY_NAME, TvContract.Channels.COLUMN_TYPE, TvContract.Channels.COLUMN_BROWSABLE};
        Set<String> browsable = new HashSet<>();  // rows their apps asked Android TV to show on the home screen
        try (Cursor cur = c.getContentResolver().query(TvContract.Channels.CONTENT_URI, cols, null, null, null)) {
            while (cur != null && cur.moveToNext()) {
                if (!TvContract.Channels.TYPE_PREVIEW.equals(cur.getString(3))) continue;
                String pkg = cur.getString(1), name = cur.getString(2);
                if (pkg == null || name == null || pm.getLeanbackLaunchIntentForPackage(pkg) == null) continue;
                // These publisher shelves duplicate content on Home, including on existing installations.
                String title = name.trim();
                if ((PRIME_VIDEO.equals(pkg) && "Prime Video".equalsIgnoreCase(title))
                        || ("com.netflix.ninja".equals(pkg) && "Netflix".equalsIgnoreCase(title))
                        || (AppleResumeCache.PACKAGE.equals(pkg) && "Apple Original Shows and Movies".equalsIgnoreCase(title))) continue;
                long id = cur.getLong(0);
                int count = count(c, id);
                if (count == 0) continue;
                String key = pkg + "|" + name;
                Channel ch = found.get(key);
                if (ch != null) {
                    // Some apps publish the same row twice (Apple TV): keep the fuller one.
                    if (count > ch.count) { ch.id = id; ch.count = count; }
                    continue;
                }
                ch = new Channel();
                ch.key = key;
                ch.pkg = pkg;
                ch.name = name;
                ch.id = id;
                ch.count = count;
                String app = label(pm, pkg);
                ch.title = name.equalsIgnoreCase(app) || app.toLowerCase(Locale.ROOT).contains(name.toLowerCase(Locale.ROOT))
                        ? app : app + " · " + name;
                found.put(key, ch);
                if (cur.getInt(4) == 1) browsable.add(key);
            }
        } catch (Exception e) {
            Log.w(TAG, "Couldn't read channels: " + e);
        }

        SharedPreferences p = prefs(c);
        // Decided once: a TV updating from a Sweep TV older than the general default keeps the first rows.
        String defaults = p.getString("defaults", null);
        if (defaults == null) {
            defaults = updated(c) ? "first" : "browsable";
            p.edit().putString("defaults", defaults).apply();
        }
        boolean first = defaults.equals("first");
        if (!p.contains("shown")) Log.i(TAG, found.size() + " channels, " + browsable.size() + " browsable; starting rows: " + defaults);
        Set<String> start = new HashSet<>();
        if (first) {
            start.addAll(Arrays.asList(FIRST_SHOWN));
        } else {
            start.addAll(browsable);
            if (browsable.isEmpty()) {
                // No app marked a row: each app's first.
                Set<String> apps = new HashSet<>();
                for (Channel ch : found.values()) if (ch.pkg != null && apps.add(ch.pkg)) start.add(ch.key);
            }
        }
        start.removeIf(key -> key.startsWith(Cricket.FANCODE + "|"));
        List<String> order = new ArrayList<>(Arrays.asList(p.getString("order", "").split("\n")));
        Set<String> shown = p.contains("shown") ? new HashSet<>(Arrays.asList(p.getString("shown", "").split("\n"))) : start;
        if (!p.contains("order") && first) order = new ArrayList<>(Arrays.asList(FIRST_SHOWN));
        List<Channel> out = new ArrayList<>();
        for (String k : order) if (found.containsKey(k)) out.add(found.remove(k));
        // Channels you haven't placed yet go after, by name.
        List<Channel> rest = new ArrayList<>(found.values());
        Collections.sort(rest, (a, b) -> a.title.compareToIgnoreCase(b.title));
        out.addAll(rest);
        for (Channel ch : out) ch.shown = shown.contains(ch.key);
        return out;
    }

    /** Whether this install was an update (first installed before the current version), not a fresh install. */
    private static boolean updated(Context c) {
        try {
            android.content.pm.PackageInfo i = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            return i.firstInstallTime != i.lastUpdateTime;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    /** Saves the order and which are shown. */
    static void save(Context c, List<Channel> list) {
        StringBuilder order = new StringBuilder(), shown = new StringBuilder();
        for (Channel ch : list) {
            order.append(ch.key).append('\n');
            if (ch.shown) shown.append(ch.key).append('\n');
        }
        prefs(c).edit().putString("order", order.toString()).putString("shown", shown.toString()).apply();
    }

    /** The shown channels with their items and artwork, reported a row at a time. Blocking. */
    static List<Channel> loadShown(Context c, java.util.function.Consumer<List<Channel>> onRowReady) {
        File dir = new File(c.getExternalFilesDir(null), "channels");
        Set<String> keep = new HashSet<>();
        List<Channel> out = new ArrayList<>();
        for (Channel ch : list(c)) {
            if (Thread.currentThread().isInterrupted()) return out;
            if (!ch.shown) continue;
            readItems(c, ch, dir, keep);
            if (!ch.items.isEmpty()) {
                out.add(ch);
                onRowReady.accept(new ArrayList<>(out));
            }
        }
        File[] files = dir.listFiles();
        if (files != null) for (File f : files) if (!keep.contains(f.getName())) f.delete();
        Log.i(TAG, out.size() + " rows shown");
        return out;
    }

    private static int count(Context c, long id) {
        try (Cursor cur = c.getContentResolver().query(TvContract.buildPreviewProgramsUriForChannel(id),
                new String[]{TvContract.PreviewPrograms._ID}, null, null, null)) {
            return cur == null ? 0 : cur.getCount();
        } catch (Exception e) {
            return 0;
        }
    }

    private static void readItems(Context c, Channel ch, File dir, Set<String> keep) {
        String[] cols = {TvContract.PreviewPrograms.COLUMN_TITLE, TvContract.PreviewPrograms.COLUMN_SHORT_DESCRIPTION,
                TvContract.PreviewPrograms.COLUMN_POSTER_ART_URI, TvContract.PreviewPrograms.COLUMN_THUMBNAIL_URI,
                TvContract.PreviewPrograms.COLUMN_INTENT_URI, TvContract.PreviewPrograms.COLUMN_BROWSABLE,
                TvContract.PreviewPrograms.COLUMN_SEASON_DISPLAY_NUMBER, TvContract.PreviewPrograms.COLUMN_EPISODE_DISPLAY_NUMBER,
                TvContract.PreviewPrograms.COLUMN_EPISODE_TITLE, TvContract.PreviewPrograms.COLUMN_WEIGHT,
                ENGAGED, TvContract.PreviewPrograms.COLUMN_TYPE, TvContract.PreviewPrograms.COLUMN_RELEASE_DATE};
        // Android declares the last-watched column for Watch Next only, but its table for channel cards has it too;
        // read it by name in case a TV's doesn't.
        try (Cursor cur = c.getContentResolver().query(TvContract.buildPreviewProgramsUriForChannel(ch.id), null, null, null, null)) {
            if (cur == null) return;
            int[] col = new int[cols.length];
            for (int i = 0; i < cols.length; i++) col[i] = cur.getColumnIndex(cols[i]);
            // What you watched last first, where the app says when (Nuvio does); then the app's own weight;
            // then the order the app added them (a stable sort keeps it). An idea from Plume (MIT).
            List<Integer> rows = new ArrayList<>();
            List<long[]> keys = new ArrayList<>();
            while (cur.moveToNext()) {
                if (col[5] >= 0 && !cur.isNull(col[5]) && cur.getInt(col[5]) == 0) continue;
                rows.add(cur.getPosition());
                keys.add(new long[]{num(cur, col[10]), num(cur, col[9])});
            }
            List<Integer> order = new ArrayList<>();
            for (int i = 0; i < rows.size(); i++) order.add(i);
            order.sort((a, b) -> {
                long[] x = keys.get(a), y = keys.get(b);
                return x[0] != y[0] ? Long.compare(y[0], x[0]) : Long.compare(y[1], x[1]);
            });
            for (int i : order) {
                if (ch.items.size() >= MAX_ITEMS) break;
                cur.moveToPosition(rows.get(i));
                Trending.Pick p = new Trending.Pick();
                p.kind = "channel";
                p.tab = ch.key;
                p.pkg = ch.pkg;
                p.title = str(cur, col[0]);
                String season = str(cur, col[6]), episode = str(cur, col[7]), epTitle = str(cur, col[8]), desc = str(cur, col[1]);
                StringBuilder m = new StringBuilder();
                if (!season.isEmpty()) m.append("Season ").append(season);
                if (!episode.isEmpty()) m.append(m.length() > 0 ? " · " : "").append("Episode ").append(episode);
                if (!epTitle.isEmpty() && !epTitle.equals(p.title)) m.append(m.length() > 0 ? " · " : "").append(epTitle);
                p.meta = m.length() > 0 ? m.toString() : desc;
                p.mediaKind = WatchNext.mediaKind(col[11] < 0 || cur.isNull(col[11]) ? -1 : cur.getInt(col[11]));
                p.releaseDate = str(cur, col[12]);
                p.intentUri = str(cur, col[4]).isEmpty() ? null : str(cur, col[4]);
                String art = !str(cur, col[3]).isEmpty() ? str(cur, col[3]) : str(cur, col[2]);
                p.id = (ch.key + "\n" + p.title + "\n" + art).hashCode();
                if (TitleArtwork.prefersCatalog(ch.pkg)) {
                    TitleArtwork.apply(c, p, null, null, false);
                } else {
                    p.image = art.isEmpty() ? null : WatchNext.cached(c, dir, art, ART_W);
                    if (p.image != null) keep.add(p.image.getName());
                }
                ch.items.add(p);
            }
        } catch (Exception e) {
            Log.w(TAG, "Couldn't read " + ch.key + ": " + e);
        }
    }

    private static final String ENGAGED = "last_engagement_time_utc_millis";

    private static long num(Cursor c, int i) { return i < 0 || c.isNull(i) ? 0 : c.getLong(i); }

    private static String str(Cursor c, int i) {
        String s = i < 0 || c.isNull(i) ? null : c.getString(i);
        return s == null || s.equals("null") ? "" : s.trim();
    }

    static String label(PackageManager pm, String pkg) {
        try {
            return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString().trim();
        } catch (Exception e) {
            return pkg;
        }
    }
}

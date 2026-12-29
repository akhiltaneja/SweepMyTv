package com.sweepmytv.launcher;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.File;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Profile choices survive cache eviction. Never change a shared catalogue entry or playback history. */
final class TitlePreferences {
    private static final String HIDDEN = "hidden.";
    private static final String POSTER = "alternate.";
    private final SharedPreferences prefs;
    final Map<String, String> hidden;
    final String profile;

    TitlePreferences(Context context) {
        profile = Profiles.active(context);
        prefs = context.getSharedPreferences("titles-" + profile, Context.MODE_PRIVATE);
        Map<String, String> titles = new HashMap<>();
        prefs.getAll().forEach((key, value) -> {
            if (key.startsWith(HIDDEN) && value instanceof String label)
                titles.put(key.substring(HIDDEN.length()), label);
        });
        hidden = Collections.unmodifiableMap(titles);
    }

    static String id(Trending.Pick pick) {
        if (pick.title == null || pick.title.trim().isEmpty()) return null;
        if ("channel".equals(pick.kind)) {
            // Android channel IDs here are derived from artwork, which can change.
            return "channel:" + pick.pkg + ":" + pick.title.trim();
        }
        if (!"movie".equals(pick.kind) && !"tv".equals(pick.kind)) return null;
        if (!pick.externalId.isEmpty()) return pick.kind + ":external:" + pick.externalId;
        return pick.id == 0 ? null : pick.kind + ":tmdb:" + pick.id;
    }

    static boolean excluded(Set<String> hidden, Trending.Pick pick) {
        if (hidden.isEmpty()) return false;
        String key = id(pick);
        return key != null && hidden.contains(key);
    }

    void hide(Trending.Pick pick) {
        String key = id(pick);
        if (key != null) prefs.edit().putString(HIDDEN + key, pick.title).apply();
    }

    void restore(String key) {
        prefs.edit().remove(HIDDEN + key).apply();
    }

    // Provider, chart and Explore rows can bypass catalogue ranking. Copy only affected rows.
    static void filterRows(List<Channels.Channel> rows, Set<String> hidden) {
        if (hidden.isEmpty()) return;
        for (int i = rows.size() - 1; i >= 0; i--) {
            Channels.Channel row = rows.get(i);
            if (row.items.stream().noneMatch(p -> excluded(hidden, p))) continue;
            Channels.Channel copy = new Channels.Channel();
            copy.key = row.key;
            copy.id = row.id;
            copy.title = row.title;
            copy.name = row.name;
            copy.pkg = row.pkg;
            copy.shown = row.shown;
            for (Trending.Pick p : row.items) if (!excluded(hidden, p)) copy.items.add(p);
            copy.count = copy.items.size();
            if (copy.items.isEmpty()) rows.remove(i);
            else rows.set(i, copy);
        }
    }

    File poster(Trending.Pick pick) {
        return poster(pick, System.currentTimeMillis());
    }

    File poster(Trending.Pick pick, long now) {
        if (pick.alternatePoster != null) {
            String key = id(pick);
            if (key != null && prefs.contains(POSTER + key)) {
                File choice = prefs.getBoolean(POSTER + key, false) ? pick.alternatePoster : pick.catalogPoster;
                if (ArtworkAssets.portrait(choice)) return choice;
            }
            if (pick.sweep) {
                File daily = ArtworkRotation.portrait(pick.catalogPoster, pick.alternatePoster, now);
                if (ArtworkAssets.portrait(daily)) return daily;
            }
        }
        File current = ArtworkAssets.titlePoster(pick);
        if (current != null) return current;
        if (ArtworkAssets.portrait(pick.catalogPoster)) return pick.catalogPoster;
        return ArtworkAssets.portrait(pick.alternatePoster) ? pick.alternatePoster : null;
    }

    boolean canChange(Trending.Pick pick) {
        return id(pick) != null && pick.alternatePoster != null && !pick.alternatePoster.equals(pick.catalogPoster)
                && ArtworkAssets.portrait(pick.alternatePoster) && ArtworkAssets.portrait(pick.catalogPoster);
    }

    boolean changePoster(Trending.Pick pick) {
        if (!canChange(pick)) return false;
        boolean useAlternate = !pick.alternatePoster.equals(poster(pick));
        prefs.edit().putBoolean(POSTER + id(pick), useAlternate).apply();
        return true;
    }
}

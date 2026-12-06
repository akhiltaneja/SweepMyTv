package com.sweepmytv.launcher;

import android.content.Context;
import org.json.JSONObject;

import java.io.File;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.LinkedHashSet;
import org.json.JSONArray;

/** Resolves original title languages missing from Android TV's published cards. */
final class TitleLanguages {
    private final Map<String, List<Trending.Pick>> byTitle = new HashMap<>();

    TitleLanguages(List<Trending.Pick> catalog) {
        for (Trending.Pick title : catalog) {
            byTitle.computeIfAbsent(titleKey(title), unused -> new ArrayList<>()).add(title);
        }
    }

    String originalLanguage(Trending.Pick pick) {
        if (!pick.lang.isEmpty()) return pick.lang;
        Trending.Pick matched = catalogTitle(pick);
        return matched == null ? "" : matched.lang;
    }

    Trending.Pick catalogTitle(Trending.Pick pick) {
        if (TitleArtwork.verifiedSeries(pick, pick.image) != 0) return null;
        return catalogMatch(pick, byTitle.getOrDefault(titleKey(pick), List.of()));
    }

    Set<String> contentLanguages(Trending.Pick pick) {
        Set<String> codes = new LinkedHashSet<>(pick.languages);
        String primary = originalLanguage(pick);
        if (validLanguage(primary)) codes.add(primary);
        if (TitleArtwork.verifiedSeries(pick, pick.image) == 0) {
            Trending.Pick matched = catalogMatch(pick, byTitle.getOrDefault(titleKey(pick), List.of()));
            if (matched != null) codes.addAll(matched.languages);
        }
        return codes;
    }

    void resolveCached(Context context, List<Trending.Pick> picks) {
        for (Trending.Pick pick : picks) {
            if (ContinueOptions.isYouTube(pick.pkg)) continue;
            if (pick.lang.isEmpty()) pick.lang = originalLanguage(pick);
            if (pick.languages.isEmpty() && TitleArtwork.verifiedSeries(pick, pick.image) == 0) {
                Trending.Pick matched = catalogMatch(pick, byTitle.getOrDefault(titleKey(pick), List.of()));
                if (matched != null) pick.languages = matched.languages;
            }
            apply(pick, ArtworkAssets.read(cache(context, pick)));
        }
    }

    static void resolveMissing(Context context, List<Trending.Pick> picks, TitleArtwork.MetadataLookup lookup) {
        if (lookup == null) return;
        long now = System.currentTimeMillis();
        for (Trending.Pick pick : picks) {
            if (Thread.currentThread().isInterrupted()) return;
            if (!pick.languages.isEmpty() || ContinueOptions.isYouTube(pick.pkg) || !ContinueOptions.include(context, pick.pkg)) continue;
            File cache = cache(context, pick);
            JSONObject saved = ArtworkAssets.read(cache);
            apply(pick, saved);
            if (!pick.languages.isEmpty() || now - saved.optLong("attempt") < ArtworkAssets.RETRY) continue;
            try {
                JSONObject metadata = lookupMetadata(pick, lookup);
                apply(pick, metadata);
                ArtworkAssets.write(cache, metadata.put("attempt", now));
            } catch (Exception unavailable) {
                // An unavailable service should not delay every entry in this refresh.
                return;
            }
        }
    }

    private static void apply(Trending.Pick pick, JSONObject row) {
        String primary = language(row);
        if (!primary.isEmpty()) pick.lang = primary;
        Set<String> codes = ContentLanguages.read(row.optJSONArray("languages"));
        if (!codes.isEmpty()) pick.languages = codes;
    }

    static String lookupLanguage(Trending.Pick pick, TitleArtwork.MetadataLookup lookup) throws Exception {
        return language(lookupMetadata(pick, lookup));
    }

    static JSONObject lookupMetadata(Trending.Pick pick, TitleArtwork.MetadataLookup lookup) throws Exception {
        String query = TitleArtwork.queryTitle(pick.title);
        if (query.isEmpty()) return new JSONObject();
        int verifiedSeries = TitleArtwork.verifiedSeries(pick, pick.image);
        JSONObject matched;
        boolean series;
        if (verifiedSeries > 0) {
            matched = lookup.get("/tv/" + verifiedSeries);
            if (matched.optInt("id") != verifiedSeries) return new JSONObject();
            series = true;
        } else {
            JSONObject results = lookup.get("/search/multi?include_adult=false&query=" + URLEncoder.encode(query, "UTF-8"));
            matched = TitleArtwork.match(results.optJSONArray("results"), pick.title,
                    matchContext(pick), pick.mediaKind, pick.releaseDate, lookup);
            if (matched == null) return new JSONObject();
            series = "tv".equals(matched.optString("media_type"));
            if (series && matched.optInt("id") > 0) {
                JSONObject detail = lookup.get("/tv/" + matched.optInt("id"));
                if (detail.optInt("id") == matched.optInt("id")) matched = detail;
            }
        }
        JSONObject metadata = new JSONObject().put("original_language", language(matched));
        // TV production languages describe multilingual originals. Dubbed audio is not used.
        Set<String> codes = new LinkedHashSet<>(ContentLanguages.read(series ? matched.optJSONArray("languages") : null));
        String primary = language(matched);
        if (!primary.isEmpty() && (!series || !codes.isEmpty())) codes.add(primary);
        return metadata.put("languages", new JSONArray(codes));
    }

    private static Trending.Pick catalogMatch(Trending.Pick pick, List<Trending.Pick> candidates) {
        Trending.Pick matched = null;
        String kind = pick.mediaKind.isEmpty() && ContinueOptions.episode(pick) != null ? "tv" : pick.mediaKind;
        for (Trending.Pick title : candidates) {
            if (!kind.isEmpty() && !kind.equals(title.kind)) continue;
            if ("movie".equals(kind) && pick.releaseDate.matches("[0-9]{4}.*")
                    && !pick.releaseDate.substring(0, 4).equals(title.year)) continue;
            if (matched != null && (!matched.catalogIdentity().equals(title.catalogIdentity())
                    || !matched.lang.equals(title.lang) || !matched.languages.equals(title.languages))) return null;
            matched = title;
        }
        return matched == null || !validLanguage(matched.lang) ? null : matched;
    }

    private static String matchContext(Trending.Pick pick) {
        ContinueOptions.Episode episode = ContinueOptions.episode(pick);
        return episode == null ? pick.meta : "Season " + episode.season;
    }

    private static String titleKey(Trending.Pick pick) {
        return pick.pkg + "\n" + TitleArtwork.normalize(pick.title);
    }

    private static File cache(Context context, Trending.Pick pick) {
        String identity = titleKey(pick) + "\n" + matchContext(pick) + "\n" + pick.mediaKind + "\n" + pick.releaseDate
                + "\n" + TitleArtwork.verifiedSeries(pick, pick.image);
        return new File(ArtworkAssets.dir(context), "language2_" + ArtworkAssets.hash(identity) + ".json");
    }

    private static String language(JSONObject row) {
        String value = row.optString("original_language");
        return validLanguage(value) ? value : "";
    }

    private static boolean validLanguage(String value) {
        return value.matches("[a-z]{2}") && !"xx".equals(value);
    }
}

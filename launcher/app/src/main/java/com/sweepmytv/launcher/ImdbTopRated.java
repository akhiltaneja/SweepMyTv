package com.sweepmytv.launcher;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Regional library offers already verified against IMDb's ordered movie chart by the publisher. */
final class ImdbTopRated {
    static final String KEY = "sweep_imdb_top_250", TITLE = "IMDb Top Rated";
    static final int GOLD = 0xFFE3BC68;
    static final String TV_KEY = "sweep_imdb_top_tv", TV_TITLE = "IMDb Top TV Shows";

    static boolean isRow(String key) {
        return KEY.equals(key) || TV_KEY.equals(key);
    }
    private record Offer(Trending.Pick movie, int rank, JSONObject portrait, boolean indiaChart) {}
    private List<Offer> movies, shows;
    private long crc;

    Channels.Channel row(Context context, String region, Set<String> apps, Set<String> languages, int minimumImdb) {
        return row(context, region, apps, languages, minimumImdb, false);
    }

    Channels.Channel tvRow(Context context, String region, Set<String> apps, Set<String> languages, int minimumImdb) {
        return row(context, region, apps, languages, minimumImdb, true);
    }

    private Channels.Channel row(Context context, String region, Set<String> apps, Set<String> languages,
                                 int minimumImdb, boolean television) {
        Channels.Channel shelf = new Channels.Channel();
        shelf.key = television ? TV_KEY : KEY;
        shelf.title = shelf.name = television ? TV_TITLE : TITLE;
        if (!"IN".equals(region) || apps.isEmpty()) return shelf;
        try (ZipFile zip = new ZipFile(RegionalPortraits.localPack(context))) {
            ZipEntry entry = zip.getEntry("imdb-top.json");
            // The bundled verified offers also work with regional packs from older publishers.
            long revision = entry == null ? -1 : entry.getCrc();
            File shared = new File(context.getExternalFilesDir(null), "trending/sweep");
            if (movies == null || crc != revision) {
                JSONObject feed;
                if (entry != null) {
                    try (InputStream in = zip.getInputStream(entry)) { feed = read(in); }
                } else {
                    try (InputStream in = context.getAssets().open("sweep-starter/imdb-top.json")) {
                        feed = read(in);
                    }
                }
                JSONArray hindi = feed.optJSONArray("hindi_titles");
                JSONArray tv = feed.optJSONArray("tv_titles");
                if (hindi == null || tv == null) {
                    try (InputStream in = context.getAssets().open("sweep-starter/imdb-top.json")) {
                        JSONObject starter = read(in);
                        if (hindi == null) hindi = starter.optJSONArray("hindi_titles");
                        if (tv == null) tv = starter.optJSONArray("tv_titles");
                    }
                }
                List<Offer> parsed = parse(feed.getJSONArray("titles"), shared, "movie", false);
                parsed.addAll(parse(hindi, shared, "movie", true));
                shows = parse(tv, shared, "tv", false);
                movies = parsed;
                crc = revision;
            }
            Set<String> seen = new HashSet<>();
            File art = new File(context.getExternalFilesDir(null), "recent/regional-portraits");
            for (Offer offer : television ? shows : movies) {
                if (offer.indiaChart && !languages.contains("hi")) break;
                Trending.Pick movie = offer.movie;
                if (!apps.contains(movie.pkg) || !ContentLanguages.allows(languages, movie)
                        || !Recommendations.meetsImdbMinimum(movie, minimumImdb)
                        || !seen.add(movie.externalId)) continue;
                String chart = offer.indiaChart ? " on IMDb India" : " on IMDb";
                Trending.Pick card = Recommendations.copy(movie, "#" + offer.rank + chart, shelf.key);
                if (!ArtworkAssets.portrait(card.poster)) {
                    JSONObject portrait = offer.portrait;
                    if ((portrait == null || zip.getEntry(portrait.optString("sha256") + ".jpg") == null)
                            && zip.getEntry("index.json") != null) {
                        portrait = RegionalPortraits.chartPortrait(zip, movie);
                    }
                    if (portrait != null) {
                        art.mkdirs();
                        card.poster = RegionalPortraits.unpack(zip, art, portrait, true);
                    }
                }
                card.image = card.poster;
                shelf.items.add(card);
            }
        } catch (Exception unavailable) {
            android.util.Log.d("SweepImdbChart", "Regional IMDb chart unavailable");
        }
        shelf.count = shelf.items.size();
        return shelf;
    }

    private static JSONObject read(InputStream input) throws Exception {
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        for (int count; (count=input.read(buffer))!=-1;) {
            if (data.size()+count>4*1024*1024) throw new java.io.IOException("Movie chart exceeds size limit");
            data.write(buffer,0,count);
        }
        JSONObject feed = new JSONObject(data.toString("UTF-8"));
        if (feed.getInt("version") != 1 || !"IN".equals(feed.getString("region")))
            throw new java.io.IOException("Invalid regional IMDb chart");
        return feed;
    }

    private static List<Offer> parse(JSONArray rows, File cache, String kind, boolean indiaChart) throws Exception {
        if (rows == null) return new ArrayList<>();
        if (rows.length() > 1500) throw new java.io.IOException("Invalid regional IMDb chart size");
        ArrayList<Offer> result = new ArrayList<>();
        for (int i=0;i<rows.length();i++) {
            JSONObject item=rows.getJSONObject(i);
            int rank=item.getInt("rank");
            if (rank<1 || rank>250 || !kind.equals(item.optString("kind"))
                    || !item.optString("id").matches("tt[0-9]{7,12}")) continue;
            JSONObject one = new JSONObject().put("version",1).put("region","IN").put("titles",new JSONArray().put(item));
            List<Trending.Pick> parsed = ManagedCatalog.parse(one,"IN",cache,pkg -> true);
            if (parsed.isEmpty()) continue;
            Trending.Pick movie=parsed.get(0);
            if (movie.intentUri==null || movie.overview.trim().isEmpty() || movie.lang.isEmpty() || movie.poster==null) continue;
            if (indiaChart && !"hi".equals(movie.lang)) continue;
            movie.sweep=true;
            result.add(new Offer(movie,rank,item.optJSONObject("portrait"),indiaChart));
        }
        result.sort(java.util.Comparator.comparingInt(Offer::rank));
        return result;
    }
}

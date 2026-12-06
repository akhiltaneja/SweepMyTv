package com.sweepmytv.launcher;

import static org.junit.Assert.*;
import android.content.Context;
import java.util.HashSet;
import java.util.Set;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=29)
public class ImdbTopRatedTest {
    @Test public void duplicateOffersRespectViewerAppsAndEmptyUpdateClearsRow() throws Exception {
        Context context = RuntimeEnvironment.getApplication();
        ImdbTopRated chart = new ImdbTopRated();
        org.json.JSONObject movie = new org.json.JSONObject().put("id","tt0111161").put("kind","movie")
                .put("rank",1).put("title","A Film").put("summary","A synopsis").put("language","en").put("rating",8.4)
                .put("poster","https://image.tmdb.org/t/p/w500/a.jpg").put("provider","netflix")
                .put("link","https://www.netflix.com/title/12345678");
        org.json.JSONObject other = new org.json.JSONObject(movie.toString()).put("provider","prime")
                .put("link","https://www.primevideo.com/detail/B012345678");
        org.json.JSONObject feed = new org.json.JSONObject().put("version",1).put("region","IN")
                .put("titles",new org.json.JSONArray().put(movie).put(other));
        writeChart(context, feed);
        assertEquals(1, chart.row(context,"IN",Set.of("com.netflix.ninja",Cricket.PRIME),Set.of(),6).items.size());
        assertEquals(Cricket.PRIME, chart.row(context,"IN",Set.of(Cricket.PRIME),Set.of(),8).items.get(0).pkg);
        assertTrue(chart.row(context,"IN",Set.of(Cricket.PRIME),Set.of(),9).items.isEmpty());
        writeChart(context, feed.put("titles",new org.json.JSONArray()));
        assertTrue(chart.row(context,"IN",Set.of(Cricket.PRIME),Set.of(),6).items.isEmpty());
    }

    @Test public void televisionShelfUsesItsOwnChartAndHindiFilter() {
        Context context = RuntimeEnvironment.getApplication();
        ImdbTopRated chart = new ImdbTopRated();
        Set<String> apps = Set.of("com.netflix.ninja", Cricket.HOTSTAR, Cricket.PRIME, Cricket.SONYLIV);
        Channels.Channel row = chart.tvRow(context, "IN", apps, Set.of("hi"), 6);
        assertEquals(ImdbTopRated.TV_KEY, row.key);
        assertEquals(4, row.items.size());
        assertEquals("tt12392504", row.items.get(0).externalId);
        for (Trending.Pick pick : row.items) {
            assertEquals("tv", pick.kind);
            assertEquals(ImdbTopRated.TV_KEY, pick.tab);
            assertTrue(ContentLanguages.allows(Set.of("hi"), pick));
            assertTrue(ArtworkAssets.portrait(pick.poster));
            assertNotNull(pick.intentUri);
        }
        assertTrue(chart.tvRow(context, "IN", Set.of("com.netflix.ninja"), Set.of("hi"), 6).items.isEmpty());
    }

    private static void writeChart(Context context, org.json.JSONObject feed) throws Exception {
        java.io.File pack = new java.io.File(context.getFilesDir(),"regional-covers-v1-IN.zip");
        try (java.util.zip.ZipOutputStream zip = new java.util.zip.ZipOutputStream(new java.io.FileOutputStream(pack))) {
            zip.putNextEntry(new java.util.zip.ZipEntry("imdb-top.json"));
            zip.write(feed.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
    }
    @Test public void hindiShelfIncludesAllEligibleIndianChartOriginals() {
        Context context = RuntimeEnvironment.getApplication();
        ImdbTopRated chart = new ImdbTopRated();
        Set<String> apps=Set.of("com.netflix.ninja", Cricket.HOTSTAR, Cricket.PRIME, Cricket.SONYLIV);
        Channels.Channel row = chart.row(context,"IN",apps,Set.of("hi"),6);
        assertEquals(19, row.items.size());
        Set<String> ids = new HashSet<>();
        int lastIndia = 0;
        assertEquals("12th Fail", row.items.get(0).title);
        assertEquals("Dangal", row.items.get(1).title);
        for(Trending.Pick pick:row.items) {
            assertTrue(apps.contains(pick.pkg));
            assertTrue(ContentLanguages.allows(Set.of("hi"),pick));
            assertTrue(ids.add(pick.externalId));
            assertTrue(ArtworkAssets.portrait(pick.poster));
            int rank=Integer.parseInt(pick.meta.substring(1,pick.meta.indexOf(' ')));
            if (pick.meta.contains("IMDb India")) {
                assertTrue(rank > lastIndia);
                lastIndia = rank;
            }
            assertNotNull(pick.intentUri);
        }
        assertTrue(lastIndia > 0);
        Channels.Channel english = chart.row(context, "IN", apps, Set.of("en"), 6);
        assertFalse(english.items.isEmpty());
        for (Trending.Pick pick : english.items) assertFalse(pick.meta.contains("IMDb India"));
        assertTrue(chart.row(context,"US",apps,Set.of(),6).items.isEmpty());
        assertTrue(chart.row(context,"IN",Set.of(Cricket.HOTSTAR),Set.of("zz"),6).items.isEmpty());
    }
}

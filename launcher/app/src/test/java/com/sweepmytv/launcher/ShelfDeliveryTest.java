package com.sweepmytv.launcher;

import static org.junit.Assert.*;
import java.io.File;
import java.time.*;
import java.util.*;
import org.json.*;
import org.junit.*;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=29)
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
public class ShelfDeliveryTest {
    @Rule public TemporaryFolder temp=new TemporaryFolder();
    static final long NOW=Instant.parse("2026-12-11T08:00:00Z").toEpochMilli();
    private Trending.Pick pick(int id) throws Exception {
        Trending.Pick p=RecommendationsTest.pick(id,RecommendationsTest.PROVIDERS[1],temp.newFile());
        p.sweep=true;p.externalId="tt12345"+id;p.lang="hi";
        p.tab=Recommendations.appKey(p.pkg);p.releaseDate="2024-08-10";
        return p;
    }
    @Test public void watchedPinsAreExcludedAndRemakesSurvive() throws Exception {
        Trending.Pick p=pick(1),remake=pick(2);
        remake.title=p.title;p.editorialRank=1;p.at=NOW-50;
        var row=Recommendations.build(List.of(p,remake),List.of(p),NOW);
        assertEquals(1,row.items.size());assertEquals(remake.externalId,row.items.get(0).externalId);
    }
    @Test public void recentSeasonAndOriginalAreDifferentEvents() throws Exception {
        var p=pick(2);p.eventDate=ManagedCatalog.latestEvent(new JSONObject()
            .put("season_start","2026-12-03").put("india_start","2099-01-01"),LocalDate.of(2026,12,11));
        assertEquals("2026-12-03",p.eventDate);
        assertEquals("2024-08-10",p.releaseDate);
        assertEquals(1,Recommendations.discovery(List.of(p),NOW,true).released().size());
    }
    @Test public void sparseHindiPoolGetsDistinctSuggestionsOutsideNewAndTrending() throws Exception {
        var pool=List.of(pick(1),pick(2),pick(3),pick(4));
        var d=Recommendations.discovery(pool,NOW,true);
        assertTrue(d.trending().isEmpty());assertTrue(d.released().isEmpty());
        var next=Recommendations.watchNext(pool,List.of(pool.get(0)),d,NOW);
        assertEquals(3,next.size());
        for (var p:next) {
            assertEquals("hi",p.lang);assertTrue(p.meta.contains("Watch Next"));
            assertNotEquals(pool.get(0).externalId,p.externalId);
        }
    }
    @Test public void staleSuccessfulHttpResponseDoesNotFinishTheWindow() {
        assertFalse(ManagedCatalog.isFresh("2026-12-09T08:00:00Z",NOW));
        assertTrue(ManagedCatalog.isFresh("2026-12-11T08:00:00Z",NOW));
        assertFalse(ManagedCatalog.isFresh("not-a-date",NOW));
    }
    @Test public void mismatchedSupplementIsRejected() throws Exception {
        try {
            ManagedCatalog.parseExtra("{}".getBytes(),"bad",temp.getRoot());
            fail("Mismatched regional data must not be used");
        } catch(java.io.IOException expected) {
            assertTrue(expected.getMessage().contains("fingerprint"));
        }
    }
    @Test public void diskBudgetProtectsVisibleCards() throws Exception {
        File first=temp.newFile(),second=temp.newFile();
        java.nio.file.Files.write(first.toPath(),new byte[20]);
        java.nio.file.Files.write(second.toPath(),new byte[20]);
        CatalogStorage.trimFiles(new ArrayList<>(List.of(first,second)),Set.of(first),20,0);
        assertTrue(first.exists());assertFalse(second.exists());
        assertFalse(CatalogStorage.decodable(first));
    }
}

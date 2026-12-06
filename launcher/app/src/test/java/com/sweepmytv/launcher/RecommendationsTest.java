package com.sweepmytv.launcher;

import static org.junit.Assert.*;
import org.junit.Test;
import org.junit.Rule;
import org.junit.rules.TemporaryFolder;
import java.io.File;
import java.util.*;

public class RecommendationsTest {
    @Rule public TemporaryFolder folder=new TemporaryFolder();
    static final long NOW=1_800_000_000_000L;
    static final String[] PROVIDERS={"com.apple.atve.androidtv.appletv","com.netflix.ninja","in.startv.hotstar","com.amazon.amazonvideo.livingroom"};
    static Trending.Pick pick(int id,String pkg,File art) {
        Trending.Pick p=new Trending.Pick();p.id=id;p.kind=id%2==0?"tv":"movie";p.title="Title "+id;
        p.pkg=pkg;p.service=pkg;p.tab=Trending.TRENDING;p.image=art;p.meta="Film · Drama · "+pkg;
        p.overview="A catalog synopsis";p.year="2026";p.releaseDate="2026-01-01";p.rating=8.2f;return p;
    }
    @Test public void aggregatesMoviesAndShowsAcrossProvidersWithoutDuplicatesOrYoutube() throws Exception {
        File art=folder.newFile();List<Trending.Pick> catalog=new ArrayList<>();
        for(int i=0;i<28;i++)catalog.add(pick(i,PROVIDERS[i%4],art));
        catalog.add(catalog.get(0));catalog.add(pick(90,"com.google.android.youtube.tv",art));
        Trending.Pick missing=pick(92,PROVIDERS[0],new File(folder.getRoot(),"missing.jpg"));catalog.add(missing);
        Channels.Channel row=Recommendations.build(catalog,Collections.emptyList(),NOW);
        assertEquals(16,row.items.size());Set<String> ids=new HashSet<>(),apps=new HashSet<>(),kinds=new HashSet<>();
        for(Trending.Pick p:row.items){assertTrue(ids.add(p.kind+":"+p.id));apps.add(p.pkg);kinds.add(p.kind);
            assertNotEquals(90,p.id);assertNotEquals(92,p.id);assertEquals("A catalog synopsis",p.overview);assertEquals(8.2f,p.rating,0);assertEquals(-1,p.progress,0);}
        assertEquals(4,apps.size());assertEquals(new HashSet<>(Arrays.asList("movie","tv")),kinds);
        assertEquals(Trending.TRENDING,catalog.get(0).tab);assertEquals("Film · Drama · "+PROVIDERS[0],catalog.get(0).meta);
    }
    @Test public void excludesRecentMatchesAndUsesLocalGenreAffinityWithoutMutatingHistory() throws Exception {
        File art=folder.newFile();List<Trending.Pick> catalog=new ArrayList<>();
        for(int i=0;i<16;i++)catalog.add(pick(i,PROVIDERS[i%4],art));
        Trending.Pick watched=pick(0,PROVIDERS[0],art);watched.title="Title 0 Season 2";watched.at=NOW-1000;watched.progress=.4f;watched.intentUri="app://resume";
        Channels.Channel row=Recommendations.build(catalog,Collections.singletonList(watched),NOW);
        for(Trending.Pick p:row.items){assertNotEquals(0,p.id);assertEquals("Film · Drama", p.meta);}
        assertEquals(.4f,watched.progress,0);assertEquals("app://resume",watched.intentUri);
        watched.at=NOW-91L*24*3600_000;
        assertTrue(java.util.stream.LongStream.range(0, 6).anyMatch(i ->
                Recommendations.build(catalog, List.of(watched), NOW + i * Recommendations.WINDOW_MS)
                        .items.stream().anyMatch(p -> p.id == 0)));
    }
    @Test public void emptyCatalogHasNoInventedRecommendationsAndColdStartShowsGenres() throws Exception {
        assertTrue(Recommendations.build(Collections.emptyList(),Collections.emptyList(),NOW).items.isEmpty());
        Trending.Pick p=pick(1,PROVIDERS[3],folder.newFile());
        Channels.Channel row=Recommendations.build(Collections.singletonList(p),Collections.emptyList(),NOW);
        assertEquals(1,row.items.size());assertEquals("Film · Drama", row.items.get(0).meta);assertTrue(Recommendations.provider(PROVIDERS[3]));
    }

    @Test public void catalogRotatesAcrossWindowsWhileEditorialPinsAndProviderEligibilityStayIntact() throws Exception {
        File art = folder.newFile();
        List<Trending.Pick> catalog = new ArrayList<>();
        for (int i = 0; i < 46; i++) {
            Trending.Pick candidate = pick(i, PROVIDERS[i % PROVIDERS.length], art);
            candidate.lang = i % 3 == 0 ? "en" : "hi";
            candidate.externalId = "tt" + (100 + i);
            candidate.sweep = true;
            if (i == 0) candidate.editorialRank = 1;
            if (i > 17) candidate.tab = Recommendations.appKey(candidate.pkg);
            catalog.add(candidate);
        }
        long next = NOW + Recommendations.WINDOW_MS;
        List<Integer> first = Recommendations.build(catalog, List.of(), NOW).items.stream()
                .map(p -> p.id).collect(java.util.stream.Collectors.toList());
        List<Integer> later = Recommendations.build(catalog, List.of(), next).items.stream()
                .map(p -> p.id).collect(java.util.stream.Collectors.toList());
        assertEquals(Recommendations.RECOMMENDATION_LIMIT, first.size());
        assertEquals(Recommendations.RECOMMENDATION_LIMIT, later.size());
        assertEquals(Integer.valueOf(0), first.get(0));
        assertEquals(Integer.valueOf(0), later.get(0));
        assertNotEquals(new HashSet<>(first), new HashSet<>(later));
        assertTrue(first.stream().anyMatch(id -> id > 17) || later.stream().anyMatch(id -> id > 17));
    }

    @Test public void topReelChangesDailyAndUsesVerifiedFreshDatesWithoutOverlap() throws Exception {
        File art = folder.newFile();
        List<Trending.Pick> catalog = new ArrayList<>();
        java.time.LocalDate today = java.time.Instant.ofEpochMilli(NOW).atZone(java.time.ZoneId.systemDefault()).toLocalDate();
        for (int id = 0; id < 40; id++) {
            Trending.Pick pick = pick(id, PROVIDERS[id % PROVIDERS.length], art);
            pick.lang = "hi";
            pick.sweep = true;
            if (id >= 8) pick.tab = Recommendations.appKey(pick.pkg);
            pick.releaseDate = today.minusDays(id < 3 || id == 9 ? 7 : 180).toString();
            catalog.add(pick);
        }
        Trending.Pick oldRelease = pick(70, PROVIDERS[1], art);
        oldRelease.tab = Trending.INDIA;
        oldRelease.releaseDate = "2020-01-01";
        catalog.add(oldRelease);

        Recommendations.Discovery first = Recommendations.discovery(catalog, NOW, true);
        Recommendations.Discovery next = Recommendations.discovery(catalog, NOW + Recommendations.WINDOW_MS, true);
        Recommendations.Discovery tomorrow = Recommendations.discovery(catalog, NOW + 4 * Recommendations.WINDOW_MS, true);
        assertEquals(12, first.trending().size());
        assertEquals(4, first.released().size());
        assertTrue(first.released().stream().anyMatch(p -> p.id == 9));
        assertTrue(first.released().stream().noneMatch(p -> p.id == 70));
        assertNotEquals(first.released().get(0).id, next.released().get(0).id);
        assertNotEquals(first.released().get(0).id, tomorrow.released().get(0).id);
        assertNotEquals(new HashSet<>(first.trending()), new HashSet<>(tomorrow.trending()));
        for (Recommendations.Discovery picks : List.of(first, next, tomorrow)) {
            assertTrue(Collections.disjoint(picks.trending(), picks.released()));
        }
        Recommendations.Discovery trendingOnly = Recommendations.discovery(catalog, NOW, false);
        assertTrue(trendingOnly.released().isEmpty());
        assertTrue(trendingOnly.trending().stream().anyMatch(p -> p.id == 1));
    }

    @Test public void trendingLeadsWithChartingTitlesFromThePast365DaysAndLimitsOlderPicks() throws Exception {
        File art = folder.newFile();
        java.time.LocalDate today = java.time.Instant.ofEpochMilli(NOW).atZone(java.time.ZoneId.systemDefault()).toLocalDate();
        Trending.Pick atCutoff = pick(1, PROVIDERS[0], art);
        atCutoff.releaseDate = today.minusDays(365).toString();
        Trending.Pick otherFresh = pick(2, PROVIDERS[1], art);
        otherFresh.releaseDate = today.minusDays(170).toString();
        otherFresh.tab = Trending.INDIA;
        Trending.Pick appFresh = pick(3, PROVIDERS[0], art);
        appFresh.tab = Recommendations.appKey(appFresh.pkg);
        appFresh.releaseDate = today.minusDays(100).toString();
        appFresh.sweep = true;
        Trending.Pick olderChart = pick(4, PROVIDERS[0], art);
        olderChart.releaseDate = today.minusDays(366).toString();
        Trending.Pick olderApp = pick(5, PROVIDERS[0], art);
        olderApp.tab = Recommendations.appKey(olderApp.pkg);
        olderApp.releaseDate = today.minusDays(420).toString();
        olderApp.sweep = true;
        Trending.Pick future = pick(6, PROVIDERS[1], art);
        future.releaseDate = today.plusDays(1).toString();
        Trending.Pick undated = pick(7, PROVIDERS[1], art);
        undated.releaseDate = "";
        Trending.Pick otherOlderChart = pick(8, PROVIDERS[2], art);
        otherOlderChart.releaseDate = today.minusDays(500).toString();

        List<Trending.Pick> trending = Recommendations.discovery(List.of(otherFresh, olderChart, atCutoff,
                olderApp, future, undated, appFresh, otherOlderChart), NOW, true).trending();
        assertEquals(4, trending.size());
        assertSame(atCutoff, trending.get(0));
        assertEquals(Set.of(otherFresh, appFresh), new HashSet<>(trending.subList(1, 3)));
        assertTrue(Set.of(olderChart, otherOlderChart).contains(trending.get(3)));
        assertTrue(Recommendations.discovery(List.of(olderChart, future, undated), NOW, true).trending().isEmpty());
    }

    @Test public void aSmallRecentCatalogueSuppliesBothTopTabsWithoutDuplicates() throws Exception {
        File art = folder.newFile();
        java.time.LocalDate today = java.time.Instant.ofEpochMilli(NOW).atZone(java.time.ZoneId.systemDefault()).toLocalDate();
        List<Trending.Pick> catalog = new ArrayList<>();
        for (int id = 0; id < 6; id++) {
            Trending.Pick pick = pick(id, PROVIDERS[id % PROVIDERS.length], art);
            pick.releaseDate = today.minusDays(id * 10).toString();
            catalog.add(pick);
        }
        Recommendations.Discovery picks = Recommendations.discovery(catalog, NOW, true);
        assertEquals(3, picks.trending().size());
        assertEquals(3, picks.released().size());
        assertTrue(Collections.disjoint(picks.trending(), picks.released()));
        assertEquals(6, Recommendations.discovery(catalog, NOW, false).trending().size());
    }

    @Test public void hindiRotationKeepsEveryEligibleProviderAcrossWindows() throws Exception {
        File art = folder.newFile();
        String[] apps = {"com.graymatrix.did", "com.netflix.ninja", "in.startv.hotstar", "com.sonyliv"};
        int[] counts = {15, 5, 7, 17};
        List<Trending.Pick> catalog = new ArrayList<>();
        int id = 1000;
        for (int provider = 0; provider < apps.length; provider++) {
            for (int i = 0; i < counts[provider]; i++) {
                Trending.Pick p = pick(id++, apps[provider], art);
                p.sweep = true;
                p.externalId = "tt" + p.id;
                p.lang = "hi";
                if (provider == 3) p.tab = Recommendations.appKey(p.pkg);
                catalog.add(p);
            }
        }
        for (int window = 0; window < 48; window++) {
            Channels.Channel row = Recommendations.build(catalog, List.of(), NOW + window * Recommendations.WINDOW_MS);
            Set<String> providers = new HashSet<>(), identities = new HashSet<>();
            assertEquals(Recommendations.RECOMMENDATION_LIMIT, row.items.size());
            for (Trending.Pick p : row.items) {
                providers.add(p.pkg);
                assertTrue(identities.add(p.catalogIdentity()));
                assertEquals("hi", p.lang);
            }
            assertEquals("Provider coverage must survive rotation window " + window, Set.of(apps), providers);
        }
        // A viewer with one eligible app still gets that app's full, strictly Hindi row.
        catalog.removeIf(p -> !"com.sonyliv".equals(p.pkg));
        assertEquals(Recommendations.RECOMMENDATION_LIMIT, Recommendations.build(catalog, List.of(), NOW).items.size());
    }

    @Test public void aSmallHindiProviderSurvivesRotationWithoutShorteningTheRow() throws Exception {
        File art = folder.newFile();
        List<Trending.Pick> catalog = new ArrayList<>();
        for (int i = 0; i < 18; i++) {
            Trending.Pick p = pick(2000 + i, i == 0 ? "com.netflix.ninja" : "com.sonyliv", art);
            p.lang = "hi";
            p.sweep = true;
            p.externalId = "tt" + p.id;
            if (i != 0) p.tab = Recommendations.appKey(p.pkg);
            catalog.add(p);
        }
        for (int window = 0; window < 48; window++) {
            Channels.Channel row = Recommendations.build(catalog, List.of(), NOW + window * Recommendations.WINDOW_MS);
            assertEquals(Recommendations.RECOMMENDATION_LIMIT, row.items.size());
            assertEquals(1, row.items.stream().filter(p -> "com.netflix.ninja".equals(p.pkg)).count());
        }
    }

    @Test public void aPreviousWindowSuccessDoesNotBlockARefreshAtTheBoundary() {
        long offset = java.util.TimeZone.getDefault().getOffset(NOW);
        long start = Recommendations.window(NOW) * Recommendations.WINDOW_MS - offset
                + Trending.FEED_PUBLISH_DELAY_MS;
        assertTrue(Trending.recommendationFetchDue(start, start - 1, start - 1));
        assertFalse(Trending.recommendationFetchDue(start + 60_000, start, start));
        assertFalse(Trending.recommendationFetchDue(start + 60_000, 0, start));
        assertTrue(Trending.recommendationFetchDue(start + 30 * 60_000L, 0, start));
    }
    private static String date(int days) {return java.time.Instant.ofEpochMilli(NOW).atZone(java.time.ZoneId.systemDefault()).toLocalDate().plusDays(days).toString();}
    @Test public void recommendationsRequireDebutsWithinThreeCalendarYears() throws Exception {
        File art = folder.newFile();
        java.time.LocalDate cutoff = java.time.LocalDate.parse(date(0)).minusYears(3);
        List<Trending.Pick> catalog = new ArrayList<>();
        String[] dates = {cutoff.toString(), date(0), cutoff.minusDays(1).toString(), date(1), "", "2026-02-30"};
        for (int i = 0; i < dates.length; i++) {
            Trending.Pick p = pick(i, PROVIDERS[i % PROVIDERS.length], art);
            p.releaseDate = dates[i];
            if (i == 2) p.editorialRank = 1;
            catalog.add(p);
        }
        catalog.add(catalog.get(0));
        Set<Integer> ids = new HashSet<>();
        for (Trending.Pick p : Recommendations.build(catalog, List.of(), NOW).items) {
            assertTrue(ids.add(p.id));
        }
        assertEquals(Set.of(0, 1), ids);
    }

    @Test public void englishHasReservedPlacesEvenWhenLocalPopularityAndProviderQuotaCompete() throws Exception {
        File art=folder.newFile();List<Trending.Pick> catalog=new ArrayList<>();
        for(int i=0;i<30;i++){Trending.Pick p=pick(i,PROVIDERS[i%4],art);p.lang="hi";catalog.add(p);}
        for(int i=30;i<36;i++){Trending.Pick p=pick(i,PROVIDERS[1],art);p.lang="en";p.tab=Trending.ENGLISH;p.weeklyTrending=true;catalog.add(p);}
        Channels.Channel row=Recommendations.build(catalog,Collections.emptyList(),NOW);
        assertEquals(Recommendations.RECOMMENDATION_LIMIT,row.items.size());assertEquals("en",row.items.get(0).lang);
        assertEquals(6,row.items.stream().filter(p->"en".equals(p.lang)).count());
        assertTrue(row.items.stream().anyMatch(p->!"en".equals(p.lang)));
    }
    @Test public void newReleasesUseActualDebutDatesAndStayDistinctWhenEnoughTitlesExist() throws Exception {
        File art=folder.newFile();List<Trending.Pick> catalog=new ArrayList<>();
        for(int i=0;i<40;i++){Trending.Pick p=pick(i,PROVIDERS[i%4],art);p.lang=i%2==0?"en":"hi";p.releaseDate=date(-i);p.tab=Trending.RELEASES;catalog.add(p);}
        for(int i=40;i<43;i++){Trending.Pick p=pick(i,PROVIDERS[0],art);p.lang="en";p.releaseDate=i==40?date(1):i==41?date(-5000):"";catalog.add(p);}
        Channels.Channel recommended=Recommendations.build(catalog,Collections.emptyList(),NOW);
        Channels.Channel fresh=Recommendations.newReleases(catalog,recommended,NOW);assertEquals(12,fresh.items.size());
        Set<String> seen=new HashSet<>();for(Trending.Pick p:recommended.items)seen.add(p.kind+":"+p.id);
        for(Trending.Pick p:fresh.items){assertFalse(seen.contains(p.kind+":"+p.id));assertTrue(p.id<40);assertEquals("Film · Drama", p.meta);assertEquals(Recommendations.NEW_KEY,p.tab);}
        assertTrue(fresh.items.stream().filter(p->"en".equals(p.lang)).count()>=6);
        assertTrue(Recommendations.newReleases(Collections.singletonList(catalog.get(42)),new Channels.Channel(),NOW).items.isEmpty());
    }
    @Test public void verifiedWeeklyTrendsAndRecentDebutsOutrankOldPopularity() throws Exception {
        File art=folder.newFile();Trending.Pick classic=pick(1,PROVIDERS[2],art),weekly=pick(2,PROVIDERS[0],art),recent=pick(3,PROVIDERS[1],art);
        for(Trending.Pick p:Arrays.asList(classic,weekly,recent))p.lang="en";
        weekly.weeklyTrending=true;weekly.tab=Trending.ENGLISH;recent.releaseDate=date(-2);recent.tab=Trending.RELEASES;
        Channels.Channel row=Recommendations.build(Arrays.asList(classic,weekly,recent),Collections.emptyList(),NOW);
        assertEquals(weekly.id,row.items.get(0).id);assertEquals(recent.id,row.items.get(1).id);
        assertEquals("Film · Drama", row.items.get(0).meta);
        assertEquals("Film · Drama", row.items.get(1).meta);
    }

    @Test public void recentReleasesFillShortRowsWithEligibleTitlesAlreadyRecommended() throws Exception {
        File art = folder.newFile();
        List<Trending.Pick> catalog = new ArrayList<>();
        Channels.Channel recommended = new Channels.Channel();
        for (int i = 0; i < 6; i++) {
            Trending.Pick title = pick(i, PROVIDERS[i % PROVIDERS.length], art);
            title.lang = "en";
            title.releaseDate = date(-i);
            title.tab = Trending.INDIA;
            catalog.add(title);
            if (i < 5) recommended.items.add(title);
        }
        Channels.Channel recent = Recommendations.newReleases(catalog, recommended, NOW);
        assertEquals(6, recent.items.size());
        assertEquals(5, recent.items.get(0).id);
    }

    @Test public void managedAppRowsUseBothChartsWithoutDuplicates() throws Exception {
        File poster = folder.newFile();
        String netflix = PROVIDERS[1];
        Trending.Pick trending = pick(1, netflix, poster);
        trending.externalId = "tt100";
        trending.poster = poster;
        Trending.Pick repeat = Recommendations.copy(trending, "", Trending.INDIA);
        Trending.Pick recent = pick(2, netflix, poster);
        recent.externalId = "tt200";
        recent.tab = Trending.INDIA;
        recent.poster = poster;
        List<Channels.Channel> rows = Recommendations.appRows(List.of(repeat, trending, trending, recent), Set.of(netflix));
        assertEquals(1, rows.size());
        assertEquals(List.of("tt100", "tt200"), rows.get(0).items.stream().map(p -> p.externalId).collect(java.util.stream.Collectors.toList()));
    }

    @Test public void englishNetflixOnlyFillsPastThePinsWithoutUsingOtherAppsOrOldReleases() throws Exception {
        List<Trending.Pick> feed = new ArrayList<>();
        File art = folder.newFile();
        String netflix = PROVIDERS[1];
        for (int i = 0; i < 16; i++) {
            Trending.Pick p = pick(i, netflix, art);
            p.externalId = "tt" + (100 + i);
            p.sweep = true;
            p.lang = "en";
            p.releaseDate = date(i < 2 ? -i : -365);
            if (i >= 2) p.tab = Recommendations.appKey(netflix);
            feed.add(p);
        }
        feed.get(0).editorialRank = 1;
        Trending.Pick otherApp = pick(90, PROVIDERS[0], art);
        otherApp.lang = "en";
        feed.add(otherApp);
        Trending.Pick hindi = pick(91, netflix, art);
        hindi.lang = "hi";
        feed.add(hindi);
        List<Trending.Pick> installed = new ArrayList<>();
        for (Trending.Pick p : feed) if (netflix.equals(p.pkg)) installed.add(p);
        List<Trending.Pick> scoped = ContentLanguages.filter(installed, Set.of("en"));
        Channels.Channel recommended = Recommendations.build(scoped, Collections.emptyList(), NOW);
        assertEquals(Recommendations.RECOMMENDATION_LIMIT, recommended.items.size());
        assertEquals(0, recommended.items.get(0).id);
        assertTrue(recommended.items.stream().allMatch(p -> netflix.equals(p.pkg) && "en".equals(p.lang)));
        assertEquals(2, Recommendations.newReleases(scoped, recommended, NOW).items.size());
        assertEquals(12, Recommendations.appRows(scoped, Set.of(netflix)).get(0).items.size());
    }

    @Test public void shortPrimeRowFillsFromItsOwnLanguageAndAppWithoutDuplicates() throws Exception {
        File poster = folder.newFile();
        String prime = PROVIDERS[3];
        Trending.Pick first = pick(1, prime, poster);
        first.externalId = "tt100";
        first.lang = "en";
        first.sweep = true;
        first.releaseDate = date(-10);
        Trending.Pick recent = Recommendations.copy(first, "", Trending.INDIA);
        recent.id = 2;
        recent.title = "Recent";
        recent.externalId = "tt200";
        recent.releaseDate = date(-1);
        Trending.Pick duplicate = Recommendations.copy(first, "", Recommendations.appKey(prime));
        duplicate.id = 3;
        duplicate.externalId = "";
        Trending.Pick hindi = Recommendations.copy(first, "", Recommendations.appKey(prime));
        hindi.lang = "hi";
        hindi.title = "Hindi title";
        hindi.externalId = "tt900";
        List<Trending.Pick> fallback = new ArrayList<>(List.of(duplicate, hindi, pick(90, PROVIDERS[1], poster)));
        for (int i = 10; i < 25; i++) {
            Trending.Pick candidate = pick(i, prime, poster);
            candidate.externalId = "tt" + (1000 + i);
            candidate.sweep = true;
            candidate.lang = "en";
            candidate.tab = Recommendations.appKey(prime);
            fallback.add(candidate);
        }
        List<Channels.Channel> rows = Recommendations.appRows(List.of(first, recent), Set.of(prime), apps -> {
            assertEquals(Set.of(prime), apps);
            return ContentLanguages.filter(fallback, Set.of("en"));
        }, NOW);
        List<Trending.Pick> cards = rows.get(0).items;
        assertEquals(1, rows.size());
        assertEquals(12, cards.size());
        assertEquals(12, rows.get(0).count);
        assertEquals(1, cards.get(0).id);
        assertEquals(2, cards.get(1).id);
        assertEquals(12, cards.stream().map(Trending.Pick::catalogIdentity).distinct().count());
        assertTrue(cards.stream().allMatch(p -> prime.equals(p.pkg) && "en".equals(p.lang)));
        assertEquals(1, Recommendations.appRows(cards, Set.of(prime), apps -> {
            throw new AssertionError("A full recent row should not open the fallback catalog");
        }, NOW).size());
    }

    @Test public void appRowsRankRecentChartTitlesFirstAndReplaceClassicsWithRecentFallback() throws Exception {
        File poster = folder.newFile();
        String prime = PROVIDERS[3];
        List<Trending.Pick> catalog = new ArrayList<>();
        for (int i = 1; i <= 12; i++) {
            Trending.Pick classic = pick(i, prime, poster);
            classic.sweep = true;
            classic.externalId = "tt" + i;
            classic.releaseDate = date(-1500 - i);
            catalog.add(classic);
        }
        Trending.Pick newer = Recommendations.copy(catalog.get(0), "", Recommendations.appKey(prime));
        newer.externalId = "tt101";
        newer.releaseDate = date(-1);
        Trending.Pick popular = Recommendations.copy(catalog.get(1), "", Trending.TRENDING);
        popular.externalId = "tt102";
        popular.releaseDate = date(-20);
        Trending.Pick thirdYear = Recommendations.copy(catalog.get(2), "", Trending.TRENDING);
        thirdYear.externalId = "tt103";
        thirdYear.releaseDate = date(-900);
        Trending.Pick upcoming = Recommendations.copy(catalog.get(3), "", Trending.TRENDING);
        upcoming.externalId = "tt104";
        upcoming.releaseDate = date(1);
        catalog.add(upcoming);
        List<Trending.Pick> cards = Recommendations.appRows(catalog, Set.of(prime), apps -> {
            assertEquals(Set.of(prime), apps);
            return List.of(newer, popular, thirdYear);
        }, NOW).get(0).items;
        assertEquals(12, cards.size());
        assertEquals(List.of("tt102", "tt101", "tt103"), cards.subList(0, 3).stream()
                .map(p -> p.externalId).collect(java.util.stream.Collectors.toList()));
        assertTrue(cards.stream().noneMatch(p -> p.externalId.equals("tt104")));
        assertEquals(12, cards.stream().map(Trending.Pick::catalogIdentity).distinct().count());
    }

    @Test public void artworkQueueStartsEachProviderAndShelfBeforeDeeperRows() throws Exception {
        File poster = folder.newFile();
        Trending.Pick appleFirst = pick(1, PROVIDERS[0], poster);
        Trending.Pick appleLater = pick(2, PROVIDERS[0], poster);
        Trending.Pick netflix = pick(3, PROVIDERS[1], poster);
        Trending.Pick appleRecent = pick(4, PROVIDERS[0], poster);
        appleRecent.tab = Trending.INDIA;
        assertEquals(List.of(appleFirst, netflix, appleRecent, appleLater),
                Trending.artworkOrder(List.of(appleFirst, appleLater, netflix, appleRecent)));
    }

    @Test public void appRowsAreSeparateFromGlobalRecommendationsAndRespectVisibleApps() throws Exception {
        String sony = "com.sonyliv", crunchyroll = "com.crunchyroll.crunchyroid";
        File poster = folder.newFile();
        Trending.Pick drama = pick(1, sony, poster), anime = pick(1, crunchyroll, poster);
        drama.tab = Recommendations.appKey(sony);
        drama.service = "SonyLIV";
        drama.meta = "Film · Drama · SonyLIV";
        drama.poster = poster;
        anime.tab = Recommendations.appKey(crunchyroll);
        anime.service = "Crunchyroll";
        anime.poster = poster;
        Trending.Pick still = pick(2, sony, poster);
        still.tab = drama.tab;
        List<Trending.Pick> catalog = Arrays.asList(drama, anime, still);
        List<Channels.Channel> rows = Recommendations.appRows(catalog, new HashSet<>(Arrays.asList(sony, crunchyroll)));
        assertEquals(2, rows.size());
        assertEquals("Crunchyroll · Recommendations", rows.get(0).title);
        assertEquals(drama.id, rows.get(1).items.get(0).id);
        assertEquals("Film · Drama", rows.get(1).items.get(0).meta);
        assertEquals(1, Recommendations.appRows(catalog, Collections.singleton(sony)).size());
        assertTrue(Recommendations.build(catalog, Collections.emptyList(), NOW).items.isEmpty());
        assertFalse(Recommendations.appProvider(Cricket.FANCODE));
    }
    @Test public void providerPoolRotatesBeforeCappingAndStaysStableWithinSixHours() throws Exception {
        File art=folder.newFile();List<Trending.Pick> pool=new ArrayList<>();String app=PROVIDERS[1];
        for(int i=0;i<36;i++){Trending.Pick p=pick(i,app,art);p.sweep=true;p.lang="hi";
            p.externalId="tt"+(1000+i);p.tab=Recommendations.appKey(app);pool.add(p);}
        long start=Recommendations.window(NOW)*Recommendations.WINDOW_MS
            -java.util.TimeZone.getDefault().getOffset(NOW);
        List<Integer> first=Recommendations.appRows(pool,Set.of(app),apps->List.of(),start).get(0).items.stream()
            .map(p->p.id).collect(java.util.stream.Collectors.toList());
        List<Integer> same=Recommendations.appRows(pool,Set.of(app),apps->List.of(),start+60_000).get(0).items.stream()
            .map(p->p.id).collect(java.util.stream.Collectors.toList());
        List<Integer> next=Recommendations.appRows(pool,Set.of(app),apps->List.of(),start+Recommendations.WINDOW_MS).get(0).items.stream()
            .map(p->p.id).collect(java.util.stream.Collectors.toList());
        assertEquals(first,same);assertEquals(12,first.size());
        Set<Integer> overlap=new HashSet<>(first);overlap.retainAll(next);assertTrue(overlap.isEmpty());
        Set<Integer> covered=new HashSet<>();
        for(int w=0;w<3;w++)for(Trending.Pick p:Recommendations.appRows(pool,Set.of(app),apps->List.of(),start+w*Recommendations.WINDOW_MS).get(0).items){
            assertEquals("hi",p.lang);assertEquals(app,p.pkg);covered.add(p.id);}
        assertEquals(36,covered.size());assertEquals(36,pool.size());
    }

    @Test public void balancedHindiWindowsReplaceAllTitlesWhenPoolsAllowIt() throws Exception {
        File art=folder.newFile();List<Trending.Pick> pool=new ArrayList<>();
        for(int a=0;a<3;a++)for(int i=0;i<24;i++){Trending.Pick p=pick(a*100+i,PROVIDERS[a],art);
            p.sweep=true;p.lang="hi";p.externalId="tt"+(1000+p.id);pool.add(p);}
        Set<String> first=new HashSet<>();for(Trending.Pick p:Recommendations.build(pool,List.of(),NOW).items)first.add(p.catalogIdentity());
        Set<String> next=new HashSet<>();for(Trending.Pick p:Recommendations.build(pool,List.of(),NOW+Recommendations.WINDOW_MS).items)next.add(p.catalogIdentity());
        assertEquals(Recommendations.RECOMMENDATION_LIMIT,first.size());
        assertEquals(Recommendations.RECOMMENDATION_LIMIT,next.size());
        first.retainAll(next);assertTrue(first.isEmpty());
    }

}

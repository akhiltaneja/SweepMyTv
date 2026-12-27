package com.sweepmytv.launcher;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Serial shelf preparation. Only the latest request may publish back to the main thread. */
final class HomeRows implements AutoCloseable {
    private final ThreadPoolExecutor worker;
    private final Handler main = new Handler(Looper.getMainLooper());
    private volatile long generation;
    private Runnable queued;
    private List<Object> scope = List.of();

    boolean changeScope(Request r, String profile) {
        List<Object> next = List.of(profile, r.catalogEngine, r.location, r.region, r.contentLanguages,
                r.visibleApps, r.hidden, r.hiddenTitles, r.minimumImdb, r.recommended, r.releases, r.imdbMoviesEnabled,
                r.imdbShowsEnabled, r.reviewRegion != null, r.state != null, r.cricketFixtures != null,
                r.brief != null, r.imdbMinimumTitles);
        if (next.equals(scope)) return false;
        scope = next;
        return true;
    }

    HomeRows(ThreadPoolExecutor worker) { this.worker = worker; }

    // The caller transfers ownership of the two private catalogue/history copies.
    record Request(long now, List<Trending.Pick> catalog, List<Trending.Pick> history,
                   List<Channels.Channel> apps, Set<String> contentLanguages, Set<String> visibleApps,
                   Set<String> hidden, Set<String> hiddenTitles, String region, String reviewRegion, String catalogEngine, String location,
                   int minimumImdb, int imdbMinimumTitles, boolean recommended, boolean releases,
                   boolean imdbMoviesEnabled, boolean imdbShowsEnabled, HomeInsights.State brief,
                   FormulaOne.State state, List<Cricket.Match> cricketFixtures, Channels.Channel music) {

        ChannelSnapshot prepare(Context app, Trending trending, ImdbTopRated imdbChart,
                                RottenTomatoesPicks rottenTomatoesPicks) {
            catalog.removeIf(pick -> TitlePreferences.excluded(hiddenTitles, pick)
                    || !ContentLanguages.allows(contentLanguages, pick)
                    || !Recommendations.meetsImdbMinimum(pick, minimumImdb));
            List<Channels.Channel> published = apps.isEmpty() || contentLanguages.isEmpty()
                    ? new ArrayList<>(apps)
                    : ContentLanguages.channelsWithLanguages(apps, contentLanguages,
                            new TitleLanguages(trending.titleLanguageCatalog())::contentLanguages);
            List<Channels.Channel> list = new ArrayList<>();
            if (brief != null) {
                Channels.Channel row = brief.forLocation(location).row(app, now);
                if (!row.items.isEmpty()) list.add(row);
            }
            if (state != null) list.add(state.row(now, java.util.TimeZone.getDefault()));
            List<Trending.Pick> suggestionsCatalog = catalog;
            if (recommended && BuildConfig.CATALOG_COMPARISON && !"sweep".equals(catalogEngine)) {
                suggestionsCatalog = new ArrayList<>(catalog);
                for (Trending.Pick pick : trending.cachedSweepRecommendations()) {
                    if (!TitlePreferences.excluded(hiddenTitles, pick) && visibleApps.contains(pick.pkg) && Recommendations.meetsImdbMinimum(pick, minimumImdb))
                        suggestionsCatalog.add(pick);
                }
            }
            Channels.Channel suggestions = recommended || releases
                    ? Recommendations.build(suggestionsCatalog, history, now) : new Channels.Channel();
            if (recommended && !suggestions.items.isEmpty()) list.add(suggestions);
            if (releases) {
                Channels.Channel fresh = Recommendations.newReleases(catalog,
                        recommended ? suggestions : new Channels.Channel(), now);
                if (!fresh.items.isEmpty()) list.add(fresh);
            }
            if (reviewRegion != null) {
                Channels.Channel reviewed = rottenTomatoesPicks.row(catalog, reviewRegion, visibleApps);
                if (!reviewed.items.isEmpty()) list.add(reviewed);
            }
            if (cricketFixtures != null) list.add(cricketRow(cricketFixtures));
            list.addAll(Recommendations.appRows(catalog, visibleApps, appsToFill -> {
                List<Trending.Pick> fallback = new ArrayList<>(trending.cachedProviderFallback(catalogEngine, appsToFill));
                fallback.removeIf(pick -> TitlePreferences.excluded(hiddenTitles, pick)
                        || !Recommendations.meetsImdbMinimum(pick, minimumImdb));
                return fallback;
            }));
            if (imdbMoviesEnabled) {
                Channels.Channel chart = imdbChart.row(app, region, visibleApps, contentLanguages, minimumImdb);
                if (chart.items.size() >= imdbMinimumTitles) list.add(chart);
            }
            if (imdbShowsEnabled) {
                Channels.Channel chart = imdbChart.tvRow(app, region, visibleApps, contentLanguages, minimumImdb);
                if (chart.items.size() >= imdbMinimumTitles) list.add(chart);
            }
            if ((recommended || releases) && catalog.isEmpty() && published.isEmpty()
                    && !hidden.contains(Recommendations.EXPLORE)) {
                Channels.Channel explore = new Channels.Channel();
                explore.key = Recommendations.EXPLORE;
                explore.name = explore.title = "More to explore";
                explore.items.addAll(trending.explore());
                explore.count = explore.items.size();
                if (!explore.items.isEmpty()) list.add(explore);
            }
            if (visibleApps.contains(SpotifyPicks.PACKAGE) && !music.items.isEmpty()) list.add(music);
            list.addAll(published);
            list.removeIf(row -> hidden.contains(row.key));
            TitlePreferences.filterRows(list, hiddenTitles);
            return new ChannelSnapshot(list);
        }
    }

    void submit(Context context, Request request, Trending trending, ImdbTopRated chart,
                RottenTomatoesPicks reviews, Consumer<ChannelSnapshot> render) {
        enqueue(() -> request.prepare(context, trending, chart, reviews), render);
    }

    void enqueue(Supplier<ChannelSnapshot> build, Consumer<ChannelSnapshot> render) {
        if (worker.isShutdown()) return;
        long ticket = ++generation;
        if (queued != null) worker.remove(queued);
        queued = () -> {
            if (ticket != generation) return;
            ChannelSnapshot result = build.get();
            if (ticket != generation) return;
            main.post(() -> {
                if (ticket != generation) return;
                queued = null;
                render.accept(result);
            });
        };
        worker.execute(queued);
    }

    @Override public void close() {
        generation++;
        queued = null;
        main.removeCallbacksAndMessages(null);
        worker.shutdownNow();
    }

    static Channels.Channel cricketRow(List<Cricket.Match> list) {
        Channels.Channel c = new Channels.Channel();
        c.key = "cricket";
        c.name = c.title = "Cricket";
        if (list.isEmpty()) {
            Trending.Pick empty = new Trending.Pick();
            empty.kind = "scores-empty";
            empty.tab = c.key;
            empty.title = "No matches to show";
            empty.meta = SportsDashboard.detail(null);
            c.items.add(empty);
        }
        for (Cricket.Match m : list) {
            Trending.Pick p = new Trending.Pick();
            p.kind = p.tab = c.key;
            p.extra = m;
            p.id = java.util.Objects.hash(m.id, m.s1, m.s2, m.status, m.start, m.live, m.paused,
                    m.full1, m.full2, m.img1, m.img2, m.league, m.kind, m.venue, m.session, m.phase);
            p.title = m.name;
            p.meta = SportsDashboard.detail(m);
            p.pkg = m.watchPkg;
            p.intentUri = m.watchUri;
            c.items.add(p);
        }
        return c;
    }

}

package com.sweepmytv.launcher;

import java.text.Normalizer;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;

/** Ranks the regional catalog locally. No viewing history or profile is sent to a server. */
final class Recommendations {
    static final String KEY = "sweep_recommendations";
    static final String TITLE = "Our Recommendations";
    static final String EXPLORE = "sweep_explore";
    static final String MINIMUM_IMDB_RATING = "minimum_imdb_rating";
    static final int DEFAULT_IMDB_RATING = 6;
    static final int LIMIT = 12;
    static final int RECOMMENDATION_LIMIT = 16;
    static final long WINDOW_MS = 6 * 3600_000L;

    static long window(long time) {
        return Math.floorDiv(time + java.util.TimeZone.getDefault().getOffset(time), WINDOW_MS);
    }

    static boolean meetsImdbMinimum(Trending.Pick pick, int minimum) {
        // TMDB scores and app-published previews are not IMDb scores.
        return minimum == 0 || !"IMDb".equalsIgnoreCase(pick.ratingSource)
                || pick.rating >= minimum && pick.rating <= 10f;
    }
    static boolean provider(String pkg) {
        // Candidates already passed the regional subscription-provider and installed-app checks in Trending.
        return pkg != null && !pkg.isEmpty() && !ContinueOptions.isYouTube(pkg);
    }
    private static final long HISTORY_MS = 90L * 24 * 3600_000;

    static final String NEW_KEY="sweep_new_releases";
    private static final String APP_PREFIX = "sweep_app_recommendations|";
    static final int APP_LIMIT = 12;

    static String appKey(String pkg) { return APP_PREFIX + pkg; }
    static boolean isAppRow(String key) { return key != null && key.startsWith(APP_PREFIX); }
    static boolean isRow(String key) { return KEY.equals(key) || NEW_KEY.equals(key) || EXPLORE.equals(key)
            || ImdbTopRated.isRow(key) || RottenTomatoesPicks.KEY.equals(key) || isAppRow(key); }
    static boolean appProvider(String pkg) { return provider(pkg) && !Cricket.FANCODE.equals(pkg); }

    static List<Channels.Channel> appRows(List<Trending.Pick> catalog, Set<String> visibleApps) {
        return appRows(catalog, visibleApps, apps -> List.of(), System.currentTimeMillis());
    }

    static List<Channels.Channel> appRows(List<Trending.Pick> catalog, Set<String> visibleApps,
                                          Function<Set<String>, List<Trending.Pick>> providerFallback) {
        return appRows(catalog, visibleApps, providerFallback, System.currentTimeMillis());
    }

    static List<Channels.Channel> appRows(List<Trending.Pick> catalog, Set<String> visibleApps,
                                          Function<Set<String>, List<Trending.Pick>> providerFallback, long now) {
        LocalDate today = localDate(now);
        LocalDate threeYearsAgo = today.minusYears(3);
        Map<String, Channels.Channel> rows = new LinkedHashMap<>();
        addAppPicks(catalog, visibleApps, rows, today);
        Set<String> shortApps = new HashSet<>(visibleApps);
        shortApps.removeIf(pkg -> !Trending.isStreamingApp(pkg) || !appProvider(pkg));
        for (Channels.Channel row : rows.values()) {
            long recent = row.items.stream().map(Recommendations::releaseDate)
                    .filter(debut -> debut != null && !debut.isBefore(threeYearsAgo)).count();
            if (recent >= APP_LIMIT) shortApps.remove(row.pkg);
        }
        if (!shortApps.isEmpty()) addAppPicks(providerFallback.apply(shortApps), shortApps, rows, today);
        long window = window(now);
        for (Channels.Channel row : rows.values()) rankAppRow(row, today, window);
        List<Channels.Channel> sorted = new ArrayList<>(rows.values());
        sorted.sort(Comparator.comparing(row -> row.title, String.CASE_INSENSITIVE_ORDER));
        return sorted;
    }

    private record AppRecommendation(Trending.Pick pick, LocalDate debut) {}

    private static void rankAppRow(Channels.Channel row, LocalDate today, long window) {
        LocalDate latestReleases = today.minusDays(90);
        LocalDate twoYearsAgo = today.minusYears(2);
        LocalDate threeYearsAgo = today.minusYears(3);
        Map<Integer, List<AppRecommendation>> groups = new java.util.TreeMap<>();
        for (Trending.Pick pick : row.items) {
            LocalDate debut = releaseDate(pick);
            int age;
            if (debut == null || debut.isBefore(threeYearsAgo)) age = 3;
            else if (debut.isBefore(twoYearsAgo)) age = 2;
            else if (debut.isBefore(latestReleases)) age = 1;
            else age = 0;
            boolean popular = pick.weeklyTrending || managedChart(pick, Trending.TRENDING);
            int priority = age * 2 + (popular ? 0 : 1);
            groups.computeIfAbsent(priority, ignored -> new ArrayList<>()).add(new AppRecommendation(pick, debut));
        }
        Comparator<AppRecommendation> order = Comparator.comparing(AppRecommendation::debut,
                Comparator.nullsLast(Comparator.reverseOrder())).thenComparingDouble(entry -> -entry.pick().rating);
        row.items.clear();
        for (List<AppRecommendation> group : groups.values()) {
            group.sort(order);
            int slots = APP_LIMIT - row.items.size();
            int start = group.size() > slots ? (int) Math.floorMod(window * slots, (long) group.size()) : 0;
            for (int i = 0; i < Math.min(slots, group.size()); i++) {
                Trending.Pick pick = group.get((start + i) % group.size()).pick();
                row.items.add(copy(pick, "", row.key));
            }
            if (row.items.size() == APP_LIMIT) break;
        }
        row.count = row.items.size();
    }

    static boolean appCandidate(Trending.Pick p) {
        return isAppRow(p.tab) || managedChart(p, Trending.TRENDING) || managedChart(p, Trending.INDIA);
    }

    private static boolean managedChart(Trending.Pick p, String tab) {
        return !p.externalId.isEmpty() && tab.equals(p.tab);
    }

    private static void addAppPicks(List<Trending.Pick> catalog, Set<String> visibleApps,
                                    Map<String, Channels.Channel> rows, LocalDate today) {
        // Preserve the chart signal when a title also appears in a provider pool.
        addAppPicks(catalog, visibleApps, rows, today, p -> managedChart(p, Trending.TRENDING));
        addAppPicks(catalog, visibleApps, rows, today, p -> isAppRow(p.tab) || managedChart(p, Trending.INDIA));
    }

    private static void addAppPicks(List<Trending.Pick> catalog, Set<String> visibleApps,
                                    Map<String, Channels.Channel> rows, LocalDate today,
                                    Predicate<Trending.Pick> eligible) {
        for (Trending.Pick p : catalog) {
            if (!eligible.test(p) || !visibleApps.contains(p.pkg) || !appProvider(p.pkg)
                    || !p.sweep && (p.poster == null || !p.poster.isFile())) continue;
            LocalDate debut = releaseDate(p);
            if (debut != null && debut.isAfter(today)) continue;
            String key = appKey(p.pkg);
            Channels.Channel row = rows.computeIfAbsent(key, ignored -> {
                Channels.Channel channel = new Channels.Channel();
                channel.key = key;
                channel.pkg = p.pkg;
                channel.title = p.service + " · Recommendations";
                channel.shown = true;
                return channel;
            });
            if (row.items.stream().noneMatch(item -> sameAppTitle(item, p))) {
                row.items.add(p);
            }
        }
    }

    private static boolean sameAppTitle(Trending.Pick a, Trending.Pick b) {
        if (identity(a).equals(identity(b))) return true;
        return a.externalId.isEmpty() != b.externalId.isEmpty() && a.kind.equals(b.kind)
                && (a.year.isEmpty() || b.year.isEmpty() || a.year.equals(b.year))
                && normalize(a.title).equals(normalize(b.title));
    }
    private static String identity(Trending.Pick p) { return p.catalogIdentity(); }
    private static Map<String,Trending.Pick> unique(List<Trending.Pick> catalog, boolean includeProviderPicks) {
        Map<String,Trending.Pick> out=new LinkedHashMap<>();
        for(Trending.Pick p:catalog)if(provider(p.pkg)&&(p.sweep||p.image!=null&&p.image.isFile())
                && (Trending.TRENDING.equals(p.tab)||Trending.INDIA.equals(p.tab)||Trending.ENGLISH.equals(p.tab)||Trending.RELEASES.equals(p.tab)
                || includeProviderPicks && p.sweep && isAppRow(p.tab))
                && ("movie".equals(p.kind)||"tv".equals(p.kind))&&p.title!=null&&!p.title.trim().isEmpty()) {
            Trending.Pick old=out.get(identity(p));
            if(old==null||p.editorialRank>0&&(old.editorialRank==0||p.editorialRank<old.editorialRank)
                    ||p.weeklyTrending&&!old.weeklyTrending&&old.editorialRank==0)out.put(identity(p),p);
        }
        if (includeProviderPicks) {
            List<Trending.Pick> identified = new ArrayList<>();
            for (Trending.Pick pick : out.values()) if (pick.sweep && !pick.externalId.isEmpty()) identified.add(pick);
            out.values().removeIf(pick -> !pick.sweep && pick.externalId.isEmpty() && identified.stream()
                    .anyMatch(match -> (pick.pkg.equals(match.pkg) || !pick.year.isEmpty() && pick.year.equals(match.year))
                            && sameAppTitle(pick, match)));
        }
        return out;
    }
    static Channels.Channel build(List<Trending.Pick> catalog,List<Trending.Pick> history,long now) {
        LocalDate today = localDate(now);
        LocalDate cutoff = today.minusYears(3);
        List<Trending.Pick> recentTitles = new ArrayList<>();
        for (Trending.Pick pick : catalog) {
            LocalDate debut = releaseDate(pick);
            if (debut != null && !debut.isBefore(cutoff) && !debut.isAfter(today)) recentTitles.add(pick);
        }
        Map<String,Trending.Pick> unique=unique(recentTitles, true);
        Set<String> matched = new HashSet<>();
        for (Trending.Pick seen:history) {
            if (!provider(seen.pkg) || seen.at<=0 || now-seen.at>HISTORY_MS) continue;
            if (!seen.externalId.isEmpty()) { matched.add(identity(seen)); continue; }
            String name=normalize(seen.title);
            if (name.isEmpty()) continue;
            String match=null;
            for (Trending.Pick candidate:unique.values()) {
                if (!seen.pkg.equals(candidate.pkg) || !normalize(candidate.title).equals(name)
                        || !seen.year.isEmpty() && !candidate.year.isEmpty() && !seen.year.equals(candidate.year)
                        || !seen.mediaKind.isEmpty() && !seen.mediaKind.equals(candidate.kind)) continue;
                if (match!=null) { match=null; break; }
                match=identity(candidate);
            }
            if (match!=null) matched.add(match);
        }
        List<Trending.Pick> editorial = new ArrayList<>();
        for (Trending.Pick pick : unique.values()) if (pick.editorialRank > 0 && !matched.contains(identity(pick))) editorial.add(pick);
        if (!editorial.isEmpty()) {
            editorial.sort(java.util.Comparator.comparingInt(pick -> pick.editorialRank));
            editorial = editorial.subList(0, Math.min(10, editorial.size()));
        }
        Map<String,Float> affinity=new HashMap<>(),genres=new HashMap<>();
        for(Trending.Pick h:history) {
            if(!provider(h.pkg)||h.at<=0||now-h.at>HISTORY_MS)continue;
            float weight=Math.max(.1f,1f-Math.max(0,now-h.at)/(float)HISTORY_MS);
            affinity.merge(h.pkg,weight,Math::max);String title=normalize(h.title);if(title.isEmpty())continue;

            for(Trending.Pick p:unique.values())if(matched.contains(identity(p))&&normalize(p.title).equals(title)&&!genre(p).isEmpty())genres.merge(genre(p),weight,Math::max);
        }
        List<Trending.Pick> candidates=new ArrayList<>();Map<String,Float> scores=new HashMap<>();int rank=0;
        Set<String> pinned = new HashSet<>();
        for (Trending.Pick pick : editorial) pinned.add(identity(pick));
        for(Trending.Pick p:unique.values()) {
            float popular=1f-rank++/(float)Math.max(1,unique.size())*.5f;
            if(pinned.contains(identity(p)) || matched.contains(identity(p)))continue;
            long age = today.toEpochDay() - releaseDate(p).toEpochDay();
            float freshness = age <= 90 ? .8f * (1 - age / 90f) : 0;
            candidates.add(p);scores.put(identity(p),popular+(p.weeklyTrending?1.25f:0)+freshness
                    +affinity.getOrDefault(p.pkg,0f)*.75f+genres.getOrDefault(genre(p),0f)*.75f
                    +quality(p)-(p.recentlyShown?1.1f:0f)-(isAppRow(p.tab)?.35f:0f));
        }
        int slots = RECOMMENDATION_LIMIT - editorial.size();
        if (candidates.size() > slots) candidates = rotatingCandidates(candidates, scores, slots, window(now));
        Channels.Channel row=select(KEY,TITLE,candidates,scores,slots);
        row.items.addAll(0, editorial);
        for(int i=0;i<row.items.size();i++) {
            Trending.Pick pick = row.items.get(i);
            row.items.set(i, copy(pick, "", KEY));
        }
        row.count = row.items.size();
        return row;
    }

    private static float quality(Trending.Pick p) {
        // Vote count measures confidence in the popularity signal, never an IMDb score.
        return (float)(.32*Math.min(1,Math.log1p(p.popularity)/6)*p.votes/(p.votes+50.0)
                + ("IMDb".equals(p.ratingSource) ? Math.max(0,p.rating-6)*.10 : 0));
    }

    private static List<Trending.Pick> rotatingCandidates(List<Trending.Pick> candidates, Map<String,Float> scores,
                                                           int slots, long window) {
        List<Trending.Pick> ranked = select(KEY, TITLE, candidates, scores, candidates.size()).items;
        List<Trending.Pick> english = new ArrayList<>(), other = new ArrayList<>();
        for (Trending.Pick pick : ranked) ("en".equals(pick.lang) ? english : other).add(pick);
        int englishSlots = Math.min(english.size(), Math.max((slots + 1) / 2, slots - other.size()));
        List<Trending.Pick> result = new ArrayList<>(slots);
        addWindow(result, english, englishSlots, window);
        addWindow(result, other, slots - englishSlots, window);
        return result;
    }

    private static void addWindow(List<Trending.Pick> out, List<Trending.Pick> pool, int count, long window) {
        if (count == 0) return;
        // Rotate inside each provider before taking the smaller candidate window.
        // Slicing the combined ranking first can remove every other app before
        // select() gets a chance to apply its provider quotas.
        Map<String, List<Trending.Pick>> byProvider = new LinkedHashMap<>();
        for (Trending.Pick pick : pool) byProvider.computeIfAbsent(pick.pkg, ignored -> new ArrayList<>()).add(pick);
        List<List<Trending.Pick>> providers = new ArrayList<>(byProvider.values());
        int first = (int) Math.floorMod(window, (long) providers.size());
        int step = Math.max(1, (count + providers.size() - 1) / providers.size());
        int[] used = new int[providers.size()];
        int added = 0;
        while (added < count) {
            boolean progress = false;
            for (int offset = 0; offset < providers.size() && added < count; offset++) {
                int provider = (first + offset) % providers.size();
                List<Trending.Pick> titles = providers.get(provider);
                if (used[provider] >= titles.size()) continue;
                int start = (int) Math.floorMod(window * step, (long) titles.size());
                out.add(titles.get((start + used[provider]++) % titles.size()));
                added++;
                progress = true;
            }
            if (!progress) break;
        }
    }

    record Discovery(List<Trending.Pick> trending, List<Trending.Pick> released) {}

    static Discovery discovery(List<Trending.Pick> catalog, long now, boolean showReleases) {
        final int recentDays = 90, freshDays = 365, maxOlderTrending = 3;
        long window = window(now);
        LocalDate today = localDate(now);
        Set<String> popular = new HashSet<>();
        for (Trending.Pick pick : catalog) {
            if (pick.weeklyTrending || !pick.sweep && Trending.TRENDING.equals(pick.tab) || pick.sweep && pick.externalId.isEmpty() && Trending.TRENDING.equals(pick.tab)) popular.add(identity(pick));
        }
        List<Trending.Pick> recent = new ArrayList<>();
        List<Trending.Pick> freshChart = new ArrayList<>(), freshRecommendations = new ArrayList<>(), olderChart = new ArrayList<>();
        for (Trending.Pick pick : unique(catalog, true).values()) {
            LocalDate debut = releaseDate(pick);
            if (debut == null || debut.isAfter(today)) continue;
            long age = today.toEpochDay() - debut.toEpochDay();
            boolean charting = popular.contains(identity(pick));
            if (age <= freshDays) {
                (charting ? freshChart : freshRecommendations).add(pick);
                if (showReleases && age <= recentDays) recent.add(pick);
            } else if (charting) {
                olderChart.add(pick);
            }
        }

        Comparator<Trending.Pick> newest = Comparator.comparing(Recommendations::releaseDate).reversed()
                .thenComparingDouble(pick -> -pick.rating);
        recent.sort(Comparator.comparing((Trending.Pick p)->p.recentlyShown).thenComparing(newest));
        freshChart.sort(Comparator.comparing((Trending.Pick p)->p.recentlyShown).thenComparingDouble(p->-quality(p)));
        freshRecommendations.sort(Comparator.comparing((Trending.Pick p)->p.recentlyShown).thenComparing(newest));
        // On a short catalogue, leave enough fresh titles for both tabs.
        int freshCount = freshChart.size() + freshRecommendations.size();
        int releaseLimit = Math.min(LIMIT, (freshCount + 1) / 2);
        List<Trending.Pick> released = discoveryWindow(recent, releaseLimit, window);
        Set<Trending.Pick> shownReleases = new HashSet<>(released);
        freshChart.removeAll(shownReleases);
        freshRecommendations.removeAll(shownReleases);

        List<Trending.Pick> trending = discoveryWindow(freshChart, LIMIT, window);
        trending.addAll(discoveryWindow(freshRecommendations, LIMIT - trending.size(), window));
        int olderLimit = Math.min(maxOlderTrending, trending.size() / 3);
        trending.addAll(discoveryWindow(olderChart, Math.min(olderLimit, LIMIT - trending.size()), window));
        return new Discovery(trending, released);
    }

    // Suggestions stay separate from both date-limited discovery tabs.
    static List<Trending.Pick> watchNext(List<Trending.Pick> catalog,List<Trending.Pick> history,
                                          Discovery shown,long now) {
        int needed=Math.min(8,Math.max(0,10-shown.trending.size()-shown.released.size()));
        if (needed==0) return List.of();
        Set<String> seen=new HashSet<>();
        for (Trending.Pick p:shown.trending) seen.add(identity(p));
        for (Trending.Pick p:shown.released) seen.add(identity(p));
        List<Trending.Pick> pool=new ArrayList<>();
        Set<String> names=new HashSet<>();
        for (Trending.Pick p:history) names.add(p.pkg+"|"+normalize(p.title));
        for (Trending.Pick p:unique(catalog,true).values()) {
            if (!p.sweep || seen.contains(identity(p)) || names.contains(p.pkg+"|"+normalize(p.title))
                    || releaseAgeDays(p,now)<0) continue;
            pool.add(p);
        }
        pool.sort(Comparator.comparing((Trending.Pick p)->p.recentlyShown)
                .thenComparingDouble(p->-quality(p)).thenComparing(Recommendations::releaseDate,Comparator.reverseOrder()));
        List<Trending.Pick> result=new ArrayList<>();
        for (Trending.Pick p:discoveryWindow(pool,needed,window(now))) result.add(copy(p,"Watch Next",KEY));
        return result;
    }

    private static List<Trending.Pick> discoveryWindow(List<Trending.Pick> pool, int limit, long window) {
        List<Trending.Pick> picks = new ArrayList<>();
        int size = pool.size();
        if (size == 0 || limit <= 0) return picks;
        // Advance at the same hour on consecutive days even when the pool divides the number of daily windows.
        long day = Math.floorDiv(window, 4), slot = Math.floorMod(window, 4);
        int stride = Math.max(1, Math.min(limit, size - limit));
        int advance = Math.max(1, Math.min(stride,(limit+1)/2));
        int start = (int) Math.floorMod(day * (advance*4L+1) + slot*advance, (long) size);
        if ((advance*4+1)%size==0) start=(int)Math.floorMod(day*stride+slot*advance,(long)size);
        for (int i = 0; i < Math.min(size, limit); i++) picks.add(pool.get((start + i) % size));
        return picks;
    }

    static Channels.Channel newReleases(List<Trending.Pick> catalog,Channels.Channel recommended,long now) {
        Set<String> exclude=new HashSet<>();for(Trending.Pick p:recommended.items)exclude.add(identity(p));
        List<Trending.Pick> all=new ArrayList<>();Map<String,Float> scores=new HashMap<>();
        for(Trending.Pick p:unique(catalog, false).values()) {
            long age=releaseAgeDays(p,now);if(age<0||age>90)continue;
            all.add(p);
            // Prefer distinct rows, but keep enough cards when the local or language-filtered catalog is small.
            scores.put(identity(p),1f-age/90f-(exclude.contains(identity(p)) ? LIMIT : 0));
        }
        Channels.Channel row=select(NEW_KEY,"Recently released",all,scores,LIMIT);
        for(int i=0;i<row.items.size();i++) {
            Trending.Pick pick = row.items.get(i);
            row.items.set(i, copy(pick, "", NEW_KEY));
        }
        return row;
    }
    private static LocalDate localDate(long now) {
        return Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate();
    }

    private static LocalDate releaseDate(Trending.Pick pick) {
        if (pick.releaseDate == null || pick.releaseDate.isEmpty() && pick.eventDate.isEmpty()) return null;
        try {
            return LocalDate.parse(pick.eventDate.compareTo(pick.releaseDate)>0 ? pick.eventDate : pick.releaseDate);
        } catch (DateTimeParseException ignored) {
            return null;
        }
    }

    static long releaseAgeDays(Trending.Pick p,long now) {
        LocalDate debut = releaseDate(p);
        return debut == null ? Long.MIN_VALUE : localDate(now).toEpochDay() - debut.toEpochDay();
    }
    private static Channels.Channel select(String key,String title,List<Trending.Pick> candidates,Map<String,Float> scores,int limit) {
        Channels.Channel row=new Channels.Channel();row.key=key;row.name=row.title=title;
        List<Trending.Pick> remaining=new ArrayList<>(candidates);Map<String,Integer> used=new HashMap<>();
        Set<String> providers=new HashSet<>();int englishAvailable=0;
        for(Trending.Pick p:remaining){providers.add(p.pkg);if("en".equals(p.lang))englishAvailable++;}
        int target=Math.min(Math.min(6,(limit+1)/2),englishAvailable),english=0;
        int quota=Math.max(4,(limit+Math.max(1,providers.size())-1)/Math.max(1,providers.size()));
        while(row.items.size()<limit&&!remaining.isEmpty()) {
            boolean needEnglish=english<target&&(row.items.size()%2==0||limit-row.items.size()<=target-english);
            Trending.Pick best=null;float bestScore=-Float.MAX_VALUE;
            for(int pass=0;pass<2&&best==null;pass++)for(Trending.Pick p:remaining) {
                if(needEnglish&&!"en".equals(p.lang))continue;
                int count=used.getOrDefault(p.pkg,0);if(pass==0&&!needEnglish&&count>=quota)continue;
                float score=scores.getOrDefault(identity(p),0f)-count*.55f;
                if(score>bestScore){best=p;bestScore=score;}
            }
            if(best==null)break;
            remaining.remove(best);row.items.add(best);used.merge(best.pkg,1,Integer::sum);if("en".equals(best.lang))english++;
        }
        row.count=row.items.size();return row;
    }
    static Trending.Pick copy(Trending.Pick p,String reason,String tab) {
        Trending.Pick out=new Trending.Pick();out.id=p.id;out.kind=p.kind;out.title=p.title;out.pkg=p.pkg;out.service=p.service;
        out.tab=tab;out.lang=p.lang;out.languages=p.languages;out.image=p.image;out.poster=p.poster;
        out.backdropPath=p.backdropPath;out.posterPath=p.posterPath;
        out.catalogPoster=p.catalogPoster;out.catalogImage=p.catalogImage;
        out.alternatePoster=p.alternatePoster;out.alternateImage=p.alternateImage;
        out.alternatePosterPath=p.alternatePosterPath;out.alternateBackdropPath=p.alternateBackdropPath;
        String metadata=p.meta==null?"":p.meta,suffix=" · "+p.service;
        if (metadata.equals(p.service)) metadata = "";
        else if (metadata.endsWith(suffix)) metadata = metadata.substring(0, metadata.length() - suffix.length());
        out.intentUri = p.intentUri;
        out.meta = reason.isEmpty() ? metadata : metadata.isEmpty() ? reason : reason + " · " + metadata;
        out.overview=p.overview;out.year=p.year;out.rating=p.rating;out.releaseDate=p.releaseDate;out.weeklyTrending=p.weeklyTrending;
        out.externalId=p.externalId;out.cast=p.cast;out.ratingSource=p.ratingSource;out.market=p.market;
        out.sweep=p.sweep;out.editorialRank=p.editorialRank;
        out.eventDate=p.eventDate;out.genreKey=p.genreKey;out.votes=p.votes;
        out.popularity=p.popularity;out.recentlyShown=p.recentlyShown;
        return out;
    }

    static String normalize(String title) {
        if (title == null) return "";
        String base = title.split("(?i)\\s+(?:season\\s+\\d+|s\\d+\\s*e\\d+|episode\\s+\\d+)", 2)[0];
        return Normalizer.normalize(base, Normalizer.Form.NFKD).replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]", "");
    }

    private static String genre(Trending.Pick p) {
        if (!p.genreKey.isEmpty()) return p.genreKey;
        String[] parts = (p.meta == null ? "" : p.meta).split(" · ");
        // Only known TMDB genre labels, never a language or provider from a shorter metadata line.
        if (parts.length < 2) return "";
        String allowed = "|Action|Adventure|Animation|Comedy|Crime|Documentary|Drama|Family|Fantasy|History|Horror|Music|Mystery|Romance|Science Fiction|Sci-Fi|TV Movie|Thriller|War|Western|Kids|News|Reality|Soap|Talk|War & Politics|";
        return allowed.contains("|" + parts[1] + "|") ? parts[1] : "";
    }
}

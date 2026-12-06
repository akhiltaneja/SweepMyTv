package com.sweepmytv.launcher;

import android.content.Context;
import android.content.ContentResolver;
import android.database.ContentObserver;
import android.database.Cursor;
import android.os.SystemClock;
import android.util.LruCache;
import android.media.tv.TvContract.PreviewPrograms;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.List;

/** Reuse readable title art published by the same Android TV app to its Home channels. */
final class ProviderCovers {
    private ProviderCovers() {}

    static final String[] COLUMNS = {
        PreviewPrograms.COLUMN_PACKAGE_NAME, PreviewPrograms.COLUMN_TITLE, PreviewPrograms.COLUMN_TYPE,
        PreviewPrograms.COLUMN_CONTENT_ID, PreviewPrograms.COLUMN_INTENT_URI, PreviewPrograms.COLUMN_RELEASE_DATE,
        PreviewPrograms.COLUMN_SEASON_DISPLAY_NUMBER, PreviewPrograms.COLUMN_POSTER_ART_URI,
        PreviewPrograms.COLUMN_THUMBNAIL_URI, PreviewPrograms._ID
    };

    private static String value(Cursor cursor, int column) {
        return cursor.isNull(column) ? "" : cursor.getString(column);
    }

    static final class Candidate {
        int bestRank;
        String identity;
        boolean ambiguous;
        String poster, thumbnail;

        void consider(int rank, String id, String posterUri, String thumbnailUri) {
            if (rank < bestRank) return;
            if (rank > bestRank) {
                bestRank = rank;
                identity = id;
                ambiguous = false;
                poster = thumbnail = "";
            }
            if (!identity.equals(id)) ambiguous = true;
            if (poster.isEmpty()) poster = posterUri;
            if (thumbnail.isEmpty()) thumbnail = thumbnailUri;
        }
    }

    private static final LruCache<List<String>,Candidate> matches = new LruCache<>(64);
    private static ContentResolver observed;
    private static long generation, expires;
    private static final ContentObserver changes = new ContentObserver(null) {
        @Override public void onChange(boolean selfChange) { invalidate(); }
    };

    static synchronized void invalidate() {
        generation++;
        matches.evictAll();
    }

    private static synchronized long prepare(ContentResolver resolver) {
        if (observed != resolver) {
            if (observed != null) observed.unregisterContentObserver(changes);
            observed=null;
            invalidate();
            try {
                resolver.registerContentObserver(PreviewPrograms.CONTENT_URI,true,changes);
                observed=resolver;
            } catch (SecurityException denied) {
                // A provider can allow a direct read without supporting observation.
                return -1;
            }
        }
        long now=SystemClock.elapsedRealtime();
        if (now >= expires) {
            invalidate();
            expires=now+300_000L;
        }
        return generation;
    }

    private static final class Target {
        final Trending.Pick pick;
        final String provider, link, content, kind, title, year, season;
        final List<String> key;
        Candidate result;

        Target(Trending.Pick pick) {
            this.pick=pick;
            provider=ManagedCatalog.providerForPackage(pick.pkg);
            link=RegionalPortraits.providerId(provider,pick.intentUri);
            content=pick.providerContentId;
            title=TitleArtwork.normalize(pick.title);
            ContinueOptions.Episode episode=ContinueOptions.episode(pick);
            kind=pick.mediaKind.isEmpty() && episode!=null ? "tv" : pick.mediaKind;
            season=episode==null ? "" : Integer.toString(episode.season);
            String date=pick.year;
            if (date.isEmpty() && "movie".equals(kind)) date=pick.releaseDate;
            year=yearOf(date);
            key=Arrays.asList(pick.pkg,link,content,kind,title,year,season);
        }

        int rank(String rowKind,String rowTitle,String rowLink,String rowContent,String rowYear) {
            if (!kind.isEmpty() && !kind.equals(rowKind)) return 0;
            if (!year.isEmpty() && !rowYear.isEmpty() && !year.equals(rowYear)) return 0;
            if (!content.isEmpty() && !rowContent.isEmpty() && !content.equals(rowContent)) return 0;
            if (!link.isEmpty() && !rowLink.isEmpty()) return link.equals(rowLink) ? 3 : 0;
            if (!content.isEmpty() && !rowContent.isEmpty()) return content.equals(rowContent) ? 2 : 0;
            // A known ID must be corroborated before lending this record's cover.
            if (!link.isEmpty() || !content.isEmpty()) return 0;
            return !kind.isEmpty() && !title.isEmpty() && title.equals(rowTitle) ? 1 : 0;
        }
    }

    private static String yearOf(String date) {
        if (date==null || date.length()<4) return "";
        String value=date.substring(0,4);
        for (int i=0;i<4;i++) if (value.charAt(i)<'0' || value.charAt(i)>'9') return "";
        return value;
    }

    private static boolean needsLookup(Trending.Pick p) {
        boolean portrait=ArtworkAssets.portrait(p.poster) || ArtworkAssets.portrait(p.image);
        boolean wide=ArtworkAssets.landscape(p.image) || ArtworkAssets.landscape(p.resumeBanner);
        return !portrait || !wide;
    }

    static void fill(Context context, List<Trending.Pick> picks) {
        List<Target> targets=new ArrayList<>();
        for (Trending.Pick p:picks) {
            if (p.pkg!=null && !ContinueOptions.isYouTube(p.pkg) && ContinueOptions.include(context,p.pkg)
                    && needsLookup(p)) targets.add(new Target(p));
        }
        if (targets.isEmpty()) return;
        ContentResolver resolver=context.getApplicationContext().getContentResolver();
        try {
            long stamp=prepare(resolver);
            List<Target> pending=new ArrayList<>();
            synchronized (ProviderCovers.class) {
                for (Target t:targets) {
                    t.result=stamp<0 ? null : matches.get(t.key);
                    if (t.result==null) pending.add(t);
                }
            }
            int scanned=0;
            if (!pending.isEmpty()) {
                try (Cursor cursor=resolver.query(PreviewPrograms.CONTENT_URI,COLUMNS,null,null,null)) {
                    if (cursor==null) return;
                    scan(pending,cursor);
                    scanned=cursor.getCount();
                }
            }
            synchronized (ProviderCovers.class) {
                if (stamp>=0) {
                    if (stamp!=generation) return;
                    for (Target t:pending) matches.put(t.key,t.result);
                }
            }
            for (Target t:targets) apply(context,t);
            android.util.Log.i("SweepProviderCovers","Preview rows read "+scanned+"; reused matches or misses "
                    +(targets.size()-pending.size()));
        } catch (RuntimeException unavailable) {
            android.util.Log.d("SweepProviderCovers","Preview programs unavailable");
        }
    }

    // Cursor entry point for verifying publisher matching independently of Android permissions.
    static void fill(Context context,List<Trending.Pick> picks,Cursor cursor) {
        List<Target> targets=new ArrayList<>();
        for (Trending.Pick pick:picks) targets.add(new Target(pick));
        scan(targets,cursor);
        for (Target target:targets) apply(context,target);
    }

    private static void scan(List<Target> targets,Cursor cursor) {
        Map<String,List<Target>> byApp=new HashMap<>();
        for (Target target:targets) {
            target.result=new Candidate();
            byApp.computeIfAbsent(target.pick.pkg,k->new ArrayList<>()).add(target);
        }
        while (cursor.moveToNext()) {
            List<Target> requested=byApp.get(value(cursor,0));
            if (requested==null || cursor.isNull(2)) continue;
            int type=cursor.getInt(2);
            if (type!=PreviewPrograms.TYPE_MOVIE && type!=PreviewPrograms.TYPE_TV_SERIES && type!=PreviewPrograms.TYPE_TV_SEASON) continue;
            String kind=WatchNext.mediaKind(type), title=TitleArtwork.normalize(value(cursor,1));
            String content=value(cursor,3), link=RegionalPortraits.providerId(requested.get(0).provider,value(cursor,4));
            String date=value(cursor,5), season=value(cursor,6), year=yearOf(date);
            for (Target t:requested) {
                if (type==PreviewPrograms.TYPE_TV_SEASON && (t.season.isEmpty() || !season.equals(t.season))) continue;
                int rank=t.rank(kind,title,link,content,year);
                if (rank==0) continue;
                String identity=!link.isEmpty() ? "link:"+link : !content.isEmpty() ? "content:"+content : "row:"+value(cursor,9);
                t.result.consider(rank,identity+"\n"+title+"\n"+kind+"\n"+date+"\n"+season,value(cursor,7),value(cursor,8));
            }
        }
    }

    private static void apply(Context context,Target target) {
        Candidate match=target.result;
        if (match.bestRank==0 || match.ambiguous) return;
        fillRole(context,target.pick,match.poster);
        if (!match.thumbnail.equals(match.poster) && needsLookup(target.pick)) fillRole(context,target.pick,match.thumbnail);
    }

    private static void fillRole(Context context,Trending.Pick pick,String uri) {
        if (uri.isEmpty()) return;
        File image=ArtworkAssets.load(context,uri);
        if (!ArtworkAssets.portrait(pick.poster) && ArtworkAssets.portrait(image)) pick.poster=image;
        if (!ArtworkAssets.landscape(pick.resumeBanner) && ArtworkAssets.landscape(image)) {
            pick.resumeBanner=image;
            if (!ArtworkAssets.landscape(pick.image) || ContinueOptions.titleArtwork(context)) pick.image=image;
        }
    }
}

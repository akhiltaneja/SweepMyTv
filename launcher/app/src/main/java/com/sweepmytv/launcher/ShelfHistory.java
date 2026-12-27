package com.sweepmytv.launcher;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.*;

/** Bounded, profile-local ledger of focused recommendation cards. */
final class ShelfHistory {
    private static final int LIMIT=96;
    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("shelf-seen-"+Profiles.active(context),0);
    }
    static void mark(Context context, Trending.Pick pick) {
        if (!pick.sweep || pick.externalId.isEmpty()) return;
        SharedPreferences store=prefs(context);
        String key=pick.catalogIdentity();
        long window=Recommendations.window(System.currentTimeMillis());
        if (store.getLong(key,-1)==window) return;
        SharedPreferences.Editor edit=store.edit();
        List<Map.Entry<String,?>> rows=new ArrayList<>(store.getAll().entrySet());
        rows.sort(Comparator.comparingLong(e->-((Long)e.getValue())));
        int count=1;
        for (Map.Entry<String,?> row:rows) {
            long age=window-(Long)row.getValue();
            if (!row.getKey().equals(key) && (age<0 || age>8 || ++count>LIMIT)) edit.remove(row.getKey());
        }
        edit.putLong(key,window).apply();
    }
    static void apply(Context context, List<Trending.Pick> rows,long now) {
        SharedPreferences store=prefs(context);
        long window=Recommendations.window(now);
        for (Trending.Pick pick:rows) {
            long age=window-store.getLong(pick.catalogIdentity(),-1);
            pick.recentlyShown=age>0 && age<=4;
        }
    }
    private ShelfHistory() {}
}

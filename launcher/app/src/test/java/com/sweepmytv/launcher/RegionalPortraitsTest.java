package com.sweepmytv.launcher;

import static org.junit.Assert.*;
import android.content.Context;
import android.graphics.BitmapFactory;
import org.json.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import java.io.*;
import java.util.*;
import java.util.zip.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=29)
public class RegionalPortraitsTest {
    @Test public void ambiguityAndConflictingIdsFailClosed() throws Exception {
        JSONObject a=new JSONObject().put("provider","prime").put("id","tt1").put("kind","movie")
            .put("year","1990").put("title","Same").put("providerIds",new JSONArray().put("A")).put("sha256","first");
        JSONObject b=new JSONObject(a.toString()).put("id","tt2").put("year","2026").put("providerIds",new JSONArray().put("B"));
        JSONArray rows=new JSONArray().put(a).put(b);
        assertNull(RegionalPortraits.match(rows,"prime","","Same","movie",""));
        assertNull(RegionalPortraits.match(rows,"prime","","Same","","1990"));
        assertNull(RegionalPortraits.match(rows,"netflix","A","Same","movie",""));
        assertNull(RegionalPortraits.match(rows,"prime","C","Same","movie","1990"));
        assertSame(a,RegionalPortraits.match(rows,"prime","A","Localized title","movie",""));
        assertNull(RegionalPortraits.match(rows,"prime","A","Same","movie","2026"));
        assertSame(b,RegionalPortraits.match(rows,"prime","","Same","movie","2026"));
        b.remove("sha256");
        assertNull(RegionalPortraits.match(rows,"prime","","Same","movie",""));
        assertNull(RegionalPortraits.match(rows,"prime","","Same","movie","2026"));
        b.put("year","");
        assertNull(RegionalPortraits.match(rows,"prime","","Same","movie","1990"));
    }
    @Test public void establishedFinalSeasonCanDisambiguateSeries() throws Exception {
        JSONObject older=new JSONObject().put("provider","prime").put("kind","tv").put("title","Example")
            .put("providerIds",new JSONArray()).put("finalSeason",1).put("sha256","old");
        JSONObject newer=new JSONObject(older.toString()).put("finalSeason",3).put("sha256","new");
        JSONArray rows=new JSONArray().put(older).put(newer);
        assertNull(RegionalPortraits.match(rows,"prime","","Example","tv","",1));
        assertSame(newer,RegionalPortraits.match(rows,"prime","","Example","tv","",2));
        older.remove("finalSeason");
        assertNull(RegionalPortraits.match(rows,"prime","","Example","tv","",2));
    }
    @Test public void fivePublicWorksResolveToCacheablePortraitsBeforeSnapshot() throws Exception {
        Context c=RuntimeEnvironment.getApplication();
        try(FileWriter out=new FileWriter(new File(c.getExternalFilesDir(null),"region.txt"))){out.write("IN");}
        List<Trending.Pick> picks=new ArrayList<>();
        String[] titles={"Dupahiya","The Super Mario Galaxy Movie","Adarsh Baal Vidyalaya","Gram Chikitsalay","Spider-Noir"};
        for(int i=0;i<titles.length;i++){
            Trending.Pick p=new Trending.Pick();
            p.title=titles[i];p.mediaKind=i==1?"movie":"tv";p.pkg=i==1?Cricket.HOTSTAR:Cricket.PRIME;
            p.progress=.4f;p.meta="";p.service="";picks.add(p);
        }
        // A non-matching local title still resolves by a verified provider ID.
        picks.get(0).providerContentId="0TMZ739WDSSD02I8AFC7XQ105B";
        picks.get(0).title="Localized provider title";
        AppleResumeCache.saveHome(c,picks,System.currentTimeMillis());
        File f=new File(c.getNoBackupFilesDir(),"home-watchnext.json");
        JSONArray saved=new JSONObject(new String(java.nio.file.Files.readAllBytes(f.toPath()),"UTF-8")).getJSONArray("items");
        assertEquals(5,saved.length());
        for(int i=0;i<5;i++){
            JSONObject row=saved.getJSONObject(i);
            File disk=new File(c.getExternalFilesDir(null),row.getString("poster"));
            assertTrue(titles[i],ArtworkAssets.portrait(disk));assertEquals(.4,row.getDouble("progress"),.001);
        }
    }
}

package com.sweepmytv.launcher;

import static org.junit.Assert.*;
import android.content.Context;
import android.graphics.Bitmap;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=29)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ImdbPostersTest {
    private static String url(String id) { return "https://image.tmdb.org/t/p/w780/"+id+".jpg"; }

    private static void write(File target, int w, int h) throws IOException {
        target.getParentFile().mkdirs();
        Bitmap bitmap=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        try (FileOutputStream stream=new FileOutputStream(target)) {
            assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG,85,stream));
        } finally { bitmap.recycle(); }
    }

    @Test public void usesSamePosterPathForChartOnly() {
        Trending.Pick p=new Trending.Pick();
        p.tab=ImdbTopRated.KEY;
        p.posterPath="https://image.tmdb.org/t/p/w342/selected.jpg";
        assertEquals(url("selected"),ImdbPosters.source(p));
        p.tab=Trending.TRENDING;assertNull(ImdbPosters.source(p));
        p.tab=ImdbTopRated.KEY;p.posterPath="https://other.example/t/p/w780/selected.jpg";
        assertNull(ImdbPosters.source(p));
    }

    @Test public void immediatePreviewUpgradesAndReusesCachedSourceAcrossSizes() throws Exception {
        Context c=RuntimeEnvironment.getApplication();
        File small=new File(c.getCacheDir(),"small.jpg");
        write(small,200,300);
        AtomicInteger calls=new AtomicInteger();
        ImdbPosters.Download loader=(url,file,limit)->{calls.incrementAndGet();write(file,780,1170);};
        assertEquals(small,ImdbPosters.resolve(c,url("example"),small,180,loader));
        File sharp=ImdbPosters.resolve(c,url("example"),small,302,loader);
        assertArrayEquals(new int[]{780,1170},ArtworkAssets.size(sharp));
        assertEquals(sharp,ImdbPosters.resolve(c,url("example"),small,480,loader));
        assertEquals(1,calls.get());
        File shared=new File(c.getExternalFilesDir(null),"trending/sweep/"+ArtworkAssets.hash(url("shared"))+".jpg");
        write(shared,780,1170);
        assertEquals(shared,ImdbPosters.resolve(c,url("shared"),small,480,loader));
        assertEquals(1,calls.get());
    }

    @Test public void unsuitableOrFailedUpgradeLeavesPreviewIntact() throws Exception {
        Context c=RuntimeEnvironment.getApplication();
        File small=new File(c.getCacheDir(),"preview.jpg");write(small,200,300);
        AtomicInteger calls=new AtomicInteger();
        ImdbPosters.Download wrong=(u,file,limit)->{calls.incrementAndGet();write(file,780,420);};
        assertNull(ImdbPosters.resolve(c,url("wide"),small,302,wrong));
        assertNull(ImdbPosters.resolve(c,url("wide"),small,302,wrong));
        assertEquals(1,calls.get());assertTrue(ArtworkAssets.portrait(small));
    }
}

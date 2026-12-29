package com.sweepmytv.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import java.io.File;
import java.util.*;

/** Only manages Sweep-owned, content-addressed files. Never touches provider data or user images. */
final class CatalogStorage {
    static final long BUDGET=112L<<20, RESERVE=128L<<20;
    static boolean room(Context c) {
        File root=c.getExternalFilesDir(null);
        return root!=null && root.getUsableSpace()>RESERVE+(12L<<20);
    }
    private static final android.util.LruCache<String,Boolean> validated = new android.util.LruCache<>(512);
    // Called only on background artwork workers, never while binding or scrolling a card.
    static boolean usable(File file,boolean portrait) {
        if (file==null || !file.isFile()) return false;
        if (!(portrait ? ArtworkAssets.portrait(file) : ArtworkAssets.landscape(file))) return false;
        String key=file.getPath()+":"+file.length()+":"+file.lastModified();
        if (validated.get(key)!=null) return true;
        if (!decodable(file)) return false;
        validated.put(key,true);
        return true;
    }
    static boolean decodable(File file) {
        int[] size=ArtworkAssets.size(file);
        if (size[0]<64 || size[1]<64 || (long)size[0]*size[1]>20000000) return false;
        BitmapFactory.Options options=new BitmapFactory.Options();
        while (Math.max(size[0],size[1])/optionsSample(options)>192)
            options.inSampleSize=optionsSample(options)*2;
        Bitmap sample=BitmapFactory.decodeFile(file.getPath(),options);
        if (sample==null) return false;
        sample.recycle();
        return true;
    }
    private static int optionsSample(BitmapFactory.Options options) {
        return Math.max(1,options.inSampleSize);
    }
    static void trim(Context context,List<Trending.Pick> picks) {
        File root=context.getExternalFilesDir(null);
        if (root==null) return;
        Set<File> pinned=new HashSet<>();
        for (int i=0;i<Math.min(20,picks.size());i++) {
            Trending.Pick pick=picks.get(i);
            pinned.add(pick.poster);pinned.add(pick.image);
        }
        for (Trending.Pick resume:AppleResumeCache.restoreHome(context,System.currentTimeMillis())) {
            pinned.add(resume.poster);
            pinned.add(resume.image);
            pinned.add(resume.resumeBanner);
        }
        trimFiles(managedFiles(root),pinned,BUDGET,Math.max(0,RESERVE-root.getUsableSpace()));
    }
    private static List<File> managedFiles(File root) {
        List<File> files=new ArrayList<>();
        for (String path:List.of("trending/sweep","trending/sweep/alternates","recent/regional-portraits")) {
            File[] group=new File(root,path).listFiles((dir,name)->name.matches("[a-f0-9]{64}[.]jpg"));
            if (group!=null) Collections.addAll(files,group);
        }
        return files;
    }
    // Optional downloads may use spare space but must never displace a primary.
    static void trimAlternates(Context context, File directory) {
        File root=context.getExternalFilesDir(null);
        if (root==null) return;
        long available=BUDGET;
        List<File> optional=new ArrayList<>();
        for (File file:managedFiles(root)) {
            if (directory.equals(file.getParentFile())) optional.add(file);
            else available-=file.length();
        }
        trimFiles(optional,Collections.emptySet(),Math.max(0,available),0);
    }
    static void trimFiles(List<File> files,Set<File> pinned,long budget,long reclaim) {
        long bytes=0;
        for(File f:files) bytes+=f.length();
        long excess=Math.max(reclaim,bytes-budget);
        if(excess<=0) return;
        files.sort(Comparator.comparingLong(File::lastModified));
        for(File f:files) {
            if(excess<=0) break;
            if(pinned.contains(f)) continue;
            long size=f.length();
            if(f.delete()) excess-=size;
        }
    }
    private CatalogStorage() {}
}

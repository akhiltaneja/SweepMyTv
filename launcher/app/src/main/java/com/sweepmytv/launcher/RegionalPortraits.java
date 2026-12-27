package com.sweepmytv.launcher;

import android.content.Context;
import android.net.Uri;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import android.content.SharedPreferences;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** All devices in the region fetch identical bytes. Resume identities never leave this matcher. */
final class RegionalPortraits {
    private static final int LIMIT = 24 * 1024 * 1024;
    private static final String ASSET = "portraits/IN.zip";
    private static long nextAttempt;
    private RegionalPortraits() {}

    private static File pack(Context c) { return new File(c.getFilesDir(),"regional-covers-v1-IN.zip"); }
    static void copy(InputStream in, OutputStream out, int limit) throws IOException {
        byte[] buffer = new byte[16384];
        int total = 0, n;
        while ((n = in.read(buffer)) != -1) {
            total += n;
            if (total > limit) throw new IOException("Portrait limit exceeded");
            out.write(buffer,0,n);
        }
    }
    private static JSONArray rows(ZipFile zip) throws Exception {
        ZipEntry entry = zip.getEntry("index.json");
        if (entry == null || entry.getSize() > 2*1024*1024) throw new IOException("Missing index");
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (InputStream in = zip.getInputStream(entry)) { copy(in, bytes, 2*1024*1024); }
        JSONObject index = new JSONObject(bytes.toString("UTF-8"));
        if (index.getInt("version") != 1 || !"IN".equals(index.getString("region"))) throw new IOException("Unsupported index");
        return index.getJSONArray("titles");
    }
    private static void replace(InputStream input,File target) throws Exception {
        File temp = File.createTempFile("portraits-", ".part",target.getParentFile());
        try {
            try (OutputStream out = new FileOutputStream(temp)) { copy(input,out,LIMIT); }
            try (ZipFile zip = new ZipFile(temp)) {
                JSONArray records = rows(zip);
                if (records.length()==0) throw new IOException("Empty index");
                for(int i=0;i<records.length();i++) {
                    JSONObject r=records.getJSONObject(i);
                    if(r.has("sha256") && zip.getEntry(r.getString("sha256")+".jpg")==null) throw new IOException("Incomplete pack");
                    JSONObject banner=r.optJSONObject("banner");
                    if(banner!=null && zip.getEntry(banner.getString("sha256")+".jpg")==null) throw new IOException("Incomplete banner pack");
                }
            }
            synchronized(RegionalPortraits.class) {
                Files.move(temp.toPath(),target.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
            }
        } finally { temp.delete(); }
    }
    static void scheduleRefresh(Context c,String region,Runnable changed) {
        if (!"IN".equals(region)) return;
        synchronized (RegionalPortraits.class) {
            long now=System.currentTimeMillis();
            long last = c.getSharedPreferences("portrait-index",0).getLong("checked",0);
            if(now<nextAttempt || (pack(c).isFile() && now>=last && now-last<6*3600_000L)) return;
            nextAttempt=now+30*60_000L;
        }
        new Thread(() -> refresh(c.getApplicationContext(),changed), "Sweep portrait index").start();
    }
    private static void refresh(Context c,Runnable changed) {
        HttpURLConnection http=null;
        try {
            File target=pack(c);
            http=(HttpURLConnection)new URL(BuildConfig.MANAGED_CATALOG_BASE+"/"+ASSET).openConnection();
            http.setConnectTimeout(4000); http.setReadTimeout(10000); http.setInstanceFollowRedirects(false);
            SharedPreferences prefs=c.getSharedPreferences("portrait-index",0);
            if (target.isFile()) {
                String etag=prefs.getString("etag","");
                if(!etag.isEmpty()) http.setRequestProperty("If-None-Match",etag);
                else http.setIfModifiedSince(prefs.getLong("modified",0));
            }
            int status=http.getResponseCode();
            if(status==200) {
                try(InputStream in=http.getInputStream()){replace(in,target);}
                prefs.edit().putLong("modified",http.getLastModified()).putString("etag",http.getHeaderField("ETag")).apply();
            } else if(status!=304) return;
            prefs.edit().putLong("checked",System.currentTimeMillis()).apply();
            synchronized (RegionalPortraits.class) {nextAttempt=System.currentTimeMillis()+6*3600_000L;}
            if(status==200) changed.run();
        } catch(Exception unavailable) { /* Keep the last complete pack. */ }
        finally {if(http!=null)http.disconnect();}
    }
    static String providerId(String provider,String intent) {
        if(intent==null)return "";
        try {
            Uri u=android.content.Intent.parseUri(intent,0).getData();
            if(u==null)return "";
            String host=u.getHost(), path=u.getPath(), id=u.getLastPathSegment();
            if(host==null||path==null)return "";
            if("prime".equals(provider) && "app.primevideo.com".equals(host) && "/detail".equals(path))
                return validId(u.getQueryParameter("gti"),"[A-Z0-9]{10,26}");
            if("prime".equals(provider) && ("www.primevideo.com".equals(host)||"primevideo.com".equals(host)) && path.contains("/detail/"))return validId(id,"[A-Z0-9]{10,26}");
            if("netflix".equals(provider) && ("www.netflix.com".equals(host)||"netflix.com".equals(host)) && path.matches("/(?:[a-z]{2}/)?title/[0-9]+/?"))return validId(id,"[0-9]+");
            if("jiohotstar".equals(provider) && ("www.hotstar.com".equals(host)||"www.jiohotstar.com".equals(host)) && path.matches("/(?:in/)?(?:movies|shows)/.+/[0-9]+/?"))return validId(id,"[0-9]+");
            if("apple-tv-plus".equals(provider) && "tv.apple.com".equals(host))return validId(id,"umc[.]cmc[.][a-z0-9]+");
            if("sony-liv".equals(provider) && "www.sonyliv.com".equals(host) && path.matches("/(?:movies|shows)/.+-[0-9]+/?"))return id.substring(id.lastIndexOf('-')+1);
            if("zee5".equals(provider) && "www.zee5.com".equals(host) && path.contains("/details/"))return validId(id,"[0-9]+-[0-9A-Za-z-]+");
        } catch(Exception ignored) {}
        return "";
    }
    private static String validId(String value,String pattern){return value!=null&&value.matches(pattern)?value:"";}
    static JSONObject match(JSONArray library,String provider,String id,String title,String kind,String year) throws Exception {
        return match(library,provider,id,title,kind,year,0);
    }
    static JSONObject match(JSONArray library,String provider,String id,String title,String kind,String year,int season) throws Exception {
        return new Library(library).match(provider,id,title,kind,year,season);
    }

    // Keep all rows (including those lacking art) in each bucket to detect collisions.
    private static final class Library {
        final Map<String,List<JSONObject>> ids=new HashMap<>(), titles=new HashMap<>();
        Library(JSONArray records) throws Exception {
            for(int i=0;i<records.length();i++) {
                JSONObject row=records.getJSONObject(i);
                String prefix=row.getString("provider")+"\n";
                String name=TitleArtwork.normalize(row.getString("title"));
                titles.computeIfAbsent(prefix+name,k->new ArrayList<>()).add(row);
                JSONArray aliases=row.getJSONArray("providerIds");
                for(int j=0;j<aliases.length();j++) {
                    ids.computeIfAbsent(prefix+aliases.getString(j),k->new ArrayList<>()).add(row);
                }
            }
        }

        JSONObject match(String provider,String id,String title,String kind,String year,int season) {
            String prefix=provider+"\n";
            List<JSONObject> choices;
            if(id.isEmpty()) {
                String name=TitleArtwork.normalize(title);
                if(kind.isEmpty() || name.isEmpty())return null;
                choices=titles.get(prefix+name);
            } else choices=ids.get(prefix+id);
            if(choices==null)return null;
            JSONObject found=null;
            for(JSONObject row:choices) {
                if(!kind.isEmpty() && !kind.equals(row.optString("kind")))continue;
                if(season>0 && row.has("finalSeason") && season>row.optInt("finalSeason"))continue;
                String rowYear=row.optString("year");
                if(!year.isEmpty() && !rowYear.isEmpty() && !year.equals(rowYear))continue;
                if(found!=null)return null;
                found=row;
            }
            return found!=null && (found.has("sha256") || found.optJSONObject("banner")!=null) ? found : null;
        }

        boolean compatibleLegacy(String provider,String title,String url) {
            List<JSONObject> choices=titles.getOrDefault(provider+"\n"+TitleArtwork.normalize(title),Collections.emptyList());
            String expected=null;
            for(JSONObject row:choices) {
                if(!"tv".equals(row.optString("kind")))continue;
                if(expected!=null)return false;
                expected=row.optString("id");
            }
            return expected==null || url.endsWith("/"+expected+"/img");
        }
    }

    private static Library cachedLibrary;
    private static long cachedIndexCrc, cachedIndexSize;

    private static synchronized Library library(ZipFile zip) throws Exception {
        ZipEntry index=zip.getEntry("index.json");
        if(index==null)throw new IOException("Missing index");
        if(cachedLibrary==null || index.getCrc()!=cachedIndexCrc || index.getSize()!=cachedIndexSize) {
            cachedLibrary=new Library(rows(zip));
            cachedIndexCrc=index.getCrc();
            cachedIndexSize=index.getSize();
        }
        return cachedLibrary;
    }

    private record ResumeKey(String provider, String id, String kind, String year, int season) {
        JSONObject match(Library library, String title) {
            return library.match(provider, id, title, kind, year, season);
        }
    }

    private static ResumeKey resumeKey(Library library, Trending.Pick pick) {
        String provider = ManagedCatalog.providerForPackage(pick.pkg);
        if (provider.isEmpty()) return null;
        ContinueOptions.Episode episode = ContinueOptions.episode(pick);
        String kind = pick.mediaKind.isEmpty() && episode != null ? "tv" : pick.mediaKind;
        String year = validId(pick.year, "[0-9]{4}");
        if (year.isEmpty() && "movie".equals(kind) && pick.releaseDate != null
                && pick.releaseDate.matches("[0-9]{4}.*")) year = pick.releaseDate.substring(0, 4);
        String id = providerId(provider, pick.intentUri);
        String content = pick.providerContentId;
        if (!content.isEmpty() && library.ids.containsKey(provider + "\n" + content)) {
            if (!id.isEmpty() && !id.equals(content)) return null;
            id = content;
        }
        return new ResumeKey(provider, id, kind, year, episode == null ? 0 : episode.season);
    }

    /** Reuse small verified local images before a large network poster arrives. */
    static void previews(Context c,List<Trending.Pick> picks) {
        if (picks.isEmpty() || !CatalogStorage.room(c)) return;
        File pack=pack(c);
        if (!pack.isFile()) return; // Never block first paint on extracting the starter.
        File dir=new File(c.getExternalFilesDir(null),"recent/regional-portraits");
        if (!dir.isDirectory() && !dir.mkdirs()) return;
        try (ZipFile zip=new ZipFile(pack)) {
            Library lib=library(zip);
            for (Trending.Pick p:picks) {
                if (!p.sweep || ArtworkAssets.portrait(p.poster) || p.externalId.isEmpty()) continue;
                String provider=ManagedCatalog.providerForPackage(p.pkg);
                JSONObject row=lib.match(provider,providerId(provider,p.intentUri),p.title,p.kind,p.year,0);
                if (row==null || !p.externalId.equals(row.optString("id"))) continue;
                File preview=unpack(zip,dir,row,true);
                if (preview!=null) p.poster=preview;
            }
        } catch (Exception ignored) { /* Normal network loading is independent. */ }
    }

    static void fill(Context c,java.util.List<Trending.Pick> picks) {
        if(picks.isEmpty() || !"IN".equals(Region.country(c)) || !"sweep".equals(Keys.catalogEngine(c)))return;
        List<Trending.Pick> missing=new ArrayList<>();
        for (Trending.Pick p : picks) {
            if (ManagedCatalog.providerForPackage(p.pkg).isEmpty()) continue;
            // For an unavailable pack allow only an exact, locally cached provider ID.
            p.regionalPortraitChecked=true;
            p.allowExactCachedCover=true;
            if(!ArtworkAssets.portrait(p.poster) && ArtworkAssets.portrait(p.image))p.poster=p.image;
            if(!ArtworkAssets.portrait(p.poster) || !ArtworkAssets.landscape(p.image))missing.add(p);
        }
        if(missing.isEmpty())return;
        try {
            File target=localPack(c);
            try(ZipFile zip=new ZipFile(target)){
                Library library=library(zip);
                File dir=new File(c.getExternalFilesDir(null),"recent/regional-portraits");
                dir.mkdirs();
                for(Trending.Pick p:missing){
                    ResumeKey key = resumeKey(library, p);
                    if (key == null) { p.allowExactCachedCover=false; continue; }
                    if (!key.id().isEmpty() && library.ids.containsKey(key.provider()+"\n"+key.id())) {
                        p.allowExactCachedCover=false; // A conflicting or ambiguous in-pack ID is final.
                    }
                    JSONObject row = key.match(library, p.title);
                    // Carry forward a previously verified .170 portrait only when no catalogue
                    // identity competes with it. This reads the old cache without network I/O.
                    if(row==null && key.id().isEmpty() && "tv".equals(key.kind()) ) {
                        String legacy=TitleArtwork.verifiedPosterUrl(p);
                        if(legacy!=null && library.compatibleLegacy(key.provider(),p.title,legacy)) {
                            File root=ArtworkAssets.dir(c);
                            JSONObject cached=ArtworkAssets.read(new File(root,"url_"+ArtworkAssets.hash(legacy)+".json"));
                            File saved=ArtworkAssets.saved(root,cached.optString("file"));
                            if(ArtworkAssets.portrait(saved))p.poster=saved;
                        }
                    }
                    if(row==null)continue;
                    p.allowExactCachedCover=true;
                    if(!ArtworkAssets.portrait(p.poster) && row.has("sha256")) {
                        File poster=unpack(zip,dir,row,true);
                        if(poster!=null)p.poster=poster;
                    }
                    if(!ArtworkAssets.landscape(p.resumeBanner) && row.optJSONObject("banner")!=null) {
                        File banner=unpack(zip,dir,row.getJSONObject("banner"),false);
                        if(banner!=null){
                            p.resumeBanner=banner;
                            if(!ArtworkAssets.landscape(p.image))p.image=banner;
                        }
                    }
                }
            }
        }catch(Exception unavailable){ /* The native title and progress remain usable. */ }
    }

    static synchronized File localPack(Context context) throws Exception {
        File target=pack(context);
        if (!target.isFile()) {
            try (InputStream in=context.getAssets().open(ASSET)) { replace(in,target); }
            new File(context.getFilesDir(),"portraits-v1-IN.zip").delete();
        }
        return target;
    }

    static JSONObject chartPortrait(ZipFile zip, Trending.Pick movie) throws Exception {
        String provider = ManagedCatalog.providerForPackage(movie.pkg);
        String key = provider + "\n" + TitleArtwork.normalize(movie.title);
        for (JSONObject row : library(zip).titles.getOrDefault(key, Collections.emptyList())) {
            if (movie.externalId.equals(row.optString("id")) && movie.kind.equals(row.optString("kind"))
                    && row.has("sha256")) return row;
        }
        return null;
    }

    static File unpack(ZipFile zip, File dir, JSONObject asset, boolean portrait) {
        String digest=asset.optString("sha256");
        if(!digest.matches("[a-f0-9]{64}"))return null;
        File image=new File(dir,digest+".jpg");
        try {
            if(image.isFile() && !validSize(image,asset,portrait)) image.delete();
            if(!image.isFile()) {
                ZipEntry entry=zip.getEntry(image.getName());
                if(entry==null)return null;
                File temp=File.createTempFile("cover-", ".tmp",dir);
                try {
                    try(InputStream in=zip.getInputStream(entry); OutputStream out=new FileOutputStream(temp)) {
                        copy(in,out,256*1024);
                    }
                    if(!digest.equals(ArtworkAssets.fileHash(temp)) || !validSize(temp,asset,portrait))return null;
                    Files.move(temp.toPath(),image.toPath(),StandardCopyOption.REPLACE_EXISTING);
                } finally { temp.delete(); }
            }
            return validSize(image,asset,portrait)?image:null;
        } catch(IOException unavailable) {return null;}
    }

    private static boolean validSize(File file,JSONObject asset,boolean portrait) {
        int[] size=ArtworkAssets.size(file);
        return size[0]==asset.optInt("width") && size[1]==asset.optInt("height")
                && (portrait ? ArtworkAssets.portrait(file) : ArtworkAssets.landscape(file));
    }
}

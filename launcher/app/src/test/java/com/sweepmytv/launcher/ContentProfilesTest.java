package com.sweepmytv.launcher;

import static org.junit.Assert.*;
import android.content.Context;
import android.graphics.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.json.*;
import java.util.*;
import java.io.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=29) @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
public class ContentProfilesTest {
    @Test public void resumeLanguagesUseExactProviderTitlesAndOriginalMetadata() throws Exception {
        Context context = RuntimeEnvironment.getApplication();
        Trending.Pick modernFamily = title("Modern Family", Cricket.HOTSTAR, "watchnext", "", 1);
        Trending.Pick hindi = title("Hindi series", Cricket.PRIME, "recent", "", 2);
        Trending.Pick ambiguous = title("Same name", Cricket.PRIME, "recent", "", 3);
        new TitleLanguages(List.of(
                title("Hindi series", Cricket.PRIME, "tv", "hi", 101),
                title("Modern Family", Cricket.PRIME, "tv", "hi", 102),
                title("Same name", Cricket.PRIME, "movie", "hi", 103),
                title("Same name", Cricket.PRIME, "tv", "en", 104)))
                .resolveCached(context, List.of(modernFamily, hindi, ambiguous));
        assertEquals("hi", hindi.lang);
        assertEquals("", modernFamily.lang);
        assertEquals("", ambiguous.lang);
        modernFamily.mediaKind = "tv";
        TitleLanguages.resolveMissing(context, List.of(modernFamily), path -> new JSONObject().put(
                "results", new JSONArray().put(new JSONObject().put("id", 1421).put("name", "Modern Family")
                        .put("media_type", "tv").put("original_language", "en"))));
        assertEquals("en", modernFamily.lang);
        assertFalse(ContinueOptions.languageAllowed(Set.of("hi"), modernFamily));
        modernFamily.lang = "";
        new TitleLanguages(List.of()).resolveCached(context, List.of(modernFamily));
        assertEquals("en", modernFamily.lang);
    }

    private static Trending.Pick title(String name, String pkg, String kind, String language, int id) {
        Trending.Pick pick = new Trending.Pick();
        pick.title = name;
        pick.pkg = pkg;
        pick.kind = kind;
        pick.lang = language;
        pick.id = id;
        return pick;
    }

    @Test public void originalLanguageIsStrictAndUnknownNeverFallsBackToEnglish(){
        List<Trending.Pick> all=new ArrayList<>();for(String language:new String[]{"en","hi","ta","","en"}){Trending.Pick p=new Trending.Pick();p.lang=language;all.add(p);}
        assertEquals(2,ContentLanguages.filter(all,Set.of("en")).size());assertEquals(1,ContentLanguages.filter(all,Set.of("hi")).size());assertEquals(3,ContentLanguages.filter(all,Set.of("en","hi")).size());assertEquals(5,ContentLanguages.filter(all,Collections.emptySet()).size());
    }
    @Test public void providerRecommendationsAreFilteredWithoutChangingSavedRows(){
        Channels.Channel app=new Channels.Channel();app.key="provider";for(String lang:new String[]{"en","hi",""}){Trending.Pick p=new Trending.Pick();p.lang=lang;app.items.add(p);}
        List<Channels.Channel> filtered=ContentLanguages.channels(List.of(app),Set.of("hi"));
        assertEquals(1,filtered.size());assertEquals(1,filtered.get(0).items.size());assertEquals("hi",filtered.get(0).items.get(0).lang);assertEquals(3,app.items.size());
        assertTrue(ContentLanguages.channels(List.of(app),Set.of("ta")).isEmpty());
    }

    @Test public void appPublishedCardsUseCatalogLanguageForTheSameProviderAndFilmEdition() {
        Channels.Channel app = new Channels.Channel();
        app.key = Cricket.HOTSTAR + "|Top Picks For You";
        Trending.Pick published = title("Same name", Cricket.HOTSTAR, "channel", "", 1);
        published.mediaKind = "movie";
        published.releaseDate = "2024-06-20";
        Trending.Pick recentHindi = title("Same name", Cricket.HOTSTAR, "movie", "hi", 2);
        recentHindi.year = "2024";
        Trending.Pick earlierEnglish = title("Same name", Cricket.HOTSTAR, "movie", "en", 3);
        earlierEnglish.year = "2021";
        Trending.Pick unknown = title("Unverified pick", Cricket.HOTSTAR, "channel", "", 4);
        app.items.addAll(List.of(published, unknown));
        TitleLanguages metadata = new TitleLanguages(List.of(recentHindi, earlierEnglish));

        assertEquals(List.of(published), ContentLanguages.channels(List.of(app), Set.of("hi"),
                metadata::originalLanguage).get(0).items);
        assertTrue(ContentLanguages.channels(List.of(app), Set.of("en"), metadata::originalLanguage).isEmpty());
        assertEquals(List.of(published, unknown), ContentLanguages.channels(List.of(app), Set.of(),
                metadata::originalLanguage).get(0).items);
        assertEquals("", published.lang);
    }
    @Test public void weeklyTrendingHonoursHindiAndMixedSelections() throws Exception {
        JSONArray movies=new JSONArray();for(int i=0;i<3;i++)movies.put(new JSONObject().put("id",i+1).put("original_language",new String[]{"en","hi","ta"}[i]).put("backdrop_path","/x.jpg"));
        assertEquals("hi",Trending.weeklyInLanguages(movies,new JSONArray(),Set.of("hi")).get(0).getString("original_language"));assertEquals(2,Trending.weeklyInLanguages(movies,new JSONArray(),Set.of("en","ta")).size());
    }
    @Test public void cacheImmediatelyHonoursSelectionWithoutAnotherNetworkRefresh() throws Exception {
        Context c=RuntimeEnvironment.getApplication();Keys.write(c,Keys.TMDB,"fixture-not-a-real-key");
        Keys.setCatalogEngine(c, "tmdb");
        android.content.pm.PackageInfo info=new android.content.pm.PackageInfo();info.packageName="fixture.provider";Shadows.shadowOf(c.getPackageManager()).installPackage(info);
        File dir=new File(c.getExternalFilesDir(null),"trending");dir.mkdirs();new File(dir,"art.jpg").createNewFile();JSONArray picks=new JSONArray();
        for(String lang:new String[]{"en","hi","ta",""})picks.put(new JSONObject().put("id",picks.length()+1).put("kind","movie").put("title","Fixture").put("pkg",info.packageName).put("service","Fixture").put("image","art.jpg").put("lang",lang));
        try(FileWriter w=new FileWriter(new File(dir,"picks.json"))){w.write(picks.toString());}
        Trending trending=new Trending(c);trending.setLanguages(Set.of("hi"));assertEquals(1,trending.cached().size());assertEquals("hi",trending.cached().get(0).lang);trending.setLanguages(Set.of("en"));assertEquals("en",trending.cached().get(0).lang);trending.setLanguages(Collections.emptySet());assertEquals(4,trending.cached().size());
    }
    @Test public void localProfilesPersistDifferentAvatarsNamesAndLanguages(){
        Context c=RuntimeEnvironment.getApplication();Keys.write(c,HomeOptions.NAME,"Akhil");new Trending(c).setLanguages(Set.of("en"));String first=Profiles.active(c);int random=Profiles.avatar(c);
        assertTrue(random>=0&&random<Avatars.COUNT);assertEquals(random,Profiles.avatar(c));Profiles.avatar(c,3);Profiles.remember(c);
        String second=Profiles.add(c,"Second");assertTrue(Profiles.switchTo(c,second));assertEquals("Second",HomeOptions.name(c));Profiles.avatar(c,8);new Trending(c).setLanguages(Set.of("hi"));
        assertTrue(Profiles.switchTo(c,first));assertEquals("Akhil",HomeOptions.name(c));assertEquals(3,Profiles.avatar(c));assertEquals(Set.of("en"),ContentLanguages.selected(c));
        assertTrue(Profiles.switchTo(c,second));assertEquals(8,Profiles.avatar(c));assertEquals(Set.of("hi"),ContentLanguages.selected(c));assertFalse(Profiles.switchTo(c,"unknown"));
    }
    @Test public void eachProfileGetsOneDistinctRandomDefaultThatStaysSaved(){
        Context c=RuntimeEnvironment.getApplication();String original=Profiles.active(c);
        Map<String,Integer> assigned=new LinkedHashMap<>();assigned.put(original,Profiles.avatar(c));Set<Integer> used=new HashSet<>(assigned.values());
        for(int i=1;i<6;i++){
            String id=Profiles.add(c,"Person "+i);assertTrue(Profiles.switchTo(c,id));int avatar=Profiles.avatar(c);
            assertTrue(avatar>=0&&avatar<Avatars.COUNT);assertTrue("New profiles must not share default avatars",used.add(avatar));assigned.put(id,avatar);
        }
        for(Map.Entry<String,Integer> e:assigned.entrySet()){
            assertTrue(Profiles.switchTo(c,e.getKey()));assertEquals(e.getValue().intValue(),Profiles.avatar(c));assertEquals(e.getKey(),Profiles.active(c));
        }
        Profiles.switchTo(c,original);int old=Profiles.avatar(c);Profiles.randomizeAvatar(c);int next=Profiles.avatar(c);assertNotEquals(old,next);
        for(Map.Entry<String,Integer> e:assigned.entrySet())if(!e.getKey().equals(original)){
            assertNotEquals(e.getValue().intValue(),next);Profiles.switchTo(c,e.getKey());assertEquals(e.getValue().intValue(),Profiles.avatar(c));
        }
        Profiles.switchTo(c,original);assertEquals(next,Profiles.avatar(c));
        // Choosing a photo or avatar explicitly must not be overwritten on reopening.
        Profiles.avatar(c,-1);assertEquals(original,Profiles.active(c));assertEquals(-1,Profiles.avatar(c));
    }
    @Test public void bundledAvatarsDecodeSmallAndPhotoUploadBelongsToCapturedProfile(){
        Context c=RuntimeEnvironment.getApplication();for(int i=0;i<Avatars.COUNT;i++){Bitmap b=Avatars.preset(c,i);assertNotNull(b);assertTrue(b.getWidth()<=128);}
        String first=Profiles.active(c),second=Profiles.add(c,"Other");Profiles.switchTo(c,second);int otherAvatar=Profiles.avatar(c);
        Bitmap b=Bitmap.createBitmap(80,40,Bitmap.Config.ARGB_8888);b.eraseColor(Color.RED);ByteArrayOutputStream bytes=new ByteArrayOutputStream();b.compress(Bitmap.CompressFormat.PNG,100,bytes);
        assertFalse(Avatars.savePhoto(c,first,new byte[]{1,2,3}));assertTrue(Avatars.savePhoto(c,first,bytes.toByteArray()));assertEquals(otherAvatar,Profiles.avatar(c));
        Profiles.switchTo(c,first);assertEquals(-1,Profiles.avatar(c));assertEquals(512,BitmapFactory.decodeFile(Profiles.photo(c,first).getPath()).getWidth());assertNotNull(Avatars.active(c));
    }
    @Test public void phoneProfileUploadCropsSquareWhileWallpaperStaysLandscape() throws Exception {
        PhonePage.Listener listener=new PhonePage.Listener(){public void checking(){}public List<String> accept(Map<String,String> f){return Collections.emptyList();}public void closed(boolean expired){}};
        java.lang.reflect.Method form=PhonePage.class.getDeclaredMethod("photoForm");form.setAccessible(true);
        PhonePage page=new PhonePage(java.net.InetAddress.getLoopbackAddress(),true,"your profile picture",512,512,listener);
        try{String html=new String((byte[])form.invoke(page),java.nio.charset.StandardCharsets.UTF_8);assertTrue(html.contains("W=512,H=512"));assertFalse(html.contains("W=1920"));}finally{page.close();}
        PhonePage wallpaper=new PhonePage(java.net.InetAddress.getLoopbackAddress(),true,listener);
        try{String html=new String((byte[])form.invoke(wallpaper),java.nio.charset.StandardCharsets.UTF_8);assertTrue(html.contains("W=1920,H=1080"));}finally{wallpaper.close();}
    }
}

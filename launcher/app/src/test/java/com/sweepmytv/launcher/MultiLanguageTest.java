package com.sweepmytv.launcher;

import static org.junit.Assert.*;
import android.content.Context;
import org.json.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import java.io.File;
import java.util.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=29)
public class MultiLanguageTest {
    private Trending.Pick nativeTitle(String name) {
        Trending.Pick p=new Trending.Pick();p.title=name;p.pkg=Cricket.HOTSTAR;
        p.kind="watchnext";p.mediaKind="tv";p.lang="hi";return p;
    }
    @Test public void verifiedMultilingualOriginalSurvivesNativeCacheAndBothFilters() throws Exception {
        Context c=RuntimeEnvironment.getApplication();
        Trending.Pick p=nativeTitle("Koffee with Karan");
        TitleLanguages.resolveMissing(c,List.of(p),path -> path.startsWith("/search/")
            ? new JSONObject().put("results",new JSONArray().put(new JSONObject().put("id",14544)
                .put("name",p.title).put("media_type","tv").put("original_language","hi")))
            : new JSONObject().put("id",14544).put("original_language","hi")
                .put("languages",new JSONArray(List.of("en","hi"))));
        assertEquals("hi",p.lang);assertEquals(Set.of("hi","en"),p.languages);
        assertTrue(ContinueOptions.languageAllowed(Set.of("hi"),p));
        assertTrue(ContinueOptions.languageAllowed(Set.of("en"),p));
        assertFalse(ContinueOptions.languageAllowed(Set.of("ta"),p));
        Trending.Pick restored=nativeTitle(p.title);restored.lang="";
        new TitleLanguages(List.of()).resolveCached(c,List.of(restored));
        assertEquals("hi",restored.lang);assertEquals(p.languages,restored.languages);
    }
    @Test public void metadataNotTitleNameControlsTheRuleAndProviderRowsStayUnchanged() throws Exception {
        Trending.Pick p=nativeTitle("Another bilingual original");
        p.languages=ContentLanguages.read(new JSONArray(List.of("hi","en","xx","private",12)));
        Channels.Channel row=new Channels.Channel();row.items.add(p);
        assertEquals(List.of(p),ContentLanguages.channels(List.of(row),Set.of("en")).get(0).items);
        assertEquals(p.languages,Recommendations.copy(p,"",Recommendations.KEY).languages);
        p.languages=Set.of();assertTrue(ContentLanguages.channels(List.of(row),Set.of("en")).isEmpty());
        assertEquals(1,row.items.size());
        p.lang="";assertFalse(ContentLanguages.allows(Set.of("en"),p));
    }
    @Test public void hostedCatalogPreservesBothTagsAndRejectsNonLanguageValues() throws Exception {
        JSONObject title=new JSONObject().put("id","tt0445883").put("kind","tv")
            .put("title","Koffee with Karan").put("provider","jiohotstar").put("row","trending")
            .put("language","hi").put("languages",new JSONArray(List.of("en","hi","private")));
        Trending.Pick p=ManagedCatalog.parseSweep(new JSONObject().put("version",1).put("region","IN")
            .put("titles",new JSONArray().put(title)),"IN",new File("test-cache")).get(0);
        assertEquals("hi",p.lang);assertEquals(Set.of("en","hi"),p.languages);
        assertEquals(List.of(p),ContentLanguages.filter(List.of(p),Set.of("en")));
    }
    @Test public void dubbedMovieAudioDoesNotBecomeOriginalLanguage() throws Exception {
        Trending.Pick p=nativeTitle("An English film");p.mediaKind="movie";
        JSONObject metadata=TitleLanguages.lookupMetadata(p,path -> new JSONObject().put("results",new JSONArray()
            .put(new JSONObject().put("id",54321).put("title",p.title).put("media_type","movie")
                .put("original_language","en").put("spoken_languages",new JSONArray(List.of("hi","en"))))));
        assertEquals(Set.of("en"),ContentLanguages.read(metadata.getJSONArray("languages")));
    }
}

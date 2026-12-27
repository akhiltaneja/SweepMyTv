package com.sweepmytv.launcher;
import static org.junit.Assert.*;
import java.io.*;
import java.nio.file.*;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
@RunWith(RobolectricTestRunner.class) @Config(sdk=29)
public class LocalEngineReplayTest {
    @Rule public org.junit.rules.TemporaryFolder temp=new org.junit.rules.TemporaryFolder();
    @Test public void replay() throws Exception {
        String configured=System.getenv("SWEEP_FIXTURE_DIR");
        Assume.assumeTrue("Supply a staged regional catalogue for an offline replay",configured!=null);
        Path dir=Paths.get(configured);
        File target=temp.newFile("probe.zip");
        var replace=RegionalPortraits.class.getDeclaredMethod("replace",InputStream.class,File.class);
        replace.setAccessible(true);
        try(InputStream stream=Files.newInputStream(dir.resolve("portraits/IN.zip"))){replace.invoke(null,stream,target);}
        assertTrue(target.length()>1000000);
        assertEquals(ArtworkAssets.fileHash(dir.resolve("portraits/IN.zip").toFile()),ArtworkAssets.fileHash(target));
        long size=target.length();
        try{replace.invoke(null,new ByteArrayInputStream(new byte[]{1,2}),target);fail();}
        catch(java.lang.reflect.InvocationTargetException expected) { assertEquals(size,target.length()); }
        var obj=new JSONObject(new String(Files.readAllBytes(dir.resolve("IN.json"))));
        var picks=ManagedCatalog.parseSweep(obj,"IN",temp.getRoot());
        assertEquals(192,picks.size());
        for (var p:picks) {
            assertNotNull(p.intentUri);
            assertNotNull(p.posterPath);
        }
        var more=ManagedCatalog.parseExtra(Files.readAllBytes(dir.resolve("IN-more-v1.json")),
            obj.getString("moreSha256"),temp.getRoot());
        assertEquals(96,more.size());
        var full=new java.util.ArrayList<>(picks);
        full.addAll(more);
        for (var pool:java.util.List.of(picks,full)) {
            for (String language:new String[]{"hi","en","ta","te"}) {
                for (String profile:new String[]{"four","netflix","prime","sony-liv","jiohotstar","apple-tv-plus"}) {
                    var group=new java.util.ArrayList<>(ContentLanguages.filter(pool,java.util.Set.of(language)));
                    group.removeIf(p->{
                        String provider=ManagedCatalog.providerForPackage(p.pkg);
                        return !(profile.equals("four") ? java.util.Set.of("netflix","prime","sony-liv","jiohotstar").contains(provider)
                            : profile.equals(provider)) || !Recommendations.meetsImdbMinimum(p,6);
                    });
                    var distinct=new java.util.HashSet<String>();
                    long now=java.time.Instant.parse(obj.getString("publishedAt")).toEpochMilli();
                    for (int i=0;i<4;i++) {
                        var tabs=Recommendations.discovery(group,now,true);
                        var next=Recommendations.watchNext(group,java.util.List.of(),tabs,now);
                        var shown=new java.util.HashSet<String>();
                        for (var shelf:java.util.List.of(tabs.trending(),tabs.released(),next)) {
                            for (var p:shelf) {
                                assertTrue("Duplicate across discovery tabs",shown.add(p.externalId));
                                distinct.add(p.externalId);
                            }
                        }
                        if(i==0) System.out.print(pool.size()+" "+language+" "+profile+" pool="+group.size()+" trending="+tabs.trending().size()+" released="+tabs.released().size()+" next="+next.size());
                        now+=21600000L;
                    }
                    System.out.println(" distinct="+distinct.size());
                }
            }
        }
    }
}

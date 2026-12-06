package com.sweepmytv.launcher;

import android.content.Context;
import java.util.*;

/** Original title language, independent of the TV region and of dubbed audio availability. */
final class ContentLanguages {
    // App-published cards often omit original language. Apply a strict filter once a viewer chooses languages.
    static final String DEFAULT = "";
    static final List<String> AVAILABLE=Arrays.asList("en","hi","ta","te","pa","bn","mr","ml","kn","gu","ur","es","fr","de","it","pt","ja","ko","zh","cn","ar","tr","th","id","ru");
    static Set<String> selected(Context c){
        Set<String> out=new LinkedHashSet<>();
        for(String code:c.getSharedPreferences("trending",0).getString("languages",DEFAULT).split(","))if(!code.isEmpty())out.add(code);
        return out;
    }
    static boolean allows(Set<String> chosen,String language){return chosen.isEmpty()||chosen.contains(language==null?"":language);}
    static Set<String> read(org.json.JSONArray values) {
        Set<String> out = new LinkedHashSet<>();
        if (values != null) for (int i=0; i<Math.min(16, values.length()); i++) {
            String code=values.optString(i, "");
            if (code.matches("[a-z]{2}") && !code.equals("xx")) out.add(code);
        }
        return Collections.unmodifiableSet(out);
    }
    static boolean allows(Set<String> chosen, Trending.Pick pick) {
        return allows(chosen, pick.lang) || !Collections.disjoint(chosen, pick.languages);
    }
    static List<Trending.Pick> filter(List<Trending.Pick> input,Set<String> chosen){
        List<Trending.Pick> out=new ArrayList<>();for(Trending.Pick p:input)if(allows(chosen,p))out.add(p);return out;
    }
    /** Never mutate providers' saved rows: changing the preference can restore them. */
    static List<Channels.Channel> channels(List<Channels.Channel> input,Set<String> chosen){
        return channelsWithLanguages(input, chosen, pick -> {
            Set<String> codes=new LinkedHashSet<>(pick.languages); codes.add(pick.lang); return codes;
        });
    }

    static List<Channels.Channel> channels(List<Channels.Channel> input, Set<String> chosen,
                                           java.util.function.Function<Trending.Pick, String> originalLanguage) {
        return channelsWithLanguages(input, chosen, pick -> Collections.singleton(originalLanguage.apply(pick)));
    }

    static List<Channels.Channel> channelsWithLanguages(List<Channels.Channel> input, Set<String> chosen,
            java.util.function.Function<Trending.Pick, Set<String>> languages) {
        if(chosen.isEmpty())return new ArrayList<>(input);
        List<Channels.Channel> out=new ArrayList<>();
        for(Channels.Channel row:input){
            Channels.Channel copy=new Channels.Channel();copy.key=row.key;copy.pkg=row.pkg;copy.name=row.name;copy.title=row.title;copy.id=row.id;copy.shown=row.shown;
            for (Trending.Pick pick : row.items) {
                if (!Collections.disjoint(chosen, languages.apply(pick))) copy.items.add(pick);
            }
            copy.count=copy.items.size();if(!copy.items.isEmpty())out.add(copy);
        }
        return out;
    }
}

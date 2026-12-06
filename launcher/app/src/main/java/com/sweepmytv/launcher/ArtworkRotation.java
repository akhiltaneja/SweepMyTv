package com.sweepmytv.launcher;

import java.io.File;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

/** Device-local artwork variety. Selection never downloads images or changes the title's identity. */
final class ArtworkRotation {
    private static final long SALT = new java.security.SecureRandom().nextLong();
    private static long window = Long.MIN_VALUE;
    private static final Map<String, File> choices = new LinkedHashMap<>();

    static synchronized File choose(String identity, File primary, File alternate, boolean portrait, long now) {
        long next = Recommendations.window(now);
        if (window != next) { choices.clear(); window = next; }
        if (alternate == null) return primary;
        String key = identity + ':' + portrait + ':' + primary + ':' + alternate;
        if (choices.containsKey(key)) {
            File chosen = choices.get(key);
            return chosen != null && chosen.isFile() ? chosen : primary;
        }
        boolean usable = portrait ? ArtworkAssets.portrait(alternate) : ArtworkAssets.landscape(alternate);
        File chosen = usable && (primary == null || !primary.isFile()
                || alternateFirst(identity, SALT, next)) ? alternate : primary;
        if (choices.size() >= 1024) choices.remove(choices.keySet().iterator().next());
        choices.put(key, chosen);
        return chosen;
    }

    static boolean alternateFirst(String identity, long salt, long window) {
        return ((identity.hashCode() ^ salt) + window & 1L) != 0;
    }

    /** A separate optional-image budget cannot evict primary artwork. */
    static void prune(File directory) {
        File[] files = directory.listFiles((dir, name) -> name.matches("[a-f0-9]+\\.jpg"));
        if (files == null) return;
        Arrays.sort(files, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        long bytes = 0;
        for (int i = 0; i < files.length; i++) {
            bytes += files[i].length();
            if (i >= 128 || bytes > 48L * 1024 * 1024) files[i].delete();
        }
    }

    private ArtworkRotation() { }
}

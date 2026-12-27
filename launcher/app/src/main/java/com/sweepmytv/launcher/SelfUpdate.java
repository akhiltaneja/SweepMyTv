package com.sweepmytv.launcher;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Only published builds from the official Sweep TV repository enter the update channel. */
final class SelfUpdate {
    private static final String RELEASES = "https://api.github.com/repos/akhiltaneja/SweepMyTv/releases?per_page=20";
    private static final Pattern VERSION = Pattern.compile("v?(\\d{1,6})\\.(\\d{1,6})\\.(\\d{1,6})-sweep\\.(\\d{1,6})");
    private static final int MAX_RESPONSE_BYTES = 256 * 1024;

    private SelfUpdate() {}
    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("sweep_release_channel", Context.MODE_PRIVATE);
    }

    static final String DOWNLOAD = "https://github.com/akhiltaneja/SweepMyTv/releases/download/";
    static final long MAX_APK_BYTES = 128L * 1024 * 1024;
    private static final long HOUR = 60L * 60 * 1000;
    private static boolean fetching;

    static String installed(Context c) {
        try { return c.getPackageManager().getPackageInfo(c.getPackageName(),0).versionName; }
        catch(PackageManager.NameNotFoundException ignored) { return ""; }
    }

    static String checkPublished(Context context) {
        synchronized (SelfUpdate.class) {
            if (fetching) return "Checking for updates…";
            fetching = true;
        }
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(RELEASES).openConnection();
            connection.setConnectTimeout(5000);
            connection.setReadTimeout(5000);
            connection.setInstanceFollowRedirects(false);
            connection.setRequestProperty("Accept", "application/vnd.github+json");
            connection.setRequestProperty("User-Agent", "Sweep-TV");
            if (connection.getResponseCode() != HttpURLConnection.HTTP_OK) {
                return "Release check unavailable. Press OK to try again.";
            }
            try (InputStream input = connection.getInputStream()) {
                ByteArrayOutputStream response = new ByteArrayOutputStream();
                byte[] buffer = new byte[4096];
                int count;
                while ((count = input.read(buffer)) != -1) {
                    if (response.size() + count > MAX_RESPONSE_BYTES) throw new IOException("Release list too large");
                    response.write(buffer, 0, count);
                }
                return remember(context, new JSONArray(response.toString(StandardCharsets.UTF_8.name())));
            }
        } catch (IOException | org.json.JSONException ignored) {
            return "Release check unavailable. Press OK to try again.";
        } finally {
            if (connection != null) connection.disconnect();
            synchronized (SelfUpdate.class) { fetching = false; }
        }
    }

    static String releaseStatus(String installed, JSONArray releases) {
        Matcher current = VERSION.matcher(installed);
        if (!current.matches()) return "Installed version unavailable";
        JSONObject best = latestRelease(releases);
        if (best == null) return "No Sweep TV releases published";
        Matcher latest = VERSION.matcher(best.optString("tag_name"));
        latest.matches();
        int comparison = compare(latest, current);
        String label = latest.group().replaceFirst("^v", "");
        if (comparison > 0) return "Update available · " + label;
        if (comparison < 0) return "Installed build is newer than the published release · " + label;
        return "Up to date · " + label;
    }

    private static JSONObject latestRelease(JSONArray releases) {
        Matcher latest = null;
        JSONObject best = null;
        for (int i = 0; i < releases.length(); i++) {
            JSONObject release = releases.optJSONObject(i);
            if (release == null || release.optBoolean("draft", true) || release.isNull("published_at")
                    || release.optString("published_at").isEmpty()) continue;
            Matcher candidate = VERSION.matcher(release.optString("tag_name"));
            if (candidate.matches() && (latest == null || compare(candidate, latest) > 0)) {
                latest = candidate;
                best = release;
            }
        }
        return best;
    }

    static String remember(Context c, JSONArray releases) {
        String current = installed(c);
        String status = releaseStatus(current, releases);
        JSONObject best = latestRelease(releases);
        SharedPreferences.Editor editor = prefs(c).edit().remove("tag").remove("digest").remove("bytes");
        if (best != null && newer(best.optString("tag_name"), current)) {
            String tag = best.optString("tag_name");
            String availableStatus = status;
            status = "Release download unavailable. Check again later.";
            JSONArray assets = best.optJSONArray("assets");
            for (int i = 0; assets != null && i < assets.length(); i++) {
                JSONObject asset = assets.optJSONObject(i);
                if (asset == null || !"sweep-tv.apk".equals(asset.optString("name"))) continue;
                long size = asset.optLong("size");
                String digest = asset.optString("digest");
                if (size > 0 && size <= MAX_APK_BYTES && digest.matches("sha256:[0-9a-f]{64}")
                        && (DOWNLOAD + tag + "/sweep-tv.apk").equals(asset.optString("browser_download_url"))) {
                    status = availableStatus;
                    editor.putString("tag", tag).putString("digest", digest.substring(7)).putLong("bytes", size);
                    break;
                }
            }
        }
        editor.putLong("checked", System.currentTimeMillis()).apply();
        return status;
    }

    private static boolean newer(String tag, String installed) {
        Matcher candidate = VERSION.matcher(tag);
        Matcher current = VERSION.matcher(installed);
        return candidate.matches() && current.matches() && compare(candidate, current) > 0;
    }

    private static int compare(Matcher first, Matcher second) {
        for (int part = 1; part <= 4; part++) {
            int order = Integer.compare(Integer.parseInt(first.group(part)), Integer.parseInt(second.group(part)));
            if (order != 0) return order;
        }
        return 0;
    }
    static String available(Context c) {
        String tag = prefs(c).getString("tag", "");
        return !tag.isEmpty() && newer(tag, installed(c)) ? tag.replaceFirst("^v", "") : null;
    }

    // A release may be pulled or replaced. Keep stale offers out of unattended
    // installs and reminders until a successful refresh confirms the asset.
    static boolean fresh(SharedPreferences prefs, long now) {
        long checked = prefs.getLong("checked", 0);
        return checked > 0 && now >= checked && now - checked < 6 * HOUR;
    }

    static boolean promptDue(SharedPreferences prefs, String version, long now) {
        if (version == null || !fresh(prefs, now)) return false;
        long shown = prefs.getLong("prompt_time", 0);
        return !version.equals(prefs.getString("prompt_version", ""))
                || now < shown || now - shown >= 24 * HOUR;
    }

    static void prompted(SharedPreferences prefs, String version, long now) {
        prefs.edit().putString("prompt_version", version).putLong("prompt_time", now).apply();
    }

    static boolean checkIfStale(Context c) {
        long now = System.currentTimeMillis();
        SharedPreferences prefs = prefs(c);
        long sinceAttempt = now - prefs.getLong("attempt", 0);
        if (fresh(prefs, now) || (sinceAttempt >= 0 && sinceAttempt < HOUR / 4)) return false;
        prefs.edit().putLong("attempt", now).apply();
        String previous = available(c);
        checkPublished(c);
        String next = available(c);
        return next != null && !next.equals(previous);
    }
}

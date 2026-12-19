package com.sweepmytv.launcher;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.widget.Toast;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.ref.WeakReference;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/** Stages only verified in-place updates. Android decides whether confirmation is required. */
public final class SweepInstaller extends BroadcastReceiver {
    private static final Executor WORKER = Executors.newSingleThreadExecutor();
    private static WeakReference<Activity> requester = new WeakReference<>(null);
    private static Intent confirmation;
    private static boolean busy;
    private static boolean manualRequest;

    static boolean visible(Activity home) {
        return home != null && !home.isFinishing() && !home.isDestroyed() && home.hasWindowFocus();
    }

    private static boolean automaticAllowed(Activity home, SharedPreferences prefs) {
        if (Build.VERSION.SDK_INT < 31 || !prefs.getBoolean("automatic", false)) return false;
        AudioManager audio = home.getApplicationContext().getSystemService(AudioManager.class);
        return audio != null && !audio.isMusicActive();
    }

    static void start(Activity home, boolean automatic) {
        SharedPreferences prefs = SelfUpdate.prefs(home);
        String version = SelfUpdate.available(home);
        if (version == null || !visible(home)) return;
        if (automatic && (!automaticAllowed(home, prefs)
                || version.equals(prefs.getString("automatic_attempt", "")))) return;
        if (!home.getPackageManager().canRequestPackageInstalls()) {
            if (!automatic) requestInstallAccess(home);
            return;
        }
        requester = new WeakReference<>(home);
        if (!automatic && confirmation != null) {
            showConfirmation(home);
            return;
        }
        if (busy) {
            if (!automatic) toast(home, "Update in progress");
            return;
        }
        busy = true;
        manualRequest = !automatic;
        if (prefs.getBoolean("automatic", false)) prefs.edit().putString("automatic_attempt", version).apply();
        Map<String, ?> offer = prefs.getAll();
        Context app = home.getApplicationContext();
        toast(home, "Preparing Sweep TV " + version);
        WORKER.execute(() -> {
            try {
                int id = stage(app, offer, version, automatic);
                home.runOnUiThread(() -> commit(home, id, version, automatic));
            } catch (Exception e) {
                home.runOnUiThread(() -> {
                    busy = false;
                    if (visible(home)) toast(home, "Couldn’t verify or prepare the update. Check your connection and retry.");
                });
            }
        });
    }

    static void requestInstallAccess(Activity home) {
        toast(home, "Allow Sweep TV to install its updates in TV settings.");
        try {
            home.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + home.getPackageName())));
        } catch (RuntimeException e) {
            toast(home, "Open TV settings → Install unknown apps → Sweep TV.");
        }
    }

    private static int stage(Context c, Map<String, ?> offer, String version, boolean automatic) throws Exception {
        long size = (Long) offer.get("bytes");
        String tag = (String) offer.get("tag");
        if (size < 1 || size > SelfUpdate.MAX_APK_BYTES || !(version.equals(tag) || ("v" + version).equals(tag)))
            throw new IOException("Invalid release");
        File apk = new File(c.getCacheDir(), "sweep-update.apk");
        try {
            download(new URL(SelfUpdate.DOWNLOAD + tag + "/sweep-tv.apk"), apk, size, (String) offer.get("digest"));
            PackageManager pm = c.getPackageManager();
            PackageInfo archive = pm.getPackageArchiveInfo(apk.getPath(), PackageManager.GET_SIGNATURES);
            PackageInfo installed = pm.getPackageInfo(c.getPackageName(), PackageManager.GET_SIGNATURES);
            if (!compatible(installed, archive, version)) throw new IOException("Incompatible update");
            PackageInstaller installer = pm.getPackageInstaller();
            // A previous process may have exited while staging or waiting for confirmation.
            for (PackageInstaller.SessionInfo old : installer.getMySessions()) {
                if (c.getPackageName().equals(old.getAppPackageName())) installer.abandonSession(old.getSessionId());
            }
            PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
            params.setAppPackageName(c.getPackageName());
            params.setSize(size);
            if (Build.VERSION.SDK_INT >= 31) params.setRequireUserAction(automatic
                    ? PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED : PackageInstaller.SessionParams.USER_ACTION_REQUIRED);
            int id = installer.createSession(params);
            try (PackageInstaller.Session session = installer.openSession(id);
                 OutputStream out = session.openWrite("base.apk", 0, size)) {
                Files.copy(apk.toPath(), out);
                session.fsync(out);
            } catch (Exception e) {
                installer.abandonSession(id);
                throw e;
            }
            return id;
        } finally {
            apk.delete();
        }
    }

    static boolean compatible(PackageInfo installed, PackageInfo archive, String version) {
        return archive != null && installed.packageName.equals(archive.packageName) && version.equals(archive.versionName)
                && archive.versionCode > installed.versionCode && installed.signatures != null
                && installed.signatures.length > 0 && Arrays.equals(installed.signatures, archive.signatures);
    }

    private static void download(URL url, File apk, long size, String digest) throws Exception {
        for (int hop = 0; hop < 5; hop++) {
            String host = url.getHost();
            if (!"https".equals(url.getProtocol()) || url.getUserInfo() != null || url.getPort() != -1
                    || !("github.com".equals(host) || "release-assets.githubusercontent.com".equals(host)
                    || "objects.githubusercontent.com".equals(host))) throw new IOException("Unexpected asset host");
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(20000);
            try {
                int status = conn.getResponseCode();
                if (status >= 300 && status < 400 && conn.getHeaderField("Location") != null) {
                    url = new URL(url, conn.getHeaderField("Location"));
                    continue;
                }
                if (status != 200) throw new IOException("Download unavailable");
                try (InputStream in = conn.getInputStream(); OutputStream out = Files.newOutputStream(apk.toPath())) {
                    copyVerified(in, out, size, digest);
                }
                return;
            } finally {
                conn.disconnect();
            }
        }
        throw new IOException("Too many redirects");
    }

    static void copyVerified(InputStream in, OutputStream out, long size, String expected) throws Exception {
        MessageDigest hash = MessageDigest.getInstance("SHA-256");
        byte[] buffer = new byte[32768];
        long total = 0;
        for (int count; (count = in.read(buffer)) != -1;) {
            total += count;
            if (total > size) throw new IOException("Oversized APK");
            hash.update(buffer, 0, count);
            out.write(buffer, 0, count);
        }
        StringBuilder actual = new StringBuilder(64);
        for (byte b : hash.digest()) actual.append(String.format(java.util.Locale.ROOT, "%02x", b & 255));
        if (total != size || !actual.toString().equals(expected)) throw new IOException("APK verification failed");
    }

    private static void commit(Activity home, int id, String version, boolean automatic) {
        PackageInstaller installer = home.getPackageManager().getPackageInstaller();
        SharedPreferences prefs = SelfUpdate.prefs(home);
        try (PackageInstaller.Session session = installer.openSession(id)) {
            if (!visible(home) || !version.equals(SelfUpdate.available(home)) || (automatic && !automaticAllowed(home, prefs))) {
                session.abandon();
                busy = false;
                if (automatic) prefs.edit().remove("automatic_attempt").apply();
                return;
            }
            Intent result = new Intent(home, SweepInstaller.class).setAction("com.sweepmytv.launcher.UPDATE_RESULT");
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= 31) flags |= PendingIntent.FLAG_MUTABLE;
            prefs.edit().putInt("session", id).apply();
            session.commit(PendingIntent.getBroadcast(home, id, result, flags).getIntentSender());
        } catch (Exception e) {
            busy = false;
            try { installer.abandonSession(id); } catch (RuntimeException ignored) { }
            toast(home, "Android couldn’t install the update. Select Install update to retry.");
        }
    }

    @Override public void onReceive(Context c, Intent result) {
        SharedPreferences prefs = SelfUpdate.prefs(c);
        int id = result.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1);
        if (id < 0 || id != prefs.getInt("session", -1)) return;
        int status = result.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        Activity home = requester.get();
        busy = false;
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            confirmation = result.getParcelableExtra(Intent.EXTRA_INTENT);
            if (manualRequest && confirmation != null && visible(home)) showConfirmation(home);
            else if (visible(home)) toast(home, "Android needs confirmation. Select Install update in Sweep TV.");
            return;
        }
        confirmation = null;
        prefs.edit().remove("session").apply();
        if (visible(home)) toast(home, status == PackageInstaller.STATUS_SUCCESS ? "Sweep TV updated"
                : "Update wasn’t installed. Select Install update to retry.");
    }

    private static void showConfirmation(Activity home) {
        Intent prompt = confirmation;
        confirmation = null;
        try {
            home.startActivity(prompt);
        } catch (RuntimeException e) {
            toast(home, "Android couldn’t open the installer. Select Install update to retry.");
        }
    }

    private static void toast(Context c, String text) {
        Toast.makeText(c, text, Toast.LENGTH_LONG).show();
    }
}

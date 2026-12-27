package com.sweepmytv.launcher;

import static org.junit.Assert.*;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.Signature;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=29)
public class SweepUpdateTest {
    private static final String HASH = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
    private static final String TAG = "v1.3.0-sweep.196";

    @Test public void snoozeIsPerReleaseAndNoStaleOfferCanPrompt() {
        var prefs = SelfUpdate.prefs(RuntimeEnvironment.getApplication());
        long hour = 3600_000L, now = 50 * hour;
        assertFalse(SelfUpdate.promptDue(prefs, TAG, now));
        prefs.edit().putLong("checked", now).apply();
        assertTrue(SelfUpdate.promptDue(prefs, TAG, now));
        SelfUpdate.prompted(prefs, TAG, now);
        assertFalse(SelfUpdate.promptDue(prefs, TAG, now + hour));
        assertTrue(SelfUpdate.promptDue(prefs, "newer", now + hour));
        assertFalse(SelfUpdate.promptDue(prefs, "newer", now + 6 * hour));
        prefs.edit().putLong("checked", now + 23 * hour).apply();
        assertFalse(SelfUpdate.promptDue(prefs, TAG, now + 23 * hour));
        assertTrue(SelfUpdate.promptDue(prefs, TAG, now + 24 * hour));
        assertFalse(SelfUpdate.promptDue(prefs, null, now + 24 * hour));
    }

    @Test public void homeShowsAChoiceAndLaterKeepsTheBellWithoutStartingAnInstall() {
        var controller = org.robolectric.Robolectric.buildActivity(android.app.Activity.class).setup().visible();
        var activity = controller.get();
        controller.windowFocusChanged(true);
        var prefs = SelfUpdate.prefs(activity);
        prefs.edit().putString("tag", "v1.3.0-sweep.9999").putLong("checked", System.currentTimeMillis())
                .putString("digest", HASH).putLong("bytes", 3).apply();
        SweepInstaller.offer(activity);
        var dialog = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
        assertNotNull(dialog);
        assertEquals("Update now", dialog.getButton(-1).getText().toString());
        assertEquals("Later", dialog.getButton(-2).getText().toString());
        dialog.getButton(-2).performClick();
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        SweepInstaller.offer(activity);
        assertFalse(dialog.isShowing());
        assertSame(dialog, org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog());
        assertNotNull(SelfUpdate.available(activity));
        assertNull(Shadows.shadowOf(activity).getNextStartedActivity());
        controller.pause().stop().destroy();
    }

    @Test public void updateNowOpensSourceAccessOnceAndBackingOutDoesNotLoop() {
        var controller = org.robolectric.Robolectric.buildActivity(android.app.Activity.class).setup().visible();
        var activity = controller.get();
        controller.windowFocusChanged(true);
        SelfUpdate.prefs(activity).edit().putString("tag", "v1.3.0-sweep.9999")
                .putLong("checked", System.currentTimeMillis()).putString("digest", HASH).putLong("bytes", 3).apply();
        SweepInstaller.offer(activity);
        var dialog = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
        dialog.getButton(-1).performClick();
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        var settings = Shadows.shadowOf(activity).getNextStartedActivity();
        assertNotNull(settings);
        assertEquals(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, settings.getAction());
        assertEquals("package:" + activity.getPackageName(), settings.getDataString());
        SweepInstaller.resumeAfterAccess(activity);
        SweepInstaller.offer(activity);
        assertNull(Shadows.shadowOf(activity).getNextStartedActivity());
        assertFalse(dialog.isShowing());
        controller.pause().stop().destroy();
    }

    @Test public void eligibleReleaseNeedsAnOfficialBoundedAssetAndClearsAfterUpgradeOrWithdrawal() throws Exception {
        Context c = RuntimeEnvironment.getApplication();
        PackageInfo current = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
        current.versionName = "1.3.0-sweep.151";
        Shadows.shadowOf(c.getPackageManager()).installPackage(current);
        JSONObject asset = new JSONObject().put("name","sweep-tv.apk").put("size",3).put("digest","sha256:" + HASH)
                .put("browser_download_url", SelfUpdate.DOWNLOAD + TAG + "/sweep-tv.apk");
        JSONObject release = new JSONObject().put("tag_name", TAG).put("draft",false)
                .put("published_at","2026-12-06").put("assets",new JSONArray().put(asset));
        JSONArray feed = new JSONArray().put(release);
        assertTrue(SelfUpdate.remember(c,feed).startsWith("Update available"));
        assertEquals("1.3.0-sweep.196",SelfUpdate.available(c));
        assertFalse(SelfUpdate.checkIfStale(c));
        asset.put("size",SelfUpdate.MAX_APK_BYTES + 1);
        SelfUpdate.remember(c,feed);
        assertNull(SelfUpdate.available(c));
        asset.put("size",3).put("browser_download_url","https://example.com/sweep-tv.apk");
        SelfUpdate.remember(c,feed);
        assertNull(SelfUpdate.available(c));
        asset.put("browser_download_url",SelfUpdate.DOWNLOAD + TAG + "/sweep-tv.apk");
        SelfUpdate.remember(c,feed);
        SelfUpdate.remember(c,new JSONArray());
        assertNull(SelfUpdate.available(c));
        SelfUpdate.remember(c,feed);
        current.versionName = "1.3.0-sweep.196";
        Shadows.shadowOf(c.getPackageManager()).installPackage(current);
        assertNull(SelfUpdate.available(c));
    }

    @Test public void onlyANewerMatchingSignedLauncherCanBeStaged() {
        PackageInfo installed = new PackageInfo();
        installed.packageName = "com.sweepmytv.launcher";
        installed.versionCode = 251;
        installed.signatures = new Signature[]{new Signature(new byte[]{1,2,3})};
        PackageInfo archive = new PackageInfo();
        archive.packageName = installed.packageName;
        archive.versionName = "1.3.0-sweep.206";
        archive.versionCode = 252;
        archive.signatures = installed.signatures.clone();
        assertTrue(SweepInstaller.compatible(installed, archive, archive.versionName));
        assertFalse(SweepInstaller.compatible(installed, null, archive.versionName));
        assertFalse(SweepInstaller.compatible(installed, archive, "1.3.0-sweep.207"));
        archive.versionCode = 250;
        assertFalse(SweepInstaller.compatible(installed, archive, archive.versionName));
        archive.versionCode = 252;
        archive.packageName = "another.launcher";
        assertFalse(SweepInstaller.compatible(installed, archive, archive.versionName));
        archive.packageName = installed.packageName;
        archive.signatures = new Signature[]{new Signature(new byte[]{4})};
        assertFalse(SweepInstaller.compatible(installed, archive, archive.versionName));
        archive.signatures = null;
        assertFalse(SweepInstaller.compatible(installed, archive, archive.versionName));
    }

    @Test public void truncatedOversizedAndModifiedDownloadsCannotReachInstaller() throws Exception {
        byte[] bytes = {97,98,99};
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        SweepInstaller.copyVerified(new ByteArrayInputStream(bytes),out,3,HASH);
        assertArrayEquals(bytes,out.toByteArray());
        for (int size : new int[]{2,4})
            assertThrows(IOException.class, () -> SweepInstaller.copyVerified(new ByteArrayInputStream(bytes),out,size,HASH));
        assertThrows(IOException.class, () -> SweepInstaller.copyVerified(new ByteArrayInputStream(new byte[]{98,98,99}),out,3,HASH));
    }
}

package com.sweepmytv.launcher;

import static org.junit.Assert.*;
import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.BitmapDrawable;
import android.os.Looper;
import android.widget.FrameLayout;
import android.widget.ImageView;
import java.io.File;
import java.io.FileOutputStream;
import java.io.RandomAccessFile;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=29,qualifiers="w960dp-h540dp-land-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class CardArtworkTest {
    private File image(int color) throws Exception {
        File file=File.createTempFile("card-art-", ".png", RuntimeEnvironment.getApplication().getCacheDir());
        Bitmap bitmap=Bitmap.createBitmap(1000,1500,Bitmap.Config.ARGB_8888);
        bitmap.eraseColor(color);
        try(FileOutputStream out=new FileOutputStream(file)){assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG,100,out));}
        bitmap.recycle();
        return file;
    }
    private File directory() throws Exception {
        return java.nio.file.Files.createTempDirectory(RuntimeEnvironment.getApplication().getCacheDir().toPath(),"thumbnails-").toFile();
    }
    private ExecutorService worker(CardArtwork images) throws Exception {
        var field=CardArtwork.class.getDeclaredField("worker");field.setAccessible(true);
        return (ExecutorService)field.get(images);
    }
    private void flush(CardArtwork images) throws Exception {
        worker(images).submit(()->{}).get(10,TimeUnit.SECONDS);
        Shadows.shadowOf(Looper.getMainLooper()).idle();
    }
    @Test public void adjacentReelCardsAreReadyBeforeEntryAndWarmRebindSkipsText() throws Exception {
        var controller = Robolectric.buildActivity(Activity.class).setup().visible();
        Activity activity = controller.get();
        PicksRow row = new PicksRow(activity, null);
        activity.setContentView(row);
        row.setLooping(false);
        java.util.List<android.view.View> cards = new java.util.ArrayList<>();
        for (int i = 0; i < 14; i++) cards.add(new ImageView(activity));
        row.setItems(cards, 0);
        row.measure(android.view.View.MeasureSpec.makeMeasureSpec(1920, 1073741824), 0);
        row.layout(0, 0, 1920, row.getMeasuredHeight());
        ImageView next = (ImageView) cards.get(7), far = (ImageView) cards.get(13);
        android.view.View text = new android.view.View(activity);
        File red = image(Color.RED);
        try (CardArtwork images = new CardArtwork()) {
            assertFalse(next.getGlobalVisibleRect(new Rect()));
            images.bind(next, red, 200, 300, true, true, true, null, text);
            images.bind(far, image(Color.BLUE), 200, 300, true, true, true, null, new android.view.View(activity));
            images.refreshVisible();
            flush(images);
            assertNotNull(next.getDrawable());
            assertNull(far.getDrawable());
            images.clear(next);
            images.bind(next, red, 200, 300, true, true, true, null, text);
            assertNotNull(next.getDrawable());
            assertEquals(android.view.View.INVISIBLE, text.getVisibility());
            assertFalse(next.getGlobalVisibleRect(new Rect()));
            images.setBudget(new ArtworkBudget(144L * ArtworkBudget.MIB, ArtworkBudget.MIB));
            images.refreshVisible();
            assertNull(next.getDrawable());
            images.focus(cards.get(0));
            images.refreshVisible();
            assertNotNull(next.getDrawable());
            images.setBudget(new ArtworkBudget(0, ArtworkBudget.MIB));
            images.refreshVisible();
            assertNull(next.getDrawable());
        } finally { controller.pause().stop().destroy(); }
    }

    @Test public void sameTitleKeepsPreviewWhileRecycledCardClearsImmediately() throws Exception {
        var controller = Robolectric.buildActivity(Activity.class).setup().visible();
        Activity activity = controller.get();
        ImageView view = new ImageView(activity);
        android.view.View label = new android.view.View(activity);
        activity.setContentView(view);
        view.layout(0, 0, 200, 300);
        Trending.Pick first = new Trending.Pick();
        try (CardArtwork images = new CardArtwork()) {
            images.bind(view, image(Color.RED), 200, 300, true, true, true, null, label, first);
            images.refreshVisible();
            flush(images);
            images.bind(view, image(Color.BLUE), 200, 300, true, true, true, null, label, first);
            assertEquals(Color.RED, ((BitmapDrawable) view.getDrawable()).getBitmap().getPixel(10, 10));
            assertEquals(android.view.View.INVISIBLE, label.getVisibility());
            images.refreshVisible();
            flush(images);
            assertEquals(Color.BLUE, ((BitmapDrawable) view.getDrawable()).getBitmap().getPixel(10, 10));
            images.bind(view, image(Color.GREEN), 200, 300, true, true, true, null, label, new Trending.Pick());
            assertNull(view.getDrawable());
            assertEquals(android.view.View.VISIBLE, label.getVisibility());
        } finally { controller.pause().stop().destroy(); }
    }

    @Test public void profilePosterAndHideChoicesSurviveNewCardsAndMissingFiles() throws Exception {
        var context = RuntimeEnvironment.getApplication();
        TitlePreferences first = new TitlePreferences(context);
        Trending.Pick pick = new Trending.Pick();
        pick.title = "Film"; pick.kind = "movie"; pick.externalId = "tt1234567";
        pick.catalogPoster = pick.poster = image(Color.RED);
        pick.alternatePoster = image(Color.BLUE);
        assertTrue(first.changePoster(pick));
        assertEquals(pick.alternatePoster, first.poster(pick));
        first.hide(pick);
        Trending.Pick other = Recommendations.copy(pick, "", "different row");
        other.pkg = "another.app";
        other.title = "Localized title";
        assertTrue(TitlePreferences.excluded(new TitlePreferences(context).hidden.keySet(), other));
        assertEquals(pick.alternatePoster, new TitlePreferences(context).poster(other));
        String second = Profiles.add(context, "Second");
        assertTrue(Profiles.switchTo(context, second));
        TitlePreferences choices = new TitlePreferences(context);
        assertTrue(choices.hidden.isEmpty());
        assertEquals(pick.catalogPoster, choices.poster(other));
        assertTrue(Profiles.switchTo(context, first.profile));
        assertTrue(pick.alternatePoster.delete());
        assertFalse(first.canChange(other));
        assertEquals(pick.catalogPoster, first.poster(other));
        assertTrue(TitlePreferences.excluded(new TitlePreferences(context).hidden.keySet(), other));
    }

    @Test public void displaySizeCopySurvivesOriginalUnavailabilityAndNewArtUsesANewKey() throws Exception {
        File directory=directory(),red=image(Color.RED);
        Bitmap first=CardArtwork.thumbnail(directory,"original-red",red,200,300,false,true);
        assertEquals(200,first.getWidth());assertEquals(300,first.getHeight());first.recycle();
        assertTrue(red.delete());
        Bitmap restored=CardArtwork.thumbnail(directory,"original-red",red,200,300,false,true);
        assertNotNull(restored);assertEquals(Color.RED,restored.getPixel(20,20));restored.recycle();
        Bitmap changed=CardArtwork.thumbnail(directory,"updated-blue",image(Color.BLUE),200,300,false,true);
        assertEquals(Color.BLUE,changed.getPixel(20,20));changed.recycle();
    }
    @Test public void corruptPreviewFallsBackAndTheCacheStaysBoundedWithoutTouchingOriginals() throws Exception {
        File directory=directory(),source=image(Color.GREEN);
        File corrupt=new File(directory,ArtworkAssets.hash("current")+".img");
        java.nio.file.Files.write(corrupt.toPath(),"incomplete image".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        for(int i=0;i<200;i++) {
            File old=new File(directory,ArtworkAssets.hash("old-"+i)+".img");
            try(RandomAccessFile file=new RandomAccessFile(old,"rw")){file.setLength(i<10?4L*1024*1024:32);}
            old.setLastModified(1000+i);
        }
        File unrelated=new File(directory,"notes.txt");java.nio.file.Files.write(unrelated.toPath(),"preserve".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        Bitmap ready=CardArtwork.thumbnail(directory,"current",source,200,300,false,true);
        assertEquals(Color.GREEN,ready.getPixel(20,20));ready.recycle();
        File[] previews=directory.listFiles((root,name)->name.endsWith(".img"));
        long bytes=0;for(File file:previews)bytes+=file.length();
        assertTrue(previews.length<=192);assertTrue(bytes<=32L*1024*1024);
        assertTrue(source.isFile());assertEquals("preserve",new String(java.nio.file.Files.readAllBytes(unrelated.toPath()),java.nio.charset.StandardCharsets.UTF_8));
    }
    @Test public void hiddenCardsWaitUntilVisibleAndReleaseTheirDecodedImageWhenScrolledAway() throws Exception {
        var controller=Robolectric.buildActivity(Activity.class).setup().visible();
        Activity activity=controller.get();FrameLayout root=new FrameLayout(activity);activity.setContentView(root);
        ImageView first=new ImageView(activity),second=new ImageView(activity);
        root.addView(first,new FrameLayout.LayoutParams(200,300));root.addView(second,new FrameLayout.LayoutParams(200,300));
        second.setTranslationY(3000);
        root.measure(android.view.View.MeasureSpec.makeMeasureSpec(960,1073741824),android.view.View.MeasureSpec.makeMeasureSpec(540,1073741824));
        root.layout(0,0,960,540);
        assertTrue(first.getGlobalVisibleRect(new Rect()));assertFalse(second.getGlobalVisibleRect(new Rect()));
        try(CardArtwork images=new CardArtwork()) {
            images.bind(first,image(Color.RED),200,300,false,true,true);
            images.bind(second,image(Color.BLUE),200,300,false,true);
            images.refreshVisible();flush(images);
            assertNotNull(first.getDrawable());assertNull(second.getDrawable());
            first.setTranslationY(3000);second.setTranslationY(0);
            images.refreshVisible();flush(images);
            assertNull(first.getDrawable());assertNotNull(second.getDrawable());
            assertEquals(Color.BLUE,((BitmapDrawable)second.getDrawable()).getBitmap().getPixel(20,20));
            images.clear(root);assertNull(second.getDrawable());
        } finally {controller.pause().stop().destroy();}
    }
    @Test public void suspendedHomeReleasesPostersOnlyUnderPressureAndRestoresBindings() throws Exception {
        var controller = Robolectric.buildActivity(Activity.class).setup().visible();
        Activity activity = controller.get();
        ImageView view = new ImageView(activity);
        activity.setContentView(view);
        view.layout(0, 0, 200, 300);
        try (CardArtwork images = new CardArtwork()) {
            images.bind(view, image(Color.RED), 200, 300, false, true);
            images.refreshVisible();
            flush(images);
            assertNotNull(view.getDrawable());
            images.suspend();
            assertNotNull(view.getDrawable());
            images.releaseCachedBitmaps();
            images.refreshVisible();
            flush(images);
            assertNull(view.getDrawable());
            images.resume();
            images.refreshVisible();
            flush(images);
            assertEquals(Color.RED, ((BitmapDrawable) view.getDrawable()).getBitmap().getPixel(1, 1));
        } finally {
            controller.pause().stop().destroy();
        }
    }

    @Test public void replacementAndClearPreventOldWorkFromRebindingTheCard() throws Exception {
        var controller=Robolectric.buildActivity(Activity.class).setup().visible();
        Activity activity=controller.get();ImageView view=new ImageView(activity);activity.setContentView(view);
        view.layout(0,0,200,300);
        CountDownLatch release=new CountDownLatch(1);
        try(CardArtwork images=new CardArtwork()) {
            worker(images).submit(()->{try{release.await(5,TimeUnit.SECONDS);}catch(InterruptedException e){Thread.currentThread().interrupt();}});
            images.bind(view,image(Color.RED),200,300,false,true);
            images.bind(view,image(Color.BLUE),200,300,false,true);
            release.countDown();images.refreshVisible();flush(images);
            assertEquals(Color.BLUE,((BitmapDrawable)view.getDrawable()).getBitmap().getPixel(20,20));
            images.clear(view);flush(images);assertNull(view.getDrawable());assertNull(view.getTag(R.id.img_state));
        } finally {release.countDown();controller.pause().stop().destroy();}
    }

    @Test public void titleStaysVisibleUntilTheReplacementImageActuallyDecodes() throws Exception {
        var controller = Robolectric.buildActivity(Activity.class).setup().visible();
        Activity activity = controller.get();
        FrameLayout root = new FrameLayout(activity);
        ImageView image = new ImageView(activity);
        android.widget.TextView title = new android.widget.TextView(activity);
        title.setText("A title with a corrupt poster");
        root.addView(image, new FrameLayout.LayoutParams(200, 300));
        root.addView(title, new FrameLayout.LayoutParams(200, 300));
        activity.setContentView(root);
        root.layout(0, 0, 960, 540);
        image.layout(0, 0, 200, 300);
        try (CardArtwork artwork = new CardArtwork()) {
            File missing = image(Color.RED);
            artwork.bind(image, missing, 200, 300, false, true, true, null, title);
            assertTrue(missing.delete());
            artwork.refreshVisible();
            flush(artwork);
            assertNull(image.getDrawable());
            assertEquals(android.view.View.VISIBLE, title.getVisibility());

            artwork.bind(image, image(Color.BLUE), 200, 300, false, true, true, null, title);
            assertEquals(android.view.View.VISIBLE, title.getVisibility());
            artwork.refreshVisible();
            flush(artwork);
            assertNotNull(image.getDrawable());
            assertEquals(android.view.View.INVISIBLE, title.getVisibility());
        } finally {
            controller.pause().stop().destroy();
        }
    }
}

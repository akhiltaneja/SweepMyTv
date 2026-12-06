package com.sweepmytv.launcher;

import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import static com.sweepmytv.launcher.HomePreviewTest.call;
import static com.sweepmytv.launcher.HomePreviewTest.field;
import static org.junit.Assert.*;

@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.LEGACY)
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 29, qualifiers = "w960dp-h540dp-land-xhdpi")
public class DockAppearanceTest {
    @Test public void compactMasksResizeTheTrayAndEveryTileGetsTheDockFilter() throws Exception {
        new HomePreviewTest().installFixtureApps();
        var controller = Robolectric.buildActivity(HomeActivity.class).create();
        try {
            var activity = controller.get();
            var prefs = HomeOptions.prefs(activity);
            View band = activity.findViewById(R.id.dock_band);
            int bannerHeight = 0;
            for (int shape : new int[]{0, 1, 2, 0}) {
                prefs.edit().putBoolean("dock_grayscale", shape != 0).putInt("dock_icon_shape", shape).apply();
                call(activity, "buildAppViews", new Class[]{});
                var tiles = (List<?>) field(activity, "dockTiles");
                assertFalse(tiles.isEmpty());
                for (Object item : tiles) {
                    ViewGroup tile = (ViewGroup) item;
                    assertEquals(1, tile.getChildCount());
                    assertEquals(shape != 0, ((ImageView) tile.getChildAt(0)).getColorFilter() != null);
                    var size = tile.getLayoutParams();
                    if (shape == 0) {
                        assertTrue(size.width > size.height);
                        bannerHeight = size.height;
                        assertEquals(-1, band.getLayoutParams().height);
                    } else {
                        assertEquals(size.width, size.height);
                        assertTrue(size.height < bannerHeight);
                        assertTrue(band.getLayoutParams().height > size.height);
                        assertTrue(band.getLayoutParams().height < ((View) band.getParent()).getLayoutParams().height);
                    }
                }
            }
        } finally {
            controller.destroy();
        }
    }
}

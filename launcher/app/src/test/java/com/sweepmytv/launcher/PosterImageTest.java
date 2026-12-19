package com.sweepmytv.launcher;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=29)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class PosterImageTest {
    @Test public void fallbackFillsMissingAndTransparentPostersAndSkipsOpaqueCoverage() {
        PosterImage image = new PosterImage(RuntimeEnvironment.getApplication(), Color.RED);
        image.layout(0, 0, 30, 40);
        Bitmap result = Bitmap.createBitmap(30, 40, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(result);
        image.draw(canvas);
        assertEquals(Color.RED, result.getPixel(12, 17));
        Bitmap poster = Bitmap.createBitmap(20, 30, Bitmap.Config.ARGB_8888);
        image.setImageBitmap(poster);
        image.draw(canvas);
        assertEquals(Color.RED, result.getPixel(12, 17));
        poster.eraseColor(Color.BLUE);
        poster.setHasAlpha(false);
        image.setImageBitmap(poster);
        assertTrue(image.isOpaque());
        image.draw(canvas);
        assertEquals(Color.BLUE, result.getPixel(12, 17));
    }
}

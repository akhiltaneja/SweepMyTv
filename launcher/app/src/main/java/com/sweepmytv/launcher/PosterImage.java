package com.sweepmytv.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.widget.ImageView;

/** The containing card clips its poster and fallback colour to the same rounded outline. */
final class PosterImage extends ImageView {
    private final int fallbackColor;

    PosterImage(Context context, int fallbackColor) {
        super(context);
        this.fallbackColor = fallbackColor;
        setScaleType(ScaleType.CENTER_CROP);
    }

    @Override protected void onDraw(Canvas canvas) {
        // ImageView checks both drawable opacity and whether the image covers its bounds.
        if (!isOpaque()) canvas.drawColor(fallbackColor);
        super.onDraw(canvas);
    }
}

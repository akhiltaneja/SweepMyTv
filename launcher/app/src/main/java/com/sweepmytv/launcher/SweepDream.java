package com.sweepmytv.launcher;

import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.service.dreams.DreamService;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.TextClock;

/** A local, low-brightness clock. Android owns the idle timer and handles exit on remote input. */
public final class SweepDream extends DreamService {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private TextClock clock;
    private int position;
    private final Runnable move = this::moveClock;

    @Override public void onAttachedToWindow() {
        super.onAttachedToWindow();
        setInteractive(false);
        setFullscreen(true);
        setScreenBright(false);

        FrameLayout canvas = new FrameLayout(this);
        canvas.setBackgroundColor(Color.BLACK);
        clock = new TextClock(this);
        clock.setFormat12Hour("h:mm a");
        clock.setFormat24Hour("HH:mm");
        clock.setTextSize(52);
        clock.setTextColor(0xFFC1C8CE);
        canvas.addView(clock, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        setContentView(canvas);
    }

    @Override public void onDreamingStarted() {
        super.onDreamingStarted();
        position = (int) ((System.currentTimeMillis() / 60_000L) % 9);
        moveClock();
    }

    private void moveClock() {
        if (clock == null) return;
        float density = getResources().getDisplayMetrics().density;
        clock.setTranslationX((position % 3 - 1) * 32 * density);
        clock.setTranslationY((position / 3 - 1) * 24 * density);
        position = (position + 4) % 9;
        handler.postDelayed(move, 60_000L);
    }

    @Override public void onDreamingStopped() {
        handler.removeCallbacks(move);
        super.onDreamingStopped();
    }

    @Override public void onDetachedFromWindow() {
        handler.removeCallbacks(move);
        clock = null;
        super.onDetachedFromWindow();
    }
}

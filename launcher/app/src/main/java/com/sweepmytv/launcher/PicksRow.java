package com.sweepmytv.launcher;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewGroup;
import java.util.List;

/** A bounded circular title reel. Logical titles repeat; views and artwork caches do not grow. */
public class PicksRow extends ViewGroup {
    static final int CARD_H = 186, SMALL_W = CARD_H * 2 / 3, GAP = 18, LEFT = 40;
    private final float dp;
    private int cardWidth = SMALL_W, cardHeight = CARD_H;
    private int logicalCount, selected, cycle;
    private final Spring camera = new Spring(0.32f, 0.86f, 0, 0.1f);
    private boolean animating, looping = true;
    private Runnable onFrame;
    private long frameNanos;
    private final Runnable frame = this::step;

    public PicksRow(Context c, AttributeSet a) {
        super(c, a);
        dp = c.getResources().getDisplayMetrics().density;
        setClipChildren(false);
    }

    int anchor() { return logicalCount == 0 ? 0 : selected % logicalCount; }
    int selectedIndex() { return selected; }
    View anchorItem() { return selected < getChildCount() ? getChildAt(selected) : null; }
    Spring camera() { return camera; }

    /** Cover the viewport plus recycling guards, with a fixed number of repeated views. */
    static int viewCount(int titles, int viewport, int width, int gap) {
        if (titles < 2) return titles;
        int needed = (int) Math.ceil(viewport / (double) (width + gap)) + 3;
        return Math.max(titles, ((needed + titles - 1) / titles) * titles);
    }

    static int minimumTitlesToFill(int viewport, int width) {
        return Math.max(1, (int) Math.ceil((viewport - LEFT + GAP) / (double) (width + GAP)));
    }

    static boolean canLoopWithoutRepeats(int titles, int viewport, int width) {
        return titles > Math.ceil(viewport / (double) (width + GAP));
    }

    void setLooping(boolean enabled) { looping = enabled; }
    boolean loops() { return looping; }

    void fixedCards(int width, int height) {
        cardWidth = width;
        cardHeight = height;
    }

    void setOnFrame(Runnable r) { onFrame = r; }
    void setItems(List<View> views, int anchor) { setItems(views, views.size(), anchor); }

    void setItems(List<View> views, int titles, int anchor) {
        removeCallbacks(frame);
        animating = false;
        removeAllViews();
        for (View view : views) addView(view);
        logicalCount = titles;
        selected = Math.max(0, Math.min(anchor, titles - 1));
        cycle = 0;
        camera.snap(anchorOffset());
        requestLayout();
    }

    void setAnchor(int anchor, boolean animate) { setAnchor(anchor, animate, 0); }

    /** Direction disambiguates a two-title reel and keeps boundary movement going the same way. */
    void setAnchor(int anchor, boolean animate, int direction) {
        if (logicalCount == 0) return;
        int next = Math.max(0, Math.min(anchor, logicalCount - 1));
        if (looping) {
            int delta = next - anchor();
            if (direction != 0 && logicalCount > 1) delta = direction;
            else if (Math.abs(delta) > logicalCount / 2) delta -= Integer.signum(delta) * logicalCount;
            int position = selected + delta;
            cycle += Math.floorDiv(position, getChildCount());
            selected = Math.floorMod(position, getChildCount());
        } else {
            selected = next;
        }
        targets(animate);
    }

    private int stride() { return cardWidth + GAP; }

    private float anchorOffset() {
        int offset = selected * stride();
        if (looping || getChildCount() == 0) return offset;
        float viewport = getResources().getDisplayMetrics().widthPixels / dp;
        float rowWidth = getChildCount() * stride() - GAP + 2 * LEFT;
        return Math.min(offset, Math.max(0, rowWidth - viewport));
    }

    private void targets(boolean animate) {
        camera.target = anchorOffset() + cycle * getChildCount() * stride();
        if (!animate) {
            camera.snap(camera.target);
            rebase();
            layoutItems();
            requestLayout();
        } else if (!animating) {
            animating = true;
            frameNanos = 0;
            postOnAnimation(frame);
        }
    }

    private void rebase() {
        // Rebase only after scrolling settles to preserve its direction through the wrap.
        camera.snap(anchorOffset());
        cycle = 0;
    }

    private void step() {
        long now = System.nanoTime();
        float dt = frameNanos == 0 ? 1 / 60f : Math.min(0.05f, (now - frameNanos) / 1e9f);
        frameNanos = now;
        if (advance(dt)) postOnAnimation(frame);
        else animating = false;
    }

    /** Advance the same scroll geometry independently of the frame clock. */
    boolean advance(float dt) {
        boolean moving = camera.step(dt);
        if (!moving) rebase();
        layoutItems();
        if (onFrame != null) onFrame.run();
        return moving;
    }

    View anchorCard() {
        View item = anchorItem();
        return item instanceof ViewGroup ? ((ViewGroup) item).getChildAt(0) : item;
    }

    @Override protected void onMeasure(int w, int h) {
        int width = MeasureSpec.getMode(w) == MeasureSpec.UNSPECIFIED
                ? getResources().getDisplayMetrics().widthPixels : MeasureSpec.getSize(w);
        int height = Math.round(cardHeight * dp);
        int itemWidth = Math.round(cardWidth * dp);
        for (int i = 0; i < getChildCount(); i++)
            getChildAt(i).measure(MeasureSpec.makeMeasureSpec(itemWidth, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY));
        setMeasuredDimension(width, height);
    }

    @Override protected void onDetachedFromWindow() {
        removeCallbacks(frame);
        animating = false;
        super.onDetachedFromWindow();
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) { layoutItems(); }

    private void layoutItems() {
        int stride = stride();
        int period = getChildCount() * stride;
        if (period <= 0) return;
        int height = Math.round(cardHeight * dp);
        int width = Math.round(cardWidth * dp);
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            float position = i * stride - camera.value;
            // Recycle fully to the left; the next cycle is already laid out at the right.
            if (looping && logicalCount > 1)
                position -= (float) Math.floor((position + stride) / period) * period;
            int x = Math.round((LEFT + position) * dp);
            if (child.getMeasuredWidth() != width || child.isLayoutRequested())
                child.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY));
            child.layout(x, 0, x + width, height);
        }
        invalidate();
    }
}

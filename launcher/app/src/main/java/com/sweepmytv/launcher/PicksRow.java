package com.sweepmytv.launcher;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewGroup;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.IntFunction;

/** A bounded circular title reel. Logical titles repeat; views and artwork caches do not grow. */
public class PicksRow extends ViewGroup {
    static final int CARD_H = 186, SMALL_W = CARD_H * 2 / 3, GAP = 18, LEFT = 40;
    private final float dp;
    private int cardWidth = SMALL_W, cardHeight = CARD_H;
    private int logicalCount, selected, cycle;
    private final Spring camera = new Spring(0.32f, 0.86f, 0, 0.1f);
    private boolean animating, looping = true;
    // Long reels keep one view per visible position plus a small buffer on either side.
    private int[] boundTitles;
    private int windowStart;
    private BiConsumer<View, Integer> bindTitle;
    private Runnable onFrame;
    private long frameNanos;
    private final Runnable frame = this::step;

    public PicksRow(Context c, AttributeSet a) {
        super(c, a);
        dp = c.getResources().getDisplayMetrics().density;
        setClipChildren(false);
    }

    int anchor() { return logicalCount == 0 ? 0 : Math.floorMod(selected, logicalCount); }
    int selectedIndex() { return boundTitles == null ? selected : Math.floorMod(selected, getChildCount()); }
    View anchorItem() { return getChildCount() == 0 ? null : getChildAt(selectedIndex()); }
    Spring camera() { return camera; }

    /** Cover the viewport plus recycling guards, with a fixed number of repeated views. */
    static int viewCount(int titles, int viewport, int width, int gap) {
        if (titles < 2) return titles;
        int needed = (int) Math.ceil(viewport / (double) (width + gap)) + 3;
        return Math.max(titles, ((needed + titles - 1) / titles) * titles);
    }

    static int windowSize(int viewport, int width) {
        return (int) Math.ceil(viewport / (double) (width + GAP)) + 4;
    }

    int titleAtSlot(int slot) {
        return boundTitles == null ? slot % logicalCount : boundTitles[slot];
    }

    void setWindowedItems(int titles, int anchor, int capacity, IntFunction<View> create,
                          BiConsumer<View, Integer> bind) {
        removeCallbacks(frame);
        animating = false;
        removeAllViews();
        logicalCount = titles;
        selected = Math.max(0, Math.min(anchor, titles - 1));
        cycle = 0;
        bindTitle = bind;
        boundTitles = new int[capacity];
        windowStart = selected - 2;
        for (int slot = 0; slot < capacity; slot++) {
            int position = windowStart + Math.floorMod(slot - windowStart, capacity);
            int title = Math.floorMod(position, titles);
            boundTitles[slot] = title;
            addView(create.apply(title));
        }
        camera.snap(anchorOffset());
        requestLayout();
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
        boundTitles = null;
        bindTitle = null;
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
        if (next == anchor() && direction == 0 && (!animating || animate)) return;
        if (boundTitles != null) {
            int delta = next - anchor();
            if (Math.abs(delta) > logicalCount / 2) delta -= Integer.signum(delta) * logicalCount;
            selected += delta;
            // A tab jump or rapid repeats can outrun the buffered views. Bind the destination before focusing it.
            int visible = (int) Math.floor(camera.value / stride());
            windowStart = selected - 2;
            if (visible - 1 < windowStart || visible + boundTitles.length - 4 >= windowStart + boundTitles.length)
                animate = false;
            for (int slot = 0; slot < boundTitles.length; slot++) {
                int position = windowStart + Math.floorMod(slot - windowStart, boundTitles.length);
                int title = Math.floorMod(position, logicalCount);
                if (boundTitles[slot] != title) {
                    boundTitles[slot] = title;
                    bindTitle.accept(getChildAt(slot), title);
                }
            }
        } else if (looping) {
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
        // Keep each tap's selection, but never play back a backlog of full rotations.
        float remaining = camera.target - camera.value;
        if (animate && looping && Math.abs(remaining) > stride()) {
            camera.value = camera.target - Math.copySign(stride(), remaining);
            camera.velocity = 0;
        }
        if (camera.velocity * remaining < 0) camera.velocity = 0;
        if (!animate) {
            removeCallbacks(frame);
            animating = false;
            rebase();
            layoutItems();
        } else if (!animating) {
            animating = true;
            frameNanos = 0;
            postOnAnimation(frame);
        }
    }

    private void rebase() {
        // Rebase only after scrolling settles to preserve its direction through the wrap.
        if (boundTitles != null) {
            // Shift only by a multiple of both periods so the focused view and its title stay together.
            selected %= logicalCount * boundTitles.length;
            windowStart = selected - 2;
        }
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
            if (boundTitles != null) {
                int virtual = windowStart + Math.floorMod(i - windowStart, boundTitles.length);
                position = virtual * stride - camera.value;
            } else if (looping && logicalCount > 1)
                position -= (float) Math.floor((position + stride) / period) * period;
            int x = Math.round((LEFT + position) * dp);
            if (child.getMeasuredWidth() != width || child.isLayoutRequested())
                child.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY));
            if (child.isLayoutRequested() || child.getWidth() != width || child.getHeight() != height)
                child.layout(x, 0, x + width, height);
            else if (child.getLeft() != x)
                child.offsetLeftAndRight(x - child.getLeft());
        }
        invalidate();
    }
}

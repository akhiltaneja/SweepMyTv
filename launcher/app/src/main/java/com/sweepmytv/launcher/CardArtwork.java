package com.sweepmytv.launcher;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.concurrent.LinkedBlockingDeque;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** Display-sized artwork, decoded independently of network/provider work and reused while navigating. */
final class CardArtwork implements AutoCloseable {
    private final Handler main = new Handler(Looper.getMainLooper());
    // Visible cards should not compete with hundreds of hidden images at boot's background priority.
    private final LinkedBlockingDeque<Runnable> queue = new LinkedBlockingDeque<>();
    private final ThreadPoolExecutor worker = new ThreadPoolExecutor(1, 1, 0L, TimeUnit.MILLISECONDS,
            queue, task -> new Thread(task, "card-artwork"));
    private final ThreadPoolExecutor chartDownloads = new ThreadPoolExecutor(1, 1, 0L, TimeUnit.MILLISECONDS,
            new LinkedBlockingDeque<>(), task -> new Thread(task, "imdb-poster"));
    // Cache writes can block on JPEG encoding, fsync and pruning. A busy TV can skip a copy.
    private final ThreadPoolExecutor writer = new ThreadPoolExecutor(1, 1, 10L, TimeUnit.SECONDS,
            new java.util.concurrent.ArrayBlockingQueue<>(1), task -> new Thread(task, "poster-cache"),
            new ThreadPoolExecutor.DiscardPolicy());
    private static final long DISK_BYTES = 32L * 1024 * 1024;
    private final Map<ImageView, Request> requests = new java.util.LinkedHashMap<>();
    private final Map<View, ViewTreeObserver.OnPreDrawListener> roots = new IdentityHashMap<>();
    private final Rect visibleBounds = new Rect();
    private final ArrayList<Task> upcoming = new ArrayList<>();
    private File directory;
    private final long startedAt = android.os.SystemClock.elapsedRealtime();
    private boolean firstImageShown;
    private final LruCache<String, Bitmap> cache = new LruCache<String, Bitmap>(2 * ArtworkBudget.MIB) {
        @Override protected int sizeOf(String key, Bitmap bitmap) { return bitmap.getAllocationByteCount(); }
    };
    private volatile boolean closed;
    private boolean suspended;
    private int lookahead = 2;
    private PicksRow focusedReel;

    void focus(View target) {
        while (target != null && !(target instanceof PicksRow))
            target = target.getParent() instanceof View parent ? parent : null;
        focusedReel = (PicksRow) target;
    }

    void bind(ImageView view, File file, int width, int height, boolean crop, boolean alpha) {
        bind(view, file, width, height, crop, alpha, false);
    }

    void bind(ImageView view, File file, int width, int height, boolean crop, boolean alpha, boolean urgent) {
        bind(view,file,width,height,crop,alpha,urgent,null);
    }

    void bind(ImageView view, File file, int width, int height, boolean crop, boolean alpha, boolean urgent, String chartUrl) {
        bind(view, file, width, height, crop, alpha, urgent, chartUrl, null);
    }

    void bind(ImageView view, File file, int width, int height, boolean crop, boolean alpha, boolean urgent,
              String chartUrl, View placeholder) {
        bind(view, file, width, height, crop, alpha, urgent, chartUrl, placeholder, null);
    }

    void bind(ImageView view, File file, int width, int height, boolean crop, boolean alpha, boolean urgent,
              String chartUrl, View placeholder, Trending.Pick owner) {
        String key = (file == null ? "" : file.getAbsolutePath() + ':' + file.lastModified() + ':' + file.length())
                + '@' + width + 'x' + height + ':' + crop + ':' + alpha;
        if (chartUrl != null) key += ":" + chartUrl;
        Request previous = requests.get(view);
        if (previous != null && key.equals(previous.key)) {
            previous.owner = owner;
            return;
        }
        // A higher resolution or alternate for the same pick may replace the preview
        // in place. A recycled slot must never inherit artwork from another title.
        boolean keepPreview = previous != null && owner != null && previous.owner == owner
                && view.getDrawable() != null && !suspended;
        if (previous != null) remove(previous);
        view.setTag(R.id.img_state, key);
        if (closed) return;
        if (directory == null) directory = new File(view.getContext().getCacheDir(), "card-artwork-v1");
        Request request = new Request(view, file, key, width, height, crop, alpha, urgent, chartUrl, placeholder);
        request.owner = owner;
        Bitmap ready = suspended ? null : cache.get(key);
        request.loaded = ready != null;
        if (ready != null || placeholder != null && !keepPreview) request.show(ready);
        requests.put(view, request);
        view.addOnAttachStateChangeListener(request);
        if (view.isAttachedToWindow()) {
            observe(view.getRootView());
            // The next pre-draw handles all bindings together, including many cards refreshed in one row update.
            view.postInvalidateOnAnimation();
        }
    }

    private void observe(View root) {
        if (roots.containsKey(root)) return;
        ViewTreeObserver.OnPreDrawListener listener = () -> { refreshVisible(); return true; };
        root.getViewTreeObserver().addOnPreDrawListener(listener);
        roots.put(root, listener);
    }

    /** Called on layout/scroll frames; no file reads or decoding happen on this thread. */
    void refreshVisible() {
        if (closed || suspended) return;
        for (Request request : requests.values()) {
            ImageView view = request.view;
            boolean shown = view.isAttachedToWindow() && view.getWindowVisibility() == View.VISIBLE
                    && view.isShown() && view.getAlpha() > .01f;
            boolean visible = shown && view.getGlobalVisibleRect(visibleBounds);
            // Only the guard cards of an on-screen reel may decode ahead. Keep network
            // upgrades strictly visible, and promote a guard immediately on entry.
            boolean needed = visible || (shown && lookahead > 0 && request.nearReel());
            if (visible && !request.visible && request.task != null && queue.remove(request.task))
                queue.offerFirst(request.task);
            request.visible = visible;
            request.needed = needed;
            if (visible && request.chartUrl != null && request.upgrade == null && android.os.SystemClock.elapsedRealtime() >= request.upgradeAfter) {
                request.upgrade = () -> {
                    File sharp = ImdbPosters.resolve(view.getContext().getApplicationContext(),request.chartUrl,
                            request.file,request.width,Trending::downloadChartPoster);
                    main.post(() -> {
                        if (closed || requests.get(view) != request) return;
                        request.upgrade = null;
                        request.upgradeAfter = android.os.SystemClock.elapsedRealtime() + 30L*60*1000;
                        if (sharp != null) bind(view, sharp, request.width, request.height, request.crop,
                                request.alpha, request.urgent, null, request.placeholder, request.owner);
                    });
                };
                chartDownloads.execute(request.upgrade);
            }
            if (!needed) {
                cancel(request);
                if (request.loaded || request.view.getDrawable() != null) request.show(null);
                request.loaded = false;
            } else if (request.file != null && !request.loaded && request.task == null) {
                Bitmap ready = cache.get(request.key);
                if (ready != null) { request.show(ready); request.loaded = true; }
                else {
                    Task task = new Task(request);
                    request.task = task;
                    if (!visible) upcoming.add(task);
                    else if (request.urgent && worker.getPoolSize() > 0) queue.offerFirst(task);
                    else worker.execute(task);
                }
            }
        }
        for (Task task : upcoming) worker.execute(task);
        upcoming.clear();
    }

    private final class Request implements View.OnAttachStateChangeListener {
        final ImageView view;
        final File file;
        final String key;
        final int width, height;
        final boolean crop, alpha, urgent;
        boolean visible, needed, loaded;
        Trending.Pick owner;

        boolean nearReel() {
            if (placeholder == null) return false;
            View card = view;
            while (card.getParent() instanceof View parent) {
                if (parent instanceof PicksRow row) {
                    if (lookahead == 1 && row != focusedReel) return false;
                    if (!row.getLocalVisibleRect(visibleBounds)) return false;
                    int margin = lookahead * (card.getWidth() + Math.round(PicksRow.GAP * view.getResources().getDisplayMetrics().density));
                    return card.getRight() > visibleBounds.left - margin && card.getLeft() < visibleBounds.right + margin;
                }
                card = parent;
            }
            return false;
        }
        final String chartUrl;
        final View placeholder;
        Runnable upgrade;
        long upgradeAfter;
        Task task;
        Request(ImageView view, File file, String key, int width, int height, boolean crop, boolean alpha, boolean urgent,
                String chartUrl, View placeholder) {
            this.chartUrl=chartUrl;
            this.placeholder = placeholder;
            this.view=view; this.file=file; this.key=key; this.width=width; this.height=height;
            this.crop=crop; this.alpha=alpha; this.urgent=urgent;
        }
        void show(Bitmap bitmap) {
            if (bitmap == null) view.setImageDrawable(null);
            else view.setImageBitmap(bitmap);
            if (placeholder != null) placeholder.setVisibility(bitmap == null ? View.VISIBLE : View.INVISIBLE);
        }
        @Override public void onViewAttachedToWindow(View view) {
            observe(view.getRootView());
            view.postInvalidateOnAnimation();
        }
        @Override public void onViewDetachedFromWindow(View view) {
            needed=visible=false;
            cancel(this);
            show(null);
            loaded=false;
            unobserveUnused();
        }
    }

    private final class Task implements Runnable {
        final Request request;
        volatile boolean cancelled;
        Task(Request request) { this.request=request; }
        @Override public void run() {
            if (closed || cancelled) return;
            Bitmap bitmap = cache.get(request.key);
            if (bitmap == null) {
                bitmap = thumbnail(directory, request.key, request.file, request.width, request.height,
                        request.crop, request.alpha, write -> {
                            if (!cancelled && !closed) writer.execute(write);
                        });
                if (bitmap != null && !closed && !cancelled) {
                    bitmap.prepareToDraw();
                    // A decode may finish while Home is giving memory back to the player.
                    synchronized (cache) {
                        if (!closed && !cancelled) cache.put(request.key, bitmap);
                    }
                }
            }
            Bitmap result=bitmap;
            main.post(() -> {
                if (!closed && !cancelled && requests.get(request.view) == request && request.task == this) {
                    request.task=null;
                    // A failed decode is retried on the next bind/file change, not on every frame.
                    request.loaded=true;
                    if (request.needed && result != null) {
                        request.show(result);
                        if (request.visible && !firstImageShown) {
                            firstImageShown=true;
                            android.util.Log.i("SweepArtwork", "First visible thumbnail ready in "
                                    + (android.os.SystemClock.elapsedRealtime()-startedAt) + " ms");
                        }
                    }
                }
            });
        }
    }

    private void cancel(Request request) {
        if (request.upgrade != null && chartDownloads.remove(request.upgrade)) request.upgrade=null;
        if (request.task != null) {
            request.task.cancelled=true;
            worker.remove(request.task);
            request.task=null;
        }
    }

    private void remove(Request request) {
        cancel(request);
        request.view.removeOnAttachStateChangeListener(request);
        requests.remove(request.view);
        unobserveUnused();
    }

    private void unobserveUnused() {
        roots.entrySet().removeIf(entry -> {
            for (Request request : requests.values()) {
                if (request.view.isAttachedToWindow() && request.view.getRootView() == entry.getKey()) return false;
            }
            ViewTreeObserver observer=entry.getKey().getViewTreeObserver();
            if (observer.isAlive()) observer.removeOnPreDrawListener(entry.getValue());
            return true;
        });
    }

    /** Encoded display-size copies survive a process restart; original artwork stays untouched. */
    static Bitmap thumbnail(File directory, String key, File source, int width, int height, boolean crop, boolean alpha) {
        return thumbnail(directory, key, source, width, height, crop, alpha, Runnable::run);
    }

    private static Bitmap thumbnail(File directory, String key, File source, int width, int height,
                                    boolean crop, boolean alpha, java.util.concurrent.Executor writes) {
        File saved=new File(directory, ArtworkAssets.hash(key)+".img");
        if (saved.length() > 0 && saved.length() <= 4L * 1024 * 1024) {
            BitmapFactory.Options options=new BitmapFactory.Options();
            options.inPreferredConfig=alpha ? Bitmap.Config.ARGB_8888 : Bitmap.Config.RGB_565;
            options.inJustDecodeBounds=true;
            BitmapFactory.decodeFile(saved.getPath(), options);
            if (options.outWidth > 0 && options.outHeight > 0
                    && (long)options.outWidth * options.outHeight <= 4_000_000L) {
                options.inJustDecodeBounds=false;
                Bitmap ready=BitmapFactory.decodeFile(saved.getPath(),options);
                if (ready != null) {
                    long now = System.currentTimeMillis();
                    if (now - saved.lastModified() > 3600_000L) saved.setLastModified(now);
                    return ready;
                }
            }
        }
        Bitmap bitmap=decode(source,width,height,crop,alpha);
        if (bitmap == null) return null;
        writes.execute(() -> saveThumbnail(directory, saved, bitmap));
        return bitmap;
    }

    private static void saveThumbnail(File directory, File saved, Bitmap bitmap) {
        android.util.AtomicFile file=new android.util.AtomicFile(saved);
        FileOutputStream output=null;
        try {
            output=file.startWrite();
            if (!bitmap.compress(bitmap.hasAlpha() ? Bitmap.CompressFormat.PNG : Bitmap.CompressFormat.JPEG, 92, output))
                throw new java.io.IOException("Thumbnail encoding failed");
            file.finishWrite(output);
            prune(directory);
        } catch (Exception unavailable) { if (output != null) file.failWrite(output); }
    }

    private static final java.util.regex.Pattern PREVIEW = java.util.regex.Pattern.compile("[a-f0-9]{64}\\.img");
    private record Preview(File file, long lastUsed, long size) {}

    private static void prune(File directory) {
        File[] files = directory.listFiles((root, name) -> PREVIEW.matcher(name).matches());
        if (files == null) return;
        long bytes = 0;
        for (File file : files) bytes += file.length();
        if (files.length <= 192 && bytes <= DISK_BYTES) return;
        // Sample once. Comparing changing timestamps inside sort is costly and can violate its contract.
        Preview[] entries = new Preview[files.length];
        for (int i = 0; i < files.length; i++) {
            File file = files[i];
            entries[i] = new Preview(file, file.lastModified(), file.length());
        }
        Arrays.sort(entries, (a, b) -> Long.compare(b.lastUsed(), a.lastUsed()));
        bytes = 0;
        for (int i = 0; i < entries.length; i++) {
            bytes += entries[i].size();
            if (i >= 192 || bytes > DISK_BYTES) entries[i].file().delete();
        }
    }

    static Bitmap decode(File file, int width, int height, boolean crop, boolean alpha) {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(file.getPath(), options);
        if (options.outWidth <= 0 || options.outHeight <= 0) return null;
        int sourceWidth = options.outWidth, sourceHeight = options.outHeight;
        width = Math.max(1, width); height = Math.max(1, height);
        float scale = Math.min(1f, crop ? Math.max(width / (float) options.outWidth, height / (float) options.outHeight)
                : Math.min(width / (float) options.outWidth, height / (float) options.outHeight));
        options.inSampleSize = 1;
        while (options.inSampleSize <= 128 && 1f / (options.inSampleSize * 2) >= scale) options.inSampleSize *= 2;
        options.inJustDecodeBounds = false;
        options.inPreferredConfig = alpha ? Bitmap.Config.ARGB_8888 : Bitmap.Config.RGB_565;
        Bitmap bitmap = BitmapFactory.decodeFile(file.getPath(), options);
        if (bitmap == null) return null;
        // Exact display size after inexpensive subsampling. Never enlarge the source or sharpen it.
        int w = Math.max(1, Math.round(sourceWidth * scale));
        int h = Math.max(1, Math.round(sourceHeight * scale));
        if (bitmap.getWidth() != w || bitmap.getHeight() != h) {
            Bitmap scaled = Bitmap.createScaledBitmap(bitmap, w, h, true);
            if (scaled != bitmap) bitmap.recycle();
            bitmap = scaled;
        }
        return bitmap;
    }

    void clear(View view) {
        if (view instanceof ImageView) {
            Request request=requests.get(view);
            if (request != null) {
                remove(request);
                request.show(null);
            } else ((ImageView) view).setImageDrawable(null);
            view.setTag(R.id.img_state,null);
        }
        if (view instanceof ViewGroup) {
            ViewGroup group=(ViewGroup)view;
            for(int i=0;i<group.getChildCount();i++)clear(group.getChildAt(i));
        }
    }

    void setBudget(ArtworkBudget budget) {
        if (closed) return;
        // Constrained sets get one neighbour on each side of just the focused row.
        // Android trim callbacks supply no reliable free-memory reading, so stop preloading.
        lookahead = budget.cacheBytes() > ArtworkBudget.MIB ? 2 :
                budget.available() >= 96L * ArtworkBudget.MIB ? 1 : 0;
        if (cache.maxSize() != budget.cacheBytes()) cache.resize(budget.cacheBytes());
    }

    // Retain just the displayed posters on a normal switch for a warm return.
    // Under pressure drop the drawable references as well, preserving the bindings.
    void suspend() {
        suspended = true;
        writer.getQueue().clear();
        for (Request request : requests.values()) {
            if (!request.visible) {
                request.show(null);
                request.loaded = false;
            }
            request.needed = request.visible = false;
            cancel(request);
        }
        cache.evictAll();
    }

    void releaseCachedBitmaps() {
        if (suspended) {
            for (Request request : requests.values()) {
                request.show(null);
                request.loaded = false;
            }
        }
        cache.evictAll();
    }

    void resume() {
        if (!suspended || closed) return;
        suspended = false;
        for (View root : roots.keySet()) root.postInvalidateOnAnimation();
    }

    @Override public void close() {
        closed = true;
        focusedReel = null;
        for (Request request : new ArrayList<>(requests.values())) remove(request);
        for (Map.Entry<View, ViewTreeObserver.OnPreDrawListener> entry : roots.entrySet()) {
            ViewTreeObserver observer=entry.getKey().getViewTreeObserver();
            if (observer.isAlive()) observer.removeOnPreDrawListener(entry.getValue());
        }
        roots.clear(); chartDownloads.shutdownNow(); writer.shutdownNow(); worker.shutdownNow(); cache.evictAll();
    }
}

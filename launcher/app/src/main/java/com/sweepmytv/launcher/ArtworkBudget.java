package com.sweepmytv.launcher;

import android.app.ActivityManager;
import android.content.Context;

/** One off-main sample for both the header and the in-memory poster cache. */
record ArtworkBudget(long available, int cacheBytes) {
    static final int MIB = 1024 * 1024;

    static ArtworkBudget from(long total, long free, long threshold, boolean pressure, boolean lowRam) {
        // Some vendor kernels report more available RAM than physical RAM.
        boolean valid = total > 0 && free >= 0 && free <= total;
        long available = valid ? free : -1;
        int mib;
        if (pressure || valid && free <= Math.max(192L * MIB, threshold)) mib = 1;
        else if (!valid || lowRam || total <= 1536L * MIB) mib = 2;
        else if (total <= 2048L * MIB || free < 512L * MIB) mib = 4;
        else mib = 8;
        return new ArtworkBudget(available, mib * MIB);
    }

    static ArtworkBudget read(Context context) {
        try {
            ActivityManager manager = context.getSystemService(ActivityManager.class);
            if (manager != null) {
                ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
                manager.getMemoryInfo(info);
                return from(info.totalMem, info.availMem, info.threshold, info.lowMemory, manager.isLowRamDevice());
            }
        } catch (RuntimeException unavailable) { /* Vendor firmware can deny memory statistics. */ }
        return from(0, -1, 0, false, false);
    }
}

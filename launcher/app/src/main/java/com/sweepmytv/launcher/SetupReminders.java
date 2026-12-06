package com.sweepmytv.launcher;

import android.content.SharedPreferences;

import java.time.LocalDateTime;

final class SetupReminders {
    private static final String LAST_SLOT = "last_slot";
    private static final int MORNING_HOUR = 9;
    private static final int EVENING_HOUR = 18;

    private SetupReminders() {}

    /** Claim the current local window once. Older windows are never replayed. */
    static boolean takeSlot(SharedPreferences prefs, LocalDateTime now) {
        if (now.getHour() < MORNING_HOUR) return false;
        long window = 2 * now.toLocalDate().toEpochDay() + (now.getHour() < EVENING_HOUR ? 0 : 1);
        if (window <= prefs.getLong(LAST_SLOT, Long.MIN_VALUE)) return false;
        prefs.edit().putLong(LAST_SLOT, window).apply();
        return true;
    }
}

package com.ashkanrafiee.balance;

import android.content.Context;

import java.util.TimeZone;

/** Which seasonal effect the dashboard hero shows: automatic by Jalali month,
 *  or a manual override from Settings (so every season can be previewed any
 *  day of the year). Persisted in the season_overlay preferences. */
final class SeasonMode {
    enum Season { SPRING, SUMMER, AUTUMN, WINTER }

    static final String[] MODES = {"auto", "spring", "summer", "autumn", "winter"};

    private static final String PREFS = "season_overlay";
    private static final String KEY = "mode";

    private SeasonMode() {}

    static String mode(Context context) {
        String value = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY, MODES[0]);
        for (String m : MODES) if (m.equals(value)) return value;
        return MODES[0];
    }

    static void setMode(Context context, String mode) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY, mode == null ? MODES[0] : mode).apply();
    }

    static int modeIndex(Context context) {
        String m = mode(context);
        for (int i = 0; i < MODES.length; i++) if (MODES[i].equals(m)) return i;
        return 0;
    }

    static Season current(Context context) {
        switch (mode(context)) {
            case "spring": return Season.SPRING;
            case "summer": return Season.SUMMER;
            case "autumn": return Season.AUTUMN;
            case "winter": return Season.WINTER;
            default: return autoSeason(System.currentTimeMillis());
        }
    }

    /** Jalali month -> season: Farvardin-Ordibehesht-Khordad spring,
     *  Tir-Mordad-Shahrivar summer, Mehr-Aban-Azar autumn, Dey-Bahman-Esfand winter. */
    static Season autoSeason(long nowMs) {
        int month = MonthBuckets.jalaliOf(nowMs, TimeZone.getDefault())[1];
        if (month >= 1 && month <= 3) return Season.SPRING;
        if (month >= 4 && month <= 6) return Season.SUMMER;
        if (month >= 7 && month <= 9) return Season.AUTUMN;
        return Season.WINTER;
    }
}

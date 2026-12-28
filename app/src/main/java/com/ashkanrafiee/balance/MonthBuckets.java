package com.ashkanrafiee.balance;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;

/** Jalali month bucketing of money movements: the shared arithmetic behind the
 *  monthly report, the 12-month comparison chart and category budgets.
 *  Pure Java (JalaliCalendar is arithmetic-only), so it is JVM-testable. */
final class MonthBuckets {

    static final class Bucket {
        final int year;
        final int month;
        long income;   // sum of positive amounts, rials
        long expense;  // sum of |negative amounts|, rials
        Bucket(int year, int month) { this.year = year; this.month = month; }
        int key() { return year * 100 + month; }
        long net() { return income - expense; }
    }

    private MonthBuckets() {}

    static int[] jalaliOf(long millis, TimeZone tz) {
        Calendar c = Calendar.getInstance(tz);
        c.setTimeInMillis(millis);
        JalaliCalendar j = JalaliCalendar.fromGregorian(c.get(Calendar.YEAR),
                c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH));
        return new int[]{j.year, j.month, j.day};
    }

    /** Sums parallel date/amount arrays into Jalali-month buckets. */
    static Map<Integer, Bucket> byMonth(long[] dates, long[] amounts, TimeZone tz) {
        Map<Integer, Bucket> out = new LinkedHashMap<>();
        if (dates == null || amounts == null) return out;
        int n = Math.min(dates.length, amounts.length);
        for (int i = 0; i < n; i++) {
            int[] ym = jalaliOf(dates[i], tz);
            Integer key = ym[0] * 100 + ym[1];
            Bucket b = out.get(key);
            if (b == null) { b = new Bucket(ym[0], ym[1]); out.put(key, b); }
            if (amounts[i] > 0) b.income += amounts[i];
            else b.expense += -amounts[i];
        }
        return out;
    }

    /** The {@code count} buckets ending at (endYear,endMonth) inclusive, oldest
     *  first, zero-filled where the map has no data. */
    static List<Bucket> series(Map<Integer, Bucket> map, int endYear, int endMonth, int count) {
        List<Bucket> out = new ArrayList<>();
        int idx = endYear * 12 + (endMonth - 1);
        for (int i = count - 1; i >= 0; i--) {
            int at = idx - i;
            int y = at / 12;
            int m = at % 12 + 1;
            Bucket b = map == null ? null : map.get(y * 100 + m);
            out.add(b == null ? new Bucket(y, m) : b);
        }
        return out;
    }

    static int[] monthBefore(int year, int month) {
        int idx = year * 12 + (month - 1) - 1;
        return new int[]{idx / 12, idx % 12 + 1};
    }
}

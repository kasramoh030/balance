package com.ashkanrafiee.balance;

import java.math.BigInteger;
import java.util.Calendar;
import java.util.List;
import java.util.function.Predicate;

/**
 * The 30-day balance trend drawn on the dashboard hero (the redesign's sparkline).
 *
 * <p>The series is derived the honest way round: the current total is the anchor the bank
 * messages themselves reported, and each earlier point is that total with every parsed
 * movement after it added back. Nothing is invented — a movement whose message never arrived
 * simply does not move the line — and the last point is pinned to the total exactly as the
 * dashboard computed it, so the chart can never disagree with the figure above it.
 */
final class DashboardTrend {
    static final int DAYS = 30;

    private DashboardTrend() { }

    /**
     * One total per day for the last {@link #DAYS} days, oldest first, rials. {@code included}
     * decides whether a transaction belongs to the accounts counted in {@code totalNow};
     * future-dated movements never enter the sums.
     */
    static BigInteger[] series(List<Transaction> transactions, BigInteger totalNow,
            Predicate<Transaction> included, long nowMs) {
        BigInteger[] points = new BigInteger[DAYS];
        if (totalNow == null) totalNow = BigInteger.ZERO;
        if (transactions == null || included == null) {
            java.util.Arrays.fill(points, totalNow);
            return points;
        }
        Calendar calendar = Calendar.getInstance();
        calendar.setTimeInMillis(nowMs);
        calendar.set(Calendar.HOUR_OF_DAY, 23);
        calendar.set(Calendar.MINUTE, 59);
        calendar.set(Calendar.SECOND, 59);
        calendar.set(Calendar.MILLISECOND, 999);
        long endOfToday = calendar.getTimeInMillis();
        long dayMs = 86_400_000L;

        // Net movement after each day boundary, computed back-to-front so each point reuses
        // the suffix sum of the next: points[i] = totalNow - (movements after end of day i).
        BigInteger after = BigInteger.ZERO;
        // Transactions are not guaranteed sorted, so bucket the in-window ones by boundary
        // instead of sweeping: suffix sums over day buckets keep this O(n + days).
        BigInteger[] byDay = new BigInteger[DAYS];
        java.util.Arrays.fill(byDay, BigInteger.ZERO);
        for (Transaction transaction : transactions) {
            if (transaction == null || transaction.date > nowMs) continue;
            long ageDays = (endOfToday - transaction.date) / dayMs;
            if (ageDays < 0 || ageDays >= DAYS) continue;
            if (!included.test(transaction)) continue;
            int bucket = DAYS - 1 - (int) ageDays;
            byDay[bucket] = byDay[bucket].add(BigInteger.valueOf(transaction.amount));
        }
        for (int i = DAYS - 1; i >= 0; i--) {
            points[i] = totalNow.subtract(after);
            after = after.add(byDay[i]);
        }
        // The anchor point is the dashboard total itself, whatever the window math says.
        points[DAYS - 1] = totalNow;
        return points;
    }

    /** Net change across the window: last point minus first. */
    static BigInteger delta(BigInteger[] series) {
        if (series == null || series.length < 2) return BigInteger.ZERO;
        return series[series.length - 1].subtract(series[0]);
    }
}

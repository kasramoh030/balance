package com.ashkanrafiee.balance;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Detects likely recurring debits (rent, subscriptions, installments) from the
 *  transaction history: same bank, same absolute amount, at least three times,
 *  with every gap between consecutive debits inside a monthly window (20-40
 *  days) and a median gap of 25-35 days. Deliberately strict: a suggestion the
 *  user must dismiss is worse than a missed one. Pure Java, JVM-testable. */
final class RecurringDetector {
    static final long DAY_MS = 86400000L;

    static final class Tx {
        final long date;
        final long amount; // signed rials; debits are negative
        final String bank;
        final String label;
        Tx(long date, long amount, String bank, String label) {
            this.date = date; this.amount = amount; this.bank = bank; this.label = label;
        }
    }

    static final class Suggestion {
        final long amount; // absolute value, rials
        final String bank;
        final String label;
        final int count;
        final long lastDate;
        final long nextDate;
        Suggestion(long amount, String bank, String label, int count, long lastDate, long nextDate) {
            this.amount = amount; this.bank = bank; this.label = label;
            this.count = count; this.lastDate = lastDate; this.nextDate = nextDate;
        }
    }

    private RecurringDetector() {}

    static List<Suggestion> detect(List<Tx> txs) {
        List<Suggestion> out = new ArrayList<>();
        if (txs == null || txs.isEmpty()) return out;
        Map<String, List<Tx>> groups = new LinkedHashMap<>();
        for (Tx t : txs) {
            if (t == null || t.amount >= 0) continue;
            String key = (t.bank == null ? "" : t.bank) + "|" + (-t.amount);
            List<Tx> g = groups.get(key);
            if (g == null) { g = new ArrayList<>(); groups.put(key, g); }
            g.add(t);
        }
        for (List<Tx> g : groups.values()) {
            if (g.size() < 3) continue;
            Collections.sort(g, Comparator.comparingLong((Tx t) -> t.date));
            // Collapse near-simultaneous duplicates (same debit recorded twice).
            List<Tx> clean = new ArrayList<>();
            for (Tx t : g) {
                if (!clean.isEmpty()
                        && t.date - clean.get(clean.size() - 1).date < 20L * 3600000L) continue;
                clean.add(t);
            }
            if (clean.size() < 3) continue;
            List<Long> gaps = new ArrayList<>();
            boolean monthly = true;
            for (int i = 1; i < clean.size(); i++) {
                long days = Math.round((clean.get(i).date - clean.get(i - 1).date) / (double) DAY_MS);
                if (days < 20 || days > 40) { monthly = false; break; }
                gaps.add(days);
            }
            if (!monthly) continue;
            Collections.sort(gaps);
            long median = gaps.get(gaps.size() / 2);
            if (median < 25 || median > 35) continue;
            Tx last = clean.get(clean.size() - 1);
            String label = last.label == null ? "" : last.label.trim();
            out.add(new Suggestion(-last.amount, last.bank, label, clean.size(),
                    last.date, last.date + median * DAY_MS));
        }
        Collections.sort(out, Comparator.comparingLong((Suggestion s) -> s.lastDate));
        Collections.reverse(out);
        return out;
    }
}

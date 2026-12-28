package com.ashkanrafiee.balance;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Pure decision logic for smart alerts. The Android side (PlanningAlerts) only
 *  gathers balances/transactions, calls {@link #evaluate}, posts a notification
 *  per fired alert and persists the returned dedupe keys. JVM-testable. */
final class AlertRules {
    static final int LOW_BALANCE = 1;
    static final int LARGE_TX = 2;
    static final int SALARY = 3;
    static final long RECENT_WINDOW_MS = 48L * 3600000L;

    static final class Rule {
        final String id;
        final int type;
        final String bankKey; // "bank|account" or plain bank name; empty for LARGE_TX/SALARY
        final long threshold; // rials
        final boolean enabled;
        Rule(String id, int type, String bankKey, long threshold, boolean enabled) {
            this.id = id; this.type = type; this.bankKey = bankKey == null ? "" : bankKey;
            this.threshold = threshold; this.enabled = enabled;
        }
    }

    static final class TxLite {
        final long date;
        final long amount;
        final String sig;
        final String bank;
        final String account;
        final String text;
        TxLite(long date, long amount, String sig, String bank, String account, String text) {
            this.date = date; this.amount = amount; this.sig = sig;
            this.bank = bank; this.account = account; this.text = text;
        }
        String bankKey() { return (bank == null ? "" : bank) + "|" + (account == null ? "" : account); }
    }

    static final class Fired {
        final String key;    // dedupe key, persisted by the caller
        final Rule rule;
        final String detail; // balance key or transaction sig, for the notification text
        Fired(String key, Rule rule, String detail) {
            this.key = key; this.rule = rule; this.detail = detail;
        }
    }

    private AlertRules() {}

    /** {@code latestBalances}: "bank|account" -> newest known balance (rials).
     *  {@code firedKeys}: keys already notified; {@code todayStamp}: "yyyy-MM-dd" style day id. */
    static List<Fired> evaluate(List<Rule> rules, Map<String, Long> latestBalances,
            List<TxLite> recent, Set<String> firedKeys, String todayStamp, long nowMs) {
        List<Fired> out = new ArrayList<>();
        if (rules == null) return out;
        for (Rule rule : rules) {
            if (rule == null || !rule.enabled) continue;
            if (rule.type == LOW_BALANCE) {
                if (latestBalances == null) continue;
                for (Map.Entry<String, Long> e : latestBalances.entrySet()) {
                    String key = e.getKey();
                    String bankOnly = key.contains("|") ? key.substring(0, key.indexOf('|')) : key;
                    boolean match = rule.bankKey.isEmpty() || rule.bankKey.equals(key)
                            || rule.bankKey.equals(bankOnly);
                    if (!match || e.getValue() == null) continue;
                    if (e.getValue() < rule.threshold) {
                        String firedKey = "low|" + key + "|" + todayStamp;
                        if (!contains(firedKeys, firedKey) && !containsHit(out, firedKey)) {
                            out.add(new Fired(firedKey, rule, key));
                        }
                    }
                }
            } else if (rule.type == LARGE_TX || rule.type == SALARY) {
                if (recent == null) continue;
                for (TxLite t : recent) {
                    if (t == null || nowMs - t.date > RECENT_WINDOW_MS || t.date > nowMs) continue;
                    boolean hit;
                    if (rule.type == LARGE_TX) {
                        hit = t.amount < 0 && -t.amount >= rule.threshold && rule.threshold > 0;
                    } else {
                        hit = t.amount > 0
                                && MoneyCategories.SALARY.equals(MoneyCategories.classify(t.text, t.amount));
                    }
                    if (!hit) continue;
                    String firedKey = (rule.type == LARGE_TX ? "large|" : "salary|") + t.sig;
                    if (t.sig != null && !t.sig.isEmpty()
                            && !contains(firedKeys, firedKey) && !containsHit(out, firedKey)) {
                        out.add(new Fired(firedKey, rule, t.sig));
                    }
                }
            }
        }
        return out;
    }

    private static boolean contains(Set<String> set, String value) {
        return set != null && set.contains(value);
    }

    private static boolean containsHit(List<Fired> list, String key) {
        for (Fired f : list) if (f.key.equals(key)) return true;
        return false;
    }
}

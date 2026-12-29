package com.ashkanrafiee.balance;

import android.content.Context;
import android.content.SharedPreferences;

/** Sender numbers the app has learned belong to a known bank.
 *
 *  <p>Some banks re-send every SMS from a second number that is not in the
 *  static {@link BankRules} alias tables. During a scan the app records the
 *  senderless digest of every recognized message and of every message from an
 *  unresolved sender; when an unresolved sender turns out to have delivered at
 *  least two copies byte-identical to one recognized bank's messages, that
 *  sender is learned here as a second number of the bank (see
 *  {@code BalanceData.learnSendersFromDuplicateCopies}). A single identical
 *  copy could be a forward, so one copy never teaches the app anything.
 *
 *  <p>Table resolution always wins: a sender the tables already resolve is
 *  never stored, and {@link #bankFor} is only consulted when
 *  {@code BankRules.resolve} returned null. The store is capped so a stray
 *  number can never grow it without bound. */
final class LearnedSenders {
    private static final String PREFS = "learned_senders";
    private static final int MAX_LEARNED = 64;

    private LearnedSenders() { }

    static String bankFor(Context context, String sender) {
        if (context == null || sender == null) return null;
        String key = sender.trim();
        if (key.isEmpty()) return null;
        try {
            return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(key, null);
        } catch (Exception ignored) {
            return null;
        }
    }

    static void learn(Context context, String sender, String bank) {
        if (context == null || sender == null || bank == null) return;
        String key = sender.trim();
        if (key.isEmpty() || BankRules.resolve(key) != null) return;
        try {
            SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            if (!prefs.contains(key) && prefs.getAll().size() >= MAX_LEARNED) return;
            prefs.edit().putString(key, bank).apply();
        } catch (Exception ignored) { }
    }
}

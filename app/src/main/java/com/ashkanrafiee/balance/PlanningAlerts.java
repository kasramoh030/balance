package com.ashkanrafiee.balance;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Smart-alert evaluation (feature 2): gathers latest balances and recent
 *  transactions, asks the pure AlertRules logic what fires, posts Android
 *  notifications, and persists the dedupe keys so an alert fires once.
 *  Called from MainActivity.onResume on its own thread; fully local. */
final class PlanningAlerts {
    static final String CHANNEL = "planning_alerts";

    private PlanningAlerts() {}

    static void evaluate(Context context) {
        Context app = context.getApplicationContext();
        new Thread(() -> {
            try { evaluateBlocking(app); } catch (RuntimeException ignored) { }
            try { NextDueWidgetProvider.updateAll(app); } catch (RuntimeException ignored) { }
        }, "planning-alerts").start();
    }

    /** Runs the full evaluation synchronously; returns how many alerts fired. */
    static int evaluateBlocking(Context context) {
        List<AlertRules.Rule> rules = AlertStore.rules(context);
        boolean anyEnabled = false;
        for (AlertRules.Rule r : rules) if (r.enabled) { anyEnabled = true; break; }
        if (!anyEnabled) return 0;

        List<Transaction> txs;
        try {
            txs = BalanceData.readTransactions(context);
        } catch (RuntimeException e) {
            return 0;
        }
        if (txs == null) txs = new ArrayList<>();

        List<Transaction> sorted = new ArrayList<>(txs);
        sorted.sort((a, b) -> Long.compare(b.date, a.date));

        Map<String, Long> latestBalances = new LinkedHashMap<>();
        Map<String, Transaction> latestTxByKey = new LinkedHashMap<>();
        for (Transaction t : sorted) {
            String key = bankKey(t);
            if (t.balance != null && !latestBalances.containsKey(key)) {
                latestBalances.put(key, t.balance);
                latestTxByKey.put(key, t);
            }
        }

        List<AlertRules.TxLite> recent = new ArrayList<>();
        Map<String, Transaction> txBySig = new LinkedHashMap<>();
        for (Transaction t : txs) {
            String sig = t.sig != null && !t.sig.isEmpty() ? t.sig
                    : (bankKey(t) + "|" + t.date + "|" + t.amount);
            recent.add(new AlertRules.TxLite(t.date, t.amount, sig, t.bank, t.account, t.content));
            txBySig.put(sig, t);
        }

        long now = System.currentTimeMillis();
        String stamp = new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date(now));
        Set<String> firedKeys = AlertStore.firedKeys(context);
        List<AlertRules.Fired> fired = AlertRules.evaluate(
                rules, latestBalances, recent, firedKeys, stamp, now);
        if (fired.isEmpty()) return 0;

        ensureChannel(context);
        NotificationManager manager =
                (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) return 0;
        List<String> newKeys = new ArrayList<>();
        for (AlertRules.Fired f : fired) {
            String title;
            String body;
            if (f.rule.type == AlertRules.LOW_BALANCE) {
                title = context.getString(R.string.alert_low_title);
                String label = accountLabel(f.detail);
                Long bal = latestBalances.get(f.detail);
                body = context.getString(R.string.alert_low_body, label,
                        PlanningFormats.amount(context, bal == null ? 0 : bal));
            } else if (f.rule.type == AlertRules.LARGE_TX) {
                title = context.getString(R.string.alert_large_title);
                Transaction t = txBySig.get(f.detail);
                body = t == null ? "" : PlanningFormats.amount(context, t.amount)
                        + " • " + (t.bank == null ? "" : t.bank)
                        + " • " + PlanningFormats.dateLabel(context, t.date);
            } else {
                title = context.getString(R.string.alert_salary_title);
                Transaction t = txBySig.get(f.detail);
                body = t == null ? "" : context.getString(R.string.alert_salary_body,
                        PlanningFormats.amount(context, t.amount),
                        t.bank == null ? "" : t.bank);
            }
            Intent tap = new Intent(context, AlertsActivity.class);
            PendingIntent pi = PendingIntent.getActivity(context,
                    (f.key.hashCode() & 0x7fffffff) | 1, tap,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            Notification n = new Notification.Builder(context, CHANNEL)
                    .setSmallIcon(android.R.drawable.ic_dialog_alert)
                    .setContentTitle(title)
                    .setContentText(body)
                    .setStyle(new Notification.BigTextStyle().bigText(body))
                    .setContentIntent(pi)
                    .setAutoCancel(true)
                    .build();
            manager.notify((f.key.hashCode() & 0x7fffffff) | 1, n);
            newKeys.add(f.key);
        }
        AlertStore.markFired(context, newKeys, stamp);
        return fired.size();
    }

    static String bankKey(Transaction t) {
        return (t.bank == null ? "" : t.bank) + "|" + (t.account == null ? "" : t.account);
    }

    /** "Melli ••6037" style label for a "bank|account" key. */
    static String accountLabel(String bankKey) {
        if (bankKey == null) return "";
        int i = bankKey.indexOf('|');
        if (i < 0) return bankKey;
        String bank = bankKey.substring(0, i);
        String account = bankKey.substring(i + 1);
        if (account.length() > 4) account = "••" + account.substring(account.length() - 4);
        return account.isEmpty() ? bank : bank + " " + account;
    }

    private static void ensureChannel(Context context) {
        NotificationManager manager =
                (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) return;
        if (manager.getNotificationChannel(CHANNEL) == null) {
            manager.createNotificationChannel(new NotificationChannel(CHANNEL,
                    context.getString(R.string.alert_channel_name),
                    NotificationManager.IMPORTANCE_DEFAULT));
        }
    }
}

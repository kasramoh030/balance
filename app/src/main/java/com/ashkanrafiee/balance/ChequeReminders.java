package com.ashkanrafiee.balance;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;

import java.util.List;

/** Schedules the two cheque alarms (due-3d and due-day) with exact alarms when
 *  permitted, falling back to inexact alarms. Re-armed on boot/time change by
 *  ChequeBootReceiver and whenever the cheques screen is used. */
final class ChequeReminders {
    static final String CHANNEL = "cheques";
    static final String EXTRA_ID = "cheque_id";
    static final String EXTRA_WHICH = "cheque_which"; // 0 = three days before, 1 = due day
    private static final long DAY_MS = 86400000L;

    private ChequeReminders() {}

    static void scheduleAll(Context context) {
        List<ChequeStore.Cheque> all;
        try {
            all = ChequeStore.cheques(context);
        } catch (RuntimeException e) {
            return;
        }
        for (ChequeStore.Cheque c : all) {
            if (!c.done) scheduleOne(context, c);
        }
    }

    static void scheduleOne(Context context, ChequeStore.Cheque cheque) {
        if (cheque == null || cheque.done) return;
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        long now = System.currentTimeMillis();
        scheduleAt(context, am, cheque, cheque.dueMs - 3 * DAY_MS, 0, now);
        scheduleAt(context, am, cheque, cheque.dueMs, 1, now);
    }

    static void cancel(Context context, ChequeStore.Cheque cheque) {
        if (cheque == null) return;
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        for (int which = 0; which <= 1; which++) {
            PendingIntent pi = pending(context, cheque.id, which, false);
            if (pi != null) am.cancel(pi);
        }
    }

    private static void scheduleAt(Context context, AlarmManager am, ChequeStore.Cheque cheque,
            long triggerMs, int which, long now) {
        if (triggerMs <= now) return;
        PendingIntent pi = pending(context, cheque.id, which, true);
        if (pi == null) return;
        try {
            if (android.os.Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi);
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi);
            }
        } catch (SecurityException e) {
            try { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi); }
            catch (RuntimeException ignored) { }
        }
    }

    private static PendingIntent pending(Context context, String chequeId, int which, boolean create) {
        Intent intent = new Intent(context, ChequeAlarmReceiver.class);
        intent.putExtra(EXTRA_ID, chequeId);
        intent.putExtra(EXTRA_WHICH, which);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        if (!create) return PendingIntent.getBroadcast(context, requestCode(chequeId, which), intent,
                PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);
        return PendingIntent.getBroadcast(context, requestCode(chequeId, which), intent, flags);
    }

    private static int requestCode(String chequeId, int which) {
        return ((chequeId.hashCode() & 0x3fffffff) << 1) | which;
    }
}

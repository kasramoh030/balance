package com.ashkanrafiee.balance;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Posts the cheque reminder when a ChequeReminders alarm fires. */
public final class ChequeAlarmReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null) return;
        String id = intent.getStringExtra(ChequeReminders.EXTRA_ID);
        int which = intent.getIntExtra(ChequeReminders.EXTRA_WHICH, 1);
        ChequeStore.Cheque cheque;
        try {
            cheque = ChequeStore.find(context, id);
        } catch (RuntimeException e) {
            return;
        }
        if (cheque == null || cheque.done) return;

        NotificationManager manager =
                (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) return;
        if (manager.getNotificationChannel(ChequeReminders.CHANNEL) == null) {
            manager.createNotificationChannel(new NotificationChannel(ChequeReminders.CHANNEL,
                    context.getString(R.string.cheque_channel_name),
                    NotificationManager.IMPORTANCE_DEFAULT));
        }
        String label = !cheque.payee.isEmpty() ? cheque.payee : cheque.sayyadId;
        String body = context.getString(R.string.cheque_body, label,
                PlanningFormats.amount(context, cheque.amountRials));
        Intent tap = new Intent(context, ChequesActivity.class);
        PendingIntent pi = PendingIntent.getActivity(context,
                (id.hashCode() & 0x7fffffff) | 1, tap,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(context, ChequeReminders.CHANNEL)
                .setSmallIcon(android.R.drawable.ic_dialog_alert)
                .setContentTitle(context.getString(which == 0
                        ? R.string.cheque_soon_title : R.string.cheque_due_title))
                .setContentText(body)
                .setStyle(new Notification.BigTextStyle().bigText(body))
                .setContentIntent(pi)
                .setAutoCancel(true)
                .build();
        manager.notify((id.hashCode() & 0x7fffffff) | 1, n);
    }
}

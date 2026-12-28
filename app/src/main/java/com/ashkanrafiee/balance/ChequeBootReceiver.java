package com.ashkanrafiee.balance;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Re-arms cheque reminders after reboot, time/timezone changes and app updates. */
public final class ChequeBootReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null) return;
        ChequeReminders.scheduleAll(context.getApplicationContext());
    }
}

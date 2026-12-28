package com.ashkanrafiee.balance;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;

import java.util.List;

/** Home-screen widget showing the nearest upcoming commitment due date and
 *  amount (feature 8). Tapping opens the commitments screen. Updates happen on
 *  the system widget cadence and whenever planning changes commitments. */
public final class NextDueWidgetProvider extends AppWidgetProvider {

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] appWidgetIds) {
        for (int id : appWidgetIds) updateOne(context, manager, id);
    }

    static void updateAll(Context context) {
        try {
            AppWidgetManager manager = AppWidgetManager.getInstance(context);
            int[] ids = manager.getAppWidgetIds(
                    new ComponentName(context, NextDueWidgetProvider.class));
            for (int id : ids) updateOne(context, manager, id);
        } catch (RuntimeException ignored) { }
    }

    private static void updateOne(Context context, AppWidgetManager manager, int appWidgetId) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_next_due);
        String name = context.getString(R.string.widget_next_due_empty);
        String when = "";
        String amount = "";
        try {
            List<Commitment> commitments = CommitmentStore.read(context);
            CalendarSystem cal = PlanningFormats.displayCalendar(context);
            long now = System.currentTimeMillis();
            Long bestDue = null;
            Commitment best = null;
            if (commitments != null) {
                for (Commitment c : commitments) {
                    Long due = Commitment.nextDue(c, cal, now);
                    if (due == null) continue;
                    if (bestDue == null || due < bestDue) { bestDue = due; best = c; }
                }
            }
            if (best != null && bestDue != null) {
                name = best.name == null ? "" : best.name;
                when = PlanningFormats.dateLabel(context, bestDue);
                amount = PlanningFormats.amount(context, best.amount);
            }
        } catch (Exception ignored) { }
        views.setTextViewText(R.id.nd_title, context.getString(R.string.widget_next_due_title));
        views.setTextViewText(R.id.nd_name, name);
        views.setTextViewText(R.id.nd_when, when);
        views.setTextViewText(R.id.nd_amount, amount);
        Intent tap = new Intent(context, CommitmentsActivity.class);
        PendingIntent pi = PendingIntent.getActivity(context, 77, tap,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        views.setOnClickPendingIntent(R.id.widget_next_due_root, pi);
        manager.updateAppWidget(appWidgetId, views);
    }
}

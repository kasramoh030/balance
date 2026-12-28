package com.ashkanrafiee.balance;

import android.content.Intent;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Financial-planning hub: one entry point (from Settings and the launcher
 *  shortcut) to categories/budgets, alerts, goals, cheques, recurring
 *  detection, the installment calculator and the monthly report. */
public final class PlanningActivity extends PlanningBaseActivity {

    @Override
    protected void buildContent(LinearLayout root) {
        TextView title = heading(getString(R.string.planning_title), 26);
        root.addView(title, margin(0, 4, 0, 0));
        TextView sub = label(getString(R.string.planning_subtitle), 13.5f, muted);
        sub.setLineSpacing(dp(2), 1.15f);
        root.addView(sub, margin(0, 4, 0, 12));

        LinearLayout card = card();
        card.addView(navRow(ProtoIcons.Icon.TAG, getString(R.string.planning_categories_title),
                getString(R.string.planning_categories_text),
                () -> startActivity(new Intent(this, CategoriesActivity.class))), margin(0, 0, 0, 0));
        card.addView(navRow(ProtoIcons.Icon.ALERT, getString(R.string.planning_alerts_title),
                getString(R.string.planning_alerts_text),
                () -> startActivity(new Intent(this, AlertsActivity.class))), margin(0, 4, 0, 0));
        card.addView(navRow(ProtoIcons.Icon.SPARKLE, getString(R.string.planning_goals_title),
                getString(R.string.planning_goals_text),
                () -> startActivity(new Intent(this, GoalsActivity.class))), margin(0, 4, 0, 0));
        card.addView(navRow(ProtoIcons.Icon.NOTE, getString(R.string.planning_cheques_title),
                getString(R.string.planning_cheques_text),
                () -> startActivity(new Intent(this, ChequesActivity.class))), margin(0, 4, 0, 0));
        card.addView(navRow(ProtoIcons.Icon.REPEAT, getString(R.string.planning_recurring_title),
                getString(R.string.planning_recurring_text),
                () -> startActivity(new Intent(this, RecurringActivity.class))), margin(0, 4, 0, 0));
        card.addView(navRow(ProtoIcons.Icon.SCALE, getString(R.string.planning_calculator_title),
                getString(R.string.planning_calculator_text),
                () -> startActivity(new Intent(this, CalculatorActivity.class))), margin(0, 4, 0, 0));
        card.addView(navRow(ProtoIcons.Icon.EXPORT, getString(R.string.planning_report_title),
                getString(R.string.planning_report_text),
                () -> startActivity(new Intent(this, ReportActivity.class))), margin(0, 4, 0, 0));
        root.addView(card);
    }
}

package com.ashkanrafiee.balance;

import android.app.AlertDialog;
import android.text.InputType;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/** (3) Savings goals: named targets with manual contributions and a progress bar. */
public final class GoalsActivity extends PlanningBaseActivity {

    @Override
    protected void buildContent(LinearLayout root) {
        root.addView(heading(getString(R.string.planning_goals_title), 24), margin(0, 4, 0, 0));
        TextView sub = label(getString(R.string.planning_goals_text), 13.5f, muted);
        sub.setLineSpacing(dp(2), 1.15f);
        root.addView(sub, margin(0, 4, 0, 12));

        LinearLayout addCard = card();
        addCard.addView(navRow(ProtoIcons.Icon.PLUS, getString(R.string.goals_add), "",
                this::showAddGoal));
        root.addView(addCard, margin(0, 0, 0, 12));

        java.util.List<GoalStore.Goal> goals = GoalStore.goals(this);
        if (goals.isEmpty()) {
            root.addView(label(getString(R.string.goals_empty), 14, muted));
            return;
        }
        for (GoalStore.Goal goal : goals) {
            LinearLayout card = card();
            card.addView(heading(goal.name.isEmpty() ? getString(R.string.planning_goals_title) : goal.name, 17));
            String pct = String.valueOf(goal.percent());
            if (persian) pct = PlanningFormats.toPersianDigits(pct);
            TextView progress = label(PlanningFormats.amount(this, goal.saved())
                    + " " + getString(R.string.goals_progress_of) + " "
                    + PlanningFormats.amount(this, goal.targetRials) + " (" + pct + "%)", 14, muted);
            card.addView(progress, margin(0, 4, 0, 0));
            card.addView(progressBar(goal.percent()), margin(0, 8, 0, 0));
            if (goal.dueMs > 0) {
                card.addView(label(getString(R.string.goals_due_optional) + ": "
                        + PlanningFormats.dateLabel(this, goal.dueMs), 13, muted), margin(0, 6, 0, 0));
            }
            LinearLayout actions = new LinearLayout(this);
            actions.setGravity(Gravity.CENTER_VERTICAL);
            TextView addContrib = ExpressiveUi.button(this, getString(R.string.goals_add_contribution), false);
            addContrib.setOnClickListener(v -> promptAmount(getString(R.string.goals_add_contribution), 0, rials -> {
                if (rials <= 0) { toast(getString(R.string.calc_invalid)); return; }
                GoalStore.addContribution(this, goal.id, rials);
                toast(getString(R.string.planning_saved));
                render();
            }));
            actions.addView(addContrib);
            TextView delete = label(getString(R.string.planning_delete), 14, negativeColor);
            delete.setPadding(dp(12), dp(8), dp(4), dp(8));
            delete.setClickable(true);
            delete.setFocusable(true);
            delete.setOnClickListener(v -> {
                GoalStore.deleteGoal(this, goal.id);
                render();
            });
            LinearLayout.LayoutParams delLp = new LinearLayout.LayoutParams(-2, -2);
            delLp.setMarginStart(dp(8));
            actions.addView(delete, delLp);
            card.addView(actions, margin(0, 8, 0, 0));
            root.addView(card, margin(0, 0, 0, 12));
        }
    }

    private void showAddGoal() {
        EditText name = inputField(getString(R.string.goals_name_hint), "", InputType.TYPE_CLASS_TEXT);
        EditText amount = inputField(getString(R.string.planning_amount_hint,
                        getString(CurrencyHelper.CURRENCY_TOMAN.equals(CurrencyHelper.currency(this))
                                ? R.string.unit_toman : R.string.unit_rial)), "",
                InputType.TYPE_CLASS_NUMBER);
        TextView dueValue = label("—", 15, fg);
        long[] dueMs = {0};
        LinearLayout dueRow = new LinearLayout(this);
        dueRow.setGravity(Gravity.CENTER_VERTICAL);
        dueRow.addView(label(getString(R.string.goals_due_optional), 14, muted),
                new LinearLayout.LayoutParams(0, -2, 1));
        dueRow.addView(dueValue);
        dueRow.setClickable(true);
        dueRow.setFocusable(true);
        dueRow.setOnClickListener(v -> pickDate(System.currentTimeMillis(), ms -> {
            dueMs[0] = ms;
            dueValue.setText(PlanningFormats.dateLabel(this, ms));
        }));
        LinearLayout col = dialogColumn();
        col.addView(name, margin(0, 8, 0, 0));
        col.addView(amount, margin(0, 8, 0, 0));
        col.addView(dueRow, margin(0, 12, 0, 8));
        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.goals_add))
                .setView(col)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    String goalName = name.getText().toString().trim();
                    long target = PlanningFormats.parseAmountRials(this, amount.getText().toString());
                    if (goalName.isEmpty() || target <= 0) {
                        toast(getString(R.string.calc_invalid));
                        return;
                    }
                    GoalStore.addGoal(this, goalName, target, dueMs[0]);
                    toast(getString(R.string.planning_saved));
                    render();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }
}

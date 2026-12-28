package com.ashkanrafiee.balance;

import android.app.AlertDialog;
import android.content.Context;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;

/** (1) Categories + monthly budgets: this month's spending per category with a
 *  progress bar against the user-set budget, plus manual category correction
 *  on recent transactions (stored as an override keyed by transaction sig). */
public final class CategoriesActivity extends PlanningBaseActivity {
    private List<Transaction> txs;
    private boolean loadStarted;

    static String catLabel(Context context, String key) {
        int res;
        switch (key) {
            case MoneyCategories.SALARY: res = R.string.cat_salary; break;
            case MoneyCategories.FOOD: res = R.string.cat_food; break;
            case MoneyCategories.TRANSPORT: res = R.string.cat_transport; break;
            case MoneyCategories.BILLS: res = R.string.cat_bills; break;
            case MoneyCategories.HEALTH: res = R.string.cat_health; break;
            case MoneyCategories.EDUCATION: res = R.string.cat_education; break;
            case MoneyCategories.SHOPPING: res = R.string.cat_shopping; break;
            case MoneyCategories.ENTERTAINMENT: res = R.string.cat_entertainment; break;
            case MoneyCategories.TRANSFER: res = R.string.cat_transfer; break;
            default: res = R.string.cat_other; break;
        }
        return context.getString(res);
    }

    @Override
    protected void buildContent(LinearLayout root) {
        root.addView(heading(getString(R.string.planning_categories_title), 24), margin(0, 4, 0, 0));
        TextView sub = label(getString(R.string.planning_categories_text), 13.5f, muted);
        sub.setLineSpacing(dp(2), 1.15f);
        root.addView(sub, margin(0, 4, 0, 12));

        if (txs == null) {
            root.addView(label("…", 16, muted));
            if (!loadStarted) {
                loadStarted = true;
                loadTransactions(list -> { txs = list; render(); });
            }
            return;
        }

        int[] ym = PlanningFormats.currentMonth(this);
        Map<String, Long> spentByCat = new LinkedHashMap<>();
        long totalSpent = 0;
        for (Transaction t : txs) {
            if (!inMonth(t, ym[0], ym[1])) continue;
            if (t.amount < 0) {
                String cat = CategoryStore.categoryOf(this, t);
                long abs = -t.amount;
                spentByCat.put(cat, spentByCat.getOrDefault(cat, 0L) + abs);
                totalSpent += abs;
            }
        }

        LinearLayout summary = card();
        summary.addView(sectionTitle(PlanningFormats.monthLabel(this, ym[0], ym[1])));
        TextView total = label(PlanningFormats.amount(this, totalSpent), 22, fg);
        summary.addView(total, margin(0, 6, 0, 0));
        summary.addView(label(getString(R.string.report_expense), 13, muted));
        root.addView(summary, margin(0, 0, 0, 12));

        LinearLayout cats = card();
        cats.addView(sectionTitle(getString(R.string.planning_categories_title)));
        boolean anyRow = false;
        for (String cat : MoneyCategories.ALL) {
            if (MoneyCategories.SALARY.equals(cat)) continue;
            long spent = spentByCat.getOrDefault(cat, 0L);
            long budget = CategoryStore.budget(this, cat);
            if (spent == 0 && budget == 0) continue;
            anyRow = true;
            LinearLayout row = ExpressiveUi.column(this);
            row.setPadding(0, dp(8), 0, dp(8));
            LinearLayout head = new LinearLayout(this);
            head.setGravity(Gravity.CENTER_VERTICAL);
            TextView name = label(catLabel(this, cat) + " — " + PlanningFormats.amount(this, spent), 15, fg);
            head.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
            TextView budgetText = label(budget > 0
                    ? getString(R.string.goals_progress_of) + " " + PlanningFormats.amount(this, budget)
                    : getString(R.string.cat_no_budget), 13, budget > 0 && spent > budget ? negativeColor : muted);
            head.addView(budgetText);
            row.addView(head);
            if (budget > 0) {
                int pct = (int) Math.min(100, spent * 100 / budget);
                row.addView(progressBar(pct), margin(0, 6, 0, 0));
            }
            row.setClickable(true);
            row.setFocusable(true);
            row.setContentDescription(catLabel(this, cat));
            row.setOnClickListener(v -> promptAmount(
                    getString(R.string.cat_budget_title) + " — " + catLabel(this, cat), budget,
                    rials -> {
                        if (rials < 0) { toast(getString(R.string.calc_invalid)); return; }
                        CategoryStore.setBudget(this, cat, rials);
                        toast(getString(R.string.planning_saved));
                        render();
                    }));
            cats.addView(row, margin(0, 6, 0, 0));
        }
        if (!anyRow) {
            cats.addView(label(getString(R.string.cat_empty_recent), 14, muted), margin(0, 8, 0, 0));
        }
        root.addView(cats, margin(0, 0, 0, 12));

        // Recent transactions with manual category correction.
        LinearLayout recent = card();
        TextView recentTitle = sectionTitle(getString(R.string.cat_recent_title));
        recentTitle.setLineSpacing(dp(2), 1.15f);
        recent.addView(recentTitle);
        int shown = 0;
        for (Transaction t : txs) {
            if (shown >= 25) break;
            shown++;
            LinearLayout row = ExpressiveUi.column(this);
            row.setPadding(0, dp(8), 0, dp(8));
            String bankPart = t.bank == null ? "" : t.bank;
            TextView first = label(bankPart + " • " + PlanningFormats.dateLabel(this, t.date), 14, fg);
            row.addView(first);
            String cat = CategoryStore.categoryOf(this, t);
            TextView second = label(PlanningFormats.amount(this, t.amount) + " • " + catLabel(this, cat),
                    13, t.amount < 0 ? negativeColor : positiveColor);
            row.addView(second, margin(0, 2, 0, 0));
            row.setClickable(true);
            row.setFocusable(true);
            row.setOnClickListener(v -> showCategoryChooser(t));
            recent.addView(row, margin(0, 4, 0, 0));
        }
        if (shown == 0) recent.addView(label(getString(R.string.cat_empty_recent), 14, muted), margin(0, 8, 0, 0));
        root.addView(recent);
    }

    private boolean inMonth(Transaction t, int year, int month) {
        int[] ymd = PlanningFormats.displayCalendar(this) == CalendarSystem.JALALI
                ? MonthBuckets.jalaliOf(t.date, TimeZone.getDefault())
                : Commitment.civilDay(t.date, CalendarSystem.GREGORIAN);
        return ymd[0] == year && ymd[1] == month;
    }

    private void showCategoryChooser(Transaction t) {
        List<String> keys = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        int checked = 0;
        String current = CategoryStore.categoryOf(this, t);
        for (int i = 0; i < MoneyCategories.ALL.length; i++) {
            keys.add(MoneyCategories.ALL[i]);
            labels.add(catLabel(this, MoneyCategories.ALL[i]));
            if (MoneyCategories.ALL[i].equals(current)) checked = i;
        }
        final int checkedIdx = checked;
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(getString(R.string.cat_recent_title))
                .setSingleChoiceItems(labels.toArray(new String[0]), checkedIdx, (d, which) -> {
                    if (t.sig != null && !t.sig.isEmpty()) {
                        CategoryStore.setOverride(this, t.sig, keys.get(which));
                        toast(getString(R.string.planning_saved));
                    }
                    d.dismiss();
                    render();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        dialog.show();
    }
}

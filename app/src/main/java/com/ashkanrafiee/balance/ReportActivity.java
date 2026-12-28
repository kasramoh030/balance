package com.ashkanrafiee.balance;

import android.content.Intent;
import android.graphics.Bitmap;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;

/** (4) Monthly report: one Jalali/Gregorian month of income, spending and net,
 *  category breakdown, largest expenses, the 12-month comparison chart (9),
 *  and a PNG report image saved through the document picker. */
public final class ReportActivity extends PlanningBaseActivity {
    private static final int REQ_SAVE_IMAGE = 9101;

    private List<Transaction> txs;
    private boolean loadStarted;
    private int year;
    private int month;
    private MonthBuckets.Bucket curBucket;
    private Map<String, Long> curSpentByCat;
    private List<Transaction> curTopExpenses;
    private Bitmap pendingBitmap;

    @Override
    protected void buildContent(LinearLayout root) {
        if (year == 0) {
            int[] ym = PlanningFormats.currentMonth(this);
            year = ym[0];
            month = ym[1];
        }
        root.addView(heading(getString(R.string.planning_report_title), 24), margin(0, 4, 0, 0));
        TextView sub = label(getString(R.string.planning_report_text), 13.5f, muted);
        sub.setLineSpacing(dp(2), 1.15f);
        root.addView(sub, margin(0, 4, 0, 12));

        // month navigation
        LinearLayout nav = new LinearLayout(this);
        nav.setGravity(Gravity.CENTER_VERTICAL);
        TextView prev = arrowButton("‹", getString(R.string.report_chart_title));
        TextView monthTitle = heading(PlanningFormats.monthLabel(this, year, month), 18);
        monthTitle.setGravity(Gravity.CENTER);
        TextView next = arrowButton("›", getString(R.string.report_chart_title));
        int[] cur = PlanningFormats.currentMonth(this);
        boolean atCurrent = year == cur[0] && month == cur[1];
        if (atCurrent) next.setTextColor(muted);
        prev.setOnClickListener(v -> {
            int[] p = MonthBuckets.monthBefore(year, month);
            year = p[0]; month = p[1];
            render();
        });
        if (!atCurrent) {
            next.setOnClickListener(v -> {
                int idx = year * 12 + (month - 1) + 1;
                year = idx / 12;
                month = idx % 12 + 1;
                render();
            });
        }
        nav.addView(prev, new LinearLayout.LayoutParams(dp(48), dp(48)));
        nav.addView(monthTitle, new LinearLayout.LayoutParams(0, -2, 1));
        nav.addView(next, new LinearLayout.LayoutParams(dp(48), dp(48)));
        root.addView(nav, margin(0, 0, 0, 12));

        if (txs == null) {
            root.addView(label("…", 16, muted));
            if (!loadStarted) {
                loadStarted = true;
                loadTransactions(list -> { txs = list; render(); });
            }
            return;
        }

        computeMonthData();
        MonthBuckets.Bucket bucket = curBucket;

        LinearLayout totals = card();
        totals.addView(statRow(getString(R.string.report_income), bucket.income, positiveColor));
        totals.addView(statRow(getString(R.string.report_expense), bucket.expense, negativeColor));
        totals.addView(statRow(getString(R.string.report_net), bucket.net(), fg));
        root.addView(totals, margin(0, 0, 0, 12));

        LinearLayout cats = card();
        cats.addView(sectionTitle(getString(R.string.planning_categories_title)));
        long maxCat = 1;
        for (Long v : curSpentByCat.values()) maxCat = Math.max(maxCat, v);
        boolean anyCat = false;
        for (Map.Entry<String, Long> e : curSpentByCat.entrySet()) {
            anyCat = true;
            LinearLayout row = ExpressiveUi.column(this);
            row.setPadding(0, dp(6), 0, dp(6));
            row.addView(label(CategoriesActivity.catLabel(this, e.getKey())
                    + " — " + PlanningFormats.amount(this, e.getValue()), 15, fg));
            int pct = (int) Math.min(100, e.getValue() * 100 / maxCat);
            row.addView(progressBar(pct), margin(0, 6, 0, 0));
            cats.addView(row, margin(0, 4, 0, 0));
        }
        if (!anyCat) cats.addView(label(getString(R.string.cat_empty_recent), 14, muted), margin(0, 8, 0, 0));
        root.addView(cats, margin(0, 0, 0, 12));

        LinearLayout top = card();
        top.addView(sectionTitle(getString(R.string.report_top_expenses)));
        if (curTopExpenses.isEmpty()) {
            top.addView(label(getString(R.string.cat_empty_recent), 14, muted), margin(0, 8, 0, 0));
        }
        for (Transaction t : curTopExpenses) {
            String line = PlanningFormats.amount(this, t.amount) + " • "
                    + (t.bank == null ? "" : t.bank) + " • "
                    + PlanningFormats.dateLabel(this, t.date);
            top.addView(label(line, 14, fg), margin(0, 6, 0, 0));
        }
        root.addView(top, margin(0, 0, 0, 12));

        // (9) twelve-month comparison chart
        LinearLayout chartCard = card();
        chartCard.addView(sectionTitle(getString(R.string.report_chart_title)));
        MonthChartView chart = new MonthChartView(this);
        chart.setData(series12());
        chartCard.addView(chart, margin(0, 10, 0, 0));
        LinearLayout legend = new LinearLayout(this);
        legend.addView(label("■ " + getString(R.string.report_income), 12, positiveColor));
        TextView spentLegend = label("■ " + getString(R.string.report_expense), 12, negativeColor);
        legend.addView(spentLegend, margin(12, 0, 0, 0));
        chartCard.addView(legend, margin(0, 6, 0, 0));
        root.addView(chartCard, margin(0, 0, 0, 12));

        LinearLayout saveCard = card();
        TextView save = ExpressiveUi.button(this, getString(R.string.report_save_image), true);
        save.setOnClickListener(v -> saveImage());
        saveCard.addView(save);
        root.addView(saveCard);
    }

    private TextView arrowButton(String glyph, String description) {
        TextView t = label(glyph, 26, fg);
        t.setGravity(Gravity.CENTER);
        t.setClickable(true);
        t.setFocusable(true);
        t.setContentDescription(description);
        t.setPadding(dp(6), dp(6), dp(6), dp(6));
        return t;
    }

    private LinearLayout statRow(String name, long value, int color) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(label(name, 15, muted), new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(label(PlanningFormats.amount(this, value), 17, color));
        row.setPadding(0, dp(6), 0, dp(6));
        return row;
    }

    private boolean inMonth(Transaction t) {
        int[] ymd = PlanningFormats.displayCalendar(this) == CalendarSystem.JALALI
                ? MonthBuckets.jalaliOf(t.date, TimeZone.getDefault())
                : Commitment.civilDay(t.date, CalendarSystem.GREGORIAN);
        return ymd[0] == year && ymd[1] == month;
    }

    private Map<Integer, MonthBuckets.Bucket> allBuckets() {
        int n = txs.size();
        long[] dates = new long[n];
        long[] amounts = new long[n];
        for (int i = 0; i < n; i++) {
            dates[i] = txs.get(i).date;
            amounts[i] = txs.get(i).amount;
        }
        if (PlanningFormats.displayCalendar(this) == CalendarSystem.JALALI) {
            return MonthBuckets.byMonth(dates, amounts, TimeZone.getDefault());
        }
        Map<Integer, MonthBuckets.Bucket> out = new LinkedHashMap<>();
        for (Transaction t : txs) {
            int[] ymd = Commitment.civilDay(t.date, CalendarSystem.GREGORIAN);
            Integer key = ymd[0] * 100 + ymd[1];
            MonthBuckets.Bucket b = out.get(key);
            if (b == null) { b = new MonthBuckets.Bucket(ymd[0], ymd[1]); out.put(key, b); }
            if (t.amount > 0) b.income += t.amount; else b.expense += -t.amount;
        }
        return out;
    }

    private List<MonthBuckets.Bucket> series12() {
        return MonthBuckets.series(allBuckets(), year, month, 12);
    }

    private void computeMonthData() {
        curBucket = allBuckets().getOrDefault(year * 100 + month, new MonthBuckets.Bucket(year, month));
        curSpentByCat = new LinkedHashMap<>();
        List<Transaction> expenses = new ArrayList<>();
        for (Transaction t : txs) {
            if (!inMonth(t) || t.amount >= 0) continue;
            expenses.add(t);
            String cat = CategoryStore.categoryOf(this, t);
            curSpentByCat.put(cat, curSpentByCat.getOrDefault(cat, 0L) + (-t.amount));
        }
        expenses.sort((a, b) -> Long.compare(Math.abs(b.amount), Math.abs(a.amount)));
        curTopExpenses = expenses.subList(0, Math.min(5, expenses.size()));
        // sort categories by spend for stable display
        List<Map.Entry<String, Long>> entries = new ArrayList<>(curSpentByCat.entrySet());
        entries.sort((a, b) -> Long.compare(b.getValue(), a.getValue()));
        Map<String, Long> sorted = new LinkedHashMap<>();
        for (Map.Entry<String, Long> e : entries) sorted.put(e.getKey(), e.getValue());
        curSpentByCat = sorted;
    }

    private void saveImage() {
        pendingBitmap = ReportImage.build(this, year, month, curBucket, curSpentByCat, curTopExpenses);
        LockManager.holdUnlock();
        Intent create = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        create.addCategory(Intent.CATEGORY_OPENABLE);
        create.setType("image/png");
        create.putExtra(Intent.EXTRA_TITLE, "jeyb-report-" + year + "-" + month + ".png");
        try {
            startActivityForResult(create, REQ_SAVE_IMAGE);
        } catch (android.content.ActivityNotFoundException | SecurityException e) {
            LockManager.cancelUnlockHold();
            toast(getString(R.string.calc_invalid));
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_SAVE_IMAGE || resultCode != RESULT_OK
                || data == null || data.getData() == null || pendingBitmap == null) {
            return;
        }
        Bitmap bitmap = pendingBitmap;
        pendingBitmap = null;
        android.net.Uri uri = data.getData();
        new Thread(() -> {
            boolean ok = false;
            try (OutputStream out = getContentResolver().openOutputStream(uri)) {
                if (out != null) ok = bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
            } catch (Exception ignored) { }
            final boolean success = ok;
            runOnUiThread(() -> toast(getString(success ? R.string.report_saved : R.string.calc_invalid)));
        }, "planning-report-save").start();
    }
}

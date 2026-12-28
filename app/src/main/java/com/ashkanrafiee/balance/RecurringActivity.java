package com.ashkanrafiee.balance;

import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** (5) Recurring-payment detection: monthly debits found in the history and a
 *  one-tap path to track them as real monthly commitments (with reminders). */
public final class RecurringActivity extends PlanningBaseActivity {
    private List<Transaction> txs;
    private boolean loadStarted;

    @Override
    protected void buildContent(LinearLayout root) {
        root.addView(heading(getString(R.string.planning_recurring_title), 24), margin(0, 4, 0, 0));
        TextView sub = label(getString(R.string.planning_recurring_text), 13.5f, muted);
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

        List<RecurringDetector.Tx> dots = new ArrayList<>();
        for (Transaction t : txs) {
            String lab = t.content == null ? "" : t.content.trim();
            if (lab.length() > 48) lab = lab.substring(0, 48);
            dots.add(new RecurringDetector.Tx(t.date, t.amount, t.bank, lab));
        }
        List<RecurringDetector.Suggestion> suggestions = RecurringDetector.detect(dots);
        if (suggestions.isEmpty()) {
            root.addView(label(getString(R.string.recurring_empty), 14, muted));
            return;
        }
        for (RecurringDetector.Suggestion s : suggestions) {
            LinearLayout card = card();
            String name = !s.label.isEmpty() ? s.label
                    : (s.bank == null ? "" : s.bank);
            card.addView(heading(name, 16));
            card.addView(label(PlanningFormats.amount(this, s.amount), 15, negativeColor), margin(0, 4, 0, 0));
            String meta = (s.bank == null ? "" : s.bank) + " • " + s.count + " "
                    + getString(R.string.recurring_count) + " • " + getString(R.string.recurring_next)
                    + " " + PlanningFormats.dateLabel(this, s.nextDate);
            TextView metaView = label(meta.trim(), 13, muted);
            metaView.setLineSpacing(dp(2), 1.15f);
            card.addView(metaView, margin(0, 4, 0, 0));
            TextView create = ExpressiveUi.button(this, getString(R.string.recurring_create), false);
            create.setOnClickListener(v -> createCommitment(s));
            card.addView(create, margin(0, 8, 0, 0));
            root.addView(card, margin(0, 0, 0, 12));
        }
    }

    private void createCommitment(RecurringDetector.Suggestion s) {
        String name = !s.label.isEmpty() ? s.label : (s.bank == null ? "" : s.bank.trim());
        if (name.length() > 60) name = name.substring(0, 60);
        long start = Commitment.startOfDay(s.nextDate);
        long today = Commitment.startOfDay(System.currentTimeMillis());
        if (start < today) start = today;
        Commitment c = Commitment.create(name, -s.amount, Commitment.MONTHLY,
                start, null, true, 86400000L);
        if (c == null) {
            toast(getString(R.string.calc_invalid));
            return;
        }
        new Thread(() -> {
            boolean ok = false;
            try { ok = CommitmentStore.upsert(this, c); }
            catch (Exception ignored) { }
            final boolean success = ok;
            runOnUiThread(() -> {
                if (success) {
                    toast(getString(R.string.recurring_created));
                    NextDueWidgetProvider.updateAll(this);
                    render();
                } else {
                    toast(getString(R.string.calc_invalid));
                }
            });
        }, "planning-recurring-create").start();
    }
}

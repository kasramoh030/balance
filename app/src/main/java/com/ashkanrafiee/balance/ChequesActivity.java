package com.ashkanrafiee.balance;

import android.app.AlertDialog;
import android.graphics.Paint;
import android.text.InputType;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Calendar;

/** (6) Sayyad cheques: track amount/payee/Sayyad-id/due date with reminders
 *  three days before and on the due day (ChequeReminders). */
public final class ChequesActivity extends PlanningBaseActivity {

    @Override
    protected void buildContent(LinearLayout root) {
        root.addView(heading(getString(R.string.planning_cheques_title), 24), margin(0, 4, 0, 0));
        TextView sub = label(getString(R.string.planning_cheques_text), 13.5f, muted);
        sub.setLineSpacing(dp(2), 1.15f);
        root.addView(sub, margin(0, 4, 0, 12));

        LinearLayout addCard = card();
        addCard.addView(navRow(ProtoIcons.Icon.PLUS, getString(R.string.cheques_add), "",
                this::showAddCheque));
        root.addView(addCard, margin(0, 0, 0, 12));

        java.util.List<ChequeStore.Cheque> cheques = ChequeStore.cheques(this);
        if (cheques.isEmpty()) {
            root.addView(label(getString(R.string.cheques_empty), 14, muted));
            return;
        }
        long startToday = Commitment.startOfDay(System.currentTimeMillis());
        for (ChequeStore.Cheque cheque : cheques) {
            LinearLayout card = card();
            String name = !cheque.payee.isEmpty() ? cheque.payee
                    : (!cheque.sayyadId.isEmpty() ? cheque.sayyadId
                    : getString(R.string.planning_cheques_title));
            TextView nameView = heading(name, 17);
            if (cheque.done) {
                nameView.getPaint().setFlags(nameView.getPaint().getFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
                nameView.setTextColor(muted);
            }
            card.addView(nameView);
            TextView amount = label(PlanningFormats.amount(this, cheque.amountRials), 15, fg);
            card.addView(amount, margin(0, 4, 0, 0));
            boolean overdue = !cheque.done && cheque.dueMs < startToday;
            TextView due = label(getString(R.string.cheques_due_label) + ": "
                    + PlanningFormats.dateLabel(this, cheque.dueMs)
                    + (!cheque.sayyadId.isEmpty() ? " • " + cheque.sayyadId : ""), 13,
                    overdue ? negativeColor : muted);
            card.addView(due, margin(0, 4, 0, 0));
            if (overdue) {
                card.addView(label(getString(R.string.cheques_overdue), 13, negativeColor), margin(0, 2, 0, 0));
            }
            LinearLayout actions = new LinearLayout(this);
            actions.setGravity(Gravity.CENTER_VERTICAL);
            if (!cheque.done) {
                TextView paid = ExpressiveUi.button(this, getString(R.string.cheques_mark_paid), false);
                paid.setOnClickListener(v -> {
                    ChequeStore.setDone(this, cheque.id, true);
                    ChequeReminders.cancel(this, cheque);
                    toast(getString(R.string.planning_saved));
                    render();
                });
                actions.addView(paid);
            }
            TextView delete = label(getString(R.string.planning_delete), 14, negativeColor);
            delete.setPadding(dp(12), dp(8), dp(4), dp(8));
            delete.setClickable(true);
            delete.setFocusable(true);
            delete.setOnClickListener(v -> {
                ChequeReminders.cancel(this, cheque);
                ChequeStore.delete(this, cheque.id);
                render();
            });
            LinearLayout.LayoutParams delLp = new LinearLayout.LayoutParams(-2, -2);
            delLp.setMarginStart(dp(8));
            actions.addView(delete, delLp);
            card.addView(actions, margin(0, 8, 0, 0));
            root.addView(card, margin(0, 0, 0, 12));
        }
    }

    private void showAddCheque() {
        EditText amount = inputField(getString(R.string.planning_amount_hint,
                        getString(CurrencyHelper.CURRENCY_TOMAN.equals(CurrencyHelper.currency(this))
                                ? R.string.unit_toman : R.string.unit_rial)), "",
                InputType.TYPE_CLASS_NUMBER);
        EditText payee = inputField(getString(R.string.cheques_payee_hint), "",
                InputType.TYPE_CLASS_TEXT);
        EditText sayyad = inputField(getString(R.string.cheques_sayyad_hint), "",
                InputType.TYPE_CLASS_NUMBER);
        long[] dueMs = {System.currentTimeMillis() + 7L * 86400000L};
        TextView dueValue = label(PlanningFormats.dateLabel(this, dueMs[0]), 15, fg);
        LinearLayout dueRow = new LinearLayout(this);
        dueRow.setGravity(Gravity.CENTER_VERTICAL);
        dueRow.addView(label(getString(R.string.cheques_due_label), 14, muted),
                new LinearLayout.LayoutParams(0, -2, 1));
        dueRow.addView(dueValue);
        dueRow.setClickable(true);
        dueRow.setFocusable(true);
        dueRow.setOnClickListener(v -> pickDate(dueMs[0], ms -> {
            dueMs[0] = ms;
            dueValue.setText(PlanningFormats.dateLabel(this, ms));
        }));
        LinearLayout col = dialogColumn();
        col.addView(amount, margin(0, 8, 0, 0));
        col.addView(payee, margin(0, 8, 0, 0));
        col.addView(sayyad, margin(0, 8, 0, 0));
        col.addView(dueRow, margin(0, 12, 0, 8));
        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.cheques_add))
                .setView(col)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    long value = PlanningFormats.parseAmountRials(this, amount.getText().toString());
                    if (value <= 0) {
                        toast(getString(R.string.calc_invalid));
                        return;
                    }
                    ChequeStore.add(this, value, payee.getText().toString().trim(),
                            sayyad.getText().toString().trim(), dueMs[0]);
                    ChequeReminders.scheduleAll(this);
                    toast(getString(R.string.planning_saved));
                    render();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }
}

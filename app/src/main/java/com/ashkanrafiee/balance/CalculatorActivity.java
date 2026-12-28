package com.ashkanrafiee.balance;

import android.text.InputType;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Calendar;
import java.util.List;

/** (7) Installment calculator: equal monthly installments from loan amount,
 *  annual rate and term, with the option to track them as a monthly commitment. */
public final class CalculatorActivity extends PlanningBaseActivity {
    private EditText principalInput;
    private EditText rateInput;
    private EditText monthsInput;
    private TextView resultPayment;
    private TextView resultInterest;
    private TextView resultTotal;
    private TextView schedulePreview;
    private View createButtonHolder;
    private long lastPayment;
    private int lastMonths;

    @Override
    protected void buildContent(LinearLayout root) {
        root.addView(heading(getString(R.string.planning_calculator_title), 24), margin(0, 4, 0, 0));
        TextView sub = label(getString(R.string.planning_calculator_text), 13.5f, muted);
        sub.setLineSpacing(dp(2), 1.15f);
        root.addView(sub, margin(0, 4, 0, 12));

        String unit = getString(CurrencyHelper.CURRENCY_TOMAN.equals(CurrencyHelper.currency(this))
                ? R.string.unit_toman : R.string.unit_rial);
        LinearLayout inputs = card();
        principalInput = inputField(getString(R.string.calc_principal_hint) + " (" + unit + ")", "",
                InputType.TYPE_CLASS_NUMBER);
        rateInput = inputField(getString(R.string.calc_rate_hint), "",
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        monthsInput = inputField(getString(R.string.calc_months_hint), "",
                InputType.TYPE_CLASS_NUMBER);
        inputs.addView(principalInput, margin(0, 4, 0, 0));
        inputs.addView(rateInput, margin(0, 8, 0, 0));
        inputs.addView(monthsInput, margin(0, 8, 0, 0));
        TextView compute = ExpressiveUi.button(this, getString(R.string.calc_compute), true);
        compute.setOnClickListener(v -> compute());
        inputs.addView(compute, margin(0, 12, 0, 0));
        root.addView(inputs, margin(0, 0, 0, 12));

        LinearLayout results = card();
        resultPayment = label("", 19, fg);
        resultInterest = label("", 15, muted);
        resultTotal = label("", 15, muted);
        schedulePreview = label("", 13, muted);
        schedulePreview.setLineSpacing(dp(2), 1.25f);
        results.addView(resultPayment);
        results.addView(resultInterest, margin(0, 6, 0, 0));
        results.addView(resultTotal, margin(0, 2, 0, 0));
        results.addView(schedulePreview, margin(0, 10, 0, 0));
        root.addView(results, margin(0, 0, 0, 12));

        LinearLayout createCard = card();
        TextView create = ExpressiveUi.button(this, getString(R.string.calc_create), false);
        create.setOnClickListener(v -> createCommitment());
        createCard.addView(create);
        createCard.setVisibility(android.view.View.GONE);
        createButtonHolder = createCard;
        root.addView(createCard);
    }

    private void compute() {
        long principal = PlanningFormats.parseAmountRials(this, principalInput.getText().toString());
        double rate = parseRate(rateInput.getText().toString());
        int months = parseMonths(monthsInput.getText().toString());
        if (principal <= 0 || rate < 0 || Double.isNaN(rate) || months <= 0 || months > 360) {
            toast(getString(R.string.calc_invalid));
            return;
        }
        long payment = InstallmentCalculator.monthlyPayment(principal, rate, months);
        if (payment <= 0) {
            toast(getString(R.string.calc_invalid));
            return;
        }
        lastPayment = payment;
        lastMonths = months;
        resultPayment.setText(getString(R.string.calc_payment) + ": "
                + PlanningFormats.amount(this, payment));
        resultInterest.setText(getString(R.string.calc_total_interest) + ": "
                + PlanningFormats.amount(this, InstallmentCalculator.totalInterest(principal, rate, months)));
        resultTotal.setText(getString(R.string.calc_total) + ": "
                + PlanningFormats.amount(this, InstallmentCalculator.totalPayments(principal, rate, months)));
        List<InstallmentCalculator.Row> rows = InstallmentCalculator.schedule(principal, rate, months);
        StringBuilder sb = new StringBuilder();
        int show = Math.min(rows.size(), 12);
        for (int i = 0; i < show; i++) {
            InstallmentCalculator.Row r = rows.get(i);
            if (sb.length() > 0) sb.append('\n');
            sb.append('#').append(r.index).append("  ")
                    .append(PlanningFormats.amount(this, r.payment));
        }
        if (rows.size() > show) sb.append("\n…");
        schedulePreview.setText(sb.toString());
        createButtonHolder.setVisibility(android.view.View.VISIBLE);
    }

    private void createCommitment() {
        if (lastPayment <= 0 || lastMonths <= 0) return;
        Calendar startCal = Calendar.getInstance();
        startCal.add(Calendar.MONTH, 1);
        long start = startCal.getTimeInMillis();
        Calendar endCal = Calendar.getInstance();
        endCal.setTimeInMillis(start);
        endCal.add(Calendar.MONTH, lastMonths - 1);
        Commitment c = Commitment.create(getString(R.string.planning_calculator_title),
                -lastPayment, Commitment.MONTHLY, start, endCal.getTimeInMillis(),
                true, 86400000L);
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
                } else {
                    toast(getString(R.string.calc_invalid));
                }
            });
        }, "planning-calc-create").start();
    }

    private double parseRate(String text) {
        if (text == null) return -1;
        String s = Digits.ascii(text).replace("٫", ".").replace("٪", "")
                .replace("%", "").replace(",", "").trim();
        if (s.isEmpty()) return -1;
        try { return Double.parseDouble(s); }
        catch (NumberFormatException e) { return -1; }
    }

    private int parseMonths(String text) {
        if (text == null) return -1;
        String s = Digits.ascii(text).replace(",", "").trim();
        if (s.isEmpty()) return -1;
        try { return Integer.parseInt(s); }
        catch (NumberFormatException e) { return -1; }
    }
}

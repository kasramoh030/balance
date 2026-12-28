package com.ashkanrafiee.balance;

import android.app.AlertDialog;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** (2) Smart-alert rules: low balance per account, large expenses, salary
 *  deposits. Rules are evaluated locally by PlanningAlerts. */
public final class AlertsActivity extends PlanningBaseActivity {
    private List<Transaction> txs;
    private boolean loadStarted;

    @Override
    protected void buildContent(LinearLayout root) {
        root.addView(heading(getString(R.string.planning_alerts_title), 24), margin(0, 4, 0, 0));
        TextView sub = label(getString(R.string.planning_alerts_text), 13.5f, muted);
        sub.setLineSpacing(dp(2), 1.15f);
        root.addView(sub, margin(0, 4, 0, 12));

        List<AlertRules.Rule> rules = AlertStore.rules(this);
        LinearLayout card = card();
        card.addView(sectionTitle(getString(R.string.planning_alerts_title)));
        if (rules.isEmpty()) {
            card.addView(label(getString(R.string.alerts_empty), 14, muted), margin(0, 8, 0, 0));
        }
        for (AlertRules.Rule rule : rules) {
            card.addView(ruleRow(rule, rules), margin(0, 10, 0, 0));
        }
        root.addView(card, margin(0, 0, 0, 12));

        LinearLayout add = card();
        add.addView(navRow(ProtoIcons.Icon.ALERT, getString(R.string.alerts_add_low), "",
                this::addLowRule), margin(0, 0, 0, 0));
        add.addView(navRow(ProtoIcons.Icon.WITHDRAW, getString(R.string.alerts_add_large), "",
                this::addLargeRule), margin(0, 4, 0, 0));
        add.addView(navRow(ProtoIcons.Icon.SALARY, getString(R.string.alerts_add_salary), "",
                this::addSalaryRule), margin(0, 4, 0, 0));
        add.addView(navRow(ProtoIcons.Icon.REFRESH, getString(R.string.alerts_check_now), "",
                this::checkNow), margin(0, 4, 0, 0));
        root.addView(add);
    }

    private LinearLayout ruleRow(AlertRules.Rule rule, List<AlertRules.Rule> all) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setOrientation(LinearLayout.HORIZONTAL);
        String text;
        if (rule.type == AlertRules.LOW_BALANCE) {
            text = getString(R.string.alerts_low_text, PlanningAlerts.accountLabel(rule.bankKey),
                    PlanningFormats.amount(this, rule.threshold));
        } else if (rule.type == AlertRules.LARGE_TX) {
            text = getString(R.string.alerts_large_text, PlanningFormats.amount(this, rule.threshold));
        } else {
            text = getString(R.string.alerts_salary_text);
        }
        TextView labelView = label(text, 15, fg);
        row.addView(labelView, new LinearLayout.LayoutParams(0, -2, 1));
        Switch toggle = new Switch(this);
        toggle.setChecked(rule.enabled);
        toggle.setContentDescription(text);
        toggle.setOnCheckedChangeListener((button, on) -> {
            List<AlertRules.Rule> updated = new ArrayList<>();
            for (AlertRules.Rule r : all) {
                updated.add(r.id.equals(rule.id)
                        ? new AlertRules.Rule(r.id, r.type, r.bankKey, r.threshold, on) : r);
            }
            AlertStore.saveRules(this, updated);
        });
        row.addView(toggle);
        TextView delete = label(getString(R.string.planning_delete), 14, negativeColor);
        delete.setPadding(dp(10), dp(6), dp(4), dp(6));
        delete.setClickable(true);
        delete.setFocusable(true);
        delete.setContentDescription(getString(R.string.planning_delete) + " " + text);
        delete.setOnClickListener(v -> {
            List<AlertRules.Rule> updated = new ArrayList<>();
            for (AlertRules.Rule r : all) if (!r.id.equals(rule.id)) updated.add(r);
            AlertStore.saveRules(this, updated);
            render();
        });
        row.addView(delete);
        return row;
    }

    private void checkNow() {
        new Thread(() -> {
            int fired = 0;
            try { fired = PlanningAlerts.evaluateBlocking(this); }
            catch (RuntimeException ignored) { }
            final int count = fired;
            runOnUiThread(() -> {
                toast(count > 0 ? getString(R.string.alerts_fired_count, count)
                        : getString(R.string.alerts_none_fired));
                render();
            });
        }, "planning-alerts-now").start();
    }

    private void addSalaryRule() {
        List<AlertRules.Rule> rules = AlertStore.rules(this);
        rules.add(new AlertRules.Rule(UUID.randomUUID().toString(),
                AlertRules.SALARY, "", 0, true));
        AlertStore.saveRules(this, rules);
        toast(getString(R.string.planning_saved));
        render();
    }

    private void addLargeRule() {
        promptAmount(getString(R.string.alerts_add_large), 0, rials -> {
            if (rials <= 0) { toast(getString(R.string.calc_invalid)); return; }
            List<AlertRules.Rule> rules = AlertStore.rules(this);
            rules.add(new AlertRules.Rule(UUID.randomUUID().toString(),
                    AlertRules.LARGE_TX, "", rials, true));
            AlertStore.saveRules(this, rules);
            toast(getString(R.string.planning_saved));
            render();
        });
    }

    private void addLowRule() {
        if (txs == null) {
            if (!loadStarted) {
                loadStarted = true;
                loadTransactions(list -> { txs = list; addLowRule(); });
            } else {
                toast(getString(R.string.alerts_no_accounts));
            }
            return;
        }
        Map<String, Long> balances = new LinkedHashMap<>();
        List<Transaction> sorted = new ArrayList<>(txs);
        sorted.sort((a, b) -> Long.compare(b.date, a.date));
        for (Transaction t : sorted) {
            String key = PlanningAlerts.bankKey(t);
            if (t.balance != null && !balances.containsKey(key)) balances.put(key, t.balance);
        }
        if (balances.isEmpty()) {
            toast(getString(R.string.alerts_no_accounts));
            return;
        }
        List<String> keys = new ArrayList<>(balances.keySet());
        List<String> labels = new ArrayList<>();
        for (String key : keys) {
            labels.add(PlanningAlerts.accountLabel(key) + " — "
                    + PlanningFormats.amount(this, balances.get(key)));
        }
        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.alerts_add_low))
                .setItems(labels.toArray(new String[0]), (d, which) -> {
                    String bankKey = keys.get(which);
                    promptAmount(getString(R.string.alerts_add_low), 0, rials -> {
                        if (rials <= 0) { toast(getString(R.string.calc_invalid)); return; }
                        List<AlertRules.Rule> rules = AlertStore.rules(this);
                        rules.add(new AlertRules.Rule(UUID.randomUUID().toString(),
                                AlertRules.LOW_BALANCE, bankKey, rials, true));
                        AlertStore.saveRules(this, rules);
                        toast(getString(R.string.planning_saved));
                        render();
                    });
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }
}

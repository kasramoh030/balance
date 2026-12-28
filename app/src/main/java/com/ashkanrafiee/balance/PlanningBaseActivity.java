package com.ashkanrafiee.balance;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.function.Consumer;

/** Shared scaffold for the financial-planning screens: same theme, insets,
 *  max-width column, bottom navigation and lock overlay as the commitments
 *  screen, so planning data sits behind the app lock exactly like balances. */
abstract class PlanningBaseActivity extends Activity {
    protected LinearLayout root;
    protected int fg;
    protected int muted;
    protected int accent;
    protected int card;
    protected int negativeColor;
    protected int positiveColor;
    protected boolean persian;
    protected boolean iran;

    private LockOverlay lockOverlay;
    private ScrollView scroll;

    protected abstract void buildContent(LinearLayout root);

    protected int navTab() { return BottomNav.TAB_SETTINGS; }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        ThemeColorHelper.apply(this);
        LargeScreenOrientation.apply(this);
        if (android.os.Build.VERSION.SDK_INT >= 30)
            getWindow().setDecorFitsSystemWindows(false);
        persian = LocaleHelper.isPersian(this);
        iran = RegionHelper.isIran(this);
        fg = ExpressiveUi.color(this, R.color.fg);
        muted = ExpressiveUi.color(this, R.color.expressive_on_surface_variant);
        accent = ExpressiveUi.color(this, R.color.expressive_primary);
        card = ExpressiveUi.color(this, R.color.panel);
        negativeColor = ExpressiveUi.color(this, R.color.negative);
        positiveColor = ExpressiveUi.color(this, R.color.accent);

        scroll = new ScrollView(this);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(12), dp(20), dp(24));
        root.setOnApplyWindowInsetsListener((v, i) -> {
            int top, bottom, left, right;
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets x = i.getInsets(
                        android.view.WindowInsets.Type.systemBars()
                                | android.view.WindowInsets.Type.displayCutout());
                top = x.top; bottom = x.bottom; left = x.left; right = x.right;
            } else {
                top = i.getSystemWindowInsetTop();
                bottom = i.getSystemWindowInsetBottom();
                left = i.getSystemWindowInsetLeft();
                right = i.getSystemWindowInsetRight();
            }
            v.setPadding(left + dp(20), top + dp(12), right + dp(20), bottom + dp(24));
            return i;
        });
        scroll.addView(root, new ScrollView.LayoutParams(-1, -2));

        FrameLayout host = new FrameLayout(this);
        host.setBackground(GlowDrawables.aura(this));
        setContentView(host);
        int width = getResources().getConfiguration().screenWidthDp > 640 ? dp(640) : -1;
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        column.addView(BottomNav.create(this, navTab()), margin(20, 12, 20, 0));
        host.addView(column, new FrameLayout.LayoutParams(width, -1, Gravity.CENTER_HORIZONTAL));

        lockOverlay = new LockOverlay(this);
        lockOverlay.setUnlockListener(() -> {
            updateSecureFlag();
            render();
        });
        lockOverlay.setCancelListener(() -> lockOverlay.hide());
        host.addView(lockOverlay, new FrameLayout.LayoutParams(-1, -1));
        lockOverlay.setVisibility(View.GONE);
        updateSecureFlag();
    }

    protected void render() {
        if (root == null) return;
        root.removeAllViews();
        buildContent(root);
    }

    @Override
    protected void onStart() {
        super.onStart();
        LockManager.registerActivityStart(this);
        if (LockManager.isEnabled(this) && LockManager.isSessionLocked()) {
            lockOverlay.showLock();
        } else {
            lockOverlay.hide();
        }
        updateSecureFlag();
    }

    @Override
    protected void onResume() {
        super.onResume();
        LockManager.cancelPendingLock();
        render();
    }

    @Override
    protected void onPause() {
        if (LockManager.isEnabled(this)) {
            LockManager.scheduleLock(this);
            if (LockManager.isSessionLocked()) {
                lockOverlay.showLock();
                lockOverlay.setAutoFingerprintEnabled(false);
            }
        }
        updateSecureFlag();
        super.onPause();
    }

    @Override
    protected void onStop() {
        if (LockManager.isEnabled(this) && LockManager.registerActivityStop()) {
            lockOverlay.showLock();
            lockOverlay.setAutoFingerprintEnabled(false);
        } else {
            lockOverlay.hide();
        }
        updateSecureFlag();
        super.onStop();
    }

    private void updateSecureFlag() {
        if (LockManager.isEnabled(this)) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        } else {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
        }
    }

    // --- small view helpers -------------------------------------------------

    protected int dp(float value) { return ExpressiveUi.dp(this, value); }

    protected LinearLayout.LayoutParams margin(int l, int t, int r, int b) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(dp(l), dp(t), dp(r), dp(b));
        return lp;
    }

    protected TextView heading(String text, float size) {
        TextView t = ExpressiveUi.heading(this, text, size);
        t.setTextColor(fg);
        return t;
    }

    protected TextView label(String text, float size, int color) {
        TextView t = ExpressiveUi.label(this, text, size, color);
        t.setTextColor(color);
        return t;
    }

    protected LinearLayout card() {
        LinearLayout c = ExpressiveUi.column(this);
        c.setPadding(dp(16), dp(14), dp(16), dp(14));
        c.setBackground(ExpressiveUi.shape(this, card, 24));
        return c;
    }

    protected TextView sectionTitle(String text) {
        TextView t = heading(text, 18);
        return t;
    }

    /** Icon tile + title/subtitle row that opens a child screen. */
    protected LinearLayout navRow(ProtoIcons.Icon icon, String title, String subtitle, Runnable action) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(dp(4), dp(10), dp(4), dp(10));
        row.setBackground(ExpressiveUi.ripple(this,
                ExpressiveUi.shape(this, card, 20)));
        ImageView iv = new ImageView(this);
        iv.setImageDrawable(ProtoIcons.of(this, icon, accent));
        iv.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout tileBg = new LinearLayout(this);
        tileBg.setGravity(Gravity.CENTER);
        tileBg.setBackground(ExpressiveUi.shape(this,
                ExpressiveUi.color(this, R.color.expressive_surface_container_high), 14));
        tileBg.addView(iv, new LinearLayout.LayoutParams(dp(22), dp(22)));
        row.addView(tileBg, new LinearLayout.LayoutParams(dp(44), dp(44)));
        LinearLayout texts = ExpressiveUi.column(this);
        TextView t = label(title, 16, fg);
        texts.addView(t);
        if (subtitle != null && !subtitle.isEmpty()) {
            TextView s = label(subtitle, 13, muted);
            s.setLineSpacing(dp(2), 1.1f);
            texts.addView(s, margin(0, 3, 0, 0));
        }
        LinearLayout.LayoutParams textsLp = new LinearLayout.LayoutParams(0, -2, 1);
        textsLp.setMarginStart(dp(12));
        row.addView(texts, textsLp);
        row.setClickable(true);
        row.setFocusable(true);
        row.setContentDescription(title);
        row.setOnClickListener(v -> action.run());
        return row;
    }

    protected ProgressBar progressBar(int percent) {
        ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        bar.setProgress(Math.max(0, Math.min(100, percent)));
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(accent));
        bar.setBackgroundTintList(android.content.res.ColorStateList.valueOf(muted));
        return bar;
    }

    protected EditText inputField(String hint, String initial, int inputType) {
        EditText e = new EditText(this);
        e.setHint(hint);
        if (initial != null && !initial.isEmpty()) e.setText(initial);
        e.setInputType(inputType);
        e.setSingleLine(inputType != InputType.TYPE_CLASS_TEXT);
        e.setTextColor(fg);
        e.setHintTextColor(muted);
        e.setPadding(dp(12), dp(10), dp(12), dp(10));
        e.setBackground(ExpressiveUi.shape(this, card, 14));
        return e;
    }

    protected void toast(String text) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show();
    }

    protected LinearLayout dialogColumn() {
        LinearLayout c = ExpressiveUi.column(this);
        c.setPadding(dp(20), dp(8), dp(20), 0);
        return c;
    }

    /** Amount prompt in the display unit: callback gets rials, 0 for empty, -1 invalid. */
    protected void promptAmount(String title, long currentRials, Consumer<Long> callback) {
        EditText input = inputField(getString(R.string.planning_amount_hint,
                        getString(CurrencyHelper.CURRENCY_TOMAN.equals(CurrencyHelper.currency(this))
                                ? R.string.unit_toman : R.string.unit_rial)),
                currentRials > 0 ? String.valueOf(CurrencyHelper.CURRENCY_TOMAN.equals(
                        CurrencyHelper.currency(this)) ? currentRials / 10 : currentRials) : "",
                InputType.TYPE_CLASS_NUMBER);
        LinearLayout col = dialogColumn();
        col.addView(input, margin(0, 8, 0, 0));
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setView(col)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    String text = input.getText().toString().trim();
                    if (text.isEmpty()) { callback.accept(0L); return; }
                    callback.accept(PlanningFormats.parseAmountRials(this, text));
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    protected void promptText(String title, String hint, String initial, Consumer<String> callback) {
        EditText input = inputField(hint, initial, InputType.TYPE_CLASS_TEXT);
        LinearLayout col = dialogColumn();
        col.addView(input, margin(0, 8, 0, 0));
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setView(col)
                .setPositiveButton(android.R.string.ok, (d, w) ->
                        callback.accept(input.getText().toString().trim()))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    protected void pickDate(long initialMs, Consumer<Long> callback) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(initialMs > 0 ? initialMs : System.currentTimeMillis());
        new DatePickerDialog(this, (view, y, m, d) -> {
            Calendar picked = Calendar.getInstance();
            picked.clear();
            picked.set(y, m, d, 9, 0, 0);
            callback.accept(picked.getTimeInMillis());
        }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show();
    }

    /** All saved transactions on a background thread, newest first. */
    protected void loadTransactions(Consumer<List<Transaction>> callback) {
        new Thread(() -> {
            List<Transaction> txs;
            try {
                txs = BalanceData.readTransactions(this);
            } catch (RuntimeException e) {
                txs = new ArrayList<>();
            }
            List<Transaction> copy = txs == null ? new ArrayList<Transaction>() : txs;
            runOnUiThread(() -> callback.accept(copy));
        }, "planning-load").start();
    }
}

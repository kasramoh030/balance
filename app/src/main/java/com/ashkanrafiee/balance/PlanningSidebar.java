package com.ashkanrafiee.balance;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Financial-planning sidebar: a right-anchored drawer over the dashboard.
 *
 *  <p>Choreography lives in {@code MainActivity.dispatchTouchEvent}: a leftward
 *  drag anywhere on the dashboard pulls the panel in following the finger, a
 *  rightward drag on the open panel pushes it back out, and release snaps by
 *  position or fling velocity. This view only renders the fraction it is given
 *  (panel translation + scrim alpha), builds the panel content, and animates
 *  snaps. Fully closed it is {@link View#GONE} and touches pass straight
 *  through to the dashboard. */
final class PlanningSidebar extends FrameLayout {
    private final Activity activity;
    private final LinearLayout panel;
    private final View scrim;
    private final int panelWidthPx;
    private float fraction;
    private boolean openTarget;
    private ValueAnimator animator;

    PlanningSidebar(Activity activity) {
        super(activity);
        this.activity = activity;
        setVisibility(View.GONE);

        int fg = ExpressiveUi.color(activity, R.color.fg);
        int mutedC = ExpressiveUi.color(activity, R.color.expressive_on_surface_variant);
        int accent = ExpressiveUi.color(activity, R.color.expressive_primary);
        int panelColor = ExpressiveUi.color(activity, R.color.panel);

        int screenW = getResources().getDisplayMetrics().widthPixels;
        panelWidthPx = Math.min(dp(300), (int) (screenW * 0.85f));

        scrim = new View(activity);
        scrim.setBackground(new ColorDrawable(Color.BLACK));
        scrim.setOnClickListener(v -> closeAnimated());
        addView(scrim, new FrameLayout.LayoutParams(-1, -1));

        panel = new LinearLayout(activity);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(18), dp(18), dp(18), dp(18));
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        float r = dp(24);
        // leading (left, toward the dashboard) corners rounded; trailing edge square
        bg.setCornerRadii(new float[]{r, r, 0, 0, 0, 0, r, r});
        bg.setColor(panelColor);
        panel.setBackground(bg);
        panel.setElevation(dp(12));
        panel.setOnApplyWindowInsetsListener((v, i) -> {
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
            v.setPadding(left + dp(18), top + dp(18), right + dp(18), bottom + dp(18));
            return i;
        });

        // header: icon tile + title/subtitle + close button
        LinearLayout header = new LinearLayout(activity);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout tile = new LinearLayout(activity);
        tile.setGravity(Gravity.CENTER);
        tile.setBackground(ExpressiveUi.shape(activity,
                ExpressiveUi.color(activity, R.color.expressive_surface_container_high), 16));
        ImageView tileIcon = new ImageView(activity);
        tileIcon.setImageDrawable(ProtoIcons.of(activity, ProtoIcons.Icon.BANK, accent));
        tileIcon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        tile.addView(tileIcon, new LinearLayout.LayoutParams(dp(26), dp(26)));
        header.addView(tile, new LinearLayout.LayoutParams(dp(52), dp(52)));

        LinearLayout texts = ExpressiveUi.column(activity);
        TextView title = ExpressiveUi.label(activity, activity.getString(R.string.planning_title), 20, fg);
        title.setTextColor(fg);
        texts.addView(title);
        TextView sub = ExpressiveUi.label(activity, activity.getString(R.string.planning_subtitle), 12.5f, mutedC);
        sub.setTextColor(mutedC);
        sub.setLineSpacing(dp(2), 1.15f);
        texts.addView(sub, margin(0, 3, 0, 0));
        LinearLayout.LayoutParams textsLp = new LinearLayout.LayoutParams(0, -2, 1);
        textsLp.setMarginStart(dp(12));
        header.addView(texts, textsLp);

        android.widget.ImageButton close = ExpressiveUi.iconButton(activity,
                ProtoIcons.of(activity, ProtoIcons.Icon.CLOSE, fg),
                activity.getString(android.R.string.cancel), false);
        close.setOnClickListener(v -> closeAnimated());
        header.addView(close);
        panel.addView(header);

        View divider = new View(activity);
        divider.setBackgroundColor(ExpressiveUi.color(activity, R.color.outline));
        panel.addView(divider, margin(0, 16, 0, 16));

        ScrollView scroll = new ScrollView(activity);
        LinearLayout items = ExpressiveUi.column(activity);
        items.addView(itemRow(ProtoIcons.Icon.TAG, R.string.planning_categories_title,
                CategoriesActivity.class));
        items.addView(itemRow(ProtoIcons.Icon.ALERT, R.string.planning_alerts_title,
                AlertsActivity.class), margin(0, 4, 0, 0));
        items.addView(itemRow(ProtoIcons.Icon.SPARKLE, R.string.planning_goals_title,
                GoalsActivity.class), margin(0, 4, 0, 0));
        items.addView(itemRow(ProtoIcons.Icon.NOTE, R.string.planning_cheques_title,
                ChequesActivity.class), margin(0, 4, 0, 0));
        items.addView(itemRow(ProtoIcons.Icon.REPEAT, R.string.planning_recurring_title,
                RecurringActivity.class), margin(0, 4, 0, 0));
        items.addView(itemRow(ProtoIcons.Icon.SCALE, R.string.planning_calculator_title,
                CalculatorActivity.class), margin(0, 4, 0, 0));
        items.addView(itemRow(ProtoIcons.Icon.EXPORT, R.string.planning_report_title,
                ReportActivity.class), margin(0, 4, 0, 0));
        scroll.addView(items, new ScrollView.LayoutParams(-1, -2));
        panel.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        TextView footer = ExpressiveUi.label(activity, versionFooter(), 12, mutedC);
        footer.setTextColor(mutedC);
        footer.setGravity(Gravity.CENTER);
        panel.addView(footer, margin(0, 12, 0, 0));

        addView(panel, new FrameLayout.LayoutParams(panelWidthPx, -1, Gravity.RIGHT));
        applyFraction(0f);
    }

    private LinearLayout itemRow(ProtoIcons.Icon icon, int titleRes, Class<?> target) {
        int fg = ExpressiveUi.color(activity, R.color.fg);
        int accent = ExpressiveUi.color(activity, R.color.expressive_primary);
        LinearLayout row = new LinearLayout(activity);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(dp(8), dp(12), dp(8), dp(12));
        row.setBackground(ExpressiveUi.ripple(activity,
                ExpressiveUi.shape(activity, Color.TRANSPARENT, 18)));
        LinearLayout tile = new LinearLayout(activity);
        tile.setGravity(Gravity.CENTER);
        tile.setBackground(ExpressiveUi.shape(activity,
                ExpressiveUi.color(activity, R.color.expressive_surface_container_high), 14));
        ImageView iv = new ImageView(activity);
        iv.setImageDrawable(ProtoIcons.of(activity, icon, accent));
        iv.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        tile.addView(iv, new LinearLayout.LayoutParams(dp(22), dp(22)));
        row.addView(tile, new LinearLayout.LayoutParams(dp(44), dp(44)));
        TextView title = ExpressiveUi.label(activity, activity.getString(titleRes), 16, fg);
        title.setTextColor(fg);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(0, -2, 1);
        titleLp.setMarginStart(dp(12));
        row.addView(title, titleLp);
        row.setClickable(true);
        row.setFocusable(true);
        row.setContentDescription(activity.getString(titleRes));
        row.setOnClickListener(v -> {
            closeAnimated();
            activity.startActivity(new Intent(activity, target));
        });
        return row;
    }

    private String versionFooter() {
        String version = "";
        try {
            version = activity.getPackageManager()
                    .getPackageInfo(activity.getPackageName(), 0).versionName;
        } catch (Exception ignored) { }
        return "Jeyb" + (version == null || version.isEmpty() ? "" : " " + version);
    }

    private int dp(float value) { return ExpressiveUi.dp(activity, value); }

    private LinearLayout.LayoutParams margin(int l, int t, int r, int b) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(dp(l), dp(t), dp(r), dp(b));
        return lp;
    }

    int getPanelWidthPx() { return panelWidthPx; }

    boolean isOpenTarget() { return openTarget; }

    float getFraction() { return fraction; }

    /** Drag entry point: cancels any running snap animation and applies directly. */
    void setFraction(float f) {
        if (animator != null) animator.cancel();
        applyFraction(f);
    }

    void snapTo(float target) {
        openTarget = target > 0.5f;
        animateTo(target);
    }

    void openAnimated() { snapTo(1f); }

    void closeAnimated() { snapTo(0f); }

    private void animateTo(float target) {
        if (animator != null) animator.cancel();
        float from = fraction;
        float dist = Math.abs(target - from);
        if (dist < 0.001f) {
            applyFraction(target);
            return;
        }
        animator = ValueAnimator.ofFloat(from, target);
        animator.setDuration((long) (300 * dist) + 60);
        animator.setInterpolator(new DecelerateInterpolator(1.8f));
        animator.addUpdateListener(a -> applyFraction((Float) a.getAnimatedValue()));
        animator.start();
    }

    private void applyFraction(float f) {
        fraction = Math.max(0f, Math.min(1f, f));
        if (fraction <= 0.001f) {
            setVisibility(View.GONE);
            panel.setTranslationX(panelWidthPx);
            return;
        }
        setVisibility(View.VISIBLE);
        panel.setTranslationX((1f - fraction) * panelWidthPx);
        scrim.getBackground().setAlpha((int) (fraction * 170));
    }

    @Override
    protected void onDetachedFromWindow() {
        if (animator != null) animator.cancel();
        super.onDetachedFromWindow();
    }
}

package com.ashkanrafiee.balance;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/** Financial-planning sidebar: a right-anchored drawer over the dashboard.
 *
 *  <p>Choreography lives in {@code MainActivity.dispatchTouchEvent}: a leftward
 *  drag anywhere on the dashboard pulls the panel in following the finger, a
 *  rightward drag on the open panel pushes it back out, and release snaps by
 *  position or fling velocity. This view only renders the fraction it is given
 *  (panel translation, gradient scrim, a touch of inner parallax), builds the
 *  grouped panel content, and animates snaps. Fully closed it is
 *  {@link View#GONE} and touches pass straight through to the dashboard.
 *
 *  <p>Panel anatomy (top to bottom): brand header with the app-icon tile, a
 *  next-due summary card when a commitment is due within 45 days, three
 *  grouped feature sections (money &amp; alerts / payments / reports) whose
 *  rows carry a tinted icon tile, title, one-line description and a chevron,
 *  and a version footer. A hairline highlights the leading edge and a small
 *  grab pill sits on it, echoing the drawer affordance. */
final class PlanningSidebar extends FrameLayout {
    private final Activity activity;
    private final FrameLayout panel;
    private LinearLayout panelBody; // assigned after the insets listener is registered
    private final GradientDrawable scrimDrawable;
    private final int panelWidthPx;

    private final LinearLayout summaryCard;
    private final TextView summaryName;
    private final TextView summaryAmount;
    private final TextView summaryChip;

    private float fraction;
    private boolean openTarget;
    private ValueAnimator animator;
    private static final java.util.concurrent.ExecutorService SUMMARY_EXECUTOR =
            java.util.concurrent.Executors.newSingleThreadExecutor();
    private volatile int summaryGeneration;

    /** Small directional chevron (points toward the reading end: left in RTL, right in LTR). */
    static final class ChevronView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path chevron = new Path();

        ChevronView(Context context, int color) {
            super(context);
            paint.setColor(color);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2f * getResources().getDisplayMetrics().density);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth();
            int h = getHeight();
            if (w == 0 || h == 0) return;
            boolean rtl = getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
            float x1 = rtl ? w * 0.66f : w * 0.34f;
            float x2 = rtl ? w * 0.34f : w * 0.66f;
            chevron.reset();
            chevron.moveTo(x1, h * 0.20f);
            chevron.lineTo(x2, h * 0.50f);
            chevron.lineTo(x1, h * 0.80f);
            canvas.drawPath(chevron, paint);
        }
    }

    PlanningSidebar(Activity activity) {
        super(activity);
        this.activity = activity;
        setVisibility(View.GONE);

        int fg = ExpressiveUi.color(activity, R.color.fg);
        int mutedC = ExpressiveUi.color(activity, R.color.expressive_on_surface_variant);
        int accent = ExpressiveUi.color(activity, R.color.expressive_primary);
        int panelColor = ExpressiveUi.color(activity, R.color.panel);
        int surfaceLow = ExpressiveUi.color(activity, R.color.expressive_surface_container);
        int dividerColor = ExpressiveUi.color(activity, R.color.divider);
        int onContainer = ExpressiveUi.color(activity, R.color.expressive_on_primary_container);

        int screenW = getResources().getDisplayMetrics().widthPixels;
        panelWidthPx = Math.min(dp(300), (int) (screenW * 0.85f));

        // Gradient scrim: clear toward the dashboard, deepening toward the panel edge.
        scrimDrawable = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{Color.argb(0, 0, 0, 0), Color.argb(185, 0, 0, 0)});
        View scrim = new View(activity);
        scrim.setBackground(scrimDrawable);
        scrim.setOnClickListener(v -> closeAnimated());
        addView(scrim, new FrameLayout.LayoutParams(-1, -1));

        // Panel shell: soft vertical gradient, generously rounded leading corners.
        panel = new FrameLayout(activity);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{panelColor, surfaceLow});
        float r = dp(28);
        // leading (left, toward the dashboard) corners rounded; trailing edge square
        bg.setCornerRadii(new float[]{r, r, 0, 0, 0, 0, r, r});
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
            panelBody.setPadding(left + dp(18), top + dp(18), right + dp(18), bottom + dp(18));
            return i;
        });

        panelBody = new LinearLayout(activity);
        panelBody.setOrientation(LinearLayout.VERTICAL);
        panelBody.setPadding(dp(18), dp(18), dp(18), dp(18));

        // Header: app-icon brand tile + title/subtitle + close button.
        LinearLayout header = new LinearLayout(activity);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout tile = new LinearLayout(activity);
        tile.setGravity(Gravity.CENTER);
        tile.setBackground(ExpressiveUi.shape(activity, Color.rgb(11, 18, 32), 16));
        ImageView tileIcon = new ImageView(activity);
        android.graphics.drawable.Drawable brand = null;
        try {
            brand = getResources().getDrawable(R.drawable.ic_balance_foreground, activity.getTheme());
        } catch (Exception ignored) { }
        if (brand != null) {
            tileIcon.setImageDrawable(brand);
            tileIcon.setPadding(dp(7), dp(7), dp(7), dp(7));
        } else {
            tileIcon.setImageDrawable(ProtoIcons.of(activity, ProtoIcons.Icon.BANK, Color.WHITE));
        }
        tileIcon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        tile.addView(tileIcon, new LinearLayout.LayoutParams(dp(52), dp(52)));
        header.addView(tile, new LinearLayout.LayoutParams(dp(52), dp(52)));

        LinearLayout texts = ExpressiveUi.column(activity);
        TextView title = ExpressiveUi.heading(activity, activity.getString(R.string.planning_title), 21);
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
        panelBody.addView(header);

        panelBody.addView(hairline(dividerColor, 18, 14));

        // Next-due summary card (populated by refreshSummary on open; hidden when none due).
        summaryCard = new LinearLayout(activity);
        summaryCard.setGravity(Gravity.CENTER_VERTICAL);
        summaryCard.setOrientation(LinearLayout.HORIZONTAL);
        summaryCard.setPadding(dp(12), dp(12), dp(12), dp(12));
        summaryCard.setBackground(ExpressiveUi.outline(activity,
                ExpressiveUi.color(activity, R.color.expressive_primary_container), 20, dividerColor));
        summaryCard.setClickable(true);
        summaryCard.setFocusable(true);
        summaryCard.setOnClickListener(v -> {
            closeAnimated();
            activity.startActivity(new Intent(activity, CommitmentsActivity.class));
        });
        LinearLayout summaryTile = new LinearLayout(activity);
        summaryTile.setGravity(Gravity.CENTER);
        summaryTile.setBackground(ExpressiveUi.shape(activity, panelColor, 12));
        ImageView summaryIcon = new ImageView(activity);
        summaryIcon.setImageDrawable(ProtoIcons.of(activity, ProtoIcons.Icon.COMMITMENTS, accent));
        summaryIcon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        summaryTile.addView(summaryIcon, new LinearLayout.LayoutParams(dp(22), dp(22)));
        summaryCard.addView(summaryTile, new LinearLayout.LayoutParams(dp(40), dp(40)));

        LinearLayout summaryTexts = ExpressiveUi.column(activity);
        TextView dueLabel = ExpressiveUi.label(activity,
                activity.getString(R.string.sidebar_next_due_label), 11.5f, onContainer);
        dueLabel.setTextColor(onContainer);
        summaryTexts.addView(dueLabel);
        summaryName = ExpressiveUi.heading(activity, "", 15);
        summaryName.setTextColor(onContainer);
        summaryName.setSingleLine(true);
        summaryName.setEllipsize(android.text.TextUtils.TruncateAt.END);
        summaryTexts.addView(summaryName, margin(0, 2, 0, 0));
        summaryAmount = ExpressiveUi.label(activity, "", 12.5f, onContainer);
        summaryAmount.setTextColor(onContainer);
        summaryTexts.addView(summaryAmount, margin(0, 1, 0, 0));
        LinearLayout.LayoutParams summaryTextsLp = new LinearLayout.LayoutParams(0, -2, 1);
        summaryTextsLp.setMarginStart(dp(10));
        summaryCard.addView(summaryTexts, summaryTextsLp);

        summaryChip = ExpressiveUi.label(activity, "", 11.5f, accent);
        summaryChip.setTypeface(Fonts.medium(activity));
        summaryChip.setTextColor(accent);
        summaryChip.setPadding(dp(10), dp(5), dp(10), dp(5));
        summaryChip.setBackground(ExpressiveUi.shape(activity, panelColor, 50));
        LinearLayout.LayoutParams chipLp = new LinearLayout.LayoutParams(-2, -2);
        chipLp.setMarginStart(dp(8));
        summaryCard.addView(summaryChip, chipLp);
        summaryCard.setVisibility(View.GONE);
        panelBody.addView(summaryCard, margin(0, 0, 0, 2));

        // Grouped feature sections.
        ScrollView scroll = new ScrollView(activity);
        LinearLayout items = ExpressiveUi.column(activity);

        items.addView(sectionHeader(R.string.sidebar_section_budget, mutedC), rowLp(6));
        items.addView(itemRow(ProtoIcons.Icon.TAG, R.string.planning_categories_title,
                R.string.planning_categories_sub, Color.rgb(14, 165, 164), panelColor,
                CategoriesActivity.class), rowLp(2));
        items.addView(itemRow(ProtoIcons.Icon.ALERT, R.string.planning_alerts_title,
                R.string.planning_alerts_sub, Color.rgb(225, 29, 72), panelColor,
                AlertsActivity.class), rowLp(2));
        items.addView(itemRow(ProtoIcons.Icon.SPARKLE, R.string.planning_goals_title,
                R.string.planning_goals_sub, Color.rgb(217, 119, 6), panelColor,
                GoalsActivity.class), rowLp(2));

        items.addView(sectionHeader(R.string.sidebar_section_payments, mutedC), rowLp(18));
        items.addView(itemRow(ProtoIcons.Icon.NOTE, R.string.planning_cheques_title,
                R.string.planning_cheques_sub, Color.rgb(124, 58, 237), panelColor,
                ChequesActivity.class), rowLp(2));
        items.addView(itemRow(ProtoIcons.Icon.REPEAT, R.string.planning_recurring_title,
                R.string.planning_recurring_sub, Color.rgb(37, 99, 235), panelColor,
                RecurringActivity.class), rowLp(2));
        items.addView(itemRow(ProtoIcons.Icon.SCALE, R.string.planning_calculator_title,
                R.string.planning_calculator_sub, Color.rgb(5, 150, 105), panelColor,
                CalculatorActivity.class), rowLp(2));

        items.addView(sectionHeader(R.string.sidebar_section_reports, mutedC), rowLp(18));
        items.addView(itemRow(ProtoIcons.Icon.EXPORT, R.string.planning_report_title,
                R.string.planning_report_sub, Color.rgb(79, 70, 229), panelColor,
                ReportActivity.class), rowLp(2));

        scroll.addView(items, new ScrollView.LayoutParams(-1, -2));
        panelBody.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        panelBody.addView(hairline(dividerColor, 12, 12));
        TextView footer = ExpressiveUi.label(activity, versionFooter(), 12, mutedC);
        footer.setTextColor(mutedC);
        footer.setGravity(Gravity.CENTER);
        panelBody.addView(footer);

        panel.addView(panelBody, new FrameLayout.LayoutParams(-1, -1));

        // Hairline highlight on the leading edge + grab pill (drawer affordance).
        View edge = new View(activity);
        edge.setBackgroundColor(ExpressiveUi.blend(panelColor, fg, 0.16f));
        edge.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        panel.addView(edge, new FrameLayout.LayoutParams(dp(1), -1, Gravity.LEFT));

        View grab = new View(activity);
        grab.setBackground(ExpressiveUi.shape(activity,
                ExpressiveUi.blend(panelColor, fg, 0.30f), 50));
        grab.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        FrameLayout.LayoutParams grabLp = new FrameLayout.LayoutParams(
                dp(4), dp(44), Gravity.LEFT | Gravity.CENTER_VERTICAL);
        grabLp.setMarginStart(dp(5));
        panel.addView(grab, grabLp);

        addView(panel, new FrameLayout.LayoutParams(panelWidthPx, -1, Gravity.RIGHT));
        refreshSummary();
        applyFraction(0f);
    }

    private View hairline(int color, int topDp, int bottomDp) {
        View line = new View(activity);
        line.setBackgroundColor(color);
        line.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Math.max(1, dp(1)));
        lp.setMargins(0, dp(topDp), 0, dp(bottomDp));
        line.setLayoutParams(lp);
        return line;
    }

    private TextView sectionHeader(int titleRes, int mutedC) {
        TextView header = ExpressiveUi.label(activity, activity.getString(titleRes), 12, mutedC);
        header.setTypeface(Fonts.medium(activity));
        header.setTextColor(mutedC);
        header.setLetterSpacing(0.04f);
        return header;
    }

    private LinearLayout itemRow(ProtoIcons.Icon icon, int titleRes, int subtitleRes, int hue,
            int panelColor, Class<?> target) {
        int fg = ExpressiveUi.color(activity, R.color.fg);
        int mutedC = ExpressiveUi.color(activity, R.color.expressive_on_surface_variant);
        LinearLayout row = new LinearLayout(activity);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(dp(10), dp(10), dp(10), dp(10));
        row.setBackground(ExpressiveUi.ripple(activity,
                ExpressiveUi.shape(activity, Color.TRANSPARENT, 18)));
        LinearLayout tile = new LinearLayout(activity);
        tile.setGravity(Gravity.CENTER);
        tile.setBackground(ExpressiveUi.shape(activity,
                ExpressiveUi.blend(panelColor, hue, 0.16f), 14));
        ImageView iv = new ImageView(activity);
        iv.setImageDrawable(ProtoIcons.of(activity, icon, hue));
        iv.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        tile.addView(iv, new LinearLayout.LayoutParams(dp(23), dp(23)));
        row.addView(tile, new LinearLayout.LayoutParams(dp(46), dp(46)));

        LinearLayout texts = ExpressiveUi.column(activity);
        TextView title = ExpressiveUi.label(activity, activity.getString(titleRes), 15.5f, fg);
        title.setTypeface(Fonts.medium(activity));
        title.setTextColor(fg);
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        texts.addView(title);
        TextView subtitle = ExpressiveUi.label(activity, activity.getString(subtitleRes), 12, mutedC);
        subtitle.setTextColor(mutedC);
        subtitle.setSingleLine(true);
        subtitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        texts.addView(subtitle, margin(0, 2, 0, 0));
        LinearLayout.LayoutParams textsLp = new LinearLayout.LayoutParams(0, -2, 1);
        textsLp.setMarginStart(dp(12));
        row.addView(texts, textsLp);

        ChevronView chevron = new ChevronView(activity, mutedC);
        LinearLayout.LayoutParams chevronLp = new LinearLayout.LayoutParams(dp(16), dp(16));
        chevronLp.setMarginStart(dp(6));
        row.addView(chevron, chevronLp);

        row.setClickable(true);
        row.setFocusable(true);
        row.setContentDescription(activity.getString(titleRes));
        row.setOnClickListener(v -> {
            closeAnimated();
            activity.startActivity(new Intent(activity, target));
        });
        return row;
    }

    /** Re-reads commitments and shows the soonest due within 45 days (card hidden otherwise).
     *  The store read happens on a background thread: CommitmentStore.access synchronizes on
     *  the BalanceData monitor and opens a writable database, so calling it from the UI thread
     *  (constructor / sidebar open) could block the interface behind background reminder work. */
    private void refreshSummary() {
        final int generation = ++summaryGeneration;
        SUMMARY_EXECUTOR.execute(() -> {
            String name = null;
            String amount = null;
            String chip = null;
            try {
                List<Commitment> list = CommitmentStore.read(activity);
                CalendarSystem cal = PlanningFormats.displayCalendar(activity);
                long now = System.currentTimeMillis();
                Commitment best = null;
                long bestDue = Long.MAX_VALUE;
                for (Commitment c : list) {
                    Long due = Commitment.nextDue(c, cal, now);
                    if (due != null && due.longValue() < bestDue) {
                        bestDue = due.longValue();
                        best = c;
                    }
                }
                if (best != null && bestDue - now <= 45L * 86400000L) {
                    name = best.name;
                    amount = PlanningFormats.amount(activity, best.amount);
                    long days = bestDue <= now ? 0 : (bestDue - now + 86399999L) / 86400000L;
                    chip = days == 0
                            ? activity.getString(R.string.sidebar_due_today)
                            : days == 1
                                    ? activity.getString(R.string.sidebar_due_tomorrow)
                                    : activity.getString(R.string.sidebar_due_in_days, days);
                }
            } catch (Exception ignored) { }
            final String fName = name;
            final String fAmount = amount;
            final String fChip = chip;
            panelBody.post(() -> {
                if (generation != summaryGeneration || panelBody == null) return;
                if (fName == null) {
                    summaryCard.setVisibility(View.GONE);
                } else {
                    summaryName.setText(fName);
                    summaryAmount.setText(fAmount);
                    summaryChip.setText(fChip);
                    summaryCard.setVisibility(View.VISIBLE);
                }
            });
        });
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

    private LinearLayout.LayoutParams rowLp(int topDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, dp(topDp), 0, 0);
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

    private void markHintSeen() {
        try {
            activity.getSharedPreferences("ui_hints", Context.MODE_PRIVATE).edit()
                    .putBoolean("sidebar_hint_seen", true).apply();
        } catch (Exception ignored) { }
    }

    void snapTo(float target) {
        openTarget = target > 0.5f;
        if (openTarget) {
            refreshSummary();
            markHintSeen();
        }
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
        animator.setDuration((long) (340 * dist) + 80);
        animator.setInterpolator(new DecelerateInterpolator(2.0f));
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
        // Inner parallax: content lags the panel slightly for depth while dragging.
        panelBody.setTranslationX(-(1f - fraction) * dp(10));
        scrimDrawable.setAlpha((int) (fraction * 255));
    }

    @Override
    protected void onDetachedFromWindow() {
        if (animator != null) animator.cancel();
        super.onDetachedFromWindow();
    }
}

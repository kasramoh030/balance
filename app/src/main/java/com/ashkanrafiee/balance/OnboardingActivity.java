package com.ashkanrafiee.balance;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** First-run setup and a replayable tour of the dashboard, presented as a swipeable
 *  welcome pager: each page settles in with its own motion and the dots/buttons follow. */
public final class OnboardingActivity extends Activity {
    private static final int SMS_REQUEST = 11;
    private static final String STATE_STEP = "onboarding_step";
    private static final String STATE_SMS_HANDLED = "onboarding_sms_handled";
    private static final String STATE_SMS_PENDING = "onboarding_sms_pending";
    static final String EXTRA_FIRST_RUN = "first_run";
    /** First-run setup already handled SMS access, so the dashboard shouldn't ask again. */
    public static final String EXTRA_ASKED_SMS = "asked_sms";
    private static final int PAGE_WELCOME = 0, PAGE_SMS = 1, PAGE_BANKS = 2, PAGE_TOOLS = 3;

    int bg, fg, muted;
    private LockOverlay lockOverlay;
    private HorizontalScrollView pager;
    private final List<Integer> visibleSteps = new ArrayList<>();
    private final List<LinearLayout> pageColumns = new ArrayList<>();
    private final List<View> dots = new ArrayList<>();
    private LinearLayout dotsHost;
    private LinearLayout smsColumn;
    private TextView primary, back, progress, skip;
    private int pageWidth;
    private int step;
    private boolean firstRun, smsHandled, smsPending;
    private final Runnable settleRunnable = this::settlePager;

    int color(int res) { return ThemeColorHelper.color(this, res); }

    int dp(float n) { return (int) (n * getResources().getDisplayMetrics().density + .5f); }

    TextView text(String s, float size, int color) {
        TextView v = new TextView(this);
        v.setText(s);
        v.setTextSize(size);
        v.setTextColor(color);
        v.setTypeface(Fonts.text(this));
        return v;
    }

    /** Paragraph text. Forces the base direction to the interface direction so a paragraph that
     *  happens to start with a Latin word (like a brand name) still flows right-to-left on RTL
     *  locales instead of hijacking the whole block to left-to-right. */
    TextView paragraph(String s, float size, int color) {
        TextView v = text(s, size, color);
        v.setTextDirection(getResources().getConfiguration().getLayoutDirection()
            == View.LAYOUT_DIRECTION_RTL ? View.TEXT_DIRECTION_RTL : View.TEXT_DIRECTION_LTR);
        return v;
    }

    GradientDrawable rounded(int color, float radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radius));
        return g;
    }

    LinearLayout.LayoutParams margin(int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(dp(l), dp(t), dp(r), dp(b));
        return p;
    }

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(LocaleHelper.wrap(ThemeHelper.wrap(base)));
    }

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        ThemeColorHelper.apply(this);
        LargeScreenOrientation.apply(this);
        if (Build.VERSION.SDK_INT >= 30)
            getWindow().setDecorFitsSystemWindows(false);
        firstRun = getIntent().getBooleanExtra(EXTRA_FIRST_RUN, false);
        if (state != null) {
            step = state.getInt(STATE_STEP, PAGE_WELCOME);
            smsHandled = state.getBoolean(STATE_SMS_HANDLED);
            smsPending = state.getBoolean(STATE_SMS_PENDING);
        }
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::navigateBack);
        }
        bg = color(R.color.bg);
        fg = color(R.color.fg);
        muted = color(R.color.muted);
        getWindow().setStatusBarColor(bg);
        getWindow().setNavigationBarColor(bg);
        getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(bg));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(24), dp(10), dp(24), dp(16));
        root.setOnApplyWindowInsetsListener((v, i) -> {
            int top, bottom, left, right;
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets x = i.getInsets(android.view.WindowInsets.Type.systemBars()
                    | android.view.WindowInsets.Type.displayCutout());
                top = x.top;
                bottom = x.bottom;
                left = x.left;
                right = x.right;
            } else {
                top = i.getSystemWindowInsetTop();
                bottom = i.getSystemWindowInsetBottom();
                left = i.getSystemWindowInsetLeft();
                right = i.getSystemWindowInsetRight();
            }
            int gutter = getResources().getConfiguration().screenWidthDp < 360 ? 16 : 24;
            v.setPadding(left + dp(gutter), top + dp(8), right + dp(gutter), bottom + dp(16));
            return i;
        });

        FrameLayout host = new FrameLayout(this);
        host.setBackground(GlowDrawables.aura(this));
        setContentView(host);
        int width = getResources().getConfiguration().screenWidthDp > 640 ? dp(640) : -1;
        host.addView(root, new FrameLayout.LayoutParams(width, -1, Gravity.CENTER_HORIZONTAL));

        lockOverlay = new LockOverlay(this);
        lockOverlay.setUnlockListener(this::updateSecureFlag);
        lockOverlay.setCancelListener(() -> lockOverlay.hide());
        host.addView(lockOverlay, new FrameLayout.LayoutParams(-1, -1));
        lockOverlay.setVisibility(View.GONE);
        updateSecureFlag();

        // Top bar: the app name, with a skip action at the end side.
        LinearLayout topBar = new LinearLayout(this);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        TextView name = text(getString(R.string.app_name), 18, fg);
        name.setTypeface(Fonts.text(name.getContext()), Typeface.BOLD);
        name.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        name.setMinimumHeight(dp(48));
        topBar.addView(name);
        topBar.addView(new View(this), new LinearLayout.LayoutParams(0, 0, 1));
        skip = navigationButton(R.string.onboarding_skip, this::skipToNext);
        skip.setTextColor(color(R.color.expressive_primary));
        skip.setTypeface(Fonts.medium(this));
        topBar.addView(skip);
        root.addView(topBar, new LinearLayout.LayoutParams(-1, -2));

        // The pager: one full-width page per step, laid out left-to-right in both directions
        // (time and the tour flow the same way everywhere); page text keeps the locale direction.
        android.content.res.Configuration cfg = getResources().getConfiguration();
        int gutterDp = cfg.screenWidthDp < 360 ? 16 : 24;
        pageWidth = getResources().getDisplayMetrics().widthPixels - 2 * dp(gutterDp);
        if (cfg.screenWidthDp > 640) pageWidth = dp(640) - 2 * dp(gutterDp);

        visibleSteps.add(PAGE_WELCOME);
        if (firstRun) visibleSteps.add(PAGE_SMS);
        visibleSteps.add(PAGE_BANKS);
        visibleSteps.add(PAGE_TOOLS);

        pager = new HorizontalScrollView(this);
        pager.setHorizontalScrollBarEnabled(false);
        pager.setFillViewport(true);
        LinearLayout pageHost = new LinearLayout(this);
        pageHost.setOrientation(LinearLayout.HORIZONTAL);
        pageHost.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        for (int pageStep : visibleSteps) {
            ScrollView pageScroll = new ScrollView(this);
            pageScroll.setFillViewport(true);
            pageScroll.setVerticalScrollBarEnabled(false);
            LinearLayout column = pageColumn(pageStep);
            if (pageStep == PAGE_SMS) smsColumn = column;
            pageColumns.add(column);
            pageScroll.addView(column, new ScrollView.LayoutParams(-1, -2));
            pageHost.addView(pageScroll, new LinearLayout.LayoutParams(pageWidth, -1));
        }
        pager.addView(pageHost, new HorizontalScrollView.LayoutParams(-1, -1));
        pager.setOnScrollChangeListener((v, x, y, oldX, oldY) -> {
            updateDots(nearestPage());
            pager.removeCallbacks(settleRunnable);
            pager.postDelayed(settleRunnable, 140);
        });
        root.addView(pager, new LinearLayout.LayoutParams(-1, 0, 1));

        dotsHost = new LinearLayout(this);
        dotsHost.setGravity(Gravity.CENTER_VERTICAL);
        dotsHost.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        LinearLayout.LayoutParams dotsParams = new LinearLayout.LayoutParams(-2, dp(24));
        dotsParams.gravity = Gravity.CENTER_HORIZONTAL;
        dotsParams.topMargin = dp(6);
        root.addView(dotsHost, dotsParams);
        rebuildDots();

        progress = text("", 13, muted);
        progress.setGravity(Gravity.CENTER);
        progress.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        progress.setPadding(0, dp(2), 0, dp(8));
        root.addView(progress);

        LinearLayout actions = new LinearLayout(this);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        back = navigationButton(R.string.onboarding_back, this::navigateBack);
        back.setTextColor(color(R.color.expressive_primary));
        actions.addView(back);
        primary = navigationButton(R.string.onboarding_next, this::advance);
        primary.setTextSize(17);
        primary.setMinHeight(dp(56));
        primary.setTypeface(Fonts.text(primary.getContext()), Typeface.BOLD);
        primary.setTextColor(ExpressiveUi.color(this, R.color.expressive_on_primary));
        primary.setGravity(Gravity.CENTER);
        primary.setPadding(dp(16), dp(14), dp(16), dp(14));
        primary.setBackground(ExpressiveUi.ripple(this,
            ExpressiveUi.shape(this, ExpressiveUi.color(this, R.color.expressive_primary),
                28)));
        LinearLayout.LayoutParams primaryParams = new LinearLayout.LayoutParams(0, -2, 1);
        back.setPaddingRelative(0, 0, dp(8), 0);
        actions.addView(primary, primaryParams);
        root.addView(actions);

        int initialIndex = indexOfStep(step);
        step = visibleSteps.get(initialIndex);
        updateChrome();
        pager.post(() -> {
            pager.scrollTo(initialIndex * pageWidth, 0);
            animatePage(initialIndex);
        });
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        outState.putInt(STATE_STEP, step);
        outState.putBoolean(STATE_SMS_HANDLED, smsHandled);
        outState.putBoolean(STATE_SMS_PENDING, smsPending);
        super.onSaveInstanceState(outState);
    }

    // ================= Pager plumbing =================

    private int currentIndex() {
        return Math.max(0, visibleSteps.indexOf(step));
    }

    private int indexOfStep(int target) {
        int index = visibleSteps.indexOf(target);
        return index < 0 ? 0 : index;
    }

    /** First-run swiping stops at the SMS page until permission has been handled, so the tour
     *  cannot be swiped past the one step that needs a decision. */
    private int maxPageIndex() {
        if (firstRun && !smsHandled) return indexOfStep(PAGE_SMS);
        return visibleSteps.size() - 1;
    }

    private int clampPage(int index) {
        return Math.max(0, Math.min(index, maxPageIndex()));
    }

    private int nearestPage() {
        if (pageWidth <= 0) return currentIndex();
        return clampPage((pager.getScrollX() + pageWidth / 2) / pageWidth);
    }

    private void settlePager() {
        int index = clampPage(nearestPage());
        if (pager.getScrollX() != index * pageWidth)
            pager.smoothScrollTo(index * pageWidth, 0);
        if (index != currentIndex()) commitPage(index, false);
    }

    private void commitPage(int index, boolean scroll) {
        step = visibleSteps.get(index);
        updateChrome();
        if (scroll) pager.smoothScrollTo(index * pageWidth, 0);
        animatePage(index);
    }

    private void selectStep(int target) {
        commitPage(indexOfStep(target), true);
    }

    private void skipToNext() {
        if (firstRun && !smsHandled) selectStep(PAGE_SMS);
        else commitPage(visibleSteps.size() - 1, true);
    }

    private void animatePage(int index) {
        if (index < 0 || index >= pageColumns.size()) return;
        LinearLayout column = pageColumns.get(index);
        for (int i = 0; i < column.getChildCount(); i++) {
            ExpressiveUi.animateIn(column.getChildAt(i),
                i == 0 ? ExpressiveUi.ANIM_FADE_SCALE : ExpressiveUi.ANIM_RISE, i);
        }
    }

    private void rebuildDots() {
        dotsHost.removeAllViews();
        dots.clear();
        for (int i = 0; i < visibleSteps.size(); i++) {
            View dot = new View(this);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(8), dp(8));
            if (i > 0) params.setMarginStart(dp(6));
            dotsHost.addView(dot, params);
            dots.add(dot);
        }
    }

    private void updateDots(int active) {
        for (int i = 0; i < dots.size(); i++) {
            View dot = dots.get(i);
            boolean on = i == active;
            dot.setBackground(rounded(color(on ? R.color.expressive_primary
                : R.color.expressive_surface_container_high), 4));
            LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) dot.getLayoutParams();
            if (params != null) {
                params.width = dp(on ? 24 : 8);
                dot.setLayoutParams(params);
            }
        }
    }

    private void updateChrome() {
        int pageNumber = firstRun || step == PAGE_WELCOME ? step + 1 : step;
        int pageCount = firstRun ? 4 : 3;
        progress.setText(getString(R.string.onboarding_progress, pageNumber, pageCount));
        int topic = switch (step) {
            case PAGE_SMS -> R.string.onboarding_sms_title;
            case PAGE_BANKS -> R.string.onboarding_banks_title;
            case PAGE_TOOLS -> R.string.onboarding_tools_title;
            default -> R.string.onboarding_welcome_title;
        };
        progress.setContentDescription(getString(R.string.onboarding_progress_topic,
            progress.getText(), getString(topic)));
        back.setVisibility(step == PAGE_WELCOME ? View.GONE : View.VISIBLE);
        primary.setEnabled(!smsPending);
        if (step == PAGE_TOOLS) {
            primary.setText(firstRun ? R.string.onboarding_continue : R.string.onboarding_done);
        } else {
            primary.setText(step == PAGE_SMS && !smsHandled && !hasSmsAccess()
                ? R.string.onboarding_allow_sms : R.string.onboarding_next);
        }
        int skipTarget = (firstRun && !smsHandled) ? indexOfStep(PAGE_SMS) : visibleSteps.size() - 1;
        skip.setVisibility(skipTarget != currentIndex() ? View.VISIBLE : View.GONE);
        updateDots(currentIndex());
    }

    private TextView navigationButton(int label, Runnable action) {
        TextView button = new android.widget.Button(this, null, android.R.attr.borderlessButtonStyle);
        button.setAllCaps(false);
        button.setText(label);
        button.setTextSize(14);
        button.setTextColor(fg);
        button.setTypeface(Fonts.text(this));
        button.setMinHeight(dp(48));
        button.setOnClickListener(v -> {
            if (!lockOverlay.isShowing()
                    && !(LockManager.isEnabled(this) && LockManager.isSessionLocked())) action.run();
        });
        return button;
    }

    private boolean hasSmsAccess() {
        return checkSelfPermission(Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED;
    }

    private void advance() {
        switch (step) {
            case PAGE_WELCOME: selectStep(firstRun ? PAGE_SMS : PAGE_BANKS); break;
            case PAGE_SMS:
                if (smsPending) return;
                if (!smsHandled && !hasSmsAccess()) {
                    smsPending = true;
                    primary.setEnabled(false);
                    requestPermissions(new String[]{Manifest.permission.READ_SMS}, SMS_REQUEST);
                } else {
                    finishSmsStep();
                }
                break;
            case PAGE_BANKS: selectStep(PAGE_TOOLS); break;
            case PAGE_TOOLS: finishGuide(); break;
        }
    }

    private void finishSmsStep() {
        if (!smsHandled && hasSmsAccess()) OnboardingScan.start(getApplicationContext());
        smsHandled = true;
        refreshSmsPage();
        selectStep(PAGE_BANKS);
    }

    private void refreshSmsPage() {
        if (smsColumn == null) return;
        smsColumn.removeAllViews();
        buildSmsInto(smsColumn);
    }

    // ================= Pages =================

    private LinearLayout pageColumn(int pageStep) {
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setGravity(pageStep <= PAGE_SMS ? Gravity.CENTER_VERTICAL : Gravity.TOP);
        column.setPadding(0, dp(12), 0, dp(20));
        switch (pageStep) {
            case PAGE_WELCOME: buildWelcomeInto(column); break;
            case PAGE_SMS: buildSmsInto(column); break;
            case PAGE_BANKS: buildBanksInto(column); break;
            case PAGE_TOOLS: buildToolsInto(column); break;
        }
        return column;
    }

    private void buildWelcomeInto(LinearLayout parent) {
        FrameLayout tile = new FrameLayout(this);
        tile.setBackground(ExpressiveUi.shape(this,
            ExpressiveUi.color(this, R.color.expressive_primary), 38));
        tile.setElevation(dp(10));
        ImageView mark = new ImageView(this);
        mark.setImageResource(R.drawable.ic_balance_monochrome);
        mark.setColorFilter(ExpressiveUi.color(this, R.color.expressive_on_primary));
        mark.setPadding(dp(30), dp(30), dp(30), dp(30));
        mark.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        tile.addView(mark, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout.LayoutParams tileLp = new LinearLayout.LayoutParams(dp(150), dp(150));
        tileLp.gravity = Gravity.CENTER_HORIZONTAL;
        tileLp.bottomMargin = dp(28);
        parent.addView(tile, tileLp);

        TextView heading = guideHeading(R.string.onboarding_welcome_title, 30);
        heading.setGravity(Gravity.CENTER);
        parent.addView(heading, margin(0, 0, 0, dp(12)));
        addCenteredParagraph(parent, R.string.onboarding_welcome_body, muted);
    }

    private void buildSmsInto(LinearLayout parent) {
        FrameLayout tile = new FrameLayout(this);
        tile.setBackground(rounded(color(R.color.expressive_primary_container), 32));
        ImageView mark = new ImageView(this);
        mark.setImageResource(R.drawable.ic_onboarding_sms);
        mark.setImageTintList(ColorStateList.valueOf(
            color(R.color.expressive_on_primary_container)));
        mark.setPadding(dp(28), dp(28), dp(28), dp(28));
        mark.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        tile.addView(mark, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout.LayoutParams tileLp = new LinearLayout.LayoutParams(dp(112), dp(112));
        tileLp.gravity = Gravity.CENTER_HORIZONTAL;
        tileLp.bottomMargin = dp(24);
        parent.addView(tile, tileLp);

        TextView heading = guideHeading(R.string.onboarding_sms_title, 28);
        heading.setGravity(Gravity.CENTER);
        parent.addView(heading, margin(0, 0, 0, dp(12)));
        addCenteredParagraph(parent, R.string.onboarding_sms_body, muted);
        if (hasSmsAccess()) statusPill(parent, R.string.onboarding_sms_granted, true);
        else if (smsHandled) statusPill(parent, R.string.onboarding_sms_denied, false);
    }

    private void statusPill(LinearLayout parent, int label, boolean granted) {
        TextView pill = paragraph(getString(label), 14,
            color(granted ? R.color.history_dep_fg : R.color.warn));
        pill.setGravity(Gravity.CENTER);
        pill.setPadding(dp(16), dp(8), dp(16), dp(9));
        pill.setBackground(rounded(color(granted ? R.color.history_dep_bg : R.color.warn_bg), 50));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, -2);
        params.gravity = Gravity.CENTER_HORIZONTAL;
        params.topMargin = dp(18);
        parent.addView(pill, params);
    }

    private void buildBanksInto(LinearLayout parent) {
        addHeading(parent, R.string.onboarding_banks_title);
        addParagraph(parent, R.string.onboarding_banks_body, muted);
        if (firstRun && !hasSmsAccess()) addParagraph(parent, R.string.onboarding_sms_denied, fg);
        addBalancePreview(parent);
        addGuideRow(parent, R.drawable.ic_onboarding_history, null, R.string.onboarding_history_title,
            R.string.onboarding_history_body);
        addGuideRow(parent, R.drawable.ic_visibility, null, R.string.onboarding_mask_title,
            R.string.onboarding_mask_body);
        addGuideRow(parent, 0, "⋮", R.string.onboarding_exclude_title, R.string.onboarding_exclude_body);
    }

    private void buildToolsInto(LinearLayout parent) {
        addHeading(parent, R.string.onboarding_tools_title);
        addGuideRow(parent, R.drawable.ic_cash, null, R.string.onboarding_cash_title,
            R.string.onboarding_cash_body, R.string.onboarding_cash_visibility);
        addGuideRow(parent, 0, "✓", R.string.onboarding_commitments_title,
            R.string.onboarding_commitments_body, R.string.onboarding_commitments_visibility);
    }

    private void addBalancePreview(LinearLayout parent) {
        LinearLayout preview = new LinearLayout(this);
        preview.setOrientation(LinearLayout.VERTICAL);
        preview.setPadding(dp(20), dp(16), dp(20), dp(16));
        preview.setBackground(ExpressiveUi.heroBackground(this, 28));
        int ink = ExpressiveUi.color(this, R.color.expressive_on_primary);
        TextView caption = paragraph(getString(R.string.onboarding_balance_example), 13, ink);
        caption.setAlpha(.85f);
        preview.addView(caption);
        TextView amount = paragraph(CurrencyHelper.amount(this, 2_450_000L), 36, ink);
        amount.setTypeface(Fonts.text(this), Typeface.BOLD);
        preview.addView(amount, margin(0, dp(4), 0, dp(4)));
        TextView unit = paragraph(CurrencyHelper.label(this), 13, ink);
        unit.setAlpha(.85f);
        preview.addView(unit);
        parent.addView(preview, margin(0, dp(14), 0, dp(16)));
    }

    private void addHeading(LinearLayout parent, int label) {
        parent.addView(guideHeading(label, 26), margin(0, 0, 0, dp(8)));
    }

    private TextView guideHeading(int label, int size) {
        TextView heading = ExpressiveUi.heading(this, getString(label), size);
        heading.setIncludeFontPadding(false);
        if (Build.VERSION.SDK_INT >= 28) heading.setAccessibilityHeading(true);
        return heading;
    }

    private void addParagraph(LinearLayout parent, int label, int color) {
        TextView body = paragraph(getString(label), 16, color);
        body.setIncludeFontPadding(false);
        body.setLineSpacing(dp(3), 1.15f);
        parent.addView(body, margin(0, dp(4), 0, dp(4)));
    }

    private void addCenteredParagraph(LinearLayout parent, int label, int ink) {
        TextView body = paragraph(getString(label), 16, ink);
        body.setGravity(Gravity.CENTER);
        body.setLineSpacing(dp(4), 1.2f);
        parent.addView(body, margin(0, 0, 0, dp(12)));
    }

    private void addGuideRow(LinearLayout parent, int icon, String symbol, int title, int... descriptions) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(14), dp(16), dp(14));
        row.setBackground(rounded(color(R.color.ui_panel2), 20));

        FrameLayout tile = new FrameLayout(this);
        tile.setBackground(rounded(color(R.color.expressive_primary_container), 14));
        int ink = color(R.color.expressive_on_primary_container);
        if (icon != 0) {
            ImageView image = new ImageView(this);
            image.setImageResource(icon);
            image.setImageTintList(ColorStateList.valueOf(ink));
            image.setPadding(dp(11), dp(11), dp(11), dp(11));
            tile.addView(image, new FrameLayout.LayoutParams(-1, -1));
        } else {
            TextView glyph = text(symbol, 20, ink);
            glyph.setGravity(Gravity.CENTER);
            tile.addView(glyph, new FrameLayout.LayoutParams(-1, -1));
        }
        tile.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.addView(tile, new LinearLayout.LayoutParams(dp(44), dp(44)));

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.addView(guideHeading(title, 18));
        for (int description : descriptions) {
            TextView body = paragraph(getString(description), 14, muted);
            body.setIncludeFontPadding(false);
            body.setLineSpacing(dp(2), 1.15f);
            box.addView(body, margin(0, dp(3), 0, 0));
        }
        LinearLayout.LayoutParams label = new LinearLayout.LayoutParams(0, -2, 1);
        label.setMarginStart(dp(14));
        row.addView(box, label);
        parent.addView(row, margin(0, 0, 0, dp(10)));
    }

    private void finishGuide() {
        if (firstRun) {
            if (!smsHandled) return;
            BalanceData.setOnboardingSeen(this, true);
            setResult(RESULT_OK, new Intent().putExtra(EXTRA_ASKED_SMS, true));
        }
        finish();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != SMS_REQUEST) return;
        smsPending = false;
        if (isSmsRequestInterrupted(grantResults, hasSmsAccess())) {
            primary.setEnabled(true);
        } else {
            finishSmsStep();
        }
    }

    static boolean isSmsRequestInterrupted(int[] grantResults, boolean hasSmsAccess) {
        // Android returns no results if the permission interaction was interrupted.
        return grantResults.length == 0 && !hasSmsAccess;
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
        if (LockManager.isEnabled(this) && LockManager.isSessionLocked()
                && lockOverlay != null && !lockOverlay.isShowing()) {
            lockOverlay.showLock();
        }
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

    private void navigateBack() {
        if (smsPending) return;
        if (lockOverlay.isShowing()) {
            moveTaskToBack(true);
        } else if (currentIndex() == 0) {
            if (firstRun) moveTaskToBack(true);
            else finish();
        } else {
            commitPage(currentIndex() - 1, true);
        }
    }

    @Override
    @android.annotation.SuppressLint("GestureBackNavigation") // API 33+ uses the dispatcher.
    public void onBackPressed() {
        navigateBack();
    }

    /** While the lock is enabled, keep the intro (and recents/screenshots) as private as the rest of
     *  the app. */
    private void updateSecureFlag() {
        if (LockManager.isEnabled(this)) getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
    }
}

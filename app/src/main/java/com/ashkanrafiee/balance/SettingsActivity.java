package com.ashkanrafiee.balance;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import java.util.function.IntConsumer;

/**
 * The redesign's Settings tab (تنظیمات): نمایش / امنیت / داده‌ها / درباره‌ی بالانس as grouped
 * cards, exactly as the web prototype lays them out. Every control writes to the same stores
 * the old Display/Data/Lock dialogs used (ThemeHelper, ThemeColorHelper, CurrencyHelper,
 * BalanceData, LockManager), so nothing about the app's behaviour changes — the dialogs that
 * still own complex flows (backup password, restore picker, PIN change, fingerprint) are opened
 * from here through MainActivity's {@code EXTRA_OPEN_DIALOG} handoff.
 */
public final class SettingsActivity extends Activity {
    int bg, panel, panel2, panel3, fg, muted, accent, divider, negative;
    private LockOverlay lockOverlay;
    private TextView statAccounts, statTransactions, statCommitments;

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(LocaleHelper.wrap(ThemeHelper.wrap(base)));
    }

    int color(int res) {
        return ThemeColorHelper.color(this, res);
    }

    int dp(float n) {
        return (int) (n * getResources().getDisplayMetrics().density + .5f);
    }

    TextView text(String s, float size, int ink) {
        TextView v = new TextView(this);
        v.setText(s);
        v.setTextSize(size);
        v.setTextColor(ink);
        return v;
    }

    LinearLayout.LayoutParams margin(int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(dp(l), dp(t), dp(r), dp(b));
        return p;
    }

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        ThemeColorHelper.apply(this);
        LargeScreenOrientation.apply(this);
        bg = color(R.color.expressive_surface);
        panel = color(R.color.panel);
        panel2 = color(R.color.ui_panel2);
        panel3 = color(R.color.ui_panel3);
        fg = color(R.color.fg);
        muted = color(R.color.muted);
        accent = color(R.color.expressive_primary);
        divider = color(R.color.divider);
        negative = color(R.color.negative);
        getWindow().setStatusBarColor(bg);
        if (android.os.Build.VERSION.SDK_INT >= 30)
            getWindow().setDecorFitsSystemWindows(false);
        getWindow().setNavigationBarColor(bg);
        getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(bg));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setOnApplyWindowInsetsListener((v, i) -> {
            int top, bottom, left, right;
            if (Build.VERSION.SDK_INT >= 30) {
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
            v.setPadding(left + dp(20), top + dp(14), right + dp(20), bottom + dp(14));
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
        host.addView(lockOverlay, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        lockOverlay.setVisibility(View.GONE);
        updateSecureFlag();

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(body, new ScrollView.LayoutParams(-1, -1));
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        root.addView(BottomNav.create(this, BottomNav.TAB_SETTINGS), margin(0, 12, 0, 0));

        LinearLayout header = ExpressiveUi.column(this);
        TextView title = ExpressiveUi.heading(this, getString(R.string.nav_settings), 28);
        title.setTextColor(fg);
        header.addView(title);
        header.addView(text(getString(R.string.settings_subtitle), 13, muted), margin(0, 2, 0, 0));
        body.addView(header, margin(0, 0, 0, 16));

        buildDisplaySection(body);
        buildSecuritySection(body);
        buildDataSection(body);
        buildPlanningSection(body);
        buildAboutSection(body);
        loadStats();
    }

    // ====================================================================
    // Sections
    // ====================================================================

    /** A prototype Section card: rounded-[30px] panel, icon tile + 19px title, stacked content.
     *  Adds the card to {@code parent} and returns its body column. */
    private int sectionAnimIndex;

    private LinearLayout section(LinearLayout parent, int titleRes, ProtoIcons.Icon iconRes, int topMargin) {
        LinearLayout sec = ExpressiveUi.column(this);
        sec.setBackground(ExpressiveUi.shape(this, panel, 30));
        sec.setPadding(dp(20), dp(20), dp(20), dp(20));
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout tile = new FrameLayout(this);
        tile.setBackground(ExpressiveUi.shape(this,
            color(R.color.expressive_primary_container), 16));
        ImageView icon = new ImageView(this);
        icon.setImageDrawable(ProtoIcons.of(this, iconRes,
            color(R.color.expressive_on_primary_container)));
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        tile.addView(icon, new FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER));
        head.addView(tile, new LinearLayout.LayoutParams(dp(40), dp(40)));
        TextView headTitle = ExpressiveUi.heading(this, getString(titleRes), 19);
        headTitle.setTextColor(fg);
        LinearLayout.LayoutParams headTitleLp = new LinearLayout.LayoutParams(0, -2, 1);
        headTitleLp.setMarginStart(dp(12));
        head.addView(headTitle, headTitleLp);
        sec.addView(head);
        LinearLayout content = ExpressiveUi.column(this);
        sec.addView(content, margin(0, 16, 0, 0));
        parent.addView(sec, margin(0, topMargin, 0, 0));
        ExpressiveUi.animateIn(sec, ExpressiveUi.ANIM_RISE, sectionAnimIndex++);
        return content;
    }

    private void sectionLabel(LinearLayout parent, int labelRes, int topMargin) {
        TextView label = text(getString(labelRes), 13, muted, medium());
        parent.addView(label, margin(0, topMargin, 0, 0));
    }

    private TextView mediumText(String s, float size, int ink) {
        TextView v = text(s, size, ink);
        v.setTypeface(Fonts.medium(this));
        return v;
    }

    private TextView text(String s, float size, int ink, android.graphics.Typeface tf) {
        TextView v = text(s, size, ink);
        v.setTypeface(tf);
        return v;
    }

    private android.graphics.Typeface medium() {
        return Fonts.medium(this);
    }

    /** The prototype's Segmented pill control: quiet panel2 track, accent pill for the choice. */
    private LinearLayout segmented(String[] labels, ProtoIcons.Icon[] icons, int selected, IntConsumer onPick) {
        LinearLayout seg = ExpressiveUi.row(this);
        seg.setPadding(dp(4), dp(4), dp(4), dp(4));
        seg.setBackground(ExpressiveUi.shape(this, panel2, ExpressiveUi.RADIUS_PILL));
        for (int i = 0; i < labels.length; i++) {
            boolean active = i == selected;
            int ink = color(active ? R.color.expressive_on_primary : R.color.fg);
            TextView chip = text(labels[i], 14, ink, medium());
            chip.setGravity(Gravity.CENTER);
            chip.setSingleLine(true);
            chip.setEllipsize(android.text.TextUtils.TruncateAt.END);
            chip.setAutoSizeTextTypeUniformWithConfiguration(10, 14, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
            chip.setMinimumHeight(dp(44));
            chip.setPadding(dp(6), dp(10), dp(6), dp(10));
            if (icons != null && icons[i] != null
                && getResources().getConfiguration().fontScale < 1.3f) {
                // Selected sits on solid primary: detail flips to white (.bg-p rule).
                android.graphics.drawable.Drawable icon = active
                    ? ProtoIcons.onSolid(this, icons[i], ink)
                    : ProtoIcons.of(this, icons[i], ink);
                int iconSize = dp(18);
                icon.setBounds(0, 0, iconSize, iconSize);
                chip.setCompoundDrawablesRelative(icon, null, null, null);
                chip.setCompoundDrawablePadding(dp(5));
            }
            chip.setBackground(ExpressiveUi.ripple(this, ExpressiveUi.shape(this,
                active ? accent : android.graphics.Color.TRANSPARENT,
                ExpressiveUi.RADIUS_PILL)));
            chip.setContentDescription(labels[i]);
            chip.setClickable(true);
            chip.setFocusable(true);
            final int index = i;
            chip.setOnClickListener(v -> onPick.accept(index));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
            if (i > 0) lp.setMarginStart(dp(4));
            seg.addView(chip, lp);
        }
        return seg;
    }

    /** A prototype Row: icon, title/subtitle, optional trailing content, on a panel2 card. */
    private View actionRow(LinearLayout parent, ProtoIcons.Icon iconRes, int titleRes, int textRes,
            boolean danger, Runnable action) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(16), dp(16), dp(16));
        row.setBackground(ExpressiveUi.ripple(this, ExpressiveUi.shape(this, panel2, 16)));
        row.setClickable(true);
        row.setFocusable(true);
        row.setContentDescription(getString(titleRes));
        ImageView icon = new ImageView(this);
        icon.setImageDrawable(ProtoIcons.of(this, iconRes, danger ? negative : fg));
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.addView(icon, new LinearLayout.LayoutParams(dp(22), dp(22)));
        LinearLayout labels = ExpressiveUi.column(this);
        labels.setWeightSum(1);
        TextView title = mediumText(getString(titleRes), 15, danger ? negative : fg);
        labels.addView(title);
        if (textRes != 0) {
            TextView sub = text(getString(textRes), 13, muted);
            sub.setLineSpacing(dp(2), 1.1f);
            labels.addView(sub, margin(0, 2, 0, 0));
        }
        LinearLayout.LayoutParams labelsLp = new LinearLayout.LayoutParams(0, -2, 1);
        labelsLp.setMarginStart(dp(12));
        row.addView(labels, labelsLp);
        row.setOnClickListener(v -> action.run());
        parent.addView(row, margin(0, 12, 0, 0));
        ExpressiveUi.animateIn(row, ExpressiveUi.ANIM_SLIDE_END, Math.min(parent.getChildCount(), 10));
        return row;
    }

    private void buildDisplaySection(LinearLayout body) {
        LinearLayout content = section(body, R.string.footer_display, ProtoIcons.Icon.PALETTE, 0);

        sectionLabel(content, R.string.settings_theme_label, 0);
        String theme = ThemeHelper.theme(this);
        int themeIndex = ThemeHelper.THEME_LIGHT.equals(theme) ? 0
            : ThemeHelper.THEME_DARK.equals(theme) ? 1 : 2;
        content.addView(segmented(
            new String[]{getString(R.string.theme_light), getString(R.string.theme_dark),
                getString(R.string.theme_system)},
            new ProtoIcons.Icon[]{ProtoIcons.Icon.SUN, ProtoIcons.Icon.MOON,
                ProtoIcons.Icon.SYSTEM},
            themeIndex,
            index -> {
                String[] values = {ThemeHelper.THEME_LIGHT, ThemeHelper.THEME_DARK,
                    ThemeHelper.THEME_SYSTEM};
                if (!values[index].equals(ThemeHelper.theme(this))) {
                    ThemeHelper.setTheme(this, values[index]);
                    BalanceWidgetProvider.push(this);
                    recreate();
                }
            }), margin(0, 8, 0, 0));

        sectionLabel(content, R.string.settings_color_label, 20);
        View palette = paletteGrid();
        ExpressiveUi.animateIn(palette, ExpressiveUi.ANIM_FADE_SCALE, 2);
        content.addView(palette, margin(0, 8, 0, 0));

        sectionLabel(content, R.string.settings_currency_label, 20);
        String currency = CurrencyHelper.currency(this);
        int unitIndex = CurrencyHelper.CURRENCY_RIAL.equals(currency) ? 1
            : CurrencyHelper.CURRENCY_TOMAN.equals(currency) ? 0 : -1;
        content.addView(segmented(
            new String[]{getString(R.string.unit_toman), getString(R.string.unit_rial)},
            null, unitIndex,
            index -> {
                String value = index == 1 ? CurrencyHelper.CURRENCY_RIAL
                    : CurrencyHelper.CURRENCY_TOMAN;
                if (!value.equals(CurrencyHelper.currency(this))) {
                    CurrencyHelper.setCurrency(this, value);
                    recreate();
                }
            }), margin(0, 8, 0, 0));

        sectionLabel(content, R.string.settings_season_label, 20);
        content.addView(segmented(
            new String[]{getString(R.string.season_auto), getString(R.string.season_spring),
                getString(R.string.season_summer), getString(R.string.season_autumn),
                getString(R.string.season_winter)},
            null,
            SeasonMode.modeIndex(this),
            index -> {
                String value = SeasonMode.MODES[index];
                if (!value.equals(SeasonMode.mode(this))) {
                    SeasonMode.setMode(this, value);
                }
            }), margin(0, 8, 0, 0));

        // Hide-balances switch row (plain row, switch at the end side).
        LinearLayout hideRow = new LinearLayout(this);
        hideRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout hideLabels = ExpressiveUi.column(this);
        hideLabels.addView(mediumText(getString(R.string.settings_hide_balances_title), 15, fg));
        TextView hideSub = text(getString(R.string.settings_hide_balances_text), 13, muted);
        hideSub.setLineSpacing(dp(2), 1.1f);
        hideLabels.addView(hideSub, margin(0, 2, 0, 0));
        LinearLayout.LayoutParams hideLabelsLp = new LinearLayout.LayoutParams(0, -2, 1);
        hideRow.addView(hideLabels, hideLabelsLp);
        Switch hideSwitch = new Switch(this);
        hideSwitch.setChecked(BalanceData.isHidden(this));
        hideSwitch.setTrackTintList(ColorStateList.valueOf(
            hideSwitch.isChecked() ? accent : panel3));
        hideSwitch.setThumbTintList(ColorStateList.valueOf(
            color(R.color.expressive_on_primary)));
        hideSwitch.setContentDescription(getString(R.string.settings_hide_balances_title));
        hideSwitch.setOnCheckedChangeListener((button, on) -> {
            hideSwitch.setTrackTintList(ColorStateList.valueOf(on ? accent : panel3));
            BalanceData.setHidden(this, on);
        });
        hideRow.addView(hideSwitch);
        content.addView(hideRow, margin(0, 16, 0, 0));

        // Language / calendar / text-size / widget theme still live in the Display dialog.
        actionRow(content, ProtoIcons.Icon.SETTINGS, R.string.footer_display,
            R.string.settings_more_display_text, false, () -> openMainDialog("display"));
    }

    private View paletteGrid() {
        String[] choices = ThemeColorHelper.CHOICES;
        String[] labels = {
            getString(R.string.theme_color_ocean), getString(R.string.theme_color_violet),
            getString(R.string.theme_color_rose), getString(R.string.theme_color_forest),
            getString(R.string.theme_color_sunset), getString(R.string.theme_color_indigo),
            getString(R.string.theme_color_coral), getString(R.string.theme_color_berry)
        };
        String selected = ThemeColorHelper.themeColor(this);
        LinearLayout grid = ExpressiveUi.column(this);
        int columns = getResources().getConfiguration().screenWidthDp < 340 ? 2 : 4;
        for (int rowStart = 0; rowStart < choices.length; rowStart += columns) {
            LinearLayout row = ExpressiveUi.row(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            for (int i = rowStart; i < Math.min(rowStart + columns, choices.length); i++) {
                boolean active = choices[i].equals(selected);
                LinearLayout cell = ExpressiveUi.column(this);
                cell.setGravity(Gravity.CENTER_HORIZONTAL);
                cell.setPadding(dp(6), dp(10), dp(6), dp(10));
                cell.setBackground(ExpressiveUi.ripple(this, ExpressiveUi.shape(this,
                    active ? color(R.color.expressive_primary_container) : panel2, 16)));
                cell.setClickable(true);
                cell.setFocusable(true);
                cell.setContentDescription(labels[i]);
                TextView swatch = new TextView(this);
                swatch.setText(active ? "✓" : "");
                swatch.setTextSize(17);
                swatch.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
                swatch.setTextColor(android.graphics.Color.WHITE);
                swatch.setGravity(Gravity.CENTER);
                swatch.setBackground(ExpressiveUi.shape(this,
                    ThemeColorHelper.swatch(this, choices[i]), 50));
                swatch.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                cell.addView(swatch, new LinearLayout.LayoutParams(dp(36), dp(36)));
                TextView label = text(labels[i], 12, fg, medium());
                label.setSingleLine(true);
                label.setEllipsize(android.text.TextUtils.TruncateAt.END);
                label.setMaxLines(2);
                cell.addView(label, margin(0, 6, 0, 0));
                final String choice = choices[i];
                cell.setOnClickListener(v -> {
                    if (!choice.equals(ThemeColorHelper.themeColor(this))) {
                        ThemeColorHelper.setThemeColor(this, choice);
                        BalanceWidgetProvider.push(this);
                        recreate();
                    }
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
                if (i > rowStart) lp.setMarginStart(dp(8));
                row.addView(cell, lp);
            }
            grid.addView(row, rowStart == 0 ? margin(0, 0, 0, 0) : margin(0, 8, 0, 0));
        }
        return grid;
    }

    private void buildSecuritySection(LinearLayout body) {
        LinearLayout content = section(body, R.string.settings_section_security,
            ProtoIcons.Icon.SHIELD, 16);
        boolean hasPin = LockManager.isEnabled(this);
        actionRow(content, ProtoIcons.Icon.LOCK,
            hasPin ? R.string.settings_lock_change_title : R.string.settings_lock_set_title,
            hasPin ? R.string.settings_lock_on_text : R.string.settings_lock_off_text,
            false, () -> openMainDialog("lock"));
        if (hasPin) {
            actionRow(content, ProtoIcons.Icon.KEY, R.string.settings_lock_now, 0, false,
                () -> openMainDialog("lock_now"));
            actionRow(content, ProtoIcons.Icon.UNLOCK, R.string.lock_settings_disable, 0, true,
                () -> openMainDialog("lock"));
        }
    }

    private void buildPlanningSection(LinearLayout body) {
        LinearLayout content = section(body, R.string.planning_settings_title, ProtoIcons.Icon.SCALE, 16);
        actionRow(content, ProtoIcons.Icon.TAG, R.string.planning_title,
            R.string.planning_settings_text, false,
            () -> startActivity(new Intent(this, PlanningActivity.class)));
    }

    private void buildDataSection(LinearLayout body) {
        LinearLayout content = section(body, R.string.footer_data, ProtoIcons.Icon.BACKUP, 16);

        LinearLayout stats = ExpressiveUi.row(this);
        statAccounts = statTile(stats, R.string.settings_stat_accounts);
        statTransactions = statTile(stats, R.string.settings_stat_transactions);
        statCommitments = statTile(stats, R.string.settings_stat_commitments);
        content.addView(stats);

        actionRow(content, ProtoIcons.Icon.EXPORT, R.string.backup_action_create,
            R.string.data_create_summary, false, () -> openMainDialog("data"));
        actionRow(content, ProtoIcons.Icon.DOWNLOAD, R.string.backup_action_restore,
            R.string.data_restore_summary, false, () -> openMainDialog("data"));

        LinearLayout warning = new LinearLayout(this);
        warning.setGravity(Gravity.CENTER_VERTICAL);
        ImageView warnIcon = new ImageView(this);
        warnIcon.setImageDrawable(ProtoIcons.of(this, ProtoIcons.Icon.ALERT,
            color(R.color.warn)));
        warnIcon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        warning.addView(warnIcon, new LinearLayout.LayoutParams(dp(18), dp(18)));
        TextView warnText = text(getString(R.string.settings_data_warning), 12.5f, muted);
        warnText.setLineSpacing(dp(2), 1.15f);
        LinearLayout.LayoutParams warnLp = new LinearLayout.LayoutParams(0, -2, 1);
        warnLp.setMarginStart(dp(8));
        warning.addView(warnText, warnLp);
        content.addView(warning, margin(0, 12, 0, 0));

        actionRow(content, ProtoIcons.Icon.NOTE, R.string.footer_report, 0, false,
            () -> startActivity(new Intent(this, ScanDiagnosticsActivity.class)));
        actionRow(content, ProtoIcons.Icon.TRASH, R.string.settings_clear_all_data, 0, true,
            () -> openMainDialog("data"));
    }

    private TextView statTile(LinearLayout parent, int labelRes) {
        LinearLayout tile = ExpressiveUi.column(this);
        tile.setGravity(Gravity.CENTER_HORIZONTAL);
        tile.setPadding(dp(8), dp(12), dp(8), dp(12));
        tile.setBackground(ExpressiveUi.shape(this, panel2, 16));
        TextView value = ExpressiveUi.heading(this, "…", 22);
        value.setSingleLine(true);
        value.setAutoSizeTextTypeUniformWithConfiguration(13, 22, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        value.setTextColor(accent);
        value.setGravity(Gravity.CENTER_HORIZONTAL);
        tile.addView(value);
        tile.addView(text(getString(labelRes), 12, muted), margin(0, 2, 0, 0));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
        if (parent.getChildCount() > 0) lp.setMarginStart(dp(8));
        ExpressiveUi.animateIn(tile, ExpressiveUi.ANIM_RISE, parent.getChildCount());
        parent.addView(tile, lp);
        return value;
    }

    private void buildAboutSection(LinearLayout body) {
        LinearLayout content = section(body, R.string.settings_section_about,
            ProtoIcons.Icon.INFO, 16);

        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.mipmap.ic_launcher);
        logo.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        head.addView(logo, new LinearLayout.LayoutParams(dp(64), dp(64)));
        LinearLayout labels = ExpressiveUi.column(this);
        TextView name = ExpressiveUi.heading(this, getString(R.string.app_name), 20);
        name.setTextColor(fg);
        labels.addView(name);
        String version = "";
        try {
            version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception ignored) {
            version = "";
        }
        labels.addView(text(getString(R.string.settings_about_version, version), 13, muted),
            margin(0, 2, 0, 0));
        LinearLayout.LayoutParams labelsLp = new LinearLayout.LayoutParams(0, -2, 1);
        labelsLp.setMarginStart(dp(16));
        head.addView(labels, labelsLp);
        content.addView(head);

        TextView about = text(getString(R.string.about_section_body), 14, muted);
        about.setLineSpacing(dp(3), 1.15f);
        content.addView(about, margin(0, 12, 0, 0));

        ProtoIcons.Icon[] featureIcons = {ProtoIcons.Icon.OFFLINE, ProtoIcons.Icon.SHIELD,
            ProtoIcons.Icon.KEY, ProtoIcons.Icon.SCALE};
        int[][] features = {
            {R.string.about_feature_offline_title, R.string.about_feature_offline_text},
            {R.string.about_feature_privacy_title, R.string.about_feature_privacy_text},
            {R.string.about_feature_lock_title, R.string.about_feature_lock_text},
            {R.string.about_feature_transparency_title, R.string.about_feature_transparency_text},
        };
        for (int i = 0; i < features.length; i++) {
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            FrameLayout tile = new FrameLayout(this);
            tile.setBackground(ExpressiveUi.shape(this, panel2, 12));
            ImageView icon = new ImageView(this);
            icon.setImageDrawable(ProtoIcons.of(this, featureIcons[i], accent));
            icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            tile.addView(icon, new FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER));
            row.addView(tile, new LinearLayout.LayoutParams(dp(36), dp(36)));
            LinearLayout labelsCol = ExpressiveUi.column(this);
            labelsCol.addView(mediumText(getString(features[i][0]), 15, fg));
            TextView desc = text(getString(features[i][1]), 13, muted);
            desc.setLineSpacing(dp(2), 1.1f);
            labelsCol.addView(desc, margin(0, 1, 0, 0));
            LinearLayout.LayoutParams labelsColLp = new LinearLayout.LayoutParams(0, -2, 1);
            labelsColLp.setMarginStart(dp(12));
            row.addView(labelsCol, labelsColLp);
            content.addView(row, margin(0, i == 0 ? 16 : 14, 0, 0));
        }

        actionRow(content, ProtoIcons.Icon.CODE, R.string.settings_source_code, 0, false,
            () -> startActivity(new Intent(Intent.ACTION_VIEW,
                Uri.parse("https://github.com/AshkanRafiee/balance"))));
        actionRow(content, ProtoIcons.Icon.INFO, R.string.footer_about, 0, false,
            () -> startActivity(new Intent(this, AboutActivity.class)));
    }

    // ====================================================================
    // Helpers
    // ====================================================================

    /** Hands a complex flow back to MainActivity, which owns the dialogs and their
     *  activity-result wiring. CLEAR_TOP + SINGLE_TOP brings the existing dashboard forward
     *  (popping this screen above it) and onNewIntent there opens the requested dialog. */
    private void openMainDialog(String action) {
        Intent intent = new Intent(this, MainActivity.class);
        intent.putExtra(MainActivity.EXTRA_OPEN_DIALOG, action);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(intent);
    }

    private void loadStats() {
        new Thread(() -> {
            int accounts = 0;
            int transactions = 0;
            int commitments = 0;
            try {
                accounts = BalanceData.read(this).size();
            } catch (Exception ignored) { }
            try {
                transactions = BalanceData.readTransactions(this).size();
            } catch (Exception ignored) { }
            try {
                commitments = BalanceData.readCommitments(this).size();
            } catch (Exception ignored) { }
            final int a = accounts;
            final int t = transactions;
            final int c = commitments;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (statAccounts != null) statAccounts.setText(digits(a));
                if (statTransactions != null) statTransactions.setText(digits(t));
                if (statCommitments != null) statCommitments.setText(digits(c));
            });
        }).start();
    }

    private String digits(int n) {
        String s = String.valueOf(n);
        if (!LocaleHelper.isPersian(this)) return s;
        StringBuilder out = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            out.append(ch >= '0' && ch <= '9' ? (char) ('۰' + ch - '0') : ch);
        }
        return out.toString();
    }

    private void updateSecureFlag() {
        if (LockManager.isEnabled(this)) getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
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
}

package com.ashkanrafiee.balance;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Outline;
import android.view.Gravity;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * The redesign's floating pill bottom navigation (خانه / تراکنش‌ها / تعهدات / تنظیمات), shared by
 * the four tab destinations. The active tab sits on a primary-container pill; the rest are quiet
 * muted items on the translucent-panel pill. Switching tabs reuses activities already on the
 * back stack (CLEAR_TOP + SINGLE_TOP) and finishes the current one, so the stack stays one tab
 * deep and the system back button never walks through yesterday's tabs.
 */
final class BottomNav {
    static final int TAB_HOME = 0;
    static final int TAB_HISTORY = 1;
    static final int TAB_COMMITMENTS = 2;
    static final int TAB_SETTINGS = 3;

    private BottomNav() { }

    static LinearLayout create(Activity activity, int activeTab) {
        int[] labels = {
            R.string.nav_home, R.string.nav_transactions,
            R.string.nav_commitments, R.string.nav_settings
        };
        ProtoIcons.Icon[] icons = {
            ProtoIcons.Icon.HOME, ProtoIcons.Icon.HISTORY,
            ProtoIcons.Icon.COMMITMENTS, ProtoIcons.Icon.SETTINGS
        };
        LinearLayout bar = ExpressiveUi.row(activity);
        bar.setPadding(ExpressiveUi.dp(activity, 6), ExpressiveUi.dp(activity, 6),
            ExpressiveUi.dp(activity, 6), ExpressiveUi.dp(activity, 6));
        bar.setBackground(ExpressiveUi.outline(activity,
            ExpressiveUi.color(activity, R.color.ui_panel2),
            ExpressiveUi.RADIUS_PILL, ExpressiveUi.color(activity, R.color.divider)));
        bar.setElevation(ExpressiveUi.dp(activity, 6));

        for (int i = 0; i < labels.length; i++) {
            boolean active = i == activeTab;
            String label = activity.getString(labels[i]);
            int ink = ExpressiveUi.color(activity, active
                ? R.color.expressive_on_primary_container : R.color.muted);
            LinearLayout item = ExpressiveUi.column(activity);
            item.setGravity(Gravity.CENTER);
            item.setMinimumHeight(ExpressiveUi.dp(activity, 56));
            item.setPadding(ExpressiveUi.dp(activity, 4), ExpressiveUi.dp(activity, 6),
                ExpressiveUi.dp(activity, 4), ExpressiveUi.dp(activity, 6));
            if (active) {
                item.setBackground(ExpressiveUi.ripple(activity, ExpressiveUi.shape(activity,
                    ExpressiveUi.color(activity, R.color.expressive_primary_container),
                    ExpressiveUi.RADIUS_PILL)));
            }
            ImageView icon = new ImageView(activity);
            // Prototype duotone: violet detail in both states (the active pill is the light
            // primary container, not a solid primary surface); active stroke is 2.1.
            icon.setImageDrawable(ProtoIcons.of(activity, icons[i], ink,
                ProtoIcons.accentColor(activity), active ? 2.1f : 0));
            icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            item.addView(icon, new LinearLayout.LayoutParams(
                ExpressiveUi.dp(activity, 22), ExpressiveUi.dp(activity, 22)));
            TextView text = ExpressiveUi.label(activity, label, 11.5f, ink);
            text.setTypeface(Fonts.medium(activity));
            text.setSingleLine(true);
            text.setEllipsize(android.text.TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(-2, -2);
            textLp.topMargin = ExpressiveUi.dp(activity, 2);
            item.addView(text, textLp);
            item.setContentDescription(label);
            item.setClickable(true);
            item.setFocusable(true);
            final int tab = i;
            item.setOnClickListener(v -> {
                v.animate().scaleX(.96f).scaleY(.96f).setDuration(150)
                    .setInterpolator(new android.view.animation.PathInterpolator(0.25f, 0.1f, 0.25f, 1f))
                    .withEndAction(() -> v.animate().scaleX(1f).scaleY(1f)
                        .setDuration(150) // CSS .press transition runs both ways at .15s ease
                        .setInterpolator(new android.view.animation.PathInterpolator(0.25f, 0.1f, 0.25f, 1f))
                        .start())
                    .start();
                if (tab != activeTab) go(activity, tab);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
            if (i > 0) lp.setMarginStart(ExpressiveUi.dp(activity, 4));
            bar.addView(item, lp);
        }
        bar.post(() -> {
            ExpressiveUi.animateIn(bar, ExpressiveUi.ANIM_RISE, 0);
            for (int i = 0; i < bar.getChildCount(); i++) {
                View item = bar.getChildAt(i);
                if (i == activeTab) {
                    item.setAlpha(0f);
                    item.setScaleX(.8f);
                    item.setScaleY(.8f);
                    item.animate().alpha(1f).scaleX(1f).scaleY(1f)
                        .setDuration(420).setStartDelay(140)
                        .setInterpolator(new android.view.animation.OvershootInterpolator(1.8f))
                        .start();
                } else {
                    ExpressiveUi.animateIn(item, ExpressiveUi.ANIM_RISE, i + 1);
                }
            }
        });
        return bar;
    }

    static void go(Activity from, int tab) {
        Class<?> target;
        if (tab == TAB_HISTORY) target = HistoryActivity.class;
        else if (tab == TAB_COMMITMENTS) target = CommitmentsActivity.class;
        else if (tab == TAB_SETTINGS) target = SettingsActivity.class;
        else target = MainActivity.class;
        Intent intent = new Intent(from, target);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP
            | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        from.startActivity(intent);
        from.finish();
    }
}

package com.ashkanrafiee.balance;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.animation.OvershootInterpolator;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * The redesign's floating pill bottom navigation (خانه / تراکنش‌ها / تعهدات / تنظیمات), shared by
 * the four tab destinations. Switching tabs reuses activities already on the back stack
 * (CLEAR_TOP + SINGLE_TOP) and finishes the current one, so the stack stays one tab deep and
 * the system back button never walks through yesterday's tabs.
 *
 * <p>The active pill is a liquid indicator painted by {@link LiquidNavBar} behind the items:
 * when a tab switch arrives from another tab (threaded through the {@code nav_from_tab}
 * intent extra), the pill stretches out of the previous tab, flows across with a slight
 * overshoot and vertical squash, and settles under the new tab while its icon pops. The bar
 * itself runs no entrance animation of its own — the window enter animation is the single
 * source of entrance motion, so tab switches crossfade instead of flashing.
 */
final class BottomNav {
    static final int TAB_HOME = 0;
    static final int TAB_HISTORY = 1;
    static final int TAB_COMMITMENTS = 2;
    static final int TAB_SETTINGS = 3;

    /** Source tab of a nav-bar switch, consumed by the destination's first BottomNav. */
    private static final String EXTRA_FROM_TAB = "nav_from_tab";

    private static final long LIQUID_DURATION_MS = 420;

    private BottomNav() { }

    /** Horizontal nav bar that paints the flowing active-tab pill behind its items. */
    static final class LiquidNavBar extends LinearLayout {
        private final Paint pillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF pillRect = new RectF();
        private final int padPx;
        private final int gapPx;
        private final float density;
        private final int fromTab;
        private final int toTab;

        private long animStartMs;
        private boolean animating;
        private boolean animStarted;

        private final Runnable ticker = new Runnable() {
            @Override
            public void run() {
                if (!isAttachedToWindow()) {
                    animating = false;
                    return;
                }
                invalidate();
                if (SystemClock.uptimeMillis() - animStartMs < LIQUID_DURATION_MS) {
                    postDelayed(this, 16);
                } else {
                    animating = false;
                }
            }
        };

        LiquidNavBar(Context context, int fromTab, int toTab) {
            super(context);
            setOrientation(HORIZONTAL);
            setWillNotDraw(false);
            this.fromTab = fromTab;
            this.toTab = toTab;
            padPx = ExpressiveUi.dp(context, 6);
            gapPx = ExpressiveUi.dp(context, 4);
            density = getResources().getDisplayMetrics().density;
            pillPaint.setStyle(Paint.Style.FILL);
            pillPaint.setColor(ExpressiveUi.color(context, R.color.expressive_primary_container));
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            if (!animStarted && w > 0) {
                animStarted = true;
                if (fromTab != toTab) {
                    animStartMs = SystemClock.uptimeMillis();
                    animating = true;
                    post(ticker);
                }
            }
        }

        @Override
        protected void onDetachedFromWindow() {
            removeCallbacks(ticker);
            animating = false;
            super.onDetachedFromWindow();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth();
            int h = getHeight();
            if (w == 0 || h == 0) return;
            float innerW = w - 2 * padPx;
            float itemW = (innerW - 3 * gapPx) / 4f;
            boolean rtl = getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
            float leftFrom = leftAt(fromTab, itemW, w, rtl);
            float leftTo = leftAt(toTab, itemW, w, rtl);

            float t = 1f;
            if (animating) {
                t = Math.min(1f, (SystemClock.uptimeMillis() - animStartMs) / (float) LIQUID_DURATION_MS);
            }
            float pos = easeOutBack(t, 1.2f);
            float left = lerp(leftFrom, leftTo, pos);
            float right = lerp(leftFrom + itemW, leftTo + itemW, pos);
            float stretch = (fromTab != toTab)
                    ? (float) Math.sin(t * Math.PI) * itemW * 0.55f : 0f;
            float visualDir = Math.signum(leftTo - leftFrom);
            if (visualDir > 0) {
                right += stretch;
                left += stretch * 0.25f;
            } else if (visualDir < 0) {
                left -= stretch;
                right -= stretch * 0.25f;
            }
            left = Math.max(0f, Math.min(left, w - itemW * 0.5f));
            right = Math.min((float) w, Math.max(right, itemW * 0.5f));

            float midY = h / 2f;
            float halfH = (h - 2 * padPx) / 2f * (1f - 0.10f * (float) Math.sin(t * Math.PI));
            float top = midY - halfH;
            float bottom = midY + halfH;
            pillRect.set(left, top, right, bottom);
            canvas.drawRoundRect(pillRect, halfH, halfH, pillPaint);

            // Gooey droplets trailing / leading the moving pill.
            if (t > 0f && t < 1f && fromTab != toTab) {
                float bulge = (float) Math.sin(t * Math.PI);
                float dir = visualDir == 0f ? 1f : visualDir;
                float trailX = dir > 0 ? left : right;
                float leadX = dir > 0 ? right : left;
                float wobble = (float) Math.sin(t * 18.85f) * 1.5f * density;
                pillPaint.setAlpha(210);
                canvas.drawCircle(trailX - dir * stretch * 0.35f, midY + wobble,
                        4.5f * density * bulge, pillPaint);
                canvas.drawCircle(leadX + dir * stretch * 0.20f, midY - wobble * 0.6f,
                        3f * density * bulge, pillPaint);
                pillPaint.setAlpha(255);
            }
        }

        private float leftAt(int tab, float itemW, int width, boolean rtl) {
            float ltr = padPx + tab * (itemW + gapPx);
            // In RTL the items are laid out from the right edge, so tab slots mirror:
            // computing them LTR-only lit the mirror (previous) item instead of the tapped one.
            return rtl ? (width - padPx - itemW - tab * (itemW + gapPx)) : ltr;
        }

        private float lerp(float a, float b, float t) {
            return a + (b - a) * t;
        }

        private float easeOutBack(float t, float overshoot) {
            float u = t - 1f;
            return (float) (1 + (overshoot + 1) * u * u * u + overshoot * u * u);
        }
    }

    static LinearLayout create(Activity activity, int activeTab) {
        // Consume the source tab of a nav-bar switch (if any) so later re-renders of this
        // screen do not replay the liquid flow.
        int fromTab = activeTab;
        Intent intent = activity.getIntent();
        if (intent != null) {
            int extra = intent.getIntExtra(EXTRA_FROM_TAB, activeTab);
            if (extra >= TAB_HOME && extra <= TAB_SETTINGS) fromTab = extra;
            intent.removeExtra(EXTRA_FROM_TAB);
        }
        boolean liquidFlow = fromTab != activeTab;

        int[] labels = {
            R.string.nav_home, R.string.nav_transactions,
            R.string.nav_commitments, R.string.nav_settings
        };
        ProtoIcons.Icon[] icons = {
            ProtoIcons.Icon.HOME, ProtoIcons.Icon.HISTORY,
            ProtoIcons.Icon.COMMITMENTS, ProtoIcons.Icon.SETTINGS
        };
        LiquidNavBar bar = new LiquidNavBar(activity, fromTab, activeTab);
        bar.setPadding(ExpressiveUi.dp(activity, 6), ExpressiveUi.dp(activity, 6),
            ExpressiveUi.dp(activity, 6), ExpressiveUi.dp(activity, 6));
        bar.setBackground(ExpressiveUi.outline(activity,
            ExpressiveUi.color(activity, R.color.ui_panel2),
            ExpressiveUi.RADIUS_PILL, ExpressiveUi.color(activity, R.color.divider)));
        bar.setElevation(ExpressiveUi.dp(activity, 6));

        ImageView[] iconViews = new ImageView[labels.length];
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
            // The liquid indicator paints the active fill; items keep only their press ripple.
            item.setBackground(ExpressiveUi.ripple(activity,
                ExpressiveUi.shape(activity, 0x00000000, ExpressiveUi.RADIUS_PILL)));
            ImageView icon = new ImageView(activity);
            iconViews[i] = icon;
            // Prototype duotone: violet detail in both states (the active pill is the light
            // primary container, not a solid primary surface); active stroke is 2.1.
            icon.setImageDrawable(ProtoIcons.of(activity, icons[i], ink,
                ProtoIcons.accentColor(activity), active ? 2.1f : 0));
            icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            if (active && liquidFlow) {
                // Start compressed; the pop below releases it as the pill settles.
                icon.setScaleX(0.55f);
                icon.setScaleY(0.55f);
            }
            item.addView(icon, new LinearLayout.LayoutParams(
                ExpressiveUi.dp(activity, 22), ExpressiveUi.dp(activity, 22)));
            TextView text = ExpressiveUi.label(activity, label, 11.5f, ink);
            text.setTypeface(Fonts.medium(activity));
            text.setSingleLine(true);
            text.setEllipsize(android.text.TextUtils.TruncateAt.END);
            text.setAutoSizeTextTypeUniformWithConfiguration(9, 11, 1,
                android.util.TypedValue.COMPLEX_UNIT_SP);
            LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(-2, -2);
            textLp.topMargin = ExpressiveUi.dp(activity, 2);
            item.addView(text, textLp);
            item.setContentDescription(label);
            item.setClickable(true);
            item.setFocusable(true);
            final int tab = i;
            item.setOnClickListener(v -> {
                android.view.ViewPropertyAnimator press = v.animate().scaleX(.96f).scaleY(.96f)
                    .setDuration(150)
                    .setInterpolator(new android.view.animation.PathInterpolator(0.25f, 0.1f, 0.25f, 1f));
                if (tab != activeTab) {
                    // Switching tabs: navigate now. The release animation would run on the
                    // finishing activity, so it is skipped (prototype .press is transient).
                    press.start();
                    go(activity, tab);
                } else {
                    // Re-tapping the active tab: full press-and-release (.press both ways).
                    press.withEndAction(() -> v.animate().scaleX(1f).scaleY(1f)
                        .setDuration(150)
                        .setInterpolator(new android.view.animation.PathInterpolator(0.25f, 0.1f, 0.25f, 1f))
                        .start()).start();
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
            if (i > 0) lp.setMarginStart(ExpressiveUi.dp(activity, 4));
            bar.addView(item, lp);
        }
        if (liquidFlow) {
            ImageView activeIcon = iconViews[activeTab];
            bar.post(() -> {
                activeIcon.setPivotX(activeIcon.getWidth() / 2f);
                activeIcon.setPivotY(activeIcon.getHeight() / 2f);
                activeIcon.animate().scaleX(1f).scaleY(1f)
                    .setStartDelay(60)
                    .setDuration(480)
                    .setInterpolator(new OvershootInterpolator(1.6f))
                    .start();
            });
        }
        // No entrance animation on the bar itself: the window enter animation (theme) is the
        // single entrance source, which removes the stacked fade/rise flash on tab switches.
        return bar;
    }

    private static int tabOf(Activity activity) {
        if (activity instanceof MainActivity) return TAB_HOME;
        if (activity instanceof HistoryActivity) return TAB_HISTORY;
        if (activity instanceof CommitmentsActivity) return TAB_COMMITMENTS;
        return TAB_SETTINGS;
    }

    static void go(Activity from, int tab) {
        Class<?> target;
        if (tab == TAB_HISTORY) target = HistoryActivity.class;
        else if (tab == TAB_COMMITMENTS) target = CommitmentsActivity.class;
        else if (tab == TAB_SETTINGS) target = SettingsActivity.class;
        else target = MainActivity.class;
        Intent intent = new Intent(from, target);
        intent.putExtra(EXTRA_FROM_TAB, tabOf(from));
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP
            | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        from.startActivity(intent);
        from.finish();
    }
}

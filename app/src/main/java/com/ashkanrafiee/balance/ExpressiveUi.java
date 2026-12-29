package com.ashkanrafiee.balance;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Balance's hand-built expressive design system.
 *
 * <p>These are intentionally small View primitives, not a replacement widget framework. They keep
 * shape, typography, touch targets and tonal surfaces consistent while leaving the app dependency
 * free. Screen-specific composition belongs to the owning activity; this class only supplies the
 * visual grammar shared by those compositions.
 */
final class ExpressiveUi {
    static final float RADIUS_PILL = 50f;
    static final float RADIUS_CONTROL = 18f;
    static final float RADIUS_CARD = 28f;
    static final float RADIUS_HERO = 36f;
    static final int MIN_TOUCH_DP = 48;

    private ExpressiveUi() { }

    static int color(Context context, int res) {
        return ThemeColorHelper.color(context, res);
    }

    static int color(View view, int res) { return color(view.getContext(), res); }

    static int dp(Context context, float value) {
        return (int) (value * context.getResources().getDisplayMetrics().density + .5f);
    }

    static int dp(View view, float value) { return dp(view.getContext(), value); }

    static final int ANIM_RISE = 0;
    static final int ANIM_FADE_SCALE = 1;
    static final int ANIM_SLIDE_END = 2;
    static final int ANIM_SETTLE = 3; // hero: slow fade + rise + settle scale

    /** One-shot entrance used across the screens: each surface gets its own motion (cards
     *  rise, heroes settle from a slight scale, rows slide in from the end side), staggered
     *  by index so a screen assembles instead of flashing in all at once. */
    static void animateIn(View view, int kind, int index) {
        if (view == null) return;
        boolean settle = kind == ANIM_SETTLE;
        long delay = settle ? Math.min(index, 8) * 70L + 40L : Math.min(index, 8) * 60L;
        long duration = settle ? 650L : 520L;
        view.setAlpha(0f);
        if (settle) {
            // Soft hero entrance: fade in while rising 16dp and settling from .985.
            view.setScaleX(.985f);
            view.setScaleY(.985f);
            view.setTranslationY(dp(view, 16));
        } else if (kind == ANIM_FADE_SCALE) {
            view.setScaleX(.97f);
            view.setScaleY(.97f);
        } else if (kind == ANIM_SLIDE_END) {
            boolean rtl = view.getContext().getResources().getConfiguration()
                .getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
            view.setTranslationX(dp(view, 14) * (rtl ? -1f : 1f));
        } else {
            view.setTranslationY(dp(view, 12));
        }
        view.animate().alpha(1f).translationX(0f).translationY(0f)
            .scaleX(1f).scaleY(1f)
            .setDuration(duration).setStartDelay(delay)
            .setInterpolator(new android.view.animation.PathInterpolator(
                settle ? 0.22f : 0.2f, settle ? 1f : 0.8f, settle ? 0.36f : 0.2f, 1f))
            .start();
    }

    private static final java.util.Map<View, android.animation.ValueAnimator> EXPANDING =
        new java.util.WeakHashMap<>();

    /** Expands a freshly revealed body with the prototype's sheet motion (360ms, same bezier):
     *  the height grows from 0 while the content fades in. Re-toggling mid-animation cancels
     *  the previous run, whose cancel listener restores the height/alpha before we measure. */
    static void animateExpand(View container) {
        container.post(() -> {
            android.animation.ValueAnimator previous;
            synchronized (EXPANDING) { previous = EXPANDING.get(container); }
            if (previous != null) previous.cancel();
            int target = container.getHeight();
            if (target <= 0) return;
            android.view.ViewGroup.LayoutParams lp = container.getLayoutParams();
            if (lp == null) return;
            final int original = lp.height;
            container.setAlpha(0f);
            lp.height = 1;
            container.requestLayout();
            android.animation.ValueAnimator anim =
                android.animation.ValueAnimator.ofInt(1, target);
            anim.setDuration(360);
            anim.setInterpolator(new android.view.animation.PathInterpolator(0.2f, 0.8f, 0.2f, 1f));
            anim.addUpdateListener(a -> {
                lp.height = (Integer) a.getAnimatedValue();
                container.setAlpha(0.3f + 0.7f * a.getAnimatedFraction());
                container.requestLayout();
            });
            anim.addListener(new android.animation.AnimatorListenerAdapter() {
                private void restore() {
                    lp.height = original;
                    container.setAlpha(1f);
                    container.requestLayout();
                    synchronized (EXPANDING) {
                        if (EXPANDING.get(container) == anim) EXPANDING.remove(container);
                    }
                }
                @Override public void onAnimationEnd(android.animation.Animator a) { restore(); }
                @Override public void onAnimationCancel(android.animation.Animator a) { restore(); }
            });
            synchronized (EXPANDING) { EXPANDING.put(container, anim); }
            anim.start();
        });
    }

    /** Counts a figure up to its value with the prototype easing; heroes use it on first
     *  entrance only, so refreshes never replay it. */
    static void countUp(TextView view, long target,
                        java.util.function.LongFunction<String> formatter, long durationMs) {
        view.post(() -> {
            android.animation.ValueAnimator anim =
                android.animation.ValueAnimator.ofFloat(0f, 1f);
            anim.setDuration(durationMs);
            anim.setInterpolator(new android.view.animation.PathInterpolator(0.22f, 1f, 0.36f, 1f));
            anim.addUpdateListener(a -> {
                float fraction = (Float) a.getAnimatedValue();
                long current = fraction >= 1f ? target : Math.round((double) target * fraction);
                view.setText(formatter.apply(current));
            });
            anim.start();
        });
    }

    private static final java.util.Map<View, Integer> REVEAL_WAITING = new java.util.WeakHashMap<>();

    /** Registers a card to rise in the first time it scrolls into view, so below-the-fold
     *  entrances stay choreographed instead of already played. */
    static void revealOnScroll(View view, int index) {
        synchronized (REVEAL_WAITING) {
            if (REVEAL_WAITING.containsKey(view)) return;
            REVEAL_WAITING.put(view, index);
        }
        view.setAlpha(0f);
        view.setTranslationY(dp(view, 12)); // exact prototype rise distance (no jump at start)
    }

    /** Plays every registered card that is currently at least partly on screen. */
    static void checkRevealed() {
        java.util.List<View> readyViews = new java.util.ArrayList<>();
        java.util.List<Integer> readyIndexes = new java.util.ArrayList<>();
        synchronized (REVEAL_WAITING) {
            java.util.Iterator<java.util.Map.Entry<View, Integer>> it =
                REVEAL_WAITING.entrySet().iterator();
            while (it.hasNext()) {
                java.util.Map.Entry<View, Integer> entry = it.next();
                View v = entry.getKey();
                if (!v.isAttachedToWindow()) { it.remove(); continue; }
                android.graphics.Rect visible = new android.graphics.Rect();
                if (v.getGlobalVisibleRect(visible) && visible.height() > 0) {
                    readyViews.add(v);
                    readyIndexes.add(entry.getValue());
                    it.remove();
                }
            }
        }
        for (int i = 0; i < readyViews.size(); i++)
            animateIn(readyViews.get(i), ANIM_RISE, readyIndexes.get(i));
    }

    static GradientDrawable shape(Context context, int fill, float radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(fill);
        drawable.setCornerRadius(dp(context, radius));
        return drawable;
    }

    static GradientDrawable shape(View view, int fill, float radius) {
        return shape(view.getContext(), fill, radius);
    }

    static GradientDrawable outline(Context context, int fill, float radius, int stroke) {
        GradientDrawable drawable = shape(context, fill, radius);
        drawable.setStroke(dp(context, 1), stroke);
        return drawable;
    }

    static GradientDrawable outline(View view, int fill, float radius, int stroke) {
        return outline(view.getContext(), fill, radius, stroke);
    }

    /** Linear blend of two opaque colors ({@code t} is the weight of {@code to}). */
    static int blend(int from, int to, float t) {
        int r = Math.round(Color.red(from) + (Color.red(to) - Color.red(from)) * t);
        int g = Math.round(Color.green(from) + (Color.green(to) - Color.green(from)) * t);
        int b = Math.round(Color.blue(from) + (Color.blue(to) - Color.blue(from)) * t);
        return Color.rgb(r, g, b);
    }

    /**
     * The redesign hero surface: the palette's primary container with the prototype's two
     * radial glows (primary at the top-right corner, violet at the bottom-left), drawn by
     * {@link GlowDrawables}. Palette-aware because every role goes through
     * {@link ThemeColorHelper}.
     */
    static Drawable heroBackground(Context context) {
        return heroBackground(context, RADIUS_HERO);
    }

    /** The hero surface at a specific corner radius: the prototype rounds the dashboard hero
     *  at 36dp, commitments at 34dp and the history summary at 30dp. */
    static Drawable heroBackground(Context context, float radius) {
        return GlowDrawables.hero(context, radius);
    }

    static Drawable heroBackground(View view) {
        return heroBackground(view.getContext());
    }

    static RippleDrawable ripple(Context context, Drawable content) {
        int pressed = ThemeHelper.isDark(context) ? 0x40FFFFFF : 0x30000000;
        return new RippleDrawable(ColorStateList.valueOf(pressed), content, content);
    }

    static RippleDrawable ripple(View view, Drawable content) {
        return ripple(view.getContext(), content);
    }

    static TextView label(Context context, CharSequence value, float size, int textColor) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(textColor);
        view.setIncludeFontPadding(false);
        view.setTypeface(Fonts.text(context));
        return view;
    }

    static TextView label(View view, CharSequence value, float size, int textColor) {
        return label(view.getContext(), value, size, textColor);
    }

    static TextView heading(Context context, CharSequence value, float size) {
        TextView view = label(context, value, size, color(context, R.color.fg));
        view.setTypeface(Fonts.medium(context));
        return view;
    }

    static TextView heading(View view, CharSequence value, float size) {
        return heading(view.getContext(), value, size);
    }

    static TextView button(Context context, CharSequence value, boolean filled) {
        int primary = color(context, R.color.expressive_primary);
        int onPrimary = color(context, R.color.expressive_on_primary);
        int surface = color(context, R.color.expressive_surface_container_high);
        int fg = color(context, R.color.fg);
        TextView view = label(context, value, 15, filled ? onPrimary : fg);
        view.setGravity(Gravity.CENTER);
        view.setMinHeight(dp(context, MIN_TOUCH_DP));
        view.setPadding(dp(context, 20), dp(context, 11), dp(context, 20), dp(context, 11));
        view.setTypeface(Fonts.medium(context));
        view.setAllCaps(false);
        // The redesign's buttons are full pills (48dp tall), not rounded rectangles.
        view.setBackground(ripple(context, shape(context, filled ? primary : surface,
            RADIUS_PILL)));
        view.setClickable(true);
        view.setFocusable(true);
        return view;
    }

    static TextView button(View view, CharSequence value, boolean filled) {
        return button(view.getContext(), value, filled);
    }

    static ImageButton iconButton(Context context, Drawable icon, String description,
            boolean selected) {
        ImageButton button = new ImageButton(context);
        button.setContentDescription(description);
        button.setMinimumWidth(dp(context, MIN_TOUCH_DP));
        button.setMinimumHeight(dp(context, MIN_TOUCH_DP));
        button.setPadding(dp(context, 12), dp(context, 12), dp(context, 12), dp(context, 12));
        int container = selected
            ? color(context, R.color.expressive_primary_container)
            : color(context, R.color.expressive_surface_container_high);
        int tint = selected
            ? color(context, R.color.expressive_on_primary_container)
            : color(context, R.color.expressive_on_surface_variant);
        if (icon != null) {
            Drawable copy = icon.mutate();
            copy.setTint(tint);
            button.setImageDrawable(copy);
        }
        button.setColorFilter(null);
        button.setBackground(ripple(context, shape(context, container, RADIUS_PILL)));
        button.setClickable(true);
        button.setFocusable(true);
        return button;
    }

    static ImageButton iconButton(View view, Drawable icon, String description,
            boolean selected) {
        return iconButton(view.getContext(), icon, description, selected);
    }

    static LinearLayout column(Context context) {
        LinearLayout view = new LinearLayout(context);
        view.setOrientation(LinearLayout.VERTICAL);
        return view;
    }

    static LinearLayout column(View view) { return column(view.getContext()); }

    static LinearLayout row(Context context) {
        LinearLayout view = new LinearLayout(context);
        view.setOrientation(LinearLayout.HORIZONTAL);
        view.setGravity(Gravity.CENTER_VERTICAL);
        return view;
    }

    static LinearLayout row(View view) { return row(view.getContext()); }

    static LinearLayout card(Context context, int surface, float radius, float padding) {
        LinearLayout view = column(context);
        int p = dp(context, padding);
        view.setPadding(p, p, p, p);
        view.setBackground(shape(context, surface, radius));
        return view;
    }

    static LinearLayout card(View view, int surface, float radius, float padding) {
        return card(view.getContext(), surface, radius, padding);
    }

    static LinearLayout.LayoutParams widthMatch(Context context, float top, float bottom) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(context, top);
        params.bottomMargin = dp(context, bottom);
        return params;
    }

    static LinearLayout.LayoutParams widthMatch(View view, float top, float bottom) {
        return widthMatch(view.getContext(), top, bottom);
    }

    static void setTextDirection(View view, boolean rtl) {
        view.setTextDirection(rtl ? View.TEXT_DIRECTION_RTL : View.TEXT_DIRECTION_LTR);
        view.setLayoutDirection(rtl ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
    }
}

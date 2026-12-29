package com.ashkanrafiee.balance;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.View;

/** Edge indicator for the planning sidebar: a small pulsing tab hanging on
 *  the dashboard's right edge (the sidebar's physical anchor side) with a
 *  chevron pointing in the open direction. Tapping it opens the sidebar.
 *  It sways gently to invite a leftward swipe until the sidebar has been
 *  opened once (persisted in the ui_hints prefs; the sidebar itself
 *  records the first open from its snap path), then settles into a quiet
 *  static tab so the sidebar stays discoverable. The pulse loop stops
 *  when the view is seen, hidden, or detached. */
final class SidebarHintView extends View {
    private static final String PREFS = "ui_hints";
    private static final String KEY_SEEN = "sidebar_hint_seen";

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path chevron = new Path();
    private final RectF pillRect = new RectF();
    private final float density;
    private final int accentColor;
    private Runnable onOpenSidebar;

    private boolean seen;
    private boolean tickerRunning;
    private long lastFrameMs;
    private float elapsed;

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            if (!isAttachedToWindow() || seen) {
                tickerRunning = false;
                return;
            }
            long now = SystemClock.uptimeMillis();
            elapsed += Math.min(0.05f, (now - lastFrameMs) / 1000f);
            lastFrameMs = now;
            invalidate();
            postDelayed(this, 33);
        }
    };

    SidebarHintView(Context context) {
        super(context);
        density = getResources().getDisplayMetrics().density;
        accentColor = ExpressiveUi.color(context, R.color.expressive_primary);
        setClickable(true);
        setFocusable(true);
        setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        setContentDescription(context.getString(R.string.planning_title));
        seen = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getBoolean(KEY_SEEN, false);
        setOnClickListener(v -> {
            markSeen();
            if (onOpenSidebar != null) onOpenSidebar.run();
        });
        setVisibility(View.VISIBLE);
    }

    void setOnOpenSidebar(Runnable runnable) {
        onOpenSidebar = runnable;
    }

    /** Re-reads the seen flag (the sidebar records it from its own open path). */
    void refresh() {
        seen = getContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getBoolean(KEY_SEEN, false);
        if (seen) {
            stopTicker();
            setVisibility(View.VISIBLE);
            invalidate();
        } else {
            setVisibility(View.VISIBLE);
            startTickerIfNeeded();
        }
    }

    private void markSeen() {
        seen = true;
        try {
            getContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                    .putBoolean(KEY_SEEN, true).apply();
        } catch (Exception ignored) { }
        stopTicker();
        setVisibility(View.VISIBLE);
        invalidate();
    }

    private void startTickerIfNeeded() {
        if (!seen && isAttachedToWindow() && !tickerRunning) {
            tickerRunning = true;
            lastFrameMs = SystemClock.uptimeMillis();
            post(ticker);
        }
    }

    private void stopTicker() {
        removeCallbacks(ticker);
        tickerRunning = false;
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        refresh();
    }

    @Override
    protected void onDetachedFromWindow() {
        stopTicker();
        super.onDetachedFromWindow();
    }

    private float dp(float v) { return v * density; }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w == 0 || h == 0) return;
        try {
            float pulse = seen ? 0.5f : 0.5f + 0.5f * (float) Math.sin(elapsed * 2.2f);
            float sway = seen ? 0f : -(float) Math.sin(elapsed * 2.2f) * dp(2.5f); // nudges left, open direction
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(accentColor);
            paint.setAlpha((int) (190 + 65 * pulse));
            float tabW = dp(13);
            pillRect.set(w - tabW + sway, dp(10), w + sway, h - dp(10));
            canvas.drawRoundRect(pillRect, dp(6.5f), dp(6.5f), paint);
            // chevron pointing left (the open gesture direction)
            float cx = w - tabW * 0.5f + sway;
            float cy = h / 2f;
            chevron.reset();
            chevron.moveTo(cx + dp(3f), cy - dp(7f));
            chevron.lineTo(cx - dp(3f), cy);
            chevron.lineTo(cx + dp(3f), cy + dp(7f));
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setStrokeWidth(dp(2f));
            paint.setColor(android.graphics.Color.WHITE);
            paint.setAlpha((int) (215 + 40 * pulse));
            canvas.drawPath(chevron, paint);
            paint.setAlpha(255);
        } catch (Throwable ignored) {
            stopTicker();
        }
    }
}

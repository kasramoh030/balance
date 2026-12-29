package com.ashkanrafiee.balance;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.AttributeSet;
import android.view.View;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Slow, realistic snowfall across the whole dashboard screen (winter only).
 *
 *  <p>Flakes come in three depth tiers: far flakes are small, faint and slow;
 *  near flakes are larger, brighter and faster, with a soft halo. Each flake
 *  sways on its own sine phase plus a gentle shared wind that breathes over
 *  tens of seconds, so the fall never looks mechanical or clipped to a card.
 *  The view is touch-transparent, sits above the dashboard but below the
 *  planning sidebar and lock overlay, stops its frame loop when detached,
 *  and draws nothing when the system animator duration scale is 0 or the
 *  current season is not winter. Settled snow on the hero itself is painted
 *  by {@link SeasonOverlayView}. */
final class ScreenSnowView extends View {
    private static final class Flake {
        int tier; // 0 far, 1 mid, 2 near
        float x, y, r, vy, vx, phase, freq, amp;
        int alpha;
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final List<Flake> flakes = new ArrayList<>();
    private final Random random = new Random(2311);
    private final float density;
    private final boolean effectsEnabled;

    private long lastFrameMs;
    private float elapsed;
    private boolean tickerRunning;
    private boolean activeSeason;

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            if (!isAttachedToWindow()) {
                tickerRunning = false;
                return;
            }
            invalidate();
            postDelayed(this, 33);
        }
    };

    ScreenSnowView(Context context) {
        super(context);
        density = getResources().getDisplayMetrics().density;
        setClickable(false);
        setFocusable(false);
        setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.WHITE);
        float animatorScale = 1f;
        try {
            animatorScale = Settings.Global.getFloat(context.getContentResolver(),
                    Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
        } catch (Exception ignored) { }
        effectsEnabled = animatorScale != 0f;
    }

    ScreenSnowView(Context context, AttributeSet attrs) {
        super(context, attrs);
        density = getResources().getDisplayMetrics().density;
        setClickable(false);
        setFocusable(false);
        setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.WHITE);
        float animatorScale = 1f;
        try {
            animatorScale = Settings.Global.getFloat(context.getContentResolver(),
                    Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
        } catch (Exception ignored) { }
        effectsEnabled = animatorScale != 0f;
    }

    private float dp(float v) { return v * density; }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        activeSeason = SeasonMode.current(getContext()) == SeasonMode.Season.WINTER;
        lastFrameMs = SystemClock.uptimeMillis();
        elapsed = 0f;
        if (activeSeason && effectsEnabled && !tickerRunning) {
            tickerRunning = true;
            post(ticker);
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        removeCallbacks(ticker);
        tickerRunning = false;
        super.onDetachedFromWindow();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (activeSeason && w > 0 && h > 0 && flakes.isEmpty()) initFlakes(w, h);
    }

    private void initFlakes(int w, int h) {
        flakes.clear();
        int count = Math.max(70, Math.min(150, (int) (w / density / 3f)));
        for (int i = 0; i < count; i++) {
            Flake f = new Flake();
            f.tier = i % 3;
            resetFlake(f, w, h, true);
            flakes.add(f);
        }
    }

    private void resetFlake(Flake f, int w, int h, boolean anywhere) {
        f.x = random.nextFloat() * w;
        f.y = anywhere ? random.nextFloat() * h : -dp(8);
        f.phase = random.nextFloat() * (float) (Math.PI * 2);
        switch (f.tier) {
            case 0: // far: tiny, faint, slow
                f.r = dp(0.9f) + random.nextFloat() * dp(0.6f);
                f.vy = dp(16f) + random.nextFloat() * dp(10f);
                f.amp = dp(6f);
                f.alpha = 130 + random.nextInt(40);
                break;
            case 1: // mid
                f.r = dp(1.5f) + random.nextFloat() * dp(0.8f);
                f.vy = dp(30f) + random.nextFloat() * dp(14f);
                f.amp = dp(10f);
                f.alpha = 180 + random.nextInt(35);
                break;
            default: // near: larger, brighter, soft halo, still gentle
                f.r = dp(2.4f) + random.nextFloat() * dp(1.1f);
                f.vy = dp(46f) + random.nextFloat() * dp(22f);
                f.amp = dp(14f);
                f.alpha = 225 + random.nextInt(30);
                break;
        }
        f.vx = (random.nextFloat() - 0.5f) * dp(6f);
        f.freq = 0.6f + random.nextFloat() * 0.9f;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (!effectsEnabled || !activeSeason || w == 0 || h == 0) return;
        if (flakes.isEmpty()) initFlakes(w, h);
        long now = SystemClock.uptimeMillis();
        float dt = Math.min(0.05f, (now - lastFrameMs) / 1000f);
        lastFrameMs = now;
        elapsed += dt;
        // Shared breeze: two slow sines so gusts build and die naturally.
        float wind = ((float) Math.sin(elapsed * 0.23f)
                + 0.6f * (float) Math.sin(elapsed * 0.071f + 1.7f)) * dp(9f);
        for (Flake f : flakes) {
            f.x += (f.vx + wind + Math.sin(elapsed * f.freq + f.phase) * f.amp) * dt;
            f.y += f.vy * dt;
            if (f.y > h + f.r + dp(2)) resetFlake(f, w, h, false);
            if (f.x < -dp(14)) f.x = w + dp(10);
            else if (f.x > w + dp(14)) f.x = -dp(10);
            if (f.tier == 2) {
                paint.setAlpha((int) (f.alpha * 0.16f));
                canvas.drawCircle(f.x, f.y, f.r * 2.2f, paint);
            }
            paint.setAlpha(f.alpha);
            canvas.drawCircle(f.x, f.y, f.r, paint);
        }
        paint.setAlpha(255);
    }
}

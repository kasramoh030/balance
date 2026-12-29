package com.ashkanrafiee.balance;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.View;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Faint Iranian banknote rain inside the dashboard hero's background.
 *
 *  <p>This view is the first child of the hero shell: above the card's own
 *  background drawable (opaque, so the rain must sit on top of it to be
 *  visible at all) and below every content layer (label, amount, status,
 *  sparkline, history button). Notes are procedural stylized banknotes —
 *  border, portrait silhouette, corner numerals, security strip — in three
 *  soft hues, drifting slowly with a flutter flip and a gentle sway.
 *  Spawn is edge-biased and alpha is kept very low (50-95) so the balance
 *  figure always stays readable. Touch-transparent; the 50ms ticker stops
 *  on detach, skips invalidates while the window is not visible, draws
 *  nothing when the animator duration scale is 0, and any drawing failure
 *  stops the ticker instead of crashing the dashboard. */
final class HeroMoneyRainView extends View {
    private static final class BankNote {
        float x, y, vy, phase, swayFreq, flipSpeed, flipPhase, halfW;
        int alpha;
        int scheme;
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint noteTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final android.graphics.Path cardClip = new android.graphics.Path();
    private final List<BankNote> notes = new ArrayList<>();
    private final Random random = new Random(4177);
    private final float density;
    private final boolean effectsEnabled;

    private long lastFrameMs;
    private float elapsed;
    private boolean tickerRunning;

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            if (!isAttachedToWindow()) {
                tickerRunning = false;
                return;
            }
            if (getWindowVisibility() == View.VISIBLE) invalidate();
            postDelayed(this, 50);
        }
    };

    HeroMoneyRainView(Context context) {
        super(context);
        density = getResources().getDisplayMetrics().density;
        setClickable(false);
        setFocusable(false);
        setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        noteTextPaint.setColor(Color.rgb(23, 77, 58));
        noteTextPaint.setFakeBoldText(true);
        noteTextPaint.setTextAlign(Paint.Align.LEFT);
        float animatorScale = 1f;
        try {
            animatorScale = Settings.Global.getFloat(context.getContentResolver(),
                    Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
        } catch (Exception ignored) { }
        effectsEnabled = animatorScale != 0f;
    }

    private float dp(float v) { return v * density; }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        // Never claim the AT_MOST size: the dashboard ScrollView uses fillViewport,
        // so a MATCH_PARENT background layer measured AT_MOST would report the full
        // remaining screen height and stretch the wrap-content hero over it. Report
        // only the minimum when constrained; the layout pass still fills the parent.
        setMeasuredDimension(
                resolveSize(getSuggestedMinimumWidth(), widthMeasureSpec),
                resolveSize(getSuggestedMinimumHeight(), heightMeasureSpec));
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        lastFrameMs = SystemClock.uptimeMillis();
        elapsed = 0f;
        if (effectsEnabled && !tickerRunning) {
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
        if (w > 0 && h > 0 && notes.isEmpty()) initNotes(w, h);
    }

    private void initNotes(int w, int h) {
        notes.clear();
        int count = Math.max(8, Math.min(12, (int) (w / density / 26f)));
        for (int i = 0; i < count; i++) {
            BankNote n = new BankNote();
            resetNote(n, w, h, true);
            notes.add(n);
        }
    }

    private void resetNote(BankNote n, int w, int h, boolean anywhere) {
        n.halfW = dp(12f) + random.nextFloat() * dp(6f);
        float u = random.nextFloat();
        if (u < 0.78f) {
            // Edge-biased: most notes hug the sides so the centre stays clear.
            float edge = (float) Math.pow(random.nextFloat(), 2f) * 0.20f;
            u = random.nextFloat() < 0.5f ? edge : 1f - edge;
        } else {
            u = 0.20f + random.nextFloat() * 0.60f;
        }
        float inset = n.halfW + dp(2f);
        float lo = Math.min(inset, w * 0.5f);
        float hi = Math.max(lo, w - inset);
        n.x = lo + u * (hi - lo); // fully inside the card, never spilling over an edge
        n.y = anywhere ? random.nextFloat() * h : -dp(24);
        n.vy = dp(16f) + random.nextFloat() * dp(12f);
        n.phase = random.nextFloat() * (float) (Math.PI * 2);
        n.swayFreq = 0.7f + random.nextFloat() * 0.7f;
        n.flipSpeed = 0.9f + random.nextFloat() * 1.3f;
        n.flipPhase = random.nextFloat() * (float) (Math.PI * 2);
        n.alpha = 38 + random.nextInt(35); // very faint: 38-72
        n.scheme = random.nextInt(3);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (!effectsEnabled || w == 0 || h == 0) return;
        try {
            if (notes.isEmpty()) initNotes(w, h);
            long now = SystemClock.uptimeMillis();
            float dt = Math.min(0.05f, (now - lastFrameMs) / 1000f);
            lastFrameMs = now;
            elapsed += dt;
            // Keep every note inside the card's 36dp rounded silhouette.
            cardClip.reset();
            cardClip.addRoundRect(0, 0, w, h, dp(36), dp(36), android.graphics.Path.Direction.CW);
            canvas.save();
            canvas.clipPath(cardClip);
            for (BankNote n : notes) {
                n.y += n.vy * dt;
                n.x += (float) Math.sin(elapsed * n.swayFreq + n.phase) * dp(9f) * dt;
                if (n.y > h + dp(26)) resetNote(n, w, h, false);
                float xLo = Math.min(n.halfW + dp(2), w * 0.5f);
                float xHi = Math.max(xLo, w - n.halfW - dp(2));
                if (n.x < xLo) n.x = xLo;
                else if (n.x > xHi) n.x = xHi;
                float flip = Math.abs((float) Math.cos(elapsed * n.flipSpeed + n.flipPhase));
                float sx = 0.25f + 0.75f * flip;
                canvas.save();
                canvas.translate(n.x, n.y);
                canvas.rotate((float) Math.sin(elapsed * n.flipSpeed * 0.7f + n.flipPhase) * 16f);
                canvas.scale(sx, 1f);
                drawBanknote(canvas, n);
                canvas.restore();
            }
            canvas.restore();
            paint.setAlpha(255);
        } catch (Throwable ignored) {
            removeCallbacks(ticker);
            tickerRunning = false;
        }
    }

    private void drawBanknote(Canvas canvas, BankNote n) {
        float hw = n.halfW;
        float hh = hw * 0.5f;
        int base;
        int dark;
        if (n.scheme == 1) {
            base = Color.rgb(169, 198, 232);
            dark = Color.rgb(62, 111, 163);
        } else if (n.scheme == 2) {
            base = Color.rgb(195, 188, 224);
            dark = Color.rgb(106, 95, 163);
        } else {
            base = Color.rgb(159, 216, 192);
            dark = Color.rgb(46, 125, 99);
        }
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(base);
        paint.setAlpha(n.alpha);
        canvas.drawRoundRect(-hw, -hh, hw, hh, dp(2), dp(2), paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(0.8f));
        paint.setColor(dark);
        paint.setAlpha((int) (n.alpha * 0.9f));
        canvas.drawRoundRect(-hw + dp(1.2f), -hh + dp(1.2f), hw - dp(1.2f), hh - dp(1.2f),
                dp(1.5f), dp(1.5f), paint);
        paint.setStrokeWidth(dp(0.6f));
        paint.setAlpha((int) (n.alpha * 0.55f));
        canvas.drawRoundRect(-hw + dp(3), -hh + dp(3), hw - dp(3), hh - dp(3),
                dp(1.2f), dp(1.2f), paint);
        // portrait silhouette in a central oval
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(dark);
        paint.setAlpha((int) (n.alpha * 0.75f));
        canvas.drawOval(-hw * 0.30f, -hh * 0.62f, hw * 0.30f, hh * 0.62f, paint);
        paint.setAlpha((int) (n.alpha * 0.9f));
        canvas.drawCircle(0, -hh * 0.18f, hw * 0.15f, paint);
        canvas.drawOval(-hw * 0.20f, hh * 0.05f, hw * 0.20f, hh * 0.58f, paint);
        // security strip
        paint.setAlpha((int) (n.alpha * 0.8f));
        canvas.drawRect(hw * 0.52f, -hh, hw * 0.60f, hh, paint);
        // corner numerals
        noteTextPaint.setTextSize(dp(4.4f));
        noteTextPaint.setAlpha((int) (n.alpha * 0.95f));
        noteTextPaint.setColor(dark);
        canvas.drawText("10000", -hw + dp(3.6f), hh - dp(2.2f), noteTextPaint);
        canvas.save();
        canvas.rotate(180f);
        canvas.drawText("10000", -hw + dp(3.6f), hh - dp(2.2f), noteTextPaint);
        canvas.restore();
        paint.setAlpha(255);
    }
}

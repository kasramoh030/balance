package com.ashkanrafiee.balance;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.LinearGradient;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.AttributeSet;
import android.view.View;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Seasonal effects drawn over the dashboard hero card (native Canvas; the
 *  app is framework Java with no web runtime, so the effects are painted
 *  directly instead of in a web layer).
 *
 *  <p>Winter: snow falls and accumulates along the hero's top edge and
 *  corners; when the pile is full a snowman walks in from the right, scoops
 *  the snow into a ball, carries it to the left edge and drops it off the
 *  hero. Autumn: leaves fall and pile up, then a wind gust sweeps the pile
 *  away. Spring: petals drift on a breeze that periodically clears the light
 *  dusting. Summer: rising golden sparkles and a pulsing sun glow.
 *
 *  <p>The view is touch-transparent (never consumes events, sits above the
 *  hero only for drawing), caps its particle counts by width, stops its
 *  frame loop when detached, and draws nothing when the system animator
 *  duration scale is 0 (reduced motion). */
final class SeasonOverlayView extends View {
    private static final int SNOW = 0, LEAF = 1, PETAL = 2, SPARK = 3;

    private static final int[] LEAF_COLORS = {
            Color.rgb(230, 126, 34), Color.rgb(211, 84, 0), Color.rgb(241, 196, 15),
            Color.rgb(192, 57, 43), Color.rgb(243, 156, 18), Color.rgb(124, 179, 66)};

    /** Survives dashboard re-renders (the hero subtree is rebuilt on refresh). */
    private static float sharedAccumulation;

    private static final class Particle {
        int kind;
        float x, y, vx, vy, size, rot, vr, phase;
        int color;
        float alpha;
    }

    private enum SnowmanState { HIDDEN, ENTER, SCOOP, CARRY, DROP }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final Path leafPath = new Path();
    private final android.graphics.RectF smileRect = new android.graphics.RectF();
    private final Path cardClip = new Path();
    private final Path capBandPath = new Path();
    private final Path capShadowPath = new Path();
    private LinearGradient capBandGradient;
    private LinearGradient capShadowGradient;
    private int capBucket = -1;
    private int capW;
    private int capH;
    private float topPad; // height of the transparent sky band above the hero card
    private final List<Particle> particles = new ArrayList<>();
    private final List<Particle> gustLeaves = new ArrayList<>();
    private final Random random = new Random(1407);
    private float density;
    private boolean effectsEnabled;

    private SeasonMode.Season season = SeasonMode.Season.WINTER;
    private long lastFrameMs;
    private float elapsed;
    private boolean tickerRunning;

    // snowman state
    private SnowmanState snowmanState = SnowmanState.HIDDEN;
    private float snowmanT;
    private float snowmanX;
    private float snowballR;
    private float scoopStartAccum;
    private float dropBallX;
    private float dropBallY;
    private float dropBallVy;
    private int dropBallAlpha = 255;
    private boolean dropPoofed;

    private static final class Puff {
        float x, y, vx, vy, r, alpha, grav;
    }

    private final java.util.List<Puff> puffs = new java.util.ArrayList<>();
    private final float[] sparkleFractions = new float[16];

    private static final class BankNote {
        float x, y, vy, phase, swayFreq, flipSpeed, flipPhase, halfW;
        int alpha;
        int scheme;
    }

    private final java.util.List<BankNote> bankNotes = new java.util.ArrayList<>();
    private final Paint noteTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    // autumn/spring gust state
    private boolean gusting;
    private float gustT;
    private float gustTimer = 14f;
    private float gustStartAccum;

    // stable pile layout for autumn leaves on the hero
    private final float[] pileFractions = new float[14];
    private final int[] pileColors = new int[14];
    private final float[] pileRots = new float[14];

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            if (!isAttachedToWindow()) {
                tickerRunning = false;
                return;
            }
            invalidate();
            postDelayed(this, snowmanState == SnowmanState.HIDDEN ? 100 : 33);
        }
    };

    SeasonOverlayView(Context context) {
        super(context);
        init(context);
    }

    SeasonOverlayView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    private void init(Context context) {
        density = getResources().getDisplayMetrics().density;
        topPad = dp(64);
        noteTextPaint.setColor(Color.rgb(23, 77, 58));
        noteTextPaint.setFakeBoldText(true);
        noteTextPaint.setTextAlign(Paint.Align.LEFT);
        setClickable(false);
        setFocusable(false);
        setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        // draw above the hero card (hero elevation is 6dp)
        setElevation(ExpressiveUi.dp(context, 10));
        leafPath.moveTo(0, -1);
        leafPath.quadTo(0.78f, -0.25f, 0, 1);
        leafPath.quadTo(-0.78f, -0.25f, 0, -1);
        leafPath.close();
        float animatorScale = 1f;
        try {
            animatorScale = Settings.Global.getFloat(context.getContentResolver(),
                    Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
        } catch (Exception ignored) { }
        effectsEnabled = animatorScale != 0f;
        for (int i = 0; i < pileFractions.length; i++) {
            pileFractions[i] = random.nextFloat();
            pileColors[i] = LEAF_COLORS[random.nextInt(LEAF_COLORS.length)];
            pileRots[i] = random.nextFloat() * 360f;
            sparkleFractions[i % sparkleFractions.length] = random.nextFloat();
        }
    }

    private float dp(float v) { return v * density; }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        season = SeasonMode.current(getContext());
        lastFrameMs = SystemClock.uptimeMillis();
        elapsed = 0f;
        snowmanState = SnowmanState.HIDDEN;
        gusting = false;
        gustTimer = 14f;
        particles.clear();
        gustLeaves.clear();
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
        if (w > 0 && h > 0) initParticles(w, h);
    }

    private void initParticles(int w, int h) {
        particles.clear();
        gustLeaves.clear();
        // Falling particles for every season now live app-wide in
        // SeasonalScreenView; this hero overlay paints only what settles
        // on the hero itself (cap, piles, dusting, glow).
    }

    private int clampCount(float v, int min, int max) {
        return Math.max(min, Math.min(max, (int) v));
    }

    private void resetParticle(Particle p, int w, int h, boolean anywhere) {
        p.x = random.nextFloat() * w;
        p.y = anywhere ? random.nextFloat() * h : -dp(6);
        p.rot = random.nextFloat() * 360f;
        p.vr = (random.nextFloat() - 0.5f) * 160f;
        p.phase = random.nextFloat() * (float) (Math.PI * 2);
        switch (p.kind) {
            case SNOW:
                p.size = dp(1.4f) + random.nextFloat() * dp(2.2f);
                p.vy = dp(28f) + random.nextFloat() * dp(42f);
                p.vx = 0;
                p.color = Color.WHITE;
                p.alpha = 150f + random.nextFloat() * 90f;
                break;
            case LEAF:
                if (p.color == 0) p.color = LEAF_COLORS[random.nextInt(LEAF_COLORS.length)];
                p.size = dp(4.5f) + random.nextFloat() * dp(4f);
                p.vy = dp(24f) + random.nextFloat() * dp(32f);
                p.vx = 0;
                p.alpha = 235f;
                break;
            case PETAL:
                int[] petals = {Color.rgb(248, 187, 208), Color.rgb(244, 143, 177),
                        Color.rgb(252, 228, 236), Color.rgb(255, 255, 255)};
                p.color = petals[random.nextInt(petals.length)];
                p.size = dp(3f) + random.nextFloat() * dp(2.6f);
                p.vy = dp(18f) + random.nextFloat() * dp(22f);
                p.vx = 0;
                p.alpha = 225f;
                break;
            default: // SPARK
                p.color = Color.rgb(255, 213, 79);
                p.size = dp(1f) + random.nextFloat() * dp(1.8f);
                p.vy = -(dp(8f) + random.nextFloat() * dp(16f));
                p.vx = 0;
                p.y = anywhere ? random.nextFloat() * h : h + dp(4);
                p.alpha = 160f + random.nextFloat() * 80f;
                break;
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (!effectsEnabled || w == 0 || h == 0) return;
        try {
            long now = SystemClock.uptimeMillis();
            float dt = Math.min(0.05f, (now - lastFrameMs) / 1000f);
            lastFrameMs = now;
            elapsed += dt;
            drawMoneyRain(canvas, w, h, dt);
            switch (season) {
                case WINTER: drawWinter(canvas, w, h, dt); break;
                case AUTUMN: drawAutumn(canvas, w, h, dt); break;
                case SPRING: drawSpring(canvas, w, h, dt); break;
                default: drawSummer(canvas, w, h, dt); break;
            }
        } catch (Throwable ignored) {
            // Decoration must never crash the dashboard: stop the frame loop.
            removeCallbacks(ticker);
            tickerRunning = false;
        }
    }

    // --- Winter --------------------------------------------------------------

    // --- Hero money rain: procedural stylized Iranian banknotes drifting down
    // the hero background, drawn first (beneath cap and snowman) with edge-biased
    // spawn so the balance figure stays readable. Flutter flip via scaleX cos.

    private void initBankNotes(int w, int h) {
        bankNotes.clear();
        int count = Math.max(10, Math.min(18, (int) (w / density / 26f)));
        for (int i = 0; i < count; i++) {
            BankNote n = new BankNote();
            resetBankNote(n, w, h, true);
            bankNotes.add(n);
        }
    }

    private void resetBankNote(BankNote n, int w, int h, boolean anywhere) {
        float u = random.nextFloat();
        if (u < 0.62f) {
            float edge = (float) Math.pow(random.nextFloat(), 2f) * 0.22f;
            u = random.nextFloat() < 0.5f ? edge : 1f - edge;
        } else {
            u = 0.22f + random.nextFloat() * 0.56f;
        }
        n.x = u * w;
        n.y = anywhere ? random.nextFloat() * h : -dp(24);
        n.vy = dp(26f) + random.nextFloat() * dp(20f);
        n.phase = random.nextFloat() * (float) (Math.PI * 2);
        n.swayFreq = 0.7f + random.nextFloat() * 0.7f;
        n.flipSpeed = 0.9f + random.nextFloat() * 1.3f;
        n.flipPhase = random.nextFloat() * (float) (Math.PI * 2);
        n.halfW = dp(13f) + random.nextFloat() * dp(7f);
        n.alpha = 110 + random.nextInt(56);
        n.scheme = random.nextInt(3);
    }

    private void drawMoneyRain(Canvas canvas, int w, int h, float dt) {
        if (bankNotes.isEmpty()) initBankNotes(w, h);
        for (BankNote n : bankNotes) {
            n.y += n.vy * dt;
            n.x += (float) Math.sin(elapsed * n.swayFreq + n.phase) * dp(9f) * dt;
            if (n.y > h + dp(26)) resetBankNote(n, w, h, false);
            if (n.x < -dp(30)) n.x = -dp(30);
            else if (n.x > w + dp(30)) n.x = w + dp(30);
            float flip = Math.abs((float) Math.cos(elapsed * n.flipSpeed + n.flipPhase));
            float sx = 0.25f + 0.75f * flip;
            canvas.save();
            canvas.translate(n.x, n.y);
            canvas.rotate((float) Math.sin(elapsed * n.flipSpeed * 0.7f + n.flipPhase) * 16f);
            canvas.scale(sx, 1f);
            drawBanknote(canvas, n);
            canvas.restore();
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

    private void drawWinter(Canvas canvas, int w, int h, float dt) {
        // Falling snow is painted full-screen by SeasonalScreenView; this overlay only
        // paints what settles on the hero (a thin cap along its rounded top edge,
        // soft corner drifts, sparkles) and the snowman that clears it.
        if (snowmanState != SnowmanState.SCOOP) {
            sharedAccumulation = Math.min(1f, sharedAccumulation + dt / 40f);
        }
        drawSnowAccumulation(canvas, w, h, sharedAccumulation);
        updateSnowman(canvas, w, h, dt);
        drawPuffs(canvas, dt);
        paint.setAlpha(255);
        paint.setShader(null);
    }

    /** Snow depth on the hero's top edge at x: gentle undulation plus a drape that
     *  spills down both rounded corners as the pile grows. */
    private float capDepthAt(float x, int w, float accum) {
        // Procedural drifted surface (seeded anchor mounds growing at staggered
        // thresholds) with a drape spilling over the card's rounded corners.
        return SnowSurface.depthAt(x, w, accum, density, 12f, 0f, 40f, 10f, 28f);
    }

    private void drawSnowAccumulation(Canvas canvas, int w, int h, float accum) {
        if (accum <= 0.01f) return;
        // Paths/gradients rebuild only when the accumulation bucket or size changes
        // (accumulation creeps; the scoop phase changes it fast but briefly).
        int bucket = Math.round(accum * 160f);
        if (bucket != capBucket || capW != w || capH != h) {
            capBucket = bucket;
            capW = w;
            capH = h;
            capBandGradient = new LinearGradient(0, topPad, 0, topPad + dp(26),
                    Color.WHITE, Color.rgb(231, 240, 247), Shader.TileMode.CLAMP);
            capShadowGradient = new LinearGradient(0, topPad, 0, topPad + dp(20),
                    Color.argb((int) (52 * accum), 86, 122, 150), Color.argb(0, 86, 122, 150),
                    Shader.TileMode.CLAMP);
            float step = dp(6);
            capBandPath.reset();
            capBandPath.moveTo(0, topPad + capDepthAt(0, w, accum));
            for (float x = step; x < w; x += step) {
                capBandPath.lineTo(x, topPad + capDepthAt(x, w, accum));
            }
            capBandPath.lineTo(w, topPad + capDepthAt(w, w, accum));
            capBandPath.lineTo(w, topPad);
            capBandPath.lineTo(0, topPad);
            capBandPath.close();
            capShadowPath.reset();
            capShadowPath.moveTo(0, topPad + capDepthAt(0, w, accum) + dp(1));
            for (float x = step; x < w; x += step) {
                capShadowPath.lineTo(x, topPad + capDepthAt(x, w, accum) + dp(1));
            }
            capShadowPath.lineTo(w, topPad + capDepthAt(w, w, accum) + dp(1));
            capShadowPath.lineTo(w, topPad + capDepthAt(w, w, accum) + dp(9));
            capShadowPath.lineTo(0, topPad + capDepthAt(0, w, accum) + dp(9));
            capShadowPath.close();
        }
        // Clip settled snow to the hero card's rounded outline (RADIUS_HERO = 36dp,
        // offset by the sky band above the card) so the cap follows the circular
        // corners instead of assuming a square card.
        cardClip.reset();
        cardClip.addRoundRect(0, topPad, w, h, dp(36), dp(36), Path.Direction.CW);
        canvas.save();
        canvas.clipPath(cardClip);
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(capBandGradient);
        canvas.drawPath(capBandPath, paint);
        paint.setShader(capShadowGradient);
        canvas.drawPath(capShadowPath, paint);
        paint.setShader(null);
        if (accum > 0.25f) {
            paint.setColor(Color.WHITE);
            for (int i = 0; i < sparkleFractions.length; i++) {
                float sx = sparkleFractions[i] * w;
                float sy = topPad + capDepthAt(sx, w, accum) * 0.45f;
                float tw = 0.25f + 0.75f * Math.abs((float) Math.sin(elapsed * 1.7f + i * 1.93f));
                paint.setAlpha((int) (120 * tw * accum));
                canvas.drawCircle(sx, sy, dp(2.1f), paint);
                paint.setAlpha((int) (215 * tw * accum));
                canvas.drawCircle(sx, sy, dp(1f), paint);
            }
            paint.setAlpha(255);
        }
        if (accum > 0.3f) {
            paint.setColor(Color.WHITE);
            paint.setAlpha((int) (110 * accum));
            float drift = dp(3f) + accum * dp(13f);
            canvas.drawCircle(dp(1), h + dp(2), drift, paint);
            canvas.drawCircle(w - dp(1), h + dp(2), drift * 0.8f, paint);
            paint.setAlpha(255);
        }
        canvas.restore();
        paint.setAlpha(255);
    }

    private float waveAt(float x, float accum) {
        return (float) (Math.sin(x * dp(0.045f) + 1.3) * dp(2.2f) * accum
                + Math.sin(x * dp(0.013f)) * dp(2) * accum);
    }

    private void spawnPuff(float x, float y, float vx, float vy, float r, float alpha, float grav) {
        if (puffs.size() >= 60) return;
        Puff puff = new Puff();
        puff.x = x; puff.y = y; puff.vx = vx; puff.vy = vy;
        puff.r = r; puff.alpha = alpha; puff.grav = grav;
        puffs.add(puff);
    }

    private void drawPuffs(Canvas canvas, float dt) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.WHITE);
        paint.setShader(null);
        for (int i = puffs.size() - 1; i >= 0; i--) {
            Puff puff = puffs.get(i);
            puff.vy += puff.grav * dt;
            puff.x += puff.vx * dt;
            puff.y += puff.vy * dt;
            puff.r += dp(9f) * dt;
            puff.alpha -= dt * 170f;
            if (puff.alpha <= 0) {
                puffs.remove(i);
                continue;
            }
            paint.setAlpha(Math.max(0, Math.min(255, (int) puff.alpha)));
            canvas.drawCircle(puff.x, puff.y, puff.r, paint);
        }
        paint.setAlpha(255);
    }

    private void updateSnowman(Canvas canvas, int w, int h, float dt) {
        switch (snowmanState) {
            case HIDDEN:
                if (sharedAccumulation >= 0.9f) {
                    snowmanState = SnowmanState.ENTER;
                    snowmanT = 0;
                }
                return;
            case ENTER: {
                snowmanT += dt;
                float k = easeOutCubic(Math.min(1f, snowmanT / 1.6f));
                snowmanX = lerp(w + dp(70), w * 0.60f, k);
                drawSnowman(canvas, snowmanX,
                        topPad + capDepthAt(snowmanX, w, sharedAccumulation) + dp(1.5f),
                        0, snowmanT * 11, true, 0f, 0);
                if (snowmanT >= 1.6f) {
                    snowmanState = SnowmanState.SCOOP;
                    snowmanT = 0;
                    scoopStartAccum = sharedAccumulation;
                }
                break;
            }
            case SCOOP: {
                snowmanT += dt;
                float p = Math.min(1f, snowmanT / 2.2f);
                sharedAccumulation = scoopStartAccum * (1 - p * p);
                drawSnowAccumulation(canvas, w, h, sharedAccumulation);
                snowballR = dp(3) + dp(11) * p;
                float lean = -13f * (float) Math.sin(p * Math.PI);
                if (random.nextFloat() < 0.45f) {
                    float sprayX = snowmanX - dp(24);
                    spawnPuff(sprayX, topPad + capDepthAt(sprayX, w, sharedAccumulation) + dp(2),
                            -dp(25f) - random.nextFloat() * dp(45f),
                            -dp(6f) - random.nextFloat() * dp(30f),
                            dp(1.1f) + random.nextFloat() * dp(1.2f), 230f, dp(240f));
                }
                drawSnowman(canvas, snowmanX,
                        topPad + capDepthAt(snowmanX, w, sharedAccumulation) + dp(1.5f),
                        snowballR, snowmanT * 10, false, lean, 1);
                if (p >= 1f) {
                    snowmanState = SnowmanState.CARRY;
                    snowmanT = 0;
                }
                break;
            }
            case CARRY: {
                snowmanT += dt;
                float p = easeInOut(Math.min(1f, snowmanT / 2.4f));
                snowmanX = lerp(w * 0.60f, dp(30), p);
                drawSnowman(canvas, snowmanX,
                        topPad + capDepthAt(snowmanX, w, sharedAccumulation) + dp(1.5f),
                        snowballR, snowmanT * 11, true, 0f, 2);
                if (snowmanT >= 2.4f) {
                    snowmanState = SnowmanState.DROP;
                    snowmanT = 0;
                    dropBallX = snowmanX - snowballR - dp(10);
                    dropBallY = topPad + capDepthAt(snowmanX, w, sharedAccumulation) + dp(1)
                            - snowballR - dp(16);
                    dropBallVy = 0;
                    dropBallAlpha = 255;
                    dropPoofed = false;
                }
                break;
            }
            case DROP: {
                snowmanT += dt;
                dropBallVy += dp(520) * dt;
                dropBallY += dropBallVy * dt;
                if (!dropPoofed && dropBallY > h - dp(10)) {
                    dropPoofed = true;
                    for (int i = 0; i < 7; i++) {
                        float a = (i / 6f - 0.5f) * 2.2f;
                        spawnPuff(dropBallX + (random.nextFloat() - 0.5f) * dp(10), h - dp(5),
                                (float) Math.sin(a) * dp(34f),
                                -Math.abs((float) Math.cos(a)) * dp(26f) - dp(8f),
                                dp(2) + random.nextFloat() * dp(2.4f), 225f, dp(200f));
                    }
                }
                if (dropBallY > h - dp(16)) {
                    dropBallAlpha = (int) (255 * Math.max(0f,
                            1f - (dropBallY - (h - dp(16))) / dp(46)));
                }
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(Color.WHITE);
                paint.setShader(null);
                paint.setAlpha(Math.max(0, dropBallAlpha));
                if (dropBallY < h + dp(20)) canvas.drawCircle(dropBallX, dropBallY, snowballR, paint);
                paint.setAlpha(255);
                snowmanX -= dp(26f) * dt;
                drawSnowman(canvas, snowmanX,
                        topPad + capDepthAt(snowmanX, w, sharedAccumulation) + dp(1.5f),
                        0, snowmanT * 11, true, 3f, 0);
                if (snowmanT > 1.1f || dropBallY > h + dp(40)) {
                    snowmanState = SnowmanState.HIDDEN;
                    snowballR = 0;
                }
                break;
            }
        }
    }

    private void drawSnowball(Canvas canvas, float cx, float cy, float r) {
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new RadialGradient(cx - r * 0.38f, cy - r * 0.38f, r * 1.5f,
                new int[]{Color.WHITE, Color.rgb(223, 236, 245), Color.rgb(183, 205, 222)},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, r, paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1));
        paint.setColor(Color.argb(70, 150, 180, 200));
        canvas.drawCircle(cx, cy, r, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    private void twigArm(Canvas canvas, float sx, float sy, float hx, float hy) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(dp(2.1f));
        paint.setColor(Color.rgb(107, 74, 43));
        canvas.drawLine(sx, sy, hx, hy, paint);
        float ang = (float) Math.atan2(hy - sy, hx - sx);
        float len = dp(4.5f);
        canvas.drawLine(hx, hy, hx + (float) Math.cos(ang - 0.65f) * len,
                hy + (float) Math.sin(ang - 0.65f) * len, paint);
        canvas.drawLine(hx, hy, hx + (float) Math.cos(ang + 0.65f) * len,
                hy + (float) Math.sin(ang + 0.65f) * len, paint);
    }

    /** Realistic snowman in local coords (origin at the base centre, travel toward -x).
     *  armMode: 0 walk swing, 1 scoop with shovel, 2 carry the snowball. */
    private void drawSnowman(Canvas canvas, float x, float baseline, float ballR,
            float armPhase, boolean walking, float leanDeg, int armMode) {
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(null);
        paint.setColor(Color.BLACK);
        paint.setAlpha(42);
        canvas.drawOval(x - dp(19), baseline - dp(1.5f), x + dp(19), baseline + dp(3.5f), paint);
        paint.setAlpha(255);
        canvas.save();
        canvas.translate(x, baseline);
        float rock = walking ? (float) Math.sin(armPhase) * 2.2f : 0f;
        canvas.rotate(leanDeg + rock);
        float bob = walking ? Math.abs((float) Math.sin(armPhase)) * dp(1.4f) : 0f;
        canvas.translate(0, -bob);

        drawSnowball(canvas, 0, -dp(15), dp(16));
        drawSnowball(canvas, -dp(1), -dp(32), dp(11.5f));
        drawSnowball(canvas, -dp(2), -dp(46), dp(8.5f));

        // scarf: neck band + fluttering fringed tail
        Shader scarfShader = new LinearGradient(0, -dp(41), 0, -dp(25),
                Color.rgb(43, 196, 168), Color.rgb(12, 150, 128), Shader.TileMode.CLAMP);
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(scarfShader);
        canvas.drawRoundRect(-dp(10.5f), -dp(40.5f), dp(7), -dp(35.5f), dp(2.5f), dp(2.5f), paint);
        float flutter = (float) Math.sin(elapsed * 5 + armPhase) * dp(1.6f);
        float tailX = dp(3) + flutter * 0.4f;
        canvas.drawRoundRect(tailX, -dp(37), tailX + dp(7.5f), -dp(25), dp(2.5f), dp(2.5f), paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(dp(1.4f));
        paint.setColor(Color.rgb(12, 150, 128));
        for (int i = 0; i < 3; i++) {
            float fx = tailX + dp(1.5f) + i * dp(2.2f);
            canvas.drawLine(fx, -dp(25), fx + flutter * 0.3f, -dp(21.5f), paint);
        }

        // face: coal eyes, carrot nose toward travel, smile, blush
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.rgb(38, 50, 56));
        canvas.drawCircle(-dp(6), -dp(48.5f), dp(1.25f), paint);
        canvas.drawCircle(-dp(1), -dp(49.5f), dp(1.25f), paint);
        paint.setColor(Color.rgb(230, 126, 34));
        path.reset();
        path.moveTo(-dp(9.5f), -dp(46));
        path.lineTo(-dp(19), -dp(44));
        path.lineTo(-dp(9.5f), -dp(42));
        path.close();
        canvas.drawPath(path, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1.1f));
        paint.setColor(Color.rgb(38, 50, 56));
        smileRect.set(-dp(9), -dp(47), -dp(2), -dp(40));
        path.reset();
        path.arcTo(smileRect, 25f, 55f, false);
        canvas.drawPath(path, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.rgb(248, 160, 160));
        paint.setAlpha(120);
        canvas.drawCircle(-dp(7.5f), -dp(44), dp(1.7f), paint);
        paint.setAlpha(255);

        // coal buttons down the middle sphere
        paint.setColor(Color.rgb(38, 50, 56));
        canvas.drawCircle(-dp(5), -dp(33), dp(1.4f), paint);
        canvas.drawCircle(-dp(6), -dp(27.5f), dp(1.4f), paint);

        // trailing twig arm (right side), swings while walking
        float backHandY = walking ? -dp(41) + (float) Math.sin(armPhase) * dp(4f) : -dp(39);
        twigArm(canvas, dp(9), -dp(34), dp(20), backHandY);

        // front twig arm (left side) by mode
        if (armMode == 1) {
            float hx = -dp(19), hy = -dp(9);
            twigArm(canvas, -dp(10), -dp(33), hx, hy);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeWidth(dp(2.2f));
            paint.setColor(Color.rgb(120, 110, 96));
            canvas.drawLine(hx, hy, -dp(25), -dp(2), paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.rgb(138, 155, 168));
            canvas.drawRoundRect(-dp(29), -dp(3), -dp(20), dp(3), dp(2), dp(2), paint);
        } else if (armMode == 2) {
            float hx = -dp(17), hy = -dp(30);
            twigArm(canvas, -dp(10), -dp(33), hx, hy);
            if (ballR > 0.5f) {
                drawSnowball(canvas, hx - ballR * 0.45f, hy - ballR * 0.55f, ballR);
            }
        } else {
            float frontHandY = walking ? -dp(38) - (float) Math.sin(armPhase) * dp(4f) : -dp(36);
            twigArm(canvas, -dp(10), -dp(33), -dp(19), frontHandY);
        }
        paint.setAlpha(255);
        paint.setShader(null);
        canvas.restore();
    }

    // --- Autumn --------------------------------------------------------------

    private void drawAutumn(Canvas canvas, int w, int h, float dt) {
        if (!gusting) {
            gustTimer -= dt;
            sharedAccumulation = Math.min(1f, sharedAccumulation + dt / 35f);
            if (sharedAccumulation >= 0.95f || gustTimer <= 0) {
                gusting = true;
                gustT = 0;
                gustStartAccum = sharedAccumulation;
                int n = Math.round(sharedAccumulation * pileFractions.length);
                gustLeaves.clear();
                for (int i = 0; i < n; i++) {
                    Particle p = new Particle();
                    p.kind = LEAF;
                    p.color = pileColors[i];
                    p.size = dp(5) + (i % 3) * dp(1.5f);
                    p.x = pileFractions[i] * w;
                    p.y = dp(6) + (i % 3) * dp(3);
                    p.vx = dp(170) + (i % 5) * dp(35);
                    p.vy = -(dp(35) + (i % 4) * dp(22));
                    p.rot = pileRots[i];
                    p.vr = (i % 2 == 0 ? 1 : -1) * (120 + i * 7);
                    p.alpha = 240;
                    gustLeaves.add(p);
                }
                sharedAccumulation = 0;
            }
        }
        float wind = 0;
        if (gusting) {
            gustT += dt;
            float gp = Math.min(1f, gustT / 2.5f);
            wind = dp(230) * (1 - gp) + dp(30);
            if (gustT >= 2.5f) {
                gusting = false;
                gustTimer = 16f + random.nextFloat() * 14f;
            }
        }
        for (Particle p : particles) {
            p.x += (p.vx + wind + Math.sin(elapsed * 2.2f + p.phase) * dp(16f)) * dt;
            p.y += p.vy * dt;
            p.rot += p.vr * dt;
            if (p.y > h + dp(8) || p.x > w + dp(14)) {
                resetParticle(p, w, h, false);
                p.x = -dp(8);
            }
            drawLeaf(canvas, p);
        }
        paint.setStyle(Paint.Style.FILL);
        // piled leaves along the top edge (and a few at the bottom corners)
        int pileN = gusting ? 0 : Math.round(sharedAccumulation * pileFractions.length);
        for (int i = 0; i < pileN; i++) {
            float x = pileFractions[i] * w;
            float y = dp(5) + (i % 3) * dp(3.5f);
            paint.setColor(pileColors[i]);
            paint.setAlpha(245);
            drawLeafShape(canvas, x, i >= pileFractions.length - 3 ? h - dp(6) : y,
                    pileRots[i], dp(5.5f) + (i % 3) * dp(1.6f));
        }
        paint.setAlpha(255);
        // gust leaves flying away
        for (int i = gustLeaves.size() - 1; i >= 0; i--) {
            Particle p = gustLeaves.get(i);
            p.x += p.vx * dt;
            p.y += p.vy * dt;
            p.vy -= dp(30) * dt;
            p.rot += p.vr * dt;
            p.alpha -= dt * 110;
            if (p.alpha <= 0 || p.x > w + dp(30) || p.y < -dp(30)) {
                gustLeaves.remove(i);
                continue;
            }
            paint.setAlpha((int) Math.max(0, Math.min(245, p.alpha)));
            drawLeaf(canvas, p);
        }
        paint.setAlpha(255);
        if (gusting) drawWindStreaks(canvas, w, h);
    }

    private void drawWindStreaks(Canvas canvas, int w, int h) {
        float gp = Math.min(1f, gustT / 2.5f);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1.8f));
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setColor(Color.WHITE);
        paint.setAlpha((int) ((1 - gp) * 150));
        for (int i = 0; i < 9; i++) {
            float y = h * (0.10f + 0.09f * i) + (float) Math.sin(elapsed * 5 + i * 1.7) * dp(3);
            float x = ((elapsed * dp(430) + i * dp(97)) % (w + dp(180))) - dp(90);
            float len = dp(48) + (i % 3) * dp(22);
            canvas.drawLine(x, y, x + len, y + (float) (Math.sin(elapsed * 3 + i) * dp(3)), paint);
        }
        paint.setStyle(Paint.Style.FILL);
        paint.setAlpha(255);
    }

    private void drawLeaf(Canvas canvas, Particle p) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(p.color);
        drawLeafShape(canvas, p.x, p.y, p.rot, p.size);
    }

    private void drawLeafShape(Canvas canvas, float x, float y, float rotDeg, float size) {
        canvas.save();
        canvas.translate(x, y);
        canvas.rotate(rotDeg);
        canvas.scale(size, size);
        canvas.drawPath(leafPath, paint);
        canvas.restore();
    }

    // --- Spring --------------------------------------------------------------

    private void drawSpring(Canvas canvas, int w, int h, float dt) {
        gustTimer -= dt;
        if (!gusting) {
            sharedAccumulation = Math.min(0.45f, sharedAccumulation + dt / 26f);
            if (sharedAccumulation >= 0.45f || gustTimer <= 0) {
                gusting = true;
                gustT = 0;
            }
        }
        float breeze = dp(12) * (float) Math.sin(elapsed * 0.4f);
        if (gusting) {
            gustT += dt;
            float gp = Math.min(1f, gustT / 1.6f);
            breeze += dp(150) * (1 - gp);
            sharedAccumulation = 0.45f * (1 - gp) + 0.04f;
            if (gustT >= 1.6f) {
                gusting = false;
                gustTimer = 16f + random.nextFloat() * 10f;
                sharedAccumulation = 0.04f;
            }
        }
        for (Particle p : particles) {
            p.x += (p.vx + breeze + Math.sin(elapsed * 2 + p.phase) * dp(18f)) * dt;
            p.y += p.vy * dt;
            p.rot += p.vr * dt;
            if (p.y > h + dp(6) || p.x > w + dp(10) || p.x < -dp(10)) resetParticle(p, w, h, false);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(p.color);
            paint.setAlpha((int) p.alpha);
            if (p.kind == LEAF) {
                drawLeafShape(canvas, p.x, p.y, p.rot, p.size);
            } else {
                canvas.save();
                canvas.translate(p.x, p.y);
                canvas.rotate(p.rot);
                canvas.scale(p.size, p.size * 0.55f);
                canvas.drawCircle(0, 0, 1, paint);
                canvas.restore();
            }
        }
        paint.setAlpha(255);
        if (sharedAccumulation > 0.03f) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.rgb(252, 228, 236));
            paint.setAlpha((int) (sharedAccumulation * 220));
            float depth = dp(1.5f) + sharedAccumulation * dp(7);
            path.reset();
            path.moveTo(0, 0);
            path.lineTo(0, depth);
            path.lineTo(w, depth + waveAt(w, sharedAccumulation) * 0.4f);
            path.lineTo(w, 0);
            path.close();
            canvas.drawPath(path, paint);
            paint.setAlpha(255);
        }
    }

    // --- Summer --------------------------------------------------------------

    private void drawSummer(Canvas canvas, int w, int h, float dt) {
        // pulsing sun glow in the top-right corner
        float pulse = 0.5f + 0.5f * (float) Math.sin(elapsed * 0.8f);
        int glowAlpha = (int) (70 + 60 * pulse);
        RadialGradient glow = new RadialGradient(w - dp(24), dp(6), dp(120),
                Color.argb(glowAlpha, 255, 213, 79), Color.argb(0, 255, 213, 79),
                Shader.TileMode.CLAMP);
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(glow);
        canvas.drawRect(0, 0, w, h, paint);
        paint.setShader(null);
        for (Particle p : particles) {
            p.y += p.vy * dt;
            p.x += (p.vx + Math.sin(elapsed * 1.3f + p.phase) * dp(7f)) * dt;
            if (p.y < -dp(6) || p.x < -dp(8) || p.x > w + dp(8)) resetParticle(p, w, h, false);
            float twinkle = 0.35f + 0.65f * Math.abs((float) Math.sin(elapsed * 2 + p.phase));
            paint.setColor(p.color);
            paint.setAlpha((int) (p.alpha * twinkle));
            canvas.drawCircle(p.x, p.y, p.size, paint);
        }
        paint.setAlpha(255);
    }

    private float lerp(float a, float b, float t) { return a + (b - a) * t; }

    private float easeOutCubic(float t) {
        float u = 1 - t;
        return 1 - u * u * u;
    }

    private float easeInOut(float t) {
        return t < 0.5f ? 2 * t * t : 1 - ((-2 * t + 2) * (-2 * t + 2)) / 2;
    }
}

package com.ashkanrafiee.balance;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.AttributeSet;
import android.view.View;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** App-wide seasonal atmosphere: falling weather plus settled accumulation,
 *  painted over every screen (the dashboard hero keeps its own cap and
 *  snowman in {@link SeasonOverlayView}; this layer covers all pages,
 *  including the planning sidebar and the lock screen).
 *
 *  <p>Winter: slow three-tier snow (far flakes tiny/faint/slow, near flakes
 *  brighter with a soft halo) that settles into a snowline along the top of
 *  the screen with corner piles and bottom drifts. Autumn: tumbling leaves
 *  that litter the bottom edge, then melt away in a cycle. Spring: drifting
 *  petals over a light bottom dusting that a breeze periodically clears.
 *  Summer: rising golden sparkles. The season comes from
 *  {@link SeasonMode} (automatic by Jalali month, or the Settings override),
 *  re-read when each activity attaches. Accumulation statics survive
 *  activity switches so snow keeps building as the user moves between pages.
 *  Touch-transparent; loop stops on detach; nothing draws when the system
 *  animator duration scale is 0. */
final class SeasonalScreenView extends View {
    private static final int SNOW = 0, LEAF = 1, PETAL = 2, SPARK = 3;

    /** When this process first showed seasonal effects (class load = first attach, moments
     *  after the app is entered). The session envelope is anchored here: effects run at full
     *  strength for the first {@link #SEASON_FULL_MS}, then ease out over
     *  {@link #SEASON_FADE_MS} and stop, so a long session never keeps paying full-screen
     *  redraws for decoration. A process restart starts a fresh window. */
    private static final long SESSION_START_MS = SystemClock.uptimeMillis();
    static final long SEASON_FULL_MS = 20_000L;
    static final long SEASON_FADE_MS = 30_000L;

    /** 1 during the opening window, smoothstepping to 0 across the fade, 0 afterwards.
     *  Shared by the hero overlay ({@link SeasonOverlayView}) so every seasonal layer
     *  lessens and stops together. */
    static float sessionIntensity() {
        long elapsedMs = SystemClock.uptimeMillis() - SESSION_START_MS;
        if (elapsedMs < SEASON_FULL_MS) return 1f;
        if (elapsedMs >= SEASON_FULL_MS + SEASON_FADE_MS) return 0f;
        float p = (elapsedMs - SEASON_FULL_MS) / (float) SEASON_FADE_MS;
        return 1f - p * p * (3f - 2f * p);
    }

    private static final int[] LEAF_COLORS = {
            Color.rgb(230, 126, 34), Color.rgb(211, 84, 0), Color.rgb(241, 196, 15),
            Color.rgb(192, 57, 43), Color.rgb(243, 156, 18), Color.rgb(124, 179, 66)};

    // Cross-page accumulation memory (only the active season advances).
    private static float winterAccum;
    private static float winterHoldT;
    private static boolean winterMelting;
    private static float autumnAccum;
    private static float autumnHoldT;
    private static boolean autumnMelting;
    private static float springAccum;
    private static float springTimer = 18f;
    private static float springClearT;
    private static boolean springClearing;

    private static final class Particle {
        int kind;
        int tier;
        float x, y, vx, vy, r, rot, vr, phase, freq, amp;
        int color;
        int alpha;
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final Path leafPath = new Path();
    private final Path snowBandPath = new Path();
    private final Path snowShadowPath = new Path();
    private LinearGradient snowBandGradient;
    private LinearGradient snowShadowGradient;
    private int snowBucket = -1;
    private int snowW;
    private int snowH;
    private final List<Particle> particles = new ArrayList<>();
    private final Random random = new Random(2311);
    private final float density;
    private boolean effectsEnabled; // set in initCommon (called from both constructors)

    private SeasonMode.Season season = SeasonMode.Season.WINTER;
    private long lastFrameMs;
    private float elapsed;
    private float drawIntensity = 1f;
    private long lastSeasonCheckMs;
    private boolean tickerRunning;

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            if (!isAttachedToWindow()) {
                tickerRunning = false;
                return;
            }
            // Settings can change the season while this view stays attached (the host
            // activity is not recreated); re-read at most once a second and switch live.
            long nowMs = SystemClock.uptimeMillis();
            if (nowMs - lastSeasonCheckMs >= 1000L) {
                lastSeasonCheckMs = nowMs;
                SeasonMode.Season ready = SeasonMode.current(getContext());
                if (ready != season) applySeason(ready);
            }
            float intensity = sessionIntensity();
            if (intensity <= 0f) {
                // The session's seasonal window is over: clear the last frame and stop the
                // loop, so host screens are never redrawn for decoration again.
                invalidate();
                tickerRunning = false;
                return;
            }
            if (getWindowVisibility() == View.VISIBLE) {
                if (Math.abs(getAlpha() - intensity) > 0.001f) setAlpha(intensity);
                invalidate();
            }
            postDelayed(this, 50);
        }
    };

    SeasonalScreenView(Context context) {
        super(context);
        density = getResources().getDisplayMetrics().density;
        initCommon(context);
    }

    SeasonalScreenView(Context context, AttributeSet attrs) {
        super(context, attrs);
        density = getResources().getDisplayMetrics().density;
        initCommon(context);
    }

    private void initCommon(Context context) {
        setClickable(false);
        setFocusable(false);
        setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.WHITE);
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
    }

    private float dp(float v) { return v * density; }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        season = SeasonMode.current(getContext());
        lastSeasonCheckMs = SystemClock.uptimeMillis();
        lastFrameMs = SystemClock.uptimeMillis();
        elapsed = 0f;
        particles.clear();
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

    /** Switches to a newly selected season in place; particles rebuild for the new
     *  season on the next frame (onDraw re-initializes an empty list). */
    private void applySeason(SeasonMode.Season next) {
        season = next;
        particles.clear();
        snowBucket = -1;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w > 0 && h > 0 && particles.isEmpty()) initParticles(w, h);
    }

    private int clampCount(float v, int min, int max) {
        return Math.max(min, Math.min(max, (int) v));
    }

    private void initParticles(int w, int h) {
        particles.clear();
        float wDp = w / density;
        int count;
        int kind;
        switch (season) {
            case WINTER:
                count = clampCount(wDp / 3f, 70, 150); kind = SNOW; break;
            case AUTUMN:
                count = clampCount(wDp / 12f, 22, 40); kind = LEAF; break;
            case SPRING:
                count = clampCount(wDp / 10f, 26, 48); kind = PETAL; break;
            default:
                count = clampCount(wDp / 9f, 26, 50); kind = SPARK; break;
        }
        for (int i = 0; i < count; i++) {
            Particle p = new Particle();
            p.kind = kind;
            p.tier = i % 3;
            resetParticle(p, w, h, true);
            particles.add(p);
        }
        if (season == SeasonMode.Season.SPRING) {
            for (int i = 0; i < 5; i++) {
                Particle p = new Particle();
                p.kind = LEAF;
                p.color = Color.rgb(124, 179, 66);
                resetParticle(p, w, h, true);
                particles.add(p);
            }
        }
    }

    private void resetParticle(Particle p, int w, int h, boolean anywhere) {
        p.x = random.nextFloat() * w;
        p.y = anywhere ? random.nextFloat() * h : -dp(8);
        p.rot = random.nextFloat() * 360f;
        p.vr = (random.nextFloat() - 0.5f) * 160f;
        p.phase = random.nextFloat() * (float) (Math.PI * 2);
        p.freq = 0.6f + random.nextFloat() * 0.9f;
        switch (p.kind) {
            case SNOW:
                p.color = Color.WHITE;
                if (p.tier == 0) {
                    p.r = dp(0.9f) + random.nextFloat() * dp(0.6f);
                    p.vy = dp(16f) + random.nextFloat() * dp(10f);
                    p.amp = dp(6f);
                    p.alpha = 130 + random.nextInt(40);
                } else if (p.tier == 1) {
                    p.r = dp(1.5f) + random.nextFloat() * dp(0.8f);
                    p.vy = dp(30f) + random.nextFloat() * dp(14f);
                    p.amp = dp(10f);
                    p.alpha = 180 + random.nextInt(35);
                } else {
                    p.r = dp(2.4f) + random.nextFloat() * dp(1.1f);
                    p.vy = dp(46f) + random.nextFloat() * dp(22f);
                    p.amp = dp(14f);
                    p.alpha = 225 + random.nextInt(30);
                }
                p.vx = (random.nextFloat() - 0.5f) * dp(6f);
                break;
            case LEAF:
                if (p.color == 0) p.color = LEAF_COLORS[random.nextInt(LEAF_COLORS.length)];
                p.r = dp(4.5f) + random.nextFloat() * dp(4f);
                p.vy = dp(24f) + random.nextFloat() * dp(28f);
                p.vx = 0;
                p.amp = dp(16f);
                p.freq = 1.8f + random.nextFloat() * 0.8f;
                p.alpha = 240;
                break;
            case PETAL:
                int[] petals = {Color.rgb(248, 187, 208), Color.rgb(244, 143, 177),
                        Color.rgb(252, 228, 236), Color.rgb(255, 255, 255)};
                p.color = petals[random.nextInt(petals.length)];
                p.r = dp(3f) + random.nextFloat() * dp(2.6f);
                p.vy = dp(16f) + random.nextFloat() * dp(20f);
                p.vx = 0;
                p.amp = dp(18f);
                p.freq = 1.6f + random.nextFloat() * 0.8f;
                p.alpha = 225;
                break;
            default: // SPARK
                p.color = Color.rgb(255, 213, 79);
                p.r = dp(1f) + random.nextFloat() * dp(1.8f);
                p.vy = -(dp(10f) + random.nextFloat() * dp(14f));
                p.vx = 0;
                p.amp = dp(7f);
                p.freq = 1.2f + random.nextFloat() * 0.8f;
                p.alpha = 170 + random.nextInt(70);
                p.y = anywhere ? random.nextFloat() * h : h + dp(6);
                break;
        }
    }

    private float hashFrac(int i) {
        float v = i * 0.618033989f;
        return v - (float) Math.floor(v);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (!effectsEnabled || w == 0 || h == 0) return;
        try {
            if (particles.isEmpty()) initParticles(w, h);
            long now = SystemClock.uptimeMillis();
            float dt = Math.min(0.05f, (now - lastFrameMs) / 1000f);
            lastFrameMs = now;
            elapsed += dt;
            drawIntensity = sessionIntensity();
            if (drawIntensity <= 0f) return;
            if (Math.abs(getAlpha() - drawIntensity) > 0.001f) setAlpha(drawIntensity);
            float wind = ((float) Math.sin(elapsed * 0.23f)
                    + 0.6f * (float) Math.sin(elapsed * 0.071f + 1.7f)) * dp(9f);
            switch (season) {
                case WINTER: drawWinter(canvas, w, h, dt, wind); break;
                case AUTUMN: drawAutumn(canvas, w, h, dt, wind); break;
                case SPRING: drawSpring(canvas, w, h, dt, wind); break;
                default: drawSummer(canvas, w, h, dt); break;
            }
            paint.setAlpha(255);
            paint.setShader(null);
        } catch (Throwable ignored) {
            // Decoration must never crash the host screen: stop drawing seasonals.
            removeCallbacks(ticker);
            tickerRunning = false;
        }
    }

    // --- Winter: tiered snow + snowline settling along the screen top ---

    private void drawWinter(Canvas canvas, int w, int h, float dt, float wind) {
        if (winterMelting) {
            winterAccum = Math.max(0f, winterAccum - dt / 4f);
            if (winterAccum <= 0f) winterMelting = false;
        } else if (winterAccum >= 1f) {
            if (winterHoldT <= 0f) winterHoldT = 18f;
            winterHoldT -= dt;
            if (winterHoldT <= 0f) winterMelting = true;
        } else {
            winterAccum = Math.min(1f, winterAccum + dt / 45f);
        }
        for (int pi = 0; pi < particles.size(); pi++) {
            // As the session fades, fewer flakes are drawn (and fewer updated): the same
            // snowfall thins out instead of merely turning transparent.
            if (drawIntensity < 1f && hashFrac(pi) >= drawIntensity) continue;
            Particle p = particles.get(pi);
            p.x += (p.vx + wind + Math.sin(elapsed * p.freq + p.phase) * p.amp) * dt;
            p.y += p.vy * dt;
            if (p.y > h + p.r + dp(2)) resetParticle(p, w, h, false);
            if (p.x < -dp(14)) p.x = w + dp(10);
            else if (p.x > w + dp(14)) p.x = -dp(10);
            paint.setColor(Color.WHITE);
            if (p.tier == 2) {
                paint.setAlpha((int) (p.alpha * 0.16f));
                canvas.drawCircle(p.x, p.y, p.r * 2.2f, paint);
            }
            paint.setAlpha(p.alpha);
            canvas.drawCircle(p.x, p.y, p.r, paint);
        }
        paint.setAlpha(255);
        drawSnowline(canvas, w, h, winterAccum);
    }

    private float snowlineDepth(float x, int w, float accum) {
        // Same procedural drifted surface as the hero cap, with corner piles.
        return SnowSurface.depthAt(x, w, accum, density, 11f, 20f, 110f, 0f, 28f);
    }

    private void drawSnowline(Canvas canvas, int w, int h, float accum) {
        if (accum > 0.02f) {
            // Paths/gradients are rebuilt only when the accumulation bucket or size
            // changes - accumulation creeps, so this avoids per-frame allocations.
            int bucket = Math.round(accum * 160f);
            if (bucket != snowBucket || snowW != w || snowH != h) {
                snowBucket = bucket;
                snowW = w;
                snowH = h;
                snowBandGradient = new LinearGradient(0, 0, 0, dp(34),
                        Color.WHITE, Color.rgb(233, 243, 249), Shader.TileMode.CLAMP);
                snowShadowGradient = new LinearGradient(0, 0, 0, dp(26),
                        Color.argb((int) (40 * accum), 86, 122, 150), Color.argb(0, 86, 122, 150),
                        Shader.TileMode.CLAMP);
                float step = dp(8);
                snowBandPath.reset();
                snowBandPath.moveTo(0, snowlineDepth(0, w, accum));
                for (float x = step; x < w; x += step) {
                    snowBandPath.lineTo(x, snowlineDepth(x, w, accum));
                }
                snowBandPath.lineTo(w, snowlineDepth(w, w, accum));
                snowBandPath.lineTo(w, 0);
                snowBandPath.lineTo(0, 0);
                snowBandPath.close();
                snowShadowPath.reset();
                snowShadowPath.moveTo(0, snowlineDepth(0, w, accum) + dp(1));
                for (float x = step; x < w; x += step) {
                    snowShadowPath.lineTo(x, snowlineDepth(x, w, accum) + dp(1));
                }
                snowShadowPath.lineTo(w, snowlineDepth(w, w, accum) + dp(1));
                snowShadowPath.lineTo(w, snowlineDepth(w, w, accum) + dp(10));
                snowShadowPath.lineTo(0, snowlineDepth(0, w, accum) + dp(10));
                snowShadowPath.close();
            }
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(snowBandGradient);
            canvas.drawPath(snowBandPath, paint);
            paint.setShader(snowShadowGradient);
            canvas.drawPath(snowShadowPath, paint);
            paint.setShader(null);
            if (accum > 0.3f) {
                paint.setColor(Color.WHITE);
                for (int i = 0; i < 12; i++) {
                    float sx = hashFrac(i * 3 + 1) * w;
                    float sy = snowlineDepth(sx, w, accum) * 0.45f;
                    float tw = 0.25f + 0.75f * Math.abs((float) Math.sin(elapsed * 1.7f + i * 1.93f));
                    paint.setAlpha((int) (110 * tw * accum));
                    canvas.drawCircle(sx, sy, dp(2f), paint);
                    paint.setAlpha((int) (200 * tw * accum));
                    canvas.drawCircle(sx, sy, dp(0.9f), paint);
                }
                paint.setAlpha(255);
            }
        }
        if (accum > 0.35f) {
            paint.setColor(Color.WHITE);
            paint.setAlpha((int) (95 * accum));
            float drift = dp(3f) + accum * dp(15f);
            canvas.drawCircle(dp(1), h + dp(2), drift, paint);
            canvas.drawCircle(w - dp(1), h + dp(2), drift * 0.8f, paint);
            paint.setAlpha(255);
        }
    }

    // --- Autumn: falling leaves + litter settling along the bottom ---

    private void drawAutumn(Canvas canvas, int w, int h, float dt, float wind) {
        if (autumnMelting) {
            autumnAccum = Math.max(0f, autumnAccum - dt / 2.5f);
            if (autumnAccum <= 0f) autumnMelting = false;
        } else if (autumnAccum >= 1f) {
            if (autumnHoldT <= 0f) autumnHoldT = 12f;
            autumnHoldT -= dt;
            if (autumnHoldT <= 0f) autumnMelting = true;
        } else {
            autumnAccum = Math.min(1f, autumnAccum + dt / 38f);
        }
        for (int pi = 0; pi < particles.size(); pi++) {
            if (drawIntensity < 1f && hashFrac(pi) >= drawIntensity) continue;
            Particle p = particles.get(pi);
            p.x += (wind * 1.4f + Math.sin(elapsed * p.freq + p.phase) * p.amp) * dt;
            p.y += p.vy * dt;
            p.rot += p.vr * dt;
            if (p.y > h + dp(8) || p.x > w + dp(14)) {
                resetParticle(p, w, h, false);
                p.x = -dp(8);
            }
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(p.color);
            paint.setAlpha(p.alpha);
            drawLeaf(canvas, p.x, p.y, p.rot, p.r);
        }
        paint.setAlpha(255);
        int litterN = Math.round(autumnAccum * 36);
        for (int i = 0; i < litterN; i++) {
            float x = hashFrac(i * 7 + 2) * w;
            float y = h - dp(3) - (i % 3) * dp(4);
            paint.setColor(LEAF_COLORS[i % LEAF_COLORS.length]);
            paint.setAlpha(235);
            drawLeaf(canvas, x, y, hashFrac(i * 13 + 5) * 360f, dp(5.5f) + (i % 3) * dp(1.5f));
        }
        paint.setAlpha(255);
    }

    // --- Spring: drifting petals + bottom dusting cleared by breezes ---

    private void drawSpring(Canvas canvas, int w, int h, float dt, float wind) {
        if (!springClearing) {
            springAccum = Math.min(0.5f, springAccum + dt / 30f);
            springTimer -= dt;
            if (springAccum >= 0.5f || springTimer <= 0f) {
                springClearing = true;
                springClearT = 0f;
            }
        } else {
            springClearT += dt;
            float p = Math.min(1f, springClearT / 1.6f);
            springAccum = 0.5f * (1 - p) + 0.04f;
            if (p >= 1f) {
                springClearing = false;
                springTimer = 16f + random.nextFloat() * 10f;
                springAccum = 0.04f;
            }
        }
        for (int pi = 0; pi < particles.size(); pi++) {
            if (drawIntensity < 1f && hashFrac(pi) >= drawIntensity) continue;
            Particle p = particles.get(pi);
            p.x += (wind + Math.sin(elapsed * p.freq + p.phase) * p.amp) * dt;
            p.y += p.vy * dt;
            p.rot += p.vr * dt;
            if (p.y > h + dp(6) || p.x > w + dp(12) || p.x < -dp(12)) {
                resetParticle(p, w, h, false);
            }
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(p.color);
            paint.setAlpha(p.alpha);
            if (p.kind == LEAF) {
                drawLeaf(canvas, p.x, p.y, p.rot, p.r);
            } else {
                canvas.save();
                canvas.translate(p.x, p.y);
                canvas.rotate(p.rot);
                canvas.scale(p.r, p.r * 0.55f);
                canvas.drawCircle(0, 0, 1, paint);
                canvas.restore();
            }
        }
        paint.setAlpha(255);
        if (springAccum > 0.03f) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.rgb(252, 228, 236));
            paint.setAlpha((int) (springAccum * 220));
            float depth = dp(1.5f) + springAccum * dp(7);
            path.reset();
            path.moveTo(0, h);
            path.lineTo(0, h - depth);
            path.lineTo(w, h - depth - dp(2) * springAccum);
            path.lineTo(w, h);
            path.close();
            canvas.drawPath(path, paint);
            paint.setAlpha(255);
        }
    }

    // --- Summer: rising golden sparkles ---

    private void drawSummer(Canvas canvas, int w, int h, float dt) {
        for (int pi = 0; pi < particles.size(); pi++) {
            if (drawIntensity < 1f && hashFrac(pi) >= drawIntensity) continue;
            Particle p = particles.get(pi);
            p.y += p.vy * dt;
            p.x += (p.vx + Math.sin(elapsed * p.freq + p.phase) * p.amp) * dt;
            if (p.y < -dp(6) || p.x < -dp(10) || p.x > w + dp(10)) resetParticle(p, w, h, false);
            float twinkle = 0.35f + 0.65f * Math.abs((float) Math.sin(elapsed * 2 + p.phase));
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(p.color);
            paint.setAlpha((int) (p.alpha * twinkle));
            canvas.drawCircle(p.x, p.y, p.r, paint);
        }
        paint.setAlpha(255);
    }

    private void drawLeaf(Canvas canvas, float x, float y, float rotDeg, float size) {
        canvas.save();
        canvas.translate(x, y);
        canvas.rotate(rotDeg);
        canvas.scale(size, size);
        canvas.drawPath(leafPath, paint);
        canvas.restore();
    }
}

package com.ashkanrafiee.balance;

import java.util.Random;

/** Procedural snow-surface heightfield shared by the hero cap and the
 *  app-wide screen snowline.
 *
 *  <p>Real settled snow is never a uniform slab: it arrives in drifts.
 *  This generator models that with seeded anchor mounds — gaussian bumps
 *  scattered across the width, each with its own height, width and the
 *  accumulation threshold at which it starts growing (smoothstep-eased).
 *  Early snow therefore appears as disconnected patches on the tallest
 *  drifts; as accumulation rises the mounds grow, merge, and only then
 *  does a continuous surface with fine three-octave grain form. Corner
 *  piles (screen snowline) and corner drapes (hero card, following its
 *  rounded corners) are layered on top. Deterministic seed: the same
 *  landscape every launch, like a fixed diorama. */
final class SnowSurface {
    private static final float[] FRAC;
    private static final float[] THRESH;
    private static final float[] WIDTH;
    private static final float[] HEIGHT;

    static {
        int n = 26;
        FRAC = new float[n];
        THRESH = new float[n];
        WIDTH = new float[n];
        HEIGHT = new float[n];
        Random random = new Random(20261229);
        for (int i = 0; i < n; i++) {
            FRAC[i] = Math.min(1f, Math.max(0f,
                    (i + random.nextFloat() * 0.7f) / (n - 1)));
            THRESH[i] = random.nextFloat() * 0.55f;
            WIDTH[i] = 0.05f + random.nextFloat() * 0.11f;
            HEIGHT[i] = 0.45f + random.nextFloat() * 0.7f;
        }
    }

    private SnowSurface() { }

    /**
     * Snow depth in pixels at horizontal position x.
     *
     * @param x        pixel position in [0, w]
     * @param w        surface width in pixels
     * @param accum    0..1 accumulation amount
     * @param unit     pixels per dp (density)
     * @param maxDp    peak depth in dp at full accumulation
     * @param cornerPileDp  extra gaussian pile height at both edges (screen snowline)
     * @param cornerPileWidthDp  pile falloff width in dp
     * @param drapeMaxDp  depth added at the very corners, draping down the sides (hero)
     * @param drapeRadiusDp  horizontal distance over which the drape falls off
     */
    static float depthAt(float x, int w, float accum, float unit,
            float maxDp, float cornerPileDp, float cornerPileWidthDp,
            float drapeMaxDp, float drapeRadiusDp) {
        if (w <= 0 || accum <= 0f) return 0f;
        float cx = Math.max(0f, Math.min((float) w, x));
        float u = cx / w;
        float h = 0.14f;
        for (int i = 0; i < FRAC.length; i++) {
            float span = 1f - THRESH[i];
            float g = span <= 0f ? 1f : (accum - THRESH[i]) / span;
            if (g <= 0f) continue;
            if (g > 1f) g = 1f;
            float eased = g * g * (3f - 2f * g);
            float d = (u - FRAC[i]) / WIDTH[i];
            h += HEIGHT[i] * eased * (float) Math.exp(-d * d);
        }
        float fine = (float) (Math.sin(u * 140f + 1.7f) * 0.5
                + Math.sin(u * 57f + 0.6f) * 0.35
                + Math.sin(u * 23f + 3.1f) * 0.25);
        float depthDp = maxDp * Math.max(0.03f,
                (0.10f + h * 0.42f) * (0.3f + 0.7f * accum) + fine * 0.012f * accum);

        if (cornerPileDp > 0f) {
            float widthFrac = (cornerPileWidthDp * unit) / w;
            if (widthFrac > 0f) {
                float edge = Math.min(u, 1f - u);
                float pile = (edge / widthFrac);
                float easedAccum = accum * accum * (3f - 2f * accum);
                depthDp += cornerPileDp * easedAccum * (float) Math.exp(-pile * pile);
            }
        }
        if (drapeMaxDp > 0f) {
            float radiusPx = drapeRadiusDp * unit;
            float edgePx = Math.min(cx, w - cx);
            if (edgePx < radiusPx) {
                float k = 1f - edgePx / radiusPx;
                depthDp += drapeMaxDp * accum * k * k;
            }
        }
        return Math.max(unit * 1.2f, depthDp * unit);
    }
}

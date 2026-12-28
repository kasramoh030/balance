package com.ashkanrafiee.balance;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/**
 * The prototype's two radial-glow surfaces, drawn with canvas shaders instead of the earlier
 * linear-gradient approximation:
 * <ul>
 *   <li>{@link HeroGlowDrawable} — the .hero-card: primary-container base with a primary glow at
 *       the physical top-right corner and a violet glow at the bottom-left.</li>
 *   <li>{@link AuraDrawable} — the .aura page backdrop: the app background with the same two
 *       glows at 14%/12% strength anchored to the screen corners.</li>
 * </ul>
 * All colors resolve through {@link ThemeColorHelper}, so every palette and mode matches the
 * prototype's CSS variables.
 */
final class GlowDrawables {
    private GlowDrawables() { }

    static HeroGlowDrawable hero(Context context, float radiusDp) {
        return new HeroGlowDrawable(context, radiusDp);
    }

    static AuraDrawable aura(Context context) {
        return new AuraDrawable(context);
    }

    private static int withAlpha(int color, float fraction) {
        return Color.argb(Math.round(255 * Math.max(0f, Math.min(1f, fraction))),
            Color.red(color), Color.green(color), Color.blue(color));
    }

    static final class HeroGlowDrawable extends Drawable {
        private final int container;
        private final int primary;
        private final int violet;
        private final float radiusPx;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private int alpha = 255;
        private ColorFilter colorFilter;

        HeroGlowDrawable(Context context, float radiusDp) {
            container = ThemeColorHelper.color(context, R.color.expressive_primary_container);
            primary = ThemeColorHelper.color(context, R.color.expressive_primary);
            violet = ThemeColorHelper.color(context, R.color.purple);
            radiusPx = ExpressiveUi.dp(context, radiusDp);
        }

        @Override
        public void draw(Canvas canvas) {
            Rect bounds = getBounds();
            float w = bounds.width(), h = bounds.height();
            if (w <= 0 || h <= 0) return;
            Path clip = new Path();
            clip.addRoundRect(new RectF(bounds), radiusPx, radiusPx, Path.Direction.CW);
            canvas.save();
            canvas.clipPath(clip);
            paint.setShader(null);
            paint.setColorFilter(colorFilter);
            paint.setColor(container);
            paint.setAlpha(alpha);
            canvas.drawRect(bounds, paint);
            // Primary glow at the physical top-right (prototype: 100% 0%).
            float radius1 = Math.max(w, h) * 1.05f;
            paint.setShader(new RadialGradient(bounds.right, bounds.top, radius1,
                withAlpha(primary, .28f * alpha / 255f),
                withAlpha(primary, 0f), Shader.TileMode.CLAMP));
            canvas.drawRect(bounds, paint);
            // Violet glow at the bottom-left (prototype: 0% 100%).
            float radius2 = Math.max(w, h) * .85f;
            paint.setShader(new RadialGradient(bounds.left, bounds.bottom, radius2,
                withAlpha(violet, .22f * alpha / 255f),
                withAlpha(violet, 0f), Shader.TileMode.CLAMP));
            canvas.drawRect(bounds, paint);
            paint.setShader(null);
            canvas.restore();
        }

        @Override
        public void setAlpha(int alpha) {
            this.alpha = alpha;
            invalidateSelf();
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
            this.colorFilter = colorFilter;
            invalidateSelf();
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    static final class AuraDrawable extends Drawable {
        private final int bg;
        private final int primary;
        private final int violet;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private int alpha = 255;
        private ColorFilter colorFilter;

        AuraDrawable(Context context) {
            bg = ThemeColorHelper.color(context, R.color.expressive_surface);
            primary = ThemeColorHelper.color(context, R.color.expressive_primary);
            violet = ThemeColorHelper.color(context, R.color.purple);
        }

        @Override
        public void draw(Canvas canvas) {
            Rect bounds = getBounds();
            float w = bounds.width(), h = bounds.height();
            if (w <= 0 || h <= 0) return;
            paint.setShader(null);
            paint.setColorFilter(colorFilter);
            paint.setColor(bg);
            paint.setAlpha(alpha);
            canvas.drawRect(bounds, paint);
            float diag = (float) Math.hypot(w, h);
            paint.setAlpha(255);
            paint.setShader(new RadialGradient(bounds.left + .85f * w, bounds.top - .1f * h,
                diag * .72f,
                withAlpha(primary, .14f * alpha / 255f),
                withAlpha(primary, 0f), Shader.TileMode.CLAMP));
            canvas.drawRect(bounds, paint);
            paint.setShader(new RadialGradient(bounds.left - .1f * w, bounds.top + 1.1f * h,
                diag * .62f,
                withAlpha(violet, .12f * alpha / 255f),
                withAlpha(violet, 0f), Shader.TileMode.CLAMP));
            canvas.drawRect(bounds, paint);
            paint.setShader(null);
        }

        @Override
        public void setAlpha(int alpha) {
            this.alpha = alpha;
            invalidateSelf();
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
            this.colorFilter = colorFilter;
            invalidateSelf();
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
}

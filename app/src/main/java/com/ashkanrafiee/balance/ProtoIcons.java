package com.ashkanrafiee.balance;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;

import java.util.HashMap;
import java.util.Map;

/**
 * The web prototype's duotone icon family (components/icons.tsx): the main stroke follows the
 * surrounding ink (currentColor in CSS) while the detail stroke/fill is the violet accent
 * ({@code R.color.purple}). On solid primary surfaces the prototype flips the detail to the
 * surrounding ink too — callers do that with {@link #onSolid}.
 *
 * <p>Path data is the prototype's own, parsed once by {@link SvgPath} and cached. The 24-unit
 * icon space scales to the drawable bounds; strokes are round-capped at the icon's stroke width
 * (1.8 units unless the prototype overrides it, e.g. the nav's active tab at 2.1).
 */
final class ProtoIcons {
    private ProtoIcons() { }

    enum Icon {
        HOME, HISTORY, COMMITMENTS, SETTINGS,
        EYE, EYE_OFF, REFRESH, LOCK, UNLOCK, KEY, SEARCH, PLUS, MORE, CLOSE,
        SORT, ALERT, OFFLINE, DEPOSIT, WITHDRAW, EXPORT, DOWNLOAD, TRASH, SHIELD,
        SUN, MOON, SYSTEM, PALETTE, BACKUP, INFO, CODE, SPARKLE, NOTE, REPEAT, SCALE,
        CHECK, CHEVRON_DOWN, BANK, TAG,
        POS, MOBILE, ATM, TRANSFER, SALARY, SUBSIDY, UNEXPLAINED, OTHER
    }

    /** One icon: main stroke path, optional main-color dots at their own width, accent path
     *  (stroke, or fill when {@code accentFill}), optional accent dots, and the base stroke. */
    private static final class Def {
        final String main;
        final String mainDots;
        final float mainDotsWidth;
        final String accent;
        final String accentDots;
        final float accentDotsWidth;
        final boolean accentFill;
        final float width;

        Def(String main, String accent) {
            this(main, null, 0, accent, null, 0, false, 1.8f);
        }

        Def(String main, String accent, boolean accentFill) {
            this(main, null, 0, accent, null, 0, accentFill, 1.8f);
        }

        Def(String main, String mainDots, float mainDotsWidth, String accent, String accentDots,
                float accentDotsWidth, boolean accentFill, float width) {
            this.main = main;
            this.mainDots = mainDots;
            this.mainDotsWidth = mainDotsWidth;
            this.accent = accent;
            this.accentDots = accentDots;
            this.accentDotsWidth = accentDotsWidth;
            this.accentFill = accentFill;
            this.width = width;
        }
    }

    private static final String CIRCLE_8_5 = "M3.5 12a8.5 8.5 0 1 0 17 0a8.5 8.5 0 1 0-17 0";

    private static final Map<Icon, Def> DEFS = new HashMap<>();
    private static final Map<Icon, Path[]> PATHS = new HashMap<>();

    static {
        DEFS.put(Icon.HOME, new Def(CIRCLE_8_5, "M7.4 14l3-3.2 2.3 2.2 3.9-4.2"));
        DEFS.put(Icon.HISTORY, new Def(
            "M4 6.5h10M4 12h5.5M4 17.5h7",
            "M12.5 15.5a4.5 4.5 0 1 0 9 0a4.5 4.5 0 1 0-9 0M17 13.3v2.4l1.6 1"));
        DEFS.put(Icon.COMMITMENTS, new Def(
            "M8 5.5h8a4 4 0 0 1 4 4v10a4 4 0 0 1-4 4H8a4 4 0 0 1-4-4V9.5a4 4 0 0 1 4-4zM8 3.5v4M16 3.5v4M4 10.5h16",
            "M9 15.2l2 2 4-4"));
        DEFS.put(Icon.SETTINGS, new Def(
            "M4 7h8M18 7h2M4 17h2M12 17h8",
            "M12.4 7a2.6 2.6 0 1 0 5.2 0a2.6 2.6 0 1 0-5.2 0M6.4 17a2.6 2.6 0 1 0 5.2 0a2.6 2.6 0 1 0-5.2 0"));
        DEFS.put(Icon.EYE, new Def(
            "M2.5 12S6 5.5 12 5.5 21.5 12 21.5 12 18 18.5 12 18.5 2.5 12 2.5 12Z",
            "M9 12a3 3 0 1 0 6 0a3 3 0 1 0-6 0Z", true));
        DEFS.put(Icon.EYE_OFF, new Def(
            "M3.5 12.6C5 9.6 8 5.5 12 5.5c1.3 0 2.5.4 3.6 1M20.5 11.4c-1.5 3-4.5 7.1-8.5 7.1-1.3 0-2.5-.4-3.6-1",
            "M4 4l16 16"));
        DEFS.put(Icon.REFRESH, new Def(
            "M20 12a8 8 0 1 1-2.7-6",
            "M20 3.8v4.6h-4.6"));
        DEFS.put(Icon.LOCK, new Def(
            "M8.2 10.5h7.6a3.2 3.2 0 0 1 3.2 3.2v3.6a3.2 3.2 0 0 1-3.2 3.2H8.2A3.2 3.2 0 0 1 5 17.3v-3.6a3.2 3.2 0 0 1 3.2-3.2zM8 10.5V8a4 4 0 0 1 8 0v2.5",
            "M10.6 15.5a1.4 1.4 0 1 0 2.8 0a1.4 1.4 0 1 0-2.8 0Z", true));
        DEFS.put(Icon.UNLOCK, new Def(
            "M8.2 10.5h7.6a3.2 3.2 0 0 1 3.2 3.2v3.6a3.2 3.2 0 0 1-3.2 3.2H8.2A3.2 3.2 0 0 1 5 17.3v-3.6a3.2 3.2 0 0 1 3.2-3.2zM8 10.5V8a4 4 0 0 1 7.6-1.7",
            "M10.6 15.5a1.4 1.4 0 1 0 2.8 0a1.4 1.4 0 1 0-2.8 0Z", true));
        DEFS.put(Icon.KEY, new Def(
            "M3.5 15a4.5 4.5 0 1 0 9 0a4.5 4.5 0 1 0-9 0",
            "M11.2 11.8L20 3M16.5 6.5l2.5 2.5"));
        DEFS.put(Icon.SEARCH, new Def(
            "M4.5 11a6.5 6.5 0 1 0 13 0a6.5 6.5 0 1 0-13 0",
            "M16 16l4.5 4.5"));
        DEFS.put(Icon.PLUS, new Def("M5 12h14", "M12 5v14"));
        DEFS.put(Icon.MORE, new Def("M12 5h.01M12 12h.01M12 19h.01", null, 0, null, null, 0, false, 3f));
        DEFS.put(Icon.CLOSE, new Def("M6.5 6.5l11 11M17.5 6.5l-11 11", (String) null));
        DEFS.put(Icon.SORT, new Def(
            "M7 4v16M3.5 16.5L7 20l3.5-3.5",
            "M17 20V4M13.5 7.5L17 4l3.5 3.5"));
        DEFS.put(Icon.ALERT, new Def(
            "M12 3.5l9 16H3z",
            "M12 10v4.5M12 17.2h.01"));
        DEFS.put(Icon.OFFLINE, new Def(
            "M3 9a14 14 0 0 1 18 0M6 12.5a9.5 9.5 0 0 1 12 0M9 16a5 5 0 0 1 6 0",
            "M4 4l16 16"));
        DEFS.put(Icon.DEPOSIT, new Def(
            "M12 3.5v11M7.5 10l4.5 4.5 4.5-4.5",
            "M5 19.5h14"));
        DEFS.put(Icon.WITHDRAW, new Def(
            "M12 14.5v-11M7.5 8L12 3.5 16.5 8",
            "M5 19.5h14"));
        DEFS.put(Icon.EXPORT, new Def(
            "M12 15V4M8 8l4-4 4 4",
            "M5 13v5a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2v-5"));
        DEFS.put(Icon.DOWNLOAD, new Def(
            "M12 4v11M8 11l4 4 4-4",
            "M5 13v5a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2v-5"));
        DEFS.put(Icon.TRASH, new Def(
            "M4.5 7h15M9.5 7V4.5h5V7M6.5 7l.8 12a2 2 0 0 0 2 1.9h5.4a2 2 0 0 0 2-1.9L17.5 7",
            "M10 11v5M14 11v5"));
        DEFS.put(Icon.SHIELD, new Def(
            "M12 3l7.5 2.8v5.7c0 4.6-3.1 7.9-7.5 9.5-4.4-1.6-7.5-4.9-7.5-9.5V5.8z",
            "M9 12l2.2 2.2L15.2 10"));
        DEFS.put(Icon.SUN, new Def(
            "M8 12a4 4 0 1 0 8 0a4 4 0 1 0-8 0",
            "M12 2.5v2.2M12 19.3v2.2M2.5 12h2.2M19.3 12h2.2M5.3 5.3l1.6 1.6M17.1 17.1l1.6 1.6M5.3 18.7l1.6-1.6M17.1 6.9l1.6-1.6"));
        DEFS.put(Icon.MOON, new Def(
            "M20 14.5A8.5 8.5 0 0 1 9.5 4a8.5 8.5 0 1 0 10.5 10.5z",
            "M17 3.5v3M15.5 5h3"));
        DEFS.put(Icon.SYSTEM, new Def(
            "M6 4.5h12a3 3 0 0 1 3 3v6a3 3 0 0 1-3 3H6a3 3 0 0 1-3-3v-6a3 3 0 0 1 3-3z",
            "M8 20.5h8M12 17v3.5"));
        DEFS.put(Icon.PALETTE, new Def(
            "M12 3.5a8.5 8.5 0 1 0 0 17c1.4 0 2-.9 1.6-2-.4-1 .2-2 1.4-2H17a3.5 3.5 0 0 0 3.5-3.5C20.5 7 16.8 3.5 12 3.5z",
            "M6.9 11.5a1.1 1.1 0 1 0 2.2 0a1.1 1.1 0 1 0-2.2 0Z"
                + "M9.9 7.8a1.1 1.1 0 1 0 2.2 0a1.1 1.1 0 1 0-2.2 0Z"
                + "M14.4 8.8a1.1 1.1 0 1 0 2.2 0a1.1 1.1 0 1 0-2.2 0Z", true));
        DEFS.put(Icon.BACKUP, new Def(
            "M5.3 4h13.4a1.8 1.8 0 0 1 1.8 1.8V9H3.5V5.8A1.8 1.8 0 0 1 5.3 4zM5 9v8a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2V9",
            "M10 13h4"));
        DEFS.put(Icon.INFO, new Def(CIRCLE_8_5, "M12 11v5.5M12 7.8h.01"));
        DEFS.put(Icon.CODE, new Def(
            "M8.5 7L4 12l4.5 5M15.5 7L20 12l-4.5 5",
            "M13.5 5l-3 14"));
        DEFS.put(Icon.SPARKLE, new Def(
            "M12 3c.8 5 2.5 6.7 8 9-5.5 2.3-7.2 4-8 9-.8-5-2.5-6.7-8-9 5.5-2.3 7.2-4 8-9z",
            "M19 3.5v3M17.5 5h3"));
        DEFS.put(Icon.NOTE, new Def(
            "M4 20l.9-3.9L16.4 4.6a2.1 2.1 0 0 1 3 3L7.9 19.1z",
            "M14.5 6.5l3 3"));
        DEFS.put(Icon.REPEAT, new Def(
            "M4 11V9a3 3 0 0 1 3-3h12M16 3l3 3-3 3",
            "M20 13v2a3 3 0 0 1-3 3H5M8 21l-3-3 3-3"));
        DEFS.put(Icon.SCALE, new Def(
            "M12 4v16M7 20h10M5 7h14",
            "M5 7l-2.5 6a2.5 2.5 0 0 0 5 0zM19 7l-2.5 6a2.5 2.5 0 0 0 5 0z"));
        DEFS.put(Icon.CHECK, new Def("M5 12.5l4.5 4.5L19 7.5", (String) null));
        DEFS.put(Icon.CHEVRON_DOWN, new Def("M6 9l6 6 6-6", (String) null));
        DEFS.put(Icon.BANK, new Def(
            "M3.5 9.5L12 4l8.5 5.5zM3.5 20h17",
            "M6.5 12.5v4.5M10.2 12.5v4.5M13.8 12.5v4.5M17.5 12.5v4.5"));
        DEFS.put(Icon.TAG, new Def(
            "M4.5 3.5h7.6a1.5 1.5 0 0 1 1.06.44l7.4 7.4a1.5 1.5 0 0 1 0 2.12l-6.7 6.7a1.5 1.5 0 0 1-2.12 0l-7.4-7.4A1.5 1.5 0 0 1 3 11.26V5a1.5 1.5 0 0 1 1.5-1.5z",
            "M6.5 8a1.5 1.5 0 1 0 3 0a1.5 1.5 0 1 0-3 0Z", true));
        DEFS.put(Icon.POS, new Def(
            "M9.2 3h5.6a3 3 0 0 1 3 3v12a3 3 0 0 1-3 3H9.2a3 3 0 0 1-3-3V6a3 3 0 0 1 3-3z",
            "M9 13.5h.01M12 13.5h.01M15 13.5h.01M9 17h.01M12 17h.01M15 17h.01", 2.4f,
            "M8.5 5.8h7a1 1 0 0 1 1 1v2a1 1 0 0 1-1 1h-7a1 1 0 0 1-1-1v-2a1 1 0 0 1 1-1z",
            null, 0, false, 1.8f));
        DEFS.put(Icon.MOBILE, new Def(
            "M9.5 2.5h5a3 3 0 0 1 3 3v13a3 3 0 0 1-3 3h-5a3 3 0 0 1-3-3v-13a3 3 0 0 1 3-3zM10 5.8h4",
            "M10.2 18h3.6"));
        DEFS.put(Icon.ATM, new Def(
            "M6.2 4h11.6a3.2 3.2 0 0 1 3.2 3.2v9.6a3.2 3.2 0 0 1-3.2 3.2H6.2A3.2 3.2 0 0 1 3 16.8V7.2A3.2 3.2 0 0 1 6.2 4zM8 16.6h8",
            "M8.6 8h6.8a1.6 1.6 0 0 1 1.6 1.6v1.8a1.6 1.6 0 0 1-1.6 1.6H8.6A1.6 1.6 0 0 1 7 11.4V9.6A1.6 1.6 0 0 1 8.6 8z"));
        DEFS.put(Icon.TRANSFER, new Def(
            "M4 8h14M14.5 4.5L18 8l-3.5 3.5",
            "M20 16H6M9.5 12.5L6 16l3.5 3.5"));
        DEFS.put(Icon.SALARY, new Def(
            CIRCLE_8_5,
            "M12 7.5v9M9.6 14.4c0 1 1 1.6 2.4 1.6s2.4-.7 2.4-1.7c0-2.4-4.8-1.3-4.8-3.6 0-1 1-1.7 2.4-1.7s2.3.6 2.4 1.5"));
        DEFS.put(Icon.SUBSIDY, new Def(
            "M4.5 10v8a2 2 0 0 0 2 2h11a2 2 0 0 0 2-2v-8M3.5 8a1.2 1.2 0 0 1 1.2-1.2h14.6A1.2 1.2 0 0 1 20.5 8v2h-17z",
            "M12 6.8V20M12 6.8C10 3 6.5 4 7.6 6.5M12 6.8c2-3.8 5.5-2.8 4.4-.3"));
        DEFS.put(Icon.UNEXPLAINED, new Def(
            CIRCLE_8_5,
            "M12 17h.01", 2.6f,
            "M9.6 9.6a2.5 2.5 0 1 1 3.6 2.2c-.7.4-1.2.9-1.2 1.8",
            null, 0, false, 1.8f));
        DEFS.put(Icon.OTHER, new Def(
            CIRCLE_8_5,
            null, 0,
            null,
            "M8.5 12h.01M12 12h.01M15.5 12h.01", 2.8f, false, 1.8f));
    }

    private static Path[] paths(Icon icon) {
        synchronized (PATHS) {
            Path[] cached = PATHS.get(icon);
            if (cached != null) return cached;
            Def def = DEFS.get(icon);
            Path[] parsed = {
                def.main == null ? null : SvgPath.parse(def.main),
                def.mainDots == null ? null : SvgPath.parse(def.mainDots),
                def.accent == null ? null : SvgPath.parse(def.accent),
                def.accentDots == null ? null : SvgPath.parse(def.accentDots)
            };
            PATHS.put(icon, parsed);
            return parsed;
        }
    }

    /** The violet accent ink for the current theme/palette. */
    static int accentColor(Context context) {
        return ThemeColorHelper.color(context, R.color.purple);
    }

    /** Duotone icon: {@code mainColor} for the main stroke, violet detail. */
    static Drawable of(Context context, Icon icon, int mainColor) {
        return of(context, icon, mainColor, accentColor(context), 0);
    }

    /** Duotone icon with an explicit detail color. */
    static Drawable of(Context context, Icon icon, int mainColor, int accentColor) {
        return of(context, icon, mainColor, accentColor, 0);
    }

    /** Monochrome icon for solid primary surfaces (the prototype's .bg-p rule). */
    static Drawable onSolid(Context context, Icon icon, int color) {
        return of(context, icon, color, color, 0);
    }

    /** @param strokeWidth icon-unit override, or 0 for the icon's own width. */
    static Drawable of(Context context, Icon icon, int mainColor, int accentColor,
            float strokeWidth) {
        Def def = DEFS.get(icon);
        Path[] parsed = paths(icon);
        int intrinsic = Math.round(24 * context.getResources().getDisplayMetrics().density);
        return new DuotoneIconDrawable(parsed[0], parsed[1], parsed[2], parsed[3],
            def.mainDotsWidth, def.accentDotsWidth, def.accentFill,
            strokeWidth > 0 ? strokeWidth : def.width, mainColor, accentColor, intrinsic);
    }

    private static final class DuotoneIconDrawable extends Drawable {
        private final Path main;
        private final Path mainDots;
        private final Path accent;
        private final Path accentDots;
        private final boolean accentFill;
        private final int intrinsicPx;
        private final Paint mainPaint = strokePaint();
        private final Paint mainDotsPaint = strokePaint();
        private final Paint accentPaint;
        private final Paint accentDotsPaint = strokePaint();
        private int alpha = 255;
        private ColorFilter colorFilter;

        DuotoneIconDrawable(Path main, Path mainDots, Path accent, Path accentDots,
                float mainDotsWidth, float accentDotsWidth, boolean accentFill,
                float width, int mainColor, int accentColor, int intrinsicPx) {
            this.intrinsicPx = intrinsicPx;
            this.main = main;
            this.mainDots = mainDots;
            this.accent = accent;
            this.accentDots = accentDots;
            this.accentFill = accentFill;
            mainPaint.setColor(mainColor);
            mainPaint.setStrokeWidth(width);
            mainDotsPaint.setColor(mainColor);
            mainDotsPaint.setStrokeWidth(mainDotsWidth > 0 ? mainDotsWidth : width);
            accentPaint = strokePaint();
            accentPaint.setColor(accentColor);
            if (accentFill) accentPaint.setStyle(Paint.Style.FILL);
            else accentPaint.setStrokeWidth(width);
            accentDotsPaint.setColor(accentColor);
            accentDotsPaint.setStrokeWidth(accentDotsWidth > 0 ? accentDotsWidth : width);
        }

        private static Paint strokePaint() {
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            return paint;
        }

        @Override
        public void draw(Canvas canvas) {
            android.graphics.Rect bounds = getBounds();
            float scale = Math.min(bounds.width(), bounds.height()) / 24f;
            if (scale <= 0) return;
            canvas.save();
            canvas.translate(bounds.left + (bounds.width() - 24 * scale) / 2f,
                bounds.top + (bounds.height() - 24 * scale) / 2f);
            canvas.scale(scale, scale);
            applyState();
            if (main != null) canvas.drawPath(main, mainPaint);
            if (mainDots != null) canvas.drawPath(mainDots, mainDotsPaint);
            if (accent != null) canvas.drawPath(accent, accentPaint);
            if (accentDots != null) canvas.drawPath(accentDots, accentDotsPaint);
            canvas.restore();
        }

        private void applyState() {
            mainPaint.setAlpha(alpha);
            mainDotsPaint.setAlpha(alpha);
            accentPaint.setAlpha(alpha);
            accentDotsPaint.setAlpha(alpha);
            mainPaint.setColorFilter(colorFilter);
            mainDotsPaint.setColorFilter(colorFilter);
            accentPaint.setColorFilter(colorFilter);
            accentDotsPaint.setColorFilter(colorFilter);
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

        @Override
        public int getIntrinsicWidth() {
            return intrinsicPx;
        }

        @Override
        public int getIntrinsicHeight() {
            return intrinsicPx;
        }
    }
}

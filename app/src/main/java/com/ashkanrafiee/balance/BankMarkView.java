package com.ashkanrafiee.balance;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

import java.util.HashMap;
import java.util.Map;

/**
 * The redesign prototype's BankMark (components/icons.tsx): a rounded tile filled with the
 * bank's diagonal c2→c1 gradient, a faint white ring, and the bank's white glyph (some glyphs
 * carry a c1-colored detail). Colors and glyphs are the prototype's own table for the twelve
 * banks it defines; any other canonical bank falls back to the prototype's grey ring mark,
 * exactly like its {@code getBank} default.
 */
final class BankMarkView extends View {
    enum Glyph { SUN, HEX, WAVE, BARS, DROP, DIAMOND, LEAF, ORBIT, ARCH, SPARK, BOLT, RING }

    private static final class Bank {
        final int c1;
        final int c2;
        final Glyph glyph;

        Bank(String c1, String c2, Glyph glyph) {
            this.c1 = Color.parseColor(c1);
            this.c2 = Color.parseColor(c2);
            this.glyph = glyph;
        }
    }

    private static final Map<String, Bank> BANKS = new HashMap<>();
    static {
        BANKS.put("Tejarat", new Bank("#2B4C9B", "#4F7BE0", Glyph.SUN));
        BANKS.put("Mellat", new Bank("#B3122E", "#F0556B", Glyph.HEX));
        BANKS.put("Blu", new Bank("#2F7FE8", "#6CC4FF", Glyph.DROP));
        BANKS.put("Melli", new Bank("#0F7B6C", "#35C6A9", Glyph.ARCH));
        BANKS.put("Saderat", new Bank("#1D4ED8", "#7C9CFF", Glyph.BARS));
        BANKS.put("Pasargad", new Bank("#B8860B", "#F2C14E", Glyph.DIAMOND));
        BANKS.put("Sepah", new Bank("#E2761B", "#FFB45E", Glyph.ORBIT));
        BANKS.put("Refah", new Bank("#0E8F9D", "#5DD9E4", Glyph.WAVE));
        BANKS.put("Keshavarzi", new Bank("#3E8E2F", "#9AD65B", Glyph.LEAF));
        BANKS.put("Maskan", new Bank("#C2410C", "#FB923C", Glyph.RING));
        BANKS.put("Parsian", new Bank("#7A1FA2", "#C26BE8", Glyph.SPARK));
        BANKS.put("Ayandeh", new Bank("#9A3D68", "#F08BB8", Glyph.BOLT));
    }

    private static final Bank FALLBACK = new Bank("#51656C", "#8DA3AB", Glyph.RING);

    private static final Path WAVE_1 = SvgPath.parse(
        "M9 16q2.75-3.5 5.5 0t5.5 0 5.5 0 5.5 0");
    private static final Path WAVE_2 = SvgPath.parse(
        "M9 24q2.75-3.5 5.5 0t5.5 0 5.5 0 5.5 0");
    private static final Path DROP = SvgPath.parse(
        "M20 9.5C20 9.5 12.5 17.5 12.5 23a7.5 7.5 0 0 0 15 0C27.5 17.5 20 9.5 20 9.5z");
    private static final Path DIAMOND_OUTER = SvgPath.parse("M20 9l11 11-11 11-11-11z");
    private static final Path DIAMOND_INNER = SvgPath.parse("M20 15l5 5-5 5-5-5z");
    private static final Path LEAF = SvgPath.parse(
        "M11.5 28.5C11.5 17.5 18.5 11 29 11c0 10.5-6 17.5-17.5 17.5z");
    private static final Path LEAF_VEIN = SvgPath.parse("M12.5 27.5l9.5-9.5");
    private static final Path ARCH = SvgPath.parse("M10.5 29.5V21a9.5 9.5 0 0 1 19 0v8.5z");
    private static final Path ARCH_INNER = SvgPath.parse("M16.2 29.5v-7a3.8 3.8 0 0 1 7.6 0v7z");
    private static final Path SPARK = SvgPath.parse(
        "M20 9c1 6 3 8 11 11-8 3-10 5-11 11-1-6-3-8-11-11 8-3 10-5 11-11z");
    private static final Path BOLT = SvgPath.parse("M23.5 8.5L12 22.5h7l-2.5 9L28 17.5h-7z");
    private static final Path HEX = SvgPath.parse(
        "M20 9.5L29.1 14.75V25.25L20 30.5L10.9 25.25V14.75z");

    private final int c1;
    private final int c2;
    private final Glyph glyph;
    private final Paint tilePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint inkPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    BankMarkView(Context context, String canonicalName) {
        super(context);
        Bank bank = BANKS.get(canonicalName);
        if (bank == null) bank = FALLBACK;
        c1 = bank.c1;
        c2 = bank.c2;
        glyph = bank.glyph;
        ringPaint.setStyle(Paint.Style.STROKE);
        ringPaint.setColor(Color.argb(56, 255, 255, 255));
        fillPaint.setColor(Color.WHITE);
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeCap(Paint.Cap.ROUND);
        strokePaint.setStrokeJoin(Paint.Join.ROUND);
        strokePaint.setColor(Color.WHITE);
        inkPaint.setColor(c1);
        setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth(), h = getHeight();
        float size = Math.min(w, h);
        if (size <= 0) return;
        float unit = size / 40f;
        float radius = 13 * unit;
        RectF tile = new RectF((w - size) / 2f, (h - size) / 2f,
            (w + size) / 2f, (h + size) / 2f);
        tilePaint.setShader(new LinearGradient(tile.left, tile.top, tile.right, tile.bottom,
            c2, c1, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(tile, radius, radius, tilePaint);
        tilePaint.setShader(null);
        ringPaint.setStrokeWidth(unit);
        canvas.drawRoundRect(tile, radius, radius, ringPaint);

        canvas.save();
        canvas.translate(tile.left, tile.top);
        canvas.scale(unit, unit);
        drawGlyph(canvas);
        canvas.restore();
    }

    private void drawGlyph(Canvas canvas) {
        switch (glyph) {
            case SUN: {
                canvas.drawCircle(20, 20, 5, fillPaint);
                strokePaint.setStrokeWidth(2.2f);
                for (int i = 0; i < 8; i++) {
                    double a = i * Math.PI / 4;
                    canvas.drawLine(
                        (float) (20 + Math.cos(a) * 9), (float) (20 + Math.sin(a) * 9),
                        (float) (20 + Math.cos(a) * 12.5), (float) (20 + Math.sin(a) * 12.5),
                        strokePaint);
                }
                break;
            }
            case HEX: {
                strokePaint.setStrokeWidth(2.6f);
                canvas.drawPath(HEX, strokePaint);
                canvas.drawCircle(20, 20, 3.2f, fillPaint);
                break;
            }
            case WAVE: {
                strokePaint.setStrokeWidth(2.4f);
                canvas.drawPath(WAVE_1, strokePaint);
                canvas.drawPath(WAVE_2, strokePaint);
                break;
            }
            case BARS: {
                RectF bar = new RectF();
                bar.set(10.5f, 21, 15.5f, 29);
                canvas.drawRoundRect(bar, 2, 2, fillPaint);
                bar.set(17.5f, 16, 22.5f, 29);
                canvas.drawRoundRect(bar, 2, 2, fillPaint);
                bar.set(24.5f, 10.5f, 29.5f, 29);
                canvas.drawRoundRect(bar, 2, 2, fillPaint);
                break;
            }
            case DROP:
                canvas.drawPath(DROP, fillPaint);
                break;
            case DIAMOND: {
                strokePaint.setStrokeWidth(2.4f);
                canvas.drawPath(DIAMOND_OUTER, strokePaint);
                canvas.drawPath(DIAMOND_INNER, fillPaint);
                break;
            }
            case LEAF: {
                canvas.drawPath(LEAF, fillPaint);
                strokePaint.setColor(c1);
                strokePaint.setStrokeWidth(1.8f);
                canvas.drawPath(LEAF_VEIN, strokePaint);
                strokePaint.setColor(Color.WHITE);
                break;
            }
            case ORBIT: {
                canvas.drawCircle(20, 20, 3.6f, fillPaint);
                strokePaint.setStrokeWidth(2.2f);
                canvas.save();
                canvas.rotate(-30, 20, 20);
                canvas.drawOval(new RectF(8.5f, 15, 31.5f, 25), strokePaint);
                canvas.restore();
                break;
            }
            case ARCH: {
                canvas.drawPath(ARCH, fillPaint);
                canvas.drawPath(ARCH_INNER, inkPaint);
                break;
            }
            case SPARK:
                canvas.drawPath(SPARK, fillPaint);
                break;
            case BOLT:
                canvas.drawPath(BOLT, fillPaint);
                break;
            case RING:
            default: {
                strokePaint.setStrokeWidth(3.6f);
                canvas.drawCircle(20, 20, 8, strokePaint);
                break;
            }
        }
    }
}

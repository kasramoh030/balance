package com.ashkanrafiee.balance;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Renders the monthly report as a shareable PNG bitmap (feature 4). The
 *  activity saves it through ACTION_CREATE_DOCUMENT like the CSV export. */
final class ReportImage {
    private static final int W = 1080;
    private static final int H = 1500;

    private ReportImage() {}

    static Bitmap build(Context context, int year, int month, MonthBuckets.Bucket bucket,
            Map<String, Long> spentByCat, List<Transaction> topExpenses) {
        Bitmap bitmap = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        int bg = context.getColor(R.color.bg);
        int fg = context.getColor(R.color.fg);
        int muted = context.getColor(R.color.expressive_on_surface_variant);
        int accent = context.getColor(R.color.expressive_primary);
        int negative = context.getColor(R.color.negative);
        canvas.drawColor(bg);
        boolean persian = LocaleHelper.isPersian(context);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setTextAlign(persian ? Paint.Align.RIGHT : Paint.Align.LEFT);
        float edge = persian ? W - 64 : 64;

        paint.setColor(fg);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        paint.setTextSize(56);
        canvas.drawText(context.getString(R.string.report_title_text), edge, 150, paint);

        paint.setTypeface(Typeface.DEFAULT);
        paint.setColor(muted);
        paint.setTextSize(40);
        canvas.drawText(PlanningFormats.monthLabel(context, year, month), edge, 212, paint);

        // accent rule
        paint.setColor(accent);
        canvas.drawRect(64, 248, W - 64, 256, paint);

        long income = bucket == null ? 0 : bucket.income;
        long expense = bucket == null ? 0 : bucket.expense;
        long net = income - expense;
        statBlock(canvas, context, W * 0.20f, 350, context.getString(R.string.report_income),
                PlanningFormats.amount(context, income), accent, fg, muted);
        statBlock(canvas, context, W * 0.50f, 350, context.getString(R.string.report_expense),
                PlanningFormats.amount(context, expense), negative, fg, muted);
        statBlock(canvas, context, W * 0.80f, 350, context.getString(R.string.report_net),
                PlanningFormats.amount(context, net), fg, fg, muted);

        paint.setTextAlign(persian ? Paint.Align.RIGHT : Paint.Align.LEFT);
        paint.setColor(fg);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        paint.setTextSize(44);
        float y = 520;
        canvas.drawText(context.getString(R.string.planning_categories_title), edge, y, paint);

        List<Map.Entry<String, Long>> cats = new ArrayList<>();
        if (spentByCat != null) cats.addAll(spentByCat.entrySet());
        cats.sort((a, b) -> Long.compare(b.getValue(), a.getValue()));
        long maxCat = cats.isEmpty() ? 1 : Math.max(1, cats.get(0).getValue());
        paint.setTypeface(Typeface.DEFAULT);
        int shownCats = Math.min(cats.size(), 8);
        for (int i = 0; i < shownCats; i++) {
            Map.Entry<String, Long> e = cats.get(i);
            y += 74;
            paint.setColor(fg);
            paint.setTextSize(36);
            String line = CategoriesActivity.catLabel(context, e.getKey())
                    + " — " + PlanningFormats.amount(context, e.getValue());
            canvas.drawText(line, edge, y, paint);
            // bar track + fill
            float barY = y + 14;
            paint.setColor(muted);
            canvas.drawRoundRect(64, barY, W - 64, barY + 16, 8, 8, paint);
            paint.setColor(accent);
            float fillW = (W - 128) * (e.getValue() / (float) maxCat);
            if (fillW > 16) canvas.drawRoundRect(64, barY, 64 + fillW, barY + 16, 8, 8, paint);
        }

        y += 96;
        paint.setColor(fg);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        paint.setTextSize(44);
        canvas.drawText(context.getString(R.string.report_top_expenses), edge, y, paint);
        paint.setTypeface(Typeface.DEFAULT);
        paint.setTextSize(36);
        if (topExpenses != null) {
            for (Transaction t : topExpenses) {
                y += 62;
                if (y > H - 60) break;
                paint.setColor(negative);
                String line = PlanningFormats.amount(context, t.amount)
                        + " • " + (t.bank == null ? "" : t.bank)
                        + " • " + PlanningFormats.dateLabel(context, t.date);
                canvas.drawText(line, edge, y, paint);
            }
        }
        return bitmap;
    }

    private static void statBlock(Canvas canvas, Context context, float centerX, float labelY,
            String label, String value, int valueColor, int fg, int muted) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(Typeface.DEFAULT);
        paint.setColor(muted);
        paint.setTextSize(36);
        canvas.drawText(label, centerX, labelY, paint);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        paint.setColor(valueColor);
        paint.setTextSize(44);
        // shrink long amounts so the three columns never collide
        while (paint.measureText(value) > 300 && paint.getTextSize() > 24) {
            paint.setTextSize(paint.getTextSize() - 4);
        }
        canvas.drawText(value, centerX, labelY + 62, paint);
    }
}

package com.ashkanrafiee.balance;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/** Grouped income/expense bars for the last 12 Jalali (or Gregorian) months. */
final class MonthChartView extends View {
    private List<MonthBuckets.Bucket> buckets = new ArrayList<>();
    private int incomeColor;
    private int expenseColor;
    private int labelColor;
    private boolean persian;

    MonthChartView(Context context) { super(context); init(context); }
    MonthChartView(Context context, AttributeSet attrs) { super(context, attrs); init(context); }

    private void init(Context context) {
        incomeColor = ExpressiveUi.color(context, R.color.accent);
        expenseColor = ExpressiveUi.color(context, R.color.negative);
        labelColor = ExpressiveUi.color(context, R.color.expressive_on_surface_variant);
        persian = LocaleHelper.isPersian(context);
        setMinimumHeight(ExpressiveUi.dp(context, 150));
    }

    void setData(List<MonthBuckets.Bucket> data) {
        buckets = data == null ? new ArrayList<MonthBuckets.Bucket>() : data;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int n = buckets.size();
        if (n == 0) return;
        float top = canvas.getHeight() * 0.08f;
        float axisY = canvas.getHeight() * 0.82f;
        float bottom = axisY;
        long max = 1;
        for (MonthBuckets.Bucket b : buckets) max = Math.max(max, Math.max(b.income, b.expense));
        Paint bar = new Paint(Paint.ANTI_ALIAS_FLAG);
        Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
        text.setColor(labelColor);
        text.setTextSize(ExpressiveUi.dp(getContext(), 10));
        text.setTextAlign(Paint.Align.CENTER);
        float slot = canvas.getWidth() / (float) n;
        float barW = slot * 0.28f;
        // axis
        bar.setColor(labelColor);
        canvas.drawRect(0, axisY, canvas.getWidth(), axisY + ExpressiveUi.dp(getContext(), 1), bar);
        for (int i = 0; i < n; i++) {
            MonthBuckets.Bucket b = buckets.get(i);
            float cx = slot * i + slot / 2f;
            if (b.income > 0) {
                float h = (bottom - top) * (b.income / (float) max);
                bar.setColor(incomeColor);
                canvas.drawRoundRect(cx - barW - 1, bottom - h, cx - 1, bottom, 4, 4, bar);
            }
            if (b.expense > 0) {
                float h = (bottom - top) * (b.expense / (float) max);
                bar.setColor(expenseColor);
                canvas.drawRoundRect(cx + 1, bottom - h, cx + barW + 1, bottom, 4, 4, bar);
            }
            String label = String.valueOf(b.month);
            if (persian) label = PlanningFormats.toPersianDigits(label);
            canvas.drawText(label, cx, axisY + ExpressiveUi.dp(getContext(), 16), text);
        }
    }
}

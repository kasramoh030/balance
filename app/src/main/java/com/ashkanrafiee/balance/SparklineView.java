package com.ashkanrafiee.balance;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

import java.math.BigInteger;

/**
 * The redesign's hero sparkline: a smoothed line with a soft gradient fill under it and a
 * dot at the latest point, all in the violet accent. Time always flows left to right here,
 * even in RTL layouts — the chart is a picture of time, not text — matching the web
 * prototype's SVG. Values are rials; only their shape is drawn.
 */
final class SparklineView extends View {
    private BigInteger[] values;
    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Shader fillShader;
    private int shaderHeight;
    private float drawProgress = 1f;
    private android.animation.ValueAnimator progressAnimator;
    private boolean animateOnAttach = true;

    /** First-entrance only: later re-renders show the finished chart immediately. */
    void setAnimateOnAttach(boolean animate) {
        animateOnAttach = animate;
        if (!animate) drawProgress = 1f;
    }

    SparklineView(Context context) {
        super(context);
        init();
    }

    SparklineView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        // The trend reads oldest-to-newest left-to-right in both directions.
        setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeCap(Paint.Cap.ROUND);
        linePaint.setStrokeJoin(Paint.Join.ROUND);
        fillPaint.setStyle(Paint.Style.FILL);
        dotPaint.setStyle(Paint.Style.FILL);
        setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    void setSeries(BigInteger[] series) {
        values = series == null || series.length < 2 ? null : series.clone();
        setVisibility(values == null ? View.GONE : View.VISIBLE);
        invalidate();
    }

    boolean hasSeries() {
        return values != null;
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (progressAnimator != null) progressAnimator.cancel();
        if (!animateOnAttach) { drawProgress = 1f; return; }
        drawProgress = 0f;
        progressAnimator = android.animation.ValueAnimator.ofFloat(0f, 1f);
        progressAnimator.setDuration(1700);
        progressAnimator.setStartDelay(180);
        progressAnimator.setInterpolator(new android.view.animation.PathInterpolator(0.4f, 0f, 0.2f, 1f));
        progressAnimator.addUpdateListener(a -> {
            drawProgress = (Float) a.getAnimatedValue();
            invalidate();
        });
        progressAnimator.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (progressAnimator != null) progressAnimator.cancel();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int desired = Math.round(64 * getResources().getDisplayMetrics().density);
        int height = resolveSize(desired, heightMeasureSpec);
        setMeasuredDimension(resolveSize(getSuggestedMinimumWidth(), widthMeasureSpec), height);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        super.onSizeChanged(w, h, oldW, oldH);
        if (h > 0 && h != shaderHeight) {
            shaderHeight = h;
            int violet = ThemeColorHelper.color(getContext(), R.color.purple);
            int faded = (violet & 0x00FFFFFF) | 0x00000000;
            int strong = (violet & 0x00FFFFFF) | 0x59000000;
            fillShader = new LinearGradient(0, 0, 0, h, strong, faded,
                Shader.TileMode.CLAMP);
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (values == null || getWidth() == 0 || getHeight() == 0) return;
        float density = getResources().getDisplayMetrics().density;
        int violet = ThemeColorHelper.color(getContext(), R.color.purple);
        linePaint.setColor(violet);
        linePaint.setStrokeWidth(2.5f * density);
        dotPaint.setColor(violet);
        if (fillShader != null) fillPaint.setShader(fillShader);
        else fillPaint.setColor(violet);

        BigInteger min = values[0];
        BigInteger max = values[0];
        for (BigInteger value : values) {
            if (value.compareTo(min) < 0) min = value;
            if (value.compareTo(max) > 0) max = value;
        }
        double span = max.subtract(min).doubleValue();

        float padX = 3 * density;
        float padTop = 6 * density;
        float padBottom = 6 * density;
        float usableW = Math.max(1, getWidth() - 2 * padX);
        float usableH = Math.max(1, getHeight() - padTop - padBottom);
        int n = values.length;
        float[] xs = new float[n];
        float[] ys = new float[n];
        for (int i = 0; i < n; i++) {
            xs[i] = padX + usableW * i / (n - 1);
            double norm = span == 0 ? 0.5 : values[i].subtract(min).doubleValue() / span;
            ys[i] = padTop + (float) (1.0 - norm) * usableH;
        }

        Path line = new Path();
        line.moveTo(xs[0], ys[0]);
        for (int i = 1; i < n - 1; i++) {
            float midX = (xs[i] + xs[i + 1]) / 2f;
            float midY = (ys[i] + ys[i + 1]) / 2f;
            line.quadTo(xs[i], ys[i], midX, midY);
        }
        line.lineTo(xs[n - 1], ys[n - 1]);

        canvas.save();
        if (drawProgress < 1f) canvas.clipRect(0, 0, getWidth() * drawProgress, getHeight());
        Path fill = new Path(line);
        fill.lineTo(xs[n - 1], getHeight());
        fill.lineTo(xs[0], getHeight());
        fill.close();
        canvas.drawPath(fill, fillPaint);
        canvas.drawPath(line, linePaint);
        float pop = drawProgress < .85f ? 0f
            : 1f + .45f * (float) Math.sin((drawProgress - .85f) / .15f * Math.PI);
        if (pop > 0f) canvas.drawCircle(xs[n - 1], ys[n - 1], 4 * density * pop, dotPaint);
        canvas.restore();
    }
}

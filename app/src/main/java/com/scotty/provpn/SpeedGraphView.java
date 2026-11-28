package com.scotty.provpn;

import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

/** Smooth live line graph with one or two series. */
public class SpeedGraphView extends View {
    private static final int N = 40;
    private final float[] a = new float[N];
    private final float[] b = new float[N];
    private int color1, color2;
    private boolean two, grid;
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path p = new Path();
    private final Path f = new Path();
    private Shader s1, s2;

    public SpeedGraphView(Context c) { this(c, null); }

    public SpeedGraphView(Context c, AttributeSet attrs) {
        super(c, attrs);
        TypedArray t = c.obtainStyledAttributes(attrs, R.styleable.SpeedGraphView);
        color1 = t.getColor(R.styleable.SpeedGraphView_sg_color1, Color.CYAN);
        color2 = t.getColor(R.styleable.SpeedGraphView_sg_color2, 0);
        two = t.hasValue(R.styleable.SpeedGraphView_sg_color2);
        grid = t.getBoolean(R.styleable.SpeedGraphView_sg_grid, false);
        t.recycle();
        float d = getResources().getDisplayMetrics().density;
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(2f * d);
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setStrokeJoin(Paint.Join.ROUND);
        fill.setStyle(Paint.Style.FILL);
        gridPaint.setStyle(Paint.Style.STROKE);
        gridPaint.setStrokeWidth(1f);
        gridPaint.setColor(Color.argb(40, 150, 160, 220));
    }

    /** Add a new sample (Mbps). The second value is ignored unless the view has two series. */
    public void push(float v1, float v2) {
        System.arraycopy(a, 1, a, 0, N - 1);
        System.arraycopy(b, 1, b, 0, N - 1);
        a[N - 1] = Math.max(0, v1);
        b[N - 1] = Math.max(0, v2);
        invalidate();
    }

    public void clear() {
        java.util.Arrays.fill(a, 0);
        java.util.Arrays.fill(b, 0);
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        s1 = new LinearGradient(0, 0, 0, h, (color1 & 0x00FFFFFF) | 0x66000000, color1 & 0x00FFFFFF, Shader.TileMode.CLAMP);
        s2 = new LinearGradient(0, 0, 0, h, (color2 & 0x00FFFFFF) | 0x55000000, color2 & 0x00FFFFFF, Shader.TileMode.CLAMP);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;
        if (grid) for (int i = 1; i < 4; i++) canvas.drawLine(0, h * i / 4f, w, h * i / 4f, gridPaint);
        float max = 1f;
        for (int i = 0; i < N; i++) {
            max = Math.max(max, a[i]);
            if (two) max = Math.max(max, b[i]);
        }
        max *= 1.15f;
        drawSeries(canvas, b, max, color2, s2, two);
        drawSeries(canvas, a, max, color1, s1, true);
    }

    private void drawSeries(Canvas canvas, float[] v, float max, int color, Shader shader, boolean enabled) {
        if (!enabled) return;
        int w = getWidth(), h = getHeight();
        float pad = line.getStrokeWidth();
        float step = (float) w / (N - 1);
        p.reset();
        f.reset();
        float px = 0, py = 0;
        for (int i = 0; i < N; i++) {
            float x = i * step;
            float y = h - pad - (v[i] / max) * (h - 2 * pad);
            if (i == 0) {
                p.moveTo(x, y);
                f.moveTo(x, h);
                f.lineTo(x, y);
            } else {
                float mx = (px + x) / 2f;
                p.cubicTo(mx, py, mx, y, x, y);
                f.cubicTo(mx, py, mx, y, x, y);
            }
            px = x;
            py = y;
        }
        f.lineTo(w, h);
        f.close();
        fill.setShader(shader);
        canvas.drawPath(f, fill);
        line.setColor(color);
        canvas.drawPath(p, line);
    }
}

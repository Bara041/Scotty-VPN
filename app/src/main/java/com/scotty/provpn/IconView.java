package com.scotty.provpn;

import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.View;

/** Draws one of the built-in vector icons (see Icons.java) in any colour. */
public class IconView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path drawn = new Path();
    private final Matrix matrix = new Matrix();
    private Path source = new Path();

    public IconView(Context c) { this(c, null); }

    public IconView(Context c, AttributeSet attrs) {
        super(c, attrs);
        TypedArray t = c.obtainStyledAttributes(attrs, R.styleable.IconView);
        String name = t.getString(R.styleable.IconView_iv_name);
        paint.setColor(t.getColor(R.styleable.IconView_iv_tint, Color.WHITE));
        t.recycle();
        paint.setStyle(Paint.Style.FILL);
        setIcon(name);
    }

    public void setIcon(String name) {
        source = name == null ? new Path() : Icons.get(name);
        rebuild();
        invalidate();
    }

    public void setTint(int color) {
        paint.setColor(color);
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        rebuild();
    }

    private void rebuild() {
        int w = getWidth() - getPaddingLeft() - getPaddingRight();
        int h = getHeight() - getPaddingTop() - getPaddingBottom();
        drawn.reset();
        if (w <= 0 || h <= 0) return;
        float s = Math.min(w, h) / 24f;
        matrix.reset();
        matrix.postScale(s, s);
        matrix.postTranslate(getPaddingLeft() + (w - 24 * s) / 2f, getPaddingTop() + (h - 24 * s) / 2f);
        source.transform(matrix, drawn);
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        int d = Math.round(24 * getResources().getDisplayMetrics().density);
        setMeasuredDimension(resolveSize(d, wSpec), resolveSize(d, hSpec));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        canvas.drawPath(drawn, paint);
    }
}

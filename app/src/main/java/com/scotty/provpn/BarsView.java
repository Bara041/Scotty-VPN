package com.scotty.provpn;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

import androidx.core.content.ContextCompat;

/** Simple bar chart (data used per day). */
public class BarsView extends View {
    private long[] values = new long[0];
    private String[] labels = new String[0];
    private final Paint bar = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();

    public BarsView(Context c) { this(c, null); }

    public BarsView(Context c, AttributeSet a) {
        super(c, a);
        text.setTextAlign(Paint.Align.CENTER);
    }

    public void setData(long[] v, String[] l) {
        values = v;
        labels = l;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int n = values.length;
        if (n == 0) return;
        float d = getResources().getDisplayMetrics().density;
        float w = getWidth(), h = getHeight();
        float padX = 14 * d, top = 24 * d, bottom = 24 * d;
        long max = 1;
        for (long v : values) max = Math.max(max, v);
        float slot = (w - 2 * padX) / n;
        float bw = slot * 0.5f;
        int c1 = ContextCompat.getColor(getContext(), R.color.accent_cyan);
        int c2 = ContextCompat.getColor(getContext(), R.color.accent_purple);
        int t2 = ContextCompat.getColor(getContext(), R.color.text2);
        int tx = ContextCompat.getColor(getContext(), R.color.text);
        bar.setShader(new LinearGradient(0, top, 0, h - bottom, c1, c2, Shader.TileMode.CLAMP));
        for (int i = 0; i < n; i++) {
            float cx = padX + slot * i + slot / 2f;
            float bh = Math.max(3 * d, (h - top - bottom) * values[i] / max);
            r.set(cx - bw / 2, h - bottom - bh, cx + bw / 2, h - bottom);
            canvas.drawRoundRect(r, 6 * d, 6 * d, bar);
            text.setTextSize(10 * d);
            text.setColor(i == n - 1 ? tx : t2);
            if (i < labels.length) canvas.drawText(labels[i], cx, h - 7 * d, text);
            if (values[i] > 0) {
                text.setTextSize(9 * d);
                text.setColor(t2);
                canvas.drawText(Net.bytes(values[i]), cx, h - bottom - bh - 5 * d, text);
            }
        }
    }
}

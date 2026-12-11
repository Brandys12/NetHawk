package com.wifiscan.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.View;

import java.util.Locale;

public class GraphView extends View {
    private volatile float[] data = new float[0];
    private volatile float min = 0f;
    private volatile float max = 100f;
    private volatile String title = "";
    private volatile String unit = "";
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

    public GraphView(Context c) {
        super(c);
        p.setTypeface(Typeface.MONOSPACE);
    }

    public void setData(float[] d, float mn, float mx, String t, String u) {
        data = d;
        min = mn;
        max = mx;
        title = t;
        unit = u;
        postInvalidate();
    }

    @Override
    protected void onDraw(Canvas cv) {
        Context c = getContext();
        cv.drawColor(Hx.BG);
        float w = getWidth();
        float h = getHeight();
        float l = Hx.dp(c, 34);
        float r = Hx.dp(c, 8);
        float t = Hx.dp(c, 24);
        float b = Hx.dp(c, 8);
        float mn = min;
        float mx = max;
        if (mx - mn < 0.001f) mx = mn + 1f;

        p.setTextSize(Hx.sp(c, 9));
        for (int i = 0; i <= 4; i++) {
            float y = t + (h - t - b) * i / 4f;
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1f);
            p.setColor(Hx.DIM);
            cv.drawLine(l, y, w - r, y, p);
            float v = mx - (mx - mn) * i / 4f;
            p.setStyle(Paint.Style.FILL);
            cv.drawText(String.valueOf(Math.round(v)), 2f, y + Hx.dp(c, 3), p);
        }
        p.setStyle(Paint.Style.FILL);
        p.setColor(Hx.CYAN);
        p.setTextSize(Hx.sp(c, 10));
        cv.drawText(title, l, t - Hx.dp(c, 8), p);

        float[] d = data;
        if (d.length < 2) {
            p.setColor(Hx.DIM);
            cv.drawText("waiting for data...", l + Hx.dp(c, 10), h / 2f, p);
            return;
        }
        Path line = new Path();
        float lastX = l;
        float lastY = h - b;
        for (int i = 0; i < d.length; i++) {
            float x = l + (w - l - r) * i / (float) (d.length - 1);
            float v = Math.max(mn, Math.min(mx, d[i]));
            float y = t + (h - t - b) * (1f - (v - mn) / (mx - mn));
            if (i == 0) line.moveTo(x, y);
            else line.lineTo(x, y);
            lastX = x;
            lastY = y;
        }
        Path fill = new Path(line);
        fill.lineTo(lastX, h - b);
        fill.lineTo(l, h - b);
        fill.close();
        p.setStyle(Paint.Style.FILL);
        p.setShader(new LinearGradient(0, t, 0, h - b,
                Color.argb(110, 0, 255, 65), Color.argb(0, 0, 255, 65), Shader.TileMode.CLAMP));
        cv.drawPath(fill, p);
        p.setShader(null);

        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Hx.dp(c, 2));
        p.setColor(Hx.GREEN);
        cv.drawPath(line, p);

        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.WHITE);
        cv.drawCircle(lastX, lastY, Hx.dp(c, 4), p);

        p.setColor(Hx.GREEN);
        p.setTextSize(Hx.sp(c, 14));
        String s = String.format(Locale.US, "%.0f %s", d[d.length - 1], unit);
        cv.drawText(s, w - r - p.measureText(s), t - Hx.dp(c, 6), p);
    }
}

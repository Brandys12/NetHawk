package com.wifiscan.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

public class ChannelView extends View {

    public static class Net {
        public int ch;
        public int rssi;
        public boolean mine;

        public Net(int ch, int rssi, boolean mine) {
            this.ch = ch;
            this.rssi = rssi;
            this.mine = mine;
        }
    }

    private static final int[] PAL = {0xFF00E5FF, 0xFFFFB000, 0xFFFF4DFF, 0xFF7CFF4D,
            0xFFFF6B6B, 0xFF4D9DFF, 0xFFFFF04D};
    private volatile List<Net> nets = new ArrayList<Net>();
    private volatile int best = 0;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

    public ChannelView(Context c) {
        super(c);
        p.setTypeface(Typeface.MONOSPACE);
    }

    public void setData(List<Net> n, int bestChannel) {
        nets = n;
        best = bestChannel;
        postInvalidate();
    }

    @Override
    protected void onDraw(Canvas cv) {
        Context c = getContext();
        cv.drawColor(Hx.BG);
        float w = getWidth();
        float h = getHeight();
        float l = Hx.dp(c, 8);
        float r = Hx.dp(c, 8);
        float t = Hx.dp(c, 24);
        float b = Hx.dp(c, 22);
        float unit = (w - l - r) / 16f;

        p.setTextSize(Hx.sp(c, 10));
        p.setStyle(Paint.Style.FILL);
        p.setColor(Hx.CYAN);
        cv.drawText("2.4GHz CHANNELS", l, t - Hx.dp(c, 8), p);
        if (best > 0) {
            p.setColor(Hx.GREEN);
            String s = "BEST: ch " + best;
            cv.drawText(s, w - r - p.measureText(s), t - Hx.dp(c, 8), p);
        }

        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1f);
        p.setColor(Hx.DIM);
        for (int i = 0; i <= 3; i++) {
            float y = t + (h - t - b) * i / 3f;
            cv.drawLine(l, y, w - r, y, p);
        }

        List<Net> list = nets;
        float base = h - b;
        for (int i = 0; i < list.size(); i++) {
            Net n = list.get(i);
            float x0 = l + (n.ch - 2 + 1) * unit;
            float x1 = l + (n.ch + 2 + 1) * unit;
            float xm = l + (n.ch + 1) * unit;
            float frac = Math.max(0f, Math.min(1f, (n.rssi + 100f) / 70f));
            float yTop = base - (base - t) * frac;
            Path path = new Path();
            path.moveTo(x0, base);
            path.quadTo(xm, 2f * yTop - base, x1, base);
            path.close();
            int col = n.mine ? Hx.GREEN : PAL[i % PAL.length];
            p.setStyle(Paint.Style.FILL);
            p.setColor(col);
            p.setAlpha(n.mine ? 90 : 55);
            cv.drawPath(path, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(n.mine ? Hx.dp(c, 2.5f) : Hx.dp(c, 1.2f));
            p.setColor(col);
            p.setAlpha(230);
            cv.drawPath(path, p);
        }
        p.setAlpha(255);

        p.setStyle(Paint.Style.FILL);
        p.setTextSize(Hx.sp(c, 9));
        for (int ch = 1; ch <= 13; ch++) {
            float x = l + (ch + 1) * unit;
            boolean isBest = ch == best;
            p.setColor(isBest ? Hx.GREEN : Hx.DIM);
            String s = String.valueOf(ch);
            cv.drawText(s, x - p.measureText(s) / 2f, h - Hx.dp(c, 6), p);
            if (isBest) {
                Path tri = new Path();
                tri.moveTo(x, base + Hx.dp(c, 2));
                tri.lineTo(x - Hx.dp(c, 4), base + Hx.dp(c, 9));
                tri.lineTo(x + Hx.dp(c, 4), base + Hx.dp(c, 9));
                tri.close();
                cv.drawPath(tri, p);
            }
        }
    }
}

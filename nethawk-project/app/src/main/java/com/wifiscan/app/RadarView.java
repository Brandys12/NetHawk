package com.wifiscan.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

public class RadarView extends View {

    public static class Blip {
        public String label = "";
        public double dist = 10;
        public float angle = 0f;
        public int color = Hx.GREEN;
        public boolean strong = false;
    }

    private volatile List<Blip> blips = new ArrayList<Blip>();
    private float sweep = 0f;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            sweep += 0.06f;
            if (sweep > 6.2831853f) sweep -= 6.2831853f;
            if (getVisibility() == View.VISIBLE) invalidate();
            postDelayed(this, 40);
        }
    };

    public RadarView(Context c) {
        super(c);
        p.setTypeface(Typeface.MONOSPACE);
    }

    public void setBlips(List<Blip> b) {
        blips = b;
        postInvalidate();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        post(tick);
    }

    @Override
    protected void onDetachedFromWindow() {
        removeCallbacks(tick);
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas cv) {
        Context c = getContext();
        cv.drawColor(Hx.BG);
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        float R = Math.min(cx, cy) - Hx.dp(c, 6);

        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.5f);
        p.setColor(Hx.DIM);
        for (int i = 1; i <= 4; i++) cv.drawCircle(cx, cy, R * i / 4f, p);
        cv.drawLine(cx - R, cy, cx + R, cy, p);
        cv.drawLine(cx, cy - R, cx, cy + R, p);

        p.setStyle(Paint.Style.FILL);
        p.setTextSize(Hx.sp(c, 8));
        p.setColor(Hx.DIM);
        String[] rl = {"2m", "6m", "18m", "50m"};
        for (int i = 0; i < 4; i++) {
            float x = cx + R * (i + 1) / 4f - p.measureText(rl[i]) - 2f;
            cv.drawText(rl[i], x, cy - 3f, p);
        }

        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(3f);
        for (int i = 0; i < 36; i++) {
            float a = sweep - i * 0.03f;
            int alpha = (int) (120 * (1f - i / 36f));
            p.setColor(Color.argb(alpha, 0, 255, 65));
            cv.drawLine(cx, cy, cx + R * (float) Math.cos(a), cy + R * (float) Math.sin(a), p);
        }

        List<Blip> list = blips;
        p.setStyle(Paint.Style.FILL);
        for (Blip b : list) {
            double f = Math.log(1.0 + Math.min(b.dist, 50.0)) / Math.log(51.0);
            float x = cx + (float) (R * f * Math.cos(b.angle));
            float y = cy + (float) (R * f * Math.sin(b.angle));
            float diff = (sweep - b.angle) % 6.2831853f;
            if (diff < 0) diff += 6.2831853f;
            float glow = Math.max(0.25f, 1f - diff / 6.2831853f);
            p.setColor(b.color);
            p.setAlpha((int) (255 * glow));
            cv.drawCircle(x, y, Hx.dp(c, b.strong ? 5f : 3.5f), p);
            p.setAlpha(255);
            if (b.strong) {
                p.setColor(Color.WHITE);
                p.setTextSize(Hx.sp(c, 9));
                cv.drawText(b.label, x + Hx.dp(c, 7), y + Hx.dp(c, 3), p);
            }
        }
        p.setColor(Hx.CYAN);
        cv.drawCircle(cx, cy, Hx.dp(c, 4), p);
    }
}

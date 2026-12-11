package com.wifiscan.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class RadarView extends View {

    public static class Blip {
        public String label = "";
        public String info = "";
        public double dist = 10;
        public float angle = 0f;
        public int color = Hx.GREEN;
        public boolean strong = false;
        public float x = -1000f;
        public float y = -1000f;
    }

    public interface OnBlipListener {
        void onBlip(Blip b);
    }

    private volatile List<Blip> blips = new ArrayList<Blip>();
    private float sweep = 0f;
    private float zoom = 1f;
    private float fitZoom = 1f;
    private OnBlipListener listener;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final ScaleGestureDetector scaler;
    private final GestureDetector taps;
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
        scaler = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScale(ScaleGestureDetector d) {
                zoom = Math.max(0.5f, Math.min(40f, zoom * d.getScaleFactor()));
                invalidate();
                return true;
            }
        });
        taps = new GestureDetector(c, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(MotionEvent e) {
                return true;
            }

            @Override
            public boolean onDoubleTap(MotionEvent e) {
                zoom = fitZoom;
                invalidate();
                return true;
            }

            @Override
            public boolean onSingleTapUp(MotionEvent e) {
                hit(e.getX(), e.getY());
                return true;
            }
        });
    }

    public void setOnBlipListener(OnBlipListener l) {
        listener = l;
    }

    public void updateBlips(List<Blip> b) {
        blips = b;
        postInvalidate();
    }

    public void setBlips(List<Blip> b) {
        blips = b;
        double max = 5;
        for (Blip x : b) max = Math.max(max, x.dist);
        double range = max * 1.15;
        fitZoom = (float) Math.max(0.5, Math.min(40.0, 50.0 / range));
        zoom = fitZoom;
        postInvalidate();
    }

    public void zoomIn() {
        zoom = Math.min(40f, zoom * 1.5f);
        invalidate();
    }

    public void zoomOut() {
        zoom = Math.max(0.5f, zoom / 1.5f);
        invalidate();
    }

    private void hit(float tx, float ty) {
        Blip best = null;
        float bd = Hx.dp(getContext(), 28);
        for (Blip b : blips) {
            float d = (float) Math.hypot(b.x - tx, b.y - ty);
            if (d < bd) {
                bd = d;
                best = b;
            }
        }
        if (best != null && listener != null) listener.onBlip(best);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
        scaler.onTouchEvent(e);
        taps.onTouchEvent(e);
        return true;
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

    public static volatile boolean feet = false;

    private static String fmt(double m) {
        if (feet) return String.format(Locale.US, "%.0fft", m * 3.281);
        if (m < 10) return String.format(Locale.US, "%.1fm", m);
        return String.format(Locale.US, "%.0fm", m);
    }

    @Override
    protected void onDraw(Canvas cv) {
        Context c = getContext();
        cv.drawColor(Hx.BG);
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        float R = Math.min(cx, cy) - Hx.dp(c, 6);
        double range = 50.0 / zoom;

        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.5f);
        p.setColor(Hx.DIM);
        for (int i = 1; i <= 4; i++) cv.drawCircle(cx, cy, R * i / 4f, p);
        cv.drawLine(cx - R, cy, cx + R, cy, p);
        cv.drawLine(cx, cy - R, cx, cy + R, p);

        p.setStyle(Paint.Style.FILL);
        p.setTextSize(Hx.sp(c, 8));
        p.setColor(Hx.DIM);
        for (int i = 1; i <= 4; i++) {
            double f = i / 4.0;
            String s = fmt(range * f * f);
            cv.drawText(s, cx + R * i / 4f - p.measureText(s) - 2f, cy - 3f, p);
        }
        String zs = String.format(Locale.US, "zoom %.1fx", zoom);
        cv.drawText(zs, Hx.dp(c, 6), getHeight() - Hx.dp(c, 6), p);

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
            boolean outside = b.dist > range;
            double f = Math.sqrt(Math.min(b.dist, range) / range);
            float x = cx + (float) (R * f * Math.cos(b.angle));
            float y = cy + (float) (R * f * Math.sin(b.angle));
            b.x = x;
            b.y = y;
            float diff = (sweep - b.angle) % 6.2831853f;
            if (diff < 0) diff += 6.2831853f;
            float glow = Math.max(0.3f, 1f - diff / 6.2831853f);
            p.setColor(b.color);
            p.setAlpha((int) (255 * glow * (outside ? 0.45f : 1f)));
            cv.drawCircle(x, y, Hx.dp(c, b.strong ? 5f : 3.5f), p);
            p.setAlpha(255);
            if (!outside && (b.strong || zoom >= 2.5f)) {
                p.setColor(Color.WHITE);
                p.setTextSize(Hx.sp(c, 9));
                cv.drawText(b.label, x + Hx.dp(c, 7), y + Hx.dp(c, 3), p);
            }
        }
        p.setColor(Hx.CYAN);
        cv.drawCircle(cx, cy, Hx.dp(c, 4), p);
    }
}

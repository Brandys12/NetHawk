package com.wifiscan.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.View;

import java.util.Random;

public class MatrixView extends View {
    private final Paint p = new Paint();
    private final Random rnd = new Random();
    private int[] drops;
    private final float size;
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            invalidate();
            postDelayed(this, 60);
        }
    };

    public MatrixView(Context c) {
        super(c);
        size = Hx.dp(c, 11);
        p.setTypeface(Typeface.MONOSPACE);
        p.setTextSize(size);
        p.setAntiAlias(true);
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        drops = new int[(int) (w / size) + 1];
        for (int i = 0; i < drops.length; i++) drops[i] = -rnd.nextInt(20);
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
        cv.drawColor(Hx.BG);
        if (drops == null) return;
        int rows = (int) (getHeight() / size) + 1;
        String chars = "01ABCDEF$#%&@*<>";
        for (int c = 0; c < drops.length; c++) {
            for (int t = 0; t < 8; t++) {
                int row = drops[c] - t;
                if (row < 0 || row >= rows) continue;
                p.setColor(t == 0 ? Color.WHITE : Color.argb(Math.max(25, 200 - t * 26), 0, 255, 65));
                cv.drawText(String.valueOf(chars.charAt(rnd.nextInt(chars.length()))),
                        c * size, (row + 1) * size, p);
            }
            drops[c]++;
            if (drops[c] - 8 > rows) drops[c] = -rnd.nextInt(15);
        }
    }
}

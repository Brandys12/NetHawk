package com.wifiscan.app;

import android.content.Context;

public final class Hx {
    public static final int BG = 0xFF040806;
    public static final int PANEL = 0xFF0A170D;
    public static final int GREEN = 0xFF00FF41;
    public static final int CYAN = 0xFF00E5FF;
    public static final int AMBER = 0xFFFFB000;
    public static final int RED = 0xFFFF4545;
    public static final int DIM = 0xFF1F5A2C;
    public static final int TEXT = 0xFFB8FFC8;

    private Hx() {
    }

    public static float dp(Context c, float v) {
        return v * c.getResources().getDisplayMetrics().density;
    }

    public static float sp(Context c, float v) {
        return v * c.getResources().getDisplayMetrics().scaledDensity;
    }
}

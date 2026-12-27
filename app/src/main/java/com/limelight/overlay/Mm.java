package com.limelight.overlay;

import android.util.DisplayMetrics;

/** Real sizes on the glass, so a key is as wide as a finger on a phone and on a tablet alike. */
final class Mm {
    /** Pixels per millimetre. */
    float x, y;

    Mm(DisplayMetrics metrics) {
        read(metrics, 1);
    }

    /** The correction is what measuring the screen with a card has shown, 1 if the device tells the truth. */
    void read(DisplayMetrics metrics, float correction) {
        x = dpi(metrics.xdpi, metrics.densityDpi) / 25.4f * correction;
        y = dpi(metrics.ydpi, metrics.densityDpi) / 25.4f * correction;
    }

    /** Some devices report a made-up panel density; the system density is a fair stand-in. */
    static float dpi(float panel, float system) {
        return panel >= system * 0.55f && panel <= system * 1.6f ? panel : system;
    }

    int w(float mm) {
        return Math.round(mm * x);
    }

    int h(float mm) {
        return Math.round(mm * y);
    }
}

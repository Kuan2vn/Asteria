package com.limelight.overlay;

import android.graphics.RectF;

import java.util.ArrayList;
import java.util.List;

/** The room for the buttons in millimetres, and how the device is held. */
final class Area {
    final float width, height;
    /** Size of the buttons on this device, 1 for the usual one. */
    float size = 1;
    /** Where the thumbs rest: from their side edge and from the bottom. Null until someone has shown it. */
    float[] left, right;
    /** Camera holes in the screen. */
    final List<RectF> holes = new ArrayList<>();

    Area(float width, float height) {
        this.width = width;
        this.height = height;
    }

    boolean isUpright() {
        return height > width;
    }
}

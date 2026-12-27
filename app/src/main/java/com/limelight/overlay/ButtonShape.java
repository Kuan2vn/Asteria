package com.limelight.overlay;

import static com.limelight.overlay.InputCodes.*;

import android.graphics.Path;
import android.graphics.RectF;

/** Outlines of the buttons. The names are stored in layouts, so they must not change. */
final class ButtonShape {
    static final String ROUND = "round", SOFT = "soft", PILL = "pill", SQUARE = "square", SHOULDER = "shoulder",
            HEXAGON = "hexagon", DIAMOND = "diamond", HIDDEN = "hidden";
    /** Looks of a d-pad besides the plain cross. */
    static final String ARROWS = "arrows", DISC = "disc";

    /** What can be picked. The first one leaves the choice to the theme. */
    static final String[] BUTTONS = {"", ROUND, SOFT, PILL, SQUARE, SHOULDER, HEXAGON, DIAMOND, HIDDEN};
    static final String[] DPADS = {"", ARROWS, DISC, HIDDEN};
    static final String[] STICKS = {"", HIDDEN};

    private ButtonShape() {
    }

    static boolean isFace(int code) {
        return code >= PAD_A && code <= PAD_Y;
    }

    /** The shape to draw, never empty. */
    static String of(String own, String shared, int code, float width, float height) {
        if (!own.isEmpty()) return own;
        boolean wide = width > height * 1.25f, shoulder = wide && code >= PAD_LB && code <= PAD_RT;
        if (!shared.isEmpty()) return shared.equals(ROUND) && wide ? shoulder ? SHOULDER : PILL : shared;
        if (isFace(code) || code == PAD_L3 || code == PAD_R3 || code == PAD_GUIDE) return ROUND;
        return shoulder ? SHOULDER : SOFT;
    }

    /** Fingers on the empty corners around a round button are not for it. */
    static boolean covers(String shape, float width, float height, float x, float y) {
        if (!shape.equals(ROUND) && !shape.equals(DIAMOND) && !shape.equals(HEXAGON)) return true;
        // A little more than what is drawn, because fingers miss
        return Math.hypot(x - width / 2, y - height / 2) < Math.min(width, height) * 0.56f;
    }

    /** Makes the area as small as the shape needs it. */
    static void fit(String shape, RectF r) {
        if (shape.equals(ROUND) || shape.equals(DIAMOND) || shape.equals(HEXAGON)) {
            float half = Math.min(r.width(), r.height()) / 2, x = r.centerX(), y = r.centerY();
            r.set(x - half, y - half, x + half, y + half);
        }
    }

    /** The corner is for shapes that take it from the theme. */
    static void outline(Path path, String shape, RectF r, float corner, boolean right) {
        path.reset();
        float w = r.width(), h = r.height(), small = Math.min(w, h);
        switch (shape) {
            case ROUND:
            case PILL:
                path.addRoundRect(r, small / 2, small / 2, Path.Direction.CW);
                break;
            case SQUARE:
                path.addRoundRect(r, small * 0.08f, small * 0.08f, Path.Direction.CW);
                break;
            case SHOULDER:
                // High and round on the outer side, like the back of a gamepad
                float outer = small * 0.72f, inner = small * 0.3f, low = small * 0.2f;
                path.addRoundRect(r, right ? new float[]{inner, inner, outer, outer, low, low, low, low} :
                        new float[]{outer, outer, inner, inner, low, low, low, low}, Path.Direction.CW);
                break;
            case DIAMOND:
                polygon(path, r, small * 0.16f, 0.5f, 0, 1, 0.5f, 0.5f, 1, 0, 0.5f);
                break;
            case HEXAGON:
                polygon(path, r, small * 0.13f, 0.25f, 0.067f, 0.75f, 0.067f, 1, 0.5f, 0.75f, 0.933f, 0.25f, 0.933f, 0, 0.5f);
                break;
            default:
                path.addRoundRect(r, corner, corner, Path.Direction.CW);
        }
    }

    /** Points are shares of the area; the corners are rounded. */
    private static void polygon(Path path, RectF r, float round, float... points) {
        int count = points.length / 2;
        for (int i = 0; i < count; i++) {
            float x = r.left + points[2 * i] * r.width(), y = r.top + points[2 * i + 1] * r.height();
            int before = (i + count - 1) % count, after = (i + 1) % count;
            float bx = r.left + points[2 * before] * r.width() - x, by = r.top + points[2 * before + 1] * r.height() - y;
            float ax = r.left + points[2 * after] * r.width() - x, ay = r.top + points[2 * after + 1] * r.height() - y;
            float b = round / (float) Math.hypot(bx, by), a = round / (float) Math.hypot(ax, ay);
            if (i == 0) path.moveTo(x + bx * b, y + by * b);
            else path.lineTo(x + bx * b, y + by * b);
            path.quadTo(x, y, x + ax * a, y + ay * a);
        }
        path.close();
    }
}

package com.limelight.overlay;

import static com.limelight.overlay.InputCodes.*;
import static com.limelight.overlay.OverlayItem.*;
import static com.limelight.overlay.OverlayItem.PAD_LEFT;
import static com.limelight.overlay.OverlayItem.PAD_RIGHT;

import java.util.List;

/**
 * Arrangements for kinds of games. A copy of a real gamepad is hard to play on glass, so these follow what the players of
 * Better xCloud share for touch: everything lies in a ring around the resting thumb, the shoulder buttons come down to
 * it, firing and aiming are one finger, and pushing the stick beyond its rim runs.
 */
final class LayoutPresets {
    /** Center of a ring from the corner of the screen, and how far its buttons are from there, in face buttons. */
    private static final float CENTER = 2.55f, RING = 1.88f;

    private final List<OverlayItem> items;
    private final float u, low;

    private LayoutPresets(List<OverlayItem> items, float u, float low) {
        this.items = items;
        this.u = u;
        this.low = low;
    }

    static void fill(OverlayLayout layout, int template, float u, float low) {
        LayoutPresets p = new LayoutPresets(layout.items, u, low);
        if (template != OverlayLayout.PSP) layout.shape = ButtonShape.ROUND;
        switch (template) {
            case OverlayLayout.SHOOTER: p.shooter(); break;
            case OverlayLayout.ACTION: p.action(layout.landscapeWidth / u); break;
            case OverlayLayout.CLAW: p.claw(); p.liftMiddle(layout); break;
            case OverlayLayout.RACING: p.racing(); break;
            case OverlayLayout.FIGHTING: p.fighting(); layout.dpad = ButtonShape.DISC; break;
            case OverlayLayout.PSP: p.psp(); layout.dpad = ButtonShape.ARROWS; break;
        }
    }

    private void shooter() {
        moving(PAD_L3);
        right(control(STICK, PAD_RIGHT), 0, 0, 2.4f);
        right(button(PAD_RB).drag(PAD_RIGHT), 1, RING, 1.1f);
        right(button(PAD_B), 2, RING, 1.1f);
        right(button(PAD_A), 3, RING, 1.1f);
        right(button(PAD_X), 4, RING, 1.1f);
        right(button(PAD_RT).drag(PAD_RIGHT), 5.5f, 2.3f, 1.65f);
        right(button(PAD_Y), 7, RING, 1.1f);
        right(button(PAD_R3), 8, RING, 1.05f);
        corner();
    }

    private void action(float width) {
        // The camera turns with a finger anywhere between the two rings. Below the buttons, so they keep their touches.
        float from = CENTER + 2.6f, room = Math.max(2.2f, Math.min(4.6f, width - from - 6.2f));
        OverlayItem camera = control(STICK, PAD_RIGHT).shape(ButtonShape.HIDDEN).at(1, 1, -(from + room / 2) * u, low - 2.6f * u, room * u, 4.6f * u);
        camera.free = true;
        items.add(camera);
        moving(PAD_L3);
        right(button(PAD_RB).drag(PAD_RIGHT), 0, 0, 2.1f);
        right(button(PAD_RT).drag(PAD_RIGHT), 1, RING, 1.1f);
        right(button(PAD_Y), 2, RING, 1.1f);
        right(button(PAD_X), 3, RING, 1.1f);
        right(button(PAD_A), 4, RING, 1.1f);
        right(button(PAD_B), 5.2f, RING + 0.1f, 1.25f);
        right(button(PAD_R3), 8, RING, 1.05f);
        corner();
    }

    /** The shoulder buttons are for the index fingers, above the thumbs. */
    private void claw() {
        left(control(STICK, PAD_LEFT).push(PAD_L3), 0, 0, 2.4f);
        left(control(DPAD, PAD_DPAD), 3, 2.6f, 1.9f);
        right(control(STICK, PAD_RIGHT), 0, 0, 2.4f);
        right(button(PAD_R3), 1, RING, 1);
        right(button(PAD_B), 2, RING, 1.1f);
        right(button(PAD_A), 4, RING, 1.1f);
        right(button(PAD_X), 5.5f, RING + 0.1f, 1.2f);
        right(button(PAD_Y), 7, RING, 1.1f);
        float high = low - 6.35f * u;
        items.add(button(PAD_LT).at(0, 1, 1.45f * u, high, 2.4f * u, 1.2f * u));
        items.add(button(PAD_LB).at(0, 1, 3.8f * u, high, 2 * u, 1.2f * u));
        items.add(button(PAD_RT).at(1, 1, -1.45f * u, high, 2.4f * u, 1.2f * u));
        items.add(button(PAD_RB).at(1, 1, -3.8f * u, high, 2 * u, 1.2f * u));
        middle(0, 0.6f);
    }

    private void racing() {
        moving(0);
        // A finger can slide from one pedal to the other
        right(button(PAD_RT), 0, 0, 2.3f);
        right(button(PAD_LT), 5.5f, 2.3f, 1.65f);
        right(button(PAD_RB), 1, RING, 1.1f);
        right(button(PAD_A), 2, RING, 1.1f);
        right(button(PAD_X), 3, RING, 1.1f);
        right(button(PAD_B), 4, RING, 1.1f);
        right(button(PAD_Y), 7, RING, 1.1f);
        right(button(PAD_R3), 8, RING, 1.05f);
        corner();
    }

    /** Six buttons in two rows like an arcade stick, with the pairs that need two fingers above them. */
    private void fighting() {
        items.add(control(DPAD, PAD_DPAD).at(0, 1, 2.35f * u, low - 2.5f * u, 4 * u, 4 * u));
        int[][] rows = {{PAD_A, PAD_B, PAD_RT}, {PAD_X, PAD_Y, PAD_RB}};
        float[] x = {4.1f, 2.6f, 1.1f}, y = {1.05f, 1.4f, 1.25f};
        for (int row = 0; row < 2; row++) {
            for (int i = 0; i < 3; i++) {
                items.add(button(rows[row][i]).at(1, 1, -x[i] * u, low - (y[i] + 1.5f * row) * u, 1.4f * u, 1.4f * u));
            }
        }
        Integer[][] pairs = {{PAD_X, PAD_A}, {PAD_Y, PAD_B}, {PAD_RB, PAD_RT}};
        for (int i = 0; i < 3; i++) {
            items.add(button(pairs[i]).at(1, 1, -x[i] * u, low - (y[i] + 2.75f) * u, 1.35f * u, 0.8f * u));
        }
        items.add(button(PAD_LB).at(0, 1, 1.35f * u, low - 5.3f * u, 1.9f * u, 0.95f * u));
        items.add(button(PAD_LT).at(0, 1, 3.45f * u, low - 5.3f * u, 1.9f * u, 0.95f * u));
        middle(0, 0.6f);
    }

    private void psp() {
        items.add(control(DPAD, PAD_DPAD).at(0, 1, 1.95f * u, low - 4.35f * u, 2.9f * u, 2.9f * u));
        items.add(control(STICK, PAD_LEFT).at(0, 1, 2.6f * u, low - 1.4f * u, 2.4f * u, 2.4f * u));
        int[] faces = {PAD_A, PAD_B, PAD_X, PAD_Y};
        float[][] at = {{2.45f, 2}, {1.15f, 3.3f}, {3.75f, 3.3f}, {2.45f, 4.6f}};
        for (int i = 0; i < 4; i++) {
            items.add(button(faces[i]).at(1, 1, -at[i][0] * u, low - at[i][1] * u, 1.3f * u, 1.3f * u));
        }
        items.add(button(PAD_LB).at(0, 1, 1.75f * u, low - 6.5f * u, 2.8f * u, 1.05f * u));
        items.add(button(PAD_RB).at(1, 1, -1.75f * u, low - 6.5f * u, 2.8f * u, 1.05f * u));
        items.add(button(PAD_BACK).at(0.5f, 1, -0.85f * u, -0.55f * u, 1.45f * u, 0.7f * u));
        items.add(button(PAD_START).at(0.5f, 1, 0.85f * u, -0.55f * u, 1.45f * u, 0.7f * u));
    }

    /** The left thumb runs, and can block or aim meanwhile: the shoulder buttons there move the stick too. */
    private void moving(int beyondRim) {
        left(control(STICK, PAD_LEFT).push(beyondRim), 0, 0, 2.4f);
        left(control(DPAD, PAD_DPAD), 3, 2.6f, 1.9f);
        if (beyondRim != 0) left(button(PAD_LT).drag(PAD_LEFT), 7, RING, 1.1f);
        left(button(PAD_LB).drag(PAD_LEFT), 8, RING, 1.1f);
    }

    private void corner() {
        items.add(button(PAD_START).at(1, 0, -0.95f * u, 0.7f * u, 1.35f * u, 0.7f * u));
        items.add(button(PAD_BACK).at(1, 0, -2.45f * u, 0.7f * u, 1.35f * u, 0.7f * u));
        items.add(button(PAD_GUIDE).at(1, 0, -3.7f * u, 0.7f * u, 0.8f * u, 0.8f * u));
    }

    private void middle(float x, float y) {
        items.add(button(PAD_BACK).at(0.5f, 0, (x - 1.25f) * u, y * u, 1.35f * u, 0.7f * u));
        items.add(button(PAD_GUIDE).at(0.5f, 0, x * u, y * u, 0.8f * u, 0.8f * u));
        items.add(button(PAD_START).at(0.5f, 0, (x + 1.25f) * u, y * u, 1.35f * u, 0.7f * u));
    }

    /** Held upright, the shoulder buttons of both sides come close, so the last three go above them. */
    private void liftMiddle(OverlayLayout layout) {
        layout.portraitWidth = layout.landscapeHeight;
        layout.portraitHeight = layout.landscapeWidth;
        float scale = Math.min(1, layout.portraitWidth / (layout.landscapeWidth * 0.8f));
        for (OverlayItem item : items.subList(items.size() - 3, items.size())) {
            Placement p = item.landscape;
            item.portrait = new Placement(0.5f, 1, p.dx * scale, Math.min(p.dy - layout.landscapeHeight, low - 7.6f * u) * scale, p.width * scale, p.height * scale);
        }
    }

    private void left(OverlayItem item, float slot, float away, float size) {
        ring(item, 0, CENTER, slot, away, size);
    }

    private void right(OverlayItem item, float slot, float away, float size) {
        ring(item, 1, -CENTER, slot, away, size);
    }

    /** Eight slots go round clockwise, the first one right of the top. */
    private void ring(OverlayItem item, float edge, float center, float slot, float away, float size) {
        double angle = Math.toRadians(22.5 + 45 * (slot - 1));
        float x = center + away * (float) Math.sin(angle), y = -CENTER - away * (float) Math.cos(angle);
        items.add(item.at(edge, 1, x * u, low + y * u, size * u, size * u));
    }
}

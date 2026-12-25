package com.limelight;

import android.view.MotionEvent;

/**
 * Notices a tap with three or four fingers on the picture. All fingers have to come down together, stay
 * where they are and go up soon, so that a thumb resting on the screen plus two quick taps in a game, or
 * a swipe of the phone itself, is not taken for one.
 */
final class FingerTap {
    /** From the first finger to the last one coming down. */
    static final int TOGETHER_MS = 160;
    /** From the first finger coming down to the first one going up. */
    static final int TAP_MS = 350;

    private final float slop;
    private final float[] x = new float[5], y = new float[5];
    private int most;
    private boolean spoiled;
    private boolean swallowing;

    FingerTap(float slop) {
        this.slop = slop;
    }

    /** Returns 3 or 4 when such a tap was just completed, else 0. */
    int read(MotionEvent event) {
        long age = event.getEventTime() - event.getDownTime();
        int index = event.getActionIndex();
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                most = 0;
                spoiled = swallowing = false;
                down(event, index);
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
                if (age > TOGETHER_MS) spoiled = true;
                down(event, index);
                break;
            case MotionEvent.ACTION_MOVE:
                for (int i = 0; i < event.getPointerCount(); i++) check(event, i);
                break;
            case MotionEvent.ACTION_POINTER_UP:
                check(event, index);
                boolean tap = !spoiled && age <= TAP_MS && (event.getFlags() & MotionEvent.FLAG_CANCELED) == 0;
                // One is enough, and a finger that comes back does not make a second one
                spoiled = true;
                if (tap && (most == 3 || most == 4)) return most;
                break;
            case MotionEvent.ACTION_CANCEL:
                spoiled = true;
                break;
        }
        return 0;
    }

    /** The rest of this touch, until all fingers are up, is not for the PC. */
    void swallow() {
        swallowing = true;
    }

    boolean isSwallowing() {
        return swallowing;
    }

    private void down(MotionEvent event, int index) {
        int id = event.getPointerId(index);
        most = Math.max(most, event.getPointerCount());
        if (id >= x.length) {
            spoiled = true;
            return;
        }
        x[id] = event.getX(index);
        y[id] = event.getY(index);
    }

    private void check(MotionEvent event, int index) {
        int id = event.getPointerId(index);
        if (id >= x.length || Math.hypot(event.getX(index) - x[id], event.getY(index) - y[id]) > slop) spoiled = true;
    }
}

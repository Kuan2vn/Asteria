package com.limelight;

import android.content.Context;
import android.graphics.RectF;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.ViewConfiguration;

import com.limelight.overlay.OverlayManager;

import java.util.Arrays;

/**
 * Every touch of a screen with the stream or its controls comes through here first. It sees all fingers at once,
 * which no single view does: those on the picture, on the black bars beside it and on the controls.
 */
public final class TouchGate {
    public interface Screen {
        /** On to the views. */
        boolean pass(MotionEvent event);

        /** Null when there are none. */
        OverlayManager controls();

        /** What a tap with so many fingers does, or null for nothing. */
        Runnable onTap(int fingers);
    }

    /** Fingers that land beside the touchpad within this time and distance were meant for it. */
    private static final int JOIN_MS = 250;
    private static final float JOIN_MM = 12;

    private final Screen screen;
    private final FingerTap tap;
    private final FingerRescue rescue;
    private boolean swallowing, result;
    private RectF pad;
    private final float[] shiftX = new float[32], shiftY = new float[32];
    private boolean shifted;
    private StringBuilder trace;

    public TouchGate(Context context, Screen screen) {
        this.screen = screen;
        int slop = 3 * ViewConfiguration.get(context).getScaledTouchSlop();
        tap = new FingerTap(slop);
        rescue = new FingerRescue(slop, this::handle);
    }

    /** To be called instead of the dispatchTouchEvent of the activity. */
    public boolean dispatch(MotionEvent event) {
        if ((event.getSource() & InputDevice.SOURCE_TOUCHSCREEN) != InputDevice.SOURCE_TOUCHSCREEN ||
                event.getToolType(0) != MotionEvent.TOOL_TYPE_FINGER) {
            return screen.pass(event);
        }
        if (trace != null) note(event);
        result = true;
        rescue.read(event);
        return result;
    }

    /** Whether the phone keeps three-finger touches for itself, as far as seen until now. */
    public boolean isSystemInTheWay() {
        return rescue.rescued() > 0;
    }

    private void handle(MotionEvent event) {
        int action = event.getActionMasked(), index = event.getActionIndex();
        OverlayManager controls = screen.controls();
        if (action == MotionEvent.ACTION_DOWN) swallowing = false;
        int fingers = tap.read(event);
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) {
            if (controls != null && controls.isControlAt(event.getX(index), event.getY(index))) tap.spoil();
        }
        if (swallowing) return;
        Runnable run = fingers == 0 ? null : screen.onTap(fingers);
        if (run != null) {
            // The PC and the views already saw the fingers come down
            MotionEvent cancel = MotionEvent.obtain(event);
            cancel.setAction(MotionEvent.ACTION_CANCEL);
            screen.pass(cancel);
            cancel.recycle();
            swallowing = true;
            run.run();
            return;
        }
        if (controls != null) pull(controls, event, action, index);
        if (!shifted) {
            result = screen.pass(event);
            return;
        }
        MotionEvent moved = shift(event);
        result = screen.pass(moved);
        moved.recycle();
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) shifted = false;
    }

    /** A touchpad on a phone is hardly wider than three fingers, so one of them often lands beside it. */
    private void pull(OverlayManager controls, MotionEvent event, int action, int index) {
        float x = event.getX(index), y = event.getY(index);
        if (action == MotionEvent.ACTION_DOWN) {
            shifted = false;
            Arrays.fill(shiftX, 0);
            Arrays.fill(shiftY, 0);
            pad = controls.touchpadAt(x, y);
        } else if (action == MotionEvent.ACTION_POINTER_DOWN) {
            int id = event.getPointerId(index) & 31;
            shiftX[id] = shiftY[id] = 0;
            if (event.getEventTime() - event.getDownTime() > JOIN_MS) return;
            if (pad == null) {
                // The first finger missed it and this one did not
                RectF area = controls.touchpadAt(x, y);
                if (area == null) return;
                for (int i = 0; i < event.getPointerCount(); i++) {
                    if (i != index && !isBeside(controls, area, event.getX(i), event.getY(i))) return;
                }
                pad = area;
                landAgain(event, index);
            } else if (!pad.contains(x, y) && isBeside(controls, pad, x, y)) {
                shiftOnto(id, x, y);
            }
        }
    }

    private static boolean isBeside(OverlayManager controls, RectF area, float x, float y) {
        float reachX = controls.pixelsX(JOIN_MM), reachY = controls.pixelsY(JOIN_MM);
        return x >= area.left - reachX && x <= area.right + reachX && y >= area.top - reachY && y <= area.bottom + reachY &&
                !controls.isKeyAt(x, y);
    }

    private void shiftOnto(int id, float x, float y) {
        float edge = 2;
        shiftX[id] = Math.max(pad.left + edge, Math.min(pad.right - edge, x)) - x;
        shiftY[id] = Math.max(pad.top + edge, Math.min(pad.bottom - edge, y)) - y;
        shifted = true;
    }

    /** Takes the fingers that are already down away from the picture and puts them on the touchpad. */
    private void landAgain(MotionEvent event, int newest) {
        MotionEvent cancel = MotionEvent.obtain(event);
        cancel.setAction(MotionEvent.ACTION_CANCEL);
        screen.pass(cancel);
        cancel.recycle();
        int count = event.getPointerCount(), down = 0;
        MotionEvent.PointerProperties[] properties = new MotionEvent.PointerProperties[count];
        MotionEvent.PointerCoords[] coords = new MotionEvent.PointerCoords[count];
        for (int i = 0; i < count; i++) {
            if (i == newest) continue;
            int id = event.getPointerId(i) & 31;
            shiftX[id] = shiftY[id] = 0;
            shiftOnto(id, event.getX(i), event.getY(i));
            event.getPointerProperties(i, properties[down] = new MotionEvent.PointerProperties());
            event.getPointerCoords(i, coords[down] = new MotionEvent.PointerCoords());
            coords[down].x += shiftX[id];
            coords[down].y += shiftY[id];
            down++;
            int action = down == 1 ? MotionEvent.ACTION_DOWN :
                    MotionEvent.ACTION_POINTER_DOWN | (down - 1) << MotionEvent.ACTION_POINTER_INDEX_SHIFT;
            MotionEvent landing = MotionEvent.obtain(event.getDownTime(), event.getEventTime(), action, down, properties, coords,
                    event.getMetaState(), event.getButtonState(), event.getXPrecision(), event.getYPrecision(), event.getDeviceId(),
                    event.getEdgeFlags(), event.getSource(), 0);
            screen.pass(landing);
            landing.recycle();
        }
    }

    private MotionEvent shift(MotionEvent event) {
        int count = event.getPointerCount();
        MotionEvent.PointerProperties[] properties = new MotionEvent.PointerProperties[count];
        MotionEvent.PointerCoords[] coords = new MotionEvent.PointerCoords[count];
        for (int i = 0; i < count; i++) {
            event.getPointerProperties(i, properties[i] = new MotionEvent.PointerProperties());
            event.getPointerCoords(i, coords[i] = new MotionEvent.PointerCoords());
            int id = properties[i].id & 31;
            coords[i].x += shiftX[id];
            coords[i].y += shiftY[id];
        }
        return MotionEvent.obtain(event.getDownTime(), event.getEventTime(), event.getAction(), count, properties, coords,
                event.getMetaState(), event.getButtonState(), event.getXPrecision(), event.getYPrecision(), event.getDeviceId(),
                event.getEdgeFlags(), event.getSource(), event.getFlags());
    }

    // ---- For the page that tries out touches ----

    public void startTrace() {
        trace = new StringBuilder();
    }

    /** What the phone reported for the last touch: time, + down, - up, x cancelled, and the number of fingers. */
    public String trace() {
        return trace == null ? "" : trace.toString();
    }

    private int lastMark;

    private void note(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            trace.setLength(0);
            lastMark = 0;
        }
        String sign = action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN ? "+" :
                action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_POINTER_UP ? "-" :
                        action == MotionEvent.ACTION_CANCEL ? "x" : null;
        // Rows of cancelled events are told once
        int mark = action * 100 + event.getPointerCount();
        if (sign == null || action == MotionEvent.ACTION_CANCEL && mark == lastMark || trace.length() > 160) return;
        lastMark = mark;
        if (trace.length() > 0) trace.append(' ');
        trace.append(sign).append(event.getPointerCount()).append('@').append(event.getEventTime() - event.getDownTime());
        if (action == MotionEvent.ACTION_CANCEL && (event.getFlags() & MotionEvent.FLAG_CANCELED) != 0) trace.append('!');
    }
}

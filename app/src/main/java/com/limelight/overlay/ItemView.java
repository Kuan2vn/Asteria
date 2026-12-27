package com.limelight.overlay;

import static com.limelight.overlay.InputCodes.*;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

/** Button, stick or d-pad on the screen. */
@SuppressLint("ViewConstructor")
final class ItemView extends View {
    private static final int DOUBLE_TAP_MS = 280;
    /** How far a finger pulls a button until the stick is all the way over, and where that starts, in millimetres. */
    private static final float PULL = 7, STILL = 0.6f;
    /** Mouse counts for each millimetre of pulling. */
    private static final float MOUSE_GAIN = 14;
    /** Where the finger counts as beyond the rim of a stick, and as back again, as a share of its travel. */
    private static final float BEYOND = 1.5f, BACK = 1.25f;
    private static final int[] PAD_KEYS = {PAD_UP, PAD_DOWN, PAD_LEFT, PAD_RIGHT};
    private static final int[] WASD_KEYS = {'W', 'S', 'A', 'D'};
    private static final int[] ARROW_KEYS = {0x26, 0x28, 0x25, 0x27};

    interface Neighbours {
        /** The gamepad button at a point of the screen, to slide from one to the next. */
        ItemView padButtonAt(float rawX, float rawY);
    }

    final OverlayItem item;
    private final InputDispatcher dispatcher;
    private final Neighbours neighbours;
    private final Mm mm;
    private OverlayTheme theme;
    private int opacity;
    private String sharedShape = "", sharedDpad = "";
    boolean vibrate;
    /** On the right half of the screen. */
    boolean right;
    /** Hidden buttons can be seen while they are arranged. */
    boolean editing;

    private int fingers;
    private boolean latched;
    private ItemView slidOnto;
    private boolean pulled, beyond;
    private float fromX, fromY;
    // Stick and d-pad
    private int directions;
    private boolean moving, clicked;
    private float centerX, centerY, knobX, knobY;
    private long lastTap;

    ItemView(Context context, OverlayItem item, InputDispatcher dispatcher, Neighbours neighbours, Mm mm) {
        super(context);
        this.item = item;
        this.dispatcher = dispatcher;
        this.neighbours = neighbours;
        this.mm = mm;
        setContentDescription(item.title(context));
    }

    void setLook(OverlayTheme theme, OverlayLayout layout) {
        this.theme = theme;
        opacity = item.opacity != null ? item.opacity : layout.opacity;
        sharedShape = layout.shape;
        sharedDpad = layout.dpad;
        invalidate();
    }

    private String shape() {
        if (editing && item.shape.equals(ButtonShape.HIDDEN)) return item.type.equals(OverlayItem.BUTTON) ? ButtonShape.SOFT : "";
        if (item.type.equals(OverlayItem.STICK)) return item.shape;
        if (item.type.equals(OverlayItem.DPAD)) return item.shape.isEmpty() ? sharedDpad : item.shape;
        return ButtonShape.of(item.shape, sharedShape, item.singleCode(), getWidth(), getHeight());
    }

    /** Whether a finger at this point of the view is for it, and not beside a round button. */
    boolean covers(float x, float y) {
        return x >= 0 && y >= 0 && x < getWidth() && y < getHeight() &&
                (!item.type.equals(OverlayItem.BUTTON) || ButtonShape.covers(shape(), getWidth(), getHeight(), x, y));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        // New views are drawn once before they have a size
        if (theme == null || getWidth() == 0 || getHeight() == 0) return;
        switch (item.type) {
            case OverlayItem.STICK:
                float cx = moving ? centerX : getWidth() / 2f, cy = moving ? centerY : getHeight() / 2f;
                if (!moving && shape().equals(ButtonShape.HIDDEN)) break;
                float size = 2 * radius();
                theme.drawStick(canvas, mm, size, size, cx, cy, knobX, knobY, moving, clicked || beyond, opacity);
                break;
            case OverlayItem.DPAD:
                theme.drawDpad(canvas, mm, getWidth(), getHeight(), directions, opacity, shape());
                break;
            default:
                int code = item.singleCode();
                theme.drawButton(canvas, getContext(), mm, getWidth(), getHeight(), code,
                        code == 0 || !item.label.isEmpty() ? item.title(getContext()) : "", isLit(), opacity,
                        shape(), right, !item.drag.isEmpty());
        }
    }

    private boolean isLit() {
        return fingers > 0 || latched;
    }

    /** A stick that follows the finger needs room to move in. */
    private float radius() {
        return Math.min(getWidth(), getHeight()) / 2f * (item.free ? 0.74f : 1);
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN && !covers(event.getX(), event.getY())) return false;
        switch (item.type) {
            case OverlayItem.STICK:
                touchStick(event);
                break;
            case OverlayItem.DPAD:
                touchDpad(event);
                break;
            default:
                touchButton(event);
        }
        return true;
    }

    private void touchButton(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                fromX = event.getX();
                fromY = event.getY();
                press();
                break;
            case MotionEvent.ACTION_MOVE:
                if (!item.drag.isEmpty()) {
                    pull(event.getX(), event.getY());
                    break;
                }
                if (!isPad(item.singleCode()) || item.toggle || item.repeat) break;
                ItemView over = neighbours.padButtonAt(event.getRawX(), event.getRawY());
                ItemView current = slidOnto != null ? slidOnto : this;
                if (over != null && over != current && !over.item.toggle && !over.item.repeat) {
                    current.lift();
                    over.press();
                    slidOnto = over == this ? null : over;
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                (slidOnto != null ? slidOnto : this).lift();
                slidOnto = null;
                stopPulling();
                break;
        }
    }

    /** One finger holds the button and aims, turns or runs. */
    private void pull(float x, float y) {
        float dx = (x - fromX) / mm.x, dy = (y - fromY) / mm.y;
        if (item.drag.equals(OverlayItem.MOUSE)) {
            int countsX = Math.round(dx * MOUSE_GAIN), countsY = Math.round(dy * MOUSE_GAIN);
            if (countsX == 0 && countsY == 0) return;
            // What is too little to send now counts the next time
            fromX += countsX / MOUSE_GAIN * mm.x;
            fromY += countsY / MOUSE_GAIN * mm.y;
            dispatcher.moveMouse(countsX, countsY);
            return;
        }
        float far = (float) Math.hypot(dx, dy);
        if (!pulled && far < STILL) return;
        pulled = true;
        float strength = Math.max(0, Math.min(1, (far - STILL) / PULL)), share = far == 0 ? 0 : strength / far;
        dispatcher.stick(item.drag.equals(OverlayItem.PAD_LEFT), dx * share, dy * share);
        if (far > PULL + STILL) {
            // The middle follows, so turning back works at once
            float rest = 1 - (PULL + STILL) / far;
            fromX += dx * rest * mm.x;
            fromY += dy * rest * mm.y;
        }
    }

    private void stopPulling() {
        if (pulled) dispatcher.stick(item.drag.equals(OverlayItem.PAD_LEFT), 0, 0);
        pulled = false;
    }

    private void press() {
        if (fingers++ > 0) return;
        if (vibrate) performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        if (item.isMacro() || item.repeat) {
            if (!item.toggle) {
                dispatcher.play(this, item.steps, item.repeat);
            } else if (dispatcher.isPlaying(this)) {
                dispatcher.stop(this);
                latched = false;
            } else {
                dispatcher.play(this, item.steps, true);
                latched = true;
            }
        } else if (item.toggle && latched) {
            latched = false;
            dispatcher.release(item.steps.get(0).codes);
        } else {
            latched = item.toggle;
            dispatcher.press(item.steps.get(0).codes);
        }
        invalidate();
    }

    private void lift() {
        if (fingers == 0 || --fingers > 0) return;
        if (item.repeat && !item.toggle) {
            dispatcher.stop(this);
        } else if (!item.isMacro() && !item.repeat && !item.toggle) {
            dispatcher.release(item.steps.get(0).codes);
        }
        invalidate();
    }

    private int[] keys() {
        return item.target.equals(OverlayItem.WASD) ? WASD_KEYS : item.target.equals(OverlayItem.ARROWS) ? ARROW_KEYS : PAD_KEYS;
    }

    private boolean isAnalog() {
        return item.target.equals(OverlayItem.PAD_LEFT) || item.target.equals(OverlayItem.PAD_RIGHT);
    }

    private void touchStick(MotionEvent event) {
        boolean left = item.target.equals(OverlayItem.PAD_LEFT);
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                moving = true;
                centerX = getWidth() / 2f;
                centerY = getHeight() / 2f;
                if (item.free) {
                    float r = radius();
                    centerX = Math.max(r, Math.min(getWidth() - r, event.getX()));
                    centerY = Math.max(r, Math.min(getHeight() - r, event.getY()));
                }
                if (isAnalog() && event.getEventTime() - lastTap < DOUBLE_TAP_MS) {
                    clicked = true;
                    if (vibrate) performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                    dispatcher.press(left ? PAD_L3 : PAD_R3);
                }
                lastTap = event.getEventTime();
            case MotionEvent.ACTION_MOVE:
                float travel = radius() * 0.75f;
                knobX = (event.getX() - centerX) / travel;
                knobY = (event.getY() - centerY) / travel;
                float length = (float) Math.hypot(knobX, knobY);
                if (item.push != 0) setBeyond(length > (beyond ? BACK : BEYOND));
                if (length > 1) {
                    knobX /= length;
                    knobY /= length;
                }
                if (isAnalog()) dispatcher.stick(left, knobX, knobY);
                else steer(directionsOf(knobX, knobY, 0.35f));
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                letGo();
                break;
        }
        invalidate();
    }

    private void setBeyond(boolean on) {
        if (beyond == on) return;
        beyond = on;
        if (on && vibrate) performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        if (on) dispatcher.press(item.push);
        else dispatcher.release(item.push);
    }

    private void touchDpad(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (vibrate) performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            case MotionEvent.ACTION_MOVE:
                float half = Math.min(getWidth(), getHeight()) / 2f;
                steer(directionsOf((event.getX() - getWidth() / 2f) / half, (event.getY() - getHeight() / 2f) / half, 0.2f));
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                letGo();
                break;
        }
        invalidate();
    }

    /** Eight ways; the bits are up 1, down 2, left 4, right 8. */
    static int directionsOf(float x, float y, float dead) {
        if (Math.hypot(x, y) < dead) return 0;
        int result = 0;
        // tan(22.5°) splits the circle into eight equal parts
        if (Math.abs(y) > Math.abs(x) * 0.4142f) result |= y < 0 ? 1 : 2;
        if (Math.abs(x) > Math.abs(y) * 0.4142f) result |= x < 0 ? 4 : 8;
        return result;
    }

    private void steer(int next) {
        int[] keys = keys();
        for (int i = 0; i < 4; i++) {
            int bit = 1 << i;
            if ((directions & bit) != 0 && (next & bit) == 0) dispatcher.release(keys[i]);
        }
        for (int i = 0; i < 4; i++) {
            int bit = 1 << i;
            if ((directions & bit) == 0 && (next & bit) != 0) dispatcher.press(keys[i]);
        }
        directions = next;
    }

    private void letGo() {
        moving = false;
        knobX = knobY = 0;
        setBeyond(false);
        if (item.type.equals(OverlayItem.STICK) && isAnalog()) {
            dispatcher.stick(item.target.equals(OverlayItem.PAD_LEFT), 0, 0);
            if (clicked) {
                clicked = false;
                dispatcher.release(item.target.equals(OverlayItem.PAD_LEFT) ? PAD_L3 : PAD_R3);
            }
        } else {
            steer(0);
        }
    }

    /** Lets go of everything this item holds, before it goes away. */
    void release() {
        if (item.type.equals(OverlayItem.BUTTON)) {
            dispatcher.stop(this);
            if (!item.isMacro() && !item.repeat && isLit()) dispatcher.release(item.steps.get(0).codes);
            stopPulling();
            fingers = 0;
            latched = false;
            slidOnto = null;
        } else {
            letGo();
        }
        invalidate();
    }
}

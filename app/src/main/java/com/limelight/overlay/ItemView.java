package com.limelight.overlay;

import static com.limelight.overlay.InputCodes.*;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.os.Build;
import android.os.SystemClock;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/** Button, stick or d-pad on the screen. */
@SuppressLint("ViewConstructor")
final class ItemView extends View {
    private static final int DOUBLE_TAP_MS = 280, TAP_MS = 260, HOLD_MS = 300;
    /** How long a press lasts that no finger holds. Games at 30 frames per second miss shorter ones. */
    private static final int SHORT_MS = 60;
    /** How far a resting finger may wander, and how far one goes to press a direction and back again, in millimetres. */
    private static final float WANDER = 2, WAY_START = 3.2f, WAY_BACK = 2;
    /** mm from the middle to the rim of a stick that follows the finger. */
    private static final float FREE_RADIUS = 12;
    /** Up to this one it is a small button, whose picture stays where it is. */
    private static final float NUB = 6;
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
    /** How it turns the camera, if it does. */
    private String camera = OverlayItem.TILT;
    boolean vibrate;
    /** On the right half of the screen. */
    boolean right;
    /** Hidden buttons can be seen while they are arranged. */
    boolean editing;

    private final Press main;
    private final Map<String, Press> more = new HashMap<>();
    private ItemView slidOnto;
    private boolean pulled;
    private float fromX, fromY;
    /** What the finger presses now: the button or its long press, and one of the four directions. */
    private Press pressed, way;
    private long wayAt;
    /** The finger is down, and it is not clear yet what it wants. */
    private boolean waiting;
    private final Runnable longer = this::longPress, end = this::endPress;
    // Stick and d-pad
    private int directions;
    private boolean moving, wandered, twice, beyond;
    private float centerX, centerY, knobX, knobY, downX, downY;
    private long downAt, lastTap;

    ItemView(Context context, OverlayItem item, InputDispatcher dispatcher, Neighbours neighbours, Mm mm) {
        super(context);
        this.item = item;
        this.dispatcher = dispatcher;
        this.neighbours = neighbours;
        this.mm = mm;
        main = new Press(item);
        for (Map.Entry<String, OverlayItem> action : item.more.entrySet()) more.put(action.getKey(), new Press(action.getValue()));
        setContentDescription(item.title(context));
    }

    /** A finger pulled inwards from a button at the edge must not become the back gesture. */
    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        if (Build.VERSION.SDK_INT >= 29 && dispatcher != null && !item.isZone()) {
            setSystemGestureExclusionRects(Collections.singletonList(new Rect(0, 0, right - left, bottom - top)));
        }
    }

    /** An action while a finger holds it. */
    private final class Press {
        private final OverlayItem action;
        private final Runnable lift = this::up;
        private int fingers;
        private boolean latched;

        Press(OverlayItem action) {
            this.action = action;
        }

        boolean isLit() {
            return fingers > 0 || latched;
        }

        void down() {
            if (fingers++ > 0) return;
            if (vibrate) performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            if (action.isMacro() || action.repeat) {
                if (!action.toggle) {
                    dispatcher.play(this, action.steps, action.repeat);
                } else if (dispatcher.isPlaying(this)) {
                    dispatcher.stop(this);
                    latched = false;
                } else {
                    dispatcher.play(this, action.steps, true);
                    latched = true;
                }
            } else if (action.toggle && latched) {
                latched = false;
                dispatcher.release(action.steps.get(0).codes);
            } else {
                latched = action.toggle;
                dispatcher.press(action.steps.get(0).codes);
            }
            invalidate();
        }

        void up() {
            if (fingers == 0 || --fingers > 0) return;
            if (action.repeat && !action.toggle) {
                dispatcher.stop(this);
            } else if (!action.isMacro() && !action.repeat && !action.toggle) {
                dispatcher.release(action.steps.get(0).codes);
            }
            invalidate();
        }

        /** For a finger that is gone already. */
        void tap() {
            down();
            dispatcher.later(lift, SHORT_MS);
        }

        void release() {
            dispatcher.cancel(lift);
            dispatcher.stop(this);
            if (!action.isMacro() && !action.repeat && isLit()) dispatcher.release(action.steps.get(0).codes);
            fingers = 0;
            latched = false;
        }
    }

    void setLook(OverlayTheme theme, OverlayLayout layout) {
        this.theme = theme;
        opacity = item.opacity != null ? item.opacity : layout.opacity;
        sharedShape = layout.shape;
        sharedDpad = layout.dpad;
        camera = item.camera(layout);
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
                // Nothing in the picture while swiping: there is no middle to come back to
                if ((!moving || camera.equals(OverlayItem.SWIPE)) && shape().equals(ButtonShape.HIDDEN)) break;
                float size = 2 * radius();
                if (item.free) {
                    // Only the picture stays inside
                    cx = Math.max(size / 2, Math.min(getWidth() - size / 2, cx));
                    cy = Math.max(size / 2, Math.min(getHeight() - size / 2, cy));
                }
                theme.drawStick(canvas, mm, size, size, cx, cy, knobX, knobY, moving, twice || beyond, opacity,
                        !item.label.isEmpty() ? item.label : !editing || !item.isZone() ? "" : item.target.equals(OverlayItem.PAD_LEFT) ? "L" : item.target.equals(OverlayItem.PAD_RIGHT) ? camera.equals(OverlayItem.SWIPE) ? "↔R" : "R" : "");
                break;
            case OverlayItem.DPAD:
                theme.drawDpad(canvas, mm, getWidth(), getHeight(), directions, opacity, shape());
                break;
            default:
                int code = item.singleCode();
                theme.drawButton(canvas, getContext(), mm, getWidth(), getHeight(), code,
                        code == 0 || !item.label.isEmpty() ? item.title(getContext()) : "", isLit(), opacity,
                        shape(), right, !item.drag.isEmpty() && !item.drag.equals(OverlayItem.WAYS));
        }
        if (!moving && !shape().equals(ButtonShape.HIDDEN)) {
            theme.drawMore(canvas, getContext(), getWidth(), getHeight(), item, isLit(), opacity);
        }
    }

    private boolean isLit() {
        return main.isLit() || waiting || pressed != null;
    }

    /** A stick that follows the finger needs room to move in, but in a large area the way must not grow with it. */
    private float radius() {
        float half = Math.min(getWidth(), getHeight()) / 2f;
        return item.free ? Math.max(Math.min(half * 0.74f, FREE_RADIUS * mm.x), Math.min(half, NUB * mm.x)) : half;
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
                if (way != null) endPress();
                fromX = event.getX();
                fromY = event.getY();
                waiting = more.containsKey(OverlayItem.HOLD) || item.drag.equals(OverlayItem.WAYS) && item.alone;
                if (waiting) dispatcher.later(longer, HOLD_MS);
                else press(main);
                invalidate();
                break;
            case MotionEvent.ACTION_MOVE:
                if (item.drag.equals(OverlayItem.WAYS)) {
                    turnTo(event.getX(), event.getY());
                    break;
                }
                if (!item.drag.isEmpty()) {
                    pull(event.getX(), event.getY());
                    break;
                }
                if (!isPad(item.singleCode()) || item.toggle || item.repeat || !more.isEmpty()) break;
                ItemView over = neighbours.padButtonAt(event.getRawX(), event.getRawY());
                if (over != null && over != (slidOnto != null ? slidOnto : this) && !over.item.toggle && !over.item.repeat) {
                    endSlide();
                    if (over == this) {
                        press(main);
                    } else {
                        slidOnto = over;
                        over.main.down();
                    }
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                stopPulling();
                if (waiting) {
                    stopWaiting();
                    if (event.getActionMasked() == MotionEvent.ACTION_UP) main.tap();
                }
                long rest = way == null ? 0 : SHORT_MS - (SystemClock.uptimeMillis() - wayAt);
                if (rest > 0) dispatcher.later(end, rest);
                else endSlide();
                break;
        }
    }

    /** Another finger may hold the button this one has slid onto, so that one only counts. */
    private void endSlide() {
        if (slidOnto != null) slidOnto.main.up();
        slidOnto = null;
        endPress();
    }

    private void press(Press press) {
        pressed = press;
        press.down();
    }

    private void stopWaiting() {
        waiting = false;
        dispatcher.cancel(longer);
        invalidate();
    }

    /** The finger has rested long enough. Without an action for that, the button is simply held. */
    private void longPress() {
        waiting = false;
        Press hold = more.get(OverlayItem.HOLD);
        press(hold != null ? hold : main);
    }

    private void endPress() {
        dispatcher.cancel(end);
        if (way != null) way.up();
        way = null;
        if (pressed != null) pressed.up();
        pressed = null;
        invalidate();
    }

    /** Presses the action of the direction the finger goes. */
    private void turnTo(float x, float y) {
        float dx = (x - fromX) / mm.x, dy = (y - fromY) / mm.y;
        Press next = null;
        if (Math.hypot(dx, dy) > (way == null ? WAY_START : WAY_BACK)) {
            next = more.get(OverlayItem.WAY[Math.abs(dx) > Math.abs(dy) ? dx < 0 ? 2 : 3 : dy < 0 ? 0 : 1]);
        }
        if (next == way) return;
        if (waiting && next != null) {
            stopWaiting();
            if (!item.alone) press(main);
        }
        if (way != null) way.up();
        if (next != null) next.down();
        way = next;
        wayAt = SystemClock.uptimeMillis();
    }

    /** One finger holds the button and aims, turns or runs. */
    private void pull(float x, float y) {
        float dx = (x - fromX) / mm.x, dy = (y - fromY) / mm.y;
        if (item.drag.equals(OverlayItem.MOUSE) || camera.equals(OverlayItem.MOUSE)) {
            moveMouse(dx, dy);
            return;
        }
        if (camera.equals(OverlayItem.SWIPE)) {
            // Pressing alone must not move the sight, and neither must the end of that
            if (pulled) swipe(x, y);
            else if (Math.hypot(dx, dy) >= STILL) {
                pulled = true;
                fromX = x;
                fromY = y;
            }
            return;
        }
        float far = (float) Math.hypot(dx, dy), reach = PULL * 100 / item.gain;
        if (!pulled && far < STILL) return;
        pulled = true;
        float strength = Math.max(0, Math.min(1, (far - STILL) / reach)), share = far == 0 ? 0 : strength / far;
        dispatcher.stick(this, item.drag.equals(OverlayItem.PAD_LEFT), dx * share, dy * share);
        if (far > reach + STILL) {
            // The middle follows, so turning back works at once
            float rest = 1 - (reach + STILL) / far;
            fromX += dx * rest * mm.x;
            fromY += dy * rest * mm.y;
        }
    }

    private void swipe(float x, float y) {
        float gain = item.gain / 100f;
        dispatcher.swipe((x - fromX) / mm.x * gain, (y - fromY) / mm.y * gain);
        fromX = x;
        fromY = y;
    }

    private void moveMouse(float dx, float dy) {
        float gain = MOUSE_GAIN * item.gain / 100;
        if (camera.equals(OverlayItem.MOUSE)) gain *= dispatcher.swipe.game.speed / 100f;
        int countsX = Math.round(dx * gain), countsY = Math.round(dy * gain);
        if (countsX == 0 && countsY == 0) return;
        // What is too little to send now counts the next time
        fromX += countsX / gain * mm.x;
        fromY += countsY / gain * mm.y;
        dispatcher.moveMouse(countsX, countsY);
    }

    private void stopPulling() {
        if (pulled) dispatcher.stick(this, item.drag.equals(OverlayItem.PAD_LEFT), 0, 0);
        pulled = false;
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
                    // Exactly under the finger: anything else would move before the finger does
                    centerX = event.getX();
                    centerY = event.getY();
                }
                downX = fromX = event.getX();
                downY = fromY = event.getY();
                downAt = event.getEventTime();
                wandered = false;
                if (more.containsKey(OverlayItem.TWICE) && downAt - lastTap < DOUBLE_TAP_MS) {
                    twice = true;
                    more.get(OverlayItem.TWICE).down();
                } else if (more.containsKey(OverlayItem.HOLD)) {
                    dispatcher.later(longer, HOLD_MS);
                }
            case MotionEvent.ACTION_MOVE:
                if (!wandered && Math.hypot((event.getX() - downX) / mm.x, (event.getY() - downY) / mm.y) > WANDER) {
                    wandered = true;
                    dispatcher.cancel(longer);
                }
                if (camera.equals(OverlayItem.SWIPE)) {
                    swipe(event.getX(), event.getY());
                    // Nothing to draw, so the stream is not disturbed
                    if (item.isZone()) return;
                    if (item.free) {
                        centerX = event.getX();
                        centerY = event.getY();
                    }
                    break;
                }
                // The finger may leave a small area, but not the way it needs to aim well
                float travel = Math.max(radius() * 0.75f, item.free ? PULL * mm.x : 0);
                knobX = (event.getX() - centerX) / travel;
                knobY = (event.getY() - centerY) / travel;
                float length = (float) Math.hypot(knobX, knobY);
                if (more.containsKey(OverlayItem.RIM)) setBeyond(length > (beyond ? BACK : BEYOND));
                float share = Math.min(item.gain / 100f, length > 0 ? 1 / length : 1);
                knobX *= share;
                knobY *= share;
                if (item.target.equals(OverlayItem.MOUSE) || camera.equals(OverlayItem.MOUSE)) moveMouse((event.getX() - fromX) / mm.x, (event.getY() - fromY) / mm.y);
                else if (isAnalog()) dispatcher.stick(this, left, knobX, knobY);
                else steer(directionsOf(knobX, knobY, 0.35f));
                break;
            case MotionEvent.ACTION_UP:
                // Only a finger that stayed where it was has tapped, not one that turned the camera
                boolean tapped = !wandered && pressed == null && event.getEventTime() - downAt < TAP_MS;
                lastTap = tapped && !twice ? downAt : 0;
                if (tapped && !twice && more.containsKey(OverlayItem.TAP)) more.get(OverlayItem.TAP).tap();
            case MotionEvent.ACTION_CANCEL:
                letGo();
                break;
        }
        invalidate();
    }

    private void setBeyond(boolean on) {
        if (beyond == on) return;
        beyond = on;
        if (on) more.get(OverlayItem.RIM).down();
        else more.get(OverlayItem.RIM).up();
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
        dispatcher.cancel(longer);
        setBeyond(false);
        endPress();
        if (twice) more.get(OverlayItem.TWICE).up();
        twice = false;
        if (item.type.equals(OverlayItem.STICK) && isAnalog()) {
            dispatcher.stick(this, item.target.equals(OverlayItem.PAD_LEFT), 0, 0);
        } else {
            steer(0);
        }
    }

    /** Lets go of everything this item holds, before it goes away. */
    void release() {
        if (item.type.equals(OverlayItem.BUTTON)) {
            stopWaiting();
            stopPulling();
            slidOnto = null;
            main.release();
        } else {
            letGo();
        }
        endPress();
        for (Press press : more.values()) press.release();
        invalidate();
    }
}

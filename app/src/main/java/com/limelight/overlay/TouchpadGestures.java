package com.limelight.overlay;

import java.util.ArrayList;
import java.util.List;

/**
 * Reads fingers the way Windows does on a precision touchpad. Lengths are in millimetres and times in
 * milliseconds, so it feels the same on every screen.
 */
final class TouchpadGestures {
    static final int LEFT = 1, RIGHT = 3;

    interface Output {
        void move(int dx, int dy);

        void button(int button, boolean down);

        /** 120 is one notch of a wheel. */
        void scroll(int vertical, int horizontal);

        void zoom(int amount);

        void zoomEnd();

        /** Three or more fingers. */
        void tap(int fingers);

        /** One step with three or four fingers. */
        void swipe(int fingers, int right, int down);

        void swipeEnd();
    }

    interface Timer {
        void start(Runnable runnable, long delay);

        void stop(Runnable runnable);
    }

    /** From landing to lifting. Several fingers never land and lift at the same moment. */
    static final int TAP_MS = 230, TAP_MANY_MS = 380;
    static final int TAP_DRAG_MS = 160;
    /** A finger on the button row belongs to a gesture when another one lands, or it slides, within this time. */
    static final int PRESS_MS = 80;
    /** While a tap is still likely, fingers that roll a little do not move anything yet. */
    private static final int SETTLE_MS = 110, SETTLE_MANY_MS = 150;
    /** A finger that joins a scroll later than this, like the palm, does not turn it into a swipe. */
    private static final int STEADY_MS = 250;
    /** After a gesture the last finger moves the pointer again when it stays longer than this. */
    private static final int RESUME_MS = 160;
    private static final float TAP_TRAVEL = 1.6f, TAP_MANY_TRAVEL = 3.2f, LIFT_TRAVEL = 5, PULL_TRAVEL = 3;
    private static final float SLOP = 0.45f, SETTLE_SLOP = 1.1f, SCROLL_SLOP = 0.9f, SCROLL_SETTLE_SLOP = 2;
    private static final float ZOOM_SLOP = 1.6f, SWIPE_SLOP = 4.5f, SWIPE_STEP = 9;
    private static final float SCROLL_PER_MM = 22, ZOOM_PER_MM = 14;
    private static final int INERTIA_TICK = 12, INERTIA_DECAY = 325, AXIS_MEMORY = 60;

    private enum Mode {IDLE, POINT, SCROLL, ZOOM, SWIPE, DONE}

    private static final class Finger {
        int id;
        /** LEFT or RIGHT while it is on that button and not part of a gesture. */
        int button;
        boolean pressed;
        long landed;
        float x, y, startX, startY;
    }

    private final Output output;
    private final Timer timer;
    private final List<Finger> fingers = new ArrayList<>();

    float pointerSpeed = 1, scrollSpeed = 1;
    boolean naturalScroll = true;

    private Mode mode = Mode.IDLE;
    private int most;
    private long startTime, lastLanding, lastMove, firstLift;
    private float travel;
    /** All fingers so far came down and stayed like a tap; decided when the first one of several lifts. */
    private boolean manyTapped;
    /** The left button is down after a tap: a finger that comes back now drags or double-clicks. */
    private boolean tapHeld, dragging;
    /** The finger that pressed the left button and then slid away with it, like on a real clickpad. */
    private Finger pulling;
    /** The button that is let go of in a moment, 0 for none. */
    private int clicked;
    private float baseX, baseY, baseSpread, lastX, lastY, lastSpread;
    private boolean vertical;
    /** How far the fingers went lately along both axes, to notice a scroll that turns. */
    private float recentX, recentY;
    private int swipeFingers;
    private float speed, restX, restY, velocity;

    private final Runnable endTap = this::endTap;
    private final Runnable endClick = this::endClick;
    private final Runnable coast = this::coast;
    private final Runnable press = this::pressWaiting;

    TouchpadGestures(Output output, Timer timer) {
        this.output = output;
        this.timer = timer;
    }

    /** The button is LEFT or RIGHT for a finger that lands on the button area, 0 elsewhere. */
    void down(int id, float x, float y, int button, long time) {
        timer.stop(coast);
        velocity = 0;
        Finger finger = new Finger();
        finger.id = id;
        finger.landed = time;
        finger.x = finger.startX = x;
        finger.y = finger.startY = y;
        finger.button = button;
        boolean together = false;
        for (Finger f : fingers) {
            if (time - f.landed <= PRESS_MS && !f.pressed) together = true;
        }
        if (together) {
            // Two or three fingers that reach into the button row scroll or swipe, they do not click
            finger.button = 0;
            timer.stop(press);
            for (Finger f : new ArrayList<>(fingers)) {
                if (f.button != 0 && !f.pressed) {
                    f.button = 0;
                    fingers.remove(f);
                    land(f, f.landed);
                }
            }
        }
        if (finger.button != 0) {
            fingers.add(finger);
            timer.stop(press);
            timer.start(press, PRESS_MS);
            return;
        }
        land(finger, time);
    }

    /** One more finger on the pad itself. */
    private void land(Finger finger, long time) {
        if (pulling != null) {
            // Another finger takes over moving, this one only holds the button
            pulling.button = LEFT;
            pulling.pressed = true;
            pulling = null;
            dragging = false;
        }
        fingers.add(finger);
        int count = count();
        lastLanding = time;
        manyTapped = false;
        if (count == 1) {
            startTime = time;
            travel = 0;
            most = 1;
            speed = 0;
            mode = Mode.IDLE;
            if (tapHeld) {
                timer.stop(endTap);
                tapHeld = false;
                dragging = true;
            }
        } else {
            if (dragging && (mode == Mode.IDLE || time - startTime <= SETTLE_MS)) {
                // Scrolling right after a click, not a drag
                dragging = false;
                output.button(LEFT, false);
            }
            most = Math.max(most, count);
            boolean steady = (mode == Mode.SCROLL || mode == Mode.ZOOM) && time - startTime > STEADY_MS;
            if (mode != Mode.SWIPE && !steady) {
                endMode();
                mode = dragging ? Mode.POINT : Mode.IDLE;
            }
        }
        measureBase();
    }

    /** The finger that waited on the button row is alone, so it is a press. */
    private void pressWaiting() {
        timer.stop(press);
        for (Finger f : fingers) {
            if (f.button != 0 && !f.pressed) pressButton(f);
        }
    }

    private void pressButton(Finger finger) {
        endTap();
        endClick();
        boolean held = holds(finger.button);
        finger.pressed = true;
        if (!held) output.button(finger.button, true);
    }

    /** New position of a finger, to be followed by {@link #moved}. */
    void set(int id, float x, float y) {
        Finger finger = find(id);
        if (finger != null) {
            finger.x = x;
            finger.y = y;
        }
    }

    void moved(long time) {
        for (Finger f : new ArrayList<>(fingers)) {
            if (f.button != 0 && !f.pressed && length(f.x - f.startX, f.y - f.startY) > SETTLE_SLOP) {
                // It slides, so it only started on the button row
                f.button = 0;
                fingers.remove(f);
                land(f, f.landed);
            }
        }
        if (fingers.size() == 1 && fingers.get(0).pressed && fingers.get(0).button == LEFT &&
                length(fingers.get(0).x - fingers.get(0).startX, fingers.get(0).y - fingers.get(0).startY) > PULL_TRAVEL) {
            Finger f = fingers.remove(0);
            f.button = 0;
            f.pressed = false;
            land(f, time);
            pulling = f;
            dragging = true;
            mode = Mode.POINT;
        }
        int count = count();
        if (count == 0) return;
        for (Finger f : fingers) {
            if (f.button == 0) travel = Math.max(travel, length(f.x - f.startX, f.y - f.startY));
        }
        float x = centerX(), y = centerY(), spread = spread(x, y);
        float fromX = x - baseX, fromY = y - baseY, distance = length(fromX, fromY);
        if (mode == Mode.IDLE) {
            boolean settling = time - lastLanding < (count == 1 ? SETTLE_MS : SETTLE_MANY_MS);
            if (count == 1 && distance > (settling && !dragging ? SETTLE_SLOP : SLOP)) {
                mode = Mode.POINT;
                restX = restY = 0;
                keep(x, y, spread, time);
            } else if (count == 2) {
                float change = Math.abs(spread - baseSpread);
                // Also when only one of the two fingers moves
                if (change > 0.65f * distance) {
                    if (change <= ZOOM_SLOP) return;
                    mode = Mode.ZOOM;
                } else if (distance > (settling ? SCROLL_SETTLE_SLOP : SCROLL_SLOP)) {
                    mode = Mode.SCROLL;
                    recentX = Math.abs(fromX);
                    recentY = Math.abs(fromY);
                    vertical = recentY >= 0.8f * recentX;
                    velocity = 0;
                } else {
                    return;
                }
                restY = 0;
                keep(x, y, spread, time);
            } else if (count >= 3 && distance > SWIPE_SLOP) {
                mode = Mode.SWIPE;
                swipeFingers = Math.min(4, count);
                vertical = Math.abs(fromY) >= Math.abs(fromX);
                swipe(vertical ? fromY : fromX);
                baseX = x;
                baseY = y;
            }
            return;
        }
        if (mode == Mode.DONE) {
            if (count == 1 && time - lastMove > (manyTapped ? TAP_MS : RESUME_MS) && distance > SETTLE_SLOP) {
                manyTapped = false;
                mode = Mode.POINT;
                speed = restX = restY = 0;
                keep(x, y, spread, time);
            }
            return;
        }
        float dx = x - lastX, dy = y - lastY;
        float seconds = Math.max(1, time - lastMove) / 1000f;
        switch (mode) {
            case POINT:
                speed = speed * 0.6f + length(dx, dy) / seconds * 0.4f;
                float gain = pointerGain(speed) * pointerSpeed;
                restX += dx * gain;
                restY += dy * gain;
                int mx = (int) restX, my = (int) restY;
                if (mx != 0 || my != 0) {
                    restX -= mx;
                    restY -= my;
                    output.move(mx, my);
                }
                break;
            case SCROLL:
                float fade = (float) Math.exp(-(time - lastMove) / (double) AXIS_MEMORY);
                recentX = recentX * fade + Math.abs(dx);
                recentY = recentY * fade + Math.abs(dy);
                // The first millimetre often points the wrong way, and fingers may turn later
                if (vertical ? recentX > 1.5f * recentY && recentX > 0.8f : recentY > 1.5f * recentX && recentY > 0.8f) {
                    vertical = !vertical;
                    velocity = restY = 0;
                }
                float along = vertical ? dy : dx;
                velocity = velocity * 0.6f + along / seconds * 0.4f;
                scroll(along);
                break;
            case ZOOM:
                restY += (spread - lastSpread) * 2 * ZOOM_PER_MM;
                int steps = (int) (restY / 30);
                if (steps != 0) {
                    restY -= steps * 30;
                    output.zoom(steps * 30);
                }
                break;
            case SWIPE:
                float moved = vertical ? fromY : fromX;
                // Only the app switcher goes on step by step
                if (swipeFingers == 3 && !vertical && Math.abs(moved) > SWIPE_STEP) {
                    swipe(moved);
                    baseX = x;
                    baseY = y;
                }
                break;
            default:
                break;
        }
        keep(x, y, spread, time);
    }

    void up(int id, long time) {
        Finger finger = find(id);
        if (finger == null) return;
        fingers.remove(finger);
        if (finger == pulling) pulling = null;
        if (finger.button != 0) {
            if (finger.pressed) {
                if (!holds(finger.button)) output.button(finger.button, false);
            } else {
                timer.stop(press);
                click(finger.button);
            }
            return;
        }
        if (count() > 0) {
            if (mode != Mode.SWIPE && mode != Mode.DONE && !(dragging && mode == Mode.POINT)) {
                // A slow tap may already have scrolled by a hair
                manyTapped = most == count() + 1 && time - startTime <= TAP_MANY_MS &&
                        (mode == Mode.IDLE && travel < TAP_MANY_TRAVEL || mode == Mode.SCROLL && travel < TAP_TRAVEL + 0.4f);
                if (mode == Mode.SCROLL && !manyTapped) startCoasting(time);
                firstLift = time;
                travel = 0;
                for (Finger f : fingers) {
                    f.startX = f.x;
                    f.startY = f.y;
                }
                endMode();
                mode = Mode.DONE;
            }
            measureBase();
            lastMove = time;
            return;
        }
        if (most > 1) {
            // Fingers roll while they lift, so by now only a real swipe counts against the tap
            if (manyTapped && time - firstLift <= TAP_MS && travel < LIFT_TRAVEL) {
                if (most == 2) click(RIGHT);
                else output.tap(most);
            }
        } else if ((mode == Mode.IDLE || mode == Mode.POINT) && time - startTime <= TAP_MS && travel < TAP_TRAVEL) {
            if (dragging) output.button(LEFT, false);
            endClick();
            output.button(LEFT, true);
            dragging = false;
            tapHeld = true;
            timer.start(endTap, TAP_DRAG_MS);
        }
        if (mode == Mode.SCROLL) startCoasting(time);
        if (dragging) {
            dragging = false;
            output.button(LEFT, false);
        }
        endMode();
        mode = Mode.IDLE;
        manyTapped = false;
    }

    /** Lets go of everything, for example when the pad is closed under the fingers. */
    void cancel() {
        timer.stop(coast);
        timer.stop(press);
        endTap();
        endClick();
        List<Finger> left = new ArrayList<>(fingers);
        fingers.clear();
        pulling = null;
        int released = 0;
        for (Finger f : left) {
            if (f.pressed && (released & 1 << f.button) == 0) {
                released |= 1 << f.button;
                output.button(f.button, false);
            }
        }
        if (dragging) {
            dragging = false;
            output.button(LEFT, false);
        }
        endMode();
        mode = Mode.IDLE;
    }

    private void endTap() {
        timer.stop(endTap);
        if (tapHeld) {
            tapHeld = false;
            output.button(LEFT, false);
        }
    }

    /** Down now and up in a moment, because some programs overlook anything shorter. */
    private void click(int button) {
        endTap();
        endClick();
        if (holds(button)) return;
        clicked = button;
        output.button(button, true);
        timer.start(endClick, 30);
    }

    private void endClick() {
        timer.stop(endClick);
        if (clicked != 0) {
            int button = clicked;
            clicked = 0;
            output.button(button, false);
        }
    }

    private void endMode() {
        if (mode == Mode.ZOOM) output.zoomEnd();
        if (mode == Mode.SWIPE) output.swipeEnd();
    }

    private void swipe(float direction) {
        int step = direction > 0 ? 1 : -1;
        output.swipe(swipeFingers, vertical ? 0 : step, vertical ? step : 0);
    }

    /** Content follows the fingers unless natural scrolling is off. */
    private void scroll(float mm) {
        restY += mm * SCROLL_PER_MM * scrollSpeed * (naturalScroll ? 1 : -1);
        int amount = (int) restY;
        if (amount == 0) return;
        restY -= amount;
        output.scroll(vertical ? amount : 0, vertical ? 0 : -amount);
    }

    private void startCoasting(long time) {
        // Fingers that rested before lifting stop the page where it is
        if (time - lastMove > 60 || Math.abs(velocity) < 25) return;
        timer.stop(coast);
        timer.start(coast, INERTIA_TICK);
    }

    private void coast() {
        velocity *= (float) Math.exp(-(double) INERTIA_TICK / INERTIA_DECAY);
        if (Math.abs(velocity) < 4) return;
        scroll(velocity * INERTIA_TICK / 1000f);
        timer.start(coast, INERTIA_TICK);
    }

    /** Host pixels per millimetre: exact when slow, across the screen in one swipe when fast. */
    static float pointerGain(float mmPerSecond) {
        return 9 + 17 * Math.max(0, Math.min(1, (mmPerSecond - 20) / 230));
    }

    private void measureBase() {
        lastX = baseX = centerX();
        lastY = baseY = centerY();
        lastSpread = baseSpread = spread(baseX, baseY);
    }

    private void keep(float x, float y, float spread, long time) {
        lastX = x;
        lastY = y;
        lastSpread = spread;
        lastMove = time;
    }

    private Finger find(int id) {
        for (Finger f : fingers) {
            if (f.id == id) return f;
        }
        return null;
    }

    private boolean holds(int button) {
        for (Finger f : fingers) {
            if (f.pressed && f.button == button) return true;
        }
        return false;
    }

    /** Fingers on the pad itself, without those on the buttons. */
    private int count() {
        int count = 0;
        for (Finger f : fingers) {
            if (f.button == 0) count++;
        }
        return count;
    }

    private float centerX() {
        float sum = 0;
        for (Finger f : fingers) {
            if (f.button == 0) sum += f.x;
        }
        return sum / Math.max(1, count());
    }

    private float centerY() {
        float sum = 0;
        for (Finger f : fingers) {
            if (f.button == 0) sum += f.y;
        }
        return sum / Math.max(1, count());
    }

    /** Mean distance to the center. */
    private float spread(float x, float y) {
        float sum = 0;
        for (Finger f : fingers) {
            if (f.button == 0) sum += length(f.x - x, f.y - y);
        }
        return sum / Math.max(1, count());
    }

    private static float length(float x, float y) {
        return (float) Math.hypot(x, y);
    }
}

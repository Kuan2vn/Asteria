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

    static final int TAP_MS = 220, TAP_DRAG_MS = 160;
    private static final float TAP_TRAVEL = 2, SLOP = 0.45f, SCROLL_SLOP = 1, ZOOM_SLOP = 2.2f, SWIPE_SLOP = 5, SWIPE_STEP = 9;
    private static final float SCROLL_PER_MM = 22, ZOOM_PER_MM = 14;
    private static final int INERTIA_TICK = 12, INERTIA_DECAY = 325;

    private enum Mode {IDLE, POINT, SCROLL, ZOOM, SWIPE, DONE}

    private static final class Finger {
        int id, button;
        float x, y, startX, startY;
    }

    private final Output output;
    private final Timer timer;
    private final List<Finger> fingers = new ArrayList<>();

    float pointerSpeed = 1, scrollSpeed = 1;
    boolean naturalScroll = true;

    private Mode mode = Mode.IDLE;
    private int most;
    private long startTime, lastMove;
    private float travel;
    /** The left button is down after a tap: a finger that comes back now drags or double-clicks. */
    private boolean tapHeld, dragging, rightHeld;
    private float baseX, baseY, baseSpread, lastX, lastY, lastSpread;
    private boolean vertical;
    private int swipeFingers;
    private float speed, restX, restY, velocity;

    private final Runnable endTap = this::endTap;
    private final Runnable endRightClick = this::endRightClick;
    private final Runnable coast = this::coast;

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
        finger.x = finger.startX = x;
        finger.y = finger.startY = y;
        finger.button = button;
        if (button != 0) {
            endTap();
            if (!holds(button)) output.button(button, true);
            fingers.add(finger);
            return;
        }
        fingers.add(finger);
        int count = count();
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
            if (dragging && mode == Mode.IDLE) {
                // Scrolling right after a click, not a drag
                dragging = false;
                output.button(LEFT, false);
            }
            most = Math.max(most, count);
            if (mode != Mode.SWIPE) {
                endMode();
                mode = dragging ? Mode.POINT : Mode.IDLE;
            }
        }
        measureBase();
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
        int count = count();
        if (count == 0) return;
        for (Finger f : fingers) {
            if (f.button == 0) travel = Math.max(travel, length(f.x - f.startX, f.y - f.startY));
        }
        float x = centerX(), y = centerY(), spread = spread(x, y);
        float fromX = x - baseX, fromY = y - baseY, distance = length(fromX, fromY);
        if (mode == Mode.IDLE) {
            if (count == 1 && distance > SLOP) {
                mode = Mode.POINT;
                restX = restY = 0;
                keep(x, y, spread, time);
                return;
            } else if (count == 2) {
                float change = Math.abs(spread - baseSpread);
                if (change > ZOOM_SLOP && change > distance * 1.4f) {
                    mode = Mode.ZOOM;
                    restY = 0;
                } else if (distance > SCROLL_SLOP) {
                    mode = Mode.SCROLL;
                    vertical = Math.abs(fromY) >= Math.abs(fromX);
                    restY = 0;
                    velocity = 0;
                }
                if (mode != Mode.IDLE) {
                    keep(x, y, spread, time);
                }
                return;
            } else if (count >= 3 && distance > SWIPE_SLOP) {
                mode = Mode.SWIPE;
                swipeFingers = Math.min(4, count);
                vertical = Math.abs(fromY) >= Math.abs(fromX);
                swipe(vertical ? fromY : fromX);
                baseX = x;
                baseY = y;
                return;
            } else {
                return;
            }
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
        if (finger.button != 0) {
            if (!holds(finger.button)) output.button(finger.button, false);
            return;
        }
        if (count() > 0) {
            if (mode == Mode.SCROLL) startCoasting(time);
            if (mode == Mode.SCROLL || mode == Mode.ZOOM) {
                endMode();
                mode = Mode.DONE;
            }
            measureBase();
            lastMove = time;
            return;
        }
        if (mode == Mode.IDLE && time - startTime <= TAP_MS && travel < TAP_TRAVEL) {
            if (most == 1) {
                if (dragging) output.button(LEFT, false);
                output.button(LEFT, true);
                dragging = false;
                tapHeld = true;
                timer.start(endTap, TAP_DRAG_MS);
            } else if (most == 2) {
                endRightClick();
                rightHeld = true;
                output.button(RIGHT, true);
                timer.start(endRightClick, 30);
            } else {
                output.tap(most);
            }
        } else if (mode == Mode.SCROLL) {
            startCoasting(time);
        }
        if (dragging) {
            dragging = false;
            output.button(LEFT, false);
        }
        endMode();
        mode = Mode.IDLE;
    }

    /** Lets go of everything, for example when the pad is closed under the fingers. */
    void cancel() {
        timer.stop(coast);
        endTap();
        endRightClick();
        List<Finger> left = new ArrayList<>(fingers);
        fingers.clear();
        int released = 0;
        for (Finger f : left) {
            if (f.button != 0 && (released & 1 << f.button) == 0) {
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

    private void endRightClick() {
        timer.stop(endRightClick);
        if (rightHeld) {
            rightHeld = false;
            output.button(RIGHT, false);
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
            if (f.button == button) return true;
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

package com.limelight.overlay;

import static com.limelight.overlay.InputCodes.*;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.SparseIntArray;

import com.limelight.overlay.OverlayItem.Step;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Turns presses into input, and makes sure whatever went down comes up again. */
final class InputDispatcher {
    private static final int WHEEL_DELAY_MS = 260, WHEEL_INTERVAL_MS = 70;
    static final int TAP_MS = 40, GAP_MS = 35;

    private final InputSink sink;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final SparseIntArray held = new SparseIntArray();
    private final Map<Object, Runnable> running = new HashMap<>();

    private int buttons;
    private byte leftTrigger, rightTrigger;
    private short leftX, leftY, rightX, rightY;
    private final Map<Object, float[]> leftFingers = new HashMap<>(), rightFingers = new HashMap<>();
    /** Directions of the sticks held by buttons, one bit for each code from PAD_LS_UP on. */
    private int tilted;
    private final Runnable sendPadAgain = this::sendPad;
    /** Games look at the stick 60 times a second or more often. */
    private static final int SWIPE_MS = 8, TRIAL_MS = 3000;
    final Swipe swipe = new Swipe();
    private boolean swiping;
    private final Runnable goOnSwiping = this::goOnSwiping, endTrial = () -> tryTilt(0);

    InputDispatcher(InputSink sink) {
        this.sink = sink;
    }

    void press(int code) {
        int count = held.get(code);
        held.put(code, count + 1);
        // The same key may sit on two buttons, or on a button and the keyboard
        if (count == 0) send(code, true);
    }

    void release(int code) {
        int count = held.get(code);
        if (count == 0) return;
        if (count == 1) {
            held.delete(code);
            send(code, false);
        } else {
            held.put(code, count - 1);
        }
    }

    void press(List<Integer> codes) {
        for (int code : codes) press(code);
    }

    void release(List<Integer> codes) {
        for (int i = codes.size() - 1; i >= 0; i--) release(codes.get(i));
    }

    void tap(Integer... codes) {
        List<Integer> list = java.util.Arrays.asList(codes);
        press(list);
        handler.postDelayed(() -> release(list), TAP_MS);
    }

    private void send(int code, boolean down) {
        if (isKey(code)) {
            sink.key(code, down);
        } else if (isMouse(code)) {
            sink.mouseButton(code - MOUSE_LEFT + 1, down);
        } else if (isWheel(code)) {
            if (down) {
                Runnable turn = new Runnable() {
                    private boolean first = true;

                    @Override
                    public void run() {
                        sink.scroll(code == WHEEL_UP ? 120 : code == WHEEL_DOWN ? -120 : 0,
                                code == WHEEL_RIGHT ? 120 : code == WHEEL_LEFT ? -120 : 0);
                        handler.postDelayed(this, first ? WHEEL_DELAY_MS : WHEEL_INTERVAL_MS);
                        first = false;
                    }
                };
                running.put(code, turn);
                turn.run();
            } else {
                stop(code);
            }
        } else if (isPad(code)) {
            if (code >= PAD_LS_UP) {
                int bit = 1 << code - PAD_LS_UP;
                tilted = down ? tilted | bit : tilted & ~bit;
            } else if (code == PAD_LT) {
                leftTrigger = (byte) (down ? 0xFF : 0);
            } else if (code == PAD_RT) {
                rightTrigger = (byte) (down ? 0xFF : 0);
            } else if (down) {
                buttons |= padFlag(code);
            } else {
                buttons &= ~padFlag(code);
            }
            sendPad();
            repeatPad();
        } else if (isApp(code) && down) {
            sink.app(code);
        }
    }

    /** Both axes from -1 to 1, y pointing down like the screen. Several fingers on one stick add up: one aims while another fires. */
    void stick(Object finger, boolean left, float x, float y) {
        Map<Object, float[]> fingers = left ? leftFingers : rightFingers;
        if (x == 0 && y == 0) fingers.remove(finger);
        else fingers.put(finger, new float[]{x, y});
        if (fingers.size() > (x == 0 && y == 0 ? 0 : 1)) {
            x = y = 0;
            for (float[] way : fingers.values()) {
                x += way[0];
                y += way[1];
            }
            float far = Math.max(1, (float) Math.hypot(x, y));
            x /= far;
            y /= far;
        }
        short sx = (short) Math.round(x * 0x7FFE), sy = (short) Math.round(-y * 0x7FFE);
        if (left) {
            if (sx == leftX && sy == leftY) return;
            leftX = sx;
            leftY = sy;
        } else {
            if (sx == rightX && sy == rightY) return;
            rightX = sx;
            rightY = sy;
        }
        sendPad();
        if (sx == 0 && sy == 0) repeatPad();
    }

    /** A finger has moved this far, in millimetres, and the camera follows. */
    void swipe(float dx, float dy) {
        swipe.add(dx, dy);
        if (swiping) return;
        goOnSwiping();
    }

    private void goOnSwiping() {
        swiping = swipe.step(SystemClock.uptimeMillis());
        stick(swipe, false, swipe.tiltX, swipe.tiltY);
        if (swiping) handler.postDelayed(goOnSwiping, SWIPE_MS);
    }

    /** Tilts the right stick this far to the right to find out when a game reacts. It lets go by itself. */
    void tryTilt(float tilt) {
        handler.removeCallbacks(endTrial);
        stick(endTrial, false, tilt, 0);
        if (tilt != 0) handler.postDelayed(endTrial, TRIAL_MS);
    }

    private void sendPad() {
        sink.gamepad(buttons, leftTrigger, rightTrigger, axis(2, leftX), axis(0, leftY), axis(6, rightX), axis(4, rightY));
    }

    /** Buttons that push the stick win over the stick itself. Up and right are positive. */
    private short axis(int firstBit, short stick) {
        int less = firstBit % 4 == 0 ? firstBit + 1 : firstBit, more = firstBit % 4 == 0 ? firstBit : firstBit + 1;
        int way = (tilted >> more & 1) - (tilted >> less & 1);
        return way == 0 ? stick : (short) (way * 0x7FFE);
    }

    void moveMouse(int dx, int dy) {
        sink.mouseMove(dx, dy);
    }

    /** Some hosts drop a gamepad packet that comes right after another, which would leave a stick stuck. */
    private void repeatPad() {
        handler.removeCallbacks(sendPadAgain);
        handler.postDelayed(sendPadAgain, 40);
    }

    /** Plays the steps once, or over and over until stopped. */
    void play(Object owner, List<Step> steps, boolean loop) {
        stop(owner);
        Player player = new Player(owner, new ArrayList<>(steps), loop);
        running.put(owner, player);
        player.run();
    }

    /** Views may be gone or not there yet, so what they wait for is kept here. */
    void later(Runnable action, long ms) {
        handler.postDelayed(action, ms);
    }

    void cancel(Runnable action) {
        handler.removeCallbacks(action);
    }

    boolean isPlaying(Object owner) {
        return running.containsKey(owner);
    }

    /** A looping owner stops after what it has pressed is released. */
    void stop(Object owner) {
        Runnable runnable = running.remove(owner);
        if (runnable != null) {
            handler.removeCallbacks(runnable);
            if (runnable instanceof Player) ((Player) runnable).letGo();
        }
    }

    private final class Player implements Runnable {
        private final Object owner;
        private final List<Step> steps;
        private final boolean loop;
        private int index;
        private Step down;

        Player(Object owner, List<Step> steps, boolean loop) {
            this.owner = owner;
            this.steps = steps;
            this.loop = loop;
        }

        @Override
        public void run() {
            if (down != null) {
                letGo();
                index++;
                handler.postDelayed(this, GAP_MS);
                return;
            }
            if (index >= steps.size()) {
                if (!loop) {
                    running.remove(owner);
                    return;
                }
                index = 0;
            }
            Step step = steps.get(index);
            if (step.wait > 0) {
                index++;
                handler.postDelayed(this, step.wait);
            } else {
                down = step;
                press(step.codes);
                handler.postDelayed(this, step.hold);
            }
        }

        void letGo() {
            if (down != null) {
                release(down.codes);
                down = null;
            }
        }
    }

    void releaseAll() {
        for (Object owner : new ArrayList<>(running.keySet())) {
            stop(owner);
        }
        for (int i = held.size() - 1; i >= 0; i--) {
            int code = held.keyAt(i);
            held.removeAt(i);
            send(code, false);
        }
        handler.removeCallbacks(goOnSwiping);
        handler.removeCallbacks(endTrial);
        swiping = false;
        swipe.stop();
        leftFingers.clear();
        rightFingers.clear();
        stick(this, true, 0, 0);
        stick(this, false, 0, 0);
    }
}

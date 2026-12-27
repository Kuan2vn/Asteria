package com.limelight;

import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;

/**
 * Gets touches back that the phone keeps for its own three-finger gestures. ColorOS, OxygenOS and others look for
 * a screenshot or split-screen swipe as soon as three fingers land, and meanwhile the app is told that the touch
 * was cancelled, often in every single event and with the fingers still in it. From those the real course is
 * rebuilt. When nothing at all follows, three fingers that had only just landed count as a tap.
 */
final class FingerRescue {
    interface Next {
        void pass(MotionEvent event);
    }

    /** Fingers on glass are never quiet for this long, so the system has really taken them. */
    static final int SILENCE_MS = 280, TAKEN_MS = 70;
    /** Unless this phone was seen to go on reporting: then they just rest, like thumbs on a gamepad. */
    static final int REST_MS = 4000;
    private static final int FRESH_MS = 300, MOST = 10;

    private final Next next;
    private final float slop;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable silence = this::giveUp;

    // The fingers as the app knows them, in the order of their indexes
    private int count;
    private final int[] ids = new int[MOST];
    private final MotionEvent.PointerProperties[] properties = new MotionEvent.PointerProperties[MOST];
    private final MotionEvent.PointerCoords[] coords = new MotionEvent.PointerCoords[MOST];
    private final float[] startX = new float[32], startY = new float[32];
    private boolean moved, rescuing;
    /** The phone goes on telling where cancelled fingers are. Stays known from one touch to the next. */
    private boolean goesOn;
    /** Nothing more is wanted from this touch: it became a tap, or was cancelled and may still come back. */
    private boolean over, lost;
    private long downTime, lastTime;
    private int rescued;

    FingerRescue(float slop, Next next) {
        this.slop = slop;
        this.next = next;
        for (int i = 0; i < MOST; i++) {
            properties[i] = new MotionEvent.PointerProperties();
            coords[i] = new MotionEvent.PointerCoords();
        }
    }

    /** How many touches the system had cancelled and the app got back. */
    int rescued() {
        return rescued;
    }

    /** Passes on the event, or what it should have been. */
    void read(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            if (rescuing) giveUp();
            over = lost = moved = false;
            downTime = event.getDownTime();
            count = 0;
        } else if (over) {
            return;
        } else if (rescuing) {
            goesOn = true;
        } else if (lost) {
            // The fingers were there all the time. Those that leave now do not have to land first
            if (action == MotionEvent.ACTION_POINTER_UP || action == MotionEvent.ACTION_UP) return;
            goesOn = true;
            lost = false;
            rescuing = true;
        }
        if (event.getPointerCount() > MOST) {
            next.pass(event);
            return;
        }
        if (action == MotionEvent.ACTION_CANCEL && event.getPointerCount() >= 3) {
            if (!rescuing) rescued++;
            rescuing = true;
            if (!follow(event, -1)) emit(event, MotionEvent.ACTION_MOVE, 0);
            handler.removeCallbacks(silence);
            // The input system marks a touch that it takes away, then hardly anything more is to come
            handler.postDelayed(silence, (event.getFlags() & MotionEvent.FLAG_CANCELED) != 0 ? TAKEN_MS :
                    goesOn && !isTap() ? REST_MS : SILENCE_MS);
            return;
        }
        if (rescuing) {
            handler.removeCallbacks(silence);
            rescuing = false;
            follow(event, action == MotionEvent.ACTION_POINTER_DOWN ? event.getPointerId(event.getActionIndex()) : -1);
        }
        remember(event);
        next.pass(event);
        int gone = action == MotionEvent.ACTION_POINTER_UP ? event.getActionIndex() : -1;
        if (gone >= 0) remove(gone);
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) count = 0;
    }

    /** Lets fingers go up and come down that did so unnoticed. The finger with the id is about to come down by itself. */
    private boolean follow(MotionEvent event, int id) {
        boolean changed = false;
        for (int i = count - 1; i >= 0; i--) {
            if (event.findPointerIndex(ids[i]) < 0) {
                emit(event, count == 1 ? MotionEvent.ACTION_UP : MotionEvent.ACTION_POINTER_UP, i);
                remove(i);
                changed = true;
            }
        }
        for (int i = 0; i < event.getPointerCount(); i++) {
            int known = event.getPointerId(i);
            if (known == id || indexOf(known) >= 0) continue;
            // In the order of their ids, like Android does it
            int at = 0;
            while (at < count && ids[at] < known) at++;
            for (int k = count; k > at; k--) copy(k - 1, k);
            count++;
            read(event, i, at);
            startX[known & 31] = coords[at].x;
            startY[known & 31] = coords[at].y;
            emit(event, count == 1 ? MotionEvent.ACTION_DOWN : MotionEvent.ACTION_POINTER_DOWN, at);
            changed = true;
        }
        for (int i = 0; i < count; i++) {
            int at = event.findPointerIndex(ids[i]);
            if (at >= 0) read(event, at, i);
        }
        note();
        lastTime = event.getEventTime();
        return changed;
    }

    /** Nothing follows any more: a tap when the fingers had only just landed, else the touch ends here. */
    private void giveUp() {
        handler.removeCallbacks(silence);
        if (!rescuing) return;
        rescuing = false;
        boolean tap = isTap();
        over = tap;
        lost = !tap;
        while (tap && count > 0) {
            send(lastTime, count == 1 ? MotionEvent.ACTION_UP : MotionEvent.ACTION_POINTER_UP, count - 1, 0, null);
            count--;
        }
        if (count > 0) send(lastTime, MotionEvent.ACTION_CANCEL, 0, 0, null);
        count = 0;
    }

    /** Whether it would be one if the fingers went up now. */
    private boolean isTap() {
        return !moved && lastTime - downTime <= FRESH_MS;
    }

    private void emit(MotionEvent event, int action, int index) {
        send(event.getEventTime(), action, index, event.getMetaState(), event);
    }

    private int device, source;
    private float precisionX = 1, precisionY = 1;

    private void send(long time, int action, int index, int meta, MotionEvent like) {
        if (count == 0) return;
        if (like != null) {
            device = like.getDeviceId();
            source = like.getSource();
            precisionX = like.getXPrecision();
            precisionY = like.getYPrecision();
        }
        MotionEvent event = MotionEvent.obtain(downTime, time, action | index << MotionEvent.ACTION_POINTER_INDEX_SHIFT, count,
                properties, coords, meta, 0, precisionX, precisionY, device, 0, source, 0);
        next.pass(event);
        event.recycle();
    }

    private void remember(MotionEvent event) {
        count = event.getPointerCount();
        for (int i = 0; i < count; i++) read(event, i, i);
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) {
            int index = event.getActionIndex(), id = event.getPointerId(index) & 31;
            startX[id] = event.getX(index);
            startY[id] = event.getY(index);
        }
        note();
        lastTime = event.getEventTime();
    }

    private void note() {
        for (int i = 0; i < count && !moved; i++) {
            moved = Math.hypot(coords[i].x - startX[ids[i] & 31], coords[i].y - startY[ids[i] & 31]) > slop;
        }
    }

    private void read(MotionEvent event, int from, int to) {
        event.getPointerProperties(from, properties[to]);
        event.getPointerCoords(from, coords[to]);
        ids[to] = properties[to].id;
    }

    private void copy(int from, int to) {
        properties[to].copyFrom(properties[from]);
        coords[to].copyFrom(coords[from]);
        ids[to] = ids[from];
    }

    private int indexOf(int id) {
        for (int i = 0; i < count; i++) {
            if (ids[i] == id) return i;
        }
        return -1;
    }

    private void remove(int index) {
        for (int i = index; i < count - 1; i++) copy(i + 1, i);
        count--;
    }
}

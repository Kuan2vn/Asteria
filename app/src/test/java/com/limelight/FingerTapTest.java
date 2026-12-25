package com.limelight;

import static org.junit.Assert.assertEquals;

import android.view.MotionEvent;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, application = android.app.Application.class)
public class FingerTapTest {
    private final FingerTap tap = new FingerTap(32);
    private int found;

    /** Sends one event with the first count fingers, all moved by shift. */
    private void send(long time, int action, int index, int count, float shift) {
        MotionEvent.PointerProperties[] who = new MotionEvent.PointerProperties[count];
        MotionEvent.PointerCoords[] where = new MotionEvent.PointerCoords[count];
        for (int i = 0; i < count; i++) {
            who[i] = new MotionEvent.PointerProperties();
            who[i].id = i;
            who[i].toolType = MotionEvent.TOOL_TYPE_FINGER;
            where[i] = new MotionEvent.PointerCoords();
            where[i].x = 200 * i + shift;
            where[i].y = 300;
        }
        MotionEvent event = MotionEvent.obtain(1000, 1000 + time, action | index << MotionEvent.ACTION_POINTER_INDEX_SHIFT,
                count, who, where, 0, 0, 1, 1, 0, 0, 0, 0);
        int fingers = tap.read(event);
        if (fingers != 0) found = found * 10 + fingers;
        event.recycle();
    }

    private void down(int fingers, long each) {
        send(0, MotionEvent.ACTION_DOWN, 0, 1, 0);
        for (int i = 1; i < fingers; i++) send(i * each, MotionEvent.ACTION_POINTER_DOWN, i, i + 1, 0);
    }

    private void up(int fingers, long from) {
        for (int i = fingers - 1; i > 0; i--) send(from += 10, MotionEvent.ACTION_POINTER_UP, i, i + 1, 0);
        send(from + 10, MotionEvent.ACTION_UP, 0, 1, 0);
    }

    @Test
    public void threeAndFourFingersAreNoticedOnce() {
        down(3, 20);
        up(3, 120);
        assertEquals(3, found);
        found = 0;
        down(4, 20);
        up(4, 150);
        assertEquals(4, found);
    }

    @Test
    public void otherNumbersAreLeftAlone() {
        for (int fingers : new int[]{1, 2, 5}) {
            down(fingers, 20);
            up(fingers, 120);
        }
        assertEquals(0, found);
    }

    @Test
    public void thumbOnTheScreenPlusTwoQuickTapsIsNotATap() {
        send(0, MotionEvent.ACTION_DOWN, 0, 1, 0);
        send(900, MotionEvent.ACTION_POINTER_DOWN, 1, 2, 0);
        send(920, MotionEvent.ACTION_POINTER_DOWN, 2, 3, 0);
        up(3, 980);
        assertEquals(0, found);
    }

    @Test
    public void swipingAndHoldingAreNotTaps() {
        down(3, 20);
        send(90, MotionEvent.ACTION_MOVE, 0, 3, 80);
        up(3, 150);
        down(3, 20);
        up(3, 600);
        assertEquals(0, found);
    }

    @Test
    public void takenOverByThePhoneIsNotATap() {
        down(3, 20);
        send(100, MotionEvent.ACTION_CANCEL, 0, 3, 0);
        assertEquals(0, found);
    }
}

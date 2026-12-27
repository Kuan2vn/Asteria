package com.limelight;

import static org.junit.Assert.assertEquals;

import android.os.Looper;
import android.view.MotionEvent;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

import java.time.Duration;

/** Letters are what the app sees: D and d down, m move, u and U up, X cancelled, followed by the number of fingers. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, application = android.app.Application.class)
public class FingerRescueTest {
    private enum Phone {PLAIN, CANCELS_THREE, CANCELS_FROM_THREE, TAKES_AWAY, TAKES_AWAY_LATE}

    private final StringBuilder seen = new StringBuilder();
    private final FingerTap tap = new FingerTap(40);
    private int tapped;
    private float lastX;
    private final FingerRescue rescue = new FingerRescue(40, event -> {
        int action = event.getActionMasked(), count = event.getPointerCount();
        String name = action == MotionEvent.ACTION_DOWN ? "D" : action == MotionEvent.ACTION_POINTER_DOWN ? "d" : action == MotionEvent.ACTION_MOVE ? "m" :
                action == MotionEvent.ACTION_POINTER_UP ? "u" : action == MotionEvent.ACTION_UP ? "U" : "X";
        String step = name + count;
        if (seen.length() < 2 || !seen.substring(seen.length() - 2).equals(step)) seen.append(step);
        lastX = event.getX(0);
        int fingers = tap.read(event);
        if (fingers != 0) tapped = fingers;
    });

    private Phone phone;
    private boolean gone;

    private void send(long time, int action, int index, int count, float shift) {
        if (gone) return;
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
        int flags = 0;
        boolean took = phone == Phone.TAKES_AWAY && count == 3 || phone == Phone.TAKES_AWAY_LATE && count == 3 && shift > 60;
        if (took) flags = MotionEvent.FLAG_CANCELED;
        MotionEvent event = MotionEvent.obtain(1000, 1000 + time, action | index << MotionEvent.ACTION_POINTER_INDEX_SHIFT,
                count, who, where, 0, 0, 1, 1, 5, 0, 0x1002, flags);
        if (took || phone == Phone.CANCELS_THREE && count == 3 || phone == Phone.CANCELS_FROM_THREE && count >= 3) {
            event.setAction(MotionEvent.ACTION_CANCEL);
        }
        rescue.read(event);
        event.recycle();
        if (took) gone = true;
    }

    private void touch(Phone phone, int fingers, int hold, float way) {
        this.phone = phone;
        gone = false;
        tapped = 0;
        seen.setLength(0);
        send(0, MotionEvent.ACTION_DOWN, 0, 1, 0);
        for (int i = 1; i < fingers; i++) send(i * 12, MotionEvent.ACTION_POINTER_DOWN, i, i + 1, 0);
        for (int t = 40; t < hold; t += 8) send(t, MotionEvent.ACTION_MOVE, 0, fingers, way * (t - 40) / (hold - 40));
        for (int i = fingers - 1; i > 0; i--) send(hold + (fingers - i) * 9, MotionEvent.ACTION_POINTER_UP, i, i + 1, way);
        send(hold + fingers * 9, MotionEvent.ACTION_UP, 0, 1, way);
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(FingerRescue.SILENCE_MS + 50));
    }

    @Test public void aPhoneThatDoesNotInterfereIsLeftAlone() {
        touch(Phone.PLAIN, 3, 120, 0);
        assertEquals("D1d2d3m3u3u2U1", seen.toString());
        assertEquals(3, tapped);
        assertEquals(0, rescue.rescued());
    }

    @Test public void threeFingersComeBackFromCancelledEvents() {
        touch(Phone.CANCELS_THREE, 3, 120, 0);
        assertEquals("D1d2d3m3u3u2U1", seen.toString());
        assertEquals(3, tapped);
        touch(Phone.CANCELS_THREE, 3, 300, 400);
        assertEquals("D1d2d3m3u3u2U1", seen.toString());
        assertEquals(400, lastX, 1);
        assertEquals(0, tapped);
        assertEquals(2, rescue.rescued());
    }

    @Test public void fourFingersComeBackToo() {
        touch(Phone.CANCELS_THREE, 4, 140, 0);
        assertEquals("D1d2d3d4m4u4u3m3u2U1".replace("u3m3", "m3u3"), seen.toString());
        assertEquals(4, tapped);
        touch(Phone.CANCELS_FROM_THREE, 4, 140, 0);
        assertEquals(4, tapped);
    }

    @Test public void threeFingersThatAreTakenAwayWhileLandingAreATap() {
        touch(Phone.TAKES_AWAY, 3, 120, 0);
        assertEquals("D1d2d3u3u2U1", seen.toString());
        assertEquals(3, tapped);
        // The next touch is not affected
        touch(Phone.PLAIN, 1, 60, 0);
        assertEquals("D1m1U1", seen.toString());
    }

    @Test public void aSwipeThatThePhoneTakesIsCancelled() {
        touch(Phone.TAKES_AWAY_LATE, 3, 300, 400);
        assertEquals("X3", seen.substring(seen.length() - 2));
        assertEquals(0, tapped);
    }

    /** Thumbs on a gamepad may rest without any report from the screen. */
    @Test public void restingFingersKeepTheirButtons() {
        touch(Phone.CANCELS_THREE, 3, 120, 0);
        seen.setLength(0);
        tapped = 0;
        send(0, MotionEvent.ACTION_DOWN, 0, 1, 0);
        send(500, MotionEvent.ACTION_POINTER_DOWN, 1, 2, 0);
        send(900, MotionEvent.ACTION_POINTER_DOWN, 2, 3, 0);
        send(910, MotionEvent.ACTION_MOVE, 0, 3, 0);
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(2000));
        assertEquals("D1d2d3m3", seen.toString());
        send(2950, MotionEvent.ACTION_POINTER_UP, 2, 3, 0);
        send(2960, MotionEvent.ACTION_POINTER_UP, 1, 2, 0);
        send(2970, MotionEvent.ACTION_UP, 0, 1, 0);
        assertEquals("D1d2d3m3u3u2U1", seen.toString());
        assertEquals(0, tapped);
    }

    /** The first time, before it is known that the phone goes on reporting. */
    @Test public void fingersThatWereGivenUpComeBack() {
        phone = Phone.CANCELS_THREE;
        send(0, MotionEvent.ACTION_DOWN, 0, 1, 0);
        send(500, MotionEvent.ACTION_POINTER_DOWN, 1, 2, 0);
        send(900, MotionEvent.ACTION_POINTER_DOWN, 2, 3, 0);
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(FingerRescue.SILENCE_MS + 50));
        assertEquals("D1d2d3X3", seen.toString());
        seen.setLength(0);
        send(1400, MotionEvent.ACTION_MOVE, 0, 3, 20);
        send(1500, MotionEvent.ACTION_POINTER_UP, 2, 3, 20);
        send(1510, MotionEvent.ACTION_POINTER_UP, 1, 2, 20);
        send(1520, MotionEvent.ACTION_UP, 0, 1, 20);
        assertEquals("D1d2d3m3u3u2U1", seen.toString());
        assertEquals(0, tapped);
    }

    @Test public void twoFingersAreNeverTouched() {
        phone = Phone.PLAIN;
        seen.setLength(0);
        send(0, MotionEvent.ACTION_DOWN, 0, 1, 0);
        send(10, MotionEvent.ACTION_POINTER_DOWN, 1, 2, 0);
        send(20, MotionEvent.ACTION_CANCEL, 0, 2, 0);
        assertEquals("D1d2X2", seen.toString());
    }
}

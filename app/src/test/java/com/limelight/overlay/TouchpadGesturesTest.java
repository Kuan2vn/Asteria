package com.limelight.overlay;

import static org.junit.Assert.*;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

/** Lengths in millimetres, one report every 8 ms like a 120 Hz touchscreen. */
public class TouchpadGesturesTest {
    private final List<String> out = new ArrayList<>();
    private final List<Object[]> timers = new ArrayList<>();
    private long now;
    private int movedX, movedY, scrolledY, scrolledX, zoomed;

    private final TouchpadGestures pad = new TouchpadGestures(new TouchpadGestures.Output() {
        @Override public void move(int dx, int dy) { movedX += dx; movedY += dy; }
        @Override public void button(int button, boolean down) { out.add((button == 1 ? "left" : "right") + (down ? "+" : "-")); }
        @Override public void scroll(int vertical, int horizontal) { scrolledY += vertical; scrolledX += horizontal; }
        @Override public void zoom(int amount) { zoomed += amount; }
        @Override public void zoomEnd() { out.add("zoomEnd"); }
        @Override public void tap(int fingers) { out.add("tap" + fingers); }
        @Override public void swipe(int fingers, int right, int down) { out.add("swipe" + fingers + " " + right + " " + down); }
        @Override public void swipeEnd() { out.add("swipeEnd"); }
    }, new TouchpadGestures.Timer() {
        @Override public void start(Runnable runnable, long delay) { timers.add(new Object[]{now + delay, runnable}); }
        @Override public void stop(Runnable runnable) { timers.removeIf(t -> t[1] == runnable); }
    });

    private void pass(long ms) {
        long end = now + ms;
        while (true) {
            Object[] next = null;
            for (Object[] t : timers) if ((long) t[0] <= end && (next == null || (long) t[0] < (long) next[0])) next = t;
            if (next == null) break;
            timers.remove(next);
            now = Math.max(now, (long) next[0]);
            ((Runnable) next[1]).run();
        }
        now = end;
    }

    private void tap(int fingers) {
        for (int i = 0; i < fingers; i++) pad.down(i, 20 + 15 * i, 20, 0, now);
        pass(60);
        for (int i = 0; i < fingers; i++) pad.up(i, now);
    }

    /** All fingers move together from where they landed. */
    private void drag(int fingers, float dx, float dy, int ms) {
        int steps = ms / 8;
        for (int s = 1; s <= steps; s++) {
            pass(8);
            for (int i = 0; i < fingers; i++) pad.set(i, 20 + 15 * i + dx * s / steps, 20 + dy * s / steps);
            pad.moved(now);
        }
    }

    private void land(int fingers) {
        for (int i = 0; i < fingers; i++) pad.down(i, 20 + 15 * i, 20, 0, now);
    }

    private void lift(int fingers) {
        for (int i = 0; i < fingers; i++) pad.up(i, now);
    }

    @Test public void tapsClick() {
        tap(1);
        pass(500);
        assertEquals(List.of("left+", "left-"), out);
        out.clear();
        tap(2);
        pass(500);
        assertEquals(List.of("right+", "right-"), out);
        out.clear();
        tap(3);
        pass(500);
        assertEquals(List.of("tap3"), out);
        assertEquals(0, movedX);
    }

    @Test public void twoTapsAreADoubleClick() {
        tap(1);
        pass(80);
        tap(1);
        pass(500);
        assertEquals(List.of("left+", "left-", "left+", "left-"), out);
    }

    @Test public void tapThenHoldDrags() {
        tap(1);
        pass(80);
        land(1);
        drag(1, 30, 0, 300);
        assertEquals(List.of("left+"), out);
        assertTrue(movedX > 200);
        lift(1);
        assertEquals(List.of("left+", "left-"), out);
    }

    @Test public void aLongPressIsNotATap() {
        land(1);
        pass(600);
        lift(1);
        pass(500);
        assertTrue(out.isEmpty());
    }

    @Test public void slowMovesAreExactAndFastOnesFar() {
        land(1);
        drag(1, 20, 0, 2000);
        int slow = movedX;
        lift(1);
        pass(500);
        movedX = 0;
        land(1);
        drag(1, 20, 0, 80);
        lift(1);
        assertTrue(slow + " " + movedX, slow > 150 && slow < 200 && movedX > slow * 1.7);
        assertEquals(0, movedY);
        assertTrue(out.isEmpty());
    }

    @Test public void twoFingersScrollAndCoast() {
        land(2);
        drag(2, 0, -30, 150);
        int before = scrolledY;
        // Fingers up: the page follows, like on Windows
        assertTrue("" + before, before < -400);
        lift(2);
        pass(3000);
        assertTrue(scrolledY + " after " + before, scrolledY < before - 200);
        assertEquals(0, scrolledX);
        assertTrue(timers.isEmpty());
        assertTrue(out.toString(), out.isEmpty());
    }

    @Test public void restingBeforeLiftingStopsTheScroll() {
        land(2);
        drag(2, 0, 30, 150);
        int before = scrolledY;
        pass(200);
        lift(2);
        pass(3000);
        assertEquals(before, scrolledY);
    }

    @Test public void aTouchStopsCoasting() {
        land(2);
        drag(2, 0, 30, 100);
        lift(2);
        pass(50);
        land(1);
        int stopped = scrolledY;
        pass(1000);
        assertEquals(stopped, scrolledY);
    }

    @Test public void scrollDirectionCanBeTurned() {
        pad.naturalScroll = false;
        land(2);
        drag(2, 0, -30, 150);
        assertTrue(scrolledY > 0);
    }

    @Test public void pinchZooms() {
        land(2);
        for (int s = 1; s <= 20; s++) {
            pass(8);
            pad.set(0, 20 - s, 20);
            pad.set(1, 35 + s, 20);
            pad.moved(now);
        }
        lift(2);
        assertTrue("" + zoomed, zoomed > 200);
        assertEquals(0, scrolledY);
        assertEquals(List.of("zoomEnd"), out);
    }

    @Test public void threeFingersSwitchApps() {
        land(3);
        drag(3, 0, -20, 200);
        lift(3);
        assertEquals(List.of("swipe3 0 -1", "swipeEnd"), out);
        out.clear();
        land(3);
        drag(3, 26, 0, 300);
        lift(3);
        pass(500);
        assertEquals("swipe3 1 0", out.get(0));
        assertTrue(out.toString(), out.size() >= 4);
        assertEquals("swipeEnd", out.get(out.size() - 1));
    }

    @Test public void fourFingersSwitchDesktopsOnce() {
        land(4);
        drag(4, -40, 0, 300);
        lift(4);
        pass(500);
        assertEquals(List.of("swipe4 -1 0", "swipeEnd"), out);
    }

    @Test public void buttonHeldWhileAnotherFingerMoves() {
        pad.down(9, 10, 60, TouchpadGestures.LEFT, now);
        // Until then it could still become a gesture of two fingers
        pass(TouchpadGestures.PRESS_MS + 10);
        land(1);
        drag(1, 20, 5, 200);
        lift(1);
        assertEquals(List.of("left+"), out);
        assertTrue(movedX > 0);
        pad.up(9, now);
        assertEquals(List.of("left+", "left-"), out);
    }

    @Test public void cancelLetsGoOfEverything() {
        tap(1);
        pass(50);
        land(1);
        pass(TouchpadGestures.PRESS_MS + 10);
        pad.down(9, 10, 60, TouchpadGestures.RIGHT, now);
        pass(TouchpadGestures.PRESS_MS + 10);
        pad.cancel();
        pass(1000);
        assertEquals(1, out.stream().filter("left-"::equals).count());
        assertEquals(1, out.stream().filter("right-"::equals).count());
        assertTrue(timers.isEmpty());
    }

    @Test public void liftingOneFingerAfterScrollingDoesNotMoveThePointer() {
        land(2);
        drag(2, 0, 20, 200);
        pad.up(1, now);
        for (int s = 1; s <= 10; s++) {
            pass(8);
            pad.set(0, 20 + s, 40);
            pad.moved(now);
        }
        pad.up(0, now);
        pass(1000);
        assertEquals(0, movedX);
        assertTrue(out.toString(), out.isEmpty());
    }
}

package com.limelight.overlay;

import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Gestures as hands really make them: fingers land and lift one after the other, tremble, roll while they press,
 * start on the button row and turn on the way. Lengths in millimetres, one report every 8 ms.
 */
public class HumanFingersTest {
    private static final int TRIES = 2000;
    private static final float WIDTH = 60, HEIGHT = 41, ROW = 34;

    private final Random random = new Random(7);
    private final List<String> out = new ArrayList<>();
    private final List<Object[]> timers = new ArrayList<>();
    private long now;
    private int movedX, movedY, scrolledX, scrolledY, zoomed;

    private final TouchpadGestures.Output output = new TouchpadGestures.Output() {
        @Override public void move(int dx, int dy) { movedX += dx; movedY += dy; }
        @Override public void button(int button, boolean down) { if (down) out.add(button == 1 ? "left" : "right"); }
        @Override public void scroll(int vertical, int horizontal) { scrolledY += vertical; scrolledX += horizontal; }
        @Override public void zoom(int amount) { zoomed += amount; }
        @Override public void zoomEnd() { }
        @Override public void tap(int fingers) { out.add("tap" + fingers); }
        @Override public void swipe(int fingers, int right, int down) { out.add("swipe" + fingers + " " + right + " " + down); }
        @Override public void swipeEnd() { }
    };
    private TouchpadGestures pad;

    private void fresh() {
        timers.clear();
        out.clear();
        movedX = movedY = scrolledX = scrolledY = zoomed = 0;
        pad = new TouchpadGestures(output, new TouchpadGestures.Timer() {
            @Override public void start(Runnable runnable, long delay) { timers.add(new Object[]{now + delay, runnable}); }
            @Override public void stop(Runnable runnable) { timers.removeIf(t -> t[1] == runnable); }
        });
    }

    private void runUntil(long end) {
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

    private float between(float a, float b) {
        return a + random.nextFloat() * (b - a);
    }

    private final class Finger {
        float x, y, toX, toY, rollX, rollY;
        long down, up;
        boolean landed, lifted;
    }

    /** Plays fingers that go from one place to another while they touch. */
    private void play(List<Finger> fingers) {
        long start = now;
        boolean busy = true;
        while (busy) {
            runUntil(now + 8);
            long t = now - start;
            busy = false;
            boolean any = false;
            for (int i = 0; i < fingers.size(); i++) {
                Finger f = fingers.get(i);
                if (!f.landed && t >= f.down) {
                    f.landed = true;
                    pad.down(i, f.x, f.y, f.y < ROW ? 0 : f.x < WIDTH / 2 ? 1 : 3, now);
                } else if (f.landed && !f.lifted && t < f.up) {
                    float part = (t - f.down) / (float) (f.up - f.down);
                    pad.set(i, f.x + (f.toX - f.x) * part + f.rollX * part + between(-0.06f, 0.06f),
                            f.y + (f.toY - f.y) * part + f.rollY * part + between(-0.06f, 0.06f));
                    any = true;
                }
            }
            if (any) pad.moved(now);
            for (int i = 0; i < fingers.size(); i++) {
                Finger f = fingers.get(i);
                if (f.landed && !f.lifted && t >= f.up) {
                    f.lifted = true;
                    pad.up(i, now);
                }
                if (!f.lifted) busy = true;
            }
        }
        runUntil(now + 1500);
    }

    /** Neighbouring fingers of one hand, the first at x and y, that stay for the time and move by dx and dy. */
    private List<Finger> hand(int count, float x, float y, float dx, float dy, float hold, float stagger, float roll) {
        List<Finger> fingers = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            Finger f = new Finger();
            f.x = Math.min(WIDTH - 1, x + i * between(13, 17));
            f.y = Math.max(1, Math.min(HEIGHT - 1, y + between(-4, 4)));
            float strength = between(0.85f, 1.1f);
            f.toX = f.x + dx * strength + between(-0.6f, 0.6f) * (dx == 0 && dy == 0 ? 0 : 1);
            f.toY = f.y + dy * strength;
            f.rollX = between(-roll, roll);
            f.rollY = between(-roll, roll);
            f.down = (long) between(0, stagger);
            f.up = (long) (hold + between(0, stagger));
            fingers.add(f);
        }
        return fingers;
    }

    private interface Try {
        boolean run();
    }

    private void most(String name, double share, Try attempt) {
        int good = 0;
        for (int i = 0; i < TRIES; i++) {
            fresh();
            if (attempt.run()) good++;
        }
        System.out.println("HUMAN " + name + " " + 100.0 * good / TRIES);
        assertTrue(name + ": " + good + " of " + TRIES, good >= share * TRIES);
    }

    @Test public void twoFingersScrollFromAnywhere() {
        most("scroll", 0.99, () -> {
            boolean up = random.nextBoolean();
            float way = between(8, 22) * (up ? -1 : 1);
            play(hand(2, between(5, 35), up ? between(20, 40) : between(3, 15), between(-2, 2), way, between(90, 500), 45, 0.5f));
            return (up ? scrolledY < -60 : scrolledY > 60) && out.isEmpty() && zoomed == 0;
        });
    }

    @Test public void sidewaysScrolls() {
        most("sideways", 0.98, () -> {
            boolean left = random.nextBoolean();
            play(hand(2, left ? between(18, 30) : between(5, 12), between(5, 30), between(8, 14) * (left ? -1 : 1), between(-1, 1), between(100, 450), 45, 0.5f));
            return (left ? scrolledX > 60 : scrolledX < -60) && out.isEmpty() && zoomed == 0;
        });
    }

    @Test public void aScrollThatStartsCrookedStillScrolls() {
        most("crooked", 0.98, () -> {
            List<Finger> fingers = hand(2, 15, 30, 0, 0, 60, 20, 0);
            // First a sideways twitch, then up
            fresh();
            for (int i = 0; i < 2; i++) pad.down(i, fingers.get(i).x, 25, 0, now);
            float twitch = between(1, 3) * (random.nextBoolean() ? 1 : -1);
            for (int s = 1; s <= 30; s++) {
                runUntil(now + 8);
                for (int i = 0; i < 2; i++) {
                    pad.set(i, fingers.get(i).x + twitch * Math.min(1, s / 4f), 25 - Math.max(0, s - 4) * 0.7f);
                }
                pad.moved(now);
            }
            pad.up(0, now);
            pad.up(1, now);
            runUntil(now + 1500);
            return scrolledY < -200;
        });
    }

    @Test public void tapsWithEveryNumberOfFingers() {
        String[] wanted = {"left", "right", "tap3", "tap4"};
        for (int n = 1; n <= 4; n++) {
            int count = n;
            most("tap" + n, 0.97, () -> {
                play(hand(count, between(3, count == 4 ? 8 : 14), between(6, 29), 0, 0, between(60, n(count)), 45, count == 1 ? 0.7f : 1.1f));
                return out.size() == 1 && out.get(0).equals(wanted[count - 1]) && Math.abs(scrolledY) < 30;
            });
        }
    }

    private static float n(int count) {
        return count == 1 ? 180 : 230;
    }

    @Test public void threeFingersSwipeFromTheLowerEdge() {
        most("swipe up", 0.98, () -> {
            play(hand(3, between(3, 14), between(26, 40), between(-2, 2), -between(12, 25), between(100, 400), 45, 0.5f));
            return out.size() == 1 && out.get(0).equals("swipe3 0 -1");
        });
        most("swipe down", 0.98, () -> {
            play(hand(3, between(3, 14), between(3, 15), between(-2, 2), between(12, 25), between(100, 400), 45, 0.5f));
            return out.size() == 1 && out.get(0).equals("swipe3 0 1");
        });
    }

    @Test public void aPinchWithOneFingerOnlyZooms() {
        most("pinch", 0.97, () -> {
            List<Finger> fingers = hand(2, 12, 20, 0, 0, between(150, 500), 45, 0.2f);
            boolean both = random.nextBoolean();
            float open = between(10, 18);
            fingers.get(1).toX += open;
            if (both) fingers.get(0).toX -= Math.min(open, 11);
            play(fingers);
            return zoomed >= 30 && out.isEmpty();
        });
    }

    @Test public void theButtonsStillWork() {
        most("click", 0.99, () -> {
            boolean left = random.nextBoolean();
            play(hand(1, left ? between(5, 25) : between(35, 55), 38, 0, 0, between(50, 600), 0, 0.4f));
            return out.size() == 1 && out.get(0).equals(left ? "left" : "right");
        });
        most("hold and drag", 0.99, () -> {
            List<Finger> fingers = hand(2, 8, 38, 0, 0, 900, 0, 0.3f);
            Finger mover = fingers.get(1);
            mover.x = 30;
            mover.y = 15;
            mover.toX = 45;
            mover.toY = 18;
            mover.down = (long) between(100, 300);
            mover.up = 800;
            play(fingers);
            return out.size() == 1 && out.get(0).equals("left") && movedX > 80 && scrolledY == 0;
        });
        most("press and pull with one finger", 0.99, () -> {
            Finger f = hand(1, 10, 37, 0, 0, 0, 0, 0).get(0);
            pad.down(0, f.x, 37, 1, now);
            runUntil(now + 200);
            for (int s = 1; s <= 40; s++) {
                runUntil(now + 8);
                pad.set(0, f.x + s * 0.5f, 37 - s * 0.4f);
                pad.moved(now);
            }
            boolean held = out.size() == 1;
            pad.up(0, now);
            runUntil(now + 500);
            return held && movedX > 100 && out.size() == 1;
        });
    }

    @Test public void theLastFingerPointsAgainAfterAScroll() {
        fresh();
        pad.down(0, 20, 30, 0, now);
        pad.down(1, 35, 30, 0, now);
        for (int s = 1; s <= 20; s++) {
            runUntil(now + 8);
            pad.set(0, 20, 30 - s);
            pad.set(1, 35, 30 - s);
            pad.moved(now);
        }
        pad.up(1, now);
        for (int s = 1; s <= 60; s++) {
            runUntil(now + 8);
            pad.set(0, 20 + s * 0.4f, 10);
            pad.moved(now);
        }
        assertTrue("" + movedX, movedX > 100);
    }
}

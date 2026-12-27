package com.limelight;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.graphics.RectF;
import android.os.Looper;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import com.limelight.overlay.OverlayManager;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Touches one after another on a real window with the picture and the floating touchpad, on phones that interfere and not. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, application = android.app.Application.class, qualifiers = "w800dp-h360dp-land-xxhdpi")
public class TouchGateTest {
    private final Random random = new Random(3);
    private final List<String> sent = new ArrayList<>();
    private FrameLayout root;
    private OverlayManager controls;
    private TouchGate gate;
    private RectF pad;
    private float mm;
    private long now = 100000;
    private int scrolled, tapped;
    private boolean cancelsThree;

    @Before public void setUp() {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        root = new FrameLayout(activity);
        View picture = new View(activity);
        picture.setOnTouchListener((v, e) -> {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) sent.add("picture");
            if (e.getActionMasked() == MotionEvent.ACTION_CANCEL) sent.add("cancelled");
            return true;
        });
        root.addView(picture, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        activity.setContentView(root);
        layOut();
        controls = new OverlayManager(activity, root, new OverlayManager.Host() {
            @Override public void setBottomInset(int pixels) { }
            @Override public boolean canFitStream() { return false; }
            @Override public void fitStream() { }
            @Override public void onControlsChanged() { }
            @Override public void key(int virtualKey, boolean down) { if (down) sent.add(Integer.toHexString(virtualKey)); }
            @Override public void mouseButton(int button, boolean down) { if (down) sent.add("m" + button); }
            @Override public void mouseMove(int dx, int dy) { }
            @Override public void scroll(int vertical, int horizontal) { scrolled += vertical; }
            @Override public void gamepad(int buttons, byte lt, byte rt, short lx, short ly, short rx, short ry) { }
            @Override public void app(int code) { }
        });
        controls.show(OverlayManager.TOUCHPAD);
        for (int i = 0; i < 4; i++) {
            layOut();
            pass(50);
        }
        gate = new TouchGate(activity, new TouchGate.Screen() {
            @Override public boolean pass(MotionEvent event) { return root.dispatchTouchEvent(event); }
            @Override public OverlayManager controls() { return controls; }
            @Override public Runnable onTap(int fingers) { return fingers == 3 ? () -> tapped++ : null; }
        });
        mm = controls.pixelsX(1);
        for (float y = 0; y < root.getHeight() && pad == null; y += 10) {
            for (float x = 0; x < root.getWidth() && pad == null; x += 10) pad = controls.touchpadAt(x, y);
        }
        assertTrue("no touchpad", pad != null);
    }

    private void layOut() {
        root.measure(View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, 2400, 1080);
    }

    private void pass(long ms) {
        now += ms;
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms));
    }

    private float between(double a, double b) {
        return (float) (a + random.nextFloat() * (b - a));
    }

    /** Fingers that land and lift one after another, 14 mm apart, the first one at x and y. */
    private void touch(int fingers, float x, float y, float way, int hold) {
        sent.clear();
        scrolled = tapped = 0;
        float[] fx = new float[fingers], fy = new float[fingers];
        List<Integer> order = new ArrayList<>(), down = new ArrayList<>();
        for (int i = 0; i < fingers; i++) {
            fx[i] = x + i * 14 * mm;
            fy[i] = y + between(-2, 2) * mm;
            order.add(random.nextInt(i + 1), i);
        }
        long start = now;
        for (int i : order) {
            down.add(i);
            down.sort(null);
            send(start, down, fx, fy, down.size() == 1 ? MotionEvent.ACTION_DOWN : MotionEvent.ACTION_POINTER_DOWN, down.indexOf(i));
            pass((long) between(0, 20));
        }
        int steps = hold / 8;
        for (int s = 0; s < steps; s++) {
            pass(8);
            for (int i = 0; i < fingers; i++) {
                fx[i] += between(-0.05, 0.05) * mm;
                fy[i] += way / steps;
            }
            send(start, down, fx, fy, MotionEvent.ACTION_MOVE, 0);
        }
        for (int i : order) {
            send(start, down, fx, fy, down.size() == 1 ? MotionEvent.ACTION_UP : MotionEvent.ACTION_POINTER_UP, down.indexOf(i));
            down.remove((Integer) i);
            pass((long) between(0, 20));
        }
        pass(900);
    }

    private void send(long start, List<Integer> down, float[] x, float[] y, int action, int index) {
        int count = down.size();
        MotionEvent.PointerProperties[] who = new MotionEvent.PointerProperties[count];
        MotionEvent.PointerCoords[] where = new MotionEvent.PointerCoords[count];
        for (int i = 0; i < count; i++) {
            who[i] = new MotionEvent.PointerProperties();
            who[i].id = down.get(i);
            who[i].toolType = MotionEvent.TOOL_TYPE_FINGER;
            where[i] = new MotionEvent.PointerCoords();
            where[i].x = x[down.get(i)];
            where[i].y = y[down.get(i)];
        }
        MotionEvent event = MotionEvent.obtain(start, now, action | index << MotionEvent.ACTION_POINTER_INDEX_SHIFT, count, who, where,
                0, 0, 1, 1, 1, 0, InputDevice.SOURCE_TOUCHSCREEN, 0);
        if (cancelsThree && count >= 3) event.setAction(MotionEvent.ACTION_CANCEL);
        gate.dispatch(event);
        event.recycle();
    }

    /** All kinds of gestures in a random row, because what one leaves behind may spoil the next. */
    @Test public void everyGestureWorksAfterEveryOther() {
        int wrong = 0, tries = 1500;
        StringBuilder log = new StringBuilder();
        for (int i = 0; i < tries; i++) {
            cancelsThree = random.nextInt(3) > 0;
            // Up to 10 mm beside the touchpad
            float left = between(pad.left - 10 * mm, pad.right - 25 * mm), top = between(pad.top + 4 * mm, pad.bottom - 4 * mm);
            int kind = random.nextInt(6);
            boolean good;
            switch (kind) {
                case 0:
                    touch(3, left, top, 0, 100);
                    good = sent.toString().endsWith("5b, 53]") && tapped == 0;
                    break;
                case 1:
                    touch(3, left, pad.bottom - 4 * mm, -15 * mm, 200);
                    good = sent.toString().endsWith("5b, 9]") && tapped == 0;
                    break;
                case 2:
                    touch(2, left, pad.top + 4 * mm, 12 * mm, 200);
                    good = scrolled > 100 && !sent.toString().contains("m");
                    break;
                case 3:
                    touch(2, left, top, 0, 90);
                    good = sent.toString().endsWith("m3]");
                    break;
                case 4:
                    // On the picture, far from the touchpad
                    touch(3, between(2 * mm, pad.left - 45 * mm), between(100, 900), 0, 120);
                    good = tapped == 1 && sent.toString().equals("[picture, cancelled]");
                    break;
                default:
                    touch(1, between(2 * mm, pad.left - 15 * mm), between(100, 900), 0, 60);
                    good = sent.toString().equals("[picture]") && tapped == 0;
            }
            if (!good) {
                wrong++;
                if (log.length() < 600) log.append(i).append(": kind ").append(kind).append(' ').append((left - pad.left) / mm).append(' ').append(sent)
                        .append(" s").append(scrolled).append(" t").append(tapped).append(cancelsThree ? " c\n" : "\n");
            }
        }
        System.out.println("HUMAN gate wrong " + wrong + " of " + tries);
        assertEquals(log.toString(), 0, wrong);
    }
}

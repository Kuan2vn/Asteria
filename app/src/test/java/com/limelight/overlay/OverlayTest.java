package com.limelight.overlay;

import static com.limelight.overlay.InputCodes.*;
import static org.junit.Assert.*;

import android.content.Context;
import android.graphics.RectF;
import android.os.Looper;
import android.util.DisplayMetrics;

import androidx.test.core.app.ApplicationProvider;

import com.limelight.GameMenu;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

import java.lang.reflect.Field;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Config(sdk = {33}, shadows = {com.limelight.shadows.ShadowMoonBridge.class, com.limelight.shadows.ShadowGameManager.class})
@RunWith(RobolectricTestRunner.class)
public class OverlayTest {
    /** Glass in millimetres: OnePlus 15, Oppo Pad Pro, a small old phone, a floating window. */
    private static final float[][] SCREENS = {{156, 72}, {273, 193}, {110, 62}, {90, 60}};

    private Context context;
    private final List<String> sent = new ArrayList<>();
    private final InputDispatcher dispatcher = new InputDispatcher(new InputSink() {
        @Override public void key(int virtualKey, boolean down) { sent.add(Integer.toHexString(virtualKey) + (down ? "+" : "-")); }
        @Override public void mouseButton(int button, boolean down) { sent.add("m" + button + (down ? "+" : "-")); }
        @Override public void mouseMove(int dx, int dy) { }
        @Override public void scroll(int vertical, int horizontal) { sent.add("w" + vertical + "," + horizontal); }
        @Override public void gamepad(int buttons, byte lt, byte rt, short lx, short ly, short rx, short ry) {
            String state = "pad " + Integer.toHexString(buttons) + " " + (lt & 0xFF) + " " + (rt & 0xFF) + " " + lx + " " + ly +
                    (rx != 0 || ry != 0 ? " right " + rx + " " + ry : "");
            if (sent.isEmpty() || !sent.get(sent.size() - 1).equals(state)) sent.add(state);
        }
        @Override public void app(int code) { sent.add("app" + Integer.toHexString(code)); }
    });

    @Before public void setUp() {
        context = ApplicationProvider.getApplicationContext();
    }

    private static void pass(int ms) {
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms));
    }

    private static DisplayMetrics metrics() {
        DisplayMetrics metrics = new DisplayMetrics();
        metrics.xdpi = metrics.ydpi = metrics.densityDpi = 450;
        metrics.density = 450 / 160f;
        return metrics;
    }

    @Test public void templatesFitEveryScreenWithoutOverlaps() {
        for (int template = 0; template <= OverlayLayout.PSP; template++) {
            for (float[] screen : SCREENS) {
                OverlayLayout layout = OverlayLayout.create(template, "x", screen[0], screen[1]);
                for (int turn = 0; turn < 2; turn++) {
                    float width = screen[turn], height = screen[1 - turn];
                    String where = "template " + template + " on " + width + "x" + height;
                    List<RectF> places = new ArrayList<>();
                    for (OverlayItem item : layout.items) {
                        RectF r = layout.place(item, width, height);
                        assertTrue(where + " outside: " + item.title(context) + r,
                                r.left >= -0.01f && r.top >= -0.01f && r.right <= width + 0.01f && r.bottom <= height + 0.01f);
                        for (int i = 0; i < places.size(); i++) {
                            RectF both = new RectF(), other = places.get(i);
                            // The camera area lies under the rest, and round things may share empty corners
                            boolean apart = layout.items.get(i).free ||
                                    isRound(layout, item) && isRound(layout, layout.items.get(i)) && Math.hypot(r.centerX() - other.centerX(), r.centerY() - other.centerY()) >
                                            (r.width() + other.width()) / 2 - 0.6f;
                            if (!apart && both.setIntersect(other, r)) {
                                assertTrue(where + ": " + layout.items.get(i).title(context) + places.get(i) + " / " + item.title(context) + r,
                                        both.width() < 0.6f || both.height() < 0.6f);
                            }
                        }
                        places.add(r);
                    }
                }
            }
        }
    }

    private static boolean isRound(OverlayLayout layout, OverlayItem item) {
        return item.type.equals(OverlayItem.STICK) || ButtonShape.of(item.shape, layout.shape, item.singleCode(),
                item.landscape.width, item.landscape.height).equals(ButtonShape.ROUND);
    }

    /** A game can ask for any of them. */
    @Test public void presetsHaveEveryButton() {
        for (int template = OverlayLayout.SHOOTER; template <= OverlayLayout.FIGHTING; template++) {
            Set<Integer> codes = new HashSet<>();
            for (OverlayItem item : OverlayLayout.create(template, "x", 156, 72).items) {
                assertTrue(item.isGamepad());
                codes.add(item.singleCode());
            }
            for (int code = PAD_A; code <= PAD_RT; code++) assertTrue(template + " without " + InputCodes.label(context, code), codes.contains(code));
            assertTrue(codes.contains(PAD_START) && codes.contains(PAD_BACK));
        }
    }

    @Test public void allButtonsGrowTogether() {
        OverlayLayout layout = OverlayLayout.create(OverlayLayout.SHOOTER, "x", 273, 193);
        layout.adopt(273, 193);
        OverlayLayout before = layout.copy();
        layout.resize(before, 1.2f, 273, 193);
        layout.resize(before, 1.2f, 273, 193);
        for (int i = 0; i < layout.items.size(); i++) {
            assertEquals(before.place(before.items.get(i), 273, 193).width() * 1.2f, layout.place(layout.items.get(i), 273, 193).width(), 0.1f);
        }
    }

    private ItemView view(OverlayItem item, int side) {
        ItemView view = new ItemView(context, item, dispatcher, (x, y) -> null, new Mm(metrics()));
        view.setLook(OverlayTheme.find("glass"), new OverlayLayout());
        view.layout(0, 0, side, side);
        return view;
    }

    private static boolean touch(ItemView view, int action, float x, float y) {
        android.view.MotionEvent event = android.view.MotionEvent.obtain(1000, 1000, action, x, y, 0);
        boolean taken = view.onTouchEvent(event);
        event.recycle();
        return taken;
    }

    @Test public void oneFingerShootsAndAims() {
        float mm = new Mm(metrics()).x;
        ItemView view = view(OverlayItem.button(PAD_RT).shape(ButtonShape.ROUND).drag(OverlayItem.PAD_RIGHT), 200);
        // The empty corner beside a round button belongs to what is behind it
        assertFalse(touch(view, 0, 5, 5));
        assertTrue(sent.isEmpty());
        assertTrue(touch(view, 0, 100, 100));
        assertEquals(List.of("pad 0 0 255 0 0"), sent);
        touch(view, 2, 100 + 0.3f * mm, 100);
        assertEquals(1, sent.size());
        touch(view, 2, 100 + 40 * mm, 100);
        assertEquals("pad 0 0 255 0 0 right 32766 0", sent.get(sent.size() - 1));
        // Turning back works at once
        touch(view, 2, 100 + 30 * mm, 100);
        assertTrue(sent.get(sent.size() - 1), sent.get(sent.size() - 1).contains("right -"));
        touch(view, 1, 100 + 30 * mm, 100);
        assertEquals("pad 0 0 0 0 0", sent.get(sent.size() - 1));
    }

    @Test public void pushingBeyondTheRimRuns() {
        ItemView view = view(OverlayItem.control(OverlayItem.STICK, OverlayItem.PAD_LEFT).push(PAD_L3), 200);
        touch(view, 0, 100, 100);
        touch(view, 2, 100, 10);
        assertEquals("pad 0 0 0 0 32766", sent.get(sent.size() - 1));
        touch(view, 2, 100, -20);
        assertEquals("pad " + Integer.toHexString(InputCodes.padFlag(PAD_L3)) + " 0 0 0 32766", sent.get(sent.size() - 1));
        touch(view, 2, 100, 20);
        assertEquals("pad 0 0 0 0 32766", sent.get(sent.size() - 1));
        touch(view, 2, 100, -20);
        touch(view, 1, 100, -20);
        assertEquals("pad 0 0 0 0 0", sent.get(sent.size() - 1));
    }

    /** Down, down and right, then right with X held longer. */
    @Test public void sticksAndHoldsWorkInMacros() {
        List<OverlayItem.Step> steps = new ArrayList<>();
        steps.add(new OverlayItem.Step(PAD_LS_UP + 1));
        steps.add(new OverlayItem.Step(PAD_LS_UP + 1, PAD_LS_UP + 3));
        OverlayItem.Step last = new OverlayItem.Step(PAD_LS_UP + 3);
        last.hold = 500;
        steps.add(last);
        dispatcher.play(this, steps, false);
        assertEquals("pad 0 0 0 0 -32766", sent.get(sent.size() - 1));
        pass(400);
        assertEquals("pad 0 0 0 32766 0", sent.get(sent.size() - 1));
        assertTrue(sent.contains("pad 0 0 0 32766 -32766"));
        pass(400);
        assertEquals("pad 0 0 0 0 0", sent.get(sent.size() - 1));
    }

    @Test public void jsonKeepsEverything() throws Exception {
        OverlayLayout layout = OverlayLayout.create(OverlayLayout.GAMEPAD_AND_SHORTCUTS, "Của tôi", 156, 72);
        OverlayItem macro = OverlayItem.button(VK_CTRL, (int) 'C').at(0.5f, 0.5f, 1, 2, 12, 8);
        macro.steps.add(OverlayItem.Step.pause(250));
        macro.steps.add(new OverlayItem.Step(VK_CTRL, (int) 'V'));
        macro.label = "Chép";
        macro.opacity = 80;
        macro.repeat = true;
        macro.steps.get(0).hold = 300;
        macro.shape(ButtonShape.PILL).drag(OverlayItem.MOUSE).push(PAD_L3);
        layout.items.add(macro);
        layout.theme = "neon";
        layout.shape = ButtonShape.HEXAGON;
        layout.dpad = ButtonShape.ARROWS;
        String json = layout.toJson().toString();
        OverlayLayout back = OverlayLayout.fromJson(new org.json.JSONObject(json));
        assertEquals(json, back.toJson().toString());
        OverlayItem same = back.items.get(back.items.size() - 1);
        assertEquals(300, same.steps.get(0).hold);
        assertEquals("pill mouse " + PAD_L3, same.shape + " " + same.drag + " " + same.push);
        assertEquals("hexagon arrows", back.shape + " " + back.dpad);
        assertEquals(Integer.valueOf(80), back.items.get(back.items.size() - 1).opacity);
        assertNull(back.items.get(0).opacity);
    }

    @Test public void editingOneOrientationKeepsTheOther() {
        OverlayLayout layout = OverlayLayout.create(OverlayLayout.GAMEPAD, "x", 156, 72);
        OverlayItem a = layout.items.get(3);
        RectF before = layout.place(a, 156, 72), upright = layout.place(a, 72, 156);
        layout.adopt(72, 156);
        assertEquals(upright.centerX(), layout.place(a, 72, 156).centerX(), 0.05f);
        assertEquals(upright.centerY(), layout.place(a, 72, 156).centerY(), 0.05f);
        layout.setPlace(a, new RectF(10, 10, 20, 20), 72, 156);
        assertEquals(before.toString(), layout.place(a, 156, 72).toString());
        assertEquals(15, layout.place(a, 72, 156).centerX(), 0.05f);
    }

    @Test public void aRowInTheMiddleStaysTogetherAfterEditing() {
        OverlayLayout layout = OverlayLayout.create(OverlayLayout.GAMEPAD_AND_SHORTCUTS, "x", 156, 72);
        layout.adopt(154, 72);
        // With the keyboard in the lower half
        RectF esc = layout.place(layout.items.get(16), 156, 36), enter = layout.place(layout.items.get(21), 156, 36);
        assertEquals("Esc", layout.items.get(16).title(context));
        assertEquals(78, (esc.centerX() + enter.centerX()) / 2, 0.1f);
        assertTrue(enter.right - esc.left < 50);
    }

    /** Every key once, and nothing a shortcut could need is out of reach. */
    @Test public void keyboardAndPickerPagesHoldEveryKey() throws Exception {
        KeyboardView view = new KeyboardView(context, new Mm(metrics()), false, (code, down) -> { });
        view.layout(0, 0, 1400, 572);
        Field rows = KeyboardView.class.getDeclaredField("rows");
        rows.setAccessible(true);
        Set<Integer> codes = new HashSet<>();
        for (List<?> row : (List<List<?>>) rows.get(view)) {
            float weight = 0;
            for (Object key : row) {
                Field w = key.getClass().getDeclaredField("weight"), c = key.getClass().getDeclaredField("code");
                w.setAccessible(true);
                c.setAccessible(true);
                weight += w.getFloat(key);
                assertTrue("twice " + c.getInt(key), codes.add(c.getInt(key)));
            }
            assertEquals(KeyboardView.COLUMNS, weight, 0.001f);
        }
        assertFalse(codes.contains(0xA1) || codes.contains(0xA3) || codes.contains(0xA5));
        for (int[] page : new int[][]{MOUSE, MEDIA, EXTRA, GAMEPAD, APP}) {
            for (int code : page) {
                assertTrue("twice " + code, codes.add(code));
                assertFalse(InputCodes.label(context, code).isEmpty());
            }
        }
        for (int code : new int[]{0x2C, 0x2D, 0x21, 0x22, 0x23, 0x24, 0x5D, 0xC0, 0xA1, 0xA3, 0xA5, 0xAD, 0xAE, 0xAF}) {
            assertTrue(codes.contains(code));
        }
    }

    @Test public void sharedKeysGoUpOnce() {
        dispatcher.press(VK_CTRL);
        dispatcher.press(VK_CTRL);
        dispatcher.release(VK_CTRL);
        assertEquals(List.of("a2+"), sent);
        dispatcher.release(VK_CTRL);
        dispatcher.release(VK_CTRL);
        assertEquals(List.of("a2+", "a2-"), sent);
    }

    @Test public void macroPlaysInOrder() {
        List<OverlayItem.Step> steps = new ArrayList<>();
        steps.add(new OverlayItem.Step(VK_LWIN, (int) 'R'));
        steps.add(OverlayItem.Step.pause(500));
        steps.add(new OverlayItem.Step(MOUSE_LEFT));
        dispatcher.play(this, steps, false);
        pass(400);
        assertEquals(List.of("5b+", "52+", "52-", "5b-"), sent);
        assertTrue(dispatcher.isPlaying(this));
        pass(1000);
        assertEquals(List.of("5b+", "52+", "52-", "5b-", "m1+", "m1-"), sent);
        assertFalse(dispatcher.isPlaying(this));
    }

    @Test public void loopStopsWithNothingHeld() {
        List<OverlayItem.Step> steps = new ArrayList<>();
        steps.add(new OverlayItem.Step((int) 'E'));
        dispatcher.play(this, steps, true);
        pass(1000);
        dispatcher.stop(this);
        int count = sent.size();
        pass(1000);
        assertEquals(count, sent.size());
        assertTrue(count > 10);
        assertEquals("45-", sent.get(count - 1));
    }

    @Test public void wheelRepeatsAndEverythingIsReleased() {
        dispatcher.press(WHEEL_UP);
        pass(1000);
        assertTrue(sent.size() > 5);
        dispatcher.press(VK_ALT);
        dispatcher.press(PAD_A);
        dispatcher.press(PAD_RT);
        dispatcher.stick(true, 1, -1);
        sent.clear();
        dispatcher.releaseAll();
        pass(1000);
        assertTrue(sent.toString(), sent.contains("a4-"));
        assertEquals("pad 0 0 0 0 0", sent.get(sent.size() - 1));
        assertFalse(sent.toString(), sent.contains("w120,0"));
    }

    @Test public void oldButtonsAreKept() {
        context.getSharedPreferences("OSC", 0).edit()
                .putString("6", "{\"LEFT\":2400,\"TOP\":900,\"WIDTH\":200,\"HEIGHT\":200,\"ENABLED\":true}")
                .putString("12", "{\"LEFT\":100,\"TOP\":800,\"WIDTH\":400,\"HEIGHT\":400,\"ENABLED\":true}")
                .putString("9", "{\"LEFT\":0,\"TOP\":0,\"WIDTH\":200,\"HEIGHT\":200,\"ENABLED\":false}").apply();
        context.getSharedPreferences("OSC_Keyboard", 0).edit()
                .putString("key_66", "{\"LEFT\":1000,\"TOP\":100,\"WIDTH\":150,\"HEIGHT\":150}")
                .putString("m_s_3", "{\"LEFT\":1200,\"TOP\":100,\"WIDTH\":150,\"HEIGHT\":150}")
                .putString("custom_7", "{\"LEFT\":1400,\"TOP\":100,\"WIDTH\":150,\"HEIGHT\":150}")
                .putString("broken", "{").apply();
        context.getSharedPreferences(GameMenu.PREF_NAME, 0).edit().putString(GameMenu.KEY_NAME,
                "{\"data\":[{\"id\":\"7\",\"name\":\"Lưu\",\"sticky\":false,\"keys\":[\"0xA2\",\"0x53\"]}]}").apply();
        OverlayStore store = new OverlayStore(context);
        LayoutImport.firstLayouts(context, store, 2772, 1272, new Mm(metrics()));
        assertEquals(3, store.layouts.size());
        assertEquals("the own layout is the one shown", 2, store.activeIndex());
        OverlayLayout old = store.active();
        Set<String> names = new HashSet<>();
        for (OverlayItem item : old.items) names.add(item.title(context) + (item.toggle ? "*" : ""));
        assertEquals(5, names.size());
        assertTrue(names.toString(), names.contains("A") && names.contains("Lưu") && names.contains("Enter"));
        assertTrue(names.toString(), names.stream().anyMatch(n -> n.endsWith("*")));
        for (OverlayItem item : old.items) {
            if (!item.title(context).equals("A")) continue;
            RectF r = old.place(item, old.landscapeWidth, old.landscapeHeight);
            assertEquals(2500, r.centerX() * 450 / 25.4, 2);
            assertEquals(1000, r.centerY() * 450 / 25.4, 2);
        }
        // Stays after a restart
        assertEquals(3, new OverlayStore(context).layouts.size());
    }

    @Test public void exportedLayoutComesBack() throws Exception {
        OverlayStore store = new OverlayStore(context);
        store.add(OverlayLayout.create(OverlayLayout.GAMEPAD, "Đua xe", 156, 72));
        String text = LayoutImport.export(context);
        assertEquals("Đua xe 2", LayoutImport.importFile(context, text));
        assertEquals(2, new OverlayStore(context).layouts.size());
        assertThrows(org.json.JSONException.class, () -> LayoutImport.importFile(context, "{\"a\":\"b\"}"));
        assertThrows(org.json.JSONException.class, () -> LayoutImport.importFile(context, "no json"));
        assertEquals(2, new OverlayStore(context).layouts.size());
    }

    @Test public void theLastLayoutStays() {
        OverlayStore store = new OverlayStore(context);
        for (int i = 0; i < 3; i++) store.add(OverlayLayout.create(OverlayLayout.EMPTY, "x", 156, 72));
        assertEquals("x 3", store.active().name);
        store.activate(0);
        store.remove(0);
        assertEquals("x 2", store.active().name);
        store.remove(1);
        store.remove(0);
        assertEquals(1, store.layouts.size());
        assertEquals("x 2", store.active().name);
    }
}

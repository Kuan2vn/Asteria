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
            String state = "pad " + Integer.toHexString(buttons) + " " + (lt & 0xFF) + " " + (rt & 0xFF) + " " + lx + " " + ly;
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
        for (int template = 0; template < 3; template++) {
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
                            RectF both = new RectF();
                            if (both.setIntersect(places.get(i), r)) {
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

    @Test public void jsonKeepsEverything() throws Exception {
        OverlayLayout layout = OverlayLayout.create(OverlayLayout.GAMEPAD_AND_SHORTCUTS, "Của tôi", 156, 72);
        OverlayItem macro = OverlayItem.button(VK_CTRL, (int) 'C').at(0.5f, 0.5f, 1, 2, 12, 8);
        macro.steps.add(OverlayItem.Step.pause(250));
        macro.steps.add(new OverlayItem.Step(VK_CTRL, (int) 'V'));
        macro.label = "Chép";
        macro.opacity = 80;
        macro.repeat = true;
        layout.items.add(macro);
        layout.theme = "neon";
        String json = layout.toJson().toString();
        OverlayLayout back = OverlayLayout.fromJson(new org.json.JSONObject(json));
        assertEquals(json, back.toJson().toString());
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

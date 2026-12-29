package com.limelight.overlay;

import static com.limelight.overlay.InputCodes.*;
import static org.junit.Assert.*;

import android.content.Context;
import android.graphics.RectF;
import android.os.Looper;
import android.util.DisplayMetrics;

import androidx.test.core.app.ApplicationProvider;

import com.limelight.GameMenu;
import com.limelight.R;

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
    /** Glass in millimetres: OnePlus 15, OnePlus Pad Pro. */
    private static final float[] PHONE = {156.5f, 71.8f}, TABLET = {250, 177};
    /** Also an old 16:9 phone and a small one, a wide 21:9 one, tablets of 8.8, 11, 13 and 14.6 inches, a foldable inside, a floating window. */
    private static final float[][] SCREENS = {PHONE, TABLET, {122, 68.5f}, {110, 62}, {126, 58}, {166, 71}, {189, 118}, {237, 148}, {275, 206}, {314, 196},
            {147, 141}, {90, 60}};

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

    private void fits(String where, OverlayLayout layout, Area area) {
        List<RectF> places = layout.places(area);
        for (int n = 0; n < places.size(); n++) {
            RectF r = places.get(n);
            OverlayItem item = layout.items.get(n);
            assertTrue(where + " outside: " + item.title(context) + r,
                    r.left >= -0.01f && r.top >= -0.01f && r.right <= area.width + 0.01f && r.bottom <= area.height + 0.01f);
            for (int i = 0; i < n; i++) {
                RectF both = new RectF(), other = places.get(i);
                // The camera area lies under the rest, and round things may share empty corners
                boolean apart = layout.items.get(i).isZone() ||
                        isRound(layout, item) && isRound(layout, layout.items.get(i)) && Math.hypot(r.centerX() - other.centerX(), r.centerY() - other.centerY()) >
                                (r.width() + other.width()) / 2 - 0.6f;
                if (!apart && both.setIntersect(other, r)) {
                    assertTrue(where + ": " + layout.items.get(i).title(context) + places.get(i) + " / " + item.title(context) + r,
                            both.width() < 0.6f || both.height() < 0.6f);
                }
            }
        }
    }

    @Test public void templatesFitEveryScreenWithoutOverlaps() {
        for (int template = 0; template <= OverlayLayout.LEFT_AIM; template++) {
            for (float[] screen : SCREENS) {
                OverlayLayout layout = OverlayLayout.create(template, "x", screen[0], screen[1]);
                for (int turn = 0; turn < 2; turn++) {
                    fits("template " + template + " on " + screen[turn] + "x" + screen[1 - turn], layout, new Area(screen[turn], screen[1 - turn]));
                }
            }
        }
    }

    /** Wherever the thumbs rest, nothing lies on something else or leaves the screen. */
    @Test public void templatesFollowTheThumbs() {
        float[][] thumbs = {{12, 15}, {25, 30}, {38, 55}, {45, 100}};
        for (int template = 0; template <= OverlayLayout.LEFT_AIM; template++) {
            for (float[] screen : SCREENS) {
                OverlayLayout layout = OverlayLayout.create(template, "x", screen[0], screen[1]);
                for (int turn = 0; turn < 2; turn++) {
                    for (float[] left : thumbs) {
                        for (float[] right : thumbs) {
                            for (float size : new float[]{0.7f, 1}) {
                                Area area = new Area(screen[turn], screen[1 - turn]);
                                area.left = left;
                                area.right = right;
                                area.size = size;
                                fits("template " + template + " on " + area.width + "x" + area.height + " thumbs " + left[0] + " " + right[0] + " size " + size, layout, area);
                            }
                        }
                    }
                }
            }
        }
    }

    private static RectF find(OverlayLayout layout, String type, String target, Area area) {
        for (OverlayItem item : layout.items) {
            if (item.type.equals(type) && item.target.equals(target) && !item.free) return layout.place(item, area);
        }
        throw new AssertionError(type + " " + target);
    }

    /** The stick goes under the thumb that was shown, on the tablet as on the phone, and editing does not move it again. */
    @Test public void sticksLieUnderTheThumbs() {
        for (float[] screen : new float[][]{PHONE, TABLET}) {
            OverlayLayout layout = OverlayLayout.create(OverlayLayout.SHOOTER, "x", screen[0], screen[1]);
            Area area = new Area(screen[0], screen[1]);
            area.left = new float[]{27, 29};
            area.right = new float[]{30, 31};
            area.size = 0.9f;
            for (int i = 0; i < 2; i++) {
                RectF left = find(layout, OverlayItem.STICK, OverlayItem.PAD_LEFT, area), right = find(layout, OverlayItem.STICK, OverlayItem.PAD_RIGHT, area);
                assertEquals(27, left.centerX(), 0.1f);
                assertEquals(screen[1] - 29, left.centerY(), 0.1f);
                assertEquals(screen[0] - 30, right.centerX(), 0.1f);
                assertEquals(screen[1] - 31, right.centerY(), 0.1f);
                layout.adopt(area);
            }
            // Edited here, it still follows when the hands move
            area.left = new float[]{29, 33};
            assertEquals(29, find(layout, OverlayItem.STICK, OverlayItem.PAD_LEFT, area).centerX(), 0.1f);
        }
    }

    /** Buttons are as large as a thumb needs, no matter how many pixels or inches there are. */
    @Test public void buttonsSuitThumbsOnEveryScreen() {
        for (float[] screen : new float[][]{PHONE, TABLET, {166, 71}, {189, 118}, {237, 148}, {275, 206}, {314, 196}, {147, 141}}) {
            OverlayLayout layout = OverlayLayout.create(OverlayLayout.SHOOTER, "x", screen[0], screen[1]);
            Area area = new Area(screen[0], screen[1]);
            String where = screen[0] + "x" + screen[1];
            for (int i = 0; i < layout.items.size(); i++) {
                RectF r = layout.places(area).get(i);
                if (r.centerY() > screen[1] / 3 && !layout.items.get(i).free) assertTrue(where + layout.items.get(i).title(context) + r, Math.min(r.width(), r.height()) >= 9);
            }
            RectF stick = find(layout, OverlayItem.STICK, OverlayItem.PAD_LEFT, area);
            assertTrue(where + stick, stick.centerX() >= 20 && stick.centerX() <= 32 && stick.width() <= 30);
            // A tablet is held further up than a phone
            assertTrue(where + stick, screen[1] < 100 ? screen[1] - stick.centerY() < 30 : screen[1] - stick.centerY() > 38);
        }
    }

    /** OnePlus 15 has its hole in the middle of a short side, on the left or, turned around, on the right. */
    @Test public void nothingLiesOnTheCameraHole() {
        for (int template = 0; template <= OverlayLayout.LEFT_AIM; template++) {
            for (float x : new float[]{2, PHONE[0] - 7}) {
                OverlayLayout layout = OverlayLayout.create(template, "x", PHONE[0], PHONE[1]);
                Area area = new Area(PHONE[0], PHONE[1]);
                RectF hole = new RectF(x, 33, x + 5, 38);
                area.holes.add(hole);
                fits("template " + template + " beside the hole", layout, area);
                for (int i = 0; i < layout.items.size(); i++) {
                    RectF r = layout.places(area).get(i);
                    assertFalse("template " + template + " " + layout.items.get(i).title(context) + r, !layout.items.get(i).free && RectF.intersects(r, hole));
                }
                // Whatever has been arranged by hand stays there
                layout.adopt(new Area(PHONE[0], PHONE[1]));
                assertEquals(layout.places(new Area(PHONE[0], PHONE[1])).toString(), layout.places(area).toString());
            }
        }
    }

    /** A layout from the tablet can be used on the phone, on the outer screen of a foldable, and the other way round. */
    @Test public void layoutsMoveBetweenScreens() {
        float[][] screens = {PHONE, TABLET, {147, 141}, {140, 62}, {314, 196}};
        for (float[] from : screens) {
            for (float[] to : screens) {
                for (LayoutPresets.Preset preset : LayoutPresets.ALL) {
                    if (preset.template == OverlayLayout.EMPTY) continue;
                    OverlayLayout layout = OverlayLayout.create(preset.template, "x", from[0], from[1]);
                    String where = "template " + preset.template + " from " + from[0] + " to " + to[0];
                    fits(where, layout, new Area(to[0], to[1]));
                }
                OverlayLayout layout = OverlayLayout.create(OverlayLayout.SHOOTER, "x", from[0], from[1]);
                float moved = find(layout, OverlayItem.STICK, OverlayItem.PAD_LEFT, new Area(to[0], to[1])).width();
                float own = find(OverlayLayout.create(OverlayLayout.SHOOTER, "x", to[0], to[1]), OverlayItem.STICK, OverlayItem.PAD_LEFT, new Area(to[0], to[1])).width();
                assertTrue(from[0] + " to " + to[0] + ": " + moved + " instead of " + own, moved > own * 0.8f && moved < own * 1.02f);
                Area held = new Area(to[0], to[1]);
                held.left = new float[]{50, 60};
                assertEquals(moved, find(layout, OverlayItem.STICK, OverlayItem.PAD_LEFT, held).width(), 0.01f);
            }
        }
    }

    @Test public void theFitIsKeptForEachScreen() {
        OverlayStore store = new OverlayStore(context);
        OverlayStore.Screen phone = store.screen(1272, 2772);
        phone.correction = 1.25f;
        phone.wide.size = 0.9f;
        phone.wide.left = new float[]{400, 500};
        store.saveScreens();
        OverlayStore again = new OverlayStore(context);
        OverlayStore.Screen back = again.screen(2772, 1272);
        assertEquals(1.25f, back.correction, 0.001f);
        assertEquals(0.9f, back.wide.size, 0.001f);
        assertEquals(500, back.wide.left[1], 0.001f);
        assertNull(back.wide.right);
        assertNull(back.upright.left);
        assertEquals(1, again.screen(3000, 2120).correction, 0);
        DisplayMetrics metrics = metrics();
        Mm mm = new Mm(metrics);
        float before = mm.x;
        mm.read(metrics, 1.25f);
        assertEquals(before * 1.25f, mm.x, 0.001f);
    }

    private static boolean isRound(OverlayLayout layout, OverlayItem item) {
        return item.type.equals(OverlayItem.STICK) || ButtonShape.of(item.shape, layout.shape, item.singleCode(),
                item.landscape.width, item.landscape.height).equals(ButtonShape.ROUND);
    }

    /** A game can ask for any of them. */
    @Test public void presetsHaveEveryButton() {
        for (int template = OverlayLayout.SHOOTER; template <= OverlayLayout.LEFT_AIM; template++) {
            if (template == OverlayLayout.PSP) continue;
            Set<Integer> codes = new HashSet<>();
            for (OverlayItem item : OverlayLayout.create(template, "x", 156, 72).items) {
                assertTrue(item.isGamepad());
                codes.add(item.singleCode());
            }
            for (int code = PAD_A; code <= PAD_RT; code++) assertTrue(template + " without " + InputCodes.label(context, code), codes.contains(code));
            assertTrue(codes.contains(PAD_START) && codes.contains(PAD_BACK));
        }
    }

    /** The names a host may give the games, and the button that has to run in each of them. */
    @Test public void everyGameHasItsPreset() {
        Object[][] games = {{"Baldur's Gate 3", OverlayLayout.TACTICS, 0}, {"Red Dead Redemption 2", OverlayLayout.OPEN_WORLD, PAD_A},
                {"Grand Theft Auto V Enhanced", OverlayLayout.OPEN_WORLD, PAD_A}, {"GTA 5", OverlayLayout.OPEN_WORLD, PAD_A},
                {"Devil May Cry 5", OverlayLayout.STYLISH, 0}, {"Batman\u2122: Arkham Knight", OverlayLayout.SWORD, PAD_A},
                {"ELDEN RING", OverlayLayout.ACTION, PAD_B}, {"Mortal Kombat 11", OverlayLayout.KOMBAT, 0},
                {"Sekiro\u2122: Shadows Die Twice", OverlayLayout.ACTION, PAD_B}, {"The Witcher 3: Wild Hunt", OverlayLayout.SWORD, PAD_A},
                {"Call of Duty\u00ae: WWII", OverlayLayout.SHOOTER, PAD_L3}, {"Forza Horizon 5", OverlayLayout.RACING, 0},
                {"God of War Ragnar\u00f6k", OverlayLayout.AXE, PAD_L3}, {"The Last of Us\u2122 Part I", OverlayLayout.STEALTH, PAD_LB},
                {"UNCHARTED\u2122: Legacy of Thieves Collection", OverlayLayout.THIRD_PERSON, PAD_L3}, {"Hogwarts Legacy", OverlayLayout.MAGIC, PAD_L3},
                {"HITMAN World of Assassination", OverlayLayout.STEALTH, PAD_LB}, {"Marvel\u2019s Spider-Man 2", OverlayLayout.SKILLS, PAD_L3},
                {"Phantom Blade Zero", OverlayLayout.GHOST, PAD_RB}, {"Resident Evil Village", OverlayLayout.SHOOTER, PAD_L3},
                {"Stellar Blade\u2122", OverlayLayout.SKILLS, PAD_L3}, {"Control", OverlayLayout.THIRD_PERSON, PAD_L3},
                {"Control Ultimate Edition", OverlayLayout.THIRD_PERSON, PAD_L3}, {"CONTROL Resonant", OverlayLayout.BRAWL, PAD_L3},
                {"Persona 3 Reload", OverlayLayout.TURNS, PAD_RT}, {"Persona 5 Royal", OverlayLayout.TURNS, PAD_RT},
                {"Yakuza 0", OverlayLayout.BRAWL, PAD_L3}, {"Megabonk", OverlayLayout.FEW, 0}};
        for (Object[] game : games) {
            LayoutPresets.Preset preset = LayoutPresets.forApp((String) game[0]);
            assertNotNull((String) game[0], preset);
            assertEquals((String) game[0], game[1], preset.template);
            for (OverlayItem item : OverlayLayout.create(preset.template, "x", 156, 72).items) {
                if (!item.type.equals(OverlayItem.STICK) || !item.target.equals(OverlayItem.PAD_LEFT)) continue;
                OverlayItem rim = item.more.get(OverlayItem.RIM);
                assertEquals((String) game[0], game[2], rim == null ? 0 : rim.singleCode());
            }
        }
        for (String other : new String[]{"Desktop", "Steam Big Picture", "Controller Test", "", null}) assertNull(other, LayoutPresets.forApp(other));
        Set<Integer> shown = new HashSet<>();
        for (LayoutPresets.Preset preset : LayoutPresets.ALL) assertTrue(shown.add(preset.template));
        assertEquals(OverlayLayout.LEFT_AIM + 1, shown.size());
    }

    /** On a phone every place without a button below the top row moves or looks. */
    @Test public void fewButtonsLeaveNoGap() {
        OverlayLayout layout = OverlayLayout.create(OverlayLayout.FEW, "x", 126, 58);
        for (int x = 0; x < 126; x++) {
            for (int y = 15; y < 55; y++) {
                boolean covered = false;
                for (OverlayItem item : layout.items) covered |= item.free && layout.place(item, new Area(126, 58)).contains(x + 0.4f, y);
                assertTrue(x + " " + y, covered);
            }
        }
    }

    /** Every ready place is on the screen and large enough to drag in, whatever the layout and the size. */
    @Test public void zonesFindTheirPlace() {
        for (int template = 0; template <= OverlayLayout.LEFT_AIM; template++) {
            for (float[] screen : SCREENS) {
                OverlayLayout layout = OverlayLayout.create(template, "x", screen[0], screen[1]);
                Area area = new Area(screen[0], screen[1]);
                List<RectF> places = layout.places(area);
                for (int kind = Zones.ABOVE_RIGHT; kind <= Zones.SMALL; kind++) {
                    for (String target : new String[]{OverlayItem.PAD_RIGHT, OverlayItem.PAD_LEFT}) {
                        RectF r = Zones.place(kind, target, layout, area);
                        String where = "zone " + kind + " in " + template + " on " + screen[0] + "x" + screen[1] + r;
                        assertTrue(where, r.left >= -0.01f && r.top >= -0.01f && r.right <= area.width + 0.01f && r.bottom <= area.height + 0.01f);
                        assertTrue(where, Math.min(r.width(), r.height()) >= (kind == Zones.SMALL ? 6 : 10));
                        for (int i = 0; kind == Zones.SMALL && template != OverlayLayout.KEYBOARD_AND_MOUSE && i < places.size(); i++) {
                            assertFalse(where + layout.items.get(i).title(context), !layout.items.get(i).isZone() && RectF.intersects(r, places.get(i)));
                        }
                    }
                }
            }
        }
        // What was asked for: above X Y A B and below RB RT
        OverlayLayout layout = OverlayLayout.create(OverlayLayout.GAMEPAD, "x", PHONE[0], PHONE[1]);
        Area area = new Area(PHONE[0], PHONE[1]);
        RectF zone = Zones.place(Zones.ABOVE_RIGHT, OverlayItem.PAD_RIGHT, layout, area);
        for (OverlayItem item : layout.items) {
            RectF r = layout.place(item, area);
            int code = item.singleCode();
            if (code >= PAD_A && code <= PAD_Y) assertTrue(zone + " " + r, r.top >= zone.bottom - 0.01f);
            if (code == PAD_RB || code == PAD_RT) assertTrue(zone + " " + r, r.bottom <= zone.top + 0.01f);
        }
        assertTrue("" + zone, zone.height() > 12 && zone.width() > 40);
    }

    /** The left thumb aims with LT or the small R while RT only fires, and neither lets go of the other one's aim. */
    @Test public void twoFingersShareAStick() {
        dispatcher.stick("left", false, 0.5f, 0);
        dispatcher.stick("right", false, 0, 0.5f);
        assertEquals("pad 0 0 0 0 0 right 16383 -16383", sent.get(sent.size() - 1));
        dispatcher.stick("right", false, 0, 0);
        assertEquals("pad 0 0 0 0 0 right 16383 0", sent.get(sent.size() - 1));
        dispatcher.stick("right", false, 1, 0);
        assertEquals("pad 0 0 0 0 0 right 32766 0", sent.get(sent.size() - 1));
        dispatcher.stick("right", false, 0, 0);
        dispatcher.stick("left", false, 0, 0);
        assertEquals("pad 0 0 0 0 0", sent.get(sent.size() - 1));
        boolean aim = false, small = false;
        for (OverlayItem item : OverlayLayout.create(OverlayLayout.LEFT_AIM, "x", 156, 72).items) {
            if (item.singleCode() == PAD_LT) aim = item.drag.equals(OverlayItem.PAD_RIGHT) && item.landscape.anchorX == 0;
            if (item.singleCode() == PAD_RT) assertEquals("", item.drag);
            small |= item.free && !item.isZone() && item.target.equals(OverlayItem.PAD_RIGHT) && item.landscape.anchorX == 0;
        }
        assertTrue(aim && small);
    }

    /** A small area on a large one gets its touches, and every button gets those on both. */
    @Test public void areasLieUnderEverything() {
        OverlayLayout layout = OverlayLayout.create(OverlayLayout.FEW, "x", 156, 72);
        OverlayItem small = OverlayItem.zone(OverlayItem.PAD_RIGHT).at(0, 1, 20, -20, 15, 15), nub = OverlayItem.nub(OverlayItem.PAD_RIGHT).at(0, 1, 20, -20, 8, 8);
        layout.items.add(0, nub);
        layout.items.add(small);
        List<OverlayItem> order = layout.stacked();
        assertEquals(2, order.indexOf(small));
        assertTrue(order.indexOf(nub) > 2);
        assertEquals(layout.items.size(), order.size());
    }

    /** The page behind the "i": every button says what it presses and what that does in the game. */
    @Test public void theGuideExplainsEveryGesture() {
        java.util.Map<String, String> elden = LayoutGuide.parse(context.getString(LayoutGuide.usesOf("Elden Ring")));
        assertEquals("attack", elden.get("RB"));
        List<String[]> y = LayoutGuide.lines(context, OverlayItem.button(PAD_Y).drag(OverlayItem.WAYS).on(OverlayItem.WAY[3], PAD_RB), elden);
        assertEquals(2, y.size());
        assertArrayEquals(new String[]{context.getString(R.string.ov_on_right), "Y+RB", elden.get("Y+RB")}, y.get(1));
        List<String[]> rt = LayoutGuide.lines(context, OverlayItem.button(PAD_RT).drag(OverlayItem.PAD_RIGHT), new java.util.HashMap<>());
        assertEquals(context.getString(R.string.ov_guide_camera), rt.get(1)[2]);
        java.util.Map<String, String> spells = LayoutGuide.parse(context.getString(LayoutGuide.usesOf("Hogwarts Legacy")));
        assertEquals(spells.get("RT+*"), LayoutGuide.lines(context, OverlayItem.button(PAD_RT).faceWays(), spells).get(1)[2]);
        Set<String> names = new HashSet<>();
        for (int code = PAD_A; code <= PAD_START; code++) names.add(InputCodes.label(context, code));
        for (String more : new String[]{"L", "R", "D-pad", "*"}) names.add(more);
        int known = 0;
        for (LayoutPresets.Preset preset : LayoutPresets.ALL) {
            assertSame(preset, LayoutPresets.named(new Ui(context), context.getString(preset.name) + " 2"));
            for (String game : preset.games) {
                int uses = LayoutGuide.usesOf(LayoutPresets.Preset.shown(game));
                if (uses == 0) continue;
                known++;
                for (String keys : LayoutGuide.parse(context.getString(uses)).keySet()) {
                    for (String key : keys.split("\\+")) assertTrue(game + ": " + keys, names.contains(key));
                }
            }
            for (OverlayItem item : OverlayLayout.create(preset.template, "x", 156, 72).items) {
                for (String[] line : LayoutGuide.lines(context, item, elden)) assertFalse(line[1].isEmpty());
            }
        }
        assertEquals(24, known);
    }

    /** An example taken over by a button leaves its own keys as they are. */
    @Test public void examplesCanBeTakenOver() throws Exception {
        OverlayItem y = OverlayItem.button(PAD_Y);
        OverlayItem.button(PAD_X).on(OverlayItem.HOLD, PAD_Y).giveTo(y);
        assertEquals(PAD_Y, y.singleCode());
        assertEquals(PAD_X, y.more.get(OverlayItem.HOLD).singleCode());
        OverlayItem.button(PAD_LB).faceWays().giveTo(y);
        assertEquals(OverlayItem.WAYS, y.drag);
        assertEquals(PAD_B, OverlayItem.button(PAD_LB).faceWays().copyLook().more.get(OverlayItem.WAY[3]).singleCode());
    }

    @Test public void aPresetIsTheSameUntilItIsChanged() throws Exception {
        for (LayoutPresets.Preset preset : LayoutPresets.ALL) {
            OverlayLayout fresh = OverlayLayout.create(preset.template, "x", 156, 72);
            OverlayLayout kept = OverlayLayout.fromJson(new org.json.JSONObject(OverlayLayout.create(preset.template, "y", 156, 72).toJson().toString()));
            assertTrue("" + preset.template, LayoutGallery.isSame(fresh, kept));
            if (kept.items.isEmpty()) continue;
            kept.items.get(0).landscape.dx += 1;
            assertFalse(LayoutGallery.isSame(fresh, kept));
        }
    }

    /** Where the thumb strikes, the dodge is right of it, and about level. */
    @Test public void theDodgeLiesRightOfTheAttack() {
        int[][] dodges = {{OverlayLayout.ACTION, PAD_RB, PAD_B}, {OverlayLayout.AXE, PAD_RB, PAD_A}, {OverlayLayout.SWORD, PAD_X, PAD_B},
                {OverlayLayout.BRAWL, PAD_X, PAD_B}, {OverlayLayout.SKILLS, PAD_X, PAD_B}, {OverlayLayout.GHOST, PAD_X, PAD_RB},
                {OverlayLayout.STYLISH, PAD_Y, PAD_B}, {OverlayLayout.MAGIC, PAD_RT, PAD_B}, {OverlayLayout.THIRD_PERSON, PAD_RT, PAD_B},
                {OverlayLayout.STEALTH, PAD_RT, PAD_B}};
        for (int[] dodge : dodges) {
            for (float[] screen : new float[][]{PHONE, TABLET}) {
                OverlayLayout layout = OverlayLayout.create(dodge[0], "x", screen[0], screen[1]);
                Area area = new Area(screen[0], screen[1]);
                RectF attack = layout.place(key(layout, dodge[1]), area), away = layout.place(key(layout, dodge[2]), area);
                assertTrue(dodge[0] + " " + attack + away, away.left > attack.centerX() + attack.width() / 3);
                assertTrue(dodge[0] + " " + attack + away, Math.abs(away.centerY() - attack.centerY()) < attack.height() / 3);
            }
        }
    }

    /** Whoever dodges with B in a game made for A exchanges the two, and the guide still knows what they are for. */
    @Test public void buttonsCanBeSwapped() throws Exception {
        OverlayLayout fresh = OverlayLayout.create(OverlayLayout.SWORD, "x", PHONE[0], PHONE[1]), layout = fresh.copy();
        RectF dodge = layout.place(key(layout, PAD_B), new Area(PHONE[0], PHONE[1]));
        layout.swap(PAD_B, PAD_A);
        assertEquals(dodge, layout.place(key(layout, PAD_A), new Area(PHONE[0], PHONE[1])));
        OverlayItem stick = null;
        for (OverlayItem item : layout.items) if (item.more.containsKey(OverlayItem.RIM)) stick = item;
        // It ran with A
        assertEquals(PAD_B, stick.more.get(OverlayItem.RIM).singleCode());
        assertEquals(PAD_B, layout.original(PAD_A));
        layout.swap(PAD_A, PAD_X);
        assertEquals(dodge, layout.place(key(layout, PAD_X), new Area(PHONE[0], PHONE[1])));
        assertEquals(PAD_B, layout.original(PAD_X));
        OverlayLayout kept = OverlayLayout.fromJson(new org.json.JSONObject(layout.toJson().toString()));
        assertEquals(layout.swapped, kept.swapped);
        kept.unswap();
        assertTrue(kept.swapped.isEmpty());
        assertTrue(LayoutGallery.isSame(fresh, kept));
        layout.swap(PAD_A, PAD_X);
        layout.swap(PAD_B, PAD_A);
        assertTrue(layout.swapped.isEmpty());
        assertTrue(LayoutGallery.isSame(fresh, layout));
        assertNull(LayoutGuide.changes(new Ui(context), layout));
        layout.swap(PAD_B, PAD_A);
        assertEquals(context.getString(R.string.ov_swapped, "A \u2194 B"), LayoutGuide.changes(new Ui(context), layout));
    }

    /** The game shows its spells where the buttons lie on a gamepad, so pulling up stays Y. */
    @Test public void swappingLeavesSpellsWhereTheyAre() {
        OverlayLayout layout = OverlayLayout.create(OverlayLayout.SKILLS, "x", PHONE[0], PHONE[1]);
        layout.swap(PAD_X, PAD_Y);
        int skills = 0;
        for (OverlayItem item : layout.items) {
            if (!item.drag.equals(OverlayItem.WAYS)) continue;
            skills++;
            assertEquals(PAD_Y, item.more.get(OverlayItem.WAY[0]).singleCode());
        }
        assertEquals(2, skills);
        layout = OverlayLayout.create(OverlayLayout.ACTION, "x", PHONE[0], PHONE[1]);
        layout.swap(PAD_RB, PAD_X);
        assertEquals(PAD_X, key(layout, PAD_Y).more.get(OverlayItem.WAY[3]).singleCode());
    }

    /** An update moves the buttons of layouts nobody has rearranged, and leaves the others alone. */
    @Test public void untouchedPresetsAreRenewed() {
        Ui ui = new Ui(context);
        String name = context.getString(R.string.ov_layout_axe);
        context.getSharedPreferences("screen_controls", Context.MODE_PRIVATE).edit().clear().commit();
        OverlayStore store = new OverlayStore(context);
        for (int i = 0; i < 2; i++) {
            OverlayLayout old = OverlayLayout.create(OverlayLayout.AXE, name, PHONE[0], PHONE[1]);
            old.size = 1.2f;
            old.swap(PAD_A, PAD_B);
            old.items.get(5).landscape.dx -= 7;
            if (i == 1) old.adopt(new Area(PHONE[0], PHONE[1]));
            store.add(old);
        }
        String edited = store.layouts.get(1).items.get(5).landscape.dx + "";
        store.renewPresets(ui);
        OverlayLayout now = OverlayLayout.create(OverlayLayout.AXE, name, PHONE[0], PHONE[1]);
        now.swap(PAD_A, PAD_B);
        assertTrue(LayoutGallery.isSame(now, store.layouts.get(0)));
        assertEquals(1.2f, store.layouts.get(0).size, 0);
        assertEquals(PAD_A, store.layouts.get(0).original(PAD_B));
        assertEquals(edited, store.layouts.get(1).items.get(5).landscape.dx + "");
        // Only once
        store.layouts.get(0).items.get(5).landscape.dx -= 7;
        store.renewPresets(ui);
        assertFalse(LayoutGallery.isSame(now, store.layouts.get(0)));
    }

    private static Area area(float[] screen, float size, float gap) {
        Area area = new Area(screen[0], screen[1]);
        area.size = size;
        area.gap = gap;
        return area;
    }

    private static OverlayItem key(OverlayLayout layout, int code) {
        for (OverlayItem item : layout.items) if (item.singleCode() == code) return item;
        throw new AssertionError("" + code);
    }

    /** Small or large, the middle of each half is where the thumb was, and not nearer to the corner. */
    @Test public void sizesStayAroundTheThumbs() {
        for (float[] screen : new float[][]{PHONE, TABLET}) {
            for (int template : new int[]{OverlayLayout.SHOOTER, OverlayLayout.GAMEPAD}) {
                for (boolean edited : new boolean[]{false, true}) {
                    OverlayLayout layout = OverlayLayout.create(template, "x", screen[0], screen[1]);
                    if (edited) layout.adopt(new Area(screen[0], screen[1]));
                    OverlayItem under = template == OverlayLayout.SHOOTER ? null : key(layout, PAD_A), over = under == null ? null : key(layout, PAD_Y);
                    float[] before = middle(layout, under, over, area(screen, 1, 1));
                    for (float size : new float[]{0.6f, 0.8f, 1.1f}) {
                        for (int way = 0; way < 3; way++) {
                            layout.size = way == 1 ? size : 1;
                            Area area = area(screen, way == 1 ? 1 : size, way == 2 ? 1.2f : 1);
                            float[] now = middle(layout, under, over, area);
                            String where = "template " + template + " on " + screen[0] + " size " + size + " way " + way;
                            RectF all = new RectF();
                            for (OverlayItem item : layout.half(true, area)) all.union(layout.place(item, area));
                            // Only the edge of the screen may keep them away
                            if (all.right < screen[0] - 0.1f) assertEquals(where, before[0], now[0], 0.15f);
                            if (all.bottom < screen[1] - 0.1f) assertEquals(where, before[1], now[1], 0.15f);
                            assertTrue(where, now[0] <= before[0] + 0.15f && now[1] <= before[1] + 0.15f);
                        }
                    }
                }
            }
        }
    }

    private static float[] middle(OverlayLayout layout, OverlayItem under, OverlayItem over, Area area) {
        if (under == null) {
            RectF stick = find(layout, OverlayItem.STICK, OverlayItem.PAD_RIGHT, area);
            return new float[]{stick.centerX(), stick.centerY()};
        }
        RectF a = layout.place(under, area), b = layout.place(over, area);
        return new float[]{(a.centerX() + b.centerX()) / 2, (a.centerY() + b.centerY()) / 2};
    }

    /** However large and wide somebody wants them, they stay on the screen and beside each other. */
    @Test public void everySizeFits() {
        for (int template = 0; template <= OverlayLayout.LEFT_AIM; template++) {
            for (float[] screen : SCREENS) {
                OverlayLayout layout = OverlayLayout.create(template, "x", screen[0], screen[1]);
                for (int turn = 0; turn < 2; turn++) {
                    for (float size : new float[]{0.6f, 0.8f, 1.25f, 1.5f}) {
                        for (float gap : new float[]{1, 1.25f, 1.5f}) {
                            Area area = area(new float[]{screen[turn], screen[1 - turn]}, size, gap);
                            fits("template " + template + " on " + area.width + "x" + area.height + " size " + size + " gap " + gap, layout, area);
                        }
                    }
                }
            }
        }
    }

    /** Editing in between, also where there was no room for the size asked for, does not wear the arrangement down. */
    @Test public void sizesGoThereAndBack() {
        for (float size : new float[]{0.7f, 1.5f}) {
            OverlayLayout layout = OverlayLayout.create(OverlayLayout.SHOOTER, "x", PHONE[0], PHONE[1]);
            OverlayItem a = key(layout, PAD_A);
            RectF usual = layout.place(a, area(PHONE, 1, 1)), changed = layout.place(a, area(PHONE, size, 1));
            for (int i = 0; i < 6; i++) layout.adopt(area(PHONE, size, 1));
            assertEquals(changed.width(), layout.place(a, area(PHONE, size, 1)).width(), 0.05f);
            RectF back = layout.place(a, area(PHONE, 1, 1));
            assertEquals(size + "", usual.width(), back.width(), 0.1f);
            assertEquals(size + "", usual.centerX(), back.centerX(), 0.2f);
            assertEquals(size + "", usual.centerY(), back.centerY(), 0.2f);
            // Without editing nothing is lost
            layout = OverlayLayout.create(OverlayLayout.SHOOTER, "x", PHONE[0], PHONE[1]);
            String before = layout.places(area(PHONE, 1, 1)).toString();
            layout.places(area(PHONE, size, 1));
            layout.size = size;
            layout.places(area(PHONE, 1, 1));
            layout.size = 1;
            assertEquals(before, layout.places(area(PHONE, 1, 1)).toString());
        }
    }

    private String names(List<OverlayItem> items) {
        java.util.TreeSet<String> names = new java.util.TreeSet<>();
        for (OverlayItem item : items) names.add(item.title(context));
        return names.toString();
    }

    @Test public void buttonsNextToEachOtherAreAGroup() {
        Area area = new Area(PHONE[0], PHONE[1]);
        OverlayLayout pad = OverlayLayout.create(OverlayLayout.GAMEPAD, "x", PHONE[0], PHONE[1]);
        assertEquals("[A, B, X, Y]", names(pad.cluster(key(pad, PAD_X), area)));
        assertEquals("[RB, RT]", names(pad.cluster(key(pad, PAD_RT), area)));
        OverlayLayout shooter = OverlayLayout.create(OverlayLayout.SHOOTER, "x", PHONE[0], PHONE[1]);
        assertEquals(names(shooter.half(true, area)), names(shooter.cluster(key(shooter, PAD_A), area)));
        assertFalse(shooter.half(true, area).contains(key(shooter, PAD_LT)));
    }

    /** A group keeps its form wherever it goes, stays on the screen, and is still one after a change of size or of the hands. */
    @Test public void groupsMoveTogether() {
        for (boolean shown : new boolean[]{false, true}) {
            Area area = area(PHONE, 1, 1), small = area(PHONE, 0.7f, 1);
            if (shown) area.right = small.right = new float[]{24, 26};
            OverlayLayout layout = OverlayLayout.create(OverlayLayout.SHOOTER, "x", PHONE[0], PHONE[1]);
            List<OverlayItem> group = layout.cluster(key(layout, PAD_A), area);
            layout.adopt(area);
            OverlayLayout from = layout.copy();
            layout.move(from, group, -12, -6, 1, area);
            for (OverlayItem item : layout.items) {
                RectF before = from.place(from.items.get(layout.items.indexOf(item)), area), now = layout.place(item, area);
                boolean moved = group.contains(item);
                assertEquals(item.title(context), before.centerX() - (moved ? 12 : 0), now.centerX(), 0.1f);
                assertEquals(item.title(context), before.centerY() - (moved ? 6 : 0), now.centerY(), 0.1f);
            }
            // Smaller, it is around the new place
            RectF stick = find(layout, OverlayItem.STICK, OverlayItem.PAD_RIGHT, area), less = find(layout, OverlayItem.STICK, OverlayItem.PAD_RIGHT, small);
            assertEquals(stick.centerX(), less.centerX(), 0.15f);
            assertEquals(stick.centerY(), less.centerY(), 0.15f);
            // Pushed out of the screen, it stops at the edge as a whole
            layout.move(from, group, 500, 500, 1, area);
            RectF a = from.place(key(from, PAD_A), area), b = from.place(key(from, PAD_B), area);
            RectF a2 = layout.place(key(layout, PAD_A), area), b2 = layout.place(key(layout, PAD_B), area);
            assertEquals(a.centerX() - b.centerX(), a2.centerX() - b2.centerX(), 0.05f);
            assertEquals(a.centerY() - b.centerY(), a2.centerY() - b2.centerY(), 0.05f);
            for (OverlayItem item : group) assertTrue(new RectF(-0.05f, -0.05f, PHONE[0] + 0.05f, PHONE[1] + 0.05f).contains(layout.place(item, area)));
            layout.move(from, group, 0, 0, 0.8f, area);
            assertEquals(a.width() * 0.8f, layout.place(key(layout, PAD_A), area).width(), 0.05f);
            // The thumb is shown again: the halves come to it
            layout.move(from, group, -12, -6, 1, area);
            layout.backToThumbs(false, true, true);
            area.right = new float[]{27, 28};
            assertEquals(PHONE[0] - 27, find(layout, OverlayItem.STICK, OverlayItem.PAD_RIGHT, area).centerX(), 0.15f);
        }
    }

    /** One that was moved a little above the middle of the screen does not stay behind when the size changes. */
    @Test public void aButtonMovedByHandStaysWithTheOthers() throws Exception {
        for (boolean older : new boolean[]{false, true}) {
            OverlayLayout layout = OverlayLayout.create(OverlayLayout.SHOOTER, "x", PHONE[0], PHONE[1]);
            Area area = area(PHONE, 1, 1);
            OverlayItem y = key(layout, PAD_R3);
            layout.adopt(area);
            RectF r = layout.place(y, area);
            r.offset(0, -1.5f);
            if (older) layout.setPlace(y, r, PHONE[0], PHONE[1]);
            else layout.put(layout.copy(), y, r, area);
            layout = OverlayLayout.fromJson(new org.json.JSONObject(layout.toJson().toString()));
            y = key(layout, PAD_R3);
            RectF stick = find(layout, OverlayItem.STICK, OverlayItem.PAD_RIGHT, area), less = find(layout, OverlayItem.STICK, OverlayItem.PAD_RIGHT, area(PHONE, 0.7f, 1));
            assertEquals((stick.centerY() - r.centerY()) * 0.7f, less.centerY() - layout.place(y, area(PHONE, 0.7f, 1)).centerY(), 0.2f);
        }
    }

    /** A button added in landscape has no place upright yet. */
    @Test public void buttonsWithOnePlaceCanBeTurned() {
        OverlayLayout layout = OverlayLayout.create(OverlayLayout.GAMEPAD, "x", PHONE[0], PHONE[1]);
        layout.adopt(new Area(PHONE[1], PHONE[0]));
        OverlayItem item = OverlayItem.button(0x1B);
        layout.adopt(new Area(PHONE[0], PHONE[1]));
        layout.items.add(item);
        layout.setPlace(item, new RectF(100, 10, 110, 20), PHONE[0], PHONE[1]);
        for (float size : new float[]{0.7f, 1.4f}) assertEquals(layout.items.size(), layout.places(area(new float[]{PHONE[1], PHONE[0]}, size, 1)).size());
        layout.cluster(item, new Area(PHONE[1], PHONE[0]));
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

    /** A game with a dead zone and a curve of its own, which turns by one degree for each millimetre at most this many times a second. */
    private static float turned(Swipe swipe, float dead, float curve, long from, long ms, float speed) {
        float angle = 0;
        for (long now = from; now < from + ms; now += 8) {
            swipe.add(speed * 0.008f, 0);
            swipe.step(now);
            angle += played(swipe, dead, curve) * 0.008f;
        }
        return angle;
    }

    private static float played(Swipe swipe, float dead, float curve) {
        float tilt = Math.abs(swipe.tiltX);
        assertTrue("" + tilt, tilt <= 1.0001f);
        return tilt <= dead ? 0 : Math.signum(swipe.tiltX) * Swipe.FULL * (float) Math.pow((tilt - dead) / (1 - dead), curve);
    }

    /** Slow or fast, the camera turns as far as the finger goes, and it stops with the finger. */
    @Test public void theCameraTurnsAsFarAsTheFinger() {
        for (float[] game : new float[][]{{0.15f, 1}, {0.25f, 1}, {0.1f, 1.8f}, {0, 1}}) {
            for (float speed : new float[]{3, 12, 40, 110, 250}) {
                Swipe swipe = new Swipe();
                swipe.game.dead = Math.round(game[0] * 100);
                swipe.game.curve = Math.round(game[1] * 100);
                long ms = speed > 200 ? 128 : 640;
                float angle = turned(swipe, game[0], game[1], 1000, ms, speed), way = speed * ms / 1000;
                long now = 1000 + ms;
                for (int i = 0; swipe.step(now) && i < 100; i++, now += 8) angle += played(swipe, game[0], game[1]) * 0.008f;
                String what = speed + " mm/s in a game with " + game[0] + " " + game[1] + ": " + angle + " of " + way;
                assertEquals(what, way, angle, way * 0.04f + 0.1f);
                assertEquals(0, swipe.tiltX, 0);
                assertTrue(what + " after " + (now - 1000 - ms), now - 1000 - ms <= (speed > 200 ? 330 : 210));
            }
        }
    }

    @Test public void swipingBackWorksAtOnce() {
        Swipe swipe = new Swipe();
        turned(swipe, 0.15f, 1, 1000, 160, 400);
        assertEquals(1, swipe.tiltX, 0.001f);
        // The finger trembles while the rest is still coming
        swipe.add(-0.05f, 0);
        swipe.step(1160);
        assertEquals(1, swipe.tiltX, 0.001f);
        turned(swipe, 0.15f, 1, 1168, 40, -130);
        assertTrue("" + swipe.tiltX, swipe.tiltX < 0);
    }

    @Test public void aFingerSwipesTheCamera() throws Exception {
        float mm = new Mm(metrics()).x;
        OverlayLayout layout = new OverlayLayout();
        layout.turnCamera(OverlayItem.SWIPE);
        ItemView area = view(OverlayItem.zone(OverlayItem.PAD_RIGHT).on(OverlayItem.TAP, PAD_R3), 400);
        area.setLook(OverlayTheme.find("glass"), layout);
        touch(area, 0, 100, 100);
        assertTrue(sent.isEmpty());
        touch(area, 2, 100 + 4 * mm, 100);
        assertTrue(sent.toString(), sent.get(sent.size() - 1).startsWith("pad 0 0 0 0 0 right "));
        // Held still, it stops, where a stick would go on
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300));
        assertEquals(NONE, sent.get(sent.size() - 1));
        int before = sent.size();
        touch(area, 1, 100 + 4 * mm, 100);
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300));
        assertEquals("a swipe is no tap", before, sent.size());

        // The finger on the trigger fires first and aims only when it really moves
        ItemView trigger = view(OverlayItem.button(PAD_RT).drag(OverlayItem.PAD_RIGHT), 200);
        trigger.setLook(OverlayTheme.find("glass"), layout);
        sent.clear();
        touch(trigger, 0, 100, 100);
        touch(trigger, 2, 100 + 0.4f * mm, 100);
        assertEquals(List.of("pad 0 0 255 0 0"), sent);
        touch(trigger, 2, 100 + 1 * mm, 100);
        touch(trigger, 2, 100 + 5 * mm, 100);
        assertTrue(sent.toString(), sent.get(sent.size() - 1).startsWith("pad 0 0 255 0 0 right "));
        touch(trigger, 1, 100 + 5 * mm, 100);
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300));
        assertEquals(NONE, sent.get(sent.size() - 1));
        // Leaving the stream in the middle of a swipe
        touch(area, 0, 100, 100);
        touch(area, 2, 100 + 40 * mm, 100);
        dispatcher.releaseAll();
        assertEquals(NONE, sent.get(sent.size() - 1));
        sent.clear();
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300));
        for (String pad : sent) assertEquals(NONE, pad);
    }

    /** One tap turns every area of a layout from dragging to swiping and back, and nothing else in it. */
    @Test public void areasChangeBetweenDraggingAndSwiping() throws Exception {
        for (LayoutPresets.Preset preset : LayoutPresets.ALL) {
            OverlayLayout fresh = OverlayLayout.create(preset.template, "x", PHONE[0], PHONE[1]), layout = fresh.copy();
            layout.turnCamera(OverlayItem.SWIPE);
            layout.game.dead = 22;
            layout = OverlayLayout.fromJson(new org.json.JSONObject(layout.toJson().toString()));
            assertEquals(OverlayItem.SWIPE, layout.camera);
            assertEquals(22, layout.game.dead);
            for (OverlayItem item : layout.items) {
                boolean wheel = preset.template == OverlayLayout.OPEN_WORLD && item.singleCode() == PAD_LB;
                assertEquals(item.turnsCamera() && !wheel ? OverlayItem.SWIPE : OverlayItem.TILT, item.camera(layout));
            }
            assertTrue(LayoutGallery.isSame(fresh, layout));
            layout.turnCamera(OverlayItem.TILT);
            for (OverlayItem item : layout.items) assertEquals(OverlayItem.TILT, item.camera(layout));
        }
        assertFalse(OverlayLayout.create(OverlayLayout.SHOOTER, "x", PHONE[0], PHONE[1]).hasCameraZone());
        assertTrue(OverlayLayout.create(OverlayLayout.LEFT_AIM, "x", PHONE[0], PHONE[1]).hasCameraZone());
        // An area of its own kind among the others
        OverlayLayout layout = OverlayLayout.create(OverlayLayout.LEFT_AIM, "x", PHONE[0], PHONE[1]);
        OverlayItem area = OverlayItem.zone(OverlayItem.PAD_RIGHT).camera(OverlayItem.SWIPE, layout).at(0.5f, 0.5f, 0, 0, 20, 20);
        assertEquals(OverlayItem.SWIPE, OverlayItem.fromJson(area.toJson()).camera(layout));
        assertEquals(context.getString(R.string.ov_zone_swipe), area.title(context));
        layout.items.add(area);
        layout.turnCamera(OverlayItem.TILT);
        assertEquals(OverlayItem.TILT, area.camera(layout));
    }

    @Test public void pushingBeyondTheRimRuns() {
        ItemView view = view(OverlayItem.control(OverlayItem.STICK, OverlayItem.PAD_LEFT).on(OverlayItem.RIM, PAD_L3), 200);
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

    private static final String NONE = "pad 0 0 0 0 0";

    private static String pad(int code) {
        return "pad " + Integer.toHexString(InputCodes.padFlag(code)) + " 0 0 0 0";
    }

    private String last() {
        return sent.get(sent.size() - 1);
    }

    /** A tap, a long press and a pull of the same button are three things. */
    @Test public void oneButtonDoesThreeThings() {
        float mm = new Mm(metrics()).x;
        ItemView view = view(OverlayItem.button(PAD_X).on(OverlayItem.HOLD, PAD_Y).drag(OverlayItem.PAD_RIGHT), 200);
        touch(view, 0, 100, 100);
        assertTrue("waits for what the finger wants", sent.isEmpty());
        pass(100);
        touch(view, 1, 100, 100);
        assertEquals(List.of(pad(PAD_X)), sent);
        pass(100);
        assertEquals(NONE, last());
        sent.clear();
        touch(view, 0, 100, 100);
        pass(400);
        assertEquals(List.of(pad(PAD_Y)), sent);
        touch(view, 2, 100 + 30 * mm, 100);
        assertTrue(last(), last().startsWith(pad(PAD_Y)) && last().endsWith("right 32766 0"));
        touch(view, 1, 100 + 30 * mm, 100);
        assertEquals(NONE, last());
        assertFalse("the tap action stays out", sent.toString().contains(pad(PAD_X)));
        // Taken away by the system while it waits. The last state is sent twice, so that comes first.
        pass(100);
        sent.clear();
        touch(view, 0, 100, 100);
        touch(view, 3, 100, 100);
        pass(1000);
        assertTrue(sent.toString(), sent.isEmpty());
    }

    /** RT and up is RT+Y, and a quick flick lasts long enough for the game to see it. */
    @Test public void pullingARoundTriggerCastsSpells() {
        float mm = new Mm(metrics()).x;
        ItemView view = view(OverlayItem.button(PAD_RT).faceWays(), 200);
        touch(view, 0, 100, 100);
        assertEquals(List.of("pad 0 0 255 0 0"), sent);
        touch(view, 2, 100, 100 - 5 * mm);
        String both = "pad " + Integer.toHexString(InputCodes.padFlag(PAD_Y)) + " 0 255 0 0";
        assertEquals(both, last());
        touch(view, 1, 100, 100 - 5 * mm);
        assertEquals("still down", both, last());
        pass(100);
        assertEquals(NONE, last());
        assertEquals("the spell goes up before the trigger", "pad 0 0 255 0 0", sent.get(sent.size() - 2));
        // From one direction straight to another
        sent.clear();
        touch(view, 0, 100, 100);
        touch(view, 2, 100 - 5 * mm, 100);
        touch(view, 2, 100 + 5 * mm, 100);
        assertEquals("pad " + Integer.toHexString(InputCodes.padFlag(PAD_B)) + " 0 255 0 0", last());
        pass(100);
        touch(view, 1, 100 + 5 * mm, 100);
        assertEquals(NONE, last());
    }

    @Test public void pullingCanLeaveOutTheButtonItself() {
        float mm = new Mm(metrics()).x;
        OverlayItem item = OverlayItem.button(PAD_A).faceWays();
        item.alone = true;
        ItemView view = view(item, 200);
        touch(view, 0, 100, 100);
        touch(view, 2, 100 - 5 * mm, 100);
        assertEquals(List.of(pad(PAD_X)), sent);
        pass(100);
        touch(view, 1, 100 - 5 * mm, 100);
        assertEquals(List.of(pad(PAD_X), NONE), sent);
        pass(100);
        sent.clear();
        touch(view, 0, 100, 100);
        pass(400);
        assertEquals("held without a pull", List.of(pad(PAD_A)), sent);
        touch(view, 1, 100, 100);
        assertEquals(NONE, last());
    }

    /** The free area turns the camera, and a tap or a resting finger press something. */
    @Test public void theCameraAreaTapsAndHolds() {
        float mm = new Mm(metrics()).x;
        OverlayItem item = OverlayItem.control(OverlayItem.STICK, OverlayItem.PAD_RIGHT).on(OverlayItem.TWICE).on(OverlayItem.TAP, PAD_R3).on(OverlayItem.HOLD, PAD_RB);
        item.free = true;
        ItemView view = view(item, 1000);
        touch(view, 0, 500, 500);
        touch(view, 1, 500, 500);
        assertEquals(pad(PAD_R3), last());
        pass(100);
        assertEquals(NONE, last());
        // A finger near the edge does not turn it by itself, and the way is short in a large area
        sent.clear();
        touch(view, 0, 990, 990);
        assertTrue(sent.toString(), sent.stream().allMatch(NONE::equals));
        touch(view, 2, 990 - 9 * mm, 990);
        assertTrue(last(), last().endsWith("right -32766 0"));
        touch(view, 3, 990 - 9 * mm, 990);
        pass(1000);
        // Turning is no tap and no long press
        sent.clear();
        touch(view, 0, 500, 500);
        touch(view, 2, 500 + 5 * mm, 500);
        pass(1000);
        touch(view, 1, 500 + 5 * mm, 500);
        assertTrue(sent.toString(), sent.stream().allMatch(s -> s.startsWith("pad 0 ")));
        sent.clear();
        touch(view, 0, 500, 500);
        pass(400);
        assertEquals(pad(PAD_RB), last());
        touch(view, 2, 500 + 5 * mm, 500);
        assertTrue(last(), last().startsWith(pad(PAD_RB) + " right"));
        touch(view, 1, 500 + 5 * mm, 500);
        assertEquals(NONE, last());
    }

    /** GTA and Red Dead want A again and again for a sprint. */
    @Test public void theRimCanRepeat() {
        ItemView view = view(OverlayItem.control(OverlayItem.STICK, OverlayItem.PAD_LEFT).on(OverlayItem.RIM, OverlayItem.button(PAD_A).repeat()), 200);
        touch(view, 0, 100, 100);
        touch(view, 2, 100, -20);
        pass(1000);
        String down = "pad " + Integer.toHexString(InputCodes.padFlag(PAD_A)) + " 0 0 0 32766";
        assertTrue(sent.stream().filter(down::equals).count() > 8);
        view.release();
        assertEquals(NONE, last());
        int count = sent.size();
        pass(1000);
        assertEquals(count, sent.size());
    }

    /** Files of plus10 know "push" and always click a stick with two taps. */
    @Test public void olderLayoutsKeepTheirRim() throws Exception {
        OverlayItem item = OverlayItem.fromJson(new org.json.JSONObject(
                "{\"type\":\"stick\",\"target\":\"left\",\"push\":" + PAD_L3 + ",\"landscape\":[0,1,20,-20,25,25]}"));
        assertEquals(PAD_L3, item.more.get(OverlayItem.RIM).singleCode());
        assertEquals(PAD_L3, item.more.get(OverlayItem.TWICE).singleCode());
        assertTrue(OverlayItem.fromJson(item.on(OverlayItem.RIM).on(OverlayItem.TWICE).toJson()).more.isEmpty());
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
        macro.shape(ButtonShape.PILL).drag(OverlayItem.MOUSE).on(OverlayItem.HOLD, macro.copy().label("Dán")).on(OverlayItem.WAY[0], PAD_L3);
        macro.alone = true;
        macro.gain = 170;
        layout.items.add(macro);
        layout.theme = "neon";
        layout.shape = ButtonShape.HEXAGON;
        layout.dpad = ButtonShape.ARROWS;
        String json = layout.toJson().toString();
        OverlayLayout back = OverlayLayout.fromJson(new org.json.JSONObject(json));
        assertEquals(json, back.toJson().toString());
        OverlayItem same = back.items.get(back.items.size() - 1);
        assertEquals(300, same.steps.get(0).hold);
        assertEquals("pill mouse 170 true", same.shape + " " + same.drag + " " + same.gain + " " + same.alone);
        assertEquals("Dán", same.more.get(OverlayItem.HOLD).label);
        assertEquals(3, same.more.get(OverlayItem.HOLD).steps.size());
        assertTrue(same.more.get(OverlayItem.HOLD).repeat);
        assertEquals(PAD_L3, same.more.get(OverlayItem.WAY[0]).singleCode());
        assertEquals("hexagon arrows", back.shape + " " + back.dpad);
        assertEquals(Integer.valueOf(80), back.items.get(back.items.size() - 1).opacity);
        assertNull(back.items.get(0).opacity);
    }

    @Test public void editingOneOrientationKeepsTheOther() {
        OverlayLayout layout = OverlayLayout.create(OverlayLayout.GAMEPAD, "x", 156, 72);
        OverlayItem a = layout.items.get(3);
        RectF before = layout.place(a, new Area(156, 72)), upright = layout.place(a, new Area(72, 156));
        layout.adopt(new Area(72, 156));
        assertEquals(upright.centerX(), layout.place(a, new Area(72, 156)).centerX(), 0.05f);
        assertEquals(upright.centerY(), layout.place(a, new Area(72, 156)).centerY(), 0.05f);
        layout.setPlace(a, new RectF(10, 10, 20, 20), 72, 156);
        assertEquals(before.toString(), layout.place(a, new Area(156, 72)).toString());
        assertEquals(15, layout.place(a, new Area(72, 156)).centerX(), 0.05f);
    }

    @Test public void aRowInTheMiddleStaysTogetherAfterEditing() {
        OverlayLayout layout = OverlayLayout.create(OverlayLayout.GAMEPAD_AND_SHORTCUTS, "x", 156, 72);
        layout.adopt(new Area(154, 72));
        // With the keyboard in the lower half
        RectF esc = layout.place(layout.items.get(16), new Area(156, 36)), enter = layout.place(layout.items.get(21), new Area(156, 36));
        assertEquals("Esc", layout.items.get(16).title(context));
        assertEquals(78, (esc.centerX() + enter.centerX()) / 2, 0.1f);
        assertTrue(enter.right - esc.left < 50);
    }

    private static Object value(Object of, String name) throws Exception {
        Field field = of.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(of);
    }

    /** The keys of one page by what is written on them. Of keys that are there twice, the first. */
    private static java.util.Map<String, RectF> keys(KeyboardView view, int page) throws Exception {
        java.util.Map<String, RectF> keys = new java.util.LinkedHashMap<>();
        for (Object key : ((List<List<?>>) value(view, "pages")).get(page)) {
            String label = (String) value(key, "label");
            if (!keys.containsKey(label)) keys.put(label, (RectF) value(key, "area"));
        }
        return keys;
    }

    private static final List<String> OWN = List.of("Copy", "Paste", "Undo", "Alt+Tab");

    private static KeyboardView keyboard(KeyboardStyle style, boolean functions, List<String> own, float width, float height) {
        KeyboardView view = new KeyboardView(context(), new Mm(context().getResources().getDisplayMetrics()), false, (code, down) -> { });
        view.setStyle(style, functions, own);
        view.layout(0, 0, Math.round(width), Math.round(height));
        view.tools.layout(0, 0, Math.round(width), Math.round(height * style.toolRows() * KeyboardView.TOOL / view.rows()));
        return view;
    }

    private static Context context() {
        return ApplicationProvider.getApplicationContext();
    }

    /** The corners of a key as they are drawn. */
    private static float[] corners(KeyboardView view, Object key) throws Exception {
        RectF r = (RectF) value(key, "area");
        float[] at = {r.left, r.top, r.right, r.top, r.right, r.bottom, r.left, r.bottom};
        if ((float) value(view, "lean") > 0) {
            ((android.graphics.Matrix[]) value(view, "turns"))[(boolean) value(key, "right") ? 1 : 0].mapPoints(at);
        }
        return at;
    }

    /** How deep two keys lie in each other, below 0 when they do not touch. */
    private static float overlap(float[] a, float[] b) {
        float least = Float.MAX_VALUE;
        for (float[] shape : new float[][]{a, b}) {
            for (int i = 0; i < 4; i++) {
                float nx = shape[(2 * i + 3) % 8] - shape[2 * i + 1], ny = shape[2 * i] - shape[(2 * i + 2) % 8], length = (float) Math.hypot(nx, ny);
                float[] low = {Float.MAX_VALUE, Float.MAX_VALUE}, high = {-Float.MAX_VALUE, -Float.MAX_VALUE};
                for (int which = 0; which < 2; which++) {
                    float[] points = which == 0 ? a : b;
                    for (int k = 0; k < 8; k += 2) {
                        float at = (points[k] * nx + points[k + 1] * ny) / length;
                        low[which] = Math.min(low[which], at);
                        high[which] = Math.max(high[which], at);
                    }
                }
                least = Math.min(least, Math.min(high[0], high[1]) - Math.max(low[0], low[1]));
            }
        }
        return least;
    }

    /** In every arrangement and size: no key on another one or outside, and a finger in the middle of a key gets that key. */
    @Test public void keysOfAllStylesLieSideBySide() throws Exception {
        java.lang.reflect.Method keyAt = KeyboardView.class.getDeclaredMethod("keyAt", float.class, float.class, int.class);
        keyAt.setAccessible(true);
        float mm = 10;
        for (float[] screen : new float[][]{{156, 72}, {72, 156}, {254, 180}, {180, 254}}) {
            for (KeyboardStyle style : KeyboardStyle.ALL) for (boolean functions : new boolean[]{false, true}) for (List<String> own : java.util.Arrays.asList(OWN, null)) {
                for (int size = KeyboardStyle.SMALL; size <= KeyboardStyle.LOW; size++) {
                    float rows = style.rows(functions);
                    float across = keyboard(style, functions, own, 100, 100).across();
                    float[] key = style.keySize(size, screen[0], screen[1], across, rows);
                    String what = style.id + " " + size + " " + functions + " on " + screen[0] + ", keys " + key[0] + "x" + key[1];
                    assertTrue(what, key[0] * across <= screen[0] && key[1] * rows <= screen[1] * 0.63f && key[1] >= 4.6f);
                    float width = Math.round(key[0] * keyboard(style, functions, own, 100, 100).acrossView() * mm), height = Math.round(key[1] * rows * mm);
                    KeyboardView view = keyboard(style, functions, own, width, height);
                    for (int page = 0; page < 2; page++) {
                        view.release();
                        Field turned = KeyboardView.class.getDeclaredField("page");
                        turned.setAccessible(true);
                        turned.set(view, page);
                        List<?> keys = ((List<List<?>>) value(view, "pages")).get(page);
                        for (int i = 0; i < keys.size(); i++) {
                            Object one = keys.get(i);
                            int part = (int) value(one, "part");
                            float[] a = corners(view, one);
                            float x = (a[0] + a[4]) / 2, y = (a[1] + a[5]) / 2;
                            assertSame(what + " " + value(one, "label"), one, keyAt.invoke(view, x, y, part));
                            for (int k = 0; k < 8; k += 2) {
                                assertTrue(what + " outside " + value(one, "label"), a[k] > -1.5f && a[k] < width + 1.5f && a[k + 1] > -1.5f && a[k + 1] < height + 1.5f);
                            }
                            for (int k = i + 1; k < keys.size(); k++) {
                                if (style.isSplit() && part != (int) value(keys.get(k), "part")) continue;
                                float deep = overlap(a, corners(view, keys.get(k)));
                                assertTrue(what + ": " + value(one, "label") + " on " + value(keys.get(k), "label") + " " + deep, deep < 0.08f * key[0] * mm);
                            }
                        }
                    }
                }
            }
        }
    }

    /** Someone who types a space with the left thumb finds it below X, and nothing a shortcut could need is out of reach. */
    @Test public void everyStyleHoldsEveryKey() throws Exception {
        for (KeyboardStyle style : KeyboardStyle.ALL) for (boolean functions : new boolean[]{true, false}) for (List<String> own : java.util.Arrays.asList(OWN, null)) {
            KeyboardView view = keyboard(style, functions, own, 1400, 500);
            java.util.Map<String, RectF> letters = keys(view, 0), signs = keys(view, 1);
            float key = (float) value(view, "keyWidth");
            RectF space = letters.get(""), x = letters.get("X");
            assertTrue(style.id + " space " + space, space.left <= x.left + key * 0.3f && space.right >= letters.get("V").right - key * 0.8f);
            // Fingers find these without looking after the page was turned
            for (String label : new String[]{"Esc", "Backspace", "Tab", "Ctrl", "Alt", "Shift", "Win", "Copy"}) {
                if (own == null && label.equals("Copy") || label.equals("Copy") && !signs.containsKey(label)) continue;
                RectF one = letters.get(label), other = signs.get(label);
                assertTrue(style.id + label + one + other, Math.abs(one.left - other.left) + (label.equals("Copy") ? 0 : Math.abs(one.right - other.right)) + Math.abs(one.top - other.top) < 0.01f);
            }
            assertEquals(letters.get("?123").left, signs.get("ABC").left, 0.01f);
            Set<Integer> codes = new HashSet<>();
            Set<String> written = new HashSet<>();
            for (List<?> keys : (List<List<?>>) value(view, "pages")) {
                for (Object one : keys) {
                    codes.add((int) value(one, "code"));
                    written.add((String) value(one, "label"));
                    written.add((String) value(one, "shifted"));
                    written.add((String) value(one, "pulled"));
                }
            }
            for (char c : "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789`~!@#$%^&*()-_=+[]{}\\|;:'\",.<>/?".toCharArray()) assertTrue(style.id + " " + c, written.contains("" + c));
            for (int i = 1; i <= 12; i++) assertTrue(style.id + " F" + i, written.contains("F" + i));
            for (int code : new int[]{0x08, 0x0D, 0x20, 0x21, 0x22, 0x23, 0x24, 0x25, 0x26, 0x27, 0x28, 0x2C, 0x2D, 0x2E, VK_CAPS, VK_LWIN}) assertTrue(style.id + " " + code, codes.contains(code));
            assertEquals(functions && style.functions != null || style.functions == null, letters.containsKey("F1"));
            if (style == KeyboardStyle.COMPACT) continue;
            // Three by three
            for (int i = 1; i <= 9 && !functions && style.functions != null; i++) {
                assertEquals(signs.get("" + ((i - 1) / 3 * 3 + 1)).top, signs.get("" + i).top, 0.01f);
                assertEquals(signs.get("" + ((i - 1) % 3 + 1)).left, signs.get("" + i).left, 0.01f);
            }
        }
    }

    @Test public void pickerPagesHoldEveryKey() {
        for (int[] page : new int[][]{MOUSE, MEDIA, EXTRA, GAMEPAD, APP}) {
            for (int code : page) assertFalse(InputCodes.label(context, code).isEmpty());
        }
        Set<Integer> extra = new HashSet<>();
        for (int code : EXTRA) extra.add(code);
        for (int code : new int[]{0x2C, 0x2D, 0x21, 0x22, 0x23, 0x24, 0x5D, 0xC0, 0xA1, 0xA3, 0xA5}) assertTrue(extra.contains(code));
    }

    @Test public void shortcutKeysAreTappedOrHeld() throws Exception {
        List<String> typed = new ArrayList<>();
        KeyboardView view = new KeyboardView(context, new Mm(metrics()), false, new KeyboardView.Listener() {
            @Override
            public void onKey(int code, boolean down) {
                typed.add(Integer.toHexString(code) + (down ? "+" : "-"));
            }

            @Override
            public void onShortcut(int index, boolean held) {
                typed.add((held ? "change " : "play ") + index);
            }
        });
        view.setStyle(KeyboardStyle.PC, false, OWN);
        new android.widget.FrameLayout(context).addView(view);
        view.layout(0, 0, 1400, 500);
        RectF paste = keys(view, 0).get("Paste");
        tap(view, paste);
        assertEquals(List.of("play 1"), typed);
        typed.clear();
        finger(view, 0, paste.centerX(), paste.centerY());
        pass(1000);
        finger(view, 1, paste.centerX(), paste.centerY());
        assertEquals(List.of("change 1"), typed);
    }

    /** Both halves are views of their own, with one memory of what is held. */
    @Test public void splitHalvesTypeTogether() throws Exception {
        List<String> typed = new ArrayList<>();
        KeyboardView view = new KeyboardView(context, new Mm(metrics()), false, (code, down) -> typed.add(Integer.toHexString(code) + (down ? "+" : "-")));
        view.setStyle(KeyboardStyle.THUMBS, false, OWN);
        android.widget.FrameLayout root = new android.widget.FrameLayout(context);
        root.addView(view);
        root.addView(view.wing);
        view.layout(0, 0, 600, 500);
        view.wing.frame = 10;
        view.wing.layout(900, 0, 1520, 520);
        java.util.Map<String, RectF> keys = keys(view, 0);
        tap(view, keys.get("Shift"));
        RectF y = keys.get("Y");
        for (int action = 0; action < 2; action++) {
            android.view.MotionEvent event = android.view.MotionEvent.obtain(1000, 1000, action, y.centerX() + 10, y.centerY() + 10, 0);
            view.wing.dispatchTouchEvent(event);
            event.recycle();
        }
        assertEquals(List.of("a0+", "59+", "59-", "a0-"), typed);
        // Alt from the pad for commands holds for a letter of the left half
        typed.clear();
        root.addView(view.tools);
        view.tools.grip = 30;
        List<Integer> pulls = new ArrayList<>();
        view.tools.pull = (action, x, at) -> pulls.add(action);
        view.tools.layout(900, 0, 1500, 210);
        pass(400);
        RectF alt = keys(view, 0).get("Alt"), f = keys.get("F");
        touch(view.tools, alt.centerX(), alt.centerY() + 30);
        tap(view, f);
        assertEquals(List.of("a4+", "46+", "46-", "a4-"), typed);
        // Its bar moves it and types nothing
        typed.clear();
        touch(view.tools, 300, 10);
        assertEquals(List.of(0, 1), pulls);
        // Neither does the room between the halves
        pass(400);
        RectF t = keys.get("T");
        tap(view, new RectF(t.right + 0.8f * t.width(), t.top, t.right + 1.2f * t.width(), t.bottom));
        assertTrue("" + typed, typed.isEmpty());
    }

    private static void touch(android.view.View view, float x, float y) {
        for (int action = 0; action < 2; action++) {
            android.view.MotionEvent event = android.view.MotionEvent.obtain(1000, 1000, action, x, y, 0);
            view.dispatchTouchEvent(event);
            event.recycle();
        }
    }

    /** As in the split layout of tablets: letters of one width, each half as wide as the other, G and V for both thumbs. */
    @Test public void thumbsHaveEvenLetters() throws Exception {
        KeyboardView view = keyboard(KeyboardStyle.THUMBS, false, OWN, 1100, 500);
        java.util.Map<String, Integer> sides = new java.util.HashMap<>();
        for (Object one : ((List<List<?>>) value(view, "pages")).get(0)) {
            String label = (String) value(one, "label");
            RectF area = (RectF) value(one, "area");
            if (label.length() == 1 && Character.isLetterOrDigit(label.charAt(0))) {
                assertEquals(label, 200, area.width(), 0.1f);
                sides.merge(label, 1 << (int) value(one, "part"), Integer::sum);
            }
        }
        assertEquals(36, sides.size());
        for (java.util.Map.Entry<String, Integer> one : sides.entrySet()) {
            int wanted = "GV".contains(one.getKey()) ? 3 : "12345QWERTASDFZXC".contains(one.getKey()) ? 1 : 2;
            assertEquals(one.getKey(), wanted, (int) one.getValue());
        }
    }

    /** Smaller halves stay at the edges, and the pad for commands goes away over the edge and comes back inside. */
    @Test public void halvesKeepToTheEdges() throws Exception {
        android.widget.FrameLayout root = new android.widget.FrameLayout(context);
        root.layout(0, 0, 2400, 1200);
        for (KeyboardStyle style : new KeyboardStyle[]{KeyboardStyle.SPLIT, KeyboardStyle.THUMBS}) {
            KeyboardView keys = keyboard(style, false, OWN, 100, 100);
            FloatingPanel panel = new FloatingPanel(new Ui(context), new Mm(metrics()), "x", "x", R.drawable.ic_ov_keyboard, keys, false, NOBODY);
            for (android.view.View one : new android.view.View[]{panel, keys.wing, keys.tools}) root.addView(one, new android.widget.FrameLayout.LayoutParams(0, 0));
            panel.setBase(900, 300);
            panel.state.x = 0.5f;
            panel.state.y = 1;
            panel.arrange();
            float free = 0;
            for (float scale : new float[]{1, 0.8f, 0.6f}) {
                panel.resize(scale, scale);
                RectF[] cards = panel.cards();
                assertEquals(0, cards[0].left, 1);
                assertEquals(2400, cards[1].right, 1);
                assertTrue(cards[1].left - cards[0].right > free);
                free = cards[1].left - cards[0].right;
                if (style == KeyboardStyle.THUMBS) assertTrue(cards[2] + " " + cards[1], cards[2].bottom <= cards[1].top + 1 && cards[2].top >= 0 && cards[2].right <= 2401);
            }
            if (style == KeyboardStyle.SPLIT) continue;
            android.view.ViewGroup.LayoutParams size = keys.tools.getLayoutParams();
            keys.tools.layout(0, 0, size.width, size.height);
            float x = keys.tools.getX();
            keys.tools.pull.onPull(0, 1000, 500);
            keys.tools.pull.onPull(2, 700, 600);
            keys.tools.pull.onPull(1, 700, 600);
            assertFalse(panel.state.toolsHidden);
            assertEquals(x - 300, keys.tools.getX(), 1);
            keys.tools.pull.onPull(0, 1000, 500);
            keys.tools.pull.onPull(2, -1500, 500);
            keys.tools.pull.onPull(1, -1500, 500);
            assertTrue(panel.state.toolsHidden);
            assertEquals(0, keys.tools.getX(), 1);
            // Dropped on the letters it goes above them
            panel.state.toolsY = 0.95f;
            panel.arrange();
            assertEquals(panel.bounds().top, panel.cards()[0].top, 0);
            assertEquals(panel.bounds().top, keys.tools.getY() + keys.tools.getLayoutParams().height, 1);
        }
    }

    private static final FloatingPanel.Owner NOBODY = new FloatingPanel.Owner() {
        @Override
        public void onMenu(FloatingPanel panel) {
        }

        @Override
        public void onTuck(FloatingPanel panel) {
        }

        @Override
        public void onClose(FloatingPanel panel) {
        }

        @Override
        public void onMoved() {
        }

        @Override
        public void onArranged(FloatingPanel panel) {
        }

        @Override
        public void onLocked(FloatingPanel panel) {
        }
    };

    @Test public void lockedWindowsKeepTheirProportions() throws Exception {
        android.widget.FrameLayout root = new android.widget.FrameLayout(context);
        root.layout(0, 0, 2000, 1000);
        android.view.View content = new android.view.View(context);
        FloatingPanel panel = new FloatingPanel(new Ui(context), new Mm(metrics()), "x", "x", R.drawable.ic_ov_keyboard, content, false, NOBODY);
        root.addView(panel, new android.widget.FrameLayout.LayoutParams(0, 0));
        panel.setBase(600, 200);
        panel.state.x = panel.state.y = 0.5f;
        android.view.View corner = (android.view.View) value(panel, "size");
        for (int round = 0; round < 3; round++) {
            panel.state.width = panel.state.height = 1;
            panel.arrange();
            android.view.ViewGroup.LayoutParams size = panel.getLayoutParams();
            panel.layout(0, 0, size.width, size.height);
            float[][] way = {{0, 0, 0}, {2, 150, -10}, {2, 300, -20}, {1, 300, -20}};
            for (float[] step : way) {
                android.view.MotionEvent event = android.view.MotionEvent.obtain(1000, 1000, (int) step[0], 500 + step[1], 500 + step[2], 0);
                corner.dispatchTouchEvent(event);
                event.recycle();
            }
            if (round == 1) {
                assertEquals(panel.state.width, panel.state.height, 0.001f);
                assertTrue(panel.state.width > 1.3f);
            } else {
                assertEquals(1.5f, panel.state.width, 0.01f);
                assertEquals(1.1f, panel.state.height, 0.01f);
            }
            // A tap on the same corner locks, the next one lets go
            for (int action = 0; action < 2; action++) {
                android.view.MotionEvent event = android.view.MotionEvent.obtain(1000, 1000, action, 500, 500, 0);
                corner.dispatchTouchEvent(event);
                event.recycle();
            }
            assertEquals(round != 1, panel.state.locked);
        }
    }

    /** A finger that slides up from the last few millimetres would leave the stream. */
    @Test public void noKeyIsInTheHomeStrip() throws Exception {
        android.widget.FrameLayout root = new android.widget.FrameLayout(context);
        root.layout(0, 0, 2000, 1000);
        FloatingPanel panel = new FloatingPanel(new Ui(context), new Mm(metrics()), "x", "x", R.drawable.ic_ov_keyboard, new android.view.View(context), false, NOBODY);
        root.addView(panel, new android.widget.FrameLayout.LayoutParams(0, 0));
        panel.setBase(600, 200);
        panel.state.x = 0.5f;
        panel.state.y = 1;
        panel.strip = 90;
        panel.arrange();
        assertEquals(1000 - 90 + (int) value(panel, "frame"), panel.bounds().bottom, 1);
        // Even the largest window ends above it
        panel.state.height = 9;
        panel.arrange();
        assertEquals(1000 - 90 + (int) value(panel, "frame"), panel.bounds().bottom, 1);
        assertTrue("" + panel.bounds(), panel.bounds().top >= -1);
    }

    @Test public void theKeyboardIsRemembered() {
        OverlayStore store = new OverlayStore(context);
        assertEquals(List.of("Copy", "Paste", "Undo", "Alt+Tab"), List.of(store.shortcuts.get(0).title(context), store.shortcuts.get(1).title(context),
                store.shortcuts.get(2).title(context), store.shortcuts.get(3).title(context)));
        store.keyboardWide = "alice";
        store.shortcuts.set(2, OverlayItem.button(VK_LWIN, (int) 'D'));
        OverlayStore.WindowState state = store.window("keyboard_alice");
        state.size = KeyboardStyle.LARGE;
        state.locked = true;
        store.saveWindow("keyboard_alice", state);
        OverlayStore again = new OverlayStore(context);
        assertSame(KeyboardStyle.ALICE, KeyboardStyle.find(again.keyboardWide, false, true));
        assertSame(KeyboardStyle.COMPACT, KeyboardStyle.find(again.keyboardUpright, true, false));
        // What the earlier versions called the layout for a PC is gone, so the new one takes its place
        assertSame(KeyboardStyle.APART, KeyboardStyle.find("pc", false, true));
        assertEquals("Win+D", again.shortcuts.get(2).title(context));
        assertEquals("Paste", again.shortcuts.get(1).title(context));
        assertEquals(KeyboardStyle.LARGE, again.window("keyboard_alice").size);
        assertTrue(again.window("keyboard_alice").locked);
        assertFalse(again.window("keyboard").locked);
    }

    private static void finger(KeyboardView view, int action, float... at) {
        int count = at.length / 2, index = action >> 8;
        android.view.MotionEvent.PointerProperties[] ids = new android.view.MotionEvent.PointerProperties[count];
        android.view.MotionEvent.PointerCoords[] places = new android.view.MotionEvent.PointerCoords[count];
        for (int i = 0; i < count; i++) {
            ids[i] = new android.view.MotionEvent.PointerProperties();
            ids[i].id = i;
            places[i] = new android.view.MotionEvent.PointerCoords();
            places[i].x = at[2 * i];
            places[i].y = at[2 * i + 1];
        }
        android.view.MotionEvent event = android.view.MotionEvent.obtain(1000, 1000, action, count, ids, places, 0, 0, 1, 1, 0, 0, 0, 0);
        view.onTouchEvent(event);
        event.recycle();
    }

    private static void tap(KeyboardView view, RectF key) {
        finger(view, 0, key.centerX(), key.centerY());
        finger(view, 1, key.centerX(), key.centerY());
    }

    @Test public void theOtherPageTypesSigns() throws Exception {
        List<String> typed = new ArrayList<>();
        KeyboardView view = new KeyboardView(context, new Mm(metrics()), false, (code, down) -> typed.add(Integer.toHexString(code) + (down ? "+" : "-")));
        new android.widget.FrameLayout(context).addView(view);
        view.layout(0, 0, 1400, 500);
        java.util.Map<String, RectF> letters = keys(view, 0), signs = keys(view, 1);
        tap(view, letters.get("`"));
        assertEquals(List.of("c0+", "c0-"), typed);
        typed.clear();
        // A tap turns the page and it stays
        tap(view, letters.get("?123"));
        assertTrue(typed.isEmpty());
        tap(view, signs.get("~"));
        assertEquals(List.of("a0+", "c0+", "c0-", "a0-"), typed);
        typed.clear();
        tap(view, signs.get("7"));
        assertEquals(List.of("37+", "37-"), typed);
        typed.clear();
        // Typing fast, the next finger lands before the first one lifts
        RectF at = signs.get("@"), seven = signs.get("7");
        finger(view, 0, at.centerX(), at.centerY());
        finger(view, 5 | 1 << 8, at.centerX(), at.centerY(), seven.centerX(), seven.centerY());
        finger(view, 6, at.centerX(), at.centerY(), seven.centerX(), seven.centerY());
        assertEquals(List.of("a0+", "32+", "32-", "a0-", "37+"), typed);
        view.release();
        assertEquals("37-", typed.get(typed.size() - 1));
        typed.clear();
        tap(view, signs.get("ABC"));
        pass(400);
        // Alt stays for the key on the other page, and holding the page key comes back by itself
        tap(view, letters.get("Alt"));
        RectF page = letters.get("?123"), f4 = signs.get("F4");
        finger(view, 0, page.centerX(), page.centerY());
        finger(view, 5 | 1 << 8, page.centerX(), page.centerY(), f4.centerX(), f4.centerY());
        finger(view, 6 | 1 << 8, page.centerX(), page.centerY(), f4.centerX(), f4.centerY());
        finger(view, 1, page.centerX(), page.centerY());
        assertEquals(List.of("a4+", "73+", "73-", "a4-"), typed);
        typed.clear();
        tap(view, letters.get("Q"));
        assertEquals(List.of("51+", "51-"), typed);
        // Or one finger slides from it to the sign
        typed.clear();
        finger(view, 0, page.centerX(), page.centerY());
        finger(view, 2, at.centerX(), at.centerY());
        finger(view, 1, at.centerX(), at.centerY());
        tap(view, letters.get("Q"));
        assertEquals(List.of("a0+", "32+", "32-", "a0-", "51+", "51-"), typed);
        // Closing it in the middle leaves nothing down
        typed.clear();
        tap(view, letters.get("?123"));
        finger(view, 0, at.centerX(), at.centerY());
        view.release();
        assertEquals(List.of("a0+", "32+", "32-", "a0-"), typed);
    }

    private KeyboardView typingInto(List<String> typed, KeyboardStyle style) {
        KeyboardView view = new KeyboardView(context, new Mm(metrics()), false, (code, down) -> typed.add(Integer.toHexString(code) + (down ? "+" : "-")));
        view.setStyle(style, false, OWN);
        new android.widget.FrameLayout(context).addView(view);
        view.layout(0, 0, 1400, 500);
        return view;
    }

    @Test public void pullingAKeyDownTypesItsSign() throws Exception {
        List<String> typed = new ArrayList<>();
        KeyboardView view = typingInto(typed, KeyboardStyle.BIG);
        java.util.Map<String, RectF> keys = keys(view, 0);
        RectF one = keys.get("1"), e = keys.get("E"), t = keys.get("T");
        finger(view, 0, one.centerX(), one.centerY());
        finger(view, 2, one.centerX(), one.centerY() + 60);
        finger(view, 1, one.centerX(), one.centerY() + 80);
        finger(view, 0, e.centerX(), e.centerY());
        finger(view, 1, e.centerX() + 5, e.centerY() + 60);
        assertEquals(List.of("a0+", "31+", "31-", "a0-", "db+", "db-"), typed);
        // Typed fast, the letters still arrive in order
        typed.clear();
        finger(view, 0, e.centerX(), e.centerY());
        finger(view, 5 | 1 << 8, e.centerX(), e.centerY(), t.centerX(), t.centerY());
        finger(view, 6, e.centerX(), e.centerY(), t.centerX(), t.centerY());
        assertEquals(List.of("45+", "45-"), typed);
        pass(200);
        assertEquals(List.of("45+", "45-", "54+"), typed);
        // Held long enough it stays down, and a pull is too late
        finger(view, 2, t.centerX(), t.centerY() + 80);
        assertEquals(3, typed.size());
        view.release();
        assertEquals("54-", typed.get(3));
        // With Shift it is the letter
        typed.clear();
        tap(view, keys.get("Shift"));
        finger(view, 0, e.centerX(), e.centerY());
        finger(view, 1, e.centerX(), e.centerY() + 60);
        assertEquals(List.of("a0+", "45+", "45-", "a0-"), typed);
        // Closed while it waits, nothing is left down
        typed.clear();
        finger(view, 0, e.centerX(), e.centerY());
        view.release();
        pass(300);
        assertTrue(typed.isEmpty());
    }

    @Test public void brushedCommandsDoNothingWhileTyping() throws Exception {
        List<String> typed = new ArrayList<>();
        KeyboardView view = typingInto(typed, KeyboardStyle.APART);
        java.util.Map<String, RectF> keys = keys(view, 0);
        RectF ctrl = keys.get("Ctrl"), a = keys.get("A");
        tap(view, a);
        tap(view, ctrl);
        tap(view, keys.get("Copy"));
        tap(view, keys.get("W"));
        assertEquals(List.of("41+", "41-", "57+", "57-"), typed);
        // Held on purpose it counts
        typed.clear();
        finger(view, 0, ctrl.centerX(), ctrl.centerY());
        pass(200);
        finger(view, 5 | 1 << 8, ctrl.centerX(), ctrl.centerY(), a.centerX(), a.centerY());
        finger(view, 6 | 1 << 8, ctrl.centerX(), ctrl.centerY(), a.centerX(), a.centerY());
        finger(view, 1, ctrl.centerX(), ctrl.centerY());
        assertEquals(List.of("a2+", "41+", "41-", "a2-"), typed);
        // After a rest a tap is enough
        typed.clear();
        pass(400);
        tap(view, ctrl);
        tap(view, a);
        assertEquals(List.of("a2+", "41+", "41-", "a2-"), typed);
    }

    @Test public void theRoomCanBeChangedButNotOnTheStandardBoard() {
        for (KeyboardStyle style : KeyboardStyle.ALL) {
            KeyboardView view = new KeyboardView(context, new Mm(metrics()), false, (code, down) -> {
            });
            view.setStyle(style, false, OWN);
            float before = view.across();
            KeyboardView.Typing typing = new KeyboardView.Typing();
            typing.room = 1;
            view.setTyping(typing, new TouchLearning());
            assertEquals(style.id, style.canPart(), view.across() > before);
        }
        assertFalse(KeyboardStyle.PC.canPart() || KeyboardStyle.DENSE.canPart());
        assertTrue(KeyboardStyle.APART.canPart());
    }

    @Test public void theRoomBesideTheLettersIsForThem() throws Exception {
        for (KeyboardStyle style : new KeyboardStyle[]{KeyboardStyle.APART, KeyboardStyle.COLUMNS}) {
            List<String> typed = new ArrayList<>();
            KeyboardView view = typingInto(typed, style);
            java.util.Map<String, RectF> keys = keys(view, 0);
            RectF caps = keys.get("Caps"), a = keys.get("A");
            assertTrue(style.id, a.left - caps.right > 20);
            float x = caps.right + (a.left - caps.right) * 0.3f;
            tap(view, new RectF(x, a.top, x, a.bottom));
            assertEquals(style.id, List.of("41+", "41-"), typed);
        }
    }

    @Test public void theKeyboardLearnsWhereFingersLand() throws Exception {
        List<String> typed = new ArrayList<>();
        KeyboardView view = typingInto(typed, KeyboardStyle.PC);
        java.util.Map<String, RectF> keys = keys(view, 0);
        RectF d = keys.get("D"), f = keys.get("F");
        // Just over the border to F
        float off = f.left + 6;
        tap(view, new RectF(off, d.top, off, d.bottom));
        assertEquals(List.of("46+", "46-"), typed);
        // This hand always lands far to the right
        for (int i = 0; i < 30; i++) {
            for (String letter : new String[]{"D", "S", "A"}) {
                RectF key = keys.get(letter);
                float x = key.centerX() + key.width() * 0.35f;
                tap(view, new RectF(x, key.top, x, key.bottom));
            }
            tap(view, keys.get(""));
        }
        typed.clear();
        tap(view, new RectF(off, d.top, off, d.bottom));
        assertEquals(List.of("44+", "44-"), typed);
        // The middle of a key is always that key
        typed.clear();
        tap(view, f);
        assertEquals(List.of("46+", "46-"), typed);
        TouchLearning again = TouchLearning.from(view.learning.toString());
        assertEquals(view.learning.dx('D'), again.dx('D'), 0.01f);
        assertTrue(again.dx('D') > 0.2f && again.dx('K') == 0);
        // Damaged notes are no reason to crash
        TouchLearning.from("D:x:1:2;;Z:1:1;?:1:1:1");
    }

    @Test public void signsCanBePickedForAButton() throws Exception {
        List<String> typed = new ArrayList<>();
        KeyboardView view = new KeyboardView(context, new Mm(metrics()), true, (code, down) -> typed.add(Integer.toHexString(code) + (down ? "+" : "-")));
        new android.widget.FrameLayout(context).addView(view);
        view.layout(0, 0, 1400, 500);
        tap(view, keys(view, 0).get("?123"));
        tap(view, keys(view, 1).get("!"));
        assertEquals(Set.of(VK_SHIFT, (int) '1'), view.picked);
        tap(view, keys(view, 1).get("!"));
        assertEquals(List.of("a0+", "31+", "31-"), typed);
        assertEquals(Set.of(VK_SHIFT), view.picked);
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
        dispatcher.stick(this, true, 1, -1);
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
            RectF r = old.place(item, new Area(old.landscapeWidth, old.landscapeHeight));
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

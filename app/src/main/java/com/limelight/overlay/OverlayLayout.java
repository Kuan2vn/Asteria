package com.limelight.overlay;

import static com.limelight.overlay.InputCodes.*;

import android.graphics.RectF;

import com.limelight.overlay.OverlayItem.Placement;
import com.limelight.overlay.OverlayItem.Step;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** A named arrangement of buttons with its own look. */
final class OverlayLayout {
    static final int GAMEPAD_AND_SHORTCUTS = 0, GAMEPAD = 1, KEYBOARD_AND_MOUSE = 2, EMPTY = 3,
            SHOOTER = 4, ACTION = 5, CLAW = 6, RACING = 7, FIGHTING = 8, PSP = 9, THIRD_PERSON = 10, STEALTH = 11, OPEN_WORLD = 12,
            AXE = 13, SWORD = 14, BRAWL = 15, SKILLS = 16, STYLISH = 17, GHOST = 18, MAGIC = 19, TURNS = 20, TACTICS = 21, KOMBAT = 22, FEW = 23;

    /** Width of the gamepad with both halves next to each other, in face buttons. */
    private static final float GAMEPAD_UNITS = 13.6f;

    String name = "";
    String theme = OverlayTheme.DEFAULT;
    int opacity = 50;
    /** Shape of the buttons and of the d-pad that have none of their own. Empty to follow the theme. */
    String shape = "", dpad = "";
    /** Size in millimetres of the screen each arrangement was made on. */
    float landscapeWidth, landscapeHeight, portraitWidth, portraitHeight;
    final List<OverlayItem> items = new ArrayList<>();

    /** Where an item goes on an area of the given size, all in millimetres. */
    RectF place(OverlayItem item, float width, float height) {
        boolean upright = height > width;
        Placement p = upright ? item.portrait : item.landscape;
        float scale;
        if (p != null) {
            float madeWidth = upright ? portraitWidth : landscapeWidth, madeHeight = upright ? portraitHeight : landscapeHeight;
            scale = madeWidth <= 0 || madeHeight <= 0 ? 1 : Math.min(width / madeWidth, height / madeHeight);
        } else if (upright) {
            // Not arranged for this orientation yet: the clusters of each side come closer and stay low
            p = item.landscape.copy();
            scale = Math.min(width / (landscapeWidth * 0.8f), 1);
            if (p.anchorY != 1) {
                float top = p.anchorY * landscapeHeight + p.dy;
                p.anchorY = 1;
                p.dy = top - landscapeHeight;
            }
        } else {
            p = item.portrait;
            scale = Math.min(width / portraitWidth, height / portraitHeight);
        }
        scale = Math.max(0.3f, Math.min(1, scale));
        float w = p.width * scale, h = p.height * scale;
        float x = clamp(p.anchorX * width + p.dx * scale, w / 2, width - w / 2);
        float y = clamp(p.anchorY * height + p.dy * scale, h / 2, height - h / 2);
        return new RectF(x - w / 2, y - h / 2, x + w / 2, y + h / 2);
    }

    /** Makes the arrangement shown now the one of this orientation, so it can be edited as seen. */
    void adopt(float width, float height) {
        boolean upright = height > width;
        List<RectF> places = new ArrayList<>();
        for (OverlayItem item : items) {
            places.add(place(item, width, height));
        }
        if (upright) {
            portraitWidth = width;
            portraitHeight = height;
        } else {
            landscapeWidth = width;
            landscapeHeight = height;
        }
        for (int i = 0; i < items.size(); i++) {
            Placement old = upright ? items.get(i).portrait : items.get(i).landscape;
            setPlace(items.get(i), places.get(i), width, height);
            // A row in the middle stays together: only buttons moved by hand look for another edge
            if (old != null) (upright ? items.get(i).portrait : items.get(i).landscape).holdBy(old, places.get(i), width, height);
        }
    }

    /** Makes every button of the arrangement larger or smaller than it was in the given copy of this layout. */
    void resize(OverlayLayout before, float factor, float width, float height) {
        for (int i = 0; i < items.size(); i++) {
            Placement p = height > width ? before.items.get(i).portrait : before.items.get(i).landscape;
            // Away from the edge it is held by, so the groups keep their arrangement
            p = new Placement(p.anchorX, p.anchorY, p.dx * factor, p.dy * factor, p.width * factor, p.height * factor);
            if (height > width) items.get(i).portrait = p;
            else items.get(i).landscape = p;
        }
    }

    void setPlace(OverlayItem item, RectF r, float width, float height) {
        Placement p = new Placement(0, 0, 0, 0, r.width(), r.height());
        p.moveTo(r.centerX(), r.centerY(), width, height);
        if (height > width) {
            item.portrait = p;
        } else {
            item.landscape = p;
        }
    }

    private static float clamp(float v, float min, float max) {
        return max < min ? (min + max) / 2 : Math.max(min, Math.min(max, v));
    }

    OverlayLayout copy() {
        try {
            return fromJson(toJson());
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    JSONObject toJson() throws JSONException {
        JSONArray list = new JSONArray();
        for (OverlayItem item : items) {
            list.put(item.toJson());
        }
        JSONObject o = new JSONObject().put("name", name).put("theme", theme).put("opacity", opacity);
        if (!shape.isEmpty()) o.put("shape", shape);
        if (!dpad.isEmpty()) o.put("dpad", dpad);
        return o
                .put("landscapeWidth", landscapeWidth).put("landscapeHeight", landscapeHeight)
                .put("portraitWidth", portraitWidth).put("portraitHeight", portraitHeight).put("items", list);
    }

    static OverlayLayout fromJson(JSONObject o) throws JSONException {
        OverlayLayout layout = new OverlayLayout();
        layout.name = o.getString("name");
        layout.theme = o.optString("theme", OverlayTheme.DEFAULT);
        layout.opacity = Math.max(0, Math.min(100, o.optInt("opacity", 50)));
        layout.shape = o.optString("shape");
        layout.dpad = o.optString("dpad");
        layout.landscapeWidth = (float) o.optDouble("landscapeWidth", 0);
        layout.landscapeHeight = (float) o.optDouble("landscapeHeight", 0);
        layout.portraitWidth = (float) o.optDouble("portraitWidth", 0);
        layout.portraitHeight = (float) o.optDouble("portraitHeight", 0);
        JSONArray list = o.getJSONArray("items");
        for (int i = 0; i < list.length(); i++) {
            OverlayItem item = OverlayItem.fromJson(list.getJSONObject(i));
            if (item.landscape != null && layout.landscapeWidth <= 0 || item.portrait != null && layout.portraitWidth <= 0) {
                throw new JSONException("Layout without a screen size");
            }
            layout.items.add(item);
        }
        return layout;
    }

    /** Diameter of a face button: as wide as a finger, within what the screen has room for. */
    static float unit(float width, float height) {
        float size = Math.min(Math.min(width, height) * 0.135f, Math.max(width, height) / GAMEPAD_UNITS);
        return Math.max(6, Math.min(12.5f, size));
    }

    static OverlayLayout create(int template, String name, float screenWidth, float screenHeight) {
        OverlayLayout layout = new OverlayLayout();
        layout.name = name;
        // Templates are made for the long side down; portrait follows from it
        float width = Math.max(screenWidth, screenHeight), height = Math.min(screenWidth, screenHeight);
        layout.landscapeWidth = width;
        layout.landscapeHeight = height;
        float u = unit(width, height);
        // On a tablet the thumbs rest higher
        float low = -Math.max(0, height / u - 7.4f) * 0.2f * u;
        if (template == GAMEPAD || template == GAMEPAD_AND_SHORTCUTS) {
            addGamepad(layout.items, u, low);
        }
        if (template == GAMEPAD_AND_SHORTCUTS) {
            OverlayItem[] keys = {OverlayItem.button(0x1B), OverlayItem.button(VK_ALT, VK_TAB), OverlayItem.button(VK_LWIN),
                    OverlayItem.button(VK_CTRL, (int) 'C'), OverlayItem.button(VK_CTRL, (int) 'V'), OverlayItem.button(0x0D)};
            // Between the shoulder buttons where it is wide enough, below them where it is not
            float y = width < 17.6f * u ? Math.max(2.05f * u, height + low - 5.35f * u) : 2.05f * u;
            for (int i = 0; i < keys.length; i++) {
                layout.items.add(keys[i].at(0.5f, 0, (i - 2.5f) * 1.45f * u, y, 1.35f * u, 0.8f * u));
            }
        }
        if (template == KEYBOARD_AND_MOUSE) {
            addKeyboardAndMouse(layout.items, u, low);
        }
        if (template >= SHOOTER) {
            LayoutPresets.fill(layout, template, u, low);
            return layout;
        }
        // Held upright, a phone has no room for both halves next to each other, but plenty below the picture
        if (height < GAMEPAD_UNITS * u && !layout.items.isEmpty()) {
            layout.portraitWidth = height;
            layout.portraitHeight = width;
            if (template == KEYBOARD_AND_MOUSE) {
                stackKeyboardAndMouse(layout.items, u);
            } else {
                stackGamepad(layout.items, u);
            }
        }
        return layout;
    }

    /** Same order as {@link #addGamepad}, then the shortcuts. */
    private static void stackGamepad(List<OverlayItem> items, float u) {
        float[][] places = {
                {0, 1, 1.75f, -4.7f, 2.8f, 2.8f}, {0, 1, 2.35f, -1.65f, 2.5f, 2.5f}, {1, 1, -2.35f, -1.65f, 2.5f, 2.5f},
                {1, 1, -1.75f, -3.65f, 1, 1}, {1, 1, -0.7f, -4.7f, 1, 1}, {1, 1, -2.8f, -4.7f, 1, 1}, {1, 1, -1.75f, -5.75f, 1, 1},
                {0, 1, 1, -7.05f, 1.6f, 1}, {0, 1, 2.7f, -7.05f, 1.6f, 1}, {1, 1, -1, -7.05f, 1.6f, 1}, {1, 1, -2.7f, -7.05f, 1.6f, 1},
                {0, 1, 0.55f, -0.65f, 0.9f, 0.9f}, {1, 1, -0.55f, -0.65f, 0.9f, 0.9f},
                {0.5f, 1, -1.6f, -8.2f, 1.35f, 0.7f}, {0.5f, 1, 0, -8.2f, 0.9f, 0.9f}, {0.5f, 1, 1.6f, -8.2f, 1.35f, 0.7f}};
        for (int i = 0; i < items.size(); i++) {
            stack(items.get(i), i < places.length ? places[i] : new float[]{0.5f, 0, (i - places.length - 2.5f) * 1.18f, 1.3f, 1.1f, 0.8f}, u);
        }
    }

    /** Same order as {@link #addKeyboardAndMouse}. */
    private static void stackKeyboardAndMouse(List<OverlayItem> items, float u) {
        float[][] places = {
                {0, 1, 1.8f, -2, 3, 3}, {0, 1, 0.95f, -4.2f, 1.35f, 1}, {0, 1, 2.45f, -4.2f, 1.35f, 1},
                {1, 1, -1.05f, -2.85f, 1.5f, 1.5f}, {1, 1, -2.55f, -2.7f, 1.25f, 1.25f}, {1, 1, -1.4f, -0.95f, 2.2f, 1},
                {1, 1, -0.7f, -4.3f, 1, 1}, {1, 1, -1.85f, -4.3f, 1, 1}, {1, 1, -3, -4.3f, 1, 1},
                {1, 1, -0.8f, -5.45f, 1.1f, 0.9f}, {1, 1, -2.05f, -5.45f, 1.1f, 0.9f},
                {0, 1, 0.95f, -5.45f, 1.35f, 0.8f}, {0, 1, 2.45f, -5.45f, 1.35f, 0.8f}};
        for (int i = 0; i < items.size(); i++) {
            stack(items.get(i), i < places.length ? places[i] : new float[]{0.5f, 1, (i - places.length - 2) * 1.1f, -6.6f, 1, 0.8f}, u);
        }
    }

    private static void stack(OverlayItem item, float[] p, float u) {
        item.portrait = new Placement(p[0], p[1], p[2] * u, p[3] * u, p[4] * u, p[5] * u);
    }

    private static void addGamepad(List<OverlayItem> items, float u, float low) {
        items.add(OverlayItem.control(OverlayItem.STICK, OverlayItem.PAD_LEFT).at(0, 1, 2.15f * u, low - 2.2f * u, 2.9f * u, 2.9f * u));
        items.add(OverlayItem.control(OverlayItem.DPAD, OverlayItem.PAD_DPAD).at(0, 1, 5.1f * u, low - 1.7f * u, 2.6f * u, 2.6f * u));
        items.add(OverlayItem.control(OverlayItem.STICK, OverlayItem.PAD_RIGHT).at(1, 1, -5.6f * u, low - 1.7f * u, 2.6f * u, 2.6f * u));
        items.add(pad(PAD_A, 1, 1, -2.2f * u, low - 1.35f * u, u, u));
        items.add(pad(PAD_B, 1, 1, -1.15f * u, low - 2.4f * u, u, u));
        items.add(pad(PAD_X, 1, 1, -3.25f * u, low - 2.4f * u, u, u));
        items.add(pad(PAD_Y, 1, 1, -2.2f * u, low - 3.45f * u, u, u));
        items.add(pad(PAD_LT, 0, 1, 1.4f * u, low - 6.4f * u, 1.9f * u, u));
        items.add(pad(PAD_LB, 0, 1, 3.5f * u, low - 6.4f * u, 1.9f * u, u));
        items.add(pad(PAD_RT, 1, 1, -1.4f * u, low - 6.4f * u, 1.9f * u, u));
        items.add(pad(PAD_RB, 1, 1, -3.5f * u, low - 6.4f * u, 1.9f * u, u));
        items.add(pad(PAD_L3, 0, 1, 0.95f * u, low - 4.7f * u, 0.9f * u, 0.9f * u));
        items.add(pad(PAD_R3, 1, 1, -0.95f * u, low - 4.7f * u, 0.9f * u, 0.9f * u));
        items.add(pad(PAD_BACK, 0.5f, 0, -1.6f * u, 0.85f * u, 1.35f * u, 0.7f * u));
        items.add(pad(PAD_GUIDE, 0.5f, 0, 0, 0.85f * u, 0.9f * u, 0.9f * u));
        items.add(pad(PAD_START, 0.5f, 0, 1.6f * u, 0.85f * u, 1.35f * u, 0.7f * u));
    }

    private static OverlayItem pad(int code, float anchorX, float anchorY, float dx, float dy, float w, float h) {
        return OverlayItem.button(code).at(anchorX, anchorY, dx, dy, w, h);
    }

    private static void addKeyboardAndMouse(List<OverlayItem> items, float u, float low) {
        items.add(OverlayItem.control(OverlayItem.STICK, OverlayItem.WASD).at(0, 1, 2.3f * u, low - 2.4f * u, 3 * u, 3 * u));
        OverlayItem run = pad(VK_SHIFT, 0, 1, 4.7f * u, low - 0.9f * u, 1.35f * u, u);
        run.toggle = true;
        items.add(run);
        items.add(pad(VK_CTRL, 0, 1, 4.7f * u, low - 2.1f * u, 1.35f * u, u));
        items.add(pad(MOUSE_LEFT, 1, 1, -1.5f * u, low - 2.7f * u, 1.5f * u, 1.5f * u));
        items.add(pad(MOUSE_RIGHT, 1, 1, -3.2f * u, low - 2.3f * u, 1.25f * u, 1.25f * u));
        items.add(pad(0x20, 1, 1, -2.2f * u, low - 0.95f * u, 2.2f * u, u));
        int[] near = {'R', 'E', 'F'};
        for (int i = 0; i < near.length; i++) {
            items.add(pad(near[i], 1, 1, -(1.15f + 1.15f * i) * u, low - 4.2f * u, u, u));
        }
        items.add(pad(WHEEL_UP, 1, 1, -4.8f * u, low - 3.1f * u, 1.1f * u, 0.9f * u));
        items.add(pad(WHEEL_DOWN, 1, 1, -4.8f * u, low - 2.1f * u, 1.1f * u, 0.9f * u));
        items.add(pad(0x1B, 0, 0, 1.1f * u, 0.85f * u, 1.35f * u, 0.8f * u));
        items.add(pad(VK_TAB, 0, 0, 2.6f * u, 0.85f * u, 1.35f * u, 0.8f * u));
        for (int i = 0; i < 5; i++) {
            items.add(pad('1' + i, 0.5f, 0, (i - 2) * 1.1f * u, 0.85f * u, u, 0.8f * u));
        }
    }

    /** A step that is only a pause does nothing on its own. */
    static boolean pressesSomething(List<Step> steps) {
        for (Step step : steps) {
            if (!step.codes.isEmpty()) return true;
        }
        return false;
    }
}

package com.limelight.overlay;

import static com.limelight.overlay.InputCodes.*;

import android.graphics.RectF;

import com.limelight.overlay.OverlayItem.Placement;
import com.limelight.overlay.OverlayItem.Step;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** A named arrangement of buttons with its own look. */
final class OverlayLayout {
    static final int GAMEPAD_AND_SHORTCUTS = 0, GAMEPAD = 1, KEYBOARD_AND_MOUSE = 2, EMPTY = 3,
            SHOOTER = 4, ACTION = 5, CLAW = 6, RACING = 7, FIGHTING = 8, PSP = 9, THIRD_PERSON = 10, STEALTH = 11, OPEN_WORLD = 12,
            AXE = 13, SWORD = 14, BRAWL = 15, SKILLS = 16, STYLISH = 17, GHOST = 18, MAGIC = 19, TURNS = 20, TACTICS = 21, KOMBAT = 22, FEW = 23, LEFT_AIM = 24;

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

    /** Where the thumbs rest in an arrangement: from their side edge and from the bottom. And the size setting it was made with. */
    static final class Rest {
        final float leftX, leftY, rightX, rightY, size;

        Rest(float leftX, float leftY, float rightX, float rightY, float size) {
            this.leftX = leftX;
            this.leftY = leftY;
            this.rightX = rightX;
            this.rightY = rightY;
            this.size = size;
        }

        Rest times(float factor) {
            return new Rest(leftX * factor, leftY * factor, rightX * factor, rightY * factor, size);
        }

        private JSONArray toJson() throws JSONException {
            JSONArray a = new JSONArray();
            for (float v : new float[]{leftX, leftY, rightX, rightY, size}) a.put(Math.round(v * 100) / 100.0);
            return a;
        }

        private static Rest fromJson(JSONArray a) throws JSONException {
            return a == null ? null : new Rest((float) a.getDouble(0), (float) a.getDouble(1), (float) a.getDouble(2),
                    (float) a.getDouble(3), Math.max(0.3f, (float) a.getDouble(4)));
        }
    }

    /** Null in layouts of older versions, and in portrait while it only follows from landscape. */
    private Rest landscapeRest, portraitRest;
    /** A ready one that nobody has changed: it may still make way for a camera hole. */
    private boolean ready;

    /** The arrangement in an area: how large, and how far each half moves to the thumb. */
    private final class Fit {
        final Area area;
        final boolean upright;
        final List<Placement> placements = new ArrayList<>();
        /** Of the thumbs, as the arrangement was made. */
        final Rest rest;
        final float[] left, right;
        /** Size of the buttons compared to the screen they were made on, 0 to shrink everything alike. */
        private final float times;

        Fit(Area area, float times) {
            this.area = area;
            this.times = times;
            upright = area.isUpright();
            boolean own = upright ? portraitRest != null || !items.isEmpty() && items.get(0).portrait != null : landscapeWidth > 0;
            Rest made = upright && own ? portraitRest != null ? portraitRest : olderPortraitRest() : landscapeRest != null ? landscapeRest : olderRest();
            float grow = area.size / made.size;
            rest = made.times((times > 0 ? times : scale(own)) * grow);
            for (OverlayItem item : items) placements.add(scaled(item, grow));
            left = shift(false);
            right = shift(true);
        }

        /** Never larger than it was made, but smaller where there is less room. */
        private float scale(boolean own) {
            float width = own == upright ? portraitWidth : landscapeWidth, height = own == upright ? portraitHeight : landscapeHeight;
            float scale = width <= 0 || height <= 0 ? 1 :
                    // Not arranged for this orientation yet: the clusters of each side come closer
                    // On a tablet there is more between them than they need
                    upright && !own ? area.width / Math.min(width * 0.8f, ready ? 13.9f * unit(width, height) : width) : Math.min(area.width / width, area.height / height);
            return Math.max(0.3f, Math.min(1, scale));
        }

        private Placement scaled(OverlayItem item, float grow) {
            Placement p = upright ? item.portrait : item.landscape;
            boolean own = p != null;
            if (!own) {
                p = (upright ? item.landscape : item.portrait).copy();
                // Upright they stay low
                if (upright && p.anchorY != 1) {
                    float top = p.anchorY * landscapeHeight + p.dy;
                    p.anchorY = 1;
                    p.dy = top - landscapeHeight;
                }
            }
            // The free areas are as large as the screen allows, not as the buttons
            if (item.isZone() && times > 0) {
                float x = area.width / landscapeWidth, y = area.height / landscapeHeight;
                return new Placement(p.anchorX, p.anchorY, p.dx * x, p.dy * y, p.width * x, p.height * y);
            }
            float s = times > 0 ? times * grow : scale(own) * (item.isZone() ? 1 : grow);
            return new Placement(p.anchorX, p.anchorY, p.dx * s, p.dy * s, p.width * s, p.height * s);
        }

        private boolean follows(int i, boolean rightHand) {
            Placement p = placements.get(i);
            return !items.get(i).isZone() && p.anchorY > 0 && p.anchorX == (rightHand ? 1 : 0);
        }

        private RectF rect(Placement p) {
            float x = p.anchorX * area.width + p.dx, y = p.anchorY * area.height + p.dy;
            return new RectF(x - p.width / 2, y - p.height / 2, x + p.width / 2, y + p.height / 2);
        }

        /** How far one half moves inwards and up. It stays whole, on its side and below the row at the top. */
        private float[] shift(boolean rightHand) {
            float x = 0, y = 0;
            float[] thumb = rightHand ? area.right : area.left;
            if (thumb != null) {
                x = thumb[0] - (rightHand ? rest.rightX : rest.leftX);
                y = thumb[1] - (rightHand ? rest.rightY : rest.leftY);
            } else if (times > 0 || !upright && landscapeHeight > 0 && area.height > landscapeHeight * 1.15f) {
                // Made on a phone and shown on a tablet, where the hands are higher, or the other way round
                float[] here = thumbs(area.width, area.height), there = thumbs(landscapeWidth, landscapeHeight);
                float s = times > 0 ? times : 1;
                x = here[0] - there[0] * s;
                y = here[1] - there[1] * s;
            }
            List<RectF> half = new ArrayList<>(), others = new ArrayList<>();
            RectF all = new RectF();
            float beyond = 0;
            for (int i = 0; i < placements.size(); i++) {
                RectF r = rect(placements.get(i));
                if (items.get(i).isZone()) continue;
                if (follows(i, rightHand)) {
                    if (half.isEmpty()) all.set(r);
                    else all.union(r);
                    half.add(r);
                } else if (follows(i, !rightHand)) {
                    // The other half may reach a little over the middle
                    beyond = Math.max(beyond, rightHand ? r.right - area.width / 2 : area.width / 2 - r.left);
                } else {
                    others.add(r);
                }
            }
            if (half.isEmpty()) return new float[2];
            float edge = rightHand ? area.width - all.right : all.left, inner = area.width / 2 - beyond - (rightHand ? area.width - all.left : all.right);
            float down = area.height - all.bottom;
            x = within(x, -edge, inner);
            y = within(y, -down, all.top);
            // As far as the buttons at the top and in the middle allow, first up and then inwards
            float touching = Math.max(0.3f, overlap(half, others, rightHand, 0, 0));
            float full = y;
            for (int step = 19; step >= 0 && overlap(half, others, rightHand, 0, y) > touching; step--) y = full * step / 20;
            full = x;
            for (int step = 19; step >= 0 && overlap(half, others, rightHand, x, y) > touching; step--) x = full * step / 20;
            if (!ready) return new float[]{x, y};
            for (RectF hole : area.holes) {
                if (hole.centerX() > area.width / 2 != rightHand) continue;
                List<RectF> holes = Collections.singletonList(hole);
                float inwards = 0, lower = 0;
                for (RectF part : half) {
                    RectF r = moved(new RectF(part), rightHand, x, y);
                    if (!RectF.intersects(r, hole)) continue;
                    inwards = Math.max(inwards, (rightHand ? r.right - hole.left : hole.right - r.left) + 0.5f);
                    lower = Math.max(lower, hole.bottom - r.top + 0.5f);
                }
                if (inwards == 0) continue;
                boolean under = lower <= y + down && overlap(half, holes, rightHand, x, y - lower) == 0;
                boolean beside = x + inwards <= Math.max(inner, 0) && overlap(half, holes, rightHand, x + inwards, y) == 0 &&
                        overlap(half, others, rightHand, x + inwards, y) <= touching;
                if (under && (lower < inwards || !beside)) y -= lower;
                else if (beside) x += inwards;
            }
            return new float[]{x, y};
        }

        /** How deep the moved half lies on something else. */
        private float overlap(List<RectF> half, List<RectF> others, boolean rightHand, float x, float y) {
            float deepest = 0;
            RectF both = new RectF();
            for (RectF part : half) {
                RectF r = moved(new RectF(part), rightHand, x, y);
                for (RectF other : others) {
                    if (both.setIntersect(r, other)) deepest = Math.max(deepest, Math.min(both.width(), both.height()));
                }
            }
            return deepest;
        }

        private RectF moved(RectF r, boolean rightHand, float x, float y) {
            r.offset(rightHand ? -x : x, -y);
            return r;
        }

        private RectF shifted(int i) {
            RectF r = rect(placements.get(i));
            return follows(i, false) ? moved(r, false, left[0], left[1]) : follows(i, true) ? moved(r, true, right[0], right[1]) : r;
        }

        /** Whether everything has room without lying on something it did not lie on before. */
        boolean isTidy() {
            Fit made = new Fit(new Area(landscapeWidth, landscapeHeight), 0);
            RectF both = new RectF();
            for (int i = 0; i < placements.size(); i++) {
                if (items.get(i).isZone()) continue;
                RectF r = shifted(i), before = made.rect(made.placements.get(i));
                float grown = r.width() / before.width();
                if (r.left < -0.5f || r.top < -0.5f || r.right > area.width + 0.5f || r.bottom > area.height + 0.5f) return false;
                for (int j = 0; j < i; j++) {
                    if (items.get(j).isZone() || !both.setIntersect(r, shifted(j))) continue;
                    float deep = Math.min(both.width(), both.height());
                    if (deep > 0.6f && (!both.setIntersect(before, made.rect(made.placements.get(j))) || deep > Math.min(both.width(), both.height()) * grown + 0.6f)) return false;
                }
            }
            return true;
        }

        RectF place(int i) {
            RectF r = shifted(i);
            float x = clamp(r.centerX(), r.width() / 2, area.width - r.width() / 2), y = clamp(r.centerY(), r.height() / 2, area.height - r.height() / 2);
            r.offset(x - r.centerX(), y - r.centerY());
            return r;
        }

        /** Where the thumbs rest now. */
        Rest now() {
            return new Rest(area.left != null ? area.left[0] : rest.leftX + left[0], area.left != null ? area.left[1] : rest.leftY + left[1],
                    area.right != null ? area.right[0] : rest.rightX + right[0], area.right != null ? area.right[1] : rest.rightY + right[1], area.size);
        }
    }

    /** Limits a move, but never asks for one. */
    private static float within(float v, float min, float max) {
        return Math.max(Math.min(min, 0), Math.min(Math.max(max, 0), v));
    }

    /** On another screen the buttons get the size that suits it, as long as there is room. Those arranged by hand do not grow. */
    private Fit fit(Area area) {
        if (!area.isUpright() && landscapeWidth > 0 && landscapeHeight > 0) {
            float times = unit(area.width, area.height) / (landscapeRest == null ? olderUnit() : unit(landscapeWidth, landscapeHeight));
            if (Math.min(area.width / landscapeWidth, area.height / landscapeHeight) < 0.97f || ready && times > 1.03f) {
                if (!ready) times = Math.min(1, times);
                // Whether there is room must not depend on the hands, or the size would jump
                if (new Fit(new Area(area.width, area.height), times).isTidy()) return new Fit(area, times);
            }
        }
        return new Fit(area, 0);
    }

    /** Where the items go in an area, in their order. */
    List<RectF> places(Area area) {
        Fit fit = fit(area);
        List<RectF> places = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) places.add(fit.place(i));
        return places;
    }

    /** From the lowest to the topmost: a wide area leaves the touches to everything on it, a smaller area too. */
    List<OverlayItem> stacked() {
        List<OverlayItem> order = new ArrayList<>(items);
        Collections.sort(order, (a, b) -> Float.compare(zoneSize(b), zoneSize(a)));
        return order;
    }

    private static float zoneSize(OverlayItem item) {
        Placement p = item.landscape != null ? item.landscape : item.portrait;
        return item.isZone() ? p.width * p.height : 0;
    }

    RectF place(OverlayItem item, Area area) {
        return fit(area).place(items.indexOf(item));
    }

    /** Makes the arrangement shown now the one of this orientation, so it can be edited as seen. */
    void adopt(Area area) {
        boolean upright = area.isUpright();
        float width = area.width, height = area.height;
        List<RectF> places = places(area);
        Rest rest = fit(area).now();
        ready = false;
        if (upright) {
            portraitWidth = width;
            portraitHeight = height;
            portraitRest = rest;
        } else {
            landscapeWidth = width;
            landscapeHeight = height;
            landscapeRest = rest;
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
        // The thumbs stay where they are, so the halves come back to them
        if (height > width) portraitRest = before.portraitRest == null ? null : before.portraitRest.times(factor);
        else landscapeRest = before.landscapeRest == null ? null : before.landscapeRest.times(factor);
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
        if (ready) o.put("ready", true);
        if (landscapeRest != null) o.put("landscapeRest", landscapeRest.toJson());
        if (portraitRest != null) o.put("portraitRest", portraitRest.toJson());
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
        layout.ready = o.optBoolean("ready");
        layout.landscapeRest = Rest.fromJson(o.optJSONArray("landscapeRest"));
        layout.portraitRest = Rest.fromJson(o.optJSONArray("portraitRest"));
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
        // Thumbs hit 9 to 10 mm well, and do not grow with the screen
        return Math.max(6, Math.min(11, size));
    }

    /** On a phone the hands hold the lower corners, a tablet is held further up, close to where it balances. */
    private static float low(float height, float u) {
        return -Math.max(0, height / u - 7.4f) * 0.42f * u;
    }

    /** Where thumbs rest on a screen of this size: from the side edge and from the bottom. */
    private static float[] thumbs(float width, float height) {
        float u = unit(width, height);
        return new float[]{LayoutPresets.CENTER * u, LayoutPresets.CENTER * u - low(height, u)};
    }

    /** The versions before 20.2.6-plus12 had larger and lower buttons on a tablet, and did not write down where the thumbs are. */
    private Rest olderRest() {
        float height = landscapeWidth > 0 ? landscapeHeight : portraitWidth, u = olderUnit();
        float x = LayoutPresets.CENTER * u, y = x + Math.max(0, height / u - 7.4f) * 0.2f * u;
        return new Rest(x, y, x, y, 1);
    }

    private float olderUnit() {
        float width = Math.max(landscapeWidth, portraitHeight), height = landscapeWidth > 0 ? landscapeHeight : portraitWidth;
        return Math.max(6, Math.min(12.5f, Math.min(height * 0.135f, width / GAMEPAD_UNITS)));
    }

    /** Both halves are at the same height there. */
    private Rest olderPortraitRest() {
        for (OverlayItem item : items) {
            Placement p = item.portrait;
            if (p != null && p.anchorX == 0 && p.anchorY == 1 && !item.isZone() && !item.type.equals(OverlayItem.BUTTON)) return new Rest(p.dx, -p.dy, p.dx, -p.dy, 1);
        }
        return olderRest().times(0.6f);
    }

    static OverlayLayout create(int template, String name, float screenWidth, float screenHeight) {
        OverlayLayout layout = new OverlayLayout();
        layout.name = name;
        // Templates are made for the long side down; portrait follows from it
        float width = Math.max(screenWidth, screenHeight), height = Math.min(screenWidth, screenHeight);
        layout.landscapeWidth = width;
        layout.landscapeHeight = height;
        float u = unit(width, height);
        float low = low(height, u);
        layout.ready = true;
        layout.landscapeRest = template == GAMEPAD || template == GAMEPAD_AND_SHORTCUTS ? rest(2.15f, 2.2f, 2.2f, 2.4f, u, low) :
                template == KEYBOARD_AND_MOUSE ? rest(2.3f, 2.4f, 1.8f, 2.6f, u, low) :
                template == PSP ? rest(2.2f, 3, 2.45f, 3.3f, u, low) :
                template == FIGHTING || template == KOMBAT ? rest(2.35f, 2.5f, 2.6f, 2, u, low) :
                rest(LayoutPresets.CENTER, LayoutPresets.CENTER, LayoutPresets.CENTER, LayoutPresets.CENTER, u, low);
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
                layout.portraitRest = rest(1.8f, 2, 1.8f, 2.6f, u, 0);
            } else {
                stackGamepad(layout.items, u);
                layout.portraitRest = rest(1.75f, 4.7f, 1.75f, 4.7f, u, 0);
            }
        }
        return layout;
    }

    private static Rest rest(float leftX, float leftY, float rightX, float rightY, float u, float low) {
        return new Rest(leftX * u, leftY * u - low, rightX * u, rightY * u - low, 1);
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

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
import java.util.Map;
import java.util.TreeMap;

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
    /** Size of the buttons of this layout, on top of the size for the device. The places are kept as they were arranged. */
    float size = 1;
    /** Shape of the buttons and of the d-pad that have none of their own. Empty to follow the theme. */
    String shape = "", dpad = "";
    /** Size in millimetres of the screen each arrangement was made on. */
    float landscapeWidth, landscapeHeight, portraitWidth, portraitHeight;
    final List<OverlayItem> items = new ArrayList<>();

    /** Where the thumbs rest in an arrangement: from their side edge and from the bottom. And the size setting it was made with. */
    static final class Rest {
        final float leftX, leftY, rightX, rightY, size;
        /** The room between buttons it was made with. */
        float gap = 1;
        /** The size and room that were asked for, where the screen had no room for all of it. */
        float askedSize, askedGap = 1;
        /**
         * For each half, inwards and up: how far it was moved away from the thumb by hand, which it keeps, and how far
         * the edge of the screen held it off, which it makes up for as soon as its size changes.
         */
        float[] left = new float[4], right = new float[4];

        Rest(float leftX, float leftY, float rightX, float rightY, float size) {
            this.leftX = leftX;
            this.leftY = leftY;
            this.rightX = rightX;
            this.rightY = rightY;
            this.size = askedSize = size;
        }

        Rest times(float factor) {
            Rest rest = new Rest(leftX * factor, leftY * factor, rightX * factor, rightY * factor, size);
            rest.gap = gap;
            rest.askedSize = askedSize;
            rest.askedGap = askedGap;
            for (int i = 0; i < 4; i++) {
                rest.left[i] = left[i] * factor;
                rest.right[i] = right[i] * factor;
            }
            return rest;
        }

        private JSONArray toJson() throws JSONException {
            JSONArray a = new JSONArray();
            for (float v : new float[]{leftX, leftY, rightX, rightY, size, gap, askedSize, askedGap}) a.put(Math.round(v * 100) / 100.0);
            for (float v : left) a.put(Math.round(v * 100) / 100.0);
            for (float v : right) a.put(Math.round(v * 100) / 100.0);
            return a;
        }

        private static Rest fromJson(JSONArray a) throws JSONException {
            if (a == null) return null;
            Rest rest = new Rest((float) a.getDouble(0), (float) a.getDouble(1), (float) a.getDouble(2),
                    (float) a.getDouble(3), Math.max(0.3f, (float) a.getDouble(4)));
            if (a.length() < 16) return rest;
            rest.gap = Math.max(0.5f, (float) a.getDouble(5));
            rest.askedSize = (float) a.getDouble(6);
            rest.askedGap = (float) a.getDouble(7);
            for (int i = 0; i < 4; i++) {
                rest.left[i] = (float) a.getDouble(8 + i);
                rest.right[i] = (float) a.getDouble(12 + i);
            }
            return rest;
        }
    }

    /** Null in layouts of older versions, and in portrait while it only follows from landscape. */
    private Rest landscapeRest, portraitRest;
    /** A ready one that nobody has rearranged: it may still make way for a camera hole. */
    private boolean ready;
    /** Buttons that were exchanged because the player did so in the game: those of the preset, and what is pressed instead. */
    final Map<Integer, Integer> swapped = new TreeMap<>();
    /** How fingers turn the camera here, one of {@link OverlayItem#TILT}, SWIPE and MOUSE, and the game they do it in. */
    String camera = OverlayItem.TILT;
    Swipe.Game game = new Swipe.Game();

    /** The arrangement in an area: how large, and how far each half moves to the thumb. */
    private final class Fit {
        final Area area;
        final boolean upright;
        final List<Placement> placements = new ArrayList<>();
        /** Where the thumbs are in the arrangement as it was made, and with buttons of this size. */
        final Rest usual, rest;
        final float[] left, right;
        final float size, gap;
        /** Size of the buttons compared to the screen they were made on, 0 to shrink everything alike. */
        private final float times;
        /** The thumb that each item goes with. */
        private final int[] hands;

        Fit(Area area, float times, float size, float gap) {
            this.area = area;
            this.times = times;
            this.size = size;
            this.gap = gap;
            upright = area.isUpright();
            boolean own = isOwn(upright);
            Rest made = made(upright);
            float grow = size / made.size, spread = gap / made.gap;
            usual = made.times(times > 0 ? times : scale(own));
            rest = usual.times(grow * spread);
            hands = hands(upright);
            for (int i = 0; i < items.size(); i++) placements.add(scaled(items.get(i), grow, hands[i] == NONE ? 0 : spread));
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

        /** @param spread room between the buttons of a hand, 0 for something that no hand holds */
        private Placement scaled(OverlayItem item, float grow, float spread) {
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
            if (spread == 0) return new Placement(p.anchorX, p.anchorY, p.dx * s, p.dy * s, p.width * s, p.height * s);
            // All of a hand are measured from the same corner, or a change of size would tear them apart
            float down = (p.anchorY - 1) * (own == upright ? portraitHeight : landscapeHeight) + p.dy;
            return new Placement(p.anchorX, 1, p.dx * s * spread, down * s * spread, p.width * s, p.height * s);
        }

        private boolean follows(int i, boolean rightHand) {
            return hands[i] == (rightHand ? RIGHT : LEFT);
        }

        private RectF rect(Placement p) {
            float x = p.anchorX * area.width + p.dx, y = p.anchorY * area.height + p.dy;
            return new RectF(x - p.width / 2, y - p.height / 2, x + p.width / 2, y + p.height / 2);
        }

        /** Where the thumb is: as it was shown, or as it was when the buttons were arranged. */
        private float[] thumb(boolean rightHand, boolean resized) {
            float[] shown = rightHand ? area.right : area.left, off = rightHand ? usual.right : usual.left;
            float[] at = {rightHand ? usual.rightX : usual.leftX, rightHand ? usual.rightY : usual.leftY};
            if (resized) {
                at[0] += off[2];
                at[1] += off[3];
            }
            if (shown != null) {
                at[0] = shown[0] + off[0] + (resized ? off[2] : 0);
                at[1] = shown[1] + off[1] + (resized ? off[3] : 0);
            } else if (times > 0 || !upright && landscapeHeight > 0 && area.height > landscapeHeight * 1.15f) {
                // Made on a phone and shown on a tablet, where the hands are higher, or the other way round
                float[] here = thumbs(area.width, area.height), there = thumbs(landscapeWidth, landscapeHeight);
                float s = times > 0 ? times : 1;
                at[0] += here[0] - there[0] * s;
                at[1] += here[1] - there[1] * s;
            }
            return at;
        }

        /** How far one half moves inwards and up. It stays whole, on its side and below the row at the top. */
        private float[] shift(boolean rightHand) {
            float[] thumb = thumb(rightHand, Math.abs(rest.leftX - usual.leftX) > 0.005f * usual.leftX);
            // Larger or smaller, the buttons stay around the thumb and do not move to the corner
            float x = thumb[0] - (rightHand ? rest.rightX : rest.leftX), y = thumb[1] - (rightHand ? rest.rightY : rest.leftY);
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
            boolean own = isOwn(upright) == upright;
            Fit made = new Fit(new Area(own ? portraitWidth : landscapeWidth, own ? portraitHeight : landscapeHeight), 0, usual.size, usual.gap);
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
        Rest now(float askedSize, float askedGap) {
            Rest now = new Rest(rest.leftX + left[0], rest.leftY + left[1], rest.rightX + right[0], rest.rightY + right[1], size);
            now.gap = gap;
            now.askedSize = askedSize;
            now.askedGap = askedGap;
            // What is arranged from here on stays as it is seen, also where the edge kept it away from the thumb
            float[] l = thumb(false, true), r = thumb(true, true);
            now.left = new float[]{area.left == null ? 0 : now.leftX - area.left[0], area.left == null ? 0 : now.leftY - area.left[1], l[0] - now.leftX, l[1] - now.leftY};
            now.right = new float[]{area.right == null ? 0 : now.rightX - area.right[0], area.right == null ? 0 : now.rightY - area.right[1], r[0] - now.rightX, r[1] - now.rightY};
            return now;
        }
    }

    private static final int NONE = 0, LEFT = 1, RIGHT = 2;
    /** Buttons with less room between them than this part of the smaller one belong together. */
    private static final float LINK = 0.4f;

    /** Whether this orientation has places of its own, or follows from the other one. */
    private boolean isOwn(boolean upright) {
        return upright ? portraitRest != null || !items.isEmpty() && items.get(0).portrait != null : landscapeWidth > 0;
    }

    private Rest made(boolean upright) {
        return upright && isOwn(true) ? portraitRest != null ? portraitRest : olderPortraitRest() : landscapeRest != null ? landscapeRest : olderRest();
    }

    /** The thumb that each item goes with: what is held by the lower corner of its side, and what somebody put right next to that. */
    private int[] hands(boolean upright) {
        int[] hands = new int[items.size()];
        RectF[] rects = new RectF[hands.length];
        float[] sides = new float[hands.length];
        for (int i = 0; i < hands.length; i++) {
            OverlayItem item = items.get(i);
            boolean portrait = upright ? item.portrait != null : item.landscape == null;
            Placement p = portrait ? item.portrait : item.landscape;
            sides[i] = p.anchorX;
            if (item.isZone()) continue;
            float x = p.anchorX * (portrait ? portraitWidth : landscapeWidth) + p.dx, y = p.anchorY * (portrait ? portraitHeight : landscapeHeight) + p.dy;
            rects[i] = new RectF(x - p.width / 2, y - p.height / 2, x + p.width / 2, y + p.height / 2);
            // Upright, what follows from landscape is all low
            if ((p.anchorY > 0 || upright && !portrait) && p.anchorX != 0.5f) hands[i] = p.anchorX == 1 ? RIGHT : LEFT;
        }
        for (boolean more = !ready; more; ) {
            more = false;
            for (int i = 0; i < hands.length; i++) {
                if (rects[i] == null || hands[i] != NONE || sides[i] == 0.5f) continue;
                int side = sides[i] == 1 ? RIGHT : LEFT;
                for (int j = 0; j < hands.length && hands[i] == NONE; j++) {
                    if (hands[j] == side && areLinked(rects[i], rects[j])) hands[i] = side;
                }
                more |= hands[i] != NONE;
            }
        }
        return hands;
    }

    private static boolean areLinked(RectF a, RectF b) {
        float x = Math.max(0, Math.max(a.left - b.right, b.left - a.right)), y = Math.max(0, Math.max(a.top - b.bottom, b.top - a.bottom));
        return Math.hypot(x, y) <= LINK * Math.min(Math.min(a.width(), a.height()), Math.min(b.width(), b.height()));
    }

    /** Everything held by one hand. */
    List<OverlayItem> half(boolean right, Area area) {
        List<OverlayItem> found = new ArrayList<>();
        int[] hands = hands(area.isUpright());
        for (int i = 0; i < hands.length; i++) {
            if (hands[i] == (right ? RIGHT : LEFT)) found.add(items.get(i));
        }
        return found;
    }

    /** The button with those around it. */
    List<OverlayItem> cluster(OverlayItem item, Area area) {
        List<OverlayItem> found = new ArrayList<>();
        found.add(item);
        if (item.isZone()) return found;
        List<RectF> places = places(area);
        int[] hands = hands(area.isUpright());
        int hand = hands[items.indexOf(item)];
        for (int n = 0; n < found.size(); n++) {
            RectF from = places.get(items.indexOf(found.get(n)));
            for (int i = 0; i < hands.length; i++) {
                OverlayItem other = items.get(i);
                if (hands[i] == hand && !other.isZone() && !found.contains(other) && areLinked(from, places.get(i))) found.add(other);
            }
        }
        return found;
    }

    /** Limits a move, but never asks for one. */
    private static float within(float v, float min, float max) {
        return Math.max(Math.min(min, 0), Math.min(Math.max(max, 0), v));
    }

    /** On another screen the buttons get the size that suits it, as long as there is room. Those arranged by hand do not grow. */
    private Fit fit(Area area) {
        // Whether there is room must not depend on the hands, or the size would jump
        Area any = new Area(area.width, area.height);
        float times = 0;
        if (!area.isUpright() && landscapeWidth > 0 && landscapeHeight > 0) {
            float suited = unit(area.width, area.height) / (landscapeRest == null ? olderUnit() : unit(landscapeWidth, landscapeHeight));
            if (Math.min(area.width / landscapeWidth, area.height / landscapeHeight) < 0.97f || ready && suited > 1.03f) {
                if (!ready) suited = Math.min(1, suited);
                if (new Fit(any, suited, 1, 1).isTidy()) times = suited;
            }
        }
        Rest made = made(area.isUpright());
        float wanted = area.size * size, gap = area.gap;
        // There was no room for more when it was arranged, and trying again would add a little each time
        if (wanted > made.size && wanted <= made.askedSize + 0.005f) wanted = made.size;
        if (gap > made.gap && gap <= made.askedGap + 0.005f) gap = made.gap;
        float larger = Math.max(0, wanted - made.size), wider = Math.max(0, gap - made.gap);
        // As large as there is room for
        float part = 1;
        if (larger > 0.01f || wider > 0.01f) {
            while (part > 0.05f && !new Fit(any, times, wanted - larger * (1 - part), gap - wider * (1 - part)).isTidy()) part -= 0.1f;
            part = Math.max(0, part);
        }
        return new Fit(area, times, wanted - larger * (1 - part), gap - wider * (1 - part));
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
        Rest rest = fit(area).now(area.size * size, area.gap);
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

    /**
     * Moves buttons together and makes them larger or smaller around their middle, starting from a copy that has adopted the area.
     * They stay in the area as a whole.
     */
    void move(OverlayLayout from, List<OverlayItem> moving, float x, float y, float factor, Area area) {
        boolean upright = area.isUpright();
        int[] hands = from.hands(upright);
        List<RectF> places = from.places(area);
        RectF all = new RectF(), buttons = new RectF();
        boolean held = false;
        for (OverlayItem item : moving) {
            int i = items.indexOf(item);
            if (all.isEmpty()) all.set(places.get(i));
            else all.union(places.get(i));
            if (!item.isZone()) buttons.union(places.get(i));
            held |= hands[i] != NONE;
        }
        float w = all.width() * factor / 2, h = all.height() * factor / 2;
        float toX = clamp(all.centerX() + x, w, area.width - w), toY = clamp(all.centerY() + y, h, area.height - h);
        boolean across = all.centerX() > area.width / 2 != toX > area.width / 2;
        Placement edge = new Placement(0, 0, 0, 0, 0, 0);
        edge.moveTo(toX, toY, area.width, area.height);
        if (held) {
            edge.anchorX = toX > area.width / 2 ? 1 : 0;
            edge.anchorY = 1;
        }
        for (OverlayItem item : moving) {
            int i = items.indexOf(item);
            RectF r = places.get(i);
            float cx = toX + (r.centerX() - all.centerX()) * factor, cy = toY + (r.centerY() - all.centerY()) * factor;
            float halfX = r.width() * factor / 2, halfY = r.height() * factor / 2;
            r = new RectF(cx - halfX, cy - halfY, cx + halfX, cy + halfY);
            Placement old = upright ? from.items.get(i).portrait : from.items.get(i).landscape, p = new Placement(0, 0, 0, 0, r.width(), r.height());
            p.holdBy(held && !across ? old : edge, r, area.width, area.height);
            if (upright) item.portrait = p;
            else item.landscape = p;
        }
        carry(from, buttons, across ? 0 : toX - all.centerX(), across ? 0 : toY - all.centerY(), area);
    }

    /** What the thumb lay on has moved: it goes there too. */
    private void carry(OverlayLayout from, RectF moved, float x, float y, Area area) {
        Rest old = area.isUpright() ? from.portraitRest : from.landscapeRest;
        if (old == null) return;
        boolean left = moved.contains(old.leftX, area.height - old.leftY), right = moved.contains(area.width - old.rightX, area.height - old.rightY);
        Rest rest = new Rest(old.leftX + (left ? x : 0), old.leftY - (left ? y : 0), old.rightX - (right ? x : 0), old.rightY - (right ? y : 0), old.size);
        rest.gap = old.gap;
        rest.askedSize = old.askedSize;
        rest.askedGap = old.askedGap;
        rest.left = !left ? old.left : area.left == null ? new float[4] : new float[]{old.left[0] + x, old.left[1] - y, 0, 0};
        rest.right = !right ? old.right : area.right == null ? new float[4] : new float[]{old.right[0] - x, old.right[1] - y, 0, 0};
        if (area.isUpright()) portraitRest = rest;
        else landscapeRest = rest;
    }

    /** The thumbs have been shown anew: all halves go there, also those that somebody had moved away. */
    void backToThumbs(boolean upright, boolean left, boolean right) {
        Rest rest = upright ? portraitRest : landscapeRest;
        if (rest == null) return;
        if (left) rest.left = new float[4];
        if (right) rest.right = new float[4];
    }

    /** Moves one button by hand. Next to others it is held like them, so that they stay together. */
    void put(OverlayLayout from, OverlayItem item, RectF r, Area area) {
        setPlace(item, r, area.width, area.height);
        boolean upright = area.isUpright();
        int index = items.indexOf(item);
        List<RectF> places = from.places(area);
        RectF before = places.get(index);
        Rest rest = upright ? from.portraitRest : from.landscapeRest;
        Placement near = null;
        // The one under the thumb leads the others
        if (rest != null && !item.isZone() && (before.contains(rest.leftX, area.height - rest.leftY) || before.contains(area.width - rest.rightX, area.height - rest.rightY)))
            near = upright ? from.items.get(index).portrait : from.items.get(index).landscape;
        int[] hands = from.hands(upright);
        for (int pass = 0; pass < 2 && near == null && !item.isZone(); pass++) {
            for (int i = 0; i < items.size() && near == null; i++) {
                if (i != index && !items.get(i).isZone() && (pass == 1 || hands[i] != NONE) && areLinked(r, places.get(i))) {
                    near = upright ? items.get(i).portrait : items.get(i).landscape;
                }
            }
        }
        if (near != null && (near.anchorX == 0.5f || near.anchorX == 1 == r.centerX() > area.width / 2)) {
            (upright ? item.portrait : item.landscape).holdBy(near, r, area.width, area.height);
        }
        if (!item.isZone()) carry(from, before, r.centerX() - before.centerX(), r.centerY() - before.centerY(), area);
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

    /** All areas and sticks turn the camera this way from now on. A button that was given a way of its own keeps it, for the wheel of weapons. */
    void turnCamera(String camera) {
        this.camera = camera;
        for (OverlayItem item : items) if (item.type.equals(OverlayItem.STICK)) item.camera = null;
    }

    boolean turnsCamera() {
        for (OverlayItem item : items) if (item.turnsCamera()) return true;
        return false;
    }

    /** Room for the finger to swipe, rather than only a stick. */
    boolean hasCameraZone() {
        for (OverlayItem item : items) if (item.isZone() && item.turnsCamera()) return true;
        return false;
    }

    boolean isReady() {
        return ready;
    }

    /** Whatever pressed one of two buttons presses the other one, and stays where it is. */
    void swap(int a, int b) {
        Map<Integer, Integer> both = new TreeMap<>();
        both.put(a, b);
        both.put(b, a);
        press(both);
    }

    /** @param others what to press instead of the buttons pressed now */
    void press(Map<Integer, Integer> others) {
        for (OverlayItem item : items) item.press(others);
        Map<Integer, Integer> all = new TreeMap<>(others);
        for (Map.Entry<Integer, Integer> before : swapped.entrySet()) {
            Integer other = others.get(before.getValue());
            all.put(before.getKey(), other == null ? before.getValue() : other);
        }
        swapped.clear();
        for (Map.Entry<Integer, Integer> now : all.entrySet()) {
            if (!now.getKey().equals(now.getValue())) swapped.put(now.getKey(), now.getValue());
        }
    }

    /** Back to the buttons of the preset. */
    void unswap() {
        Map<Integer, Integer> back = new TreeMap<>();
        for (Map.Entry<Integer, Integer> now : swapped.entrySet()) back.put(now.getValue(), now.getKey());
        press(back);
    }

    /** What the preset presses where this button is pressed now. */
    int original(int code) {
        for (Map.Entry<Integer, Integer> now : swapped.entrySet()) if (now.getValue() == code) return now.getKey();
        return code;
    }

    /** Takes the look, size and name of another one. */
    OverlayLayout like(OverlayLayout other) {
        name = other.name;
        theme = other.theme;
        opacity = other.opacity;
        shape = other.shape;
        dpad = other.dpad;
        size = other.size;
        camera = other.camera;
        game = other.game;
        return this;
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
        if (size != 1) o.put("size", Math.round(size * 100) / 100.0);
        if (!camera.equals(OverlayItem.TILT)) o.put("camera", camera);
        if (!game.isUsual()) o.put("game", game.toJson());
        if (!swapped.isEmpty()) {
            JSONArray pairs = new JSONArray();
            for (Map.Entry<Integer, Integer> now : swapped.entrySet()) pairs.put(new JSONArray().put(now.getKey()).put(now.getValue()));
            o.put("swapped", pairs);
        }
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
        layout.size = Math.max(0.5f, Math.min(2, (float) o.optDouble("size", 1)));
        layout.camera = o.optString("camera", OverlayItem.TILT);
        layout.game = Swipe.Game.fromJson(o.optJSONArray("game"));
        JSONArray pairs = o.optJSONArray("swapped");
        for (int i = 0; pairs != null && i < pairs.length(); i++) layout.swapped.put(pairs.getJSONArray(i).getInt(0), pairs.getJSONArray(i).getInt(1));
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

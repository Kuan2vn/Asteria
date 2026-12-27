package com.limelight.overlay;

import static com.limelight.overlay.InputCodes.*;

import android.graphics.RectF;

import java.util.List;

/** Ready places for an area in which a finger moves a stick, found between the buttons a layout has. */
final class Zones {
    static final int ABOVE_RIGHT = 0, ABOVE_LEFT = 1, BETWEEN = 2, RIGHT_HALF = 3, LEFT_HALF = 4, SMALL = 5;

    private final OverlayLayout layout;
    private final Area area;
    private final List<RectF> places;
    private final float u;

    private Zones(OverlayLayout layout, Area area) {
        this.layout = layout;
        this.area = area;
        places = layout.places(area);
        u = OverlayLayout.unit(area.width, area.height) * area.size;
    }

    /** @param target what the area moves; one between the hands goes to the side of that thumb */
    static RectF place(int kind, String target, OverlayLayout layout, Area area) {
        Zones zones = new Zones(layout, area);
        // The small buttons at the top stay free
        float top = 1.3f * zones.u, bottom = area.height - 0.3f * zones.u;
        switch (kind) {
            case ABOVE_RIGHT: return zones.above(true);
            case ABOVE_LEFT: return zones.above(false);
            case BETWEEN: return zones.between(!target.equals(OverlayItem.PAD_LEFT), top);
            case RIGHT_HALF: return new RectF(area.width / 2, top, area.width, bottom);
            case LEFT_HALF: return new RectF(0, top, area.width / 2, bottom);
            default: return zones.small();
        }
    }

    private boolean isOn(int i, boolean right) {
        return !layout.items.get(i).isZone() && places.get(i).centerX() > area.width / 2 == right;
    }

    /** What the thumb rests on: the face buttons, or the stick and the d-pad on the left. */
    private boolean isUnderThumb(OverlayItem item, boolean right) {
        int code = item.singleCode();
        return right ? code >= PAD_A && code <= PAD_Y : !item.type.equals(OverlayItem.BUTTON);
    }

    /** Between what lies under the thumb and the shoulder buttons above it. */
    private RectF above(boolean right) {
        RectF group = null;
        for (int i = 0; i < places.size(); i++) {
            if (!isOn(i, right) || !isUnderThumb(layout.items.get(i), right)) continue;
            if (group == null) group = new RectF(places.get(i));
            else group.union(places.get(i));
        }
        if (group == null) group = new RectF(right ? area.width - 5 * u : 0, area.height - 5 * u, right ? area.width : 5 * u, area.height);
        // Buttons right next to it belong to it, those a finger away are the row above. A click of a stick may lie on the area.
        for (boolean more = true; more; ) {
            more = false;
            for (int i = 0; i < places.size(); i++) {
                RectF r = places.get(i);
                if (!isOn(i, right) || isClick(i) || r.top >= group.top || r.bottom < group.top - 0.7f * u) continue;
                group.top = r.top;
                more = true;
            }
        }
        float top = 0;
        for (int i = 0; i < places.size(); i++) {
            RectF r = places.get(i);
            if (isOn(i, right) && !isClick(i) && r.bottom <= group.top && r.right > group.left && r.left < group.right) top = Math.max(top, r.bottom);
        }
        top = Math.max(top, group.top - 3.4f * u);
        float wide = Math.min(6.5f * u, right ? area.width - group.left + 0.4f * u : group.right + 0.4f * u);
        // Less than a thumb has to move in would be of no use, so it goes on under the buttons
        return new RectF(right ? area.width - wide : 0, top, right ? area.width : wide, Math.max(group.top, top + 1.7f * u));
    }

    private boolean isClick(int i) {
        int code = layout.items.get(i).singleCode();
        return code == PAD_L3 || code == PAD_R3;
    }

    private RectF between(boolean right, float top) {
        float from = 0, to = area.width;
        for (int i = 0; i < places.size(); i++) {
            RectF r = places.get(i);
            // Only what lies beside the area
            if (r.centerY() < area.height * 0.4f || Math.abs(r.centerX() - area.width / 2) < area.width * 0.08f) continue;
            if (isOn(i, false)) from = Math.max(from, r.right);
            else if (isOn(i, true)) to = Math.min(to, r.left);
        }
        float wide = Math.max(2.4f * u, Math.min(6 * u, to - from));
        if (to - from < wide) from = to = (from + to) / 2;
        float left = from == to ? from - wide / 2 : right ? to - wide : from;
        return new RectF(left, Math.max(top, area.height - 7.5f * u), left + wide, area.height - 0.3f * u);
    }

    /** As close to the left edge as there is room, and then to the thumb. */
    private RectF small() {
        float half = 0.525f * u, edge = 0.85f * u;
        float thumb = area.height - (area.left != null ? area.left[1] : LayoutPresets.CENTER * u);
        RectF best = null;
        float least = Float.MAX_VALUE;
        for (float x = edge; x < area.width / 2; x += 0.25f * u) {
            for (float y = half; y <= area.height - half; y += 0.1f * u) {
                // Above the resting thumb rather than below it
                float cost = 3 * (x - edge) + (y > thumb ? 2 * (y - thumb) : thumb - y);
                RectF r = new RectF(x - half, y - half, x + half, y + half);
                if (cost >= least || !isEmpty(r)) continue;
                least = cost;
                best = r;
            }
        }
        return best != null ? best : new RectF(edge - half, area.height * 0.3f - half, edge + half, area.height * 0.3f + half);
    }

    private boolean isEmpty(RectF r) {
        for (int i = 0; i < places.size(); i++) {
            if (!layout.items.get(i).isZone() && RectF.intersects(r, places.get(i))) return false;
        }
        for (RectF hole : area.holes) {
            if (RectF.intersects(r, hole)) return false;
        }
        return true;
    }
}

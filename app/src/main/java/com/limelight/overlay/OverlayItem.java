package com.limelight.overlay;

import android.content.Context;

import com.limelight.R;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** One button, stick or d-pad of a layout. */
final class OverlayItem {
    static final String BUTTON = "button", STICK = "stick", DPAD = "dpad";
    // What a stick or d-pad controls
    static final String PAD_LEFT = "left", PAD_RIGHT = "right", PAD_DPAD = "dpad", WASD = "wasd", ARROWS = "arrows";
    /** What a finger does that pulls on a held button; PAD_LEFT and PAD_RIGHT are the sticks. */
    static final String MOUSE = "mouse";
    /** Pulling a held button presses the action of that direction. */
    static final String WAYS = "ways";
    /** How a finger turns the camera: it holds the stick tilted, or swipes as in a mobile game. With {@link #MOUSE} it moves the mouse. */
    static final String TILT = "tilt", SWIPE = "swipe";
    /** What else a finger can do with an item. The names are stored in layouts. A button knows HOLD and the four directions, a stick the first four. */
    static final String TAP = "tap", TWICE = "twice", HOLD = "hold", RIM = "rim";
    static final String[] WAY = {"up", "down", "left", "right"};

    /** Keys pressed together, or a pause when wait is above zero. */
    static final class Step {
        final List<Integer> codes = new ArrayList<>();
        int wait;
        /** How long the keys stay down, in milliseconds. */
        int hold = InputDispatcher.TAP_MS;

        Step(Integer... codes) {
            Collections.addAll(this.codes, codes);
        }

        static Step pause(int ms) {
            Step step = new Step();
            step.wait = ms;
            return step;
        }
    }

    /** Place and size in millimetres, measured from the nearest edge so it survives another screen size. */
    static final class Placement {
        // 0 left/top, 0.5 center, 1 right/bottom; the offsets point to the center of the item
        float anchorX, anchorY, dx, dy, width, height;

        Placement(float anchorX, float anchorY, float dx, float dy, float width, float height) {
            this.anchorX = anchorX;
            this.anchorY = anchorY;
            this.dx = dx;
            this.dy = dy;
            this.width = width;
            this.height = height;
        }

        Placement copy() {
            return new Placement(anchorX, anchorY, dx, dy, width, height);
        }

        /** Remembers a center given in millimetres, held by the edge it is closest to. */
        void moveTo(float x, float y, float areaWidth, float areaHeight) {
            anchorX = x < areaWidth * 0.4f ? 0 : x > areaWidth * 0.6f ? 1 : 0.5f;
            anchorY = y < areaHeight * 0.4f ? 0 : y > areaHeight * 0.6f ? 1 : 0.5f;
            dx = x - anchorX * areaWidth;
            dy = y - anchorY * areaHeight;
        }

        /** Same place, held by the edges of another placement. */
        void holdBy(Placement other, android.graphics.RectF r, float areaWidth, float areaHeight) {
            anchorX = other.anchorX;
            anchorY = other.anchorY;
            dx = r.centerX() - anchorX * areaWidth;
            dy = r.centerY() - anchorY * areaHeight;
        }

        private JSONArray toJson() throws JSONException {
            JSONArray a = new JSONArray();
            for (float v : new float[]{anchorX, anchorY, dx, dy, width, height}) {
                a.put(Math.round(v * 100) / 100.0);
            }
            return a;
        }

        private static Placement fromJson(JSONArray a) throws JSONException {
            if (a == null) return null;
            Placement p = new Placement((float) a.getDouble(0), (float) a.getDouble(1), (float) a.getDouble(2),
                    (float) a.getDouble(3), (float) a.getDouble(4), (float) a.getDouble(5));
            p.width = Math.max(3, Math.min(200, p.width));
            p.height = Math.max(3, Math.min(200, p.height));
            return p;
        }
    }

    String type = BUTTON;
    String target = "";
    final List<Step> steps = new ArrayList<>();
    /** Empty for the name of the keys. */
    String label = "";
    /** Null to follow the opacity of the layout. */
    Integer opacity;
    /** One press holds, the next one releases. */
    boolean toggle;
    /** Presses again and again while held. */
    boolean repeat;
    /** The center of a stick is where the finger lands. */
    boolean free;
    /** One of the shapes of {@link ButtonShape}, empty to follow the layout. */
    String shape = "";
    /** Held and pulled, a button also moves a stick or the mouse, or presses one of four others. Empty for no. */
    String drag = "";
    /** TILT, SWIPE or MOUSE when it turns the camera in another way than the rest of the layout, or null. */
    String camera;
    /** The four directions are pressed without the button itself, not together with it. */
    boolean alone;
    /** How quickly pulling moves a stick or the mouse, in percent. */
    int gain = 100;
    /** Actions of the other gestures. Only their steps, label, toggle and repeat count. */
    final Map<String, OverlayItem> more = new LinkedHashMap<>();
    Placement landscape, portrait;

    OverlayItem named(String label) {
        this.label = label;
        return this;
    }

    static OverlayItem button(Integer... codes) {
        OverlayItem item = new OverlayItem();
        item.steps.add(new Step(codes));
        return item;
    }

    static OverlayItem control(String type, String target) {
        OverlayItem item = new OverlayItem();
        item.type = type;
        item.target = target;
        item.clickOnTwice();
        return item;
    }

    /** An area without a picture: a finger that lands anywhere in it moves the stick. */
    static OverlayItem zone(String target) {
        OverlayItem item = control(STICK, target).on(TWICE).shape(ButtonShape.HIDDEN);
        item.free = true;
        return item;
    }

    /** As small as a button, for a corner of the screen. The finger pulls as far as it likes, and slowly turns a little. */
    static OverlayItem nub(String target) {
        OverlayItem item = control(STICK, target).on(TWICE);
        item.free = true;
        item.label = target.equals(PAD_LEFT) ? "L" : target.equals(PAD_RIGHT) ? "R" : "";
        if (!target.equals(PAD_LEFT)) item.gain = 70;
        return item;
    }

    /** Whether a finger on it moves the right stick. */
    boolean turnsCamera() {
        return (type.equals(STICK) ? target : type.equals(BUTTON) ? drag : "").equals(PAD_RIGHT);
    }

    String camera(OverlayLayout layout) {
        return !turnsCamera() ? TILT : camera != null ? camera : layout.camera;
    }

    /** Follows the layout as long as that turns it in the same way. */
    OverlayItem camera(String camera, OverlayLayout layout) {
        this.camera = !turnsCamera() || camera.equals(layout.camera) ? null : camera;
        return this;
    }

    boolean isZone() {
        return free && shape.equals(ButtonShape.HIDDEN);
    }

    /** A stick clicks with two quick taps unless something else is chosen. */
    private void clickOnTwice() {
        if (type.equals(STICK) && target.equals(PAD_LEFT)) on(TWICE, InputCodes.PAD_L3);
        if (type.equals(STICK) && target.equals(PAD_RIGHT)) on(TWICE, InputCodes.PAD_R3);
    }

    OverlayItem shape(String shape) {
        this.shape = shape;
        return this;
    }

    OverlayItem drag(String target) {
        drag = target;
        return this;
    }

    OverlayItem on(String gesture, Integer... codes) {
        return on(gesture, codes.length == 0 ? null : button(codes));
    }

    /** Null for nothing. */
    OverlayItem on(String gesture, OverlayItem action) {
        if (action == null) more.remove(gesture);
        else more.put(gesture, action);
        return this;
    }

    /** Leaves everything it does besides its own keys to another item. */
    void giveTo(OverlayItem item) {
        if (!drag.isEmpty()) {
            item.drag = drag;
            item.alone = alone;
            item.camera = camera;
        }
        item.toggle |= toggle;
        item.repeat |= repeat;
        for (Map.Entry<String, OverlayItem> action : more.entrySet()) {
            boolean same = action.getValue().singleCode() != 0 && action.getValue().singleCode() == item.singleCode();
            // Y held long would be Y again
            item.on(action.getKey(), same && action.getKey().equals(HOLD) ? button(steps.get(0).codes.toArray(new Integer[0])) : copyKeys(action.getValue()));
        }
    }

    /** For a picture of it. */
    OverlayItem copyLook() {
        OverlayItem copy = copyKeys(this);
        copy.type = type;
        copy.target = target;
        copy.shape = shape;
        copy.drag = drag;
        copy.camera = camera;
        copy.free = free;
        for (Map.Entry<String, OverlayItem> action : more.entrySet()) copy.on(action.getKey(), copyKeys(action.getValue()));
        return copy;
    }

    private static OverlayItem copyKeys(OverlayItem item) {
        try {
            JSONObject keys = new JSONObject();
            item.putKeys(keys);
            OverlayItem copy = new OverlayItem();
            copy.type = item.type;
            copy.readKeys(keys);
            return copy;
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The same place as on a gamepad: Y up, A down, X left, B right. */
    OverlayItem faceWays() {
        int[] codes = {InputCodes.PAD_Y, InputCodes.PAD_A, InputCodes.PAD_X, InputCodes.PAD_B};
        for (int i = 0; i < 4; i++) on(WAY[i], codes[i]);
        return drag(WAYS);
    }

    /** Presses other buttons, given by those it presses now, with every gesture. */
    void press(Map<Integer, Integer> others) {
        for (Step step : steps) {
            for (int i = 0; i < step.codes.size(); i++) {
                Integer other = others.get(step.codes.get(i));
                if (other != null) step.codes.set(i, other);
            }
        }
        // Spells and skills stay where the game shows them: Y above, B on the right
        if (hasFaceWays()) return;
        for (OverlayItem action : more.values()) action.press(others);
    }

    private boolean hasFaceWays() {
        if (!drag.equals(WAYS)) return false;
        Map<String, OverlayItem> faces = new OverlayItem().faceWays().more;
        for (String way : WAY) {
            if (more.get(way) != null && more.get(way).singleCode() != faces.get(way).singleCode()) return false;
        }
        return true;
    }

    OverlayItem repeat() {
        repeat = true;
        return this;
    }

    OverlayItem label(String label) {
        this.label = label;
        return this;
    }

    OverlayItem at(float anchorX, float anchorY, float dx, float dy, float width, float height) {
        landscape = new Placement(anchorX, anchorY, dx, dy, width, height);
        return this;
    }

    /** The only code of a plain button, or 0. */
    int singleCode() {
        return type.equals(BUTTON) && steps.size() == 1 && steps.get(0).codes.size() == 1 ? steps.get(0).codes.get(0) : 0;
    }

    /** Part of the virtual gamepad rather than a shortcut. */
    boolean isGamepad() {
        if (!type.equals(BUTTON)) {
            return !target.equals(WASD) && !target.equals(ARROWS);
        }
        for (Step step : steps) {
            for (int code : step.codes) {
                if (!InputCodes.isPad(code)) return false;
            }
        }
        return !steps.isEmpty();
    }

    boolean isMacro() {
        return steps.size() > 1;
    }

    String title(Context context) {
        if (!label.isEmpty() && type.equals(BUTTON)) return label;
        switch (type) {
            case STICK:
                if (isZone() && SWIPE.equals(camera)) return context.getString(R.string.ov_zone_swipe);
                return (isZone() ? context.getString(R.string.ov_zone) + ": " : "") + context.getString(target.equals(MOUSE) ? R.string.ov_tab_mouse_only : target.equals(PAD_LEFT) ? R.string.ov_left_stick :
                        target.equals(PAD_RIGHT) ? R.string.ov_right_stick :
                        target.equals(WASD) ? R.string.ov_stick_wasd : R.string.ov_stick_arrows);
            case DPAD:
                return context.getString(target.equals(PAD_DPAD) ? R.string.ov_dpad :
                        target.equals(WASD) ? R.string.ov_dpad_wasd : R.string.ov_dpad_arrows);
            default:
                return steps.size() == 1 ? InputCodes.chord(context, steps.get(0).codes) : context.getString(R.string.ov_macro);
        }
    }

    OverlayItem copy() {
        try {
            return fromJson(toJson());
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    /** What an action needs: keys, name, and whether it stays down or repeats. */
    private void putKeys(JSONObject o) throws JSONException {
        if (!steps.isEmpty()) {
            JSONArray list = new JSONArray();
            for (Step step : steps) {
                JSONObject s = step.wait > 0 ? new JSONObject().put("wait", step.wait) : new JSONObject().put("keys", new JSONArray(step.codes));
                if (step.wait == 0 && step.hold != InputDispatcher.TAP_MS) s.put("hold", step.hold);
                list.put(s);
            }
            o.put("steps", list);
        }
        if (!label.isEmpty()) o.put("label", label);
        if (toggle) o.put("toggle", true);
        if (repeat) o.put("repeat", true);
    }

    /** Only what it does, for a key that has its place anyway. */
    JSONObject actionToJson() throws JSONException {
        JSONObject o = new JSONObject();
        putKeys(o);
        return o;
    }

    static OverlayItem actionFromJson(JSONObject o) throws JSONException {
        OverlayItem item = new OverlayItem();
        item.readKeys(o);
        return item;
    }

    private void readKeys(JSONObject o) throws JSONException {
        JSONArray list = o.optJSONArray("steps");
        for (int i = 0; list != null && i < list.length(); i++) {
            JSONObject s = list.getJSONObject(i);
            Step step = new Step();
            step.wait = Math.max(0, Math.min(10000, s.optInt("wait")));
            step.hold = Math.max(20, Math.min(10000, s.optInt("hold", InputDispatcher.TAP_MS)));
            JSONArray keys = s.optJSONArray("keys");
            for (int k = 0; keys != null && k < keys.length(); k++) {
                step.codes.add(keys.getInt(k));
            }
            if (step.wait > 0 || !step.codes.isEmpty()) steps.add(step);
        }
        if (type.equals(BUTTON) && steps.isEmpty()) {
            throw new JSONException("Button without keys");
        }
        label = o.optString("label");
        toggle = o.optBoolean("toggle");
        repeat = o.optBoolean("repeat");
    }

    JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject().put("type", type);
        if (!target.isEmpty()) o.put("target", target);
        putKeys(o);
        if (opacity != null) o.put("opacity", opacity.intValue());
        if (free) o.put("free", true);
        if (!shape.isEmpty()) o.put("shape", shape);
        if (!drag.isEmpty()) o.put("drag", drag);
        if (alone) o.put("alone", true);
        if (camera != null) o.put("camera", camera);
        if (gain != 100) o.put("gain", gain);
        if (!more.isEmpty() || type.equals(STICK)) {
            JSONObject actions = new JSONObject();
            for (Map.Entry<String, OverlayItem> action : more.entrySet()) {
                JSONObject keys = new JSONObject();
                action.getValue().putKeys(keys);
                actions.put(action.getKey(), keys);
            }
            o.put("more", actions);
        }
        if (landscape != null) o.put("landscape", landscape.toJson());
        if (portrait != null) o.put("portrait", portrait.toJson());
        return o;
    }

    static OverlayItem fromJson(JSONObject o) throws JSONException {
        OverlayItem item = new OverlayItem();
        item.type = o.getString("type");
        if (!item.type.equals(BUTTON) && !item.type.equals(STICK) && !item.type.equals(DPAD)) {
            throw new JSONException("Unknown type " + item.type);
        }
        item.target = o.optString("target");
        item.readKeys(o);
        item.opacity = o.has("opacity") ? Math.max(0, Math.min(100, o.getInt("opacity"))) : null;
        item.free = o.optBoolean("free");
        item.shape = o.optString("shape");
        item.drag = o.optString("drag");
        item.alone = o.optBoolean("alone");
        item.camera = o.has("camera") ? o.getString("camera") : null;
        item.gain = Math.max(20, Math.min(400, o.optInt("gain", 100)));
        JSONObject actions = o.optJSONObject("more");
        if (actions == null) {
            // Written before 20.2.6-plus11
            item.clickOnTwice();
            if (o.optInt("push") != 0) item.on(RIM, o.optInt("push"));
        } else {
            for (Iterator<String> i = actions.keys(); i.hasNext(); ) {
                String gesture = i.next();
                OverlayItem action = new OverlayItem();
                action.readKeys(actions.getJSONObject(gesture));
                item.on(gesture, action);
            }
        }
        item.landscape = Placement.fromJson(o.optJSONArray("landscape"));
        item.portrait = Placement.fromJson(o.optJSONArray("portrait"));
        if (item.landscape == null && item.portrait == null) {
            throw new JSONException("Item without a place");
        }
        return item;
    }
}

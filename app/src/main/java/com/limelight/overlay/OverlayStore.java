package com.limelight.overlay;

import static com.limelight.overlay.InputCodes.*;

import android.content.Context;
import android.content.SharedPreferences;

import com.limelight.LimeLog;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/** Keeps the layouts, and where the keyboard and touchpad windows were left. */
final class OverlayStore {
    private static final String FILE = "screen_controls";
    private static final String LAYOUTS = "layouts", ACTIVE = "active", WINDOWS = "windows", SCREENS = "screens", PRESETS = "presets";

    /** Place, size and opacity of a floating window. */
    static final class WindowState {
        /** Center, as a share of the screen. Negative until it was moved. */
        float x = -1, y = -1;
        /** Multiples of the default size. */
        float width = 1, height = 1;
        /** Null to follow the opacity of the layout. */
        Integer opacity;
        /** One of the sizes of {@link KeyboardStyle}, for a keyboard. Below 0 for the one it comes in. */
        int size = -1;
        /** Width and height grow together. */
        boolean locked;
        /** Only the keys, without a window behind them. Null for what the arrangement comes with. */
        Boolean bare;
        /** Center of the pad for commands, as a share of the screen. Negative while it stays above the right half. */
        float toolsX = -1, toolsY = -1;
        /** The pad is tucked into an edge. */
        boolean toolsHidden;

        private JSONObject toJson() throws JSONException {
            JSONObject o = new JSONObject().put("x", x).put("y", y).put("width", width).put("height", height);
            if (opacity != null) o.put("opacity", opacity.intValue());
            if (size >= 0) o.put("size", size);
            if (locked) o.put("locked", true);
            if (bare != null) o.put("bare", bare.booleanValue());
            if (toolsX >= 0) o.put("toolsX", toolsX).put("toolsY", toolsY);
            if (toolsHidden) o.put("toolsHidden", true);
            return o;
        }

        private static WindowState fromJson(JSONObject o) {
            WindowState s = new WindowState();
            if (o == null) return s;
            s.x = (float) o.optDouble("x", -1);
            s.y = (float) o.optDouble("y", -1);
            s.width = Math.max(0.4f, Math.min(3, (float) o.optDouble("width", 1)));
            s.height = Math.max(0.4f, Math.min(3, (float) o.optDouble("height", 1)));
            s.opacity = o.has("opacity") ? Integer.valueOf(o.optInt("opacity")) : null;
            s.size = Math.max(-1, Math.min(KeyboardStyle.LOW, o.optInt("size", -1)));
            s.locked = o.optBoolean("locked");
            s.bare = o.has("bare") ? Boolean.valueOf(o.optBoolean("bare")) : null;
            s.toolsX = (float) o.optDouble("toolsX", -1);
            s.toolsY = (float) o.optDouble("toolsY", -1);
            s.toolsHidden = o.optBoolean("toolsHidden");
            return s;
        }
    }

    /** How the device is held in one orientation. */
    static final class Grip {
        float size = 1, gap = 1;
        /** Where the thumbs rest, in pixels from their side edge of the screen and from its bottom. Null until shown. */
        float[] left, right;

        private JSONObject toJson() throws JSONException {
            JSONObject o = new JSONObject().put("size", size).put("gap", gap);
            if (left != null) o.put("left", new JSONArray().put(left[0]).put(left[1]));
            if (right != null) o.put("right", new JSONArray().put(right[0]).put(right[1]));
            return o;
        }

        private static Grip fromJson(JSONObject o) throws JSONException {
            Grip grip = new Grip();
            if (o == null) return grip;
            grip.size = Math.max(0.5f, Math.min(2, (float) o.optDouble("size", 1)));
            grip.gap = Math.max(1, Math.min(2, (float) o.optDouble("gap", 1)));
            JSONArray left = o.optJSONArray("left"), right = o.optJSONArray("right");
            if (left != null) grip.left = new float[]{(float) left.getDouble(0), (float) left.getDouble(1)};
            if (right != null) grip.right = new float[]{(float) right.getDouble(0), (float) right.getDouble(1)};
            return grip;
        }
    }

    /** What is known about one screen. A foldable has two. */
    static final class Screen {
        final int width, height;
        /** Real pixels per millimetre, compared to what the device says. */
        float correction = 1;
        Grip wide = new Grip(), upright = new Grip();

        private Screen(int width, int height) {
            this.width = width;
            this.height = height;
        }
    }

    private final List<Screen> screens = new ArrayList<>();

    /** Of a screen with this many pixels, in any orientation. */
    Screen screen(int width, int height) {
        int wide = Math.max(width, height), high = Math.min(width, height);
        for (Screen screen : screens) {
            if (screen.width == wide && screen.height == high) return screen;
        }
        Screen screen = new Screen(wide, high);
        screens.add(screen);
        return screen;
    }

    private void readScreens() {
        try {
            JSONArray list = new JSONArray(prefs.getString(SCREENS, "[]"));
            for (int i = 0; i < list.length(); i++) {
                JSONObject o = list.getJSONObject(i);
                Screen screen = screen(o.getInt("width"), o.getInt("height"));
                screen.correction = Math.max(0.5f, Math.min(2, (float) o.optDouble("correction", 1)));
                screen.wide = Grip.fromJson(o.optJSONObject("wide"));
                screen.upright = Grip.fromJson(o.optJSONObject("upright"));
            }
        } catch (JSONException e) {
            LimeLog.warning("Damaged screen sizes: " + e);
        }
    }

    void saveScreens() {
        try {
            JSONArray list = new JSONArray();
            for (Screen s : screens) {
                list.put(new JSONObject().put("width", s.width).put("height", s.height).put("correction", s.correction)
                        .put("wide", s.wide.toJson()).put("upright", s.upright.toJson()));
            }
            prefs.edit().putString(SCREENS, list.toString()).apply();
        } catch (JSONException e) {
            LimeLog.warning("Could not save the screen sizes: " + e);
        }
    }

    final List<OverlayLayout> layouts = new ArrayList<>();
    private int active;

    // Touchpad and lower half
    int pointerSpeed = 100, scrollSpeed = 100;
    boolean naturalScroll = true, middleClickOnThreeFingers;
    int dockContent;
    /** F1 to F12 in a row of their own above the keyboard. */
    boolean functionRow;
    /** Ids of the {@link KeyboardStyle} when the device is held wide and upright. Empty until chosen. */
    String keyboardWide = "", keyboardUpright = "";
    /** Keys for shortcuts next to the space bar, which is longer without them. */
    boolean shortcutKeys = true;
    final List<OverlayItem> shortcuts = new ArrayList<>();
    KeyboardView.Typing typing = new KeyboardView.Typing();
    /** What the keyboard knows about the fingers, by arrangement. */
    private final Map<String, TouchLearning> learning = new HashMap<>();
    float dockHeightLandscape, dockHeightPortrait, dockKeyboardShare;
    private JSONObject windows = new JSONObject();

    private final SharedPreferences prefs;

    OverlayStore(Context context) {
        prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE);
        readScreens();
        try {
            JSONArray list = new JSONArray(prefs.getString(LAYOUTS, "[]"));
            for (int i = 0; i < list.length(); i++) {
                try {
                    layouts.add(OverlayLayout.fromJson(list.getJSONObject(i)));
                } catch (JSONException e) {
                    LimeLog.warning("Skipping a damaged layout: " + e);
                }
            }
            windows = new JSONObject(prefs.getString(WINDOWS, "{}"));
        } catch (JSONException e) {
            LimeLog.warning("Damaged screen controls: " + e);
        }
        active = Math.max(0, Math.min(layouts.size() - 1, prefs.getInt(ACTIVE, 0)));
        pointerSpeed = windows.optInt("pointerSpeed", 100);
        scrollSpeed = windows.optInt("scrollSpeed", 100);
        naturalScroll = windows.optBoolean("naturalScroll", true);
        middleClickOnThreeFingers = windows.optBoolean("middleClick", false);
        dockContent = windows.optInt("dockContent", 0);
        functionRow = windows.optBoolean("functionRow", false);
        keyboardWide = windows.optString("keyboardWide");
        keyboardUpright = windows.optString("keyboardUpright");
        shortcutKeys = windows.optBoolean("shortcutKeys", true);
        Collections.addAll(shortcuts, OverlayItem.button(VK_CTRL, (int) 'C').named("Copy"), OverlayItem.button(VK_CTRL, (int) 'V').named("Paste"),
                OverlayItem.button(VK_CTRL, (int) 'Z').named("Undo"), OverlayItem.button(VK_ALT, VK_TAB));
        JSONArray own = windows.optJSONArray("shortcuts");
        for (int i = 0; own != null && i < Math.min(own.length(), shortcuts.size()); i++) {
            try {
                shortcuts.set(i, OverlayItem.actionFromJson(own.getJSONObject(i)));
            } catch (JSONException e) {
                LimeLog.warning("Skipping a damaged shortcut: " + e);
            }
        }
        typing.room = (float) windows.optDouble("room", -1);
        typing.spacing = Math.max(0, Math.min(300, windows.optInt("spacing", 100)));
        typing.pull = windows.optBoolean("pull", true);
        typing.guard = windows.optBoolean("guard", true);
        typing.learn = windows.optBoolean("learn", true);
        typing.sound = windows.optBoolean("sound", false);
        JSONObject fingers = windows.optJSONObject("fingers");
        for (Iterator<String> i = fingers == null ? Collections.emptyIterator() : fingers.keys(); i.hasNext(); ) {
            String style = i.next();
            learning.put(style, TouchLearning.from(fingers.optString(style)));
        }
        dockHeightLandscape = (float) windows.optDouble("dockHeightLandscape", 0);
        dockHeightPortrait = (float) windows.optDouble("dockHeightPortrait", 0);
        dockKeyboardShare = (float) windows.optDouble("dockKeyboardShare", 0);
    }

    /** Presets that were taken before and never rearranged get the places they have now, once for each version of them. */
    void renewPresets(Ui ui) {
        if (prefs.getInt(PRESETS, 0) >= LayoutPresets.VERSION) return;
        for (int i = 0; i < layouts.size(); i++) {
            OverlayLayout old = layouts.get(i);
            LayoutPresets.Preset preset = LayoutPresets.named(ui, old.name);
            if (preset == null || !old.isReady()) continue;
            OverlayLayout now = OverlayLayout.create(preset.template, old.name, old.landscapeWidth, old.landscapeHeight).like(old);
            now.press(old.swapped);
            layouts.set(i, now);
        }
        save();
        prefs.edit().putInt(PRESETS, LayoutPresets.VERSION).apply();
    }

    boolean isEmpty() {
        return layouts.isEmpty();
    }

    OverlayLayout active() {
        return layouts.get(active);
    }

    int activeIndex() {
        return active;
    }

    void activate(int index) {
        active = Math.max(0, Math.min(layouts.size() - 1, index));
        prefs.edit().putInt(ACTIVE, active).apply();
    }

    /** Adds the layout, with a number behind its name when the name is taken, and switches to it. */
    void add(OverlayLayout layout) {
        String base = layout.name;
        for (int i = 2; indexOf(layout.name) >= 0; i++) {
            layout.name = base + " " + i;
        }
        layouts.add(layout);
        save();
        activate(layouts.size() - 1);
    }

    int indexOf(String name) {
        for (int i = 0; i < layouts.size(); i++) {
            if (layouts.get(i).name.equals(name)) return i;
        }
        return -1;
    }

    /** The last layout stays, there is always one to show. */
    void remove(int index) {
        if (layouts.size() < 2) return;
        layouts.remove(index);
        save();
        activate(index < active || active >= layouts.size() ? active - 1 : active);
    }

    void save() {
        try {
            JSONArray list = new JSONArray();
            for (OverlayLayout layout : layouts) {
                list.put(layout.toJson());
            }
            prefs.edit().putString(LAYOUTS, list.toString()).apply();
        } catch (JSONException e) {
            LimeLog.warning("Could not save the layouts: " + e);
        }
    }

    TouchLearning learning(KeyboardStyle style) {
        TouchLearning known = learning.get(style.id);
        if (known == null) learning.put(style.id, known = new TouchLearning());
        return known;
    }

    void forgetFingers() {
        learning.clear();
        saveWindows();
    }

    WindowState window(String key) {
        return WindowState.fromJson(windows.optJSONObject(key));
    }

    void saveWindow(String key, WindowState state) {
        try {
            windows.put(key, state.toJson());
        } catch (JSONException e) {
            LimeLog.warning("Could not save the window: " + e);
        }
        saveWindows();
    }

    void saveWindows() {
        try {
            JSONArray own = new JSONArray();
            for (OverlayItem item : shortcuts) own.put(item.actionToJson());
            windows.put("keyboardWide", keyboardWide).put("keyboardUpright", keyboardUpright).put("shortcutKeys", shortcutKeys).put("shortcuts", own);
            JSONObject fingers = new JSONObject();
            for (Map.Entry<String, TouchLearning> one : learning.entrySet()) {
                fingers.put(one.getKey(), one.getValue().toString());
                one.getValue().changed = false;
            }
            windows.put("room", typing.room).put("spacing", typing.spacing).put("pull", typing.pull).put("guard", typing.guard)
                    .put("learn", typing.learn).put("sound", typing.sound).put("fingers", fingers);
            windows.put("pointerSpeed", pointerSpeed).put("scrollSpeed", scrollSpeed).put("naturalScroll", naturalScroll)
                    .put("middleClick", middleClickOnThreeFingers).put("dockContent", dockContent).put("functionRow", functionRow)
                    .put("dockHeightLandscape", dockHeightLandscape).put("dockHeightPortrait", dockHeightPortrait)
                    .put("dockKeyboardShare", dockKeyboardShare);
            prefs.edit().putString(WINDOWS, windows.toString()).apply();
        } catch (JSONException e) {
            LimeLog.warning("Could not save the windows: " + e);
        }
    }
}

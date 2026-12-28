package com.limelight.overlay;

import android.app.Activity;
import android.content.Context;
import android.graphics.Rect;
import android.graphics.RectF;
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.limelight.R;

import java.util.ArrayList;
import java.util.List;

/** All controls on top of the stream: gamepad, shortcuts, floating keyboard and touchpad, lower half and editor. */
public final class OverlayManager implements FloatingPanel.Owner, DockView.Owner, ItemView.Neighbours {
    public static final int GAMEPAD = 1, SHORTCUTS = 2, KEYBOARD = 4, TOUCHPAD = 8, DOCK = 16;

    public interface Host extends InputSink {
        /** Keeps the picture out of the lowest part of the screen. */
        void setBottomInset(int pixels);

        /** Whether the stream can take the shape of what the lower half leaves free. */
        boolean canFitStream();

        void fitStream();

        void onControlsChanged();
    }

    // Views are stacked by elevation, so new buttons never end up above a window
    private static final int ITEM_LEVEL = 1, PANEL_LEVEL = 3, TAB_LEVEL = 5, BUBBLE_LEVEL = 7, SHEET_LEVEL = 9;

    final Activity activity;
    final FrameLayout root;
    /** Made anew for each panel, so a look chosen meanwhile shows. */
    Ui ui;
    final Mm mm;
    final OverlayStore store;
    final InputDispatcher dispatcher;
    private final Host host;

    private int shown;
    private boolean suspended, shortcutsUsed;
    private boolean vibrate = true, sticky = true;
    private final List<ItemView> items = new ArrayList<>();
    private FloatingPanel keyboardPanel, touchpadPanel;
    private EdgeTab keyboardTab, touchpadTab;
    private DockView dock;
    private int inset;
    private final TextView bubble;
    private final List<View> layers = new ArrayList<>();
    private LayoutEditor editor;
    private int closedForEditor;

    private OverlayStore.Screen screen;
    private final DisplayManager displays;
    private int rotation = -1;
    /** Turned upside down the area is as large as before, but the camera hole is on the other side. */
    private final DisplayManager.DisplayListener turned = new DisplayManager.DisplayListener() {
        @Override
        public void onDisplayAdded(int id) {
        }

        @Override
        public void onDisplayRemoved(int id) {
        }

        @Override
        public void onDisplayChanged(int id) {
            int now = activity.getWindowManager().getDefaultDisplay().getRotation();
            if (now == rotation) return;
            rotation = now;
            root.post(OverlayManager.this::arrange);
        }
    };

    private final View.OnLayoutChangeListener resized = (v, l, t, r, b, ol, ot, or, ob) -> {
        if (r - l != or - ol || b - t != ob - ot) v.post(this::arrange);
    };

    public OverlayManager(Activity activity, FrameLayout root, Host host) {
        this.activity = activity;
        this.root = root;
        this.host = host;
        ui = new Ui(activity);
        mm = new Mm(activity.getResources().getDisplayMetrics());
        store = new OverlayStore(activity);
        readScreen();
        dispatcher = new InputDispatcher(host);
        if (store.isEmpty()) {
            LayoutImport.firstLayouts(activity, store, screen.width, screen.height, mm);
        }
        store.renewPresets(ui);
        bubble = ui.text("", 18, 0xFFFFFFFF);
        bubble.setGravity(Gravity.CENTER);
        bubble.setBackground(Ui.round(0xF0353B47, mm.w(1.4f)));
        bubble.setVisibility(View.GONE);
        bubble.setElevation(BUBBLE_LEVEL);
        root.addView(bubble, new FrameLayout.LayoutParams(0, 0));
        root.addOnLayoutChangeListener(resized);
        displays = (DisplayManager) activity.getSystemService(Context.DISPLAY_SERVICE);
        displays.registerDisplayListener(turned, null);
    }

    /** The screen the app is on now. Unfolding a device changes it. */
    private void readScreen() {
        android.util.DisplayMetrics real = realScreen(activity);
        screen = store.screen(real.widthPixels, real.heightPixels);
        mm.read(activity.getResources().getDisplayMetrics(), screen.correction);
    }

    /** The whole screen, also when the app runs in a small window. */
    private static android.util.DisplayMetrics realScreen(Context context) {
        android.util.DisplayMetrics metrics = new android.util.DisplayMetrics();
        ((android.view.WindowManager) context.getSystemService(Context.WINDOW_SERVICE)).getDefaultDisplay().getRealMetrics(metrics);
        return metrics;
    }

    public void setFeel(boolean vibrate, boolean stickyModifiers) {
        this.vibrate = vibrate;
        this.sticky = stickyModifiers;
    }

    // ---- What is shown ----

    /** Set of GAMEPAD, SHORTCUTS, KEYBOARD, TOUCHPAD and DOCK. */
    public int shown() {
        return shown;
    }

    public boolean isShown(int part) {
        return (shown & part) != 0;
    }

    public void toggle(int part) {
        show(part, !isShown(part));
    }

    public void show(int parts) {
        for (int part = 1; part <= DOCK; part <<= 1) {
            if ((parts & part) != 0) show(part, true);
        }
    }

    public void show(int part, boolean on) {
        if (isShown(part) == on) {
            if (on && !suspended) untuck(part);
            return;
        }
        // The lower half holds the same keyboard and touchpad
        if (on && part == DOCK) {
            show(KEYBOARD, false);
            show(TOUCHPAD, false);
        } else if (on && (part == KEYBOARD || part == TOUCHPAD)) {
            show(DOCK, false);
        }
        shown = on ? shown | part : shown & ~part;
        if (on && part == SHORTCUTS) shortcutsUsed = true;
        if (!suspended) apply(part);
        host.onControlsChanged();
    }

    private void apply(int part) {
        boolean on = isShown(part);
        switch (part) {
            case GAMEPAD:
            case SHORTCUTS:
                rebuildItems();
                break;
            case KEYBOARD:
                if (on) openKeyboard();
                else keyboardPanel = closePanel(keyboardPanel);
                break;
            case TOUCHPAD:
                if (on) openTouchpad();
                else touchpadPanel = closePanel(touchpadPanel);
                break;
            case DOCK:
                if (on) openDock();
                else closeDock();
                break;
        }
    }

    public String layoutName() {
        return store.active().name;
    }

    public void nextLayout() {
        useLayout((store.activeIndex() + 1) % store.layouts.size());
    }

    void useLayout(int index) {
        store.activate(index);
        rebuildItems();
        applyLook();
    }

    /** Only the picture is left in picture-in-picture mode. */
    public void suspend(boolean suspend) {
        if (suspended == suspend) return;
        if (suspend) closeLayers();
        suspended = suspend;
        int parts = shown;
        if (suspend) {
            dispatcher.releaseAll();
            shown = 0;
        }
        for (int part = 1; part <= DOCK; part <<= 1) {
            if ((parts & part) != 0) apply(part);
        }
        shown = parts;
    }

    /** Nothing stays pressed on the PC when the stream ends or loses the screen. */
    public void releaseAll() {
        for (ItemView view : items) view.release();
        dispatcher.releaseAll();
    }

    public void destroy() {
        releaseAll();
        root.removeOnLayoutChangeListener(resized);
        displays.unregisterDisplayListener(turned);
    }

    /** Back closes what is on top first. */
    public boolean onBackPressed() {
        if (layers.isEmpty()) return false;
        if (layers.get(layers.size() - 1) == editor && editor.stopDrawing()) return true;
        closeLayer(layers.get(layers.size() - 1));
        return true;
    }

    // ---- Buttons ----

    float areaWidthMm() {
        return root.getWidth() / mm.x;
    }

    float areaHeightMm() {
        return (root.getHeight() - inset) / mm.y;
    }

    OverlayStore.Screen screen() {
        return screen;
    }

    OverlayStore.Grip grip() {
        return root.getHeight() > root.getWidth() ? screen.upright : screen.wide;
    }

    /** Pixels between the area and the left, right and lower edge of the screen, where the hands are. */
    int[] margins() {
        android.util.DisplayMetrics real = realScreen(activity);
        int[] at = new int[2];
        root.getLocationOnScreen(at);
        return new int[]{at[0], real.widthPixels - at[0] - root.getWidth(), real.heightPixels - at[1] - root.getHeight()};
    }

    /** The room there is now. */
    Area area() {
        Area area = new Area(areaWidthMm(), areaHeightMm());
        hold(area, grip(), margins());
        if (Build.VERSION.SDK_INT >= 28 && root.getRootWindowInsets() != null && root.getRootWindowInsets().getDisplayCutout() != null) {
            int[] at = new int[2];
            root.getLocationInWindow(at);
            for (Rect hole : root.getRootWindowInsets().getDisplayCutout().getBoundingRects()) {
                area.holes.add(new RectF((hole.left - at[0]) / mm.x, (hole.top - at[1]) / mm.y, (hole.right - at[0]) / mm.x, (hole.bottom - at[1]) / mm.y));
            }
        }
        return area;
    }

    /** The room there would be in the given orientation. */
    Area area(boolean upright) {
        if (root.getHeight() > root.getWidth() == upright) return area();
        Area area = new Area(areaHeightMm(), areaWidthMm());
        hold(area, upright ? screen.upright : screen.wide, new int[3]);
        return area;
    }

    boolean isWholeScreen() {
        return Math.max(root.getWidth(), root.getHeight()) >= screen.width * 0.85f && Math.min(root.getWidth(), root.getHeight()) >= screen.height * 0.85f;
    }

    /** Nobody holds a small window by its edges, and above the keyboard the thumbs are elsewhere. */
    private void hold(Area area, OverlayStore.Grip grip, int[] margins) {
        if (!isWholeScreen()) return;
        area.size = grip.size;
        area.gap = grip.gap;
        if (inset > 0) return;
        if (grip.left != null) area.left = new float[]{(grip.left[0] - margins[0]) / mm.x, (grip.left[1] - margins[2]) / mm.y};
        if (grip.right != null) area.right = new float[]{(grip.right[0] - margins[1]) / mm.x, (grip.right[1] - margins[2]) / mm.y};
    }

    boolean isTablet() {
        return activity.getResources().getConfiguration().smallestScreenWidthDp >= 600;
    }

    void rebuildItems() {
        for (ItemView view : items) {
            view.release();
            root.removeView(view);
        }
        items.clear();
        if (suspended) return;
        OverlayLayout layout = store.active();
        for (OverlayItem item : layout.stacked()) {
            if (editor == null && !isVisible(item)) continue;
            ItemView view = new ItemView(ui.context, item, dispatcher, this, mm);
            view.vibrate = vibrate;
            view.editing = editor != null;
            view.setElevation(ITEM_LEVEL);
            // Elevation is for the order only
            view.setOutlineProvider(null);
            items.add(view);
            root.addView(view, new FrameLayout.LayoutParams(0, 0));
        }
        applyItemLook();
        placeItems();
    }

    private boolean isVisible(OverlayItem item) {
        if (item.isGamepad()) return isShown(GAMEPAD);
        // The button that hides the shortcuts has to stay, or nothing could bring them back
        return isShown(SHORTCUTS) || shortcutsUsed && item.singleCode() == InputCodes.APP_SHORTCUTS;
    }

    void placeItems() {
        if (root.getWidth() == 0) return;
        OverlayLayout layout = store.active();
        List<RectF> places = layout.places(area());
        for (ItemView view : items) {
            RectF place = places.get(layout.items.indexOf(view.item));
            FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) view.getLayoutParams();
            int width = mm.w(place.width()), height = mm.h(place.height());
            if (params.width != width || params.height != height) {
                params.width = width;
                params.height = height;
                view.setLayoutParams(params);
            }
            view.right = place.centerX() > areaWidthMm() / 2;
            view.setX(place.left * mm.x);
            view.setY(place.top * mm.y);
        }
        hideCovered();
    }

    /** Buttons under a window could not be pressed and would only shine through its keys. */
    private void hideCovered() {
        for (ItemView view : items) {
            ViewGroup.LayoutParams size = view.getLayoutParams();
            RectF place = new RectF(view.getX(), view.getY(), view.getX() + size.width, view.getY() + size.height);
            boolean covered = false;
            for (FloatingPanel panel : new FloatingPanel[]{keyboardPanel, touchpadPanel}) {
                if (editor != null || panel == null || panel.getVisibility() != View.VISIBLE) continue;
                RectF both = new RectF();
                covered |= both.setIntersect(place, panel.bounds()) &&
                        both.width() * both.height() > 0.3f * place.width() * place.height();
            }
            if (covered == (view.getVisibility() == View.VISIBLE)) {
                if (covered) view.release();
                view.setVisibility(covered ? View.INVISIBLE : View.VISIBLE);
            }
        }
    }

    @Override
    public void onMoved() {
        hideCovered();
    }

    void applyItemLook() {
        OverlayLayout layout = store.active();
        OverlayTheme theme = OverlayTheme.find(layout.theme);
        for (ItemView view : items) {
            view.setLook(theme, layout);
        }
        dispatcher.swipe.game = layout.game;
    }

    void applyLook() {
        applyItemLook();
        OverlayLayout layout = store.active();
        OverlayTheme theme = OverlayTheme.find(layout.theme);
        for (FloatingPanel panel : new FloatingPanel[]{keyboardPanel, touchpadPanel}) {
            if (panel == null) continue;
            int opacity = panel.state.opacity != null ? panel.state.opacity : layout.opacity;
            panel.setLook(theme, opacity);
            if (panel.content instanceof KeyboardView) ((KeyboardView) panel.content).setLook(theme, opacity);
            else ((TouchpadView) panel.content).setLook(theme, opacity);
        }
        if (dock != null) dock.setLook(theme);
    }

    List<ItemView> itemViews() {
        return items;
    }

    @Override
    public ItemView padButtonAt(float rawX, float rawY) {
        int[] origin = new int[2];
        root.getLocationOnScreen(origin);
        float x = rawX - origin[0], y = rawY - origin[1];
        for (int i = items.size() - 1; i >= 0; i--) {
            ItemView view = items.get(i);
            if (InputCodes.isPad(view.item.singleCode()) && view.covers(x - view.getX(), y - view.getY())) {
                return view;
            }
        }
        return null;
    }

    // ---- What is under a finger, in pixels of the window ----

    private final int[] origin = new int[2];

    /** Whether a finger here is for the controls and not for the picture. */
    public boolean isControlAt(float x, float y) {
        if (!layers.isEmpty()) return true;
        root.getLocationInWindow(origin);
        x -= origin[0];
        y -= origin[1];
        for (FloatingPanel panel : new FloatingPanel[]{keyboardPanel, touchpadPanel}) {
            if (panel != null && panel.getVisibility() == View.VISIBLE && panel.bounds().contains(x, y)) return true;
        }
        return isUnder(dock, x, y) || isUnder(keyboardTab, x, y) || isUnder(touchpadTab, x, y) || isButtonAt(x, y);
    }

    /** A button or a key, which has to stay usable next to the touchpad. */
    public boolean isKeyAt(float x, float y) {
        if (!layers.isEmpty()) return true;
        root.getLocationInWindow(origin);
        x -= origin[0];
        y -= origin[1];
        if (keyboardPanel != null && keyboardPanel.getVisibility() == View.VISIBLE && keyboardPanel.bounds().contains(x, y)) return true;
        return dock != null && isUnder(dock, x, y) && isUnder(dock.keyboard, x, y - dock.getY()) || isButtonAt(x, y);
    }

    /** The part of the touchpad where fingers move and scroll, or null when there is none here. */
    public RectF touchpadAt(float x, float y) {
        TouchpadView pad = dock != null ? dock.touchpad : touchpadPanel != null && touchpadPanel.getVisibility() == View.VISIBLE ?
                (TouchpadView) touchpadPanel.content : null;
        if (pad == null || pad.getVisibility() != View.VISIBLE || !layers.isEmpty()) return null;
        pad.getLocationInWindow(origin);
        if (!new RectF(origin[0], origin[1], origin[0] + pad.getWidth(), origin[1] + pad.getHeight()).contains(x, y)) return null;
        return new RectF(origin[0], origin[1], origin[0] + pad.getWidth(), origin[1] + pad.getHeight() - pad.buttonHeight());
    }

    public float pixelsX(float mms) {
        return mms * mm.x;
    }

    public float pixelsY(float mms) {
        return mms * mm.y;
    }

    private boolean isButtonAt(float x, float y) {
        for (ItemView view : items) {
            if (isUnder(view, x, y) && view.covers(x - view.getX(), y - view.getY())) return true;
        }
        return false;
    }

    private static boolean isUnder(View view, float x, float y) {
        return view != null && view.getVisibility() == View.VISIBLE && x >= view.getX() && x < view.getX() + view.getWidth() &&
                y >= view.getY() && y < view.getY() + view.getHeight();
    }

    // ---- Keyboard and touchpad ----

    private KeyboardView newKeyboard() {
        KeyboardView view = new KeyboardView(ui.context, mm, false, new KeyboardView.Listener() {
            @Override
            public void onKey(int code, boolean down) {
                if (down) dispatcher.press(code);
                else dispatcher.release(code);
            }

            @Override
            public void onPreview(String label, RectF key) {
                showBubble(label, key);
            }
        });
        view.setFunctions(store.functionRow);
        view.sticky = sticky;
        view.vibrate = vibrate;
        return view;
    }

    private KeyboardView visibleKeyboard() {
        return dock != null ? dock.keyboard : keyboardPanel != null ? (KeyboardView) keyboardPanel.content : null;
    }

    /** Shows the key above the finger that hides it. */
    private void showBubble(String label, RectF key) {
        KeyboardView keyboard = visibleKeyboard();
        if (label == null || label.isEmpty() || keyboard == null) {
            bubble.setVisibility(View.GONE);
            return;
        }
        int[] at = new int[2], origin = new int[2];
        keyboard.getLocationOnScreen(at);
        root.getLocationOnScreen(origin);
        int height = mm.h(9), width = Math.max(mm.w(9), Math.round(key.width()));
        bubble.setTextSize(TypedValue.COMPLEX_UNIT_PX, height * (label.length() > 2 ? 0.38f : 0.55f));
        bubble.setText(label);
        FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) bubble.getLayoutParams();
        params.width = width;
        params.height = height;
        bubble.setLayoutParams(params);
        bubble.setX(Math.max(0, Math.min(root.getWidth() - width, at[0] - origin[0] + key.centerX() - width / 2f)));
        bubble.setY(Math.max(0, at[1] - origin[1] + key.top - height - mm.h(1.5f)));
        bubble.setVisibility(View.VISIBLE);
    }

    /** Size of one key in millimetres: a fingertip, without hiding more of the picture than needed. */
    static float[] keySize(float width, float height, float rows) {
        float most = width * 0.98f / KeyboardView.COLUMNS;
        float w = Math.min(most, Math.max(4.3f, Math.min(10, (height > width ? 0.98f : 0.7f) * width / KeyboardView.COLUMNS)));
        float h = Math.max(5.4f, Math.min(9, Math.max(38 / w, height * 0.047f)));
        return new float[]{w, Math.min(h, height * 0.5f / rows)};
    }

    static float[] touchpadSize(float width, float height) {
        // Three fingers next to each other need about 50
        float w = Math.min(width * 0.9f, Math.max(45, Math.min(100, Math.max(width, height) * 0.38f)));
        return new float[]{w, Math.min(height * 0.58f, w * 0.68f)};
    }

    private String windowKey(String base) {
        return root.getHeight() > root.getWidth() ? base + "_portrait" : base;
    }

    private void openKeyboard() {
        keyboardPanel = new FloatingPanel(ui, mm, "keyboard", ui.string(R.string.ov_keyboard), R.drawable.ic_ov_keyboard,
                newKeyboard(), isTablet(), this);
        attach(keyboardPanel);
        // Makes room unless it was put somewhere by hand
        placePanel(touchpadPanel);
    }

    private void openTouchpad() {
        touchpadPanel = new FloatingPanel(ui, mm, "touchpad", ui.string(R.string.ov_touchpad), R.drawable.ic_ov_touchpad,
                new TouchpadView(ui.context, dispatcher, host, store, mm), isTablet(), this);
        attach(touchpadPanel);
    }

    private void attach(FloatingPanel panel) {
        panel.setElevation(PANEL_LEVEL);
        panel.setOutlineProvider(null);
        root.addView(panel, new FrameLayout.LayoutParams(0, 0));
        placePanel(panel);
        applyLook();
    }

    private void placePanel(FloatingPanel panel) {
        if (panel == null || root.getWidth() == 0) return;
        panel.state = store.window(windowKey(panel.key));
        float width = root.getWidth() / mm.x, height = root.getHeight() / mm.y;
        boolean keyboard = panel == keyboardPanel;
        float rows = KeyboardView.rows(store.functionRow);
        float[] size = keyboard ? keySize(width, height, rows) : touchpadSize(width, height);
        if (keyboard) {
            size[0] *= KeyboardView.COLUMNS;
            size[1] *= rows;
        }
        panel.setBase(size[0] * mm.x, size[1] * mm.y);
        if (panel.state.x < 0) {
            panel.state.x = keyboard ? 0.5f : 1;
            panel.state.y = 1;
            if (!keyboard && keyboardPanel != null && keyboardPanel.getVisibility() == View.VISIBLE) {
                // Above the keyboard as far as there is room
                panel.arrange();
                panel.state.y = Math.max(0, keyboardPanel.bounds().top - mm.h(1) - panel.bounds().height() / 2) / root.getHeight();
            }
        }
        panel.arrange();
    }

    private FloatingPanel closePanel(FloatingPanel panel) {
        if (panel != null) {
            removeTab(panel);
            root.removeView(panel);
            panel.setVisibility(View.GONE);
            bubble.setVisibility(View.GONE);
            hideCovered();
        }
        return null;
    }

    @Override
    public void onArranged(FloatingPanel panel) {
        store.saveWindow(windowKey(panel.key), panel.state);
    }

    @Override
    public void onClose(FloatingPanel panel) {
        show(panel == keyboardPanel ? KEYBOARD : TOUCHPAD, false);
    }

    @Override
    public void onTuck(FloatingPanel panel) {
        if (panel.getVisibility() != View.VISIBLE) return;
        if (panel.content instanceof KeyboardView) ((KeyboardView) panel.content).release();
        else ((TouchpadView) panel.content).release();
        boolean keyboard = panel == keyboardPanel;
        EdgeTab tab = new EdgeTab(ui.context, mm, panel.icon, ui.string(keyboard ? R.string.ov_keyboard : R.string.ov_touchpad),
                isTablet(), () -> untuck(keyboard ? KEYBOARD : TOUCHPAD));
        tab.right = panel.getX() + panel.getWidth() / 2f >= root.getWidth() / 2f;
        tab.setElevation(TAB_LEVEL);
        tab.setOutlineProvider(null);
        root.addView(tab, new FrameLayout.LayoutParams(tab.size, tab.size));
        float middle = panel.getY() + panel.getHeight() / 2f;
        EdgeTab other = keyboard ? touchpadTab : keyboardTab;
        if (other != null && other.right == tab.right && Math.abs(other.getY() + tab.size / 2f - middle) < tab.size * 1.1f) {
            middle = other.getY() + tab.size * (middle > root.getHeight() / 2f ? -0.6f : 1.6f);
        }
        tab.place(middle);
        if (keyboard) keyboardTab = tab;
        else touchpadTab = tab;
        panel.setVisibility(View.INVISIBLE);
        hideCovered();
    }

    private void untuck(int part) {
        FloatingPanel panel = part == KEYBOARD ? keyboardPanel : part == TOUCHPAD ? touchpadPanel : null;
        if (panel != null) {
            removeTab(panel);
            panel.setVisibility(View.VISIBLE);
            hideCovered();
        }
    }

    private void removeTab(FloatingPanel panel) {
        if (panel == keyboardPanel) {
            if (keyboardTab != null) root.removeView(keyboardTab);
            keyboardTab = null;
        } else {
            if (touchpadTab != null) root.removeView(touchpadTab);
            touchpadTab = null;
        }
    }

    // ---- Lower half ----

    private void openDock() {
        dock = new DockView(ui, mm, store, newKeyboard(), new TouchpadView(ui.context, dispatcher, host, store, mm), isTablet(), this);
        dock.setElevation(PANEL_LEVEL);
        dock.setOutlineProvider(null);
        root.addView(dock, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, Gravity.BOTTOM));
        applyLook();
        placeDock();
    }

    private void placeDock() {
        if (dock == null || root.getWidth() == 0) return;
        ViewGroup.LayoutParams params = dock.getLayoutParams();
        params.height = dock.heightFor(root);
        dock.setLayoutParams(params);
        setInset(params.height);
    }

    private void closeDock() {
        if (dock != null) root.removeView(dock);
        dock = null;
        bubble.setVisibility(View.GONE);
        setInset(0);
    }

    private void setInset(int pixels) {
        if (inset == pixels) return;
        inset = pixels;
        host.setBottomInset(pixels);
        placeItems();
    }

    @Override
    public void onDockHeight(boolean done) {
        placeDock();
        if (done) store.saveWindows();
    }

    @Override
    public void onDockClose() {
        show(DOCK, false);
    }

    void arrange() {
        if (suspended) return;
        readScreen();
        placeDock();
        placeItems();
        placePanel(keyboardPanel);
        placePanel(touchpadPanel);
        for (EdgeTab tab : new EdgeTab[]{keyboardTab, touchpadTab}) {
            if (tab != null) tab.place(tab.getY() + tab.size / 2f);
        }
        if (editor != null) editor.areaChanged();
    }

    // ---- Panels with settings ----

    void openLayer(View layer) {
        layer.setElevation(SHEET_LEVEL + layers.size());
        layer.setOutlineProvider(null);
        layers.add(layer);
        root.addView(layer, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    void closeLayer(View layer) {
        if (!layers.remove(layer)) return;
        root.removeView(layer);
        if (layer == editor) {
            editor.save();
            editor = null;
            rebuildItems();
            applyLook();
            show(closedForEditor);
            closedForEditor = 0;
            host.onControlsChanged();
        }
    }

    private void closeLayers() {
        while (!layers.isEmpty()) closeLayer(layers.get(layers.size() - 1));
    }

    void openFit() {
        openLayer(new FitPage(this));
    }

    Sheet openSheet(String title, int gravity) {
        Sheet[] sheet = new Sheet[1];
        ui = new Ui(activity);
        sheet[0] = new Sheet(ui, title, gravity, () -> closeLayer(sheet[0]));
        openLayer(sheet[0]);
        return sheet[0];
    }

    /** Shows what the layout in use is made for, or a layout picked while everything is hidden would show nothing. */
    void showLayout() {
        for (OverlayItem item : store.active().items) {
            show(item.isGamepad() ? GAMEPAD : SHORTCUTS, true);
        }
    }

    /** Buttons can be moved, changed and added until it is closed. */
    public void openEditor() {
        if (editor != null || suspended) return;
        releaseAll();
        // The buttons are arranged on the whole screen
        closedForEditor = shown & (KEYBOARD | TOUCHPAD | DOCK);
        for (int part = KEYBOARD; part <= DOCK; part <<= 1) show(part, false);
        ui = new Ui(activity);
        editor = new LayoutEditor(this);
        rebuildItems();
        openLayer(editor);
        host.onControlsChanged();
    }

    /** Dragging in the editor takes the buttons around along. */
    boolean together;

    boolean isEditing() {
        return editor != null;
    }

    public void openLayouts() {
        LayoutSheets.layouts(this, this::showLayout);
    }

    public void openSizes() {
        LayoutSheets.sizes(this, null);
    }

    /** For games where the player has changed the buttons. */
    public void openSwaps() {
        LayoutGuide.ofActive(this, null);
    }

    /** Whether a finger can turn the camera in the layout in use. */
    public boolean turnsCamera() {
        return store.active().turnsCamera();
    }

    public void openCamera() {
        LayoutSheets.camera(this, null);
    }

    public void openLook() {
        LayoutSheets.look(this, null);
    }

    /** Shown the way people ask for it, from solid to barely there, although the layouts store how solid it is. */
    View clearness(int title, int opacity, Ui.OnInt change, Runnable done) {
        return ui.slider(ui.string(title), 0, 95, 5, 100 - opacity, v -> v + "%", v -> change.set(100 - v), done);
    }

    private void addSharedOpacity(LinearLayout into) {
        into.addView(clearness(R.string.ov_opacity_all, store.active().opacity, v -> {
            store.active().opacity = v;
            applyLook();
        }, store::save));
    }

    private void addTouchpadSettings(LinearLayout into, Runnable changed) {
        into.addView(ui.heading(ui.string(R.string.ov_touchpad)));
        into.addView(ui.slider(ui.string(R.string.ov_pointer_speed), 30, 300, 10, store.pointerSpeed, v -> v + "%", v -> {
            store.pointerSpeed = v;
            changed.run();
        }, store::saveWindows));
        into.addView(ui.slider(ui.string(R.string.ov_scroll_speed), 30, 300, 10, store.scrollSpeed, v -> v + "%", v -> {
            store.scrollSpeed = v;
            changed.run();
        }, store::saveWindows));
        into.addView(ui.toggle(ui.string(R.string.ov_natural_scroll), ui.string(R.string.ov_natural_scroll_hint), store.naturalScroll, on -> {
            store.naturalScroll = on;
            changed.run();
            store.saveWindows();
        }));
        into.addView(ui.toggle(ui.string(R.string.ov_middle_click), ui.string(R.string.ov_middle_click_hint), store.middleClickOnThreeFingers, on -> {
            store.middleClickOnThreeFingers = on;
            store.saveWindows();
        }));
        into.addView(ui.note(ui.string(R.string.ov_touchpad_help)));
    }

    /** What the Back menu offers when the entry of this part is held. */
    public void addPartSettings(Ui with, LinearLayout list, int part, Runnable leave) {
        ui = with;
        FloatingPanel panel = part == KEYBOARD ? keyboardPanel : part == TOUCHPAD ? touchpadPanel : null;
        addSharedOpacity(list);
        if (part == TOUCHPAD || part == DOCK) {
            addTouchpadSettings(list, () -> {
                if (touchpadPanel != null) ((TouchpadView) touchpadPanel.content).applySettings();
                if (dock != null) dock.touchpad.applySettings();
            });
        }
        Ui.Flow more = new Ui.Flow(ui.context, ui.dp(8));
        more.addView(ui.button(R.drawable.ic_ov_palette, ui.string(R.string.qm_look), false, () -> {
            leave.run();
            openLook();
        }));
        if (panel != null || part == DOCK && dock != null) {
            more.addView(ui.button(R.drawable.ic_settings, ui.string(R.string.qm_all_options), false, () -> {
                leave.run();
                if (panel != null) onMenu(panel);
                else onDockMenu();
            }));
        }
        list.addView(more);
    }

    @Override
    public void onMenu(FloatingPanel panel) {
        boolean keyboard = panel == keyboardPanel;
        Sheet sheet = openSheet(ui.string(keyboard ? R.string.ov_keyboard : R.string.ov_touchpad), Sheet.beside(panel, root));
        LinearLayout list = sheet.content;
        String key = windowKey(panel.key);
        LinearLayout own = ui.column();
        Runnable showOwn = () -> {
            own.removeAllViews();
            if (panel.state.opacity == null) {
                addSharedOpacity(own);
            } else {
                own.addView(clearness(R.string.ov_opacity, panel.state.opacity, v -> {
                    panel.state.opacity = v;
                    applyLook();
                }, () -> store.saveWindow(key, panel.state)));
            }
        };
        showOwn.run();
        list.addView(own);
        list.addView(ui.toggle(ui.string(R.string.ov_own_opacity), ui.string(R.string.ov_own_opacity_hint), panel.state.opacity != null, on -> {
            panel.state.opacity = on ? store.active().opacity : null;
            store.saveWindow(key, panel.state);
            showOwn.run();
            applyLook();
        }));
        LinearLayout size = ui.column();
        Runnable[] showSize = new Runnable[1];
        showSize[0] = () -> {
            size.removeAllViews();
            float shape = panel.state.height / panel.state.width;
            size.addView(ui.slider(ui.string(R.string.ov_size), 50, 250, 5, Math.round(panel.state.width * 100), v -> v + "%",
                    v -> panel.resize(v / 100f, v / 100f * shape), () -> store.saveWindow(key, panel.state)));
        };
        showSize[0].run();
        list.addView(size);
        list.addView(ui.note(ui.string(R.string.ov_size_hint)));
        list.addView(ui.entry(R.drawable.ic_ov_reset, ui.string(R.string.ov_reset_window), null, Ui.TEXT, () -> {
            OverlayStore.WindowState fresh = new OverlayStore.WindowState();
            fresh.opacity = panel.state.opacity;
            store.saveWindow(key, fresh);
            placePanel(panel);
            showSize[0].run();
        }));
        list.addView(ui.entry(R.drawable.ic_ov_dock, ui.string(R.string.ov_to_dock), null, Ui.TEXT, () -> {
            closeLayer(sheet);
            show(DOCK, true);
        }));
        if (keyboard) list.addView(functionRow(() -> placePanel(panel)));
        else addTouchpadSettings(list, () -> ((TouchpadView) panel.content).applySettings());
        list.addView(ui.heading(ui.string(R.string.ov_theme)));
        list.addView(LayoutSheets.themes(this));
        if (keyboard && sticky) list.addView(ui.note(ui.string(R.string.ov_sticky_help)));
    }

    private View functionRow(Runnable place) {
        return ui.toggle(ui.string(R.string.ov_function_row), ui.string(R.string.ov_function_row_hint), store.functionRow, on -> {
            store.functionRow = on;
            store.saveWindows();
            visibleKeyboard().setFunctions(on);
            place.run();
        });
    }

    @Override
    public void onDockMenu() {
        Sheet sheet = openSheet(ui.string(R.string.ov_dock), Gravity.CENTER_HORIZONTAL | Gravity.TOP);
        LinearLayout list = sheet.content;
        list.addView(ui.choices(new String[]{ui.string(R.string.ov_dock_both), ui.string(R.string.ov_keyboard), ui.string(R.string.ov_touchpad)},
                store.dockContent, index -> {
                    store.dockContent = index;
                    store.saveWindows();
                    dock.showContent();
                    placeDock();
                }));
        list.addView(ui.note(ui.string(R.string.ov_dock_hint)));
        list.addView(functionRow(this::placeDock));
        list.addView(ui.slider(ui.string(R.string.ov_dock_share), 45, 80, 1,
                Math.round((store.dockKeyboardShare > 0 ? store.dockKeyboardShare : 0.64f) * 100), v -> v + "%", v -> {
                    store.dockKeyboardShare = v / 100f;
                    dock.requestLayout();
                }, store::saveWindows));
        if (host.canFitStream()) {
            list.addView(ui.entry(R.drawable.ic_set_screen, ui.string(R.string.ov_fit_stream), ui.string(R.string.ov_fit_stream_hint), Ui.TEXT, () -> {
                closeLayer(sheet);
                host.fitStream();
            }));
        }
        list.addView(ui.entry(R.drawable.ic_ov_reset, ui.string(R.string.ov_reset_window), null, Ui.TEXT, () -> {
            store.dockHeightLandscape = store.dockHeightPortrait = store.dockKeyboardShare = 0;
            store.saveWindows();
            placeDock();
            dock.requestLayout();
        }));
        list.addView(ui.entry(R.drawable.ic_ov_window, ui.string(R.string.ov_to_windows), null, Ui.TEXT, () -> {
            closeLayer(sheet);
            show(KEYBOARD, true);
            show(TOUCHPAD, true);
        }));
        addTouchpadSettings(list, () -> dock.touchpad.applySettings());
        list.addView(ui.heading(ui.string(R.string.ov_theme)));
        list.addView(LayoutSheets.themes(this));
    }
}

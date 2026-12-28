package com.limelight.overlay;

import static com.limelight.overlay.InputCodes.*;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.SparseArray;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * A PC keyboard in one of the arrangements of {@link KeyboardStyle}. As on phones one key turns the page to signs,
 * F1 to F12 and a number pad, while Ctrl, Alt, Windows and Shift stay where they are. Types, or picks keys for a
 * shortcut.
 */
@SuppressLint("ViewConstructor")
final class KeyboardView extends View {
    /** The key that turns the page. */
    private static final int PAGE = 0;
    private static final List<String> NAMES = Arrays.asList("Esc", "Tab", "Caps", "Shift", "Ctrl", "Win", "Alt", "Back", "Enter", "Space",
            "Page", "Del", "Ins", "Home", "End", "PgUp", "PgDn", "PrtSc", "Menu", "Left", "Up", "Right", "Down", "Own1", "Own2", "Own3", "Own4");
    private static final int[] CODES = {0x1B, VK_TAB, VK_CAPS, VK_SHIFT, VK_CTRL, VK_LWIN, VK_ALT, 0x08, 0x0D, 0x20,
            PAGE, 0x2E, 0x2D, 0x24, 0x23, 0x21, 0x22, 0x2C, 0x5D, 0x25, 0x26, 0x27, 0x28, -1, -2, -3, -4};
    private static final String SIGNS = "~!@#$%^&*()_+{}|:\"<>?", PLAIN = "`1234567890-=[]\\;',./";
    /** The keys that type them, the signs together with Shift. */
    private static final int[] SIGN_KEYS = {0xC0, '1', '2', '3', '4', '5', '6', '7', '8', '9', '0', 0xBD, 0xBB, 0xDB, 0xDD, 0xDC, 0xBA, 0xDE, 0xBC, 0xBE, 0xBF};
    private static final int LOCK_MS = 350;
    /** How far the halves of an Alice lean, and how far apart they are, in degrees and in keys. */
    private static final float LEAN = 8, APART = 1, ASIDE = 0.2f;
    /** Where they turn: the lower corners of X and of the comma, in keys from the side. */
    private static final float[] TURN = {3.25f, 4.25f};
    private static final float BENT_WIDTH = 14.5f;

    interface Listener {
        void onKey(int code, boolean down);

        /** One of the keys for shortcuts was tapped, or held to change it. */
        default void onShortcut(int index, boolean held) {
        }

        /** The key under the finger and where it is on the screen, or null when it is lifted. */
        default void onPreview(String label, RectF key) {
        }
    }

    private static final class Key {
        final int code;
        final String label, shifted;
        /** In keys: from the left end of its row, or in the right half of an Alice from the edge there. */
        float x, width;
        int row;
        boolean right, leans;
        /** In pixels, before the half it belongs to is turned. */
        final RectF area = new RectF();
        /** A sign of its own, which needs Shift on the PC. */
        boolean sign;

        Key(int code, String label, String shifted) {
            this.code = code;
            this.label = label;
            this.shifted = shifted;
        }
    }

    private KeyboardStyle style = KeyboardStyle.PC;
    private final List<List<Key>> pages = new ArrayList<>();
    private int page;
    private boolean functions;
    /** What is on the keys for shortcuts, or null without them. */
    private List<String> shortcuts;
    private int heldShortcut;
    private final Runnable change = () -> {
        int index = heldShortcut;
        buzz(HapticFeedbackConstants.LONG_PRESS);
        release();
        listener().onShortcut(index, true);
    };
    /** Where the halves of an Alice turn, in pixels. */
    private final float[] turnX = new float[2];
    private float turnY, keyWidth, keyHeight;
    private final Matrix matrix = new Matrix();
    /** Something was typed while a finger held the key that turns the page, so it turns back with that finger. */
    private boolean usedWithPage;
    /** The sign that is down, and Shift with it. */
    private Key sign;
    private final SparseArray<Key> touched = new SparseArray<>();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Mm mm;
    private final Listener listener;
    private final boolean picking;
    final Wing wing;

    /** Keys lit up in picking mode. */
    final Set<Integer> picked = new LinkedHashSet<>();
    boolean sticky = true, vibrate = true;
    // Modifiers that stay down after the finger left: until the next key, or until tapped again
    private final Set<Integer> latched = new HashSet<>(), locked = new HashSet<>();
    private int lastModifier;
    private boolean usedWithModifier;
    private final Runnable lock = () -> {
        locked.add(lastModifier);
        buzz(HapticFeedbackConstants.LONG_PRESS);
        refresh();
    };

    private OverlayTheme theme = OverlayTheme.ALL[0];
    private int opacity = 100;

    KeyboardView(Context context, Mm mm, boolean picking, Listener listener) {
        super(context);
        this.mm = mm;
        this.picking = picking;
        this.listener = listener;
        wing = new Wing(context);
        build();
    }

    private Listener listener() {
        return listener;
    }

    /** The right half when the keys are split for two thumbs. It lies at the other edge, with the picture in between. */
    final class Wing extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        /** Width of the edge around the keys, which is drawn like a window. 0 for none. */
        int frame;

        private Wing(Context context) {
            super(context);
        }

        @Override
        protected void onLayout(boolean changed, int l, int t, int r, int b) {
            keepGestures(this, r - l, b - t);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (frame > 0) {
                paint.setColor(theme.panelColor(opacity));
                canvas.drawRoundRect(0, 0, getWidth(), getHeight(), 2.4f * mm.x, 2.4f * mm.x, paint);
                canvas.translate(frame, frame);
            }
            drawKeys(canvas, true);
        }

        @SuppressLint("ClickableViewAccessibility")
        @Override
        public boolean onTouchEvent(MotionEvent event) {
            return touch(event, true, frame);
        }
    }

    /** At the edge of the screen a finger that slips would go back. */
    private static void keepGestures(View view, int width, int height) {
        if (Build.VERSION.SDK_INT >= 29) view.setSystemGestureExclusionRects(Collections.singletonList(new Rect(0, 0, width, height)));
    }

    private void build() {
        pages.clear();
        for (String[][] halves : new String[][][]{style.letters, style.signs}) {
            List<Key> keys = new ArrayList<>();
            for (int half = 0; half < halves.length; half++) {
                int row = 0;
                if (functions && style.functions != null) addRow(keys, style.functions[half], row++, half == 1);
                for (int i = 0; i < halves[half].length; i++) {
                    String words = halves[half][i];
                    // They are above it already, so the digits stay
                    boolean twice = functions && style.functions != null && i == functionRow();
                    addRow(keys, twice ? style.letters[half][i] : words, row++, half == 1);
                }
            }
            pages.add(keys);
        }
    }

    /** The row of the other page with F1 to F12. */
    private int functionRow() {
        int row = 0;
        while (!style.signs[0][row].contains("F1-")) row++;
        return row;
    }

    private void addRow(List<Key> keys, String words, int row, boolean right) {
        if (shortcuts == null) words = withoutShortcuts(words);
        // Its inner columns come first in the right half, and last in the left one
        boolean leans = right && words.contains("¦");
        float x = 0;
        int first = keys.size();
        for (String word : words.split(" ")) {
            if (word.equals("¦")) {
                leans = !leans;
                continue;
            }
            int cross = word.lastIndexOf('×');
            String name = cross > 0 ? word.substring(0, cross) : word;
            List<Key> group = group(name);
            float width = (cross > 0 ? Float.parseFloat(word.substring(cross + 1)) : group.size()) / group.size();
            for (Key key : group) {
                key.row = row;
                key.right = right;
                key.leans = leans;
                key.x = x;
                key.width = width;
                x += width;
                keys.add(key);
            }
        }
        if (!right || style != KeyboardStyle.ALICE) return;
        for (Key key : keys.subList(first, keys.size())) key.x -= x;
    }

    /** Their room makes the space bar longer, or becomes one. */
    private static String withoutShortcuts(String words) {
        StringBuilder rest = new StringBuilder();
        float room = 0;
        for (String word : words.split(" ")) {
            if (word.startsWith("Own")) {
                room += word.length() > 4 ? Float.parseFloat(word.substring(5)) : 1;
                if (!words.contains("Space") && !words.contains(word + " Own")) word = "Space×" + room;
                else continue;
            }
            rest.append(rest.length() > 0 ? " " : "").append(word);
        }
        int space = rest.indexOf("Space×") + 6;
        if (room == 0 || !words.contains("Space")) return rest.toString();
        int end = rest.indexOf(" ", space);
        return rest.replace(space, end, String.valueOf(Float.parseFloat(rest.substring(space, end)) + room)).toString();
    }

    /** One key with a name, F1-12, or a key for each character. */
    private List<Key> group(String name) {
        List<Key> keys = new ArrayList<>();
        int known = NAMES.indexOf(name);
        if (known >= 0) {
            int code = CODES[known];
            String label = code < 0 ? shortcuts.get(-1 - code) : code == PAGE ? pages.isEmpty() ? "?123" : "ABC" : code == 0x20 ? "" : InputCodes.label(getContext(), code);
            keys.add(new Key(code, label, null));
        } else if (name.length() > 1 && name.charAt(0) == 'F') {
            String[] ends = name.substring(1).split("-");
            for (int i = Integer.parseInt(ends[0]); i <= Integer.parseInt(ends[ends.length - 1]); i++) keys.add(new Key(0x6F + i, "F" + i, null));
        } else {
            for (char c : name.toCharArray()) {
                int shifted = SIGNS.indexOf(c), plain = PLAIN.indexOf(c);
                // The digits of the upper row: those of a number pad type nothing while Num Lock is off
                Key key = new Key(shifted >= 0 ? SIGN_KEYS[shifted] : plain >= 0 ? SIGN_KEYS[plain] : c, String.valueOf(c),
                        plain >= 0 && pages.isEmpty() ? SIGNS.substring(plain, plain + 1) : null);
                key.sign = shifted >= 0;
                keys.add(key);
            }
        }
        return keys;
    }

    /**
     * What is on the keys.
     *
     * @param functions F1 to F12 always in sight
     * @param shortcuts names for the keys next to the space bar, or null for a longer space bar
     */
    void setStyle(KeyboardStyle style, boolean functions, List<String> shortcuts) {
        if (this.style == style && this.functions == functions && Objects.equals(this.shortcuts, shortcuts)) return;
        release();
        this.style = style;
        this.functions = functions;
        this.shortcuts = shortcuts;
        page = 0;
        build();
        place(getWidth(), getHeight());
        refresh();
    }

    KeyboardStyle style() {
        return style;
    }

    /** Height of the keyboard in rows. */
    float rows() {
        return style.rows(functions);
    }

    private void refresh() {
        invalidate();
        wing.invalidate();
    }

    void setLook(OverlayTheme theme, int opacity) {
        this.theme = theme;
        this.opacity = opacity;
        refresh();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        place(w, h);
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        if (style.isSplit()) keepGestures(this, r - l, b - t);
    }

    /** Lays out the keys for this size, which is that of one half when they are split. */
    private void place(float w, float h) {
        boolean bent = style == KeyboardStyle.ALICE;
        int flat = style.flat + (functions && style.functions != null ? 1 : 0);
        if (bent) {
            // The halves turn around their lower outer corners, so they reach further in at the top and down in the middle.
            // Both depends on width and height of a key
            float rise = (float) Math.sin(Math.toRadians(LEAN)), rows = 5 + flat * KeyboardStyle.FLAT, down = 5 * rise;
            keyWidth = Math.max(1, (w - 10 * rise * h / rows) / (BENT_WIDTH + APART - 10 * rise * down / rows));
            keyHeight = (h - down * keyWidth) / rows;
        } else {
            keyWidth = w / (style.across / (style.isSplit() ? 2 : 1));
            keyHeight = h / rows();
        }
        float top = bent ? h - 4 * (float) Math.sin(Math.toRadians(LEAN)) * keyWidth - 5 * keyHeight : flat * KeyboardStyle.FLAT * keyHeight;
        turnY = top + 5 * keyHeight;
        turnX[0] = (TURN[0] + ASIDE) * keyWidth;
        turnX[1] = w - (TURN[1] + ASIDE) * keyWidth;
        for (List<Key> keys : pages) {
            for (Key key : keys) {
                float x = key.x * keyWidth + (key.x < 0 ? w : 0) + (key.leans ? (key.right ? -ASIDE : ASIDE) * keyWidth : 0);
                float y = key.row < flat ? key.row * KeyboardStyle.FLAT * keyHeight : top + (key.row - flat) * keyHeight;
                key.area.set(x, y, x + key.width * keyWidth, y + (key.row < flat ? KeyboardStyle.FLAT : 1) * keyHeight);
            }
        }
    }

    private void turn(Key key) {
        matrix.setRotate(key.right ? -LEAN : LEAN, turnX[key.right ? 1 : 0], turnY);
    }

    /** Of the point from the key, in pixels. */
    private float distance(Key key, float x, float y) {
        if (key.leans) {
            float[] at = {x, y};
            turn(key);
            matrix.invert(matrix);
            matrix.mapPoints(at);
            x = at[0];
            y = at[1];
        }
        RectF r = key.area;
        return (float) Math.hypot(Math.max(0, Math.max(r.left - x, x - r.right)), Math.max(0, Math.max(r.top - y, y - r.bottom)));
    }

    /** Every point belongs to the key next to it, so a tap beside a small key still counts. */
    private Key keyAt(float x, float y, boolean right) {
        Key found = null;
        float nearest = Float.MAX_VALUE;
        for (Key key : pages.get(page)) {
            if (style.isSplit() && key.right != right) continue;
            float distance = distance(key, x, y);
            if (distance < nearest) {
                nearest = distance;
                found = key;
            }
        }
        return found;
    }

    private void preview(Key key) {
        RectF place = new RectF(key.area);
        if (key.leans) {
            turn(key);
            matrix.mapRect(place);
        }
        boolean there = style.isSplit() && key.right;
        int[] at = new int[2];
        (there ? wing : this).getLocationOnScreen(at);
        place.offset(at[0] + (there ? wing.frame : 0), at[1] + (there ? wing.frame : 0));
        listener.onPreview(key.label, place);
    }

    private boolean isDown(Key key) {
        if (key.code == PAGE) return page == 1;
        if (picking) return picked.contains(key.code) && (!key.sign || picked.contains(VK_SHIFT));
        // A modifier may be held from the other page
        return touched.indexOfValue(key) >= 0 || isModifier(key.code) && isHeld(key.code);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        drawKeys(canvas, false);
    }

    private void drawKeys(Canvas canvas, boolean right) {
        float gap = Math.max(1, Math.min(0.5f * mm.x, keyWidth * 0.045f));
        boolean shift = !picking && isHeld(VK_SHIFT);
        for (Key key : pages.get(page)) {
            if (style.isSplit() && key.right != right) continue;
            if (key.leans) {
                canvas.save();
                turn(key);
                canvas.concat(matrix);
            }
            theme.drawKey(canvas, getContext(), mm, key.area, gap, key.code, shift && key.shifted != null ? key.shifted : key.label,
                    shift ? null : key.shifted, isDown(key), locked.contains(key.code), opacity);
            if (key.leans) canvas.restore();
        }
    }

    /** A small picture of the keys without what is on them. */
    void sketch(Canvas canvas, float width, float height) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        float half = style.isSplit() ? width * 0.37f : width;
        place(half, height);
        float gap = keyWidth * 0.08f, corner = keyWidth * 0.2f;
        for (Key key : pages.get(0)) {
            paint.setColor(key.code == 0x20 ? 0xFFFFFFFF : 0xA6FFFFFF);
            canvas.save();
            if (style.isSplit() && key.right) canvas.translate(width - half, 0);
            if (key.leans) {
                turn(key);
                canvas.concat(matrix);
            }
            canvas.drawRoundRect(key.area.left + gap, key.area.top + gap, key.area.right - gap, key.area.bottom - gap, corner, corner, paint);
            canvas.restore();
        }
    }

    private boolean isHeld(int code) {
        if (latched.contains(code) || locked.contains(code)) return true;
        for (int i = 0; i < touched.size(); i++) {
            if (touched.valueAt(i).code == code) return true;
        }
        return false;
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        return touch(event, false, 0);
    }

    private boolean touch(MotionEvent event, boolean right, int frame) {
        int index = event.getActionIndex();
        float x = event.getX(index) - frame, y = event.getY(index) - frame;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                (right ? wing : this).getParent().requestDisallowInterceptTouchEvent(true);
            case MotionEvent.ACTION_POINTER_DOWN:
                press(event.getPointerId(index), keyAt(x, y, right));
                break;
            case MotionEvent.ACTION_MOVE:
                for (int i = 0; i < event.getPointerCount(); i++) {
                    Key over = slidTo(event.getPointerId(i), event.getX(i) - frame, event.getY(i) - frame, right);
                    if (over != null) preview(over);
                }
                break;
            case MotionEvent.ACTION_POINTER_UP:
            case MotionEvent.ACTION_UP:
                lift(event.getPointerId(index), slidTo(event.getPointerId(index), x, y, right));
                break;
            case MotionEvent.ACTION_CANCEL:
                release();
                break;
        }
        return true;
    }

    /** As on phones a finger may slide from the key that turns the page to a sign. The key it is on now, or null. */
    private Key slidTo(int pointer, float x, float y, boolean right) {
        Key from = touched.get(pointer);
        if (from == null || from.code != PAGE || usedWithPage || distance(from, x, y) < keyHeight * 0.3f) return null;
        return keyAt(x, y, right);
    }

    private void press(int pointer, Key key) {
        if (picking) {
            buzz(HapticFeedbackConstants.KEYBOARD_TAP);
            if (key.code == PAGE) {
                page = 1 - page;
            } else {
                boolean on = !isDown(key);
                if (on && key.sign && picked.add(VK_SHIFT)) listener.onKey(VK_SHIFT, true);
                if (on) picked.add(key.code);
                else picked.remove(key.code);
                listener.onKey(key.code, on);
            }
            refresh();
            return;
        }
        if (touched.indexOfValue(key) >= 0) return;
        touched.put(pointer, key);
        buzz(HapticFeedbackConstants.KEYBOARD_TAP);
        usedWithPage = key.code != PAGE;
        if (key.code == PAGE) {
            page = 1 - page;
            refresh();
            return;
        }
        // Its Shift must not reach the next key
        endSign();
        if (key.code < 0) {
            heldShortcut = -1 - key.code;
            handler.postDelayed(change, ViewConfiguration.getLongPressTimeout());
            refresh();
            return;
        }
        if (isModifier(key.code)) {
            if (latched.contains(key.code) || locked.contains(key.code)) {
                // Already down on the PC; lifting the finger lets go of it
                latched.remove(key.code);
                locked.remove(key.code);
                usedWithModifier = true;
            } else {
                listener.onKey(key.code, true);
                usedWithModifier = false;
                lastModifier = key.code;
                if (sticky) handler.postDelayed(lock, LOCK_MS);
            }
        } else {
            handler.removeCallbacks(lock);
            usedWithModifier = true;
            if (key.sign) {
                sign = key;
                listener.onKey(VK_SHIFT, true);
            }
            listener.onKey(key.code, true);
        }
        preview(key);
        refresh();
    }

    /** @param over the key it slid to from the one that turns the page, or null */
    private void lift(int pointer, Key over) {
        Key key = touched.get(pointer);
        if (key == null) return;
        touched.remove(pointer);
        if (key.code == PAGE) {
            if (over != null) {
                press(pointer, over);
                lift(pointer, null);
            }
            if (usedWithPage) page = 1 - page;
            refresh();
            return;
        }
        if (key.code < 0) {
            handler.removeCallbacks(change);
            listener.onShortcut(-1 - key.code, false);
            refresh();
            return;
        }
        if (isModifier(key.code)) {
            handler.removeCallbacks(lock);
            if (!locked.contains(key.code)) {
                // Windows alone opens the start menu, so it never waits for another key
                if (sticky && !usedWithModifier && key.code == lastModifier && key.code != VK_LWIN) {
                    latched.add(key.code);
                } else {
                    listener.onKey(key.code, false);
                }
            }
        } else {
            if (key == sign) endSign();
            else if (!key.sign) listener.onKey(key.code, false);
            for (int code : new ArrayList<>(latched)) {
                listener.onKey(code, false);
            }
            latched.clear();
        }
        listener.onPreview(null, null);
        refresh();
    }

    private void endSign() {
        if (sign == null) return;
        listener.onKey(sign.code, false);
        listener.onKey(VK_SHIFT, false);
        sign = null;
    }

    void release() {
        handler.removeCallbacks(lock);
        handler.removeCallbacks(change);
        endSign();
        for (int i = 0; i < touched.size(); i++) {
            int code = touched.valueAt(i).code;
            if (code <= PAGE || touched.valueAt(i).sign) continue;
            if (!latched.contains(code) && !locked.contains(code)) listener.onKey(code, false);
        }
        touched.clear();
        latched.addAll(locked);
        for (int code : latched) listener.onKey(code, false);
        latched.clear();
        locked.clear();
        listener.onPreview(null, null);
        refresh();
    }

    private void buzz(int kind) {
        if (vibrate) performHapticFeedback(kind);
    }

    @Override
    protected void onDetachedFromWindow() {
        if (!picking) release();
        super.onDetachedFromWindow();
    }
}

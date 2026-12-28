package com.limelight.overlay;

import static com.limelight.overlay.InputCodes.*;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
import android.util.SparseArray;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The five rows of a compact PC keyboard, where everything is in its usual place. As on phones one key turns the
 * page to all signs, F1 to F12 and a number pad, while Ctrl, Alt, Windows and Shift stay where they are. Types, or
 * picks keys for a shortcut.
 */
@SuppressLint("ViewConstructor")
final class KeyboardView extends View {
    /** A row of function keys above the others, for those who want it, is flatter. */
    private static final float FUNCTIONS = 0.72f;
    /** Width of every row, in keys. */
    static final float COLUMNS = 14;
    /** The key that turns the page. */
    private static final int PAGE = 0;
    private static final String SIGNS = "~!@#$%^&*()_+{}|:\"<>?";
    /** The keys that type them together with Shift. */
    private static final int[] SIGN_KEYS = {0xC0, '1', '2', '3', '4', '5', '6', '7', '8', '9', '0', 0xBD, 0xBB, 0xDB, 0xDD, 0xDC, 0xBA, 0xDE, 0xBC, 0xBE, 0xBF};
    private static final int LOCK_MS = 350;

    interface Listener {
        void onKey(int code, boolean down);

        /** The key under the finger, or null when it is lifted. */
        default void onPreview(String label, RectF key) {
        }
    }

    private static final class Key {
        final int code;
        final String label, shifted;
        final float weight;
        final RectF area = new RectF();
        /** A sign of its own, which needs Shift on the PC. */
        boolean sign;

        Key(int code, String label, String shifted, float weight) {
            this.code = code;
            this.label = label;
            this.shifted = shifted;
            this.weight = weight;
        }
    }

    private final List<List<List<Key>>> pages = new ArrayList<>();
    private int page;
    private boolean functions;
    /** Something was typed while a finger held the key that turns the page, so it turns back with that finger. */
    private boolean usedWithPage;
    /** The sign that is down, and Shift with it. */
    private Key sign;
    private final SparseArray<Key> touched = new SparseArray<>();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Mm mm;
    private final Listener listener;
    private final boolean picking;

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
        invalidate();
    };

    private OverlayTheme theme = OverlayTheme.ALL[0];
    private int opacity = 100;

    KeyboardView(Context context, Mm mm, boolean picking, Listener listener) {
        super(context);
        this.mm = mm;
        this.picking = picking;
        this.listener = listener;
        build();
    }

    private void build() {
        pages.clear();
        List<Key> flat = new ArrayList<>(), numbers = new ArrayList<>(), row;
        for (int i = 0; i < 12; i++) add(flat, 0x70 + i, COLUMNS / 12);
        // Narrower than letters, so that Esc, ` and Backspace find room where they are on a PC
        add(numbers, 0x1B, 1);
        numbers.add(new Key(0xC0, "`", "~", 0.9f));
        for (int i = 0; i < 10; i++) {
            char digit = "1234567890".charAt(i);
            numbers.add(new Key(digit, String.valueOf(digit), String.valueOf("!@#$%^&*()".charAt(i)), 0.9f));
        }
        numbers.add(new Key(0xBD, "-", "_", 0.9f));
        numbers.add(new Key(0xBB, "=", "+", 0.9f));
        add(numbers, 0x08, 1.3f);

        List<List<Key>> rows = page(flat, numbers);
        row = row(rows);
        add(row, VK_TAB, 1);
        letters(row, "QWERTYUIOP");
        row.add(new Key(0xDB, "[", "{", 1));
        row.add(new Key(0xDD, "]", "}", 1));
        row.add(new Key(0xDC, "\\", "|", 1));
        row = row(rows);
        add(row, VK_CAPS, 1.5f);
        letters(row, "ASDFGHJKL");
        row.add(new Key(0xBA, ";", ":", 1));
        row.add(new Key(0xDE, "'", "\"", 1));
        add(row, 0x0D, 1.5f);
        row = row(rows);
        add(row, VK_SHIFT, 2);
        letters(row, "ZXCVBNM");
        row.add(new Key(0xBC, ",", "<", 1));
        row.add(new Key(0xBE, ".", ">", 1));
        row.add(new Key(0xBF, "/", "?", 1));
        add(row, 0x26, 1);
        add(row, 0x2E, 1);
        lastRow(rows, "?123", 5.5f);
        row = rows.get(rows.size() - 1);
        add(row, 0x25, 1);
        add(row, 0x28, 1);
        add(row, 0x27, 1);

        // The other page: what is on both has the same place
        if (functions) {
            rows = page(flat, numbers);
        } else {
            row = new ArrayList<>();
            add(row, 0x1B, 1);
            for (int i = 0; i < 12; i++) add(row, 0x70 + i, 0.975f);
            add(row, 0x08, 1.3f);
            rows = page(flat, row);
        }
        row = row(rows);
        add(row, VK_TAB, 1);
        signs(row, "~!@#$%^");
        add(row, 0x24, 1);
        add(row, 0x21, 1);
        // The digits of the upper row: those of a number pad type nothing while Num Lock is off
        letters(row, "789");
        add(row, 0xBF, 1);
        row = row(rows);
        signs(row, "&*()_{}|");
        add(row, 0x23, 1);
        add(row, 0x22, 1);
        letters(row, "456");
        add(row, 0xBD, 1);
        row = row(rows);
        add(row, VK_SHIFT, 2);
        signs(row, ":\"<>?");
        add(row, 0xBB, 1);
        add(row, 0x2D, 1);
        add(row, 0x2C, 1);
        letters(row, "123");
        signs(row, "+");
        lastRow(rows, "ABC", 4.5f);
        row = rows.get(rows.size() - 1);
        add(row, '0', 2);
        add(row, 0xBE, 1);
        add(row, 0x0D, 1);
    }

    private List<List<Key>> page(List<Key> flat, List<Key> first) {
        List<List<Key>> rows = new ArrayList<>();
        if (functions) rows.add(flat);
        rows.add(first);
        pages.add(rows);
        return rows;
    }

    private static List<Key> row(List<List<Key>> rows) {
        List<Key> row = new ArrayList<>();
        rows.add(row);
        return row;
    }

    private void lastRow(List<List<Key>> rows, String page, float space) {
        List<Key> row = row(rows);
        add(row, VK_CTRL, 1.5f);
        add(row, VK_LWIN, 1.25f);
        add(row, VK_ALT, 1.25f);
        row.add(new Key(PAGE, page, null, 1.5f));
        row.add(new Key(0x20, "", null, space));
    }

    /** Height of the keyboard in rows. */
    static float rows(boolean functions) {
        return functions ? 5 + FUNCTIONS : 5;
    }

    /** F1 to F12 always in sight, in a row of their own. */
    void setFunctions(boolean functions) {
        if (this.functions == functions) return;
        release();
        this.functions = functions;
        build();
        place(getWidth(), getHeight());
        invalidate();
    }

    private void add(List<Key> row, int code, float weight) {
        row.add(new Key(code, InputCodes.label(getContext(), code), null, weight));
    }

    private void letters(List<Key> row, String letters) {
        for (char c : letters.toCharArray()) add(row, c, 1);
    }

    private void signs(List<Key> row, String signs) {
        for (char c : signs.toCharArray()) {
            Key key = new Key(SIGN_KEYS[SIGNS.indexOf(c)], String.valueOf(c), null, 1);
            key.sign = true;
            row.add(key);
        }
    }

    void setLook(OverlayTheme theme, int opacity) {
        this.theme = theme;
        this.opacity = opacity;
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        place(w, h);
    }

    private void place(int w, int h) {
        float unit = w / COLUMNS;
        for (List<List<Key>> rows : pages) {
            float y = 0;
            for (List<Key> row : rows) {
                float x = 0, height = h / rows(functions) * (functions && row == rows.get(0) ? FUNCTIONS : 1);
                for (Key key : row) {
                    key.area.set(x, y, x + key.weight * unit, y + height);
                    x += key.weight * unit;
                }
                y += height;
            }
        }
    }

    /** Every point belongs to a key, so a tap next to a small key still counts. */
    private Key keyAt(float x, float y) {
        List<List<Key>> rows = pages.get(page);
        List<Key> row = rows.get(0);
        for (int i = 1; i < rows.size() && y >= row.get(0).area.bottom; i++) row = rows.get(i);
        for (Key key : row) {
            if (x < key.area.right) return key;
        }
        return row.get(row.size() - 1);
    }

    private boolean isDown(Key key) {
        if (key.code == PAGE) return page == 1;
        if (picking) return picked.contains(key.code) && (!key.sign || picked.contains(VK_SHIFT));
        // A modifier may be held from the other page
        return touched.indexOfValue(key) >= 0 || isModifier(key.code) && isHeld(key.code);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float gap = Math.max(1, Math.min(0.5f * mm.x, getWidth() / COLUMNS * 0.045f));
        boolean shift = !picking && isHeld(VK_SHIFT);
        for (List<Key> row : pages.get(page)) {
            for (Key key : row) {
                theme.drawKey(canvas, getContext(), mm, key.area, gap, key.code, shift && key.shifted != null ? key.shifted : key.label,
                        shift ? null : key.shifted, isDown(key), locked.contains(key.code), opacity);
            }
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
        int index = event.getActionIndex();
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                getParent().requestDisallowInterceptTouchEvent(true);
            case MotionEvent.ACTION_POINTER_DOWN:
                press(event.getPointerId(index), keyAt(event.getX(index), event.getY(index)));
                break;
            case MotionEvent.ACTION_POINTER_UP:
            case MotionEvent.ACTION_UP:
                lift(event.getPointerId(index));
                break;
            case MotionEvent.ACTION_CANCEL:
                release();
                break;
        }
        return true;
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
            invalidate();
            return;
        }
        if (touched.indexOfValue(key) >= 0) return;
        touched.put(pointer, key);
        buzz(HapticFeedbackConstants.KEYBOARD_TAP);
        usedWithPage = key.code != PAGE;
        if (key.code == PAGE) {
            page = 1 - page;
            invalidate();
            return;
        }
        // Its Shift must not reach the next key
        endSign();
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
        listener.onPreview(key.label, key.area);
        invalidate();
    }

    private void lift(int pointer) {
        Key key = touched.get(pointer);
        if (key == null) return;
        touched.remove(pointer);
        if (key.code == PAGE) {
            if (usedWithPage) page = 1 - page;
            invalidate();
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
        invalidate();
    }

    private void endSign() {
        if (sign == null) return;
        listener.onKey(sign.code, false);
        listener.onKey(VK_SHIFT, false);
        sign = null;
    }

    void release() {
        handler.removeCallbacks(lock);
        endSign();
        for (int i = 0; i < touched.size(); i++) {
            int code = touched.valueAt(i).code;
            if (code == PAGE || touched.valueAt(i).sign) continue;
            if (!latched.contains(code) && !locked.contains(code)) listener.onKey(code, false);
        }
        touched.clear();
        latched.addAll(locked);
        for (int code : latched) listener.onKey(code, false);
        latched.clear();
        locked.clear();
        listener.onPreview(null, null);
        invalidate();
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

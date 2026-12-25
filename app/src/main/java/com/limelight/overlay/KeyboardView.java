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
 * Keyboard with the keys needed to control a PC and no more, so each can be larger. The others can still be
 * put on a button of their own. Types, or picks keys for a shortcut.
 */
@SuppressLint("ViewConstructor")
final class KeyboardView extends View {
    /** The function keys are flatter than the rest. */
    private static final float FIRST_ROW = 0.72f;
    static final float ROWS = 5 + FIRST_ROW;
    /** Width of every row, in keys. */
    static final float COLUMNS = 14;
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

        Key(int code, String label, String shifted, float weight) {
            this.code = code;
            this.label = label;
            this.shifted = shifted;
            this.weight = weight;
        }
    }

    private final List<List<Key>> rows = new ArrayList<>();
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
        List<Key> row = row();
        add(row, 0x1B, 1);
        for (int i = 0; i < 12; i++) add(row, 0x70 + i, 1);
        add(row, 0x2E, 1);
        row = row();
        for (int i = 0; i < 10; i++) {
            char digit = "1234567890".charAt(i);
            row.add(new Key(digit, String.valueOf(digit), String.valueOf("!@#$%^&*()".charAt(i)), 1));
        }
        row.add(new Key(0xBD, "-", "_", 1));
        row.add(new Key(0xBB, "=", "+", 1));
        add(row, 0x08, 2);
        row = row();
        add(row, VK_TAB, 1);
        letters(row, "QWERTYUIOP");
        row.add(new Key(0xDB, "[", "{", 1));
        row.add(new Key(0xDD, "]", "}", 1));
        row.add(new Key(0xDC, "\\", "|", 1));
        row = row();
        add(row, VK_CAPS, 1.25f);
        letters(row, "ASDFGHJKL");
        row.add(new Key(0xBA, ";", ":", 1));
        row.add(new Key(0xDE, "'", "\"", 1));
        add(row, 0x0D, 1.75f);
        row = row();
        add(row, VK_SHIFT, 1.75f);
        letters(row, "ZXCVBNM");
        row.add(new Key(0xBC, ",", "<", 1));
        row.add(new Key(0xBE, ".", ">", 1));
        row.add(new Key(0xBF, "/", "?", 1));
        add(row, 0x26, 2.25f);
        row = row();
        add(row, VK_CTRL, 1.5f);
        add(row, VK_LWIN, 1.25f);
        add(row, VK_ALT, 1.25f);
        row.add(new Key(0x20, "", null, 7));
        add(row, 0x25, 1);
        add(row, 0x28, 1);
        add(row, 0x27, 1);
    }

    private List<Key> row() {
        List<Key> row = new ArrayList<>();
        rows.add(row);
        return row;
    }

    private void add(List<Key> row, int code, float weight) {
        row.add(new Key(code, InputCodes.label(getContext(), code), null, weight));
    }

    private void letters(List<Key> row, String letters) {
        for (char c : letters.toCharArray()) add(row, c, 1);
    }

    void setLook(OverlayTheme theme, int opacity) {
        this.theme = theme;
        this.opacity = opacity;
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        float unit = w / COLUMNS, y = 0;
        for (List<Key> row : rows) {
            float x = 0, height = h / ROWS * (row == rows.get(0) ? FIRST_ROW : 1);
            for (Key key : row) {
                key.area.set(x, y, x + key.weight * unit, y + height);
                x += key.weight * unit;
            }
            y += height;
        }
    }

    /** Every point belongs to a key, so a tap next to a small key still counts. */
    private Key keyAt(float x, float y) {
        List<Key> row = rows.get(0);
        for (int i = 1; i < rows.size() && y >= row.get(0).area.bottom; i++) row = rows.get(i);
        for (Key key : row) {
            if (x < key.area.right) return key;
        }
        return row.get(row.size() - 1);
    }

    private boolean isDown(Key key) {
        return picking ? picked.contains(key.code) :
                touched.indexOfValue(key) >= 0 || latched.contains(key.code) || locked.contains(key.code);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float gap = Math.max(1, Math.min(0.5f * mm.x, getWidth() / COLUMNS * 0.045f));
        boolean shift = !picking && isHeld(VK_SHIFT);
        for (List<Key> row : rows) {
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
            boolean on = !picked.remove(key.code);
            if (on) picked.add(key.code);
            invalidate();
            listener.onKey(key.code, on);
            return;
        }
        if (touched.indexOfValue(key) >= 0) return;
        touched.put(pointer, key);
        buzz(HapticFeedbackConstants.KEYBOARD_TAP);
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
            listener.onKey(key.code, true);
        }
        listener.onPreview(key.label, key.area);
        invalidate();
    }

    private void lift(int pointer) {
        Key key = touched.get(pointer);
        if (key == null) return;
        touched.remove(pointer);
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
            listener.onKey(key.code, false);
            for (int code : new ArrayList<>(latched)) {
                listener.onKey(code, false);
            }
            latched.clear();
        }
        listener.onPreview(null, null);
        invalidate();
    }

    void release() {
        handler.removeCallbacks(lock);
        for (int i = 0; i < touched.size(); i++) {
            int code = touched.valueAt(i).code;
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

package com.limelight.overlay;

import static com.limelight.overlay.InputCodes.*;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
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
            "Page", "Del", "Ins", "Home", "End", "PgUp", "PgDn", "PrtSc", "Menu", "Left", "Up", "Right", "Down", "Own1", "Own2", "Own3", "Own4", "Screen");
    private static final int[] CODES = {0x1B, VK_TAB, VK_CAPS, VK_SHIFT, VK_CTRL, VK_LWIN, VK_ALT, 0x08, 0x0D, 0x20,
            PAGE, 0x2E, 0x2D, 0x24, 0x23, 0x21, 0x22, 0x2C, 0x5D, 0x25, 0x26, 0x27, 0x28, -1, -2, -3, -4, APP_DISPLAY};
    private static final String SIGNS = "~!@#$%^&*()_+{}|:\"<>?", PLAIN = "`1234567890-=[]\\;',./";
    /** The keys that type them, the signs together with Shift. */
    private static final int[] SIGN_KEYS = {0xC0, '1', '2', '3', '4', '5', '6', '7', '8', '9', '0', 0xBD, 0xBB, 0xDB, 0xDD, 0xDC, 0xBA, 0xDE, 0xBC, 0xBE, 0xBF};
    private static final int LOCK_MS = 350;
    /** A key that can be pulled down waits this long for it, unless the finger is lifted or another one lands. */
    private static final int PULL_MS = 150;
    /** This soon after a letter, Ctrl and the like have to be held for a moment to count. */
    private static final int TYPING_MS = 250, MEANT_MS = 160;
    /** Fingers find the keys alone from this width on, in millimetres, and need no label above them. */
    private static final float BLIND = 13;

    interface Listener {
        void onKey(int code, boolean down);

        /** One of the keys for shortcuts was tapped, or held to change it. */
        default void onShortcut(int index, boolean held) {
        }

        /** The key under the finger and where it is on the screen, or null when it is lifted. */
        default void onPreview(String label, RectF key) {
        }

        /** There is something new in what it learned about the fingers. */
        default void onLearned() {
        }
    }

    /** How it feels to type, the same for all arrangements. */
    static final class Typing {
        /** Room on each side of the letters, in keys. Below 0 for what the arrangement comes with. */
        float room = -1;
        /** Room between the keys, in percent of the usual. */
        int spacing = 100;
        /** Pulling a key down types the sign in its corner. */
        boolean pull = true;
        /** Brushing Ctrl, Alt, Win or Caps while typing does nothing. */
        boolean guard = true;
        /** The borders between the letters follow the fingers. */
        boolean learn = true;
        boolean sound;
    }

    static final class Key {
        final int code;
        final String label, shifted;
        /** In keys without the room around the letters: from the left end of its row, or in the right half from the right end. */
        float x, width;
        /** How often that room lies between it and that end. */
        int rooms;
        int row;
        /** LEFT, RIGHT or TOOLS. Without halves everything is LEFT. */
        int part;
        boolean right;
        /** In pixels, before the half it belongs to is turned. */
        final RectF area = new RectF();
        /** A sign of its own, which needs Shift on the PC. */
        boolean sign;
        /** Ctrl, Enter, F1: everything that does not type a character. */
        boolean command;
        /** At the left or right side of the keyboard. */
        boolean first, last;
        /** What a pull down types: the sign, its key, and whether that needs Shift. Null for nothing. */
        String pulled;
        int pulledCode;
        boolean pulledShift;

        Key(int code, String label, String shifted) {
            this.code = code;
            this.label = label;
            this.shifted = shifted;
        }

        boolean isLetter() {
            return code >= 'A' && code <= 'Z';
        }
    }

    /** A finger on a key that does not count yet. */
    private final class Wait implements Runnable {
        final int pointer;
        final Key key;
        final float y;

        Wait(int pointer, Key key, float y) {
            this.pointer = pointer;
            this.key = key;
            this.y = y;
        }

        @Override
        public void run() {
            handler.removeCallbacks(this);
            if (waits.get(pointer) != this) return;
            waits.remove(pointer);
            strike(pointer, key);
            refresh();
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
    private float keyWidth, keyHeight;
    /** How far the halves of an Alice lean in this size, in degrees, and how far their upper corners are from the sides. */
    private float lean, inset;
    private final SparseArray<Wait> waits = new SparseArray<>();
    private long typedAt = -TYPING_MS;
    private Typing typing = new Typing();
    TouchLearning learning = new TouchLearning();
    private int learned;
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
    /** The right half and the pad for commands, for arrangements that have them apart. */
    final Wing wing, tools;
    static final int LEFT = 0, RIGHT = 1, TOOLS = 2;
    /** Nothing lies behind the keys, so they are see-through themselves and their labels are not. */
    boolean bare;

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
        wing = new Wing(context, RIGHT);
        tools = new Wing(context, TOOLS);
        build();
    }

    private Listener listener() {
        return listener;
    }

    /** Tells where a finger pulls the pad for commands, in pixels of the screen. */
    interface OnPull {
        void onPull(int action, float x, float y);
    }

    /** The right half when the keys are split, at the other edge with the picture in between, or the pad for commands. */
    final class Wing extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        /** Width of the edge around the keys, which is drawn like a window. 0 for none. */
        int frame;
        /** Height of the strip above the keys that moves the pad. 0 for none. */
        int grip;
        OnPull pull;
        private final int part;
        private boolean pulling;

        private Wing(Context context, int part) {
            super(context);
            this.part = part;
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldW, int oldH) {
            if (part == TOOLS) placeTools();
        }

        @Override
        protected void onLayout(boolean changed, int l, int t, int r, int b) {
            keepGestures(this, r - l, b - t);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (grip > 0) {
                float w = 12 * mm.x, h = 0.9f * mm.y, x = getWidth() / 2f, y = grip / 2f;
                // Seen on any picture: a dark rim around a light bar
                paint.setColor(0x73000000);
                canvas.drawRoundRect(x - w / 2 - h / 2, y - h, x + w / 2 + h / 2, y + h, h, h, paint);
                paint.setColor(pulling ? Ui.FILL : 0xD9FFFFFF);
                canvas.drawRoundRect(x - w / 2, y - h / 2, x + w / 2, y + h / 2, h / 2, h / 2, paint);
                canvas.translate(0, grip);
            }
            if (frame > 0) {
                paint.setColor(theme.panelColor(opacity));
                if (!bare) canvas.drawRoundRect(0, 0, getWidth(), getHeight() - grip, 2.4f * mm.x, 2.4f * mm.x, paint);
                canvas.translate(frame, frame);
            }
            drawKeys(canvas, part);
        }

        @SuppressLint("ClickableViewAccessibility")
        @Override
        public boolean onTouchEvent(MotionEvent event) {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                pulling = event.getY() < grip;
                if (pulling) invalidate();
            }
            if (!pulling) return touch(event, part, frame, frame + grip);
            pull.onPull(event.getActionMasked(), event.getRawX(), event.getRawY());
            if (event.getActionMasked() == MotionEvent.ACTION_UP || event.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                pulling = false;
                invalidate();
            }
            return true;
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
                boolean above = functions && style.functions != null && half < TOOLS;
                if (above) addRow(keys, style.functions[half], row++, half);
                for (int i = 0; i < halves[half].length; i++) {
                    String words = halves[half][i];
                    // They are above it already, so the digits stay
                    boolean twice = above && i == functionRow();
                    addRow(keys, twice ? style.letters[half][i] : words, row++, half);
                }
            }
            addPulled(keys);
            pages.add(keys);
        }
    }

    /** The row of the other page with F1 to F12. */
    private int functionRow() {
        int row = 0;
        while (!style.signs[0][row].contains("F1-")) row++;
        return row;
    }

    private void addRow(List<Key> keys, String words, int row, int part) {
        boolean right = part == RIGHT;
        if (shortcuts == null) words = part == TOOLS ? words.replace("Own1 Own2 Own3", "PrtSc Home End") : withoutShortcuts(words);
        float x = 0;
        int first = keys.size(), rooms = 0;
        for (String word : words.split(" ")) {
            if (word.equals("·")) {
                rooms++;
                continue;
            }
            int cross = word.lastIndexOf('×');
            String name = cross > 0 ? word.substring(0, cross) : word;
            if (name.equals("_") && cross > 0) {
                x += Float.parseFloat(word.substring(cross + 1));
                continue;
            }
            List<Key> group = group(name);
            float width = (cross > 0 ? Float.parseFloat(word.substring(cross + 1)) : group.size()) / group.size();
            for (Key key : group) {
                key.row = row;
                key.part = part;
                key.right = right;
                key.rooms = rooms;
                key.x = x;
                key.width = width;
                x += width;
                keys.add(key);
            }
        }
        if (part == TOOLS) return;
        boolean halves = style.letters.length > 1;
        if (!halves || !right) keys.get(first).first = true;
        if (!halves || right) keys.get(keys.size() - 1).last = true;
        if (!right || !style.hasHalves()) return;
        for (Key key : keys.subList(first, keys.size())) {
            key.x -= x;
            key.rooms -= rooms;
        }
    }

    /** What pulling a letter down types, for signs that have no key next to the letters. */
    private void addPulled(List<Key> keys) {
        Set<String> there = new HashSet<>();
        for (Key key : keys) there.add(key.label);
        for (Key key : keys) {
            if (key.shifted != null) {
                key.pulled = key.shifted;
                key.pulledCode = key.code;
                key.pulledShift = true;
            } else if (key.isLetter()) {
                int at = KeyboardStyle.PULLED.indexOf(key.code);
                if (at < 0) continue;
                char c = KeyboardStyle.PULLED.charAt(at + 1);
                int sign = SIGNS.indexOf(c), plain = PLAIN.indexOf(c);
                if (there.contains(String.valueOf(c)) || sign >= 0 && there.contains(PLAIN.substring(sign, sign + 1))) continue;
                key.pulled = String.valueOf(c);
                key.pulledCode = SIGN_KEYS[Math.max(sign, plain)];
                key.pulledShift = sign >= 0;
            }
        }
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
            Key key = new Key(code, label, null);
            key.command = code != 0x20;
            keys.add(key);
        } else if (name.length() > 1 && name.charAt(0) == 'F') {
            String[] ends = name.substring(1).split("-");
            for (int i = Integer.parseInt(ends[0]); i <= Integer.parseInt(ends[ends.length - 1]); i++) {
                Key key = new Key(0x6F + i, "F" + i, null);
                key.command = true;
                keys.add(key);
            }
        } else {
            for (char c : name.toCharArray()) {
                int shifted = SIGNS.indexOf(c), plain = PLAIN.indexOf(c);
                // The digits of the upper row: those of a number pad type nothing while Num Lock is off
                Key key = new Key(shifted >= 0 ? SIGN_KEYS[shifted] : plain >= 0 ? SIGN_KEYS[plain] : c, String.valueOf(c),
                        // Two thumbs have fewer keys, so there one key holds both signs on the other page as well
                        plain >= 0 && (pages.isEmpty() || style.toolRows() > 0 && !Character.isDigit(c)) ? SIGNS.substring(plain, plain + 1) : null);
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
        placeTools();
        refresh();
    }

    KeyboardStyle style() {
        return style;
    }

    /** How it feels, and what is known about the fingers of the user on this arrangement. */
    void setTyping(Typing typing, TouchLearning learning) {
        this.typing = typing;
        this.learning = learning;
        place(getWidth(), getHeight());
        refresh();
    }

    private float room() {
        return !style.canPart() ? 0 : typing.room >= 0 ? typing.room : style.apart;
    }

    /** Width of the keyboard in keys. */
    float across() {
        return style.across(room());
    }

    /** Width of what lies in one view: a half when there is one at each edge of the screen. */
    float acrossView() {
        return style.isSplit() ? style.half + room() : across();
    }

    /** Height of the keyboard in rows. */
    float rows() {
        return style.rows(functions);
    }

    private void refresh() {
        invalidate();
        wing.invalidate();
        tools.invalidate();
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

    /** Lays out the keys for this size, which is that of one half when they are at two edges of the screen. */
    private void place(float w, float h) {
        int flat = style.flat + (functions && style.functions != null ? 1 : 0);
        float rows = style.high + flat * KeyboardStyle.FLAT, room = room();
        keyWidth = w / acrossView();
        keyHeight = h / rows;
        inset = 0;
        // Leaning takes width at the lower corners and height in the middle, so both sides of a key depend on both of the
        // keyboard. A flat one has room for less of it.
        for (lean = style.lean; lean > 0; lean--) {
            float sin = (float) Math.sin(Math.toRadians(lean)), cos = (float) Math.cos(Math.toRadians(lean));
            float wide = widest(false, room), right = widest(true, room);
            float a = (wide + right) * cos + style.between, b = 2 * rows * sin, c = Math.max(wide, right) * sin, d = rows * cos;
            float width = (w * d - h * b) / (a * d - c * b), height = (a * h - c * w) / (a * d - c * b);
            if (width <= 0 || height < width * 0.5f) continue;
            keyWidth = width;
            keyHeight = height;
            inset = rows * height * sin;
            break;
        }
        for (List<Key> keys : pages) {
            for (Key key : keys) {
                if (key.part == TOOLS) continue;
                float x = (key.x + key.rooms * room) * keyWidth + (key.right && style.hasHalves() ? w : 0);
                float y = (key.row < flat ? key.row * KeyboardStyle.FLAT : flat * KeyboardStyle.FLAT + key.row - flat) * keyHeight;
                key.area.set(x, y, x + key.width * keyWidth, y + (key.row < flat ? KeyboardStyle.FLAT : 1) * keyHeight);
            }
        }
        for (int half = 0; half < 2; half++) {
            // Around the upper outer corners, which then move in by what the lower ones stick out
            turns[half].setRotate(half == 0 ? lean : -lean, half == 0 ? 0 : w, 0);
            turns[half].postTranslate(half == 0 ? inset : -inset, 0);
        }
    }

    private void placeTools() {
        placeTools(tools.getWidth() - 2 * tools.frame, tools.getHeight() - tools.grip - 2 * tools.frame);
    }

    /** The pad for commands is a grid that fills its view. */
    private void placeTools(float w, float h) {
        for (List<Key> keys : pages) {
            for (Key key : keys) {
                if (key.part != TOOLS) continue;
                float wide = w / 6, high = h / style.toolRows();
                key.area.set(key.x * wide, key.row * high, (key.x + key.width) * wide, (key.row + 1) * high);
            }
        }
    }

    private final Matrix[] turns = {new Matrix(), new Matrix()};

    /** Width of the longest row of a half in keys. */
    private float widest(boolean right, float room) {
        float widest = 0;
        for (Key key : pages.get(0)) {
            if (key.part == TOOLS || key.right != right) continue;
            widest = Math.max(widest, right ? -key.x - key.rooms * room : key.x + key.rooms * room + key.width);
        }
        return widest;
    }

    /** From the pixels of the view to those the keys were placed in. */
    private float[] unturned(float x, float y, boolean right) {
        float[] at = {x, y};
        if (lean > 0) {
            turns[right ? 1 : 0].invert(matrix);
            matrix.mapPoints(at);
        }
        return at;
    }

    /** How far a point is from the key. A finger rather misses to the side than by a row. */
    private static float distance(Key key, float x, float y) {
        RectF r = key.area;
        return Math.max(0, Math.max(r.left - x, x - r.right)) + 3 * Math.max(0, Math.max(r.top - y, y - r.bottom));
    }

    /**
     * Every point belongs to a key, so a tap beside a small one still counts. The room between letters and commands is
     * for the letters: a letter too much is easier to undo than a window closed by Ctrl and W.
     */
    private Key keyAt(float x, float y, int part) {
        Key found = null;
        float nearest = Float.MAX_VALUE;
        float[] here = unturned(x, y, false), there = unturned(x, y, true);
        for (Key key : pages.get(page)) {
            if (style.isSplit() && key.part != part) continue;
            float[] at = key.right ? there : here;
            float distance = distance(key, at[0], at[1]) * (key.command ? 4 : 1);
            if (distance < nearest) {
                nearest = distance;
                found = key;
            }
        }
        if (found == null || !found.isLetter() || picking || !typing.learn) return found;
        return usual(found, found.right ? there : here);
    }

    /** The letter this user means by a tap there. */
    private Key usual(Key hit, float[] at) {
        RectF r = hit.area;
        // The middle of a key is always that key, and beside the letters there is nothing to weigh against
        if (at[0] < r.left || at[0] > r.right || Math.abs(at[0] - r.centerX()) < 0.2f * r.width() && Math.abs(at[1] - r.centerY()) < 0.2f * r.height()) return hit;
        Key best = hit;
        float least = Float.MAX_VALUE;
        for (Key key : pages.get(page)) {
            if (!key.isLetter() || key.right != hit.right) continue;
            char letter = (char) key.code;
            float dx = (at[0] - key.area.centerX()) / key.area.width() - learning.dx(letter);
            float dy = (at[1] - key.area.centerY()) / key.area.height() - learning.dy(letter);
            float off = Math.max(Math.abs(dx), Math.abs(dy));
            if (off < least) {
                least = off;
                best = key;
            }
        }
        return best;
    }

    /** Remembers where the finger landed, or what the last ones were worth. */
    private void learn(Key key, float x, float y) {
        if (!typing.learn || picking) return;
        if (isHeld(VK_CTRL) || isHeld(VK_ALT) || isHeld(VK_LWIN)) {
            learning.forget();
        } else if (key.isLetter()) {
            float[] at = unturned(x, y, key.right);
            learning.tap((char) key.code, at[0], at[1], key.area.centerX(), key.area.centerY(), key.area.width(), key.area.height());
        } else if (key.code == 0x08) {
            learning.backspace();
        } else if (key.code == VK_SHIFT) {
            return;
        } else {
            if (key.command && key.code != 0x0D) learning.forget();
            else learning.settle();
            // Now and then, so little is lost when the app is stopped
            if (learning.changed && ++learned % 40 == 0) listener.onLearned();
        }
    }

    private void preview(Key key, String label) {
        // Large keys show enough of themselves beside the finger
        if (key.command || keyWidth > BLIND * mm.x) return;
        RectF place = new RectF(key.area);
        if (lean > 0) turns[key.right ? 1 : 0].mapRect(place);
        Wing there = !style.isSplit() || key.part == LEFT ? null : key.part == RIGHT ? wing : tools;
        int[] at = new int[2];
        (there != null ? there : this).getLocationOnScreen(at);
        place.offset(at[0] + (there != null ? there.frame : 0), at[1] + (there != null ? there.frame + there.grip : 0));
        listener.onPreview(label, place);
    }

    private boolean isDown(Key key) {
        if (key.code == PAGE) return page == 1;
        if (picking) return picked.contains(key.code) && (!key.sign || picked.contains(VK_SHIFT));
        // A modifier may be held from the other page
        return touched.indexOfValue(key) >= 0 || isModifier(key.code) && isHeld(key.code);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        drawKeys(canvas, LEFT);
    }

    private void drawKeys(Canvas canvas, int part) {
        // Keys are read all the time, so they stay clearer than the buttons of a pad; 0 and 100 are the same
        int clear = Math.round((float) Math.sqrt(opacity * 100f));
        float gap = Math.min(0.55f * mm.x, keyWidth * 0.045f) * typing.spacing / 100;
        boolean shift = !picking && isHeld(VK_SHIFT);
        for (Key key : pages.get(page)) {
            if (style.isSplit() && key.part != part) continue;
            if (lean > 0) {
                canvas.save();
                canvas.concat(turns[key.right ? 1 : 0]);
            }
            String corner = shift ? null : key.shifted != null ? key.shifted : typing.pull ? key.pulled : null;
            // At the two sides the words lie at the outer end, as on real boards
            int side = !key.command || key.label.length() == 1 ? 0 : key.first ? -1 : key.last ? 1 : 0;
            theme.drawKey(canvas, getContext(), mm, key.area, gap, key.code, shift && key.shifted != null ? key.shifted : key.label,
                    corner, key.command, side, isDown(key), locked.contains(key.code),
                    bare ? Math.round(opacity * 0.6f) : clear, bare ? Math.max(75, clear) : clear);
            if (lean > 0) canvas.restore();
        }
    }

    /** All of it on one canvas, with each half this wide when they are at the two edges. */
    void picture(Canvas canvas, float width, float height, float half) {
        float pad = height * toolShare();
        place(style.isSplit() ? half : width, height - pad);
        canvas.translate(0, pad);
        drawKeys(canvas, LEFT);
        if (!style.isSplit()) return;
        canvas.translate(width - half, 0);
        drawKeys(canvas, RIGHT);
        if (pad == 0) return;
        placeTools(half, pad * 0.92f);
        canvas.translate(0, -pad);
        drawKeys(canvas, TOOLS);
    }

    /** Height of a row of the pad for commands, compared to a row of letters. */
    static final float TOOL = 0.9f;

    /** How much of a picture with everything on it goes to the pad for commands, above the right half. */
    float toolShare() {
        float pad = style.toolRows() * TOOL * 1.08f;
        return pad / (pad + rows());
    }

    int countKeys() {
        return pages.get(0).size();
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
        return touch(event, LEFT, 0, 0);
    }

    /** {@link MotionEvent#FLAG_CANCELED}, from Android 13 on. */
    private static final int CANCELED = 0x20;

    private boolean touch(MotionEvent event, int part, int frame, int above) {
        int index = event.getActionIndex();
        float x = event.getX(index) - frame, y = event.getY(index) - above;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                (part == RIGHT ? wing : part == TOOLS ? tools : this).getParent().requestDisallowInterceptTouchEvent(true);
            case MotionEvent.ACTION_POINTER_DOWN:
                Key hit = keyAt(x, y, part);
                if (hit == null || style.isSplit() && isBeside(hit, x, y)) break;
                press(event.getPointerId(index), hit, x, y);
                break;
            case MotionEvent.ACTION_MOVE:
                for (int i = 0; i < event.getPointerCount(); i++) {
                    pull(event.getPointerId(i), event.getY(i) - above);
                    Key over = slidTo(event.getPointerId(i), event.getX(i) - frame, event.getY(i) - above, part);
                    if (over != null) preview(over, over.label);
                }
                break;
            case MotionEvent.ACTION_POINTER_UP:
            case MotionEvent.ACTION_UP:
                pull(event.getPointerId(index), y);
                // The system took it for a palm
                if ((event.getFlags() & CANCELED) != 0) drop(event.getPointerId(index));
                lift(event.getPointerId(index), slidTo(event.getPointerId(index), x, y, part));
                break;
            case MotionEvent.ACTION_CANCEL:
                release();
                break;
        }
        return true;
    }

    /** Where the picture shows between the halves nobody aims at a key. */
    private boolean isBeside(Key key, float x, float y) {
        return key.part != TOOLS && Math.max(key.area.left - x, x - key.area.right) > 0.6f * keyWidth;
    }

    /** As on phones a finger may slide from the key that turns the page to a sign. The key it is on now, or null. */
    private Key slidTo(int pointer, float x, float y, int part) {
        Key from = touched.get(pointer);
        if (from == null || from.code != PAGE || usedWithPage) return null;
        float[] at = unturned(x, y, from.right);
        return distance(from, at[0], at[1]) < keyHeight * 0.3f ? null : keyAt(x, y, part);
    }

    private boolean canPull(Key key) {
        return typing.pull && key.pulled != null && !isHeld(VK_SHIFT) && !isHeld(VK_CTRL) && !isHeld(VK_ALT) && !isHeld(VK_LWIN);
    }

    /** Types the sign in the corner once the finger went down far enough. */
    private void pull(int pointer, float y) {
        Wait wait = waits.get(pointer);
        if (wait == null || wait.key.command || y - wait.y < Math.max(0.3f * keyHeight, 2 * mm.y)) return;
        drop(pointer);
        Key key = wait.key;
        if (key.pulledShift) listener.onKey(VK_SHIFT, true);
        listener.onKey(key.pulledCode, true);
        listener.onKey(key.pulledCode, false);
        if (key.pulledShift) listener.onKey(VK_SHIFT, false);
        learning.forget();
        preview(key, key.pulled);
        handler.postDelayed(endPreview, 250);
        refresh();
    }

    private final Runnable endPreview = () -> listener().onPreview(null, null);

    /** Forgets a finger that has not typed yet. */
    private void drop(int pointer) {
        Wait wait = waits.get(pointer);
        if (wait == null) return;
        handler.removeCallbacks(wait);
        waits.remove(pointer);
        touched.remove(pointer);
    }

    /** Keys that wait for a pull count now, so that everything arrives in the order it was typed. */
    private void hurry() {
        for (int i = waits.size() - 1; i >= 0; i--) {
            if (!waits.valueAt(i).key.command) waits.valueAt(i).run();
        }
    }

    private void press(int pointer, Key key, float x, float y) {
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
        hurry();
        if (touched.indexOfValue(key) >= 0) return;
        buzz(HapticFeedbackConstants.KEYBOARD_TAP);
        click(key.code);
        long now = SystemClock.uptimeMillis();
        boolean typing = now - typedAt < TYPING_MS && this.typing.guard;
        if (typing && (key.code < 0 || key.code == VK_CTRL || key.code == VK_ALT || key.code == VK_LWIN || key.code == VK_CAPS)) {
            // Probably the ball of the hand or a finger on its way to A
            Wait wait = new Wait(pointer, key, y);
            waits.put(pointer, wait);
            handler.postDelayed(wait, MEANT_MS);
            return;
        }
        learn(key, x, y);
        if (!key.command) typedAt = now;
        handler.removeCallbacks(endPreview);
        if (canPull(key)) {
            touched.put(pointer, key);
            Wait wait = new Wait(pointer, key, y);
            waits.put(pointer, wait);
            handler.postDelayed(wait, PULL_MS);
            usedWithPage = true;
            preview(key, key.label);
            refresh();
            return;
        }
        strike(pointer, key);
    }

    /** The key goes down on the PC. */
    private void strike(int pointer, Key key) {
        touched.put(pointer, key);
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
        preview(key, key.label);
        refresh();
    }

    /** @param over the key it slid to from the one that turns the page, or null */
    private void lift(int pointer, Key over) {
        Wait wait = waits.get(pointer);
        if (wait != null) {
            if (wait.key.command) drop(pointer);
            else wait.run();
        }
        Key key = touched.get(pointer);
        if (key == null) return;
        touched.remove(pointer);
        if (key.code == PAGE) {
            if (over != null) {
                press(pointer, over, over.area.centerX(), over.area.centerY());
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
        while (waits.size() > 0) drop(waits.keyAt(0));
        learning.forget();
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

    private void click(int code) {
        if (!typing.sound) return;
        AudioManager audio = (AudioManager) getContext().getSystemService(Context.AUDIO_SERVICE);
        audio.playSoundEffect(code == 0x20 ? AudioManager.FX_KEYPRESS_SPACEBAR : code == 0x08 ? AudioManager.FX_KEYPRESS_DELETE :
                code == 0x0D ? AudioManager.FX_KEYPRESS_RETURN : AudioManager.FX_KEYPRESS_STANDARD, 0.5f);
    }

    private void buzz(int kind) {
        if (vibrate) performHapticFeedback(kind);
    }

    @Override
    protected void onDetachedFromWindow() {
        if (!picking) release();
        if (learning.changed) listener.onLearned();
        super.onDetachedFromWindow();
    }
}

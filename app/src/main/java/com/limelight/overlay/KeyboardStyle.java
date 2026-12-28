package com.limelight.overlay;

import com.limelight.R;

/**
 * What is on the keys of the screen keyboard, how they are arranged, and which sizes that comes in.
 * <p>
 * A row is written as words: the name of a key, or several characters for a key each, with the width of all of them
 * behind ×. Without it each is as wide as a letter. At ¦ an Alice bends.
 * <p>
 * The space bar starts below X or further left everywhere, so the left thumb finds it. Own1 to Own4 to the right of it are
 * keys for shortcuts. For those who do not want them, their room makes the space bar longer.
 */
final class KeyboardStyle {
    static final int SMALL = 0, MEDIUM = 1, LARGE = 2, LARGEST = 3, LOW = 4;
    /** Height of the rows that are rarely needed, compared to the others. */
    static final float FLAT = 0.75f;

    /** For ten fingers: the wider the screen, the closer to the 19 mm of a real keyboard. */
    private static final float[] SHARE = {0.5f, 0.68f, 0.85f, 1}, LEAST = {6, 7.4f, 9, 10};

    /** Five rows with everything a PC needs, like the boards of 60 %. */
    static final KeyboardStyle PC = new KeyboardStyle("pc", R.string.ov_keys_pc, R.string.ov_keys_pc_hint, 14, 5, 0, null, new String[]{"F1-12×14"},
            new String[][]{{
                    "Esc `1234567890-=×11.7 Back×1.3",
                    "Tab QWERTYUIOP[]\\",
                    "Caps×1.5 ASDFGHJKL;' Enter×1.5",
                    "Shift×2 ZXCVBNM,./ Up Del",
                    "Ctrl Win Alt Space×4 Page×1.3 Own1×.9 Own2×.9 Own3×.9 Left Down Right"}},
            new String[][]{{
                    "Esc F1-12×11.7 Back×1.3",
                    "Tab ~!@#$%^ Home PgUp 789 /",
                    "&*()_{}| End PgDn 456 -",
                    "Shift×2 :\"<>? = Ins PrtSc 123 +",
                    "Ctrl Win Alt Space×4 Page×1.3 Own1×.9 Own2×.9 Own3×.9 0 . Enter"}});

    /** With the keys to the right of it and F1 to F12, like the boards of 75 %. */
    private static final KeyboardStyle FULL = new KeyboardStyle("full", R.string.ov_keys_full, R.string.ov_keys_full_hint, 16, 5, 1, null, null,
            new String[][]{{
                    "Esc F1-12 PrtSc Ins Del",
                    "`1234567890-= Back×2 Home",
                    "Tab×1.5 QWERTYUIOP[] \\×1.5 PgUp",
                    "Caps×1.75 ASDFGHJKL;' Enter×2.25 PgDn",
                    "Shift×2.25 ZXCVBNM,./ Shift×1.75 Up End",
                    "Ctrl×1.25 Win Alt Space×4 Page×1.3 Own1×.9 Own2×.9 Own3×.9 Menu×.75 Ctrl Left Down Right"}},
            new String[][]{{
                    "Esc F1-12 PrtSc Ins Del",
                    "`1234567890-= Back×2 Home",
                    "Tab×1.5 ~!@#$%^&*(×9.5 789 / PgUp",
                    "Caps×1.75 )_+{}|:\"<×9.25 456 Enter PgDn",
                    "Shift×2.25 >?[]\\;',×8.75 123 Up End",
                    "Ctrl×1.25 Win Alt Space×4 Page×1.3 Own1×.9 Own2×.9 Own3×.9 0 .×.75 Left Down Right"}});

    /** Four columns of each hand follow the lower arm, with a gap between the hands and a B for both. */
    static final KeyboardStyle ALICE = new KeyboardStyle("alice", R.string.ov_keys_alice, R.string.ov_keys_alice_hint, 16.2f, 5.7f, 0, null,
            new String[]{"F1-6×7.2", "F7-12×6.4 PrtSc×1.1"},
            new String[][]{{
                    "Esc×.7 `12×2.2 ¦ 3456",
                    "Tab×1.5 Q ¦ WERT",
                    "Caps×1.75 A ¦ SDFG",
                    "Shift×2.25 Z ¦ XCVB",
                    "Ctrl×1.15 Win Alt×1.1 ¦ Space×3 Page"}, {
                    "7890 ¦ -= Back×1.5",
                    "YUIO ¦ P[]\\",
                    "HJKL ¦ ;' Enter×1.75",
                    "BNM, ¦ . /×1.25 Up Shift",
                    "Own1 Own2 Own3 Own4 ¦ Del×1.25 Left Down Right"}},
            new String[][]{{
                    "Esc×.7 F1-3×2.2 ¦ F4-7",
                    "Tab×1.5 ~ ¦ !@#$",
                    "Caps×1.75 % ¦ ^&*(",
                    "Shift×2.25 ) ¦ _{}|",
                    "Ctrl×1.15 Win Alt×1.1 ¦ Space×3 Page"}, {
                    "F8-11 ¦ F12 PrtSc Back×1.5",
                    "Home 789 ¦ /+ PgUp Ins",
                    "End 456 ¦ - PgDn Enter×1.75",
                    "0 123 ¦ . =×1.25 Up Shift",
                    "Own1 Own2 Own3 Own4 ¦ Del×1.25 Left Down Right"}});

    /** A half at each edge of the screen, no wider than a thumb reaches, and the picture in between. */
    static final KeyboardStyle THUMBS = new KeyboardStyle("thumbs", R.string.ov_keys_thumbs, R.string.ov_keys_thumbs_hint, 12, 5, 0,
            new float[]{7.5f, 9, 10.5f, 12}, new String[]{"F1-6", "F7-12×5.14 PrtSc×.86"},
            new String[][]{{
                    "Esc×.86 `12345×5.14",
                    "Tab QWERT",
                    "Caps ASDFG",
                    "Shift ZXCVB",
                    "Ctrl×.8 Win×.7 Alt×.7 Space×3.8"}, {
                    "67890-=×6",
                    "YUIOP Back",
                    "HJKL; Enter",
                    "NM,./'",
                    "Own1 Own2 Page Left×.75 Down×.75 Up×.75 Right×.75"}},
            new String[][]{{
                    "Esc×.86 F1-6×5.14",
                    "Tab !@#$%",
                    "Ins ^&*()",
                    "Shift []{}\\",
                    "Ctrl×.8 Win×.7 Alt×.7 Space×3.8"}, {
                    "F7-12×5.14 PrtSc×.86",
                    "Home 789 PgUp Back",
                    "End 456 PgDn Enter",
                    "| 123 0 Del",
                    "Own1 Own2 Page Left×.75 Down×.75 Up×.75 Right×.75"}});

    /** Ten columns as on phones, with a flat row for the keys these lack. */
    static final KeyboardStyle COMPACT = new KeyboardStyle("compact", R.string.ov_keys_compact, R.string.ov_keys_compact_hint, 10, 5, 1,
            new float[]{6.5f, 8, 9.5f, 11}, new String[]{"F1-12×10"},
            new String[][]{{
                    "Esc Tab Win `- Del Left Down Up Right",
                    "1234567890",
                    "QWERTYUIOP",
                    "ASDFGHJKL'",
                    "Shift×1.5 ZXCVBNM Back×1.5",
                    "Ctrl×1.25 Alt×1.15 Space×3.7 ,.×1.6 Page×1.1 Enter×1.2"}},
            new String[][]{{
                    "Esc Tab Win Caps Home End PgUp PgDn Ins PrtSc",
                    "F1-12×10",
                    "!@#$%^&*()",
                    "~_+={}[]|\\",
                    "Shift×1.5 :;\"<>?/ Back×1.5",
                    "Ctrl×1.25 Alt×1.15 Space×3.7 ,.×1.6 Page×1.1 Enter×1.2"}});

    static final KeyboardStyle[] ALL = {PC, FULL, ALICE, THUMBS, COMPACT};

    final String id;
    final int name, hint;
    /** Keys next to each other in the whole width, and height in rows without the flat ones. */
    final float across, high;
    /** Flat rows at the top. */
    final int flat;
    /** F1 to F12 for those who want them always in sight, by halves. Null where they are anyway. */
    final String[] functions;
    /** The rows of each half, or of the whole keyboard: with letters, and with signs. */
    final String[][] letters, signs;
    /** Width of a key for hands that hold the device, in millimetres. Null for keyboards that grow with the screen. */
    private final float[] held;

    private KeyboardStyle(String id, int name, int hint, float across, float high, int flat, float[] held, String[] functions,
                          String[][] letters, String[][] signs) {
        this.id = id;
        this.name = name;
        this.hint = hint;
        this.across = across;
        this.high = high;
        this.flat = flat;
        this.held = held;
        this.functions = functions;
        this.letters = letters;
        this.signs = signs;
    }

    /** What fits when nothing was chosen: letters of a useful size on a phone held upright, a PC keyboard elsewhere. */
    static KeyboardStyle find(String id, boolean narrow) {
        for (KeyboardStyle style : ALL) {
            if (style.id.equals(id)) return style;
        }
        return narrow ? COMPACT : PC;
    }

    boolean isSplit() {
        return this == THUMBS;
    }

    /** Height in rows. */
    float rows(boolean withFunctions) {
        return high + FLAT * (flat + (withFunctions && functions != null ? 1 : 0));
    }

    /** Width and height of a letter in millimetres, on an area of this size. */
    float[] keySize(int size, float width, float height, float rows) {
        float full = width * 0.98f / across;
        int step = size == LOW ? LARGE : size;
        float wanted = held != null ? held[step] : Math.max(LEAST[step], full * SHARE[step]);
        // Upright there is room above, and narrow keys are easier to hit when they are tall
        float high = wanted * (height > width ? 1.1f : 0.8f) * (size == LOW ? 0.62f : 1);
        high = Math.min(high, height * (isSplit() ? 0.62f : 0.5f) / rows);
        return new float[]{Math.min(wanted, full), Math.max(size == LOW ? 4.6f : 5.2f, high)};
    }
}

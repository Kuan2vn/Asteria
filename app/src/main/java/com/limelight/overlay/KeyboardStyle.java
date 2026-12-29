package com.limelight.overlay;

import com.limelight.R;

/**
 * What is on the keys of the screen keyboard, how they are arranged, and which sizes that comes in.
 * <p>
 * A row is written as words: the name of a key, or several characters for a key each, with the width of all of them
 * behind ×. Without it each is as wide as a letter. "_" is room without a key, "·" the room that keeps the letters away
 * from Ctrl, Win, Enter and the like, which the user can make wider.
 * <p>
 * The space bar starts below X or further left everywhere, so the left thumb finds it. Own1 to Own4 to the right of it are
 * keys for shortcuts. For those who do not want them, their room makes the space bar longer.
 */
final class KeyboardStyle {
    static final int SMALL = 0, MEDIUM = 1, LARGE = 2, LARGEST = 3, LOW = 4;
    /** What they are for. */
    static final int TABLE = 0, HELD = 1;
    /** Height of the rows that are rarely needed, compared to the others. */
    static final float FLAT = 0.75f;

    /** For ten fingers: the wider the screen, the closer to the 19 mm of a real keyboard. */
    private static final float[] SHARE = {0.5f, 0.68f, 0.85f, 1}, LEAST = {6, 7.4f, 9, 10};
    /** Larger letters than on a real keyboard, and rows higher than a fingertip, only make the ways longer. */
    private static final float WIDEST = 19, HIGHEST = 13;

    /** The rows of a real board of 60 %, each a bit further right than the one above. */
    private static final String[][] SIXTY = {{
            "Esc · 1234567890-= · Back×2",
            "Tab×1.5 · QWERTYUIOP[] · \\×1.5",
            "Caps×1.75 · ASDFGHJKL;' · Enter×2.25",
            "Shift×2.25 · ZXCVBNM,./ · `×.75 Up Del",
            "Ctrl×1.25 Win Alt · Space×4.5 · Page×1.25 Own1 Own2 Own3 Left Down Right"}};
    private static final String[][] SIXTY_SIGNS = {{
            "Esc · F1-12 · Back×2",
            "Tab×1.5 · ~!@#$%^ Home PgUp 789 · /×.75 -×.75",
            "Caps×1.75 · &*()_{}×6.75 End PgDn 456 · Enter×1.5",
            "Shift×2.25 · |:\"<>?×6.25 Ins PrtSc 123 · +×.75 =×.75",
            "Ctrl×1.25 Win Alt · Space×4.5 · Page×1.25 Own1 Own2 Own3 0×1.5 .×.75 Screen×.75"}};
    private static final String[] SIXTY_FUNCTIONS = {"PrtSc · F1-12 · Home End"};

    /** The same cut between the hands, with a B for both. */
    private static final String[][] HALVES = {{
            "Esc×.75 `×.75 · 123456×5.75",
            "Tab×1.5 · QWERT",
            "Caps×1.75 · ASDFG",
            "Shift×2.25 · ZXCVB",
            "Ctrl×1.25 Win Alt · Space×4"}, {
            "7890-= · Back×1.25",
            "YUIOP[] · \\×.75",
            "HJKL;' · Enter×1.5",
            "BNM,./ · Up Del",
            "Page×1.25 · Own1×1.25 Own2×1.25 Own3×1.25 Left Down Right"}};
    private static final String[][] HALVES_SIGNS = {{
            "Esc×.75 ~×.75 · F1-6×5.75",
            "Tab×1.5 · !@#$%",
            "Caps×1.75 · ^&*()",
            "Shift×2.25 · _{}|+",
            "Ctrl×1.25 Win Alt · Space×4"}, {
            "F7-12 · Back×1.25",
            "Ins×.5 Home PgUp 789 · /×1.25 -",
            "End PgDn×1.25 456 · Enter×2.25",
            ":\"×1.75 PrtSc 123 · =×1.25 Del",
            "Page×1.25 · Own1 Screen×.75 0×1.75 . <>?×2.25"}};
    private static final String[] HALVES_FUNCTIONS = {"Ins×1.5 · F1-6×5.75", "F7-12×6.4 · PrtSc×1.25"};

    /** Everything a PC needs, and a gap that catches fingers on their way to Ctrl or Win. */
    static final KeyboardStyle APART = new KeyboardStyle("apart", R.string.ov_keys_apart, R.string.ov_keys_apart_hint, TABLE, 15, 0.4f, 5, 0,
            null, SIXTY_FUNCTIONS, SIXTY, SIXTY_SIGNS);

    static final KeyboardStyle PC = new KeyboardStyle("ansi", R.string.ov_keys_pc, R.string.ov_keys_pc_hint, TABLE, 15, 0, 5, 0,
            null, SIXTY_FUNCTIONS, SIXTY, SIXTY_SIGNS);

    /** Ten columns of letters in the middle, and everything else in a column at each side. */
    static final KeyboardStyle COLUMNS = new KeyboardStyle("columns", R.string.ov_keys_columns, R.string.ov_keys_columns_hint, TABLE, 13.75f, 0.5f, 5, 0,
            null, new String[]{"PrtSc×1.5 · F1-12×10.75 · Ins×1.5"},
            new String[][]{{
                    "Esc×1.5 · 1234567890 _×.75 · Back×1.5",
                    "Tab×1.5 · QWERTYUIOP _×.75 · Del×1.5",
                    "Caps×1.5 · _×.25 ASDFGHJKL; _×.5 · Enter×1.5",
                    "Shift×1.5 · _×.75 ZXCVBNM,./ · Shift×1.5",
                    "Ctrl×1.5 · Win×.85 Alt×.9 Space×3.6 Own1×1.1 Own2×1.1 Left×.8 Down×.8 Up×.8 Right×.8 · Page×1.5"}},
            new String[][]{{
                    "Esc×1.5 · F1-12×10.75 · Back×1.5",
                    "Tab×1.5 · !@#$%^×6.75 789 - · Del×1.5",
                    "Caps×1.5 · &*():\"×6.75 456 + · Enter×1.5",
                    "Shift×1.5 · <>?_×4.2 Ins×.85 PrtSc×.85 Screen×.85 123 = · Shift×1.5",
                    "Ctrl×1.5 · Win×.85 Alt×.9 Space×3.6 0×1.1 .×1.1 Home×.8 PgDn×.8 PgUp×.8 End×.8 · Page×1.5"}});

    /** The fewest keys, and letters as wide as on a real keyboard. */
    static final KeyboardStyle BIG = new KeyboardStyle("big", R.string.ov_keys_big, R.string.ov_keys_big_hint, TABLE, 12.25f, 0.3f, 4, 1,
            null, new String[]{"· F1-12×12.25 ·"},
            new String[][]{{
                    "Esc · 1234567890 · Del×1.25",
                    "Tab · QWERTYUIOP · Back×1.25",
                    "Caps×1.25 · ASDFGHJKL · Enter×2",
                    "Shift×1.75 · ZXCVBNM,. · Shift×1.5",
                    "Ctrl Win×.85 Alt×.9 · Space×4 · Page×1.1 Own1×.9 Own2×.9 Left×.65 Down×.65 Up×.65 Right×.65"}},
            new String[][]{{
                    "Esc · F1-12×10 · Del×1.25",
                    "Tab · !@#$%^ 789 . · Back×1.25",
                    "Caps×1.25 · &*():\"×5.75 456 - · Enter×1.25",
                    "Shift×1.75 · <>?×2.7 Ins×.85 PrtSc×.85 Screen×.85 123 0 · Shift×1.25",
                    "Ctrl Win×.85 Alt×.9 · Space×4 · Page×1.1 Own1×.9 Own2×.9 Home×.65 PgDn×.65 PgUp×.65 End×.65"}});

    /** With F1 to F12 and the keys to the right, like the boards of 75 %. */
    static final KeyboardStyle FULL = new KeyboardStyle("full", R.string.ov_keys_full, R.string.ov_keys_full_hint, TABLE, 16, 0.2f, 5, 1, null, null,
            new String[][]{{
                    "Esc · F1-12 · PrtSc Ins Home",
                    "` · 1234567890-= · Back×2 End",
                    "Tab×1.5 · QWERTYUIOP[] · \\×1.5 PgUp",
                    "Caps×1.75 · ASDFGHJKL;' · Enter×2.25 PgDn",
                    "Shift×2.25 · ZXCVBNM,./ · Shift×1.75 Up Del",
                    "Ctrl×1.25 Win Alt · Space×4.5 · Page×1.25 Own1 Own2 Own3 Ctrl Left Down Right"}},
            new String[][]{{
                    "Esc · F1-12 · PrtSc Ins Home",
                    "` · 1234567890-= · Back×2 End",
                    "Tab×1.5 · ~!@#$%^&*(×9 789 · /×1.5 PgUp",
                    "Caps×1.75 · )_+{}|:\"<×8.75 456 · Enter×1.5 PgDn",
                    "Shift×2.25 · >?[]\\;',×8.25 123 · .×.75 Screen×.75 Del",
                    "Ctrl×1.25 Win Alt · Space×4.5 · Page×1.25 Own1 Own2 Own3 0 Left Down Right"}});

    static final KeyboardStyle SPLIT = new KeyboardStyle("split", R.string.ov_keys_split, R.string.ov_keys_split_hint, TABLE, 15.25f, 0.2f, 5, 0,
            null, HALVES_FUNCTIONS, HALVES, HALVES_SIGNS).halves(1.5f, 0).edges(8);

    /** Both halves follow the lower arms. */
    static final KeyboardStyle ALICE = new KeyboardStyle("alice", R.string.ov_keys_alice, R.string.ov_keys_alice_hint, TABLE, 15.25f, 0.2f, 5, 0,
            null, HALVES_FUNCTIONS, HALVES, HALVES_SIGNS).halves(0.6f, 6);

    /** The first arrangement of this app: nothing but keys, so they are wide even on a phone. */
    static final KeyboardStyle DENSE = new KeyboardStyle("dense", R.string.ov_keys_dense, R.string.ov_keys_dense_hint, TABLE, 14, 0, 5, 0,
            null, new String[]{"F1-12×14"},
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
                    "Shift×2 :\"<>?=×5.25 Ins×.9 PrtSc×.9 Screen×.95 123 +",
                    "Ctrl Win Alt Space×4 Page×1.3 Own1×.9 Own2×.9 Own3×.9 0 . Enter"}});

    /**
     * A half at each edge of the screen, no wider than a thumb reaches, and the picture in between. Every letter is as wide
     * as the others, and G and V are on both sides, so each thumb gets to them. What is not for writing has a pad of its own.
     */
    static final KeyboardStyle THUMBS = new KeyboardStyle("thumbs", R.string.ov_keys_thumbs, R.string.ov_keys_thumbs_hint, HELD, 11, 0, 5, 0,
            new float[]{7.5f, 8.8f, 10, 11.5f}, new String[]{"F1-6×5.5", "F7-12×5.5"},
            new String[][]{{
                    "12345 _×.5",
                    "QWERT _×.5",
                    "_×.5 ASDFG",
                    "Shift×1.5 ZXCV",
                    "Page×1.1 Ctrl×1.1 Space×3.3"}, {
                    "_×.5 67890",
                    "_×.5 YUIOP",
                    "GHJKL _×.5",
                    "VBNM Back×1.5",
                    "Space×2 ,. Enter×1.5"}, {
                    "Esc Tab Win Alt Up Del",
                    "Own1 Own2 Own3 Left Down Right"}},
            new String[][]{{
                    "F1-6×5.5",
                    "!@#$% _×.5",
                    "_×.5 ^&*()",
                    "Shift×1.5 `-=\\",
                    "Page×1.1 Ctrl×1.1 Space×3.3"}, {
                    "F7-12×5.5",
                    "789[] _×.5",
                    "456;' _×.5",
                    "1230 Back×1.5",
                    "Space ,./ Enter×1.5"}, {
                    "Esc Tab Win Alt PgUp Ins",
                    "Screen PrtSc Caps Home PgDn End"}}).halves(0.6f, 0).edges(5.5f);

    /** Ten columns as on phones, with a flat row for the keys these lack. */
    static final KeyboardStyle COMPACT = new KeyboardStyle("compact", R.string.ov_keys_compact, R.string.ov_keys_compact_hint, HELD, 10, 0, 5, 1,
            new float[]{6.5f, 8, 9.5f, 11}, new String[]{"F1-12×10"},
            new String[][]{{
                    "Esc Tab Win `- Del Left Down Up Right",
                    "1234567890",
                    "QWERTYUIOP",
                    "ASDFGHJKL'",
                    "Shift×1.5 ZXCVBNM Back×1.5",
                    "Ctrl×1.25 Alt×1.15 Space×3.7 ,.×1.6 Page×1.1 Enter×1.2"}},
            new String[][]{{
                    "Esc Tab Win Caps×.875 Home×.875 End×.875 PgUp×.875 PgDn×.875 Ins×.875 PrtSc×.875 Screen×.875",
                    "F1-12×10",
                    "!@#$%^&*()",
                    "~_+={}[]|\\",
                    "Shift×1.5 :;\"<>?/ Back×1.5",
                    "Ctrl×1.25 Alt×1.15 Space×3.7 ,.×1.6 Page×1.1 Enter×1.2"}});

    static final KeyboardStyle[] ALL = {APART, PC, COLUMNS, BIG, FULL, SPLIT, ALICE, DENSE, THUMBS, COMPACT};

    /** Letters and the sign that a pull down on them types, where it has no key of its own. */
    static final String PULLED = "Q`W~E[R]T{Y}U\\I|O-P=H_J+K;L'M/";

    final String id;
    final int name, hint, use;
    /** Keys next to each other in the whole width without the room around the letters, and that room on each side. */
    private final float keys;
    final float apart;
    /** Height in rows without the flat ones. */
    final float high;
    /** Flat rows at the top. */
    final int flat;
    /** F1 to F12 for those who want them always in sight, by halves. Null where they are anyway. */
    final String[] functions;
    /** The rows of each half, or of the whole keyboard: with letters, and with signs. */
    final String[][] letters, signs;
    /** Width of a key for hands that hold the device, in millimetres. Null for keyboards that grow with the screen. */
    private final float[] held;
    /** Width of a half in keys when each lies at its edge of the screen. 0 for keyboards in one window. */
    float half;
    /** Room between the halves on a table, in keys, and how far they lean, in degrees. */
    float between, lean;

    private KeyboardStyle(String id, int name, int hint, int use, float keys, float apart, float high, int flat, float[] held, String[] functions,
                          String[][] letters, String[][] signs) {
        this.id = id;
        this.name = name;
        this.hint = hint;
        this.use = use;
        this.keys = keys;
        this.apart = apart;
        this.high = high;
        this.flat = flat;
        this.held = held;
        this.functions = functions;
        this.letters = letters;
        this.signs = signs;
    }

    private KeyboardStyle halves(float between, float lean) {
        this.between = between;
        this.lean = lean;
        return this;
    }

    private KeyboardStyle edges(float half) {
        this.half = half;
        return this;
    }

    /** What fits when nothing was chosen: letters of a useful size on a phone, room around them on a tablet. */
    static KeyboardStyle find(String id, boolean upright, boolean tablet) {
        for (KeyboardStyle style : ALL) {
            if (style.id.equals(id)) return style;
        }
        return tablet ? upright ? BIG : APART : upright ? COMPACT : DENSE;
    }

    /** One half at each edge of the screen. */
    boolean isSplit() {
        return half > 0;
    }

    /** The rows of the pad for commands, which can be anywhere on the screen. 0 without one. */
    int toolRows() {
        return letters.length > 2 ? letters[2].length : 0;
    }

    /** Two halves, the right one of which is laid out from its right end. */
    boolean hasHalves() {
        return between > 0;
    }

    /** Whether there is room between the letters and the other keys that can be changed; the standard one stays closed. */
    boolean canPart() {
        return apart > 0;
    }

    /** Keys next to each other in the whole width, with this much room on each side of the letters. */
    float across(float room) {
        // The leaning halves need more: their lower corners stick out
        return keys + between + (canPart() ? 2 * room : 0) + lean * 0.125f;
    }

    /** Height in rows. */
    float rows(boolean withFunctions) {
        return high + FLAT * (flat + (withFunctions && functions != null ? 1 : 0)) + lean * 0.17f;
    }

    /** The size it has until the user picks one: ten fingers need 16 mm for each key, which takes the whole width of a tablet. */
    int usualSize(boolean tablet) {
        return tablet && use == TABLE ? LARGEST : MEDIUM;
    }

    /** Width and height of a letter in millimetres, on an area of this size. */
    float[] keySize(int size, float width, float height, float across, float rows) {
        float full = width * 0.98f / across;
        int step = size == LOW ? LARGEST : size;
        float wanted = held != null ? held[step] : Math.max(LEAST[step], Math.min(WIDEST, full) * SHARE[step]);
        // Upright there is room above, and narrow keys are easier to hit when they are tall
        float high = Math.min(HIGHEST, wanted * (height > width ? 1.1f : isSplit() && use == HELD ? 0.95f : 0.8f)) * (size == LOW ? 0.65f : 1);
        high = Math.min(high, height * (isSplit() && use == HELD ? 0.62f : 0.5f) / rows);
        return new float[]{Math.min(wanted, full), Math.max(size == LOW ? 4.6f : 5.2f, high)};
    }
}

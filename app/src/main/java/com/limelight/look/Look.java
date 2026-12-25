package com.limelight.look;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;

import androidx.preference.PreferenceManager;

/** The look the user has chosen: colours, what blocks are made of, and the drawing behind the pages. */
public final class Look {
    public static final String PALETTE = "look_palette", FOLLOW = "look_follow_system", DAY = "look_day", NIGHT = "look_night",
            ACCENT = "look_accent", BLOCK = "look_block", CLEAR = "look_clear", BEND = "look_bend", DECO = "look_deco",
            MOVE = "look_move", SMOOTH = "look_sixty", STREAM = "look_stream", STREAM_GLASS = "look_stream_glass";
    /** Stored names of the kinds in {@link Block}, in the same order. */
    public static final String[] BLOCKS = {"glass", "solid", "clay", "comic", "line", "flat"};
    public static final String DEFAULT = "ngansao", DEFAULT_DAY = "hanami";

    public static Palette now = Palette.find(DEFAULT);
    static int block = Block.GLASS;
    static float clear = .6f;
    static boolean bend = true, deco = true, move = true, smooth = true;
    private static String streamGlass = "live";

    private Look() {
    }

    public static SharedPreferences preferences(Context context) {
        return PreferenceManager.getDefaultSharedPreferences(context);
    }

    /** Which scheme applies right now: the chosen one, or one by day and one by night. */
    public static String paletteId(Context context) {
        SharedPreferences prefs = preferences(context);
        if (!prefs.getBoolean(FOLLOW, false)) return prefs.getString(PALETTE, DEFAULT);
        // The app may force a mode on its own resources, the system does not
        int mode = android.content.res.Resources.getSystem().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return mode == Configuration.UI_MODE_NIGHT_YES ? prefs.getString(NIGHT, DEFAULT) : prefs.getString(DAY, DEFAULT_DAY);
    }

    /** The preference a newly picked scheme belongs to. */
    public static String slot(Context context, Palette palette) {
        return !preferences(context).getBoolean(FOLLOW, false) ? PALETTE : palette.light ? DAY : NIGHT;
    }

    /** A screen that shows a stream. Its menus can keep dark colours. */
    public interface OnStream {
        /** Null when the picture is somewhere else. */
        SurfaceView streamPicture();
    }

    public static void load(Context context) {
        boolean stream = com.limelight.overlay.Ui.screen(context) instanceof OnStream;
        SharedPreferences prefs = preferences(context);
        Palette palette = Palette.find(paletteId(context));
        if (stream && palette.light && prefs.getString(STREAM, "same").equals("dark")) {
            palette = Palette.find(prefs.getString(NIGHT, DEFAULT));
        }
        String accent = prefs.getString(ACCENT, "");
        if (accent.matches("[0-9a-f]{6}")) palette = palette.withAccent(Integer.parseInt(accent, 16));
        now = palette;
        block = Math.max(0, java.util.Arrays.asList(BLOCKS).indexOf(prefs.getString(BLOCK, BLOCKS[0])));
        clear = prefs.getInt(CLEAR, 60) / 100f;
        bend = prefs.getBoolean(BEND, true);
        deco = prefs.getBoolean(DECO, true);
        move = prefs.getBoolean(MOVE, true);
        smooth = prefs.getBoolean(SMOOTH, false);
        streamGlass = prefs.getString(STREAM_GLASS, "live");
        com.limelight.overlay.Ui.useLook();
    }

    /** Changes with anything that needs views to be built anew. */
    public static String signature(Context context) {
        StringBuilder text = new StringBuilder(paletteId(context));
        for (String key : new String[]{ACCENT, BLOCK, CLEAR, BEND, DECO, MOVE, SMOOTH}) text.append('|').append(preferences(context).getAll().get(key));
        return text.toString();
    }

    public static int kind() {
        return block;
    }

    /** Gives back the memory of pages that are out of sight, for as long as they are. */
    public static void rest() {
        Backdrop.release();
    }

    static boolean wantsCopies() {
        return block == Block.GLASS && !streamGlass.equals("off");
    }

    /** Milliseconds between two pictures of the stream behind glass, 0 for a single one. */
    public static int streamGlassPause() {
        return streamGlass.equals("live") ? 100 : 0;
    }

    static int ripple() {
        return Oklch.alpha(now.light ? now.fill : 0xFFFFFF, now.light ? .22 : .2);
    }

    public static int mix(int a, int b, double share) {
        return Oklch.mix(a, b, share);
    }

    public static int alpha(int color, double alpha) {
        return Oklch.alpha(color, alpha);
    }

    /** Before super.onCreate, so that dialogs and fields of the system are light on light schemes. */
    public static void prepare(Activity activity, int dark, int light) {
        load(activity);
        activity.setTheme(now.light ? light : dark);
    }

    /** After setContentView: puts the drawing behind everything and colours the bars of the system. */
    public static void dress(Activity activity) {
        load(activity);
        Window window = activity.getWindow();
        window.setBackgroundDrawable(new ColorDrawable(now.ground));
        window.setStatusBarColor(0);
        window.setNavigationBarColor(0);
        if (Build.VERSION.SDK_INT >= 29) {
            window.setNavigationBarContrastEnforced(false);
            window.setStatusBarContrastEnforced(false);
        }
        dressBars(window);
        DRESSED.put(activity, signature(activity));
        ViewGroup content = activity.findViewById(android.R.id.content);
        if (!(content.getChildAt(0) instanceof Backdrop)) {
            content.addView(new Backdrop(activity), 0, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        ((Backdrop) content.getChildAt(0)).refresh();
        makeRoom(content);
    }

    private static final java.util.Map<Activity, String> DRESSED = new java.util.WeakHashMap<>();

    /** Builds a page anew when the look has changed since it was dressed, for example in the settings. */
    public static boolean renew(Activity activity) {
        load(activity);
        String before = DRESSED.get(activity);
        if (before == null || before.equals(signature(activity))) return false;
        activity.recreate();
        return true;
    }

    /** What the pages keep free by themselves, before the bars of the system are added. */
    private static final java.util.Map<View, int[]> OWN_PADDING = new java.util.WeakHashMap<>();

    /** The drawing goes to the edges of the screen; what is on it stays clear of bars, cutouts and the keyboard. */
    private static void makeRoom(ViewGroup content) {
        content.setPadding(0, 0, 0, 0);
        float density = content.getResources().getDisplayMetrics().density;
        android.app.UiModeManager modes = (android.app.UiModeManager) content.getContext().getSystemService(Context.UI_MODE_SERVICE);
        // Televisions may cut off the edges
        int edge = modes.getCurrentModeType() == Configuration.UI_MODE_TYPE_TELEVISION ? Math.round(15 * density) : 0;
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(content, (view, insets) -> {
            androidx.core.graphics.Insets bars = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.statusBars()
                    | androidx.core.view.WindowInsetsCompat.Type.displayCutout() | androidx.core.view.WindowInsetsCompat.Type.tappableElement());
            int keyboard = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.ime()).bottom;
            for (int i = 0; i < content.getChildCount(); i++) {
                View child = content.getChildAt(i);
                if (child instanceof Backdrop) continue;
                int[] own = OWN_PADDING.get(child);
                if (own == null) {
                    own = new int[]{child.getPaddingLeft(), child.getPaddingTop(), child.getPaddingRight(), child.getPaddingBottom()};
                    OWN_PADDING.put(child, own);
                }
                child.setPadding(own[0] + Math.max(edge, bars.left), own[1] + Math.max(edge, bars.top),
                        own[2] + Math.max(edge, bars.right), own[3] + Math.max(edge, Math.max(bars.bottom, keyboard)));
            }
            return insets;
        });
        androidx.core.view.ViewCompat.requestApplyInsets(content);
    }

    @SuppressWarnings("deprecation")
    private static void dressBars(Window window) {
        View decor = window.getDecorView();
        int flags = decor.getSystemUiVisibility() | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
        int light = (Build.VERSION.SDK_INT >= 23 ? View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR : 0) | (Build.VERSION.SDK_INT >= 26 ? View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR : 0);
        decor.setSystemUiVisibility(now.light ? flags | light : flags & ~light);
        // Newer systems only listen to this one for the navigation bar
        androidx.core.view.WindowInsetsControllerCompat bars = androidx.core.view.WindowCompat.getInsetsController(window, decor);
        bars.setAppearanceLightStatusBars(now.light);
        bars.setAppearanceLightNavigationBars(now.light);
    }

    /** Gives a plain dialog of the system the card of the scheme. */
    public static void dress(Dialog dialog) {
        Window window = dialog.getWindow();
        if (window == null) return;
        // Not the decor view: asking for it would build the window too early
        float density = dialog.getContext().getResources().getDisplayMetrics().density;
        window.setBackgroundDrawable(new android.graphics.drawable.InsetDrawable(
                Block.round(now.card, Block.corner(Block.FLOAT) * density), Math.round(18 * density)));
    }
}

package com.limelight.overlay;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.RectF;
import android.text.SpannableStringBuilder;
import android.text.style.ForegroundColorSpan;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import com.limelight.Game;
import com.limelight.R;
import com.limelight.look.Block;
import com.limelight.look.Look;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Explains a layout: a large picture, and for each button what every gesture presses and what that does in the game. */
@SuppressLint("ViewConstructor")
final class LayoutGuide extends LinearLayout {
    /** What the buttons do in a game by default, as "RT=fire|LT=aim". The names are those of {@link InputCodes#chord}. */
    private static final Object[][] USES = {
            {"Call of Duty: WWII", R.string.ov_uses_cod}, {"Resident Evil Village", R.string.ov_uses_village}, {"Control", R.string.ov_uses_control},
            {"The Last of Us", R.string.ov_uses_tlou}, {"Hitman", R.string.ov_uses_hitman}, {"GTA V", R.string.ov_uses_gta},
            {"Red Dead Redemption 2", R.string.ov_uses_rdr}, {"Elden Ring", R.string.ov_uses_elden}, {"Sekiro", R.string.ov_uses_sekiro},
            {"God of War Ragnarök", R.string.ov_uses_gow}, {"The Witcher 3", R.string.ov_uses_witcher}, {"Batman: Arkham Knight", R.string.ov_uses_batman},
            {"Yakuza 0", R.string.ov_uses_yakuza}, {"Control Resonant", R.string.ov_uses_resonant}, {"Marvel's Spider-Man 2", R.string.ov_uses_spider},
            {"Stellar Blade", R.string.ov_uses_stellar}, {"Devil May Cry 5", R.string.ov_uses_dmc}, {"Phantom Blade Zero", R.string.ov_uses_phantom},
            {"Hogwarts Legacy", R.string.ov_uses_hogwarts}, {"Persona 5 Royal", R.string.ov_uses_persona5}, {"Persona 3 Reload", R.string.ov_uses_persona3},
            {"Baldur's Gate 3", R.string.ov_uses_baldur}, {"Forza Horizon 5", R.string.ov_uses_forza}, {"Mortal Kombat 11", R.string.ov_uses_kombat}};

    private final OverlayManager manager;
    private final Ui ui;
    private final OverlayLayout layout;
    private final LayoutPreview picture;
    private final LinearLayout list;
    private final ScrollView scroll;
    private final Map<OverlayItem, View> rows = new HashMap<>();
    /** What the preset is made for, or which buttons were exchanged. */
    private final LinearLayout about;
    private final LayoutPresets.Preset preset;
    private final boolean own;
    private final Runnable before;
    private OverlayItem marked;
    private String game;

    /** The layout in use, to look up or exchange its buttons. */
    static void ofActive(OverlayManager manager, Runnable before) {
        OverlayLayout layout = manager.store.active();
        manager.openLayer(new LayoutGuide(manager, layout, LayoutPresets.named(manager.ui, layout.name), null, before));
    }

    /**
     * @param use takes the layout, or null when it is one of the player's own
     * @param before called before the layout is changed, or null
     */
    @SuppressLint("ClickableViewAccessibility")
    LayoutGuide(OverlayManager manager, OverlayLayout layout, LayoutPresets.Preset preset, Runnable use, Runnable before) {
        super(manager.ui.context);
        this.preset = preset;
        this.before = before;
        own = use == null;
        this.manager = manager;
        this.layout = layout;
        ui = manager.ui;
        setOrientation(VERTICAL);
        setBackgroundColor(0xFF14161B);
        setClickable(true);
        setPadding(ui.dp(12), ui.dp(6), ui.dp(12), 0);

        LinearLayout top = ui.row();
        ImageView back = ui.iconButton(R.drawable.ic_ov_close, ui.string(R.string.ov_close), Ui.HINT, () -> manager.closeLayer(this));
        back.setPadding(ui.dp(10), ui.dp(10), ui.dp(10), ui.dp(10));
        top.addView(back, new LayoutParams(ui.dp(42), ui.dp(42)));
        LayoutParams title = new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        title.leftMargin = ui.dp(6);
        top.addView(ui.text(layout.name, 17, Ui.TEXT), title);
        if (use != null) {
            top.addView(ui.button(R.drawable.ic_ov_check, ui.string(R.string.ov_guide_use), true, () -> {
                manager.closeLayer(this);
                use.run();
            }));
        }
        addView(top);

        boolean wide = manager.areaWidthMm() > manager.areaHeightMm();
        LinearLayout side = ui.column();
        about = ui.column();
        picture = new LayoutPreview(manager, layout);
        picture.setContentDescription(layout.name);
        picture.setOnTouchListener((v, event) -> {
            OverlayItem hit = picture.itemAt(event.getX(), event.getY());
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN && hit != null) mark(hit, true);
            return true;
        });
        side.addView(picture, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        list = ui.column();
        list.setPadding(0, 0, 0, ui.dp(12));
        scroll = new ScrollView(ui.context);
        scroll.addView(list);

        String[] games = gamesOf(preset);
        int chosen = preset == null || games.length == 0 ? -1 : java.util.Arrays.asList(games).indexOf(preset.gameOf(manager.activity.getIntent().getStringExtra(Game.EXTRA_APP_NAME)));
        if (games.length > 0) {
            side.addView(ui.choices(games, Math.max(0, chosen), index -> show(games[index])));
            side.addView(ui.note(ui.string(R.string.ov_guide_games)));
        }
        side.addView(about);
        side.addView(ui.note(ui.string(R.string.ov_guide_hint)));
        LinearLayout body = wide ? ui.row() : ui.column();
        if (wide) {
            ScrollView left = new ScrollView(ui.context);
            left.setVerticalScrollBarEnabled(false);
            left.addView(side);
            body.addView(left, new LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1));
            LayoutParams right = new LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1);
            right.leftMargin = ui.dp(14);
            body.addView(scroll, right);
        } else {
            body.addView(side);
            body.addView(scroll, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        }
        LayoutParams rest = new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1);
        rest.topMargin = ui.dp(4);
        addView(body, rest);
        show(games.length == 0 ? null : games[Math.max(0, chosen)]);
    }

    /** The games of a preset whose buttons are known. */
    private static String[] gamesOf(LayoutPresets.Preset preset) {
        List<String> games = new ArrayList<>();
        if (preset == null) return new String[0];
        // Made for any shooter, so one of them stands for all
        if (preset.template == OverlayLayout.LEFT_AIM || preset.template == OverlayLayout.CLAW) return new String[]{(String) USES[0][0]};
        for (String game : preset.games) {
            if (usesOf(LayoutPresets.Preset.shown(game)) != 0) games.add(LayoutPresets.Preset.shown(game));
        }
        return games.toArray(new String[0]);
    }

    static int usesOf(String game) {
        for (Object[] uses : USES) {
            if (uses[0].equals(game)) return (int) uses[1];
        }
        return 0;
    }

    static Map<String, String> parse(String text) {
        Map<String, String> uses = new HashMap<>();
        for (String use : text.split("\\|")) {
            int at = use.indexOf('=');
            if (at > 0) uses.put(use.substring(0, at).trim(), use.substring(at + 1).trim());
        }
        return uses;
    }

    private void show(String game) {
        this.game = game;
        Map<String, String> uses = game == null ? new HashMap<>() : parse(ui.string(usesOf(game)));
        String changes = changes(ui, layout);
        about.removeAllViews();
        if (changes != null) {
            about.addView(ui.text(changes, 14, Ui.ACCENT), ui.spaced(4, 4, 0, 4));
            about.addView(ui.button(R.drawable.ic_ov_reset, ui.string(R.string.ov_swap_reset), false, () -> change(layout::unswap)), ui.spaced(0, 0, 0, 4));
        } else if (preset != null) {
            about.addView(ui.note(ui.string(preset.hint)));
        }
        // The game knows what the buttons of the preset do, and that has moved along with them
        OverlayLayout preset = layout.copy();
        preset.unswap();
        list.removeAllViews();
        rows.clear();
        List<RectF> places = layout.places(manager.area(false));
        float width = manager.area(false).width;
        int[] sides = {R.string.ov_guide_left, R.string.ov_guide_right, R.string.ov_guide_middle};
        for (int side = 0; side < 3; side++) {
            boolean first = true;
            for (int i = 0; i < places.size(); i++) {
                float x = places.get(i).centerX() / width;
                if (side != (x < 0.4f ? 0 : x > 0.6f ? 1 : 2)) continue;
                if (first) list.addView(ui.heading(ui.string(sides[side])));
                first = false;
                OverlayItem item = layout.items.get(i);
                List<String[]> lines = lines(ui.context, item, uses), was = lines(ui.context, preset.items.get(i), uses);
                for (int k = 0; k < lines.size(); k++) lines.get(k)[2] = was.get(k)[2];
                String camera = item.camera(layout);
                if (!camera.equals(OverlayItem.TILT)) lines.add(new String[]{"", ui.string(camera.equals(OverlayItem.SWIPE) ? R.string.ov_guide_swipe : R.string.ov_guide_mouse), ""});
                View row = row(item, lines, uses);
                rows.put(item, row);
                list.addView(row);
            }
        }
        if (places.isEmpty()) list.addView(ui.note(ui.string(R.string.ov_layout_empty_hint)));
        if (marked != null) mark(marked, false);
    }

    /** "A ↔ B, X → Y", or null. */
    static String changes(Ui ui, OverlayLayout layout) {
        StringBuilder text = new StringBuilder();
        for (Map.Entry<Integer, Integer> now : layout.swapped.entrySet()) {
            int from = now.getKey(), to = now.getValue();
            boolean both = layout.original(from) == to;
            if (both && from > to) continue;
            if (text.length() > 0) text.append(", ");
            text.append(InputCodes.label(ui.context, from)).append(both ? " ↔ " : " → ").append(InputCodes.label(ui.context, to));
        }
        return text.length() == 0 ? null : ui.context.getString(R.string.ov_swapped, text);
    }

    private void change(Runnable change) {
        if (before != null) before.run();
        change.run();
        if (own) {
            manager.store.save();
            if (layout == manager.store.active()) manager.useLayout(manager.store.activeIndex());
        }
        picture.renew();
        show(game);
    }

    /** The button a player may have changed in the game, or 0. A stick has one beyond its rim. */
    private static int swappable(OverlayItem item) {
        OverlayItem pressing = item.type.equals(OverlayItem.STICK) ? item.more.get(OverlayItem.RIM) : item;
        int code = pressing == null ? 0 : pressing.singleCode();
        return code >= InputCodes.PAD_A && code <= InputCodes.PAD_R3 ? code : 0;
    }

    private String withUse(int code, Map<String, String> uses) {
        String use = uses.get(InputCodes.label(ui.context, layout.original(code)));
        return InputCodes.label(ui.context, code) + (use == null ? "" : " · " + use);
    }

    private void askSwap(int code, Map<String, String> uses) {
        String[] names = new String[InputCodes.PAD_R3 - InputCodes.PAD_A + 1];
        for (int i = 0; i < names.length; i++) names[i] = withUse(InputCodes.PAD_A + i, uses);
        ui.pick(ui.context.getString(R.string.ov_swap_title, withUse(code, uses)), ui.string(R.string.ov_swap_hint), names, code - InputCodes.PAD_A, picked -> {
            if (InputCodes.PAD_A + picked != code) change(() -> layout.swap(code, InputCodes.PAD_A + picked));
        });
    }

    private View row(OverlayItem item, List<String[]> lines, Map<String, String> uses) {
        LinearLayout row = ui.row();
        row.setPadding(ui.dp(6), ui.dp(6), ui.dp(6), ui.dp(6));
        LayoutSheets.Sample sample = LayoutSheets.sample(manager, layout, item);
        LayoutParams small = new LayoutParams(ui.dp(66), ui.dp(44));
        small.rightMargin = ui.dp(12);
        row.addView(sample, small);
        LinearLayout words = ui.column();
        for (int i = 0; i < lines.size(); i++) {
            String[] line = lines.get(i);
            SpannableStringBuilder text = new SpannableStringBuilder();
            if (!line[0].isEmpty()) append(text, line[0] + ":  ", Ui.HINT);
            append(text, line[1], Ui.TEXT);
            if (!line[2].isEmpty()) append(text, "  " + line[2], Ui.ACCENT);
            android.widget.TextView view = ui.text("", i == 0 ? 15 : 13, Ui.TEXT);
            view.setText(text);
            words.addView(view);
        }
        row.addView(words, new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        int code = swappable(item);
        if (code != 0) {
            ImageView swap = ui.iconButton(R.drawable.ic_ov_swap, ui.string(R.string.ov_swap) + " " + InputCodes.label(ui.context, code), Ui.ACCENT, () -> askSwap(code, uses));
            swap.setPadding(ui.dp(10), ui.dp(10), ui.dp(10), ui.dp(10));
            row.addView(swap, new LayoutParams(ui.dp(44), ui.dp(44)));
        }
        row.setOnClickListener(v -> mark(item, false));
        row.setBackground(Block.touch(row, 12));
        return row;
    }

    private static void append(SpannableStringBuilder text, String part, int color) {
        int from = text.length();
        text.append(part);
        text.setSpan(new ForegroundColorSpan(color), from, text.length(), 0);
    }

    private void mark(OverlayItem item, boolean goThere) {
        View before = rows.get(marked), row = rows.get(item);
        if (before != null) before.setBackground(Block.touch(before, 12));
        marked = item;
        picture.mark(item);
        if (row == null) return;
        row.setBackground(Ui.round(Look.alpha(Ui.ACCENT, .2), ui.dp(12)));
        if (goThere) scroll.smoothScrollTo(0, Math.max(0, row.getTop() - ui.dp(40)));
    }

    /** What one button does: gesture, what it presses and what that is for. The first line is the plain press or pull. */
    static List<String[]> lines(Context context, OverlayItem item, Map<String, String> uses) {
        List<String[]> lines = new ArrayList<>();
        if (item.type.equals(OverlayItem.DPAD)) {
            lines.add(new String[]{"", item.title(context), use(uses, "D-pad", "")});
            return lines;
        }
        if (item.type.equals(OverlayItem.STICK)) {
            lines.add(new String[]{"", item.title(context), pulling(context, item.target, uses)});
            if (item.free) lines.add(new String[]{context.getString(R.string.ov_guide_pull), context.getString(item.isZone() ? R.string.ov_guide_anywhere : R.string.ov_guide_far), ""});
            int[] names = {R.string.ov_on_tap, R.string.ov_on_twice, R.string.ov_on_rest, R.string.ov_on_rim};
            String[] gestures = {OverlayItem.TAP, OverlayItem.TWICE, OverlayItem.HOLD, OverlayItem.RIM};
            for (int i = 0; i < 4; i++) add(lines, context, names[i], item.more.get(gestures[i]), "", uses);
            return lines;
        }
        lines.add(new String[]{"", keys(context, item), use(uses, keys(context, item), item.singleCode() == InputCodes.PAD_START ? "menu" : "")});
        if (item.toggle) lines.add(new String[]{"", context.getString(item.isMacro() || item.repeat ? R.string.ov_loop_toggle : R.string.ov_hold_toggle), ""});
        else if (item.repeat) lines.add(new String[]{"", context.getString(item.isMacro() ? R.string.ov_loop_held : R.string.ov_repeat), ""});
        add(lines, context, R.string.ov_on_hold, item.more.get(OverlayItem.HOLD), "", uses);
        if (item.drag.equals(OverlayItem.WAYS)) {
            int[] names = {R.string.ov_on_up, R.string.ov_on_down, R.string.ov_on_left, R.string.ov_on_right};
            for (int i = 0; i < 4; i++) add(lines, context, names[i], item.more.get(OverlayItem.WAY[i]), item.alone ? "" : keys(context, item), uses);
        } else if (!item.drag.isEmpty()) {
            int name = item.drag.equals(OverlayItem.PAD_LEFT) ? R.string.ov_left_stick : item.drag.equals(OverlayItem.PAD_RIGHT) ? R.string.ov_right_stick : R.string.ov_tab_mouse_only;
            lines.add(new String[]{context.getString(R.string.ov_drag), context.getString(R.string.ov_guide_still, context.getString(name), keys(context, item)), pulling(context, item.drag, uses)});
        }
        return lines;
    }

    private static void add(List<String[]> lines, Context context, int gesture, OverlayItem action, String with, Map<String, String> uses) {
        if (action == null) return;
        String keys = keys(context, action), all = with.isEmpty() ? keys : with + "+" + keys;
        String use = use(uses, all, with.isEmpty() ? "" : use(uses, with + "+*", ""));
        String how = action.repeat ? " (" + context.getString(R.string.ov_guide_again) + ")" : "";
        lines.add(new String[]{context.getString(gesture), all + how, use});
    }

    private static String pulling(Context context, String target, Map<String, String> uses) {
        if (target.equals(OverlayItem.PAD_RIGHT)) return use(uses, "R", context.getString(R.string.ov_guide_camera));
        if (target.equals(OverlayItem.PAD_LEFT) || target.equals(OverlayItem.WASD)) return use(uses, "L", context.getString(R.string.ov_guide_move));
        return "";
    }

    private static String use(Map<String, String> uses, String keys, String otherwise) {
        String use = uses.get(keys);
        return use == null ? otherwise : use;
    }

    /** The keys of a button in the order they are pressed, whatever its name says. */
    private static String keys(Context context, OverlayItem item) {
        StringBuilder text = new StringBuilder();
        for (OverlayItem.Step step : item.steps) {
            if (text.length() > 0) text.append(" → ");
            text.append(step.wait > 0 ? context.getString(R.string.ov_wait_ms, step.wait) : InputCodes.chord(context, step.codes));
        }
        return text.toString();
    }
}

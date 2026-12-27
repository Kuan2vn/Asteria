package com.limelight.overlay;

import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.Space;

import com.limelight.Game;
import com.limelight.LimeLog;
import com.limelight.R;
import com.limelight.look.Block;
import com.limelight.overlay.LayoutPresets.Preset;

import org.json.JSONException;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** All presets on one page: by kind, or by the name of a game. */
final class LayoutGallery {
    private static final int ALL = 0, BY_GAME = 1;

    private final OverlayManager manager;
    private final Ui ui;
    private final LinearLayout list;
    private final Runnable picked;
    private final boolean twoColumns;

    private LayoutGallery(OverlayManager manager, Runnable changed) {
        this.manager = manager;
        String title = manager.ui.context.getString(R.string.ov_all_presets, LayoutPresets.ALL.length);
        Sheet sheet = manager.openSheet(title, Gravity.CENTER);
        ui = manager.ui;
        picked = () -> {
            manager.closeLayer(sheet);
            changed.run();
        };
        twoColumns = sheet.widen() >= 640;
        list = ui.column();
        String[] names = new String[2 + LayoutPresets.GROUPS.length];
        names[ALL] = ui.string(R.string.ov_group_all);
        names[BY_GAME] = ui.string(R.string.ov_group_by_game);
        for (int i = 0; i < LayoutPresets.GROUPS.length; i++) names[2 + i] = ui.string(LayoutPresets.GROUPS[i]);
        sheet.content.addView(ui.choices(names, ALL, this::show));
        sheet.content.addView(list);
        show(ALL);
    }

    static void open(OverlayManager manager, Runnable changed) {
        new LayoutGallery(manager, changed);
    }

    /** The preset for the app that is streamed now, or null. */
    static Preset fitting(OverlayManager manager) {
        return LayoutPresets.forApp(manager.activity.getIntent().getStringExtra(Game.EXTRA_APP_NAME));
    }

    private void show(int page) {
        list.removeAllViews();
        if (page == BY_GAME) {
            showGames(null, null);
            return;
        }
        for (int group = 0; group < LayoutPresets.GROUPS.length; group++) {
            if (page != ALL && page != 2 + group) continue;
            if (page == ALL) list.addView(ui.heading(ui.string(LayoutPresets.GROUPS[group])));
            LinearLayout row = null;
            for (Preset preset : LayoutPresets.ALL) {
                if (preset.group != group) continue;
                if (row == null || !twoColumns || row.getChildCount() == 2) {
                    row = ui.row();
                    list.addView(row, below());
                }
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1);
                params.leftMargin = row.getChildCount() > 0 ? ui.dp(8) : 0;
                row.addView(card(manager, preset, picked), params);
            }
            // The last one is as wide as the others. A row takes its height from its children only when all of them fill it.
            if (row != null && twoColumns && row.getChildCount() == 1) {
                LinearLayout.LayoutParams empty = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1);
                empty.leftMargin = ui.dp(8);
                row.addView(new Space(ui.context), empty);
            }
        }
    }

    private void showGames(String chosen, Preset fitting) {
        list.removeAllViews();
        if (fitting != null) list.addView(card(manager, fitting, picked), below());
        else list.addView(ui.note(ui.string(R.string.ov_by_game_hint)));
        List<String> games = new ArrayList<>();
        for (Preset preset : LayoutPresets.ALL) {
            for (String game : preset.games) games.add(Preset.shown(game));
        }
        Collections.sort(games, String.CASE_INSENSITIVE_ORDER);
        Ui.Flow flow = new Ui.Flow(ui.context, ui.dp(8));
        for (String game : games) {
            flow.addView(ui.button(0, game, game.equals(chosen), () -> {
                for (Preset preset : LayoutPresets.ALL) {
                    for (String other : preset.games) {
                        if (Preset.shown(other).equals(game)) showGames(game, preset);
                    }
                }
            }));
        }
        list.addView(flow, below());
    }

    private LinearLayout.LayoutParams below() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = ui.dp(8);
        return params;
    }

    /** Picture, name, games and what is special. A tap takes the layout. */
    static View card(OverlayManager manager, Preset preset, Runnable picked) {
        Ui ui = manager.ui;
        OverlayLayout layout = OverlayLayout.create(preset.template, ui.string(preset.name), manager.screen().width / manager.mm.x, manager.screen().height / manager.mm.y);
        // A new layout looks like the one before it
        layout.theme = manager.store.active().theme;
        layout.opacity = manager.store.active().opacity;
        LinearLayout row = ui.row();
        row.setGravity(Gravity.TOP);
        row.setPadding(ui.dp(6), ui.dp(6), ui.dp(8), ui.dp(6));
        row.addView(new LayoutPreview(manager, layout), new LinearLayout.LayoutParams(ui.dp(150), ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout words = ui.column();
        LinearLayout title = ui.row();
        title.addView(ui.text(layout.name, 15, Ui.TEXT), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        Runnable take = () -> {
            use(manager, layout);
            picked.run();
        };
        android.widget.ImageView info = ui.iconButton(R.drawable.ic_ov_info, ui.string(R.string.ov_guide) + " " + layout.name, Ui.ACCENT, () ->
                manager.openLayer(new LayoutGuide(manager, layout, preset, take)));
        info.setPadding(ui.dp(9), ui.dp(9), ui.dp(9), ui.dp(9));
        title.addView(info, new LinearLayout.LayoutParams(ui.dp(40), ui.dp(40)));
        words.addView(title);
        StringBuilder games = new StringBuilder();
        for (String game : preset.games) games.append(games.length() == 0 ? "" : " · ").append(Preset.shown(game));
        if (games.length() > 0) words.addView(ui.text(games.toString(), 12, Ui.ACCENT));
        words.addView(ui.text(ui.string(preset.hint), 12, Ui.HINT));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        params.leftMargin = ui.dp(12);
        row.addView(words, params);
        row.setContentDescription(layout.name + ", " + games);
        row.setBackground(Block.pressable(row, Block.TILE, 14, 0));
        row.setOnClickListener(v -> take.run());
        ui.ring(row, ui.dp(14));
        return row;
    }

    /** One that was taken before and never changed is shown again instead of piling up copies. */
    private static void use(OverlayManager manager, OverlayLayout layout) {
        OverlayStore store = manager.store;
        for (int i = 0; i < store.layouts.size(); i++) {
            if (isSame(store.layouts.get(i), layout)) {
                manager.useLayout(i);
                return;
            }
        }
        store.add(layout);
        manager.useLayout(store.activeIndex());
    }

    static boolean isSame(OverlayLayout a, OverlayLayout b) {
        try {
            return a.items.size() == b.items.size() && a.toJson().getJSONArray("items").toString().equals(b.toJson().getJSONArray("items").toString());
        } catch (JSONException e) {
            LimeLog.warning("Could not compare the layouts: " + e);
            return false;
        }
    }
}

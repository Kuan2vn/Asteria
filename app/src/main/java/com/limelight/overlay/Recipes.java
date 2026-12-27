package com.limelight.overlay;

import static com.limelight.overlay.InputCodes.*;
import static com.limelight.overlay.OverlayItem.*;

import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import com.limelight.R;

/** Shows how one button does several things: each way with an example that can be tried at once. */
final class Recipes {
    interface OnPick {
        /** @param onto whether the selected button gets it too, instead of a new one */
        void pick(OverlayItem sample, boolean onto);
    }

    private Recipes() {
    }

    static void open(OverlayManager manager, OverlayItem selected, Runnable zones, OnPick pick) {
        Ui ui = manager.ui;
        Sheet sheet = manager.openSheet(ui.string(R.string.ov_recipes_title), Gravity.CENTER);
        ui = manager.ui;
        boolean wide = sheet.widen() >= 640;
        LinearLayout list = sheet.content;
        list.addView(ui.note(ui.string(R.string.ov_recipes_hint)));

        OverlayItem quarter = OverlayItem.button(PAD_DOWN).label("↓↘→+X");
        quarter.steps.add(new Step(PAD_DOWN, InputCodes.PAD_RIGHT));
        quarter.steps.add(new Step(InputCodes.PAD_RIGHT, PAD_X));
        OverlayItem locked = OverlayItem.button(PAD_LT);
        locked.toggle = true;
        OverlayItem slow = OverlayItem.button(PAD_LT).drag(OverlayItem.PAD_RIGHT);
        slow.gain = 70;
        Object[][] recipes = {
                {R.string.ov_recipe_fire, R.string.ov_recipe_fire_how, OverlayItem.button(PAD_RT).drag(OverlayItem.PAD_RIGHT), true},
                {R.string.ov_recipe_aim, R.string.ov_recipe_aim_how, slow, true},
                {R.string.ov_recipe_hold, R.string.ov_recipe_hold_how, OverlayItem.button(PAD_X).on(HOLD, PAD_Y), true},
                {R.string.ov_recipe_ways, R.string.ov_recipe_ways_how, OverlayItem.button(PAD_LB).faceWays(), true},
                {R.string.ov_recipe_both, R.string.ov_recipe_both_how, OverlayItem.button(PAD_LB, PAD_RB), false},
                {R.string.ov_recipe_macro, R.string.ov_recipe_macro_how, quarter, false},
                {R.string.ov_recipe_again, R.string.ov_recipe_again_how, OverlayItem.button(PAD_A).repeat(), true},
                {R.string.ov_recipe_lock, R.string.ov_recipe_lock_how, locked, true},
                {R.string.ov_recipe_rim, R.string.ov_recipe_rim_how, OverlayItem.control(STICK, OverlayItem.PAD_LEFT).on(RIM, PAD_L3), true},
                {R.string.ov_recipe_zone, R.string.ov_recipe_zone_how, OverlayItem.zone(OverlayItem.PAD_RIGHT), false}};
        LinearLayout row = null;
        for (Object[] recipe : recipes) {
            if (row == null || !wide || row.getChildCount() == 2) {
                row = ui.row();
                row.setGravity(Gravity.TOP);
                list.addView(row, ui.spaced(0, 8, 0, 0));
                row.getLayoutParams().width = ViewGroup.LayoutParams.MATCH_PARENT;
            }
            OverlayItem sample = (OverlayItem) recipe[2];
            boolean onto = (boolean) recipe[3] && selected != null && selected.type.equals(sample.type) && !selected.isMacro();
            LinearLayout card = ui.row();
            card.setGravity(Gravity.TOP);
            card.setPadding(0, ui.dp(4), ui.dp(4), ui.dp(4));
            LinearLayout.LayoutParams small = new LinearLayout.LayoutParams(ui.dp(66), ui.dp(44));
            small.rightMargin = ui.dp(12);
            card.addView(LayoutSheets.sample(manager, manager.store.active(), sample), small);
            LinearLayout words = ui.column();
            words.addView(ui.text(ui.string((int) recipe[0]), 15, Ui.TEXT));
            words.addView(ui.text(ui.string((int) recipe[1]), 12.5f, Ui.HINT));
            words.addView(ui.button(0, onto ? ui.context.getString(R.string.ov_recipe_onto, selected.title(ui.context)) :
                    ui.string(sample.isZone() ? R.string.ov_zones : R.string.ov_recipe_try), false, () -> {
                manager.closeLayer(sheet);
                if (sample.isZone()) zones.run();
                else pick.pick(sample, onto);
            }), ui.spaced(0, 6, 0, 0));
            card.addView(words, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            LinearLayout.LayoutParams half = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
            half.leftMargin = row.getChildCount() > 0 ? ui.dp(12) : 0;
            row.addView(card, half);
        }
    }

    /** What the page for the keys can do. */
    static void explainKeys(OverlayManager manager) {
        Ui ui = manager.ui;
        LinearLayout list = manager.openSheet(ui.string(R.string.ov_keys_title), Gravity.CENTER).content;
        int[][] parts = {{R.string.ov_keys_together, R.string.ov_keys_together_how}, {R.string.ov_keys_steps, R.string.ov_keys_steps_how},
                {R.string.ov_wait, R.string.ov_keys_wait_how}, {R.string.ov_keys_long, R.string.ov_keys_long_how},
                {R.string.ov_keys_modes, R.string.ov_keys_modes_how}, {R.string.ov_keys_example, R.string.ov_keys_example_how}};
        for (int[] part : parts) {
            list.addView(ui.heading(ui.string(part[0])));
            list.addView(ui.text(ui.string(part[1]), 14, Ui.TEXT));
        }
    }
}

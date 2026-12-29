package com.limelight.overlay;

import android.annotation.SuppressLint;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import com.limelight.R;
import com.limelight.overlay.OverlayItem.Step;

import java.util.ArrayList;
import java.util.List;

/** Puts together the keys of a button: one combination, or several steps played one after the other. */
@SuppressLint("ViewConstructor")
final class ShortcutEditor extends LinearLayout {
    interface OnSave {
        void save(OverlayItem item);
    }

    private final OverlayManager manager;
    private final Ui ui;
    private final OverlayItem item;
    private final LinearLayout steps;
    private final FrameLayout keys;
    private final LinearLayout options, hold;
    private final View tabs;
    private int current, tab;

    ShortcutEditor(OverlayManager manager, OverlayItem edited, OnSave save) {
        super(manager.ui.context);
        this.manager = manager;
        ui = manager.ui;
        item = new OverlayItem();
        if (edited != null) {
            for (Step step : edited.steps) {
                Step copy = Step.pause(step.wait);
                copy.codes.addAll(step.codes);
                copy.hold = step.hold;
                item.steps.add(copy);
            }
            item.label = edited.label;
            item.toggle = edited.toggle;
            item.repeat = edited.repeat;
        }
        if (item.steps.isEmpty()) item.steps.add(new Step());
        setOrientation(VERTICAL);
        setBackgroundColor(0xFF14161B);
        setClickable(true);
        setPadding(ui.dp(12), ui.dp(6), ui.dp(12), ui.dp(6));

        LinearLayout top = ui.row();
        ImageView back = ui.iconButton(R.drawable.ic_ov_close, ui.string(android.R.string.cancel), Ui.HINT, () -> manager.closeLayer(this));
        int pad = ui.dp(10);
        back.setPadding(pad, pad, pad, pad);
        top.addView(back, new LayoutParams(ui.dp(42), ui.dp(42)));
        LinearLayout.LayoutParams title = new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        title.leftMargin = ui.dp(6);
        top.addView(ui.text(ui.string(R.string.ov_new_shortcut), 17, Ui.TEXT), title);
        ImageView info = ui.iconButton(R.drawable.ic_ov_info, ui.string(R.string.ov_keys_title), Ui.ACCENT, () -> Recipes.explainKeys(manager));
        info.setPadding(pad, pad, pad, pad);
        top.addView(info, new LayoutParams(ui.dp(42), ui.dp(42)));
        top.addView(ui.button(R.drawable.ic_ov_check, ui.string(R.string.ov_save), true, () -> {
            List<Step> left = new ArrayList<>();
            for (Step step : item.steps) {
                if (step.wait > 0 || !step.codes.isEmpty()) left.add(step);
            }
            if (!OverlayLayout.pressesSomething(left)) {
                android.widget.Toast.makeText(manager.activity, R.string.ov_no_keys, android.widget.Toast.LENGTH_SHORT).show();
                return;
            }
            item.steps.clear();
            item.steps.addAll(left);
            manager.closeLayer(this);
            save.save(item);
        }));
        addView(top);

        // First the keys that fit the layout
        for (OverlayItem other : manager.store.active().items) {
            if (other.isGamepad() && (edited == null || edited.isGamepad())) tab = 1;
        }
        steps = ui.row();
        addView(ui.sideways(steps), full(0));
        tabs = ui.choices(new String[]{ui.string(R.string.ov_keyboard), ui.string(R.string.ov_gamepad), ui.string(R.string.ov_tab_mouse),
                ui.string(R.string.ov_tab_media), ui.string(R.string.ov_tab_app), ui.string(R.string.ov_tab_extra)}, tab, index -> {
            tab = index;
            showKeys();
        });
        addView(tabs, full(0));
        keys = new FrameLayout(ui.context);
        LayoutParams room = new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1);
        room.setMargins(0, ui.dp(4), 0, ui.dp(4));
        addView(keys, room);
        hold = ui.column();
        addView(hold, full(0));
        options = ui.row();
        addView(ui.sideways(options), full(0));
        refresh();
    }

    private LayoutParams full(int height) {
        return new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, height == 0 ? ViewGroup.LayoutParams.WRAP_CONTENT : height);
    }

    private Step step() {
        return item.steps.get(current);
    }

    private void refresh() {
        showSteps();
        showKeys();
        showOptions();
    }

    private void showSteps() {
        steps.removeAllViews();
        for (int i = 0; i < item.steps.size(); i++) {
            int index = i;
            Step step = item.steps.get(i);
            String text = step.wait > 0 ? ui.context.getString(R.string.ov_wait_ms, step.wait) : step.codes.isEmpty() ?
                    ui.string(R.string.ov_pick_keys) : InputCodes.chord(ui.context, step.codes);
            steps.addView(ui.button(step.wait > 0 ? R.drawable.ic_ov_timer : 0, text, i == current, () -> {
                current = index;
                refresh();
            }), ui.spaced(0, 4, 8, 4));
        }
        if (item.steps.size() > 1) {
            steps.addView(ui.button(R.drawable.ic_ov_delete, "", false, () -> {
                item.steps.remove(current);
                current = Math.max(0, current - 1);
                refresh();
            }), ui.spaced(0, 4, 8, 4));
        }
        steps.addView(ui.button(R.drawable.ic_ov_add, ui.string(R.string.ov_add_step), false, () -> insert(new Step())), ui.spaced(0, 4, 8, 4));
        steps.addView(ui.button(R.drawable.ic_ov_timer, ui.string(R.string.ov_add_wait), false, () -> insert(Step.pause(200))), ui.spaced(0, 4, 8, 4));
    }

    private void insert(Step step) {
        item.steps.add(current + 1, step);
        current++;
        refresh();
    }

    private void press(int code, boolean on) {
        List<Integer> codes = step().codes;
        codes.remove((Integer) code);
        if (on) {
            // Ctrl+C whichever of the two was tapped first
            int at = codes.size();
            while (at > 0 && InputCodes.modifierRank(codes.get(at - 1)) > InputCodes.modifierRank(code)) at--;
            codes.add(at, code);
        }
        showSteps();
        showOptions();
    }

    private void showKeys() {
        keys.removeAllViews();
        boolean wait = step().wait > 0;
        tabs.setVisibility(wait ? GONE : VISIBLE);
        if (wait) {
            keys.addView(ui.slider(ui.string(R.string.ov_wait), 20, 3000, 20, step().wait, v -> v + " ms", v -> {
                step().wait = v;
                showSteps();
            }, null));
            return;
        }
        if (tab == 0) {
            KeyboardView keyboard = new KeyboardView(ui.context, manager.mm, true, this::press);
            keyboard.picked.addAll(step().codes);
            keyboard.setLook(OverlayTheme.find("solid"), 100);
            keys.addView(new Fitted(keyboard));
            return;
        }
        int[] codes = tab == 1 ? InputCodes.GAMEPAD : tab == 2 ? InputCodes.MOUSE : tab == 3 ? InputCodes.MEDIA :
                tab == 4 ? InputCodes.APP : InputCodes.EXTRA;
        Ui.Flow flow = new Ui.Flow(ui.context, ui.dp(8));
        for (int code : codes) {
            boolean on = step().codes.contains(code);
            flow.addView(ui.button(InputCodes.icon(code), InputCodes.label(ui.context, code), on, () -> {
                press(code, !on);
                showKeys();
            }));
        }
        ScrollView scroll = new ScrollView(ui.context);
        scroll.addView(flow);
        keys.addView(scroll);
    }

    /** Keeps the keys from being stretched on a tall screen. */
    private final class Fitted extends FrameLayout {
        Fitted(View keyboard) {
            super(ui.context);
            addView(keyboard, new FrameLayout.LayoutParams(0, 0, Gravity.CENTER));
        }

        @Override
        protected void onMeasure(int widthSpec, int heightSpec) {
            int width = MeasureSpec.getSize(widthSpec), height = MeasureSpec.getSize(heightSpec);
            ViewGroup.LayoutParams params = getChildAt(0).getLayoutParams();
            params.width = Math.min(width, manager.mm.w(KeyboardStyle.PC.across(0) * 13));
            params.height = Math.min(height, Math.max(manager.mm.h(KeyboardStyle.PC.rows(false) * 8), Math.round(params.width * 0.32f)));
            super.onMeasure(widthSpec, heightSpec);
        }
    }

    private void showOptions() {
        options.removeAllViews();
        hold.removeAllViews();
        // A single press lasts as long as the finger
        if (step().wait == 0 && (item.steps.size() > 1 || item.repeat)) {
            Step step = step();
            hold.addView(ui.slider(ui.string(R.string.ov_hold_time), 20, 2000, 20, step.hold, v -> v + " ms", v -> step.hold = v, null));
        }
        String name = item.label.isEmpty() ? ui.string(R.string.ov_name_auto) : item.label;
        options.addView(ui.button(R.drawable.ic_ov_edit, ui.context.getString(R.string.ov_name, name), false, () ->
                ui.askText(ui.string(R.string.ov_name_title), item.label, ui.string(R.string.ov_name_hint), text -> {
                    item.label = text;
                    showOptions();
                })), ui.spaced(0, 4, 8, 4));
        boolean macro = item.steps.size() > 1;
        options.addView(option(macro ? R.string.ov_loop_toggle : R.string.ov_hold_toggle, item.toggle, () -> item.toggle = !item.toggle), ui.spaced(0, 4, 8, 4));
        options.addView(option(macro ? R.string.ov_loop_held : R.string.ov_repeat, item.repeat, () -> item.repeat = !item.repeat), ui.spaced(0, 4, 8, 4));
    }

    private View option(int text, boolean on, Runnable flip) {
        return ui.button(on ? R.drawable.ic_ov_check : 0, ui.string(text), on, () -> {
            flip.run();
            showOptions();
        });
    }
}

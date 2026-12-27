package com.limelight.overlay;

import static com.limelight.overlay.InputCodes.*;

import android.annotation.SuppressLint;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.limelight.R;
import com.limelight.look.Block;

/** Small panels to pick a layout, a look or a new button. */
final class LayoutSheets {
    interface OnItem {
        void add(OverlayItem item);
    }

    private LayoutSheets() {
    }

    private static final int CENTER = Gravity.CENTER;

    static void layouts(OverlayManager manager, Runnable changed) {
        Sheet sheet = manager.openSheet(manager.ui.string(R.string.ov_layouts), CENTER);
        Ui ui = manager.ui;
        fillLayouts(manager, sheet, changed == null ? () -> {
        } : changed);
    }

    private static void fillLayouts(OverlayManager manager, Sheet sheet, Runnable changed) {
        Ui ui = manager.ui;
        OverlayStore store = manager.store;
        Runnable refresh = () -> {
            changed.run();
            fillLayouts(manager, sheet, changed);
        };
        LinearLayout list = sheet.content;
        list.removeAllViews();
        list.addView(ui.note(ui.string(R.string.ov_layouts_hint)));
        for (int i = 0; i < store.layouts.size(); i++) {
            int index = i;
            boolean current = i == store.activeIndex();
            list.addView(ui.entry(current ? R.drawable.ic_ov_check : R.drawable.ic_ov_layers, store.layouts.get(i).name, null,
                    current ? Ui.ACCENT : Ui.TEXT, () -> {
                        manager.useLayout(index);
                        refresh.run();
                    }));
        }
        list.addView(ui.heading(ui.string(R.string.ov_this_layout)));
        Ui.Flow actions = new Ui.Flow(ui.context, ui.dp(8));
        actions.addView(ui.button(R.drawable.ic_ov_edit, ui.string(R.string.ov_rename), false, () ->
                ui.askText(ui.string(R.string.ov_rename), store.active().name, "", name -> {
                    if (name.isEmpty() || store.indexOf(name) >= 0) return;
                    store.active().name = name;
                    store.save();
                    refresh.run();
                })));
        actions.addView(ui.button(R.drawable.ic_ov_copy, ui.string(R.string.ov_duplicate), false, () -> {
            store.add(store.active().copy());
            manager.useLayout(store.activeIndex());
            refresh.run();
        }));
        if (store.layouts.size() > 1) {
            actions.addView(ui.button(R.drawable.ic_ov_delete, ui.string(R.string.ov_delete), false, () ->
                    ui.confirm(ui.context.getString(R.string.ov_delete_layout, store.active().name), ui.string(R.string.ov_delete), () -> {
                        store.remove(store.activeIndex());
                        manager.useLayout(store.activeIndex());
                        refresh.run();
                    })));
        }
        list.addView(actions);
        list.addView(ui.heading(ui.string(R.string.ov_new_layout)));
        list.addView(ui.note(ui.string(R.string.ov_new_layout_hint)));
        int[][] templates = {
                {OverlayLayout.SHOOTER, R.string.ov_layout_shooter, R.string.ov_layout_shooter_hint},
                {OverlayLayout.ACTION, R.string.ov_layout_action, R.string.ov_layout_action_hint},
                {OverlayLayout.CLAW, R.string.ov_layout_claw, R.string.ov_layout_claw_hint},
                {OverlayLayout.RACING, R.string.ov_layout_racing, R.string.ov_layout_racing_hint},
                {OverlayLayout.FIGHTING, R.string.ov_layout_fighting, R.string.ov_layout_fighting_hint},
                {OverlayLayout.PSP, R.string.ov_layout_psp, R.string.ov_layout_psp_hint},
                {OverlayLayout.GAMEPAD, R.string.ov_layout_gamepad_only, R.string.ov_layout_gamepad_only_hint},
                {OverlayLayout.GAMEPAD_AND_SHORTCUTS, R.string.ov_layout_gamepad, R.string.ov_layout_gamepad_hint},
                {OverlayLayout.KEYBOARD_AND_MOUSE, R.string.ov_layout_keys, R.string.ov_layout_keys_hint},
                {OverlayLayout.EMPTY, R.string.ov_layout_empty, R.string.ov_layout_empty_hint}};
        for (int[] template : templates) {
            OverlayLayout layout = OverlayLayout.create(template[0], ui.string(template[1]), manager.areaWidthMm(), manager.areaHeightMm());
            // A new layout looks like the one before it
            layout.theme = store.active().theme;
            layout.opacity = store.active().opacity;
            list.addView(template(manager, layout, ui.string(template[2]), () -> {
                store.add(layout);
                manager.useLayout(store.activeIndex());
                refresh.run();
            }));
        }
    }

    private static View template(OverlayManager manager, OverlayLayout layout, String hint, Runnable use) {
        Ui ui = manager.ui;
        LinearLayout row = ui.row();
        row.setPadding(ui.dp(6), ui.dp(6), ui.dp(6), ui.dp(6));
        row.addView(new LayoutPreview(manager, layout), new LinearLayout.LayoutParams(ui.dp(144), ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout words = ui.column();
        words.addView(ui.text(layout.name, 15, Ui.TEXT));
        words.addView(ui.text(hint, 12, Ui.HINT));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        params.leftMargin = ui.dp(12);
        row.addView(words, params);
        row.setContentDescription(layout.name);
        row.setBackground(Block.pressable(row, Block.TILE, 14, 0));
        row.setOnClickListener(v -> use.run());
        ui.ring(row, ui.dp(14));
        LinearLayout.LayoutParams outside = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        outside.topMargin = ui.dp(8);
        LinearLayout frame = ui.column();
        frame.addView(row, outside);
        return frame;
    }

    static void look(OverlayManager manager, Runnable before) {
        Sheet sheet = manager.openSheet(manager.ui.string(R.string.ov_look), CENTER);
        Ui ui = manager.ui;
        LinearLayout list = sheet.content;
        list.addView(ui.heading(ui.string(R.string.ov_theme)));
        list.addView(themes(manager));
        list.addView(manager.clearness(R.string.ov_opacity_all, manager.store.active().opacity, v -> {
            manager.store.active().opacity = v;
            manager.applyLook();
        }, manager.store::save));
        list.addView(ui.note(ui.string(R.string.ov_opacity_all_hint)));
        OverlayLayout[] start = new OverlayLayout[1];
        list.addView(ui.slider(ui.string(R.string.ov_size_all), 60, 150, 5, 100, v -> v + "%", v -> {
            OverlayLayout layout = manager.store.active();
            if (start[0] == null) {
                if (before != null) before.run();
                layout.adopt(manager.areaWidthMm(), manager.areaHeightMm());
                start[0] = layout.copy();
            }
            layout.resize(start[0], v / 100f, manager.areaWidthMm(), manager.areaHeightMm());
            manager.placeItems();
        }, manager.store::save));
        list.addView(ui.heading(ui.string(R.string.ov_shape_all)));
        list.addView(shapes(manager, ButtonShape.BUTTONS, manager.store.active().shape, OverlayItem.button(PAD_X), false, shape -> {
            if (before != null) before.run();
            manager.store.active().shape = shape;
            manager.store.save();
            manager.applyLook();
        }));
        list.addView(ui.heading(ui.string(R.string.ov_shape_dpad)));
        list.addView(shapes(manager, ButtonShape.DPADS, manager.store.active().dpad, OverlayItem.control(OverlayItem.DPAD, OverlayItem.PAD_DPAD), false, shape -> {
            if (before != null) before.run();
            manager.store.active().dpad = shape;
            manager.store.save();
            manager.applyLook();
        }));
        list.addView(ui.note(ui.string(R.string.ov_shape_hint)));
        list.addView(ui.entry(R.drawable.ic_ov_reset, ui.string(R.string.ov_opacity_reset), null, Ui.TEXT, () -> {
            if (before != null) before.run();
            for (OverlayItem item : manager.store.active().items) item.opacity = null;
            manager.store.save();
            manager.applyLook();
        }));
    }

    interface OnShape {
        void set(String shape);
    }

    private static int shapeName(String shape) {
        switch (shape) {
            case ButtonShape.ROUND: return R.string.ov_shape_round;
            case ButtonShape.SOFT: return R.string.ov_shape_soft;
            case ButtonShape.PILL: return R.string.ov_shape_pill;
            case ButtonShape.SQUARE: return R.string.ov_shape_square;
            case ButtonShape.SHOULDER: return R.string.ov_shape_shoulder;
            case ButtonShape.HEXAGON: return R.string.ov_shape_hexagon;
            case ButtonShape.DIAMOND: return R.string.ov_shape_diamond;
            case ButtonShape.HIDDEN: return R.string.ov_shape_hidden;
            case ButtonShape.ARROWS: return R.string.ov_shape_arrows;
            case ButtonShape.DISC: return R.string.ov_shape_disc;
            default: return R.string.ov_shape_auto;
        }
    }

    /** The shapes to pick from, drawn in the theme of the layout. A single button can also follow the others. */
    static View shapes(OverlayManager manager, String[] shapes, String chosen, OverlayItem like, boolean single, OnShape pick) {
        Ui ui = manager.ui;
        LinearLayout row = ui.row();
        Sample[] samples = new Sample[shapes.length];
        OverlayLayout layout = manager.store.active();
        for (int i = 0; i < shapes.length; i++) {
            String shape = shapes[i];
            OverlayItem item = (like.type.equals(OverlayItem.BUTTON) ? OverlayItem.button(like.singleCode()) :
                    OverlayItem.control(like.type, like.target)).shape(shape);
            boolean wide = shape.equals(ButtonShape.PILL) || shape.equals(ButtonShape.SHOULDER);
            samples[i] = new Sample(manager, (canvas, width, height) -> {
                // Pictures of buttons have one shape only
                OverlayTheme theme = OverlayTheme.find(layout.theme.equals("artemis") ? OverlayTheme.DEFAULT : layout.theme);
                float h = height * 0.72f, w = wide ? h * 1.45f : h;
                ItemView view = new ItemView(ui.context, item, null, null, manager.mm);
                OverlayLayout look = new OverlayLayout();
                look.opacity = 80;
                if (single) {
                    look.shape = layout.shape;
                    look.dpad = layout.dpad;
                }
                view.setLook(theme, look);
                view.layout(0, 0, Math.round(w), Math.round(h));
                canvas.translate((width - w) / 2, (height - h) / 2);
                view.draw(canvas);
            });
            samples[i].chosen = shape.equals(chosen);
            LinearLayout cell = cell(ui, samples[i], ui.string(single && shape.isEmpty() ? R.string.ov_shape_shared :
                    shape.isEmpty() && shapes == ButtonShape.DPADS ? R.string.ov_shape_cross : shapeName(shape)), () -> {
                for (Sample sample : samples) sample.choose(sample == samples[java.util.Arrays.asList(shapes).indexOf(shape)]);
                pick.set(shape);
            });
            row.addView(cell, ui.spaced(0, 0, 6, 0));
        }
        return ui.sideways(row);
    }

    private static LinearLayout cell(Ui ui, Sample sample, String title, Runnable pick) {
        LinearLayout cell = ui.column();
        cell.setGravity(Gravity.CENTER_HORIZONTAL);
        cell.addView(sample, new LinearLayout.LayoutParams(ui.dp(76), ui.dp(44)));
        TextView name = ui.text(title, 12, Ui.HINT);
        name.setPadding(0, ui.dp(3), 0, ui.dp(4));
        cell.addView(name);
        cell.setOnClickListener(v -> pick.run());
        return cell;
    }

    /** Every theme as a small sample; a tap applies it to all controls. */
    static View themes(OverlayManager manager) {
        Ui ui = manager.ui;
        Ui.Flow grid = new Ui.Flow(ui.context, ui.dp(6));
        Sample[] samples = new Sample[OverlayTheme.ALL.length];
        for (int i = 0; i < samples.length; i++) {
            // The one in the colours of the app is made anew
            OverlayTheme theme = OverlayTheme.find(OverlayTheme.ALL[i].id);
            samples[i] = new Sample(manager, (canvas, w, h) -> {
                float side = h * 0.6f;
                canvas.translate(w * 0.08f, (h - side) / 2);
                theme.drawButton(canvas, ui.context, manager.mm, side, side, PAD_A, "", false, 75);
                canvas.translate(side * 1.02f, 0);
                theme.drawButton(canvas, ui.context, manager.mm, w * 0.84f - side * 1.02f, side, PAD_RB, "", false, 75,
                        ButtonShape.SHOULDER, true, false);
            });
            samples[i].chosen = manager.store.active().theme.equals(theme.id);
            Sample mine = samples[i];
            LinearLayout cell = cell(ui, mine, ui.string(theme.name), () -> {
                manager.store.active().theme = theme.id;
                manager.store.save();
                manager.applyLook();
                for (Sample sample : samples) sample.choose(sample == mine);
            });
            grid.addView(cell);
        }
        return grid;
    }

    @SuppressLint("ViewConstructor")
    private static final class Sample extends View {
        interface Painter {
            void draw(Canvas canvas, float width, float height);
        }

        private final Painter painter;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        boolean chosen;

        Sample(OverlayManager manager, Painter painter) {
            super(manager.ui.context);
            this.painter = painter;
        }

        void choose(boolean on) {
            chosen = on;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight(), corner = h * 0.2f, line = h * 0.05f;
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new LinearGradient(0, 0, w, h, 0xFF3D6FA8, 0xFFB46A8C, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(line, line, w - line, h - line, corner, corner, paint);
            paint.setShader(null);
            canvas.save();
            painter.draw(canvas, w, h);
            canvas.restore();
            if (chosen) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(line * 1.4f);
                paint.setColor(Ui.ACCENT);
                canvas.drawRoundRect(line, line, w - line, h - line, corner, corner, paint);
            }
        }
    }

    static void add(OverlayManager manager, Runnable createShortcut, OnItem add) {
        Sheet sheet = manager.openSheet(manager.ui.string(R.string.ov_add), CENTER);
        Ui ui = manager.ui;
        LinearLayout list = sheet.content;
        LinearLayout.LayoutParams wide = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        wide.topMargin = ui.dp(6);
        list.addView(ui.button(R.drawable.ic_ov_add, ui.string(R.string.ov_new_shortcut), true, () -> {
            manager.closeLayer(sheet);
            createShortcut.run();
        }), wide);
        OnItem pick = item -> {
            manager.closeLayer(sheet);
            add.add(item);
        };
        // First what fits the layout
        boolean pads = false;
        for (OverlayItem item : manager.store.active().items) pads |= item.isGamepad();
        LinearLayout keys = ui.column(), gamepad = ui.column();
        list.addView(pads ? gamepad : keys);
        list.addView(pads ? keys : gamepad);
        addGamepad(ui, gamepad, pick);
        keys.addView(ui.heading(ui.string(R.string.ov_common_shortcuts)));
        Ui.Flow common = new Ui.Flow(ui.context, ui.dp(8));
        Integer[][] chords = {{VK_ALT, VK_TAB}, {VK_LWIN}, {VK_LWIN, (int) 'D'}, {VK_LWIN, VK_TAB}, {VK_LWIN, VK_SHIFT, (int) 'S'},
                {VK_ALT, 0x73}, {VK_ALT, 0x0D}, {VK_CTRL, VK_SHIFT, 0x1B}, {VK_CTRL, (int) 'C'}, {VK_CTRL, (int) 'V'}, {VK_CTRL, (int) 'Z'},
                {0x1B}, {VK_TAB}, {0x20}, {0x0D}, {0x7A}, {0xAF}, {0xAE}, {0xAD}, {0xB3}, {0xB0}, {WHEEL_UP}, {WHEEL_DOWN},
                {MOUSE_LEFT}, {MOUSE_RIGHT}, {APP_KEYBOARD}, {APP_TOUCHPAD}, {APP_SHORTCUTS}, {APP_GAMEPAD}, {APP_MENU}};
        for (Integer[] chord : chords) {
            common.addView(ui.button(0, chord(ui.context, java.util.Arrays.asList(chord)), false, () -> pick.add(OverlayItem.button(chord))));
        }
        keys.addView(common);
    }

    private static void addGamepad(Ui ui, LinearLayout list, OnItem pick) {
        list.addView(ui.heading(ui.string(R.string.ov_gamepad)));
        Ui.Flow pad = new Ui.Flow(ui.context, ui.dp(8));
        for (int code : GAMEPAD) {
            if (code < PAD_LS_UP) pad.addView(ui.button(0, label(ui.context, code), false, () -> pick.add(OverlayItem.button(code))));
        }
        list.addView(pad);
        list.addView(ui.heading(ui.string(R.string.ov_pad_combos)));
        Ui.Flow combos = new Ui.Flow(ui.context, ui.dp(8));
        Integer[][] chords = {{PAD_LT, PAD_RT}, {PAD_LB, PAD_RB}, {PAD_L3, PAD_R3}, {PAD_X, PAD_A}, {PAD_Y, PAD_B}, {PAD_A, PAD_B},
                {PAD_X, PAD_Y}, {PAD_RB, PAD_RT}, {PAD_LB, PAD_LT}};
        for (Integer[] chord : chords) {
            combos.addView(ui.button(0, chord(ui.context, java.util.Arrays.asList(chord)), false, () -> pick.add(OverlayItem.button(chord))));
        }
        for (int code : new int[]{PAD_A, PAD_X, PAD_RT}) {
            OverlayItem turbo = OverlayItem.button(code).label(ui.context.getString(R.string.ov_pad_turbo, label(ui.context, code)));
            turbo.repeat = true;
            combos.addView(ui.button(0, turbo.label, false, () -> pick.add(turbo)));
        }
        OverlayItem hold = OverlayItem.button(PAD_LT).label(ui.context.getString(R.string.ov_pad_hold, label(ui.context, PAD_LT)));
        hold.toggle = true;
        combos.addView(ui.button(0, hold.label, false, () -> pick.add(hold)));
        // Quarter circles of fighting games. The last direction and the punch come together.
        int[][] ways = {{PAD_RIGHT, 0x2198, 0x2192}, {PAD_LEFT, 0x2199, 0x2190}};
        for (int[] way : ways) {
            OverlayItem move = OverlayItem.button(PAD_DOWN).label("\u2193" + (char) way[1] + (char) way[2] + "+X");
            move.steps.add(new OverlayItem.Step(PAD_DOWN, way[0]));
            move.steps.add(new OverlayItem.Step(way[0], PAD_X));
            combos.addView(ui.button(0, move.label, false, () -> pick.add(move)));
        }
        list.addView(combos);
        list.addView(ui.note(ui.string(R.string.ov_pad_combos_hint)));
        list.addView(ui.heading(ui.string(R.string.ov_sticks)));
        Ui.Flow sticks = new Ui.Flow(ui.context, ui.dp(8));
        String[][] controls = {{OverlayItem.STICK, OverlayItem.PAD_LEFT}, {OverlayItem.STICK, OverlayItem.PAD_RIGHT}, {OverlayItem.DPAD, OverlayItem.PAD_DPAD},
                {OverlayItem.STICK, OverlayItem.WASD}, {OverlayItem.STICK, OverlayItem.ARROWS}, {OverlayItem.DPAD, OverlayItem.WASD}, {OverlayItem.DPAD, OverlayItem.ARROWS}};
        for (String[] control : controls) {
            OverlayItem item = OverlayItem.control(control[0], control[1]);
            sticks.addView(ui.button(0, item.title(ui.context), false, () -> pick.add(item)));
        }
        list.addView(sticks);
    }
}

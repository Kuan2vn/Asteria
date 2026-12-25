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
        Ui.Flow templates = new Ui.Flow(ui.context, ui.dp(8));
        int[] names = {R.string.ov_layout_gamepad, R.string.ov_layout_gamepad_only, R.string.ov_layout_keys, R.string.ov_layout_empty};
        for (int i = 0; i < names.length; i++) {
            int template = i;
            String name = ui.string(names[i]);
            templates.addView(ui.button(R.drawable.ic_ov_add, name, false, () -> {
                store.add(OverlayLayout.create(template, name, manager.root.getWidth() / manager.mm.x, manager.root.getHeight() / manager.mm.y));
                manager.useLayout(store.activeIndex());
                refresh.run();
            }));
        }
        list.addView(templates);
    }

    static void look(OverlayManager manager, Runnable before) {
        Sheet sheet = manager.openSheet(manager.ui.string(R.string.ov_look), CENTER);
        Ui ui = manager.ui;
        LinearLayout list = sheet.content;
        list.addView(ui.heading(ui.string(R.string.ov_theme)));
        list.addView(themes(manager));
        list.addView(ui.slider(ui.string(R.string.ov_opacity_all), 5, 100, 5, manager.store.active().opacity, v -> v + "%", v -> {
            manager.store.active().opacity = v;
            manager.applyLook();
        }, manager.store::save));
        list.addView(ui.note(ui.string(R.string.ov_opacity_all_hint)));
        list.addView(ui.entry(R.drawable.ic_ov_reset, ui.string(R.string.ov_opacity_reset), null, Ui.TEXT, () -> {
            if (before != null) before.run();
            for (OverlayItem item : manager.store.active().items) item.opacity = null;
            manager.store.save();
            manager.applyLook();
        }));
    }

    /** Every theme as a small sample; a tap applies it to all controls. */
    static View themes(OverlayManager manager) {
        Ui ui = manager.ui;
        Ui.Flow grid = new Ui.Flow(ui.context, ui.dp(6));
        Sample[] samples = new Sample[OverlayTheme.ALL.length];
        for (int i = 0; i < samples.length; i++) {
            OverlayTheme theme = OverlayTheme.ALL[i];
            LinearLayout cell = ui.column();
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            samples[i] = new Sample(manager, theme);
            samples[i].chosen = manager.store.active().theme.equals(theme.id);
            cell.addView(samples[i], new LinearLayout.LayoutParams(ui.dp(76), ui.dp(44)));
            TextView name = ui.text(ui.string(theme.name), 12, Ui.HINT);
            name.setPadding(0, ui.dp(3), 0, ui.dp(4));
            cell.addView(name);
            cell.setOnClickListener(v -> {
                manager.store.active().theme = theme.id;
                manager.store.save();
                manager.applyLook();
                for (Sample sample : samples) {
                    sample.chosen = sample.theme == theme;
                    sample.invalidate();
                }
            });
            grid.addView(cell);
        }
        return grid;
    }

    @SuppressLint("ViewConstructor")
    private static final class Sample extends View {
        private final OverlayTheme theme;
        private final Mm mm;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        boolean chosen;

        Sample(OverlayManager manager, OverlayTheme theme) {
            super(manager.ui.context);
            this.theme = theme;
            mm = manager.mm;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight(), corner = h * 0.2f, line = h * 0.05f;
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new LinearGradient(0, 0, w, h, 0xFF3D6FA8, 0xFFB46A8C, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(line, line, w - line, h - line, corner, corner, paint);
            paint.setShader(null);
            float side = h * 0.6f, top = (h - side) / 2;
            canvas.save();
            canvas.translate(w * 0.08f, top);
            theme.drawButton(canvas, getContext(), mm, side, side, PAD_A, "", false, 75);
            canvas.translate(side * 1.02f, 0);
            theme.drawButton(canvas, getContext(), mm, w * 0.84f - side * 1.02f, side, VK_CTRL, "", false, 75);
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
        list.addView(ui.heading(ui.string(R.string.ov_common_shortcuts)));
        Ui.Flow common = new Ui.Flow(ui.context, ui.dp(8));
        Integer[][] chords = {{VK_ALT, VK_TAB}, {VK_LWIN}, {VK_LWIN, (int) 'D'}, {VK_LWIN, VK_TAB}, {VK_LWIN, VK_SHIFT, (int) 'S'},
                {VK_ALT, 0x73}, {VK_ALT, 0x0D}, {VK_CTRL, VK_SHIFT, 0x1B}, {VK_CTRL, (int) 'C'}, {VK_CTRL, (int) 'V'}, {VK_CTRL, (int) 'Z'},
                {0x1B}, {VK_TAB}, {0x20}, {0x0D}, {0x7A}, {0xAF}, {0xAE}, {0xAD}, {0xB3}, {0xB0}, {WHEEL_UP}, {WHEEL_DOWN},
                {MOUSE_LEFT}, {MOUSE_RIGHT}, {APP_KEYBOARD}, {APP_TOUCHPAD}, {APP_SHORTCUTS}, {APP_GAMEPAD}, {APP_MENU}};
        for (Integer[] chord : chords) {
            common.addView(ui.button(0, chord(ui.context, java.util.Arrays.asList(chord)), false, () -> pick.add(OverlayItem.button(chord))));
        }
        list.addView(common);
        list.addView(ui.heading(ui.string(R.string.ov_gamepad)));
        Ui.Flow pad = new Ui.Flow(ui.context, ui.dp(8));
        for (int code : GAMEPAD) {
            pad.addView(ui.button(0, label(ui.context, code), false, () -> pick.add(OverlayItem.button(code))));
        }
        list.addView(pad);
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

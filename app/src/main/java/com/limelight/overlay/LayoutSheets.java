package com.limelight.overlay;

import static com.limelight.overlay.InputCodes.*;

import android.annotation.SuppressLint;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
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
        Runnable taken = () -> {
            manager.closeLayer(sheet);
            changed.run();
        };
        LinearLayout list = sheet.content;
        list.removeAllViews();
        LinearLayout.LayoutParams wide = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        wide.topMargin = ui.dp(4);
        list.addView(ui.button(R.drawable.ic_ov_layers, ui.context.getString(R.string.ov_all_presets, LayoutPresets.ALL.length), true,
                () -> LayoutGallery.open(manager, taken)), wide);
        list.addView(fit(manager, sheet));
        LayoutPresets.Preset fitting = LayoutGallery.fitting(manager);
        if (fitting != null) {
            list.addView(ui.heading(ui.string(R.string.ov_fits_game)));
            list.addView(LayoutGallery.card(manager, fitting, taken));
        }
        list.addView(ui.heading(ui.string(R.string.ov_my_layouts)));
        for (int i = 0; i < store.layouts.size(); i++) {
            int index = i;
            boolean current = i == store.activeIndex();
            String name = store.layouts.get(i).name;
            LinearLayout row = (LinearLayout) ui.entry(current ? R.drawable.ic_ov_check : R.drawable.ic_ov_layers, name, LayoutGuide.changes(ui, store.layouts.get(i)),
                    current ? Ui.ACCENT : Ui.TEXT, () -> {
                        manager.useLayout(index);
                        refresh.run();
                    });
            android.widget.ImageView info = ui.iconButton(R.drawable.ic_ov_info, ui.string(R.string.ov_guide) + " " + name, Ui.HINT, () ->
                    manager.openLayer(new LayoutGuide(manager, store.layouts.get(index), LayoutPresets.named(ui, name), null, null)));
            info.setPadding(ui.dp(9), ui.dp(9), ui.dp(9), ui.dp(9));
            row.addView(info, new LinearLayout.LayoutParams(ui.dp(40), ui.dp(40)));
            if (store.layouts.size() > 1) {
                android.widget.ImageView delete = ui.iconButton(R.drawable.ic_ov_delete, ui.string(R.string.ov_delete) + " " + name, Ui.HINT, () ->
                        ui.confirm(ui.context.getString(R.string.ov_delete_layout, name), ui.string(R.string.ov_delete), () -> {
                            store.remove(index);
                            manager.useLayout(store.activeIndex());
                            refresh.run();
                        }));
                int pad = ui.dp(10);
                delete.setPadding(pad, pad, pad, pad);
                row.addView(delete, new LinearLayout.LayoutParams(ui.dp(40), ui.dp(40)));
            }
            list.addView(row);
        }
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
        list.addView(ui.heading(ui.string(R.string.ov_this_layout)));
        list.addView(actions);
        list.addView(ui.note(ui.string(R.string.ov_layouts_hint)));
    }

    private static View fit(OverlayManager manager, Sheet sheet) {
        Ui ui = manager.ui;
        return ui.entry(R.drawable.ic_set_touch, ui.string(R.string.ov_fit), ui.string(R.string.ov_fit_hint), Ui.TEXT, () -> {
            manager.closeLayer(sheet);
            manager.showLayout();
            manager.openFit();
        });
    }

    /** Percent. */
    static final int SMALLEST = 60, LARGEST = 150;

    /** Large or small buttons, quickly and back again. The arrangements themselves are not changed. */
    static void sizes(OverlayManager manager, Runnable before) {
        fillSizes(manager, manager.openSheet(manager.ui.string(R.string.ov_sizes), CENTER), before);
    }

    private static void fillSizes(OverlayManager manager, Sheet sheet, Runnable before) {
        Ui ui = manager.ui;
        LinearLayout list = sheet.content;
        OverlayStore.Grip grip = manager.grip();
        list.removeAllViews();
        // In a floating window the buttons follow the window
        if (manager.isWholeScreen()) {
            int[] steps = {80, 100, 125};
            int now = Math.round(grip.size * 100), chosen = -1;
            for (int i = 0; i < steps.length; i++) if (steps[i] == now) chosen = i;
            Runnable stored = () -> {
                manager.store.saveScreens();
                fillSizes(manager, sheet, before);
            };
            list.addView(ui.choices(new String[]{ui.string(R.string.ov_small), ui.string(R.string.ov_medium), ui.string(R.string.ov_large)}, chosen, i -> {
                manager.grip().size = steps[i] / 100f;
                manager.arrange();
                stored.run();
            }));
            list.addView(ui.slider(ui.string(R.string.ov_fit_size), SMALLEST, LARGEST, 5, now, v -> v + "%", v -> {
                manager.grip().size = v / 100f;
                manager.arrange();
            }, stored));
            list.addView(ui.slider(ui.string(R.string.ov_gap), 100, 150, 5, Math.round(grip.gap * 100), v -> v + "%", v -> {
                manager.grip().gap = v / 100f;
                manager.arrange();
            }, stored));
            list.addView(ui.note(ui.string(R.string.ov_sizes_hint)));
        }
        list.addView(ofLayout(manager, before));
        list.addView(ui.note(ui.string(R.string.ov_sizes_most)));
        list.addView(fit(manager, sheet));
    }

    private static View ofLayout(OverlayManager manager, Runnable before) {
        boolean[] told = new boolean[1];
        return manager.ui.slider(manager.ui.string(R.string.ov_size_all), SMALLEST, LARGEST, 5, Math.round(manager.store.active().size * 100), v -> v + "%", v -> {
            if (before != null && !told[0]) before.run();
            told[0] = true;
            manager.store.active().size = v / 100f;
            manager.arrange();
        }, () -> {
            told[0] = false;
            manager.store.save();
        });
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
        list.addView(ofLayout(manager, before));
        list.addView(ui.entry(R.drawable.ic_ov_size, ui.string(R.string.ov_sizes), ui.string(R.string.ov_sizes_entry), Ui.TEXT, () -> {
            manager.closeLayer(sheet);
            sizes(manager, before);
        }));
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

    /** One button of a layout as a small picture. */
    static Sample sample(OverlayManager manager, OverlayLayout layout, OverlayItem item) {
        OverlayTheme theme = OverlayTheme.find(layout.theme.equals("artemis") ? OverlayTheme.DEFAULT : layout.theme);
        OverlayLayout look = new OverlayLayout();
        look.opacity = 80;
        look.shape = layout.shape;
        look.dpad = layout.dpad;
        OverlayItem shown = item.copyLook();
        return new Sample(manager, (canvas, width, height) -> {
            OverlayItem.Placement p = item.landscape;
            float h = height * 0.86f, share = p == null || item.isZone() ? 1 : Math.max(0.6f, Math.min(1.6f, p.width / p.height)), w = Math.min(width * 0.92f, h * share);
            ItemView view = new ItemView(manager.ui.context, shown, null, null, manager.mm);
            // An area cannot be seen while playing
            view.editing = true;
            view.setLook(theme, look);
            view.layout(0, 0, Math.round(w), Math.round(Math.min(h, w / Math.min(1, share))));
            canvas.translate((width - view.getWidth()) / 2f, (height - view.getHeight()) / 2f);
            view.draw(canvas);
        });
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

    interface OnStyle {
        void pick(KeyboardStyle style);
    }

    /** Every arrangement of the keyboard as a small picture. */
    static View keyboards(OverlayManager manager, OnStyle pick) {
        Ui ui = manager.ui;
        LinearLayout row = ui.row();
        Sample[] samples = new Sample[KeyboardStyle.ALL.length];
        for (int i = 0; i < samples.length; i++) {
            KeyboardStyle style = KeyboardStyle.ALL[i];
            KeyboardGallery.Picture picture = new KeyboardGallery.Picture(manager, style);
            samples[i] = new Sample(manager, (canvas, w, h) -> {
                float wide = style.isSplit() ? manager.root.getWidth() * 0.8f : picture.wide, scale = Math.min(w * 0.88f / wide, h * 0.8f / picture.high);
                canvas.translate((w - wide * scale) / 2, (h - picture.high * scale) / 2);
                canvas.scale(scale, scale);
                picture.keyboard.picture(canvas, wide, picture.high, picture.key[0] * picture.keyboard.across() / 2 * manager.mm.x);
            });
            samples[i].chosen = manager.keyboardStyle() == style;
            Sample mine = samples[i];
            LinearLayout cell = cell(ui, mine, ui.string(style.name), () -> {
                pick.pick(style);
                for (Sample sample : samples) sample.choose(sample == mine);
            });
            mine.setLayoutParams(new LinearLayout.LayoutParams(ui.dp(132), ui.dp(58)));
            cell.setPadding(0, 0, ui.dp(8), 0);
            cell.setContentDescription(ui.string(style.name));
            row.addView(cell);
        }
        View strip = ui.sideways(row);
        // The one in use may lie outside to the right
        strip.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View v, int l, int t, int r, int b, int oldL, int oldT, int oldR, int oldB) {
                if (r == l) return;
                strip.removeOnLayoutChangeListener(this);
                for (int i = 0; i < samples.length; i++) {
                    View cell = row.getChildAt(i);
                    if (samples[i].chosen) strip.scrollTo(Math.max(0, cell.getLeft() - (r - l - cell.getWidth()) / 2), 0);
                }
            }
        });
        return strip;
    }

    @SuppressLint("ViewConstructor")
    static final class Sample extends View {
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

    interface OnZone {
        void draw(OverlayItem zone);
    }

    interface OnPlace {
        void add(OverlayItem item, RectF place);
    }

    /** How fingers turn the camera in this layout, and what that needs to know about the game. */
    static void camera(OverlayManager manager, Runnable before) {
        // At the side, so the game can be watched
        fillCamera(manager, manager.openSheet(manager.ui.string(R.string.ov_camera), Gravity.CENTER_VERTICAL | Gravity.START).content, before);
    }

    private static void fillCamera(OverlayManager manager, LinearLayout list, Runnable before) {
        Ui ui = manager.ui;
        OverlayLayout layout = manager.store.active();
        list.removeAllViews();
        list.addView(ui.choices(cameras(ui), CAMERAS.indexOf(layout.camera), picked -> {
            if (before != null) before.run();
            layout.turnCamera(CAMERAS.get(picked));
            manager.store.save();
            manager.applyLook();
            list.post(() -> fillCamera(manager, list, before));
        }));
        boolean swipes = false, mouse = false;
        for (OverlayItem item : layout.items) {
            swipes |= item.camera(layout).equals(OverlayItem.SWIPE);
            mouse |= item.camera(layout).equals(OverlayItem.MOUSE);
        }
        list.addView(ui.note(ui.string(layout.camera.equals(OverlayItem.SWIPE) ? R.string.ov_camera_swipe_hint :
                layout.camera.equals(OverlayItem.MOUSE) ? R.string.ov_camera_mouse_hint : R.string.ov_camera_tilt_hint)));
        if (!layout.camera.equals(OverlayItem.TILT) && !layout.hasCameraZone()) {
            list.addView(ui.button(R.drawable.ic_ov_zone, ui.string(R.string.ov_camera_add), true, () -> {
                if (before != null) before.run();
                OverlayItem zone = OverlayItem.zone(OverlayItem.PAD_RIGHT);
                android.graphics.RectF place = Zones.place(Zones.RIGHT_HALF, OverlayItem.PAD_RIGHT, layout, manager.area());
                layout.adopt(manager.area());
                layout.items.add(zone);
                layout.setPlace(zone, place, manager.areaWidthMm(), manager.areaHeightMm());
                manager.store.save();
                manager.rebuildItems();
                list.post(() -> fillCamera(manager, list, before));
            }), ui.spaced(0, 4, 0, 8));
        }
        if (!swipes && !mouse) return;
        Swipe.Game game = layout.game;
        Runnable save = manager.store::save;
        list.addView(ui.slider(ui.string(R.string.ov_swipe_speed), 20, 400, 10, game.speed, v -> v + "%", v -> game.speed = v, save));
        if (!swipes) return;
        list.addView(ui.slider(ui.string(R.string.ov_swipe_dead), 0, 40, 1, game.dead, v -> v + "%", v -> {
            game.dead = v;
            manager.dispatcher.tryTilt(v / 100f);
        }, () -> {
            manager.dispatcher.tryTilt(0);
            save.run();
        }));
        list.addView(ui.note(ui.string(R.string.ov_swipe_dead_hint)));
        list.addView(ui.heading(ui.string(R.string.set_advanced)));
        list.addView(ui.slider(ui.string(R.string.ov_swipe_coast), 0, 400, 20, game.coast, v -> v + " ms", v -> game.coast = v, save));
        list.addView(ui.note(ui.string(R.string.ov_swipe_coast_hint)));
        list.addView(ui.slider(ui.string(R.string.ov_swipe_upright), 30, 200, 5, game.upright, v -> v + "%", v -> game.upright = v, save));
        list.addView(ui.slider(ui.string(R.string.ov_swipe_curve), 100, 250, 10, game.curve, v -> String.format(java.util.Locale.getDefault(), "%.1f", v / 100f), v -> game.curve = v, save));
        list.addView(ui.note(ui.string(R.string.ov_swipe_curve_hint)));
    }

    /** The ways to turn the camera, and what they are called. */
    static final java.util.List<String> CAMERAS = java.util.Arrays.asList(OverlayItem.TILT, OverlayItem.SWIPE, OverlayItem.MOUSE);

    static String[] cameras(Ui ui) {
        return new String[]{ui.string(R.string.ov_camera_tilt), ui.string(R.string.ov_camera_swipe), ui.string(R.string.ov_tab_mouse_only)};
    }

    /** An area to drag a stick in: drawn by hand, or at one of the places people use. The first choice is the one opened with. */
    static void zones(OverlayManager manager, String first, OnZone draw, OnPlace add) {
        Sheet sheet = manager.openSheet(manager.ui.string(R.string.ov_zones), CENTER);
        Ui ui = manager.ui;
        sheet.content.addView(ui.note(ui.string(R.string.ov_zones_hint)));
        String[] targets = {OverlayItem.PAD_RIGHT, OverlayItem.SWIPE, OverlayItem.PAD_LEFT, OverlayItem.MOUSE};
        String[] target = {first};
        OverlayLayout layout = manager.store.active();
        LinearLayout ready = ui.column();
        Runnable show = () -> {
            ready.removeAllViews();
            boolean left = target[0].equals(OverlayItem.PAD_LEFT);
            String small = ui.context.getString(R.string.ov_zone_nub, left ? "L" : target[0].equals(OverlayItem.MOUSE) ? ui.string(R.string.ov_tab_mouse_only) : "R");
            Object[][] places = {{Zones.ABOVE_RIGHT, R.string.ov_zone_above_right, R.string.ov_zone_above_right_hint},
                    {Zones.SMALL, small, R.string.ov_zone_nub_hint},
                    {Zones.ABOVE_LEFT, R.string.ov_zone_above_left, R.string.ov_zone_above_left_hint},
                    {Zones.BETWEEN, R.string.ov_zone_between, R.string.ov_zone_between_hint},
                    {Zones.RIGHT_HALF, R.string.ov_zone_right, R.string.ov_zone_half_hint}, {Zones.LEFT_HALF, R.string.ov_zone_left, R.string.ov_zone_half_hint}};
            for (Object[] place : places) {
                int kind = (int) place[0];
                String name = place[1] instanceof String ? (String) place[1] : ui.string((int) place[1]);
                ready.addView(ui.entry(kind == Zones.SMALL ? R.drawable.ic_ov_add : R.drawable.ic_ov_zone, name, ui.string((int) place[2]), Ui.TEXT, () -> {
                    manager.closeLayer(sheet);
                    add.add(zone(target[0], kind == Zones.SMALL, layout), Zones.place(kind, target[0], layout, manager.area()));
                }));
            }
        };
        sheet.content.addView(ui.choices(new String[]{ui.string(R.string.ov_zone_camera), ui.string(R.string.ov_zone_swipes), ui.string(R.string.ov_zone_run),
                ui.string(R.string.ov_tab_mouse_only)}, java.util.Arrays.asList(targets).indexOf(first), index -> {
            target[0] = targets[index];
            show.run();
        }));
        LinearLayout.LayoutParams wide = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        wide.topMargin = ui.dp(6);
        sheet.content.addView(ui.button(R.drawable.ic_ov_edit, ui.string(R.string.ov_zone_draw), true, () -> {
            manager.closeLayer(sheet);
            draw.draw(zone(target[0], false, layout));
        }), wide);
        sheet.content.addView(ui.heading(ui.string(R.string.ov_zone_ready)));
        sheet.content.addView(ready);
        show.run();
    }

    private static OverlayItem zone(String target, boolean small, OverlayLayout layout) {
        boolean swipe = target.equals(OverlayItem.SWIPE);
        String moves = swipe ? OverlayItem.PAD_RIGHT : target;
        return (small ? OverlayItem.nub(moves) : OverlayItem.zone(moves)).camera(swipe ? OverlayItem.SWIPE : OverlayItem.TILT, layout);
    }

    static void add(OverlayManager manager, Runnable createShortcut, Runnable addZone, OnItem add) {
        Sheet sheet = manager.openSheet(manager.ui.string(R.string.ov_add), CENTER);
        Ui ui = manager.ui;
        LinearLayout list = sheet.content;
        LinearLayout.LayoutParams wide = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        wide.topMargin = ui.dp(6);
        list.addView(ui.button(R.drawable.ic_ov_add, ui.string(R.string.ov_new_shortcut), true, () -> {
            manager.closeLayer(sheet);
            createShortcut.run();
        }), wide);
        list.addView(ui.button(R.drawable.ic_ov_zone, ui.string(R.string.ov_zones), false, () -> {
            manager.closeLayer(sheet);
            addZone.run();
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
        // Held with a face button they are skills in many games
        for (int code : new int[]{PAD_RT, PAD_LB, PAD_RB}) {
            combos.addView(ui.button(0, ui.context.getString(R.string.ov_pad_ways, label(ui.context, code)), false,
                    () -> pick.add(OverlayItem.button(code).faceWays())));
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

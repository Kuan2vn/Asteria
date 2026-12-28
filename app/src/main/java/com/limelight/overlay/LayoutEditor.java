package com.limelight.overlay;

import android.annotation.SuppressLint;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.limelight.R;
import com.limelight.look.Behind;
import com.limelight.look.Block;
import com.limelight.look.Look;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Moves, resizes, adds and changes the buttons right where they are used. */
@SuppressLint("ViewConstructor")
final class LayoutEditor extends FrameLayout {
    private static final int DRAG = 1, RESIZE = 2, PINCH = 3;
    private static final float SMALLEST = 4, LARGEST = 90, SNAP = 0.8f, SMALLEST_ZONE = 8;

    private final OverlayManager manager;
    private final Ui ui;
    private final Mm mm;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final List<OverlayLayout> history = new ArrayList<>();
    private final LinearLayout card, body;
    private OverlayItem selected, filled;
    /** Buttons that move together, and the one a finger has just touched. */
    private final List<OverlayItem> group = new ArrayList<>();
    private OverlayItem touched;
    /** The layout as the change in progress found it. */
    private OverlayLayout from;
    private ScrollView scroll;

    private int gesture;
    private boolean changed;
    private float grabX, grabY, startSpread;
    private RectF startPlace;
    private Float guideX, guideY;
    /** An area whose place is being drawn, the finger that draws it, and what tells to do so. */
    private OverlayItem drawing;
    private RectF drawn;
    private LinearLayout hint;
    private View gestures;

    LayoutEditor(OverlayManager manager) {
        super(manager.ui.context);
        this.manager = manager;
        ui = manager.ui;
        mm = manager.mm;
        setWillNotDraw(false);
        card = new Card();
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(new Block(card, Block.FLOAT, 22, 0));
        Behind.under(card, Ui.screen(ui.context));
        card.setClickable(true);
        body = ui.column();
        body.setPadding(ui.dp(14), 0, ui.dp(14), ui.dp(12));
        fill();
        addView(card, new LayoutParams(ui.dp(312), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
    }

    /** Can be pulled out of the way by its title. */
    private final class Card extends LinearLayout {
        private float x, y, fromX, fromY;
        private boolean moving;

        Card() {
            super(ui.context);
        }

        @Override
        public boolean onInterceptTouchEvent(MotionEvent event) {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                x = event.getRawX();
                y = event.getRawY();
                fromX = getTranslationX();
                fromY = getTranslationY();
                moving = event.getY() < ui.dp(48);
            }
            return moving && event.getActionMasked() == MotionEvent.ACTION_MOVE &&
                    Math.hypot(event.getRawX() - x, event.getRawY() - y) > ui.dp(8);
        }

        @SuppressLint("ClickableViewAccessibility")
        @Override
        public boolean onTouchEvent(MotionEvent event) {
            if (moving && event.getActionMasked() == MotionEvent.ACTION_MOVE) {
                shift(fromX + event.getRawX() - x, fromY + event.getRawY() - y);
            }
            return true;
        }

        private void shift(float x, float y) {
            View area = LayoutEditor.this;
            setTranslationX(Math.max(-getLeft(), Math.min(area.getWidth() - getRight(), x)));
            setTranslationY(Math.max(-getTop(), Math.min(area.getHeight() - getBottom(), y)));
        }
    }

    private OverlayLayout layout() {
        return manager.store.active();
    }

    private RectF place(OverlayItem item) {
        return layout().place(item, manager.area());
    }

    /** Call before every change. The arrangement on screen becomes the one of this orientation. */
    private void remember() {
        note();
        layout().adopt(manager.area());
        from = layout().copy();
    }

    /** Enough for a change that leaves the places alone. */
    private void note() {
        history.add(layout().copy());
        if (history.size() > 40) history.remove(0);
    }

    /** Before a change on a sheet above this one: the arrow to undo it lights up. */
    private void noteFromSheet() {
        note();
        fill();
    }

    private void undo() {
        if (history.isEmpty()) return;
        manager.store.layouts.set(manager.store.activeIndex(), history.remove(history.size() - 1));
        manager.store.save();
        selected = null;
        group.clear();
        manager.rebuildItems();
        manager.applyLook();
        fill();
    }

    void save() {
        manager.store.save();
    }

    void areaChanged() {
        invalidate();
    }

    private void select(OverlayItem item) {
        selected = item;
        group.clear();
        fill();
        invalidate();
        if (item != null) makeRoom(place(item));
    }

    private void choose(List<OverlayItem> items) {
        selected = null;
        group.clear();
        group.addAll(items);
        fill();
        invalidate();
        if (!group.isEmpty()) makeRoom(around());
    }

    /** The frame around the group. */
    private RectF around() {
        RectF all = new RectF();
        List<RectF> places = layout().places(manager.area());
        for (OverlayItem item : group) all.union(places.get(layout().items.indexOf(item)));
        return all;
    }

    /** The card makes room for what is chosen. */
    private void makeRoom(RectF r) {
        float left = r.left * mm.x, right = r.right * mm.x, x = card.getX(), width = card.getWidth();
        if (width > 0 && right > x && left < x + width) {
            float free = getWidth() - width - ui.dp(12);
            card.setTranslationX((r.centerX() * mm.x < getWidth() / 2f ? free : ui.dp(12)) - card.getLeft());
        }
    }

    private void fill() {
        card.removeAllViews();
        body.removeAllViews();
        LinearLayout top = ui.row();
        top.setPadding(ui.dp(16), ui.dp(6), ui.dp(8), ui.dp(2));
        TextView title = ui.text(!group.isEmpty() ? ui.context.getString(R.string.ov_group_title, group.size()) :
                selected == null ? layout().name : selected.title(ui.context), 16, Ui.TEXT);
        title.setSingleLine();
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        top.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        ImageView undo = ui.iconButton(R.drawable.ic_ov_undo, ui.string(R.string.ov_undo), history.isEmpty() ? Look.alpha(Ui.TEXT, .35) : Ui.TEXT, this::undo);
        int pad = ui.dp(9);
        undo.setPadding(pad, pad, pad, pad);
        top.addView(undo, new LinearLayout.LayoutParams(ui.dp(42), ui.dp(42)));
        top.addView(ui.button(0, ui.string(R.string.ov_done), true, () -> manager.closeLayer(this)));
        card.addView(top);

        if (!group.isEmpty()) {
            fillGroup();
        } else if (selected == null) {
            Ui.Flow actions = new Ui.Flow(ui.context, ui.dp(8));
            actions.addView(ui.button(R.drawable.ic_ov_add, ui.string(R.string.ov_add), false, this::add));
            actions.addView(ui.button(R.drawable.ic_ov_zone, ui.string(R.string.ov_zones), false, this::addZone));
            if (layout().turnsCamera()) {
                actions.addView(ui.button(R.drawable.ic_ov_camera, ui.string(R.string.ov_camera), false, () -> LayoutSheets.camera(manager, this::noteFromSheet)));
            }
            actions.addView(ui.button(R.drawable.ic_ov_palette, ui.string(R.string.ov_look), false, () -> LayoutSheets.look(manager, this::noteFromSheet)));
            actions.addView(ui.button(R.drawable.ic_ov_size, ui.string(R.string.ov_sizes), false, () -> LayoutSheets.sizes(manager, this::noteFromSheet)));
            actions.addView(ui.button(R.drawable.ic_ov_swap, ui.string(R.string.ov_swap), false, () -> LayoutGuide.ofActive(manager, this::noteFromSheet)));
            actions.addView(ui.button(R.drawable.ic_ov_layers, ui.string(R.string.ov_layouts), false, () -> LayoutSheets.layouts(manager, () -> {
                // Steps of another layout cannot be undone here
                history.clear();
                select(null);
            })));
            actions.addView(ui.button(R.drawable.ic_ov_info, ui.string(R.string.ov_recipes), false, this::showRecipes));
            actions.setPadding(0, 0, 0, 0);
            body.addView(actions, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            addMoving();
            body.addView(ui.note(ui.string(manager.together ? R.string.ov_group_none : R.string.ov_editor_help)));
        } else {
            fillSelected();
        }
        // A change in the middle of a long card must not lose the place
        int place = scroll != null && filled == selected && group.isEmpty() ? scroll.getScrollY() : 0;
        filled = selected;
        scroll = new ScrollView(ui.context);
        if (body.getParent() != null) ((ViewGroup) body.getParent()).removeView(body);
        scroll.addView(body);
        card.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        ScrollView now = scroll;
        if (place > 0) now.post(() -> now.scrollTo(0, place));
    }

    /** Whether dragging takes one button or those around it along. */
    private void addMoving() {
        LinearLayout row = ui.row();
        row.addView(ui.text(ui.string(R.string.ov_moving), 15, Ui.TEXT), ui.spaced(4, 0, 12, 0));
        row.addView(ui.choices(new String[]{ui.string(R.string.ov_moving_one), ui.string(R.string.ov_moving_group)}, manager.together ? 1 : 0, picked -> {
            manager.together = picked == 1;
            // The row that was tapped is made anew
            post(() -> select(null));
        }));
        body.addView(row);
    }

    private void fillGroup() {
        addMoving();
        body.addView(ui.note(ui.string(R.string.ov_group_help)));
        Ui.Flow more = new Ui.Flow(ui.context, ui.dp(8));
        List<OverlayItem> left = layout().half(false, manager.area()), right = layout().half(true, manager.area()), all = new ArrayList<>(layout().items);
        if (!left.isEmpty()) more.addView(ui.button(0, ui.string(R.string.ov_group_left), false, () -> choose(left)));
        if (!right.isEmpty()) more.addView(ui.button(0, ui.string(R.string.ov_group_right), false, () -> choose(right)));
        more.addView(ui.button(0, ui.string(R.string.ov_group_all), false, () -> choose(all)));
        body.addView(more);
        OverlayItem first = null;
        for (OverlayItem item : group) if (first == null && !item.isZone()) first = item;
        if (first == null) return;
        boolean[] remembered = new boolean[1];
        // Told by the button that was touched first
        float width = place(first).width();
        body.addView(ui.slider(ui.string(R.string.ov_group_size), 40, 400, 2, Math.round(width * 10),
                v -> String.format(Locale.getDefault(), "%.1f mm", v / 10f), v -> {
                    if (!remembered[0]) remember();
                    remembered[0] = true;
                    moveGroup(0, 0, limitGroup(v / 10f / width));
                }, () -> {
                    remembered[0] = false;
                    fill();
                }));
    }

    private void moveGroup(float x, float y, float factor) {
        layout().move(from, group, x, y, factor, manager.area());
        manager.placeItems();
        invalidate();
    }

    /** No button becomes too small to hit or larger than a stick may be. */
    private float limitGroup(float factor) {
        List<RectF> places = from.places(manager.area());
        for (OverlayItem item : group) {
            RectF r = places.get(layout().items.indexOf(item));
            factor = Math.min(Math.max(factor, SMALLEST / Math.min(r.width(), r.height())), (item.isZone() ? 200 : LARGEST) / Math.max(r.width(), r.height()));
        }
        return factor;
    }

    private void fillSelected() {
        OverlayItem item = selected;
        RectF now = place(item);
        float shape = now.height() / now.width();
        boolean button = item.type.equals(OverlayItem.BUTTON);
        Ui.Flow actions = new Ui.Flow(ui.context, ui.dp(8));
        if (button) {
            actions.addView(ui.button(R.drawable.ic_ov_edit, ui.string(R.string.ov_edit_keys), false, () ->
                    manager.openLayer(new ShortcutEditor(manager, item, edited -> {
                        remember();
                        item.steps.clear();
                        item.steps.addAll(edited.steps);
                        item.label = edited.label;
                        item.toggle = edited.toggle;
                        item.repeat = edited.repeat;
                        manager.rebuildItems();
                        select(item);
                    }))));
        }
        actions.addView(ui.button(R.drawable.ic_ov_copy, ui.string(R.string.ov_duplicate), false, () -> {
            OverlayItem copy = item.copy();
            insert(copy, place(item));
        }));
        if (!item.isZone()) actions.addView(ui.button(R.drawable.ic_ov_group, ui.string(R.string.ov_moving_group), false, () -> {
            manager.together = true;
            choose(layout().cluster(item, manager.area()));
        }));
        actions.addView(ui.button(R.drawable.ic_ov_delete, ui.string(R.string.ov_delete), false, () -> {
            remember();
            layout().items.remove(item);
            manager.rebuildItems();
            select(null);
        }));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = ui.dp(4);
        body.addView(actions, params);
        boolean[] remembered = new boolean[1];
        if (item.isZone()) body.addView(ui.note(ui.string(R.string.ov_zone_hint)));
        else body.addView(ui.slider(ui.string(R.string.ov_size), 40, 400, 2, Math.round(now.width() * 10),
                v -> String.format(Locale.getDefault(), "%.1f mm", v / 10f), v -> {
                    if (!remembered[0]) remember();
                    remembered[0] = true;
                    RectF r = place(item);
                    float w = v / 10f, h = Math.max(3, w * shape);
                    put(item, new RectF(r.centerX() - w / 2, r.centerY() - h / 2, r.centerX() + w / 2, r.centerY() + h / 2));
                }, () -> remembered[0] = false));
        if (!item.isZone()) body.addView(ui.toggle(ui.string(R.string.ov_own_opacity), null, item.opacity != null, on -> {
            remember();
            item.opacity = on ? layout().opacity : null;
            manager.applyItemLook();
            fill();
        }));
        if (item.opacity != null && !item.isZone()) {
            body.addView(manager.clearness(R.string.ov_opacity, item.opacity, v -> {
                item.opacity = v;
                manager.applyItemLook();
            }, null));
        }
        if (!item.type.equals(OverlayItem.DPAD)) fillGestures(item, button);
        body.addView(ui.heading(ui.string(R.string.ov_shape)));
        body.addView(LayoutSheets.shapes(manager, button ? ButtonShape.BUTTONS : item.type.equals(OverlayItem.DPAD) ? ButtonShape.DPADS : ButtonShape.STICKS,
                item.shape, button ? OverlayItem.button(item.isMacro() ? InputCodes.PAD_X : item.steps.get(0).codes.get(0)) : item, true, picked -> {
                    remember();
                    item.shape = picked;
                    if (button) suit(item);
                    manager.applyItemLook();
                    invalidate();
                }));
        if (item.type.equals(OverlayItem.STICK)) {
            body.addView(ui.toggle(ui.string(R.string.ov_free_stick), ui.string(R.string.ov_free_stick_hint), item.free, on -> {
                remember();
                item.free = on;
                manager.rebuildItems();
            }));
        }
    }

    /** One place for the finger, several things to do with it. */
    private void fillGestures(OverlayItem item, boolean button) {
        gestures = ui.heading(ui.string(R.string.ov_gestures));
        body.addView(gestures);
        body.addView(ui.note(ui.string(button ? R.string.ov_gestures_button : R.string.ov_gestures_stick)));
        body.addView(ui.button(R.drawable.ic_ov_info, ui.string(R.string.ov_recipes), false, this::showRecipes), ui.spaced(0, 2, 0, 6));
        if (button) {
            gesture(item, OverlayItem.HOLD, R.string.ov_on_hold);
            String[] targets = {"", OverlayItem.PAD_RIGHT, OverlayItem.PAD_LEFT, OverlayItem.MOUSE, OverlayItem.WAYS};
            option(R.string.ov_drag, R.string.ov_drag_hint, new String[]{ui.string(R.string.ov_nothing), ui.string(R.string.ov_right_stick),
                    ui.string(R.string.ov_left_stick), ui.string(R.string.ov_tab_mouse_only), ui.string(R.string.ov_ways)},
                    java.util.Arrays.asList(targets).indexOf(item.drag), picked -> {
                        item.drag = targets[picked];
                        if (item.drag.equals(OverlayItem.WAYS) && !hasWays(item)) item.faceWays();
                        fill();
                    });
            if (item.drag.equals(OverlayItem.WAYS)) {
                int[] names = {R.string.ov_on_up, R.string.ov_on_down, R.string.ov_on_left, R.string.ov_on_right};
                for (int i = 0; i < 4; i++) gesture(item, OverlayItem.WAY[i], names[i]);
                body.addView(ui.toggle(ui.string(R.string.ov_ways_with), ui.string(R.string.ov_ways_with_hint), !item.alone, on -> {
                    remember();
                    item.alone = !on;
                    manager.rebuildItems();
                }));
                return;
            }
            if (item.drag.isEmpty()) return;
            addCamera(item);
        } else {
            if (item.isGamepad()) {
                String[] targets = {OverlayItem.PAD_LEFT, OverlayItem.PAD_RIGHT, OverlayItem.MOUSE};
                option(R.string.ov_moves, 0, new String[]{ui.string(R.string.ov_left_stick), ui.string(R.string.ov_right_stick), ui.string(R.string.ov_tab_mouse_only)},
                        java.util.Arrays.asList(targets).indexOf(item.target), picked -> {
                            item.target = targets[picked];
                            fill();
                        });
            }
            addCamera(item);
            gesture(item, OverlayItem.TAP, R.string.ov_on_tap);
            gesture(item, OverlayItem.TWICE, R.string.ov_on_twice);
            gesture(item, OverlayItem.HOLD, R.string.ov_on_rest);
            // Swiping has no edge to push beyond
            if (item.camera(layout()).equals(OverlayItem.TILT)) gesture(item, OverlayItem.RIM, R.string.ov_on_rim);
        }
        boolean[] remembered = new boolean[1];
        body.addView(ui.slider(ui.string(R.string.ov_gain), 30, 300, 10, item.gain, v -> v + "%", v -> {
            if (!remembered[0]) remember();
            remembered[0] = true;
            item.gain = v;
        }, () -> remembered[0] = false));
    }

    /** From an area that is dragged to one that is swiped, and back. */
    private void addCamera(OverlayItem item) {
        if (!item.turnsCamera()) return;
        // The mouse is a choice above already
        String[] names = java.util.Arrays.copyOf(LayoutSheets.cameras(ui), layout().camera.equals(OverlayItem.MOUSE) ? 3 : 2);
        option(R.string.ov_camera, 0, names, LayoutSheets.CAMERAS.indexOf(item.camera(layout())), picked -> {
            item.camera(LayoutSheets.CAMERAS.get(picked), layout());
            fill();
        });
        body.addView(ui.button(R.drawable.ic_ov_camera, ui.string(R.string.ov_camera_all), false, () -> LayoutSheets.camera(manager, this::noteFromSheet)), ui.spaced(0, 2, 0, 6));
    }

    private static boolean hasWays(OverlayItem item) {
        for (String way : OverlayItem.WAY) {
            if (item.more.containsKey(way)) return true;
        }
        return false;
    }

    /** What a gesture presses: any key, combination or macro. */
    private void gesture(OverlayItem item, String gesture, int title) {
        OverlayItem action = item.more.get(gesture);
        LinearLayout row = ui.row();
        row.setPadding(ui.dp(4), ui.dp(3), 0, ui.dp(3));
        row.addView(ui.text(ui.string(title), 15, Ui.TEXT), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        String name = action == null ? ui.string(R.string.ov_nothing) : action.title(ui.context);
        TextView pick = ui.button(0, name, action != null, () -> manager.openLayer(new ShortcutEditor(manager, action, edited -> setGesture(item, gesture, edited))));
        pick.setMaxWidth(ui.dp(130));
        pick.setContentDescription(ui.string(title) + ": " + name);
        row.addView(pick);
        if (action != null) {
            ImageView clear = ui.iconButton(R.drawable.ic_ov_close, ui.string(R.string.ov_delete) + " " + ui.string(title), Ui.HINT, () -> setGesture(item, gesture, null));
            clear.setPadding(ui.dp(9), ui.dp(9), ui.dp(9), ui.dp(9));
            row.addView(clear, new LinearLayout.LayoutParams(ui.dp(38), ui.dp(38)));
        }
        body.addView(row);
    }

    private void setGesture(OverlayItem item, String gesture, OverlayItem action) {
        remember();
        item.on(gesture, action);
        manager.rebuildItems();
        fill();
    }

    private void option(int title, int hint, String[] names, int chosen, Ui.OnInt pick) {
        body.addView(ui.text(ui.string(title), 15, Ui.TEXT), ui.spaced(4, 8, 0, 0));
        if (hint != 0) body.addView(ui.text(ui.string(hint), 12, Ui.HINT), ui.spaced(4, 0, 0, 0));
        body.addView(ui.choices(names, Math.max(0, chosen), index -> {
            remember();
            pick.set(index);
            manager.rebuildItems();
        }));
    }

    /** Capsules and shoulder buttons are wide, round ones are not. */
    private void suit(OverlayItem item) {
        RectF r = place(item);
        float w = r.width(), h = r.height();
        if ((item.shape.equals(ButtonShape.PILL) || item.shape.equals(ButtonShape.SHOULDER)) && w < h * 1.25f) {
            r.inset(-w * 0.3f, h * 0.05f);
        } else if (isRound(item) && Math.abs(w - h) > 0.1f) {
            float half = (float) Math.sqrt(w * h) / 2;
            r.set(r.centerX() - half, r.centerY() - half, r.centerX() + half, r.centerY() + half);
        } else {
            return;
        }
        put(item, r);
        // The size slider starts from the new form
        post(() -> select(item));
    }

    private static boolean isRound(OverlayItem item) {
        return item.shape.equals(ButtonShape.ROUND) || item.shape.equals(ButtonShape.DIAMOND) || item.shape.equals(ButtonShape.HEXAGON);
    }

    private void add() {
        LayoutSheets.add(manager,
                () -> manager.openLayer(new ShortcutEditor(manager, null, item -> insert(item, null))), this::addZone,
                item -> insert(item, null));
    }

    private void addZone() {
        boolean swipes = layout().camera.equals(OverlayItem.SWIPE);
        LayoutSheets.zones(manager, swipes ? OverlayItem.SWIPE : OverlayItem.PAD_RIGHT, this::draw, this::insertAt);
    }

    /** Examples that are taken over into the selected button, or become a button of their own. */
    private void showRecipes() {
        Recipes.open(manager, selected, this::addZone, (sample, onto) -> {
            if (onto) {
                remember();
                sample.giveTo(selected);
                manager.rebuildItems();
                select(selected);
            } else {
                insert(sample, null);
            }
            // What the example has set is further down
            View shown = gestures;
            post(() -> scroll.scrollTo(0, shown.getTop()));
        });
    }

    private void draw(OverlayItem item) {
        select(null);
        drawing = item;
        drawn = null;
        card.setVisibility(GONE);
        // Only its cross takes touches: a frame may start on the words
        hint = ui.row();
        hint.setBackground(Ui.round(0xE614161B, ui.dp(22)));
        hint.setPadding(ui.dp(16), 0, ui.dp(2), 0);
        hint.addView(ui.text(ui.context.getString(R.string.ov_zone_draw_hint, ui.string(item.target.equals(OverlayItem.PAD_LEFT) ? R.string.ov_left_stick :
                item.target.equals(OverlayItem.PAD_RIGHT) ? R.string.ov_right_stick : R.string.ov_tab_mouse_only)), 14, Ui.TEXT));
        ImageView cross = ui.iconButton(R.drawable.ic_ov_close, ui.string(android.R.string.cancel), Ui.HINT, this::stopDrawing);
        cross.setPadding(ui.dp(10), ui.dp(10), ui.dp(10), ui.dp(10));
        hint.addView(cross, new LinearLayout.LayoutParams(ui.dp(42), ui.dp(42)));
        LayoutParams params = new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL);
        params.topMargin = ui.dp(16);
        addView(hint, params);
        invalidate();
    }

    /** Returns whether there was something to stop. */
    boolean stopDrawing() {
        if (drawing == null) return false;
        drawing = null;
        drawn = null;
        removeView(hint);
        card.setVisibility(VISIBLE);
        invalidate();
        return true;
    }

    private void drawArea(MotionEvent event, float x, float y) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                grabX = x;
                grabY = y;
            case MotionEvent.ACTION_MOVE:
                drawn = new RectF(Math.min(grabX, x), Math.min(grabY, y), Math.max(grabX, x), Math.max(grabY, y));
                drawn.intersect(0, 0, manager.areaWidthMm(), manager.areaHeightMm());
                break;
            case MotionEvent.ACTION_UP:
                OverlayItem item = drawing;
                RectF r = drawn;
                drawn = null;
                if (r == null || r.width() < SMALLEST_ZONE || r.height() < SMALLEST_ZONE) {
                    android.widget.Toast.makeText(manager.activity, R.string.ov_zone_small, android.widget.Toast.LENGTH_SHORT).show();
                    break;
                }
                stopDrawing();
                insertAt(item, r);
                break;
            case MotionEvent.ACTION_CANCEL:
                drawn = null;
                break;
        }
        invalidate();
    }

    private void insertAt(OverlayItem item, RectF r) {
        remember();
        layout().items.add(item);
        layout().setPlace(item, r, manager.areaWidthMm(), manager.areaHeightMm());
        manager.rebuildItems();
        select(item);
    }

    /** Next to the given place, or in the upper middle for something new. */
    private void insert(OverlayItem item, RectF beside) {
        float width = manager.areaWidthMm(), height = manager.areaHeightMm(), u = OverlayLayout.unit(width, height) * manager.area().size;
        RectF r;
        if (beside != null) {
            r = new RectF(beside);
            r.offset(beside.right + beside.width() + 1 < width ? beside.width() + 1 : -beside.width() - 1, 0);
        } else {
            boolean button = item.type.equals(OverlayItem.BUTTON), pad = item.isGamepad();
            float w = button ? pad ? u : u * 1.35f : u * 2.8f, h = button ? pad ? u : u * 0.85f : u * 2.8f;
            r = new RectF(width / 2 - w / 2, height * 0.24f - h / 2, width / 2 + w / 2, height * 0.24f + h / 2);
            for (int tries = 0; tries < 12 && overlaps(r); tries++) {
                r.offset(w + 1, 0);
                if (r.right > width) r.offset(-width / 2, h + 1);
            }
        }
        insertAt(item, r);
    }

    private boolean overlaps(RectF r) {
        for (RectF other : layout().places(manager.area())) {
            if (RectF.intersects(r, other)) return true;
        }
        return false;
    }

    private void put(OverlayItem item, RectF r) {
        layout().put(from, item, r, manager.area());
        manager.placeItems();
        invalidate();
    }

    private OverlayItem itemAt(float x, float y) {
        List<OverlayItem> items = layout().items;
        List<RectF> places = layout().places(manager.area());
        for (int i = items.size() - 1; i >= 0; i--) {
            // Things lying on a wide camera area come first
            if (places.get(i).contains(x, y) && !items.get(i).isZone()) return items.get(i);
        }
        List<OverlayItem> stacked = layout().stacked();
        for (int i = stacked.size() - 1; i >= 0; i--) {
            if (places.get(items.indexOf(stacked.get(i))).contains(x, y)) return stacked.get(i);
        }
        return null;
    }

    private static boolean isSquare(OverlayItem item) {
        if (item.isZone()) return false;
        if (!item.type.equals(OverlayItem.BUTTON) || isRound(item)) return true;
        return item.shape.isEmpty() && item.isGamepad() && Math.abs(item.landscape == null ? 0 : item.landscape.width - item.landscape.height) < 0.1f;
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        float x = event.getX() / mm.x, y = event.getY() / mm.y;
        if (drawing != null) {
            drawArea(event, x, y);
            return true;
        }
        if (manager.together) {
            touchGroup(event, x, y);
            return true;
        }
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                gesture = 0;
                changed = false;
                if (selected != null) {
                    RectF r = place(selected);
                    if (Math.hypot(x - r.right, y - r.bottom) < 4) gesture = RESIZE;
                }
                if (gesture == 0) {
                    OverlayItem hit = itemAt(x, y);
                    if (hit != selected) select(hit);
                    gesture = hit == null ? 0 : DRAG;
                }
                if (selected != null) startPlace = place(selected);
                grabX = x;
                grabY = y;
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
                if (selected != null && event.getPointerCount() == 2) {
                    gesture = PINCH;
                    startPlace = place(selected);
                    startSpread = spread(event);
                }
                break;
            case MotionEvent.ACTION_MOVE:
                if (gesture == 0 || selected == null) break;
                if (!changed) {
                    float moved = gesture == PINCH ? Math.abs(spread(event) - startSpread) : (float) Math.hypot(x - grabX, y - grabY);
                    if (moved < 0.8f) break;
                    remember();
                    changed = true;
                }
                RectF r = new RectF(startPlace);
                if (gesture == DRAG) {
                    r.offset(x - grabX, y - grabY);
                    snap(r);
                } else if (gesture == RESIZE) {
                    float w = limit(r.width() + x - grabX), h = limit(r.height() + y - grabY);
                    if (isSquare(selected)) w = h = Math.max(w, h);
                    r.right = r.left + w;
                    r.bottom = r.top + h;
                } else if (event.getPointerCount() >= 2) {
                    float scale = spread(event) / Math.max(1, startSpread);
                    float w = limit(r.width() * scale), h = limit(r.height() * scale);
                    r.set(r.centerX() - w / 2, r.centerY() - h / 2, r.centerX() + w / 2, r.centerY() + h / 2);
                } else {
                    break;
                }
                put(selected, r);
                break;
            case MotionEvent.ACTION_POINTER_UP:
                gesture = 0;
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                gesture = 0;
                guideX = guideY = null;
                if (changed) fill();
                invalidate();
                break;
        }
        return true;
    }

    /** Pulling a button takes its group along, a tap adds it to the group or leaves it out. */
    private void touchGroup(MotionEvent event, float x, float y) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                gesture = 0;
                changed = false;
                touched = null;
                RectF frame = around();
                if (!group.isEmpty() && Math.hypot(x - frame.right, y - frame.bottom) < 4) {
                    gesture = RESIZE;
                } else {
                    touched = itemAt(x, y);
                    if (touched != null) gesture = DRAG;
                    else if (!group.isEmpty()) choose(new ArrayList<>());
                    if (touched != null && group.isEmpty()) {
                        choose(layout().cluster(touched, manager.area()));
                        touched = null;
                    }
                }
                startPlace = around();
                grabX = x;
                grabY = y;
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
                if (group.isEmpty() || event.getPointerCount() != 2) break;
                gesture = PINCH;
                touched = null;
                startPlace = around();
                startSpread = spread(event);
                changed = false;
                break;
            case MotionEvent.ACTION_MOVE:
                if (gesture == 0 || gesture == PINCH && event.getPointerCount() < 2) break;
                if (!changed) {
                    if ((gesture == PINCH ? Math.abs(spread(event) - startSpread) : Math.hypot(x - grabX, y - grabY)) < 0.8f) break;
                    if (touched != null && !group.contains(touched)) choose(layout().cluster(touched, manager.area()));
                    startPlace = around();
                    remember();
                    changed = true;
                }
                if (gesture == DRAG) {
                    RectF r = new RectF(startPlace);
                    r.offset(x - grabX, y - grabY);
                    snap(r);
                    moveGroup(r.left - startPlace.left, r.top - startPlace.top, 1);
                } else if (gesture == PINCH) {
                    moveGroup(0, 0, limitGroup(spread(event) / Math.max(1, startSpread)));
                } else {
                    // The upper left corner stays
                    float w = startPlace.width(), h = startPlace.height();
                    float factor = limitGroup(Math.max((w + x - grabX) / w, (h + y - grabY) / h));
                    moveGroup(w * (factor - 1) / 2, h * (factor - 1) / 2, factor);
                }
                break;
            case MotionEvent.ACTION_POINTER_UP:
                gesture = 0;
                break;
            case MotionEvent.ACTION_UP:
                if (gesture == DRAG && !changed && touched != null) {
                    List<OverlayItem> now = new ArrayList<>(group);
                    if (!now.remove(touched)) now.add(touched);
                    choose(now);
                }
            case MotionEvent.ACTION_CANCEL:
                gesture = 0;
                guideX = guideY = null;
                if (changed) fill();
                invalidate();
                break;
        }
    }

    private float spread(MotionEvent event) {
        return event.getPointerCount() < 2 ? 0 : (float) Math.hypot((event.getX(0) - event.getX(1)) / mm.x, (event.getY(0) - event.getY(1)) / mm.y);
    }

    private float limit(float size) {
        return Math.max(SMALLEST, Math.min(selected.isZone() ? 200 : LARGEST, size));
    }

    /** Lines up with the edges and centers of the other buttons. */
    private void snap(RectF r) {
        guideX = guideY = null;
        float bestX = SNAP, bestY = SNAP, moveX = 0, moveY = 0;
        List<RectF> places = layout().places(manager.area()), others = new ArrayList<>();
        for (int i = 0; i < places.size(); i++) {
            OverlayItem item = layout().items.get(i);
            if (item != selected && !group.contains(item)) others.add(places.get(i));
        }
        float middle = manager.areaWidthMm() / 2;
        others.add(new RectF(middle, -1000, middle, -1000));
        for (RectF o : others) {
            float[] mine = {r.left, r.centerX(), r.right}, its = {o.left, o.centerX(), o.right};
            float[] mineY = {r.top, r.centerY(), r.bottom}, itsY = {o.top, o.centerY(), o.bottom};
            for (int i = 0; i < 3; i++) {
                if (Math.abs(its[i] - mine[i]) < bestX) {
                    bestX = Math.abs(its[i] - mine[i]);
                    moveX = its[i] - mine[i];
                    guideX = its[i];
                }
                if (Math.abs(itsY[i] - mineY[i]) < bestY) {
                    bestY = Math.abs(itsY[i] - mineY[i]);
                    moveY = itsY[i] - mineY[i];
                    guideY = itsY[i];
                }
            }
        }
        r.offset(moveX, moveY);
    }

    private void drawFrame(Canvas canvas, OverlayItem item, RectF r, float corner) {
        if (item.isZone()) {
            int line = paint.getColor();
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Look.alpha(Ui.ACCENT, .16));
            canvas.drawRoundRect(r.left * mm.x, r.top * mm.y, r.right * mm.x, r.bottom * mm.y, corner, corner, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setColor(line);
        }
        boolean round = Math.abs(r.width() - r.height()) < 0.2f && (item.type.equals(OverlayItem.STICK) || item.type.equals(OverlayItem.BUTTON) &&
                ButtonShape.of(item.shape, layout().shape, item.singleCode(), r.width(), r.height()).equals(ButtonShape.ROUND));
        if (round) corner = r.width() / 2 * mm.x;
        canvas.drawRoundRect(r.left * mm.x, r.top * mm.y, r.right * mm.x, r.bottom * mm.y, corner, corner, paint);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        canvas.drawColor(0x40000000);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1, 0.12f * mm.x));
        paint.setColor(0x59FFFFFF);
        float corner = 1.2f * mm.x;
        List<OverlayItem> items = layout().items;
        List<RectF> places = layout().places(manager.area());
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i) != selected && !group.contains(items.get(i))) drawFrame(canvas, items.get(i), places.get(i), corner);
        }
        paint.setColor(Ui.ACCENT);
        if (guideX != null) canvas.drawLine(guideX * mm.x, 0, guideX * mm.x, getHeight(), paint);
        if (guideY != null) canvas.drawLine(0, guideY * mm.y, getWidth(), guideY * mm.y, paint);
        if (drawn != null) {
            paint.setStrokeWidth(0.4f * mm.x);
            drawFrame(canvas, drawing, drawn, corner);
        }
        if (!group.isEmpty()) {
            RectF all = around();
            canvas.drawRoundRect(all.left * mm.x, all.top * mm.y, all.right * mm.x, all.bottom * mm.y, corner * 2, corner * 2, paint);
            paint.setStrokeWidth(0.4f * mm.x);
            for (OverlayItem item : group) drawFrame(canvas, item, places.get(items.indexOf(item)), corner);
            paint.setStyle(Paint.Style.FILL);
            canvas.drawCircle(all.right * mm.x, all.bottom * mm.y, 1.5f * mm.x, paint);
        }
        if (selected != null) {
            RectF r = places.get(items.indexOf(selected));
            paint.setStrokeWidth(0.4f * mm.x);
            drawFrame(canvas, selected, r, corner);
            paint.setStyle(Paint.Style.FILL);
            canvas.drawCircle(r.right * mm.x, r.bottom * mm.y, 1.5f * mm.x, paint);
        }
    }
}

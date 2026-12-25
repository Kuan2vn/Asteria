package com.limelight;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.limelight.overlay.Ui;

import java.util.ArrayList;
import java.util.List;

/** Lets the user choose and order what the Back menu shows first. Every change is kept at once. */
public final class QuickMenuArranger extends RecyclerView.Adapter<QuickMenuArranger.Row> {
    /** Heading of the second section. The first heading is always row 0, so it needs no mark of its own. */
    private static final Object OTHER = new Object(), QUICK = new Object();

    static final class Row extends RecyclerView.ViewHolder {
        ImageView icon, button;

        Row(FrameLayout view) {
            super(view);
        }
    }

    private final Ui ui;
    private final List<Object> rows = new ArrayList<>();
    private final ItemTouchHelper drag = new ItemTouchHelper(new ItemTouchHelper.SimpleCallback(ItemTouchHelper.UP | ItemTouchHelper.DOWN, 0) {
        @Override
        public int getMovementFlags(@NonNull RecyclerView list, @NonNull RecyclerView.ViewHolder row) {
            boolean item = row.getBindingAdapterPosition() >= 0 && rows.get(row.getBindingAdapterPosition()) instanceof QuickMenu.Item;
            return item ? super.getMovementFlags(list, row) : 0;
        }

        @Override
        public boolean onMove(@NonNull RecyclerView list, @NonNull RecyclerView.ViewHolder row, @NonNull RecyclerView.ViewHolder target) {
            int to = target.getBindingAdapterPosition();
            if (!move(row.getBindingAdapterPosition(), to)) return false;
            // Shows at once which section the row is over. Binding it again would end the drag.
            dress((Row) row, (QuickMenu.Item) rows.get(to));
            return true;
        }

        @Override
        public void onSwiped(@NonNull RecyclerView.ViewHolder row, int direction) {
        }

        @Override
        public void onSelectedChanged(RecyclerView.ViewHolder row, int state) {
            super.onSelectedChanged(row, state);
            if (state == ItemTouchHelper.ACTION_STATE_DRAG && row != null) {
                row.itemView.setBackground(Ui.round(Ui.RAISED, ui.dp(12)));
            }
        }

        @Override
        public void clearView(@NonNull RecyclerView list, @NonNull RecyclerView.ViewHolder row) {
            super.clearView(list, row);
            row.itemView.setBackground(null);
        }
    });

    QuickMenuArranger(Ui ui) {
        this.ui = ui;
        load();
    }

    /** @param done runs when the user is finished, may be null */
    public static AlertDialog show(Activity screen, Runnable done) {
        Ui ui = new Ui(screen);
        QuickMenuArranger arranger = new QuickMenuArranger(ui);
        RecyclerView list = new RecyclerView(ui.context);
        list.setLayoutManager(new LinearLayoutManager(ui.context));
        list.setAdapter(arranger);
        arranger.drag.attachToRecyclerView(list);

        AlertDialog[] dialog = new AlertDialog[1];
        LinearLayout footer = ui.row();
        LinearLayout.LayoutParams half = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        half.rightMargin = ui.dp(10);
        footer.addView(ui.button(R.drawable.ic_ov_reset, ui.string(R.string.qm_arrange_reset), false, arranger::reset), half);
        footer.addView(ui.button(R.drawable.ic_ov_check, ui.string(R.string.qm_arrange_done), true, () -> {
            dialog[0].dismiss();
            if (done != null) done.run();
        }), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        dialog[0] = ui.card(screen, ui.string(R.string.qm_arrange), null, list, footer, 460);
        return dialog[0];
    }

    private void load() {
        QuickMenu menu = QuickMenu.load(ui.context);
        rows.clear();
        rows.add(QUICK);
        rows.addAll(menu.quick);
        rows.add(OTHER);
        rows.addAll(menu.other);
    }

    @SuppressLint("NotifyDataSetChanged")
    void reset() {
        QuickMenu.reset(ui.context);
        load();
        notifyDataSetChanged();
    }

    private void save() {
        List<QuickMenu.Item> quick = new ArrayList<>(), other = new ArrayList<>();
        List<QuickMenu.Item> section = quick;
        for (Object row : rows) {
            if (row == OTHER) section = other;
            else if (row instanceof QuickMenu.Item) section.add((QuickMenu.Item) row);
        }
        QuickMenu.save(ui.context, quick, other);
    }

    boolean move(int from, int to) {
        // Nothing goes above the first heading
        if (from <= 0 || to <= 0 || from == to) return false;
        rows.add(to, rows.remove(from));
        notifyItemMoved(from, to);
        save();
        return true;
    }

    /** Sends an item to the end of the first section, or to the start of the second. */
    void switchSection(QuickMenu.Item item) {
        int from = rows.indexOf(item), divider = rows.indexOf(OTHER);
        // Either way the item ends up where the heading was, and the heading makes room
        move(from, divider);
        notifyItemChanged(divider);
    }

    int indexOf(QuickMenu.Item item) {
        return rows.indexOf(item);
    }

    @Override
    public int getItemCount() {
        return rows.size();
    }

    @NonNull
    @Override
    public Row onCreateViewHolder(@NonNull ViewGroup parent, int type) {
        FrameLayout frame = new FrameLayout(ui.context);
        frame.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return new Row(frame);
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public void onBindViewHolder(@NonNull Row holder, int position) {
        FrameLayout frame = (FrameLayout) holder.itemView;
        frame.removeAllViews();
        Object what = rows.get(position);
        if (!(what instanceof QuickMenu.Item)) {
            LinearLayout words = ui.column();
            words.addView(ui.heading(ui.string(what == OTHER ? R.string.qm_other : R.string.quick_menu_title)));
            words.addView(ui.note(ui.string(what == OTHER ? R.string.qm_arrange_other_hint : R.string.qm_arrange_quick_hint)));
            frame.addView(words);
            return;
        }
        QuickMenu.Item item = (QuickMenu.Item) what;
        LinearLayout row = ui.row();
        row.setMinimumHeight(ui.dp(46));

        ImageView handle = new ImageView(ui.context);
        handle.setImageDrawable(ui.icon(R.drawable.ic_set_menu, Ui.HINT));
        handle.setScaleType(ImageView.ScaleType.CENTER);
        handle.setOnTouchListener((view, event) -> {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) drag.startDrag(holder);
            return false;
        });
        row.addView(handle, new LinearLayout.LayoutParams(ui.dp(44), ui.dp(44)));

        holder.icon = new ImageView(ui.context);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(ui.dp(22), ui.dp(22));
        params.setMargins(ui.dp(4), 0, ui.dp(14), 0);
        row.addView(holder.icon, params);

        TextView name = ui.text(ui.string(item.title), 15, Ui.TEXT);
        row.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        holder.button = ui.iconButton(R.drawable.ic_ov_remove, null, Ui.TEXT, () -> switchSection(item));
        row.addView(holder.button, new LinearLayout.LayoutParams(ui.dp(44), ui.dp(44)));
        dress(holder, item);
        frame.addView(row);
    }

    /** What depends on the section the item is in. */
    private void dress(Row row, QuickMenu.Item item) {
        boolean quick = rows.indexOf(item) < rows.indexOf(OTHER);
        row.icon.setImageDrawable(ui.icon(item.icon, quick ? Ui.ACCENT : Ui.HINT));
        row.button.setImageDrawable(ui.icon(quick ? R.drawable.ic_ov_remove : R.drawable.ic_ov_add, Ui.TEXT));
        row.button.setContentDescription(ui.string(quick ? R.string.qm_arrange_hide : R.string.qm_arrange_show) + ": " + ui.string(item.title));
    }
}

package com.limelight.look;

import android.app.Activity;
import android.app.AlertDialog;
import android.widget.LinearLayout;

import com.limelight.overlay.Ui;

/** What can be done with one PC or game, on a card. */
public final class ItemMenu {
    private final Activity screen;
    private final Ui ui;
    private final Ui.OnInt picked;
    private final LinearLayout list;
    private AlertDialog dialog;

    public ItemMenu(Activity screen, Ui.OnInt picked) {
        this.screen = screen;
        this.picked = picked;
        ui = new Ui(screen);
        list = ui.column();
    }

    public void add(int icon, int id, int title) {
        list.addView(ui.entry(icon, ui.string(title), null, Ui.TEXT, () -> pick(id)));
    }

    public void remove(int icon, int id, int title) {
        list.addView(ui.entry(icon, ui.string(title), null, Ui.WARNING, () -> pick(id)));
    }

    public void toggle(int icon, int id, int title, boolean on) {
        list.addView(ui.toggle(icon, ui.string(title), null, on, now -> pick(id)));
    }

    private void pick(int id) {
        dialog.dismiss();
        picked.set(id);
    }

    public void show(String title, String note, Runnable closed) {
        if (note != null) list.addView(ui.note(note), 0);
        dialog = ui.card(screen, title, null, list, null, 420);
        if (closed != null) dialog.setOnDismissListener(gone -> closed.run());
    }
}

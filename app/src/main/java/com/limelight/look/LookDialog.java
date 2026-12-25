package com.limelight.look;

import android.app.AlertDialog;
import android.app.Dialog;
import android.app.ProgressDialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.widget.Button;
import android.widget.ProgressBar;

import com.limelight.overlay.Ui;

/** The dialog of the system on a card of the chosen look. For questions and messages; pages of settings use {@link Ui#card}. */
public final class LookDialog extends AlertDialog.Builder {
    public LookDialog(Context context) {
        super(context, theme(context));
    }

    public static int theme(Context context) {
        Look.load(context);
        return Look.now.light ? android.R.style.Theme_Material_Light_Dialog_Alert : android.R.style.Theme_Material_Dialog_Alert;
    }

    @Override
    public AlertDialog create() {
        AlertDialog dialog = super.create();
        Look.dress(dialog);
        dialog.setOnShowListener(shown -> paint(dialog));
        return dialog;
    }

    /** The parts of a dialog only exist once it is shown. */
    public static void paint(Dialog dialog) {
        if (dialog instanceof AlertDialog) {
            for (int which : new int[]{Dialog.BUTTON_POSITIVE, Dialog.BUTTON_NEGATIVE, Dialog.BUTTON_NEUTRAL}) {
                Button button = ((AlertDialog) dialog).getButton(which);
                if (button == null) continue;
                button.setTextColor(which == Dialog.BUTTON_POSITIVE ? Ui.ACCENT : Ui.HINT);
                button.setAllCaps(false);
            }
        }
        if (dialog instanceof ProgressDialog) {
            ProgressBar bar = dialog.findViewById(android.R.id.progress);
            if (bar != null) bar.setIndeterminateTintList(ColorStateList.valueOf(Ui.ACCENT));
        }
    }
}

package com.limelight.look;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.StateListDrawable;
import android.view.View;
import android.widget.AbsListView;
import android.widget.ImageView;

import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.limelight.R;
import com.limelight.overlay.Ui;

/** Paints the parts that the pages made from layout files have in common. */
public final class Page {
    private Page() {
    }

    public static void icons(ImageView... buttons) {
        for (ImageView button : buttons) {
            button.setImageTintList(ColorStateList.valueOf(Look.now.text));
            button.setBackground(Block.touch(button, 22));
        }
    }

    /** A card that can be pressed or, with a remote, focused. */
    public static void card(View view, boolean pressable) {
        view.setBackground(pressable ? Block.pressable(view, Block.CARD, -1, 0) : new Block(view, Block.CARD, -1, 0));
    }

    public static void field(android.widget.EditText field) {
        Ui ui = new Ui(field.getContext());
        android.widget.EditText model = ui.field("", "");
        field.setBackground(model.getBackground());
        field.setTextColor(Look.now.text);
        field.setHintTextColor(Look.now.hint);
        field.setPadding(model.getPaddingLeft(), model.getPaddingTop(), model.getPaddingRight(), model.getPaddingBottom());
    }

    /** A round button over a list; with the name of the active profile it becomes longer. */
    public static void profile(ExtendedFloatingActionButton button, String name) {
        button.setBackgroundTintList(ColorStateList.valueOf(Look.now.fill));
        button.setIconTint(ColorStateList.valueOf(Look.now.onFill));
        button.setTextColor(Look.now.onFill);
        if (name.isEmpty()) {
            button.shrink();
        } else {
            button.setText(name);
            button.extend();
        }
    }

    public static void round(FloatingActionButton button) {
        button.setBackgroundTintList(ColorStateList.valueOf(Look.now.fill));
        button.setImageTintList(ColorStateList.valueOf(Look.now.onFill));
    }

    /** What marks the entry of a grid that is pressed or chosen with a remote. */
    public static void list(AbsListView list) {
        Ui ui = new Ui(list.getContext());
        android.graphics.drawable.GradientDrawable ring = Ui.round(Look.alpha(Look.now.fill, .14), ui.dp(Block.corner(Block.CARD)));
        ring.setStroke(ui.dp(2), Look.now.accent);
        StateListDrawable selector = new StateListDrawable();
        Drawable inset = new android.graphics.drawable.InsetDrawable(ring, ui.dp(5));
        selector.addState(new int[]{android.R.attr.state_pressed}, inset);
        selector.addState(new int[]{android.R.attr.state_focused}, inset);
        selector.addState(new int[0], new android.graphics.drawable.ColorDrawable(0));
        list.setSelector(selector);
        list.setDrawSelectorOnTop(true);
    }

    /** The page behind a way back. */
    public static void back(Activity activity, ImageView button) {
        icons(button);
        button.setContentDescription(activity.getString(R.string.qm_back));
        button.setOnClickListener(view -> activity.finish());
    }
}

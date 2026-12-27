package com.limelight.utils;

import android.app.Activity;
import android.content.Context;
import android.graphics.Rect;
import android.os.Build;
import android.view.View;
import android.view.WindowInsets;
import android.view.inputmethod.InputMethodManager;

/** Android's own keyboard, whose keys go to the PC. */
public final class SoftKeyboard {
    private static final int STEP_MS = 60, STEPS = 20;

    private SoftKeyboard() {
    }

    /** The view gets what is typed. */
    public static void toggle(Activity activity, View view) {
        set(activity, view, !isShown(view), STEPS);
    }

    public static boolean isShown(View view) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WindowInsets insets = view.getRootWindowInsets();
            return insets != null && insets.isVisible(WindowInsets.Type.ime());
        }
        Rect free = new Rect();
        view.getWindowVisibleDisplayFrame(free);
        int height = view.getRootView().getHeight();
        return height - free.bottom > height * 0.15f;
    }

    /** Only the window in front gets the keyboard, and the menu this was chosen from takes a moment to go away. */
    private static void set(Activity activity, View view, boolean show, int steps) {
        if (activity.isFinishing() || steps == 0) return;
        InputMethodManager manager = (InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE);
        if (!show) {
            manager.hideSoftInputFromWindow(view.getWindowToken(), 0);
            return;
        }
        if (isShown(view)) return;
        boolean asked = false;
        if (activity.hasWindowFocus()) {
            view.requestFocus();
            asked = manager.showSoftInput(view, 0);
        }
        // Asked is not shown, so look again
        view.postDelayed(() -> set(activity, view, true, steps - 1), asked ? 5 * STEP_MS : STEP_MS);
    }
}

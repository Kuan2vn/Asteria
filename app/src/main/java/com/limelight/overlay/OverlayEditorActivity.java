package com.limelight.overlay;

import android.content.Context;
import android.app.Activity;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.limelight.R;
import com.limelight.TouchGate;
import com.limelight.look.Behind;
import com.limelight.look.Block;
import com.limelight.look.Look;
import com.limelight.preferences.PreferenceConfiguration;
import com.limelight.utils.UiHelper;

/** Arranges and tries out the on-screen controls without a stream. */
public class OverlayEditorActivity extends Activity implements OverlayManager.Host, Look.OnStream {
    /** Opens with the touchpad to try gestures, instead of the editor. */
    public static final String TRY = "try";

    private TouchGate gate;
    private String result = "";
    private final StringBuilder combination = new StringBuilder();
    private long lastPress;

    @Override
    public android.view.SurfaceView streamPicture() {
        return null;
    }

    private OverlayManager controls;
    private TextView sent;
    private LinearLayout panel;

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(UiHelper.withLanguage(base));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState == null) {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        }
        FrameLayout root = new FrameLayout(this);
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{0xFF27476B, 0xFF4E3F63, 0xFF75485A}));
        setContentView(root);
        PreferenceConfiguration prefs = PreferenceConfiguration.readPreferences(this);
        controls = new OverlayManager(this, root, this);
        controls.setFeel(prefs.enableKeyboardVibrate, prefs.stickyModifierKey);

        Ui ui = controls.ui;
        panel = ui.column();
        panel.setBackground(new Block(panel, Block.FLOAT, 20, 0));
        Behind.under(panel, this);
        panel.setPadding(ui.dp(8), ui.dp(6), ui.dp(8), ui.dp(8));
        sent = ui.text(getString(R.string.ov_try_hint), 12, Ui.HINT);
        sent.setGravity(Gravity.CENTER);
        sent.setPadding(ui.dp(12), ui.dp(4), ui.dp(12), ui.dp(4));
        addTiles(ui.tile(R.drawable.ic_ov_edit, getString(R.string.ov_editor), true, controls::openEditor),
                ui.tile(R.drawable.ic_ov_keyboard, getString(R.string.ov_keyboard), false, () -> controls.toggle(OverlayManager.KEYBOARD)));
        addTiles(ui.tile(R.drawable.ic_ov_touchpad, getString(R.string.ov_touchpad), false, () -> controls.toggle(OverlayManager.TOUCHPAD)),
                ui.tile(R.drawable.ic_ov_dock, getString(R.string.ov_dock), false, () -> controls.toggle(OverlayManager.DOCK)));
        addTiles(ui.tile(R.drawable.ic_ov_reset, getString(R.string.ov_rotate), false, this::rotate),
                ui.tile(R.drawable.ic_ov_check, getString(R.string.ov_done), false, this::finish));
        // Above the buttons: an invisible drag area would take its taps
        panel.setElevation(2);
        panel.setOutlineProvider(null);
        root.addView(panel, 0, new FrameLayout.LayoutParams(ui.dp(176), ViewGroup.LayoutParams.WRAP_CONTENT));
        placePanel();

        // On top of the windows too, because it tells what they do
        sent.setBackground(Ui.round(0xB0101820, ui.dp(12)));
        sent.setElevation(ui.dp(12));
        sent.setOutlineProvider(null);
        root.addView(sent, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL));
        gate = new TouchGate(this, new TouchGate.Screen() {
            @Override
            public boolean pass(MotionEvent event) {
                return OverlayEditorActivity.super.dispatchTouchEvent(event);
            }

            @Override
            public OverlayManager controls() {
                return controls;
            }

            @Override
            public Runnable onTap(int fingers) {
                return () -> tell(getString(R.string.touch_tap_seen, fingers));
            }
        });
        gate.startTrace();

        if (getIntent().getBooleanExtra(TRY, false)) {
            controls.show(OverlayManager.TOUCHPAD);
        } else {
            controls.show(OverlayManager.GAMEPAD | OverlayManager.SHORTCUTS);
            if (savedInstanceState == null) root.post(controls::openEditor);
        }
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        placePanel();
    }

    private void addTiles(View left, View right) {
        LinearLayout row = controls.ui.row();
        for (View tile : new View[]{left, right}) {
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, controls.ui.dp(62), 1);
            int gap = controls.ui.dp(3);
            params.setMargins(gap, gap, gap, gap);
            row.addView(tile, params);
        }
        panel.addView(row);
    }

    /** Where the gamepad and the shortcuts leave room. */
    private void placePanel() {
        boolean upright = getResources().getConfiguration().orientation == Configuration.ORIENTATION_PORTRAIT;
        FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) panel.getLayoutParams();
        params.gravity = controls.isTablet() ? Gravity.CENTER : Gravity.CENTER_HORIZONTAL | (upright ? Gravity.TOP : Gravity.BOTTOM);
        params.topMargin = upright && !controls.isTablet() ? controls.mm.h(19) : 0;
        params.bottomMargin = controls.ui.dp(8);
        panel.requestLayout();
    }

    private void rotate() {
        boolean upright = getResources().getConfiguration().orientation == Configuration.ORIENTATION_PORTRAIT;
        setRequestedOrientation(upright ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE : ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_FULLSCREEN |
                    View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN |
                    View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        }
    }

    @Override
    public void onBackPressed() {
        if (!controls.onBackPressed()) super.onBackPressed();
    }

    @Override
    protected void onStop() {
        controls.releaseAll();
        controls.store.save();
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        controls.destroy();
        super.onDestroy();
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        boolean handled = gate.dispatch(event);
        if (event.getPointerCount() > 1) showResult();
        return handled;
    }

    /** Keys that come together are told together, like Win + Tab. */
    private void report(int code) {
        long now = SystemClock.uptimeMillis();
        String name = InputCodes.label(this, code);
        if (now - lastPress > 200) combination.setLength(0);
        lastPress = now;
        if (combination.indexOf(name) < 0) combination.append(combination.length() == 0 ? "" : " + ").append(name);
        tell(getString(R.string.ov_try_sent, combination));
    }

    private void tell(String text) {
        result = text;
        showResult();
    }

    private void showResult() {
        StringBuilder text = new StringBuilder(result.isEmpty() ? getString(R.string.ov_try_hint) : result);
        if (gate.isSystemInTheWay()) text.append('\n').append(getString(R.string.touch_rescued));
        if (gate.trace().indexOf(' ') > 0) text.append('\n').append(gate.trace());
        sent.setText(text);
    }

    @Override
    public void key(int virtualKey, boolean down) {
        if (down) report(virtualKey);
    }

    @Override
    public void mouseButton(int button, boolean down) {
        if (down) report(InputCodes.MOUSE_LEFT + button - 1);
    }

    @Override
    public void mouseMove(int dx, int dy) {
    }

    @Override
    public void scroll(int vertical, int horizontal) {
        report(vertical > 0 ? InputCodes.WHEEL_UP : vertical < 0 ? InputCodes.WHEEL_DOWN :
                horizontal < 0 ? InputCodes.WHEEL_LEFT : InputCodes.WHEEL_RIGHT);
    }

    @Override
    public void gamepad(int buttons, byte leftTrigger, byte rightTrigger, short leftX, short leftY, short rightX, short rightY) {
        for (int code : InputCodes.GAMEPAD) {
            if (InputCodes.padFlag(code) != 0 && (buttons & InputCodes.padFlag(code)) != 0) report(code);
        }
        if (leftTrigger != 0) report(InputCodes.PAD_LT);
        if (rightTrigger != 0) report(InputCodes.PAD_RT);
    }

    @Override
    public void app(int code) {
        switch (code) {
            case InputCodes.APP_KEYBOARD: controls.toggle(OverlayManager.KEYBOARD); break;
            case InputCodes.APP_TOUCHPAD: controls.toggle(OverlayManager.TOUCHPAD); break;
            case InputCodes.APP_DOCK: controls.toggle(OverlayManager.DOCK); break;
            case InputCodes.APP_GAMEPAD: controls.toggle(OverlayManager.GAMEPAD); break;
            case InputCodes.APP_SHORTCUTS: controls.toggle(OverlayManager.SHORTCUTS); break;
            case InputCodes.APP_NEXT_LAYOUT: controls.nextLayout(); break;
            default: report(code); break;
        }
    }

    @Override
    public void setBottomInset(int pixels) {
    }

    @Override
    public boolean canFitStream() {
        return false;
    }

    @Override
    public void fitStream() {
    }

    @Override
    public void onControlsChanged() {
        // On a phone the windows need its place, and close with their own button
        boolean busy = controls.isEditing() || controls.isShown(OverlayManager.DOCK) ||
                !controls.isTablet() && (controls.isShown(OverlayManager.KEYBOARD) || controls.isShown(OverlayManager.TOUCHPAD));
        panel.setVisibility(busy ? View.GONE : View.VISIBLE);
        sent.setVisibility(controls.isEditing() ? View.GONE : View.VISIBLE);
    }
}

package com.limelight;

import android.app.Activity;
import android.widget.FrameLayout;

import com.limelight.overlay.InputCodes;
import com.limelight.overlay.OverlayManager;
import com.limelight.preferences.PreferenceConfiguration;

/** Connects the on-screen controls to the running stream, on this screen or on the phone in front of a TV. */
public class StreamControls implements OverlayManager.Host {
    public final OverlayManager overlay;

    public StreamControls(Activity activity, FrameLayout root, PreferenceConfiguration prefConfig) {
        overlay = new OverlayManager(activity, root, this);
        overlay.setFeel(prefConfig.enableKeyboardVibrate, prefConfig.stickyModifierKey);
    }

    @Override
    public void key(int virtualKey, boolean down) {
        if (Game.instance != null) Game.instance.sendVirtualKey(virtualKey, down);
    }

    @Override
    public void mouseButton(int button, boolean down) {
        if (Game.instance != null) Game.instance.sendVirtualMouseButton(button, down);
    }

    @Override
    public void mouseMove(int dx, int dy) {
        if (Game.instance != null) Game.instance.mouseMove(dx, dy);
    }

    @Override
    public void scroll(int vertical, int horizontal) {
        if (Game.instance != null) Game.instance.sendVirtualScroll(vertical, horizontal);
    }

    @Override
    public void gamepad(int buttons, byte leftTrigger, byte rightTrigger, short leftX, short leftY, short rightX, short rightY) {
        if (Game.instance != null) Game.instance.sendVirtualGamepad(buttons, leftTrigger, rightTrigger, leftX, leftY, rightX, rightY);
    }

    @Override
    public void app(int code) {
        Game game = Game.instance;
        if (game == null) return;
        switch (code) {
            case InputCodes.APP_MENU:
                game.showGameMenu(null);
                break;
            case InputCodes.APP_KEYBOARD:
                overlay.toggle(OverlayManager.KEYBOARD);
                break;
            case InputCodes.APP_TOUCHPAD:
                overlay.toggle(OverlayManager.TOUCHPAD);
                break;
            case InputCodes.APP_DOCK:
                overlay.toggle(OverlayManager.DOCK);
                break;
            case InputCodes.APP_GAMEPAD:
                overlay.toggle(OverlayManager.GAMEPAD);
                break;
            case InputCodes.APP_SHORTCUTS:
                overlay.toggle(OverlayManager.SHORTCUTS);
                break;
            case InputCodes.APP_ANDROID_KEYBOARD:
                game.toggleKeyboard();
                break;
            case InputCodes.APP_STATS:
                game.toggleHUD();
                break;
            case InputCodes.APP_DISPLAY:
                game.nextDisplay();
                break;
            case InputCodes.APP_LSFG:
                game.toggleLsfg();
                break;
            case InputCodes.APP_NEXT_LAYOUT:
                overlay.nextLayout();
                break;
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
    }
}

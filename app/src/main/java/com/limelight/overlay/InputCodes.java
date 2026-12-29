package com.limelight.overlay;

import android.content.Context;
import android.view.KeyEvent;

import com.limelight.R;
import com.limelight.nvstream.input.ControllerPacket;

import java.util.List;

/**
 * Everything a button on the screen can press. Values below 0x100 are Windows virtual keys, the others are
 * the mouse, the wheel, the gamepad and functions of this app.
 */
public final class InputCodes {
    public static final int VK_TAB = 0x09, VK_CAPS = 0x14, VK_LWIN = 0x5B, VK_SHIFT = 0xA0, VK_CTRL = 0xA2, VK_ALT = 0xA4;

    public static final int MOUSE_LEFT = 0x101, MOUSE_MIDDLE = 0x102, MOUSE_RIGHT = 0x103,
            MOUSE_BACK = 0x104, MOUSE_FORWARD = 0x105;
    public static final int WHEEL_UP = 0x111, WHEEL_DOWN = 0x112, WHEEL_LEFT = 0x113, WHEEL_RIGHT = 0x114;
    public static final int APP_MENU = 0x121, APP_KEYBOARD = 0x122, APP_TOUCHPAD = 0x123, APP_DOCK = 0x124,
            APP_GAMEPAD = 0x125, APP_SHORTCUTS = 0x126, APP_ANDROID_KEYBOARD = 0x127, APP_STATS = 0x128,
            APP_NEXT_LAYOUT = 0x129, APP_DISPLAY = 0x12A, APP_LSFG = 0x12B;
    public static final int PAD_A = 0x201, PAD_B = 0x202, PAD_X = 0x203, PAD_Y = 0x204, PAD_LB = 0x205, PAD_RB = 0x206,
            PAD_LT = 0x207, PAD_RT = 0x208, PAD_L3 = 0x209, PAD_R3 = 0x20A, PAD_BACK = 0x20B, PAD_START = 0x20C,
            PAD_GUIDE = 0x20D, PAD_TOUCHPAD = 0x20E, PAD_UP = 0x20F, PAD_DOWN = 0x210, PAD_LEFT = 0x211, PAD_RIGHT = 0x212,
            // The left and the right stick pushed all the way: up, down, left, right
            PAD_LS_UP = 0x213, PAD_RS_UP = 0x217, PAD_RS_RIGHT = 0x21A;

    /** What the pages of the key picker offer besides {@link KeyboardView}, which holds some of EXTRA on its other page. */
    public static final int[] MOUSE = {MOUSE_LEFT, MOUSE_RIGHT, MOUSE_MIDDLE, MOUSE_BACK, MOUSE_FORWARD,
            WHEEL_UP, WHEEL_DOWN, WHEEL_LEFT, WHEEL_RIGHT};
    public static final int[] MEDIA = {0xAF, 0xAE, 0xAD, 0xB3, 0xB1, 0xB0, 0xB2, 0xB5, 0xB7, 0xB4,
            0xA6, 0xA7, 0xA8, 0xAC, 0xAA};
    public static final int[] EXTRA = {0x2C, 0x2D, 0x24, 0x23, 0x21, 0x22, 0x5D, 0xC0, 0xA1, 0xA3, 0xA5, 0x13, 0x91, 0x90, 0x60, 0x61, 0x62, 0x63, 0x64, 0x65, 0x66, 0x67, 0x68, 0x69,
            0x6A, 0x6B, 0x6D, 0x6E, 0x6F, 0x7C, 0x7D, 0x7E, 0x7F, 0x80, 0x81, 0x82, 0x83, 0x84, 0x85, 0x86, 0x87};
    public static final int[] GAMEPAD = {PAD_A, PAD_B, PAD_X, PAD_Y, PAD_LB, PAD_RB, PAD_LT, PAD_RT, PAD_L3, PAD_R3,
            PAD_BACK, PAD_START, PAD_GUIDE, PAD_TOUCHPAD, PAD_UP, PAD_DOWN, PAD_LEFT, PAD_RIGHT,
            PAD_LS_UP, PAD_LS_UP + 1, PAD_LS_UP + 2, PAD_LS_UP + 3, PAD_RS_UP, PAD_RS_UP + 1, PAD_RS_UP + 2, PAD_RS_RIGHT};
    public static final int[] APP = {APP_MENU, APP_KEYBOARD, APP_TOUCHPAD, APP_DOCK, APP_GAMEPAD, APP_SHORTCUTS,
            APP_ANDROID_KEYBOARD, APP_STATS, APP_NEXT_LAYOUT, APP_DISPLAY, APP_LSFG};

    private static final int[] PAD_FLAGS = {ControllerPacket.A_FLAG, ControllerPacket.B_FLAG, ControllerPacket.X_FLAG,
            ControllerPacket.Y_FLAG, ControllerPacket.LB_FLAG, ControllerPacket.RB_FLAG, 0, 0,
            ControllerPacket.LS_CLK_FLAG, ControllerPacket.RS_CLK_FLAG, ControllerPacket.BACK_FLAG,
            ControllerPacket.PLAY_FLAG, ControllerPacket.SPECIAL_BUTTON_FLAG, ControllerPacket.TOUCHPAD_FLAG,
            ControllerPacket.UP_FLAG, ControllerPacket.DOWN_FLAG, ControllerPacket.LEFT_FLAG, ControllerPacket.RIGHT_FLAG};
    private static final String[] PAD_NAMES = {"A", "B", "X", "Y", "LB", "RB", "LT", "RT", "L3", "R3", "Back", "Start",
            "Guide", "Touchpad", "↑", "↓", "←", "→", "LS↑", "LS↓", "LS←", "LS→", "RS↑", "RS↓", "RS←", "RS→"};

    private InputCodes() {
    }

    static boolean isKey(int code) {
        return code < 0x100;
    }

    static boolean isMouse(int code) {
        return code >= MOUSE_LEFT && code <= MOUSE_FORWARD;
    }

    static boolean isWheel(int code) {
        return code >= WHEEL_UP && code <= WHEEL_RIGHT;
    }

    static boolean isApp(int code) {
        return code >= APP_MENU && code <= APP_LSFG;
    }

    static boolean isPad(int code) {
        return code >= PAD_A && code <= PAD_RS_RIGHT;
    }

    static boolean isModifier(int code) {
        return modifierRank(code) < 4;
    }

    /** Win, Ctrl, Alt, Shift: the order in which shortcuts are usually written. */
    static int modifierRank(int code) {
        return code == 0x5B || code == 0x5C ? 0 : code == VK_CTRL || code == 0xA3 ? 1 : code == VK_ALT || code == 0xA5 ? 2 :
                code == VK_SHIFT || code == 0xA1 ? 3 : 4;
    }

    static int padFlag(int code) {
        return code < PAD_LS_UP ? PAD_FLAGS[code - PAD_A] : 0;
    }

    /** The Windows key of an Android key code, or 0. */
    public static int fromAndroid(int keyCode) {
        if (keyCode >= KeyEvent.KEYCODE_A && keyCode <= KeyEvent.KEYCODE_Z) return 'A' + keyCode - KeyEvent.KEYCODE_A;
        if (keyCode >= KeyEvent.KEYCODE_0 && keyCode <= KeyEvent.KEYCODE_9) return '0' + keyCode - KeyEvent.KEYCODE_0;
        if (keyCode >= KeyEvent.KEYCODE_F1 && keyCode <= KeyEvent.KEYCODE_F12) return 0x70 + keyCode - KeyEvent.KEYCODE_F1;
        if (keyCode >= KeyEvent.KEYCODE_NUMPAD_0 && keyCode <= KeyEvent.KEYCODE_NUMPAD_9) return 0x60 + keyCode - KeyEvent.KEYCODE_NUMPAD_0;
        switch (keyCode) {
            case KeyEvent.KEYCODE_ESCAPE: return 0x1B;
            case KeyEvent.KEYCODE_DEL: return 0x08;
            case KeyEvent.KEYCODE_TAB: return VK_TAB;
            case KeyEvent.KEYCODE_ENTER: return 0x0D;
            case KeyEvent.KEYCODE_CAPS_LOCK: return VK_CAPS;
            case KeyEvent.KEYCODE_SPACE: return 0x20;
            case KeyEvent.KEYCODE_PAGE_UP: return 0x21;
            case KeyEvent.KEYCODE_PAGE_DOWN: return 0x22;
            case KeyEvent.KEYCODE_MOVE_END: return 0x23;
            case KeyEvent.KEYCODE_MOVE_HOME: return 0x24;
            case KeyEvent.KEYCODE_DPAD_LEFT: return 0x25;
            case KeyEvent.KEYCODE_DPAD_UP: return 0x26;
            case KeyEvent.KEYCODE_DPAD_RIGHT: return 0x27;
            case KeyEvent.KEYCODE_DPAD_DOWN: return 0x28;
            case KeyEvent.KEYCODE_SYSRQ: return 0x2C;
            case KeyEvent.KEYCODE_INSERT: return 0x2D;
            case KeyEvent.KEYCODE_FORWARD_DEL: return 0x2E;
            case KeyEvent.KEYCODE_META_LEFT: return VK_LWIN;
            case KeyEvent.KEYCODE_META_RIGHT: return 0x5C;
            case KeyEvent.KEYCODE_MENU: return 0x5D;
            case KeyEvent.KEYCODE_BREAK: return 0x13;
            case KeyEvent.KEYCODE_SCROLL_LOCK: return 0x91;
            case KeyEvent.KEYCODE_SHIFT_LEFT: return VK_SHIFT;
            case KeyEvent.KEYCODE_SHIFT_RIGHT: return 0xA1;
            case KeyEvent.KEYCODE_CTRL_LEFT: return VK_CTRL;
            case KeyEvent.KEYCODE_CTRL_RIGHT: return 0xA3;
            case KeyEvent.KEYCODE_ALT_LEFT: return VK_ALT;
            case KeyEvent.KEYCODE_ALT_RIGHT: return 0xA5;
            case KeyEvent.KEYCODE_SEMICOLON: return 0xBA;
            case KeyEvent.KEYCODE_EQUALS: return 0xBB;
            case KeyEvent.KEYCODE_COMMA: return 0xBC;
            case KeyEvent.KEYCODE_MINUS: return 0xBD;
            case KeyEvent.KEYCODE_PERIOD: return 0xBE;
            case KeyEvent.KEYCODE_SLASH: return 0xBF;
            case KeyEvent.KEYCODE_GRAVE: return 0xC0;
            case KeyEvent.KEYCODE_LEFT_BRACKET: return 0xDB;
            case KeyEvent.KEYCODE_BACKSLASH: return 0xDC;
            case KeyEvent.KEYCODE_RIGHT_BRACKET: return 0xDD;
            case KeyEvent.KEYCODE_APOSTROPHE: return 0xDE;
            default: return 0;
        }
    }

    /** Name of a key or function, short enough for a button. */
    public static String label(Context context, int code) {
        if (code >= 'A' && code <= 'Z' || code >= '0' && code <= '9') return String.valueOf((char) code);
        if (code >= 0x60 && code <= 0x69) return "Num " + (code - 0x60);
        if (code >= 0x70 && code <= 0x87) return "F" + (code - 0x6F);
        if (isPad(code)) return PAD_NAMES[code - PAD_A];
        switch (code) {
            case 0x08: return "Backspace";
            case VK_TAB: return "Tab";
            case 0x0D: return "Enter";
            case 0x13: return "Pause";
            case VK_CAPS: return "Caps";
            case 0x1B: return "Esc";
            case 0x20: return "Space";
            case 0x21: return "PgUp";
            case 0x22: return "PgDn";
            case 0x23: return "End";
            case 0x24: return "Home";
            case 0x25: return "←";
            case 0x26: return "↑";
            case 0x27: return "→";
            case 0x28: return "↓";
            case 0x2C: return "PrtSc";
            case 0x2D: return "Ins";
            case 0x2E: return "Del";
            case VK_LWIN: case 0x5C: return "Win";
            case 0x5D: return "Menu";
            case 0x6A: return "Num *";
            case 0x6B: return "Num +";
            case 0x6D: return "Num -";
            case 0x6E: return "Num .";
            case 0x6F: return "Num /";
            case 0x90: return "NumLk";
            case 0x91: return "ScrLk";
            case VK_SHIFT: return "Shift";
            case 0xA1: return "RShift";
            case VK_CTRL: return "Ctrl";
            case 0xA3: return "RCtrl";
            case VK_ALT: return "Alt";
            case 0xA5: return "RAlt";
            case 0xBA: return ";";
            case 0xBB: return "=";
            case 0xBC: return ",";
            case 0xBD: return "-";
            case 0xBE: return ".";
            case 0xBF: return "/";
            case 0xC0: return "`";
            case 0xDB: return "[";
            case 0xDC: return "\\";
            case 0xDD: return "]";
            case 0xDE: return "'";
            default: break;
        }
        int text = text(code);
        return text == 0 ? "0x" + Integer.toHexString(code) : context.getString(text);
    }

    private static int text(int code) {
        switch (code) {
            case 0xA6: return R.string.ov_web_back;
            case 0xA7: return R.string.ov_web_forward;
            case 0xA8: return R.string.ov_web_refresh;
            case 0xAA: return R.string.ov_web_search;
            case 0xAC: return R.string.ov_web_home;
            case 0xAD: return R.string.ov_mute;
            case 0xAE: return R.string.ov_volume_down;
            case 0xAF: return R.string.ov_volume_up;
            case 0xB0: return R.string.ov_next_track;
            case 0xB1: return R.string.ov_previous_track;
            case 0xB2: return R.string.ov_stop;
            case 0xB3: return R.string.ov_play;
            case 0xB4: return R.string.ov_mail;
            case 0xB5: return R.string.ov_media_player;
            case 0xB7: return R.string.ov_calculator;
            case MOUSE_LEFT: return R.string.ov_mouse_left;
            case MOUSE_MIDDLE: return R.string.ov_mouse_middle;
            case MOUSE_RIGHT: return R.string.ov_mouse_right;
            case MOUSE_BACK: return R.string.ov_mouse_back;
            case MOUSE_FORWARD: return R.string.ov_mouse_forward;
            case WHEEL_UP: return R.string.ov_wheel_up;
            case WHEEL_DOWN: return R.string.ov_wheel_down;
            case WHEEL_LEFT: return R.string.ov_wheel_left;
            case WHEEL_RIGHT: return R.string.ov_wheel_right;
            case APP_MENU: return R.string.ov_app_menu;
            case APP_KEYBOARD: return R.string.ov_keyboard;
            case APP_TOUCHPAD: return R.string.ov_touchpad;
            case APP_DOCK: return R.string.ov_dock;
            case APP_GAMEPAD: return R.string.ov_gamepad;
            case APP_SHORTCUTS: return R.string.ov_shortcuts;
            case APP_ANDROID_KEYBOARD: return R.string.ov_android_keyboard;
            case APP_STATS: return R.string.ov_app_stats;
            case APP_NEXT_LAYOUT: return R.string.ov_app_next_layout;
            case APP_DISPLAY: return R.string.qm_display;
            case APP_LSFG: return R.string.qm_lsfg;
            default: return 0;
        }
    }

    /** Icon that stands for the code better than a word, or 0. */
    static int icon(int code) {
        switch (code) {
            case 0xAD: return R.drawable.ic_ov_mute;
            case 0xAE: return R.drawable.ic_ov_volume_down;
            case 0xAF: return R.drawable.ic_ov_volume_up;
            case 0xB0: return R.drawable.ic_ov_next;
            case 0xB1: return R.drawable.ic_ov_previous;
            case 0xB2: return R.drawable.ic_ov_stop;
            case 0xB3: return R.drawable.ic_ov_play;
            case APP_MENU: return R.drawable.ic_set_menu;
            case APP_KEYBOARD: return R.drawable.ic_ov_keyboard;
            case APP_TOUCHPAD: return R.drawable.ic_ov_touchpad;
            case APP_DOCK: return R.drawable.ic_ov_dock;
            case APP_GAMEPAD: return R.drawable.ic_set_pad;
            case APP_SHORTCUTS: return R.drawable.ic_ov_shortcuts;
            case APP_DISPLAY: return R.drawable.ic_ov_displays;
            case APP_LSFG: return R.drawable.ic_ov_frames;
            case VK_LWIN: return R.drawable.ic_ov_windows;
            default: return 0;
        }
    }

    /** "Ctrl+Shift+Esc" */
    static String chord(Context context, List<Integer> codes) {
        StringBuilder text = new StringBuilder();
        for (int code : codes) {
            if (text.length() > 0) text.append('+');
            text.append(label(context, code));
        }
        return text.toString();
    }
}

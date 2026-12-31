package com.limelight;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.preference.PreferenceManager;

import com.limelight.binding.input.GameInputDevice;
import com.limelight.binding.input.KeyboardTranslator;
import com.limelight.look.Block;
import com.limelight.look.Look;
import com.limelight.look.LookSamples;
import com.limelight.overlay.OverlayManager;
import com.limelight.overlay.Ui;
import com.limelight.preferences.PreferenceConfiguration;
import com.limelight.utils.DisplayTuning;
import com.limelight.utils.KeyConfigHelper;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Provide options for ongoing Game Stream.
 * <p>
 * Shown on back action in game activity.
 */
public class GameMenu implements Game.GameMenuCallbacks {

    public static final long KEY_UP_DELAY = 25;
    private static final long TEST_GAME_FOCUS_DELAY = 10;

    public static final String PREF_NAME = "specialPrefs"; // SharedPreferences的名称

    public static final String KEY_NAME = "special_key"; // 要保存的键名称

    public static class MenuOption {
        private final String label;
        private final boolean withGameFocus;
        private final Runnable runnable;

        public MenuOption(String label, boolean withGameFocus, Runnable runnable) {
            this.label = label;
            this.withGameFocus = withGameFocus;
            this.runnable = runnable;
        }

        public MenuOption(String label, Runnable runnable) {
            this(label, false, runnable);
        }
    }

    private final Game game;
    private final Context dialogScreenContext;

    /** Made anew for every page, so that a look chosen in the menu shows at once. */
    private Ui ui;

    private AlertDialog currentDialog;

    public GameMenu(Game game, Context dialogScreenContext) {
        this.game = game;
        this.dialogScreenContext = dialogScreenContext;
        ui = new Ui(dialogScreenContext);
    }

    public GameMenu(Game game) {
        this(game, game);
    }

    private String getString(int id) {
        return game.getResources().getString(id);
    }


    private void sendKeys(short[] keys) {
        game.sendKeys(keys);
    }

    private void runWithGameFocus(Runnable runnable) {
        // Ensure that the Game activity is still active (not finished)
        if (game.isFinishing()) {
            return;
        }
        // Check if the game window has focus again, if not try again after delay
        if (!game.hasWindowFocus() && dialogScreenContext instanceof Game) {
            new Handler().postDelayed(() -> runWithGameFocus(runnable), TEST_GAME_FOCUS_DELAY);
            return;
        }
        // Game Activity has focus, run runnable
        runnable.run();
    }

    private void run(MenuOption option) {
        if (option.runnable == null) {
            return;
        }

        if (option.withGameFocus) {
            runWithGameFocus(option.runnable);
        } else {
            option.runnable.run();
        }
    }

    private void showCard(String title, View action, View content, View footer, int widthDp) {
        replaceDialog(ui.card((Activity) dialogScreenContext, title, action, content, footer, widthDp));
    }

    /** The next page covers the last one before that goes, so nothing flashes in between. */
    private void replaceDialog(AlertDialog next) {
        hideMenu();
        currentDialog = next;
    }

    private void showMenuDialog(String title, MenuOption[] options) {
        LinearLayout list = ui.column();
        for (MenuOption option : options) {
            list.addView(entry(0, option.label, null, option));
        }
        showPage(title, list, 420);
    }

    private View entry(int icon, String title, String hint, MenuOption option) {
        return ui.entry(icon, title, hint, Ui.TEXT, () -> {
            hideMenu();
            run(option);
        });
    }

    private void perform(Action action) {
        // The next page covers this one before it goes
        if (!action.page) hideMenu();
        run(action.option);
    }

    /** A page with a way back to the start of the menu. */
    private void showPage(String title, View content, int widthDp) {
        showCard(title, backButton(), content, null, widthDp);
        backTo();
    }

    private View backButton() {
        return ui.button(R.drawable.ic_set_back, getString(R.string.qm_back), false, () -> showMenu(device));
    }

    private void showSpecialKeysMenu() {
        List<MenuOption> options = new ArrayList<>();

        if(!PreferenceConfiguration.readPreferences(game).disableDefaultExtraKeys){
            options.add(new MenuOption(getString(R.string.game_menu_send_keys_esc),
                    () -> sendKeys(new short[]{KeyboardTranslator.VK_ESCAPE})));

            options.add(new MenuOption(getString(R.string.game_menu_send_keys_f11),
                    () -> sendKeys(new short[]{KeyboardTranslator.VK_F11})));

            options.add(new MenuOption(getString(R.string.game_menu_send_keys_alt_f4),
                    () -> sendKeys(new short[]{KeyboardTranslator.VK_LMENU, KeyboardTranslator.VK_F4})));

            options.add(new MenuOption(getString(R.string.game_menu_send_keys_alt_enter),
                    () -> sendKeys(new short[]{KeyboardTranslator.VK_LMENU, KeyboardTranslator.VK_RETURN})));

            options.add(new MenuOption(getString(R.string.game_menu_send_keys_ctrl_v),
                    () -> sendKeys(new short[]{KeyboardTranslator.VK_LCONTROL, KeyboardTranslator.VK_V})));

            options.add(new MenuOption(getString(R.string.game_menu_send_keys_win),
                    () -> sendKeys(new short[]{KeyboardTranslator.VK_LWIN})));

            options.add(new MenuOption(getString(R.string.game_menu_send_keys_win_d),
                    () -> sendKeys(new short[]{KeyboardTranslator.VK_LWIN, KeyboardTranslator.VK_D})));

            options.add(new MenuOption(getString(R.string.game_menu_send_keys_win_g),
                    () -> sendKeys(new short[]{KeyboardTranslator.VK_LWIN, KeyboardTranslator.VK_G})));

            options.add(new MenuOption(getString(R.string.game_menu_send_keys_ctrl_alt_tab),
                    () -> sendKeys(new short[]{KeyboardTranslator.VK_LCONTROL, KeyboardTranslator.VK_LMENU, KeyboardTranslator.VK_TAB})));

            options.add(new MenuOption(getString(R.string.game_menu_send_keys_shift_tab),
                    () -> sendKeys(new short[]{KeyboardTranslator.VK_LSHIFT, KeyboardTranslator.VK_TAB})));

            options.add(new MenuOption(getString(R.string.game_menu_send_keys_win_shift_left),
                    () -> sendKeys(new short[]{KeyboardTranslator.VK_LWIN, KeyboardTranslator.VK_LSHIFT, KeyboardTranslator.VK_LEFT})));

            options.add(new MenuOption(getString(R.string.game_menu_send_keys_ctrl_alt_shift_f1),
                    () -> sendKeys(new short[]{KeyboardTranslator.VK_LCONTROL,KeyboardTranslator.VK_LMENU, KeyboardTranslator.VK_LSHIFT, KeyboardTranslator.VK_F1})));

            options.add(new MenuOption(getString(R.string.game_menu_send_keys_ctrl_alt_shift_f12),
                    () -> sendKeys(new short[]{KeyboardTranslator.VK_LCONTROL,KeyboardTranslator.VK_LMENU, KeyboardTranslator.VK_LSHIFT, KeyboardTranslator.VK_F12})));

            options.add(new MenuOption(getString(R.string.game_menu_send_keys_alt_b),
                    () -> sendKeys(new short[]{KeyboardTranslator.VK_LWIN, KeyboardTranslator.VK_LMENU, KeyboardTranslator.VK_B})));
        }

        // Import custom shortcuts
        SharedPreferences preferences = game.getSharedPreferences(PREF_NAME, Activity.MODE_PRIVATE);
        String value = preferences.getString(KEY_NAME,"");

        if(!TextUtils.isEmpty(value)){
            try {
                KeyConfigHelper.ShortcutFile shortcutFile = KeyConfigHelper.parseShortcutFile(value);
                if (shortcutFile != null && shortcutFile.data != null && !shortcutFile.data.isEmpty()) {
                    List<KeyConfigHelper.Shortcut> data = shortcutFile.data;
                    for (KeyConfigHelper.Shortcut sc : data) {
                        short[] keyCodes = KeyConfigHelper.toCodes(sc);
                        options.add(new MenuOption(sc.name, () -> sendKeys(keyCodes)));
                    }
                }
            } catch (Exception e) {
                e.printStackTrace();
                Toast.makeText(game,getString(R.string.wrong_import_format),Toast.LENGTH_SHORT).show();
            }
        }
        showMenuDialog(getString(R.string.game_menu_send_keys), options.toArray(new MenuOption[options.size()]));
    }

    // ---- Shape and quality of the picture ----

    private void showAspectMenu() {
        LinearLayout list = ui.column();
        addScaling(list);
        list.addView(ui.heading(getString(R.string.aspect_shape)));
        list.addView(ui.note(getString(R.string.aspect_shape_hint)));
        Ui.Flow sizes = new Ui.Flow(ui.context, ui.dp(8));
        addSize(sizes, getString(R.string.aspect_match_window), game.sizeForWindow());
        for (String aspect : DisplayTuning.ASPECTS) {
            addSize(sizes, aspect, game.sizeForAspect(DisplayTuning.parseAspect(aspect)[0]));
        }
        sizes.addView(ui.button(R.drawable.ic_ov_edit, getString(R.string.aspect_custom), false, this::showCustomAspectDialog));
        list.addView(sizes);
        showPage(getString(R.string.game_menu_aspect), list, 460);
    }

    private void addScaling(LinearLayout list) {
        PreferenceConfiguration.ScaleMode[] modes = {PreferenceConfiguration.ScaleMode.FIT, PreferenceConfiguration.ScaleMode.FILL, PreferenceConfiguration.ScaleMode.STRETCH};
        list.addView(ui.heading(getString(R.string.aspect_scaling)));
        list.addView(ui.choices(new String[]{getString(R.string.aspect_fit), getString(R.string.aspect_fill), getString(R.string.aspect_stretch)},
                Arrays.asList(modes).indexOf(game.getVideoScaleMode()), index -> game.setVideoScaleMode(modes[index])));
    }

    private void addSize(Ui.Flow into, String name, int[] size) {
        int[] now = game.getStreamSize();
        boolean chosen = Math.abs((double) size[0] / size[1] - (double) now[0] / now[1]) < 0.01;
        into.addView(ui.button(0, name, chosen, () -> {
            hideMenu();
            runWithGameFocus(() -> game.changeStreamSize(size[0], size[1]));
        }));
    }

    private void showCustomAspectDialog() {
        ui.askText(getString(R.string.aspect_custom), "21:9 / 2.35 / 2560x1600", "", "", InputType.TYPE_CLASS_TEXT, text -> {
            double[] aspect = DisplayTuning.parseAspect(text);
            if (aspect == null) {
                Toast.makeText(game, R.string.aspect_invalid, Toast.LENGTH_SHORT).show();
                return;
            }
            int[] size = aspect[1] > 0 ? new int[]{(int) aspect[1], (int) aspect[2]} : game.sizeForAspect(aspect[0]);
            hideMenu();
            runWithGameFocus(() -> game.changeStreamSize(size[0], size[1]));
        });
    }

    /** Nothing changes until the button is pressed, because every change interrupts the stream for a moment. */
    private void showQuality() {
        PreferenceConfiguration config = game.getPrefConfig();
        int[] now = game.getStreamSize();
        int[] bitrate = {config.bitrate};
        float[] fps = {config.fps};
        int[][] size = {now};
        LinearLayout list = ui.column();
        list.addView(ui.note(getString(R.string.qm_quality_note)));

        LinearLayout slider = ui.column();
        Runnable showBitrate = () -> {
            slider.removeAllViews();
            slider.addView(ui.slider(getString(R.string.qm_bitrate), 5, Math.max(150, (bitrate[0] / 1000 + 4) / 5 * 5), 5, Math.round(bitrate[0] / 1000f), v -> v + " Mbps", v -> bitrate[0] = v * 1000, null));
        };
        showBitrate.run();
        list.addView(slider);

        List<Float> rates = new ArrayList<>(Arrays.asList(30f, 60f, 90f, 120f));
        if (!rates.contains(config.fps)) rates.add(config.fps);
        String[] rateNames = new String[rates.size()];
        for (int i = 0; i < rateNames.length; i++) rateNames[i] = rates.get(i) == Math.round(rates.get(i)) ? String.valueOf(Math.round(rates.get(i))) : String.valueOf(rates.get(i));
        // A new size or rate brings the bitrate that suits it, as in the settings
        Runnable suggest = () -> {
            bitrate[0] = DisplayTuning.suggestBitrateKbps(size[0][0], size[0][1], fps[0]);
            showBitrate.run();
        };
        list.addView(ui.heading(getString(R.string.qm_fps)));
        list.addView(ui.choices(rateNames, rates.indexOf(config.fps), index -> {
            fps[0] = rates.get(index);
            suggest.run();
        }));

        // The same shape with fewer or more lines
        List<int[]> sizes = new ArrayList<>();
        List<String> sizeNames = new ArrayList<>();
        int lines = Math.min(now[0], now[1]), chosen = 0;
        java.util.TreeSet<Integer> heights = new java.util.TreeSet<>(Arrays.asList(720, 1080, 1440, lines));
        for (int height : heights) {
            int[] s = height == lines ? now : now[0] >= now[1] ? DisplayTuning.sizeForHeight(now[0], now[1], height) : swap(DisplayTuning.sizeForHeight(now[1], now[0], height));
            if (height == lines) chosen = sizes.size();
            sizes.add(s);
            sizeNames.add(s[0] + "x" + s[1]);
        }
        list.addView(ui.heading(getString(R.string.qm_resolution)));
        list.addView(ui.choices(sizeNames.toArray(new String[0]), chosen, index -> {
            size[0] = sizes.get(index);
            suggest.run();
        }));

        View apply = ui.button(R.drawable.ic_ov_check, getString(R.string.qm_apply), true, () -> {
            hideMenu();
            if (bitrate[0] == config.bitrate && fps[0] == config.fps && size[0] == now) return;
            runWithGameFocus(() -> game.changeQuality(size[0][0], size[0][1], fps[0], bitrate[0]));
        });
        LinearLayout footer = ui.row();
        footer.addView(apply, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        showCard(getString(R.string.qm_quality), backButton(), list, footer, 460);
        backTo();
    }

    private static int[] swap(int[] size) {
        return new int[]{size[1], size[0]};
    }

    // ---- Smaller pages ----

    private void showTouchModes() {
        LinearLayout list = ui.column();
        String[] names = game.getResources().getStringArray(R.array.mouse_mode_names);
        for (int i = 0; i < names.length; i++) {
            if (!game.canUseMouseMode(i)) continue;
            int mode = i;
            list.addView(ui.option(names[i], i == game.getMouseMode(), () -> {
                hideMenu();
                runWithGameFocus(() -> game.useMouseMode(mode));
            }));
        }
        list.addView(ui.toggle(R.drawable.ic_set_mouse, getString(R.string.toggle_local_mouse_cursor), null, game.isLocalCursorShown(), on -> game.toggleMouseLocalCursor()));
        list.addView(stored("checkbox_remember_mouse_mode", false, R.string.title_checkbox_remember_mouse_mode, on -> game.getPrefConfig().rememberMouseMode = on));
        showPage(getString(R.string.qm_touch_mode), list, 440);
    }

    /** Colours and blocks of the app. They change while the menu stays open. */
    private void showAppLook() {
        ui = new Ui(dialogScreenContext);
        LinearLayout list = ui.column();
        Runnable again = this::showAppLook;
        list.addView(ui.heading(getString(R.string.look_block)));
        list.addView(LookSamples.blocks(ui, again));
        if (Look.kind() == Block.GLASS) {
            SharedPreferences prefs = Look.preferences(game);
            list.addView(ui.slider(getString(R.string.look_clear), 0, 100, 5, prefs.getInt(Look.CLEAR, 60), v -> v + "%",
                    v -> prefs.edit().putInt(Look.CLEAR, v).apply(), again));
        }
        list.addView(ui.heading(getString(R.string.look_palette)));
        list.addView(LookSamples.palettes(ui, again));
        list.addView(ui.heading(getString(R.string.look_accent)));
        list.addView(LookSamples.accents(ui, again));
        int scrolled = lookScroll();
        showPage(getString(R.string.set_page_look), list, 560);
        View scroll = (View) list.getParent();
        scroll.post(() -> scroll.scrollTo(0, scrolled));
        lookList = list;
    }

    private LinearLayout lookList;

    /** The page is built anew after every choice, but stays where it was. */
    private int lookScroll() {
        return lookList != null && lookList.isAttachedToWindow() ? ((View) lookList.getParent()).getScrollY() : 0;
    }

    /** A switch of the settings that also works while streaming. */
    private View stored(String key, boolean usual, int title, Ui.OnBool now) {
        return ui.toggle(getString(title), null, game.getStoredSettings().getBoolean(key, usual), on -> {
            game.getStoredSettings().edit().putBoolean(key, on).apply();
            now.set(on);
        });
    }

    private View percent(String key, int title, int value, Ui.OnInt now) {
        int[] last = {value};
        return ui.slider(getString(title), 10, 300, 10, value, v -> v + "%", v -> {
            last[0] = v;
            now.set(v);
        }, () -> game.getStoredSettings().edit().putInt(key, last[0]).apply());
    }

    private void showServerCmd() {
        List<String> commands = game.getServerCmds();
        if (commands.isEmpty()) {
            LinearLayout content = ui.column();
            content.addView(ui.note(getString(R.string.game_dialog_message_server_cmd_empty)));
            showPage(getString(R.string.game_dialog_title_server_cmd_empty), content, 420);
            return;
        }
        List<MenuOption> options = new ArrayList<>();
        for (int i = 0; i < commands.size(); i++) {
            int index = i;
            options.add(new MenuOption("> " + commands.get(i), true, () -> game.sendExecServerCmd(index)));
        }
        showMenuDialog(getString(R.string.game_menu_server_cmd), options.toArray(new MenuOption[0]));
    }

    /** What an entry of the menu does right now. */
    private static final class Action {
        final String hint;
        /** Null when there is nothing to switch on. */
        final Boolean on;
        final MenuOption option;
        /** Opens another page of the menu instead of closing it. */
        final boolean page;

        Action(String hint, Boolean on, boolean withGameFocus, Runnable run) {
            this.hint = hint;
            this.on = on;
            option = new MenuOption("", withGameFocus, run);
            page = false;
        }

        Action(String hint, Boolean on, Runnable open) {
            this.hint = hint;
            this.on = on;
            option = new MenuOption("", open);
            page = true;
        }
    }

    /** Null when the entry makes no sense at the moment. */
    private Action action(QuickMenu.Item item) {
        OverlayManager controls = game.getControls();
        switch (item) {
            case KEYBOARD: return part(controls, OverlayManager.KEYBOARD);
            case TOUCHPAD: return part(controls, OverlayManager.TOUCHPAD);
            case DOCK: return part(controls, OverlayManager.DOCK);
            case GAMEPAD: return part(controls, OverlayManager.GAMEPAD);
            case SHORTCUTS: return part(controls, OverlayManager.SHORTCUTS);
            case EDIT: return controls == null ? null : new Action(null, null, false, controls::openEditor);
            case LAYOUTS: return controls == null ? null : new Action(controls.layoutName(), null, false, controls::openLayouts);
            case LOOK: return controls == null ? null : new Action(null, null, false, controls::openLook);
            case ANDROID_KEYBOARD:
                return controls == null ? null : new Action(getString(R.string.qm_android_keyboard_hint), null, true, game::toggleKeyboard);
            case ASPECT:
                if (game.isOnExternalDisplay()) return null;
                int[] size = game.getStreamSize();
                return new Action(size[0] + "x" + size[1], null, this::showAspectMenu);
            case QUALITY:
                if (game.isOnExternalDisplay()) return null;
                PreferenceConfiguration config = game.getPrefConfig();
                return new Action(Math.round(config.bitrate / 1000f) + " Mbps, " + Math.round(config.fps) + " FPS", null, this::showQuality);
            case APP_LOOK: return new Action(getString(R.string.set_page_look_summary), null, this::showAppLook);
            case ROTATE: return dialogScreenContext != game ? null : new Action(null, null, true, game::rotateScreen);
            case STATS: return new Action(getString(R.string.qm_stats_hint), game.isHudShown(), false, game::toggleHUD);
            case LSFG:
                return game.isOnExternalDisplay() ? null : new Action(getString(R.string.qm_lsfg_hint), game.isLsfgOn(), false, game::toggleLsfg);
            case ZOOM: return new Action(getString(R.string.qm_zoom_hint), game.isZoomModeEnabled(), false, game::toggleZoomMode);
            case TOUCH_MODE:
                return !game.allowChangeMouseMode ? null : new Action(game.getResources().getStringArray(R.array.mouse_mode_names)[game.getMouseMode()], null, this::showTouchModes);
            case FLOATING_BUTTON: return new Action(null, game.isFloatingButtonShown(), false, game::toggleFloatingButtonVisibility);
            case TOUCH_SPEED:
                return new Action(getString(R.string.qm_touch_speed_hint), game.isTouchSensitivityOn(), false, game::switchTouchSensitivity);
            case SEND_KEYS: return new Action(null, null, this::showSpecialKeysMenu);
            case DISPLAY: return new Action(getString(R.string.qm_display_hint), null, true, game::nextDisplay);
            case TASK_MANAGER:
                return new Action(null, null, true,
                        () -> sendKeys(new short[]{KeyboardTranslator.VK_LCONTROL, KeyboardTranslator.VK_LSHIFT, KeyboardTranslator.VK_ESCAPE}));
            case SEND_CLIPBOARD: return new Action(getString(R.string.qm_send_clipboard_hint), null, true, () -> game.sendClipboard(true));
            case GET_CLIPBOARD: return new Action(getString(R.string.qm_get_clipboard_hint), null, true, () -> game.getClipboard(0));
            case SERVER_COMMANDS: return new Action(null, null, this::showServerCmd);
            default: return null;
        }
    }

    private Action part(OverlayManager controls, int part) {
        return controls == null ? null : new Action(null, controls.isShown(part), false, () -> controls.toggle(part));
    }

    private boolean isWide() {
        return ((Activity) dialogScreenContext).getWindow().getDecorView().getWidth() >= ui.dp(620);
    }

    private GameInputDevice device;

    /** The page with what is used most. The user decides what that is, by holding an entry or in {@link QuickMenuArranger}. */
    public void showMenu(GameInputDevice device) {
        this.device = device;
        ui = new Ui(dialogScreenContext);
        QuickMenu menu = QuickMenu.load(game);
        boolean wide = isWide();
        LinearLayout content = ui.column();
        addTiles(content, menu.quick, wide ? 6 : 3);
        addControlsRow(content);
        if (device != null) {
            for (MenuOption option : device.getGameMenuOptions()) {
                content.addView(entry(R.drawable.ic_set_pad, option.label, null, option));
            }
        }
        if (!menu.other.isEmpty()) {
            content.addView(ui.entry(R.drawable.ic_ov_more, getString(R.string.qm_other), namesOf(menu.other), Ui.TEXT, this::showOther));
        }
        if (!Look.preferences(game).getBoolean(HOLD_SEEN, false)) {
            android.widget.TextView hint = ui.note(getString(R.string.qm_hold_hint));
            hint.setGravity(Gravity.CENTER);
            content.addView(hint);
        }

        LinearLayout footer = ui.row();
        LinearLayout.LayoutParams half = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        half.rightMargin = ui.dp(10);
        boolean pause = game.canPause();
        footer.addView(ui.button(pause ? R.drawable.ic_ov_pause : R.drawable.ic_ov_close,
                getString(pause ? R.string.game_menu_pause : R.string.game_menu_disconnect), true, () -> {
            hideMenu();
            if (pause) game.pause();
            else game.disconnect();
        }), half);
        footer.addView(ui.button(R.drawable.ic_ov_stop, getString(R.string.game_menu_quit_session), false, () -> {
            hideMenu();
            game.quit();
        }), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        View arrange = ui.button(0, getString(R.string.qm_arrange_short), false, this::arrange);
        showCard(getString(R.string.quick_menu_title), arrange, content, footer, wide ? 720 : 420);
    }

    /** While buttons are on the screen, everything about them is one tap away. */
    private void addControlsRow(LinearLayout list) {
        OverlayManager controls = game.getControls();
        if (controls == null || (controls.shown() & (OverlayManager.GAMEPAD | OverlayManager.SHORTCUTS)) == 0) return;
        Ui.Flow row = new Ui.Flow(ui.context, ui.dp(8));
        row.addView(ui.button(R.drawable.ic_ov_edit, getString(R.string.ov_editor), false, () -> {
            hideMenu();
            controls.openEditor();
        }));
        row.addView(ui.button(R.drawable.ic_ov_layers, getString(R.string.ov_layouts), false, () -> {
            hideMenu();
            controls.openLayouts();
        }));
        row.addView(ui.button(R.drawable.ic_ov_size, getString(R.string.ov_sizes), false, () -> {
            hideMenu();
            controls.openSizes();
        }));
        row.addView(ui.button(R.drawable.ic_ov_swap, getString(R.string.ov_swap), false, () -> {
            hideMenu();
            controls.openSwaps();
        }));
        if (controls.turnsCamera()) {
            row.addView(ui.button(R.drawable.ic_ov_camera, getString(R.string.ov_camera), false, () -> {
                hideMenu();
                controls.openCamera();
            }));
        }
        row.addView(ui.button(R.drawable.ic_ov_palette, getString(R.string.qm_controls_look), false, () -> {
            hideMenu();
            controls.openLook();
        }));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.setMargins(0, ui.dp(4), 0, ui.dp(6));
        list.addView(row, params);
    }

    private String namesOf(List<QuickMenu.Item> items) {
        StringBuilder names = new StringBuilder();
        for (QuickMenu.Item item : items) {
            // Enough to know what kind of things are there
            if (names.length() > 34) return names.append("…").toString();
            if (names.length() > 0) names.append(", ");
            names.append(getString(item.title));
        }
        return names.toString();
    }

    private void addTiles(LinearLayout list, List<QuickMenu.Item> items, int columns) {
        LinearLayout row = null;
        int used = 0;
        for (QuickMenu.Item item : items) {
            Action action = action(item);
            if (action == null) continue;
            if (used % columns == 0) {
                row = ui.row();
                list.addView(row);
            }
            addTile(row, holdable(ui.tile(item.icon, getString(item.title), action.on != null && action.on, () -> perform(action)), item));
            used++;
        }
        // Keeps the tiles of the last row as wide as the others
        for (; used % columns != 0; used++) {
            addTile(row, new View(ui.context));
        }
    }

    // ---- Holding an entry ----

    private static final String HOLD_SEEN = "quick_menu_hold_seen";

    private View holdable(View view, QuickMenu.Item item) {
        view.setOnLongClickListener(v -> {
            Look.preferences(game).edit().putBoolean(HOLD_SEEN, true).apply();
            showItem(item);
            return true;
        });
        return view;
    }

    /** What can be changed about one entry, and where it is in the menu. */
    private void showItem(QuickMenu.Item item) {
        LinearLayout list = ui.column();
        Action action = action(item);
        if (action != null) {
            list.addView(action.on != null ?
                    ui.toggle(item.icon, getString(action.on ? R.string.qm_is_on : R.string.qm_is_off), action.hint, action.on, on -> {
                        run(action.option);
                        showItem(item);
                    }) :
                    ui.entry(item.icon, getString(R.string.qm_open), action.hint, Ui.TEXT, () -> perform(action)));
        }
        addOwnSettings(list, item);

        QuickMenu menu = QuickMenu.load(game);
        boolean quick = menu.quick.contains(item);
        // Below the scrolling part, so that moving is always one tap away
        LinearLayout footer = ui.row();
        footer.addView(ui.button(quick ? R.drawable.ic_ov_remove : R.drawable.ic_ov_add,
                getString(quick ? R.string.qm_arrange_hide : R.string.qm_arrange_show), !quick, () -> {
                    QuickMenu.place(game, item, !quick);
                    Toast.makeText(game, game.getString(quick ? R.string.qm_moved_other : R.string.qm_moved_quick, getString(item.title)), Toast.LENGTH_SHORT).show();
                    showMenu(device);
                }), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        if (quick) {
            int place = menu.quick.indexOf(item), last = menu.quick.size() - 1;
            addShift(footer, item, -1, R.string.qm_earlier, place > 0);
            android.widget.TextView position = ui.text((place + 1) + "/" + (last + 1), 13, Ui.HINT);
            position.setContentDescription(game.getString(R.string.qm_position, place + 1, last + 1));
            footer.addView(position);
            addShift(footer, item, 1, R.string.qm_later, place < last);
        }
        showCard(getString(item.title), backButton(), list, footer, 460);
        backTo();
    }

    private void addShift(LinearLayout into, QuickMenu.Item item, int by, int name, boolean possible) {
        View button = ui.iconButton(R.drawable.ic_set_next, getString(name), possible ? Ui.TEXT : Look.alpha(Ui.TEXT, .3), () -> {
            QuickMenu.shift(game, item, by);
            showItem(item);
        });
        button.setEnabled(possible);
        if (by < 0) button.setRotation(180);
        into.addView(button, new LinearLayout.LayoutParams(ui.dp(40), ui.dp(40)));
    }

    private void addOwnSettings(LinearLayout list, QuickMenu.Item item) {
        OverlayManager controls = game.getControls();
        PreferenceConfiguration config = game.getPrefConfig();
        switch (item) {
            case KEYBOARD: addPart(list, controls, OverlayManager.KEYBOARD); break;
            case TOUCHPAD: addPart(list, controls, OverlayManager.TOUCHPAD); break;
            case DOCK: addPart(list, controls, OverlayManager.DOCK); break;
            case GAMEPAD: addPart(list, controls, OverlayManager.GAMEPAD); break;
            case SHORTCUTS: addPart(list, controls, OverlayManager.SHORTCUTS); break;
            case ASPECT: addScaling(list); break;
            case DISPLAY: addDisplays(list); break;
            case STATS:
                list.addView(stored("checkbox_enable_perf_overlay_lite", false, R.string.title_checkbox_enable_perf_overlay_lite, on -> {
                    config.enablePerfOverlayLite = on;
                    game.applyHud();
                }));
                list.addView(stored("checkbox_enable_perf_overlay_bottom", false, R.string.title_checkbox_enable_perf_overlay_bottom, on -> {
                    config.enablePerfOverlayBottom = on;
                    game.applyHud();
                }));
                list.addView(stored("checkbox_enable_perf_overlay_lite_dialog", false, R.string.title_checkbox_enable_perf_overlay_lite_dialog, on -> {
                    config.enablePerfOverlayLiteDialog = on;
                    game.applyHud();
                }));
                list.addView(stored("checkbox_enable_perf_overlay", false, R.string.qm_stats_always, on -> {
                }));
                break;
            case LSFG:
                list.addView(ui.heading(getString(R.string.lsfg_times)));
                list.addView(ui.choices(game.getResources().getStringArray(R.array.lsfg_times_names),
                        PreferenceConfiguration.lsfgBetween(game.getStoredSettings()) - 1, index -> game.setLsfgTimes(index + 2)));
                list.addView(ui.heading(getString(R.string.lsfg_model)));
                list.addView(ui.choices(game.getResources().getStringArray(R.array.lsfg_model_names),
                        PreferenceConfiguration.lsfgModel(game.getStoredSettings()), game::setLsfgModel));
                list.addView(ui.note(getString(R.string.lsfg_model_hint)));
                list.addView(ui.note(getString(R.string.lsfg_note)));
                break;
            case TOUCH_SPEED:
                list.addView(percent("seekbar_touch_sensitivity_opacity_x", R.string.title_touch_sensitivity_x, config.touchSensitivityX, v -> config.touchSensitivityX = v));
                list.addView(percent("seekbar_touch_sensitivity_opacity_y", R.string.title_touch_sensitivity_y, config.touchSensitivityY, v -> config.touchSensitivityY = v));
                list.addView(stored("checkbox_enable_global_touch_sensitivity", false, R.string.title_global_touch_sensitivity, on -> config.touchSensitivityGlobal = on));
                break;
            case SEND_CLIPBOARD:
            case GET_CLIPBOARD:
                list.addView(stored("checkbox_smart_clipboard_sync", false, R.string.title_smart_clipboard_sync, on -> config.smartClipboardSync = on));
                list.addView(stored("checkbox_smart_clipboard_sync_toast", false, R.string.title_smart_clipboard_sync_toast, on -> config.smartClipboardSyncToast = on));
                break;
            case SEND_KEYS:
                list.addView(stored("checkbox_enable_clear_default_special_button", false, R.string.title_clear_default_special_button, on -> {
                }));
                break;
            case FLOATING_BUTTON:
                list.addView(stored("checkbox_enable_floating_button", false, R.string.qm_floating_always, on -> {
                }));
                break;
            default:
        }
    }

    private void addDisplays(LinearLayout list) {
        list.addView(ui.choices(new String[]{"1", "2", "3", "4"}, game.shownDisplay(), index -> {
            hideMenu();
            runWithGameFocus(() -> game.showDisplay(index));
        }));
        list.addView(ui.note(getString(R.string.qm_display_note)));
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(game);
        list.addView(ui.heading(getString(R.string.qm_display_count)));
        list.addView(ui.choices(new String[]{"2", "3", "4"}, Math.max(2, prefs.getInt(Game.DISPLAY_COUNT, 2)) - 2,
                index -> prefs.edit().putInt(Game.DISPLAY_COUNT, index + 2).apply()));
        list.addView(ui.entry(R.drawable.ic_ov_window, getString(R.string.qm_display_move), getString(R.string.qm_display_move_hint), Ui.TEXT, () -> {
            hideMenu();
            runWithGameFocus(() -> sendKeys(new short[]{KeyboardTranslator.VK_LWIN, KeyboardTranslator.VK_LSHIFT, KeyboardTranslator.VK_RIGHT}));
        }));
    }

    private void addPart(LinearLayout list, OverlayManager controls, int part) {
        if (controls == null) return;
        controls.addPartSettings(ui, list, part, this::hideMenu);
        if (part == OverlayManager.GAMEPAD || part == OverlayManager.SHORTCUTS) {
            Ui.Flow more = new Ui.Flow(ui.context, ui.dp(8));
            more.addView(ui.button(R.drawable.ic_ov_edit, getString(R.string.ov_editor), false, () -> {
                hideMenu();
                controls.openEditor();
            }));
            more.addView(ui.button(R.drawable.ic_ov_layers, getString(R.string.ov_layouts), false, () -> {
                hideMenu();
                controls.openLayouts();
            }));
            list.addView(more);
            list.addView(part == OverlayManager.GAMEPAD ?
                    stored("checkbox_show_onscreen_controls", false, R.string.qm_shown_at_start, on -> {
                    }) :
                    stored("checkbox_enable_keyboard", false, R.string.qm_shown_at_start, on -> {
                    }));
        }
    }

    private void addTile(LinearLayout row, View tile) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, ui.dp(76), 1);
        params.setMargins(row.getChildCount() == 0 ? 0 : ui.dp(8), ui.dp(4), 0, ui.dp(4));
        row.addView(tile, params);
    }

    private void showOther() {
        List<View> entries = new ArrayList<>();
        for (QuickMenu.Item item : QuickMenu.load(game).other) {
            Action action = action(item);
            if (action == null) continue;
            // Switches apply at once and the menu stays open
            entries.add(holdable(action.on != null ?
                    ui.toggle(item.icon, getString(item.title), action.hint, action.on, now -> run(action.option)) :
                    ui.entry(item.icon, getString(item.title), action.hint, Ui.TEXT, () -> perform(action)), item));
        }
        boolean wide = isWide() && entries.size() > 4;
        LinearLayout first = ui.column(), second = ui.column();
        for (int i = 0; i < entries.size(); i++) {
            (wide && i >= (entries.size() + 1) / 2 ? second : first).addView(entries.get(i));
        }
        View content = first;
        if (wide) {
            LinearLayout both = ui.row();
            both.setGravity(Gravity.TOP);
            both.addView(first, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            LinearLayout.LayoutParams right = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
            right.leftMargin = ui.dp(20);
            both.addView(second, right);
            content = both;
        }
        showPage(getString(R.string.qm_other), content, wide ? 720 : 420);
    }

    private void arrange() {
        replaceDialog(QuickMenuArranger.show((Activity) dialogScreenContext, () -> showMenu(device)));
        backTo();
    }

    /** Back leads to the first page, touching beside the card closes the menu. */
    private void backTo() {
        currentDialog.setOnKeyListener((dialog, key, event) -> {
            if (key != KeyEvent.KEYCODE_BACK) return false;
            if (event.getAction() == KeyEvent.ACTION_UP && !event.isCanceled()) showMenu(device);
            return true;
        });
    }

    @Override
    public void hideMenu() {
        if (currentDialog != null && currentDialog.isShowing()) {
            currentDialog.dismiss();
        }
        currentDialog = null;
    }

    @Override
    public boolean isMenuOpen() {
        return currentDialog != null && currentDialog.isShowing();
    }
}

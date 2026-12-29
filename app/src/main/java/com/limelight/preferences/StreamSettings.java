package com.limelight.preferences;

import static com.limelight.utils.ServerHelper.getActiveDisplay;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.content.res.XmlResourceParser;
import android.media.MediaCodecInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.os.Vibrator;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;
import androidx.preference.EditTextPreference;
import androidx.preference.ListPreference;
import androidx.preference.Preference;
import androidx.preference.PreferenceCategory;
import androidx.preference.PreferenceFragmentCompat;
import androidx.preference.PreferenceManager;
import androidx.preference.PreferenceScreen;
import androidx.preference.TwoStatePreference;

import android.text.InputType;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.util.Log;
import android.util.Range;
import android.view.Display;
import android.view.DisplayCutout;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.Toast;

import com.google.gson.Gson;
import com.limelight.KeyboardCapture;
import com.limelight.DebugInfoActivity;
import com.limelight.BuildConfig;
import com.limelight.GameMenu;
import com.limelight.QuickMenuArranger;
import com.limelight.LimeLog;
import com.limelight.PcView;
import com.limelight.R;
import com.limelight.look.Look;
import com.limelight.overlay.LayoutImport;
import com.limelight.overlay.OverlayEditorActivity;
import com.limelight.overlay.Ui;
import com.limelight.binding.video.MediaCodecHelper;
import com.limelight.utils.DisplayTuning;
import com.limelight.utils.FileUriUtils;
import com.limelight.utils.PerformanceDataTracker;
import com.limelight.utils.UiHelper;

import dev.n3on.lsfg.LsfgScreen;
import org.json.JSONException;
import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserException;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

public class StreamSettings extends AppCompatActivity {
    private PreferenceConfiguration previousPrefs;
    private int previousDisplayPixelCount;

    private SettingsFragment prefsFragment;

    // HACK for Android 9
    static DisplayCutout displayCutoutP;

    void reloadSettings() {
        String page = prefsFragment != null ? prefsFragment.page() : SettingsBoard.MAIN_PAGE;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Display.Mode mode = getActiveDisplay(StreamSettings.this, previousPrefs).getMode();
            previousDisplayPixelCount = mode.getPhysicalWidth() * mode.getPhysicalHeight();
        }
        prefsFragment = new SettingsFragment(PreferenceConfiguration.readPreferences(
                this,
                PreferenceManager.getDefaultSharedPreferences(this)
        ));
        prefsFragment.page = page;
        getSupportFragmentManager().beginTransaction().replace(
                R.id.stream_settings, prefsFragment
        ).commitAllowingStateLoss();
    }

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(UiHelper.withLanguage(base));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        Look.prepare(this, R.style.SettingsTheme, R.style.SettingsTheme_Light);
        // The fragment is always built anew in onAttachedToWindow(), and can't be restored by the system
        super.onCreate(null);

        previousPrefs = PreferenceConfiguration.readPreferences(this);

        UiHelper.setLocale(this);

        setContentView(R.layout.activity_stream_settings);
        Look.dress(this);
    }

    @Override
    public void onAttachedToWindow() {
        super.onAttachedToWindow();

        // We have to use this hack on Android 9 because we don't have Display.getCutout()
        // which was added in Android 10.
        if (Build.VERSION.SDK_INT == Build.VERSION_CODES.P) {
            // Insets can be null when the activity is recreated on screen rotation
            // https://stackoverflow.com/questions/61241255/windowinsets-getdisplaycutout-is-null-everywhere-except-within-onattachedtowindo
            WindowInsets insets = getWindow().getDecorView().getRootWindowInsets();
            if (insets != null) {
                displayCutoutP = insets.getDisplayCutout();
            }
        }

        reloadSettings();
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        // Day and night may have changed places
        if (prefsFragment != null) prefsFragment.lookChanged();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Display.Mode mode = getActiveDisplay(StreamSettings.this, previousPrefs).getMode();

            // If the display's physical pixel count has changed, we consider that it's a new display
            // and we should reload our settings (which include display-dependent values).
            //
            // NB: We aren't using displayId here because that stays the same (DEFAULT_DISPLAY) when
            // switching between screens on a foldable device.
            if (mode.getPhysicalWidth() * mode.getPhysicalHeight() != previousDisplayPixelCount) {
                reloadSettings();
            }
        }
    }

    @Override
    // NOTE: This will NOT be called on Android 13+ with android:enableOnBackInvokedCallback="true"
    public void onBackPressed() {
        if (prefsFragment != null && prefsFragment.goBack()) {
            return;
        }
        finish();

        // Language changes are handled via configuration changes in Android 13+,
        // so manual activity relaunching is no longer required.
        PreferenceConfiguration newPrefs = PreferenceConfiguration.readPreferences(this);
        if (!newPrefs.language.equals(previousPrefs.language)) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                // Restart the PC view to apply UI changes
                Intent intent = new Intent(this, PcView.class);
                intent.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(intent, null);
            } else {
                if (newPrefs.language == PreferenceConfiguration.DEFAULT_LANGUAGE) {
                    Toast.makeText(this, "Language has been reset to default, please restart the app!", Toast.LENGTH_LONG).show();
                    System.exit(0);
                }
            }
        }
    }

    public static class SettingsFragment extends PreferenceFragmentCompat {
        private PreferenceConfiguration prevPrefConfig;

        // Last entry of the resolution and frame rate lists, never stored
        private static final String ENTER_VALUE = "enter";
        /** The page to begin with: the part of the category keys in front of the dot. */
        public String page = SettingsBoard.MAIN_PAGE;
        private SettingsBoard board;
        private OnBackPressedCallback backCallback;
        private Map<String, String> usualValues;
        private String look;
        // Once per batch of changes
        private final Runnable refresh = () -> {
            if (getView() == null) return;
            showStates();
            if (!lookChanged()) board.show();
        };
        private final SharedPreferences.OnSharedPreferenceChangeListener changeListener = (prefs, key) -> {
            if (getView() != null) {
                getView().removeCallbacks(refresh);
                getView().post(refresh);
            }
        };

        public SettingsFragment(PreferenceConfiguration prefCfg) {
            prevPrefConfig = prefCfg;
        }

        protected SharedPreferences getPrefs() {
            return getPreferenceManager().getSharedPreferences();
        }

        private void setValue(String preferenceKey, String value) {
            ListPreference pref = (ListPreference) findPreference(preferenceKey);

            pref.setValue(value);
        }

        private void appendPreferenceEntry(ListPreference pref, String newEntryName, String newEntryValue) {
            CharSequence[] newEntries = Arrays.copyOf(pref.getEntries(), pref.getEntries().length + 1);
            CharSequence[] newValues = Arrays.copyOf(pref.getEntryValues(), pref.getEntryValues().length + 1);

            // Add the new option
            newEntries[newEntries.length - 1] = newEntryName;
            newValues[newValues.length - 1] = newEntryValue;

            pref.setEntries(newEntries);
            pref.setEntryValues(newValues);
        }

        private void addNativeResolutionEntry(int nativeWidth, int nativeHeight, boolean insetsRemoved, boolean portrait, boolean is_custom) {
            ListPreference pref = (ListPreference) findPreference(PreferenceConfiguration.RESOLUTION_PREF_STRING);

            String newName;

            if (insetsRemoved) {
                newName = getResources().getString(R.string.resolution_prefix_native_fullscreen);
            }
            else {
                newName = is_custom ? getResources().getString(R.string.resolution_prefix_custom) : getResources().getString(R.string.resolution_prefix_native);
            }

            if (PreferenceConfiguration.isSquarishScreen(nativeWidth, nativeHeight)) {
                if (portrait) {
                    newName += " " + getResources().getString(R.string.resolution_prefix_native_portrait);
                }
                else {
                    newName += " " + getResources().getString(R.string.resolution_prefix_native_landscape);
                }
            }

            newName += " ("+nativeWidth+"x"+nativeHeight+")";

            String newValue = nativeWidth+"x"+nativeHeight;

            // Check if the native resolution is already present
            for (CharSequence value : pref.getEntryValues()) {
                if (newValue.equals(value.toString())) {
                    // It is present in the default list, so don't add it again
                    return;
                }
            }

            appendPreferenceEntry(pref, newName, newValue);
        }

        /**
         * Puts the usual line counts in the shape of the panel first, then the plain 16:9 sizes, then the
         * rest (without the notch area, custom).
         */
        private void arrangeResolutions(Display display) {
            ListPreference pref = findPreference(PreferenceConfiguration.RESOLUTION_PREF_STRING);
            Map<String, String> entries = new LinkedHashMap<>();
            int[] panel = DevicePreset.panelSize(display);
            String recommended = DevicePreset.resolution(requireActivity());
            for (int[] size : DisplayTuning.panelSizes(panel[0], panel[1])) {
                String value = size[0] + "x" + size[1];
                String name = size[0] == panel[0] ? getString(R.string.resolution_panel, value) :
                        getString(R.string.resolution_lines, size[1], value);
                entries.put(value, value.equals(recommended) ? getString(R.string.resolution_recommended, name) : name);
            }
            CharSequence[] names = pref.getEntries(), values = pref.getEntryValues();
            for (int i = 0; i < values.length; i++) {
                String value = values[i].toString();
                boolean wide = Arrays.asList("1280x720", "1920x1080", "2560x1440", "3840x2160").contains(value);
                boolean tiny = value.equals("640x360") || value.equals("854x480");
                if (!entries.containsKey(value) && (!tiny || value.equals(pref.getValue()))) {
                    entries.put(value, wide || tiny ? getString(R.string.resolution_16_9, names[i], value) : names[i].toString());
                }
            }
            if (pref.getValue() != null && !entries.containsKey(pref.getValue())) {
                entries.put(pref.getValue(), getString(R.string.resolution_current, pref.getValue()));
            }
            pref.setEntries(entries.values().toArray(new CharSequence[0]));
            pref.setEntryValues(entries.keySet().toArray(new CharSequence[0]));
        }

        private void addNativeResolutionEntries(int nativeWidth, int nativeHeight, boolean insetsRemoved, boolean is_custom) {
            if (PreferenceConfiguration.isSquarishScreen(nativeWidth, nativeHeight)) {
                addNativeResolutionEntry(nativeHeight, nativeWidth, insetsRemoved, true, is_custom);
            }
            addNativeResolutionEntry(nativeWidth, nativeHeight, insetsRemoved, false, is_custom);
        }

        private void addNativeFrameRateEntry(float framerate, boolean is_custom) {
            if (!is_custom) {
                framerate = Math.round(framerate);
                if (framerate == 0) {
                    return;
                }
            }

            ListPreference pref = (ListPreference) findPreference(PreferenceConfiguration.FPS_PREF_STRING);
            String fpsValue = is_custom && framerate != Math.round(framerate) ? Float.toString(framerate) : Integer.toString(Math.round(framerate));
            String fpsName = (is_custom ? getResources().getString(R.string.resolution_prefix_custom) : getResources().getString(R.string.resolution_prefix_native)) +
                    " (" + fpsValue + " " + getResources().getString(R.string.fps_suffix_fps) + ")";

            // Check if the native frame rate is already present
            for (CharSequence value : pref.getEntryValues()) {
                if (fpsValue.equals(value.toString())) {
                    // It is present in the default list, so don't add it again
                    return;
                }
            }

            appendPreferenceEntry(pref, fpsName, fpsValue);
        }

        private void removeValue(String preferenceKey, String value, Runnable onMatched) {
            int matchingCount = 0;

            ListPreference pref = (ListPreference) findPreference(preferenceKey);

            // Count the number of matching entries we'll be removing
            for (CharSequence seq : pref.getEntryValues()) {
                if (seq.toString().equalsIgnoreCase(value)) {
                    matchingCount++;
                }
            }

            // Create the new arrays
            CharSequence[] entries = new CharSequence[pref.getEntries().length-matchingCount];
            CharSequence[] entryValues = new CharSequence[pref.getEntryValues().length-matchingCount];
            int outIndex = 0;
            for (int i = 0; i < pref.getEntryValues().length; i++) {
                if (pref.getEntryValues()[i].toString().equalsIgnoreCase(value)) {
                    // Skip matching values
                    continue;
                }

                entries[outIndex] = pref.getEntries()[i];
                entryValues[outIndex] = pref.getEntryValues()[i];
                outIndex++;
            }

            if (pref.getValue().equalsIgnoreCase(value)) {
                onMatched.run();
            }

            // Update the preference with the new list
            pref.setEntries(entries);
            pref.setEntryValues(entryValues);
        }

        private void resetBitrateToDefault(SharedPreferences prefs, String res, String fps) {
            if (res == null) {
                res = prefs.getString(PreferenceConfiguration.RESOLUTION_PREF_STRING, PreferenceConfiguration.DEFAULT_RESOLUTION);
            }
            if (fps == null) {
                fps = prefs.getString(PreferenceConfiguration.FPS_PREF_STRING, PreferenceConfiguration.DEFAULT_FPS);
            }

            // Same rule as the device preset: sharp, but within what Wi-Fi 5 and the PC can keep up with
            int bitrate = DisplayTuning.suggestBitrateKbps(PreferenceConfiguration.getWidthFromResolutionString(res),
                    PreferenceConfiguration.getHeightFromResolutionString(res), Float.parseFloat(fps));
            prefs.edit().putInt(PreferenceConfiguration.BITRATE_PREF_STRING, bitrate).apply();
        }

        @NonNull
        @Override
        public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
            return onCreateView(inflater, container, savedInstanceState, true);
        }

        public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState, boolean unused) {
            // The library insists on a list of its own. It is never shown.
            super.onCreateView(inflater, container, savedInstanceState);
            look = Look.signature(requireContext());
            board = new SettingsBoard(this, page);
            board.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            return board;
        }

        @Override
        public void onViewCreated(@NonNull View view, Bundle savedInstanceState) {
            super.onViewCreated(view, savedInstanceState);
            forEachPreference((category, preference) -> {
                if (preference.getKey().startsWith(SettingsBoard.LINK)) {
                    preference.setOnPreferenceClickListener(p -> {
                        board.open(p.getKey().substring(SettingsBoard.LINK.length()));
                        return true;
                    });
                }
            });
            backCallback = new OnBackPressedCallback(false) {
                @Override
                public void handleOnBackPressed() {
                    goBack();
                }
            };
            requireActivity().getOnBackPressedDispatcher().addCallback(getViewLifecycleOwner(), backCallback);
        }

        void setBackEnabled(boolean enabled) {
            backCallback.setEnabled(enabled);
        }

        public String page() {
            return board != null ? board.page() : page;
        }

        /** Puts on a look that has been chosen meanwhile. */
        boolean lookChanged() {
            if (board == null || look.equals(Look.signature(requireContext()))) return false;
            look = Look.signature(requireContext());
            Look.load(requireContext());
            requireActivity().setTheme(Look.now.light ? R.style.SettingsTheme_Light : R.style.SettingsTheme);
            Look.dress(requireActivity());
            board.rebuild();
            return true;
        }

        private interface PreferenceAction {
            void run(PreferenceCategory category, Preference preference);
        }

        private void forEachPreference(PreferenceAction action) {
            forEachCategory(category -> {
                for (int i = 0; i < category.getPreferenceCount(); i++) {
                    action.run(category, category.getPreference(i));
                }
            });
        }

        interface CategoryAction {
            void run(PreferenceCategory category);
        }

        void forEachCategory(CategoryAction action) {
            PreferenceScreen screen = getPreferenceScreen();
            for (int i = 0; i < screen.getPreferenceCount(); i++) {
                action.run((PreferenceCategory) screen.getPreference(i));
            }
        }

        static String pageOf(PreferenceCategory category) {
            return category.getKey().substring(0, category.getKey().indexOf('.'));
        }

        /** Lower case without accents, so that "do tre" finds "Độ trễ". */
        static String searchable(CharSequence text) {
            return text == null ? "" : Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}+", "")
                    .replace('đ', 'd').replace('Đ', 'd').replace('_', ' ').toLowerCase(Locale.ROOT);
        }

        /** The setting this one is a detail of, or null. */
        Preference masterOf(Preference preference) {
            switch (preference.getKey()) {
                case "parallax_depth":
                case "convergence_ratio":
                case "balance_shift":
                    return findPreference("render_mode_list");
                case "checkbox_reduce_refresh_rate":
                    return findPreference(PreferenceConfiguration.FRAME_PACING_PREF_STRING);
                default:
                    return preference.getDependency() == null ? null : findPreference(preference.getDependency());
            }
        }

        private boolean isOn(String key) {
            Preference preference = findPreference(key);
            return preference instanceof TwoStatePreference && ((TwoStatePreference) preference).isChecked();
        }

        /** Whether the setting does anything with the main settings as they are now. */
        boolean applies(Preference preference) {
            Preference master = masterOf(preference);
            if (master == null) {
                return true;
            }
            if (master instanceof ListPreference) {
                String value = ((ListPreference) master).getValue();
                return master.getKey().equals("render_mode_list") ? !"0".equals(value) : "balanced".equals(value);
            }
            return !master.shouldDisableDependents() && applies(master);
        }

        // ---- What the rows do ----

        @SuppressLint("RestrictedApi")
        void click(Preference preference) {
            preference.performClick();
        }

        void choose(ListPreference list, int index) {
            String value = list.getEntryValues()[index].toString();
            if (list.callChangeListener(value)) list.setValue(value);
        }

        @Override
        public void onDisplayPreferenceDialog(@NonNull Preference preference) {
            Ui ui = new Ui(requireActivity());
            if (preference instanceof ListPreference) {
                ListPreference list = (ListPreference) preference;
                CharSequence note = list.getSummary();
                ui.pick(list.getTitle().toString(), note == null ? null : note.toString(), list.getEntries(), list.findIndexOfValue(list.getValue()),
                        index -> choose(list, index));
            } else if (preference instanceof EditTextPreference) {
                EditTextPreference field = (EditTextPreference) preference;
                CharSequence note = field.getDialogMessage() != null ? field.getDialogMessage() : field.getSummary();
                boolean size = field.getKey().equals(PreferenceConfiguration.CUSTOM_RESOLUTION_PREF_STRING);
                ui.askText(field.getTitle().toString(), note == null ? null : note.toString(), field.getText(), "",
                        size ? InputType.TYPE_CLASS_TEXT : InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL, text -> {
                            if (field.callChangeListener(text)) field.setText(text);
                        });
            } else {
                super.onDisplayPreferenceDialog(preference);
            }
        }

        /** Values from the XML file. Resolution, frame rate and bitrate depend on the device and have a button of their own. */
        private String usual(String key) {
            if (usualValues == null) {
                usualValues = new HashMap<>();
                String android = "http://schemas.android.com/apk/res/android";
                try (XmlResourceParser xml = getResources().getXml(R.xml.preferences)) {
                    while (xml.next() != XmlPullParser.END_DOCUMENT) {
                        if (xml.getEventType() != XmlPullParser.START_TAG) continue;
                        int text = xml.getAttributeResourceValue(android, "defaultValue", 0);
                        String value = text == 0 ? xml.getAttributeValue(android, "defaultValue") :
                                getResources().getResourceTypeName(text).equals("bool") ? String.valueOf(getResources().getBoolean(text)) : getString(text);
                        if (value != null) usualValues.put(xml.getAttributeValue(android, "key"), value);
                    }
                } catch (XmlPullParserException | IOException e) {
                    LimeLog.warning("Can't read the usual values: " + e);
                }
            }
            return usualValues.get(key);
        }

        /** The usual value in words, or null when there is none or it is in use already. */
        String usualValue(Preference preference) {
            String value = usual(preference.getKey());
            if (value == null) return null;
            if (preference instanceof TwoStatePreference) {
                boolean on = Boolean.parseBoolean(value);
                return on == ((TwoStatePreference) preference).isChecked() ? null : getString(on ? R.string.set_state_on : R.string.set_state_off);
            }
            if (preference instanceof ListPreference) {
                ListPreference list = (ListPreference) preference;
                int index = list.findIndexOfValue(value);
                return index < 0 || value.equals(list.getValue()) ? null : list.getEntries()[index].toString();
            }
            if (preference instanceof SeekBarPreference) {
                SeekBarPreference number = (SeekBarPreference) preference;
                return number.getValue() == number.defaultValue ? null : number.format(number.defaultValue);
            }
            return null;
        }

        void reset(Preference preference) {
            String value = usual(preference.getKey());
            if (preference instanceof TwoStatePreference) {
                if (preference.callChangeListener(Boolean.parseBoolean(value))) ((TwoStatePreference) preference).setChecked(Boolean.parseBoolean(value));
            } else if (preference instanceof ListPreference) {
                choose((ListPreference) preference, ((ListPreference) preference).findIndexOfValue(value));
            } else if (preference instanceof SeekBarPreference) {
                ((SeekBarPreference) preference).choose(((SeekBarPreference) preference).defaultValue);
            }
        }

        /** Keeps the texts that depend on several settings up to date. */
        private void showStates() {
            showPresetState();
            Preference touch = findPreference("open.touch");
            ListPreference touchMode = findPreference("mouse_mode_list");
            if (touch != null && touchMode != null && touchMode.getEntry() != null) {
                touch.setSummary(getString(R.string.set_in_use, touchMode.getEntry()));
            }
            Preference overlay = findPreference("open.overlay");
            if (overlay != null) {
                overlay.setSummary(getString(R.string.set_overlay_state,
                        getString(isOn("checkbox_show_onscreen_controls") ? R.string.set_on : R.string.set_off),
                        getString(isOn("checkbox_enable_keyboard") ? R.string.set_on : R.string.set_off)));
            }
        }

        /** Opens the text field of another setting, once the list or slider that led there has closed. */
        private void openCustomValue(String key) {
            requireView().post(() -> onDisplayPreferenceDialog(findPreference(key)));
        }

        private void showPresetState() {
            Preference preset = findPreference("device_preset_apply");
            if (preset != null && getActivity() != null) {
                preset.setSummary(getString(DevicePreset.isInUse(getPrefs(), requireActivity()) ? R.string.device_preset_in_use :
                        R.string.device_preset_tap, DevicePreset.describe(requireActivity())));
            }
        }

        @Override
        public void onStart() {
            super.onStart();
            getPrefs().registerOnSharedPreferenceChangeListener(changeListener);
            showStates();
        }

        @Override
        public void onStop() {
            super.onStop();
            getPrefs().unregisterOnSharedPreferenceChangeListener(changeListener);
        }

        /** Leaves the search or the page. Returns false on the main page. */
        public boolean goBack() {
            return board != null && board.goBack();
        }

        private void remove(String key) {
            Preference preference = findPreference(key);
            if (preference != null) {
                preference.getParent().removePreference(preference);
            }
        }

        /** The chosen value of a list has a line of its own, so the summary is the description alone. */
        private void keepDescriptions() {
            forEachPreference((category, preference) -> {
                if (preference instanceof ListPreference) {
                    CharSequence description = preference.getSummary();
                    preference.setSummaryProvider(p -> description);
                }
            });
        }

        @Override
        public void onCreatePreferences(Bundle bundle, String s) {
            initializePreferences();
            keepDescriptions();
        }

        public void initializePreferences() {
            addPreferencesFromResource(R.xml.preferences);
            PreferenceScreen screen = getPreferenceScreen();

            AppCompatActivity activity = (AppCompatActivity) requireActivity();
            PackageManager pm = activity.getPackageManager();

            // hide on-screen controls category on non touch screen devices
            if (!pm.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN)) {
                findPreference("open.overlay").setVisible(false);
                findPreference("open.touch").setVisible(false);
            }

            // Hide remote desktop mouse mode on pre-Oreo (which doesn't have pointer capture)
            // and NVIDIA SHIELD devices (which support raw mouse input in pointer capture mode)
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
                    getActivity().getPackageManager().hasSystemFeature("com.nvidia.feature.shield")) {
                remove("checkbox_absolute_mouse_mode");
            }

            // Hide gamepad motion sensor option when running on OSes before Android 12.
            // Support for motion, LED, battery, and other extensions were introduced in S.
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                remove("checkbox_gamepad_motion_sensors");
            }

            // Hide gamepad motion sensor fallback option if the device has no gyro or accelerometer
            if (!pm.hasSystemFeature(PackageManager.FEATURE_SENSOR_ACCELEROMETER) &&
                    !activity.getPackageManager().hasSystemFeature(PackageManager.FEATURE_SENSOR_GYROSCOPE)) {
                remove("checkbox_force_device_motion");
                remove("checkbox_gamepad_motion_fallback");
            }

            // Hide USB driver options on devices without USB host support
            if (!pm.hasSystemFeature(PackageManager.FEATURE_USB_HOST)) {
                remove("checkbox_usb_bind_all");
                remove("checkbox_usb_driver");
            }

            // Remove PiP mode on devices pre-Oreo, where the feature is not available (some low RAM devices),
            // and on Fire OS where it violates the Amazon App Store guidelines for some reason.
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
                    !pm.hasSystemFeature("android.software.picture_in_picture") ||
                    pm.hasSystemFeature("com.amazon.software.fireos")) {
                remove("checkbox_enable_pip");
            }

            // Remove the vibration options if the device can't vibrate
            if (!((Vibrator)getActivity().getSystemService(Context.VIBRATOR_SERVICE)).hasVibrator()) {
                remove("checkbox_vibrate_fallback");
                remove("seekbar_vibrate_fallback_strength");
                remove("checkbox_vibrate_osc");
                remove("checkbox_vibrate_keyboard");
                remove("checkbox_enable_device_rumble");
            }
            else if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
                    !((Vibrator)getActivity().getSystemService(Context.VIBRATOR_SERVICE)).hasAmplitudeControl()) {
                // Remove the vibration strength selector of the device doesn't have amplitude control
                remove("seekbar_vibrate_fallback_strength");
            }

            // Check custom resolution
            String customResStr = prevPrefConfig.customResolution;
            if(customResStr != null && !customResStr.isEmpty()){
                String[] resolutionSegments = customResStr.split("x");
                if(resolutionSegments.length == 2){
                    try {
                        addNativeResolutionEntries(Integer.parseInt(resolutionSegments[0]), Integer.parseInt(resolutionSegments[1]), false, true);
                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                }
            }
            
            // Check custom refresh rate
            String customRefreshRateStr = prevPrefConfig.customRefreshRate;
            if (customRefreshRateStr != null && !customRefreshRateStr.isEmpty()) {
                try {
                    float customRefreshRateValue = Float.parseFloat(customRefreshRateStr);
                    if (customRefreshRateValue > 0) {
                        addNativeFrameRateEntry(customRefreshRateValue, true);
                    }
                } catch (NumberFormatException e) {
                    getPrefs().edit().remove(PreferenceConfiguration.CUSTOM_REFRESH_RATE_PREF_STRING).apply();
                }
            }

            Display display = activity.getWindowManager().getDefaultDisplay();
            float maxSupportedFps = display.getRefreshRate();

            // Hide non-supported resolution/FPS combinations
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                int maxSupportedResW = 0;

                // Add a native resolution with any insets included for users that don't want content
                // behind the notch of their display
                boolean hasInsets = false;
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    DisplayCutout cutout;

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        // Use the much nicer Display.getCutout() API on Android 10+
                        cutout = display.getCutout();
                    }
                    else {
                        // Android 9 only
                        cutout = displayCutoutP;
                    }

                    if (cutout != null) {
                        int widthInsets = cutout.getSafeInsetLeft() + cutout.getSafeInsetRight();
                        int heightInsets = cutout.getSafeInsetBottom() + cutout.getSafeInsetTop();

                        if (widthInsets != 0 || heightInsets != 0) {
                            DisplayMetrics metrics = new DisplayMetrics();
                            display.getRealMetrics(metrics);

                            int width = Math.max(metrics.widthPixels - widthInsets, metrics.heightPixels - heightInsets);
                            int height = Math.min(metrics.widthPixels - widthInsets, metrics.heightPixels - heightInsets);

                            addNativeResolutionEntries(width, height, false, false);
                            hasInsets = true;
                        }
                    }
                }

                // Always allow resolutions that are smaller or equal to the active
                // display resolution because decoders can report total non-sense to us.
                // For example, a p201 device reports:
                // AVC Decoder: OMX.amlogic.avc.decoder.awesome
                // HEVC Decoder: OMX.amlogic.hevc.decoder.awesome
                // AVC supported width range: 64 - 384
                // HEVC supported width range: 64 - 544
                for (Display.Mode candidate : display.getSupportedModes()) {
                    // Some devices report their dimensions in the portrait orientation
                    // where height > width. Normalize these to the conventional width > height
                    // arrangement before we process them.

                    int width = Math.max(candidate.getPhysicalWidth(), candidate.getPhysicalHeight());
                    int height = Math.min(candidate.getPhysicalWidth(), candidate.getPhysicalHeight());

                    // Some TVs report strange values here, so let's avoid native resolutions on a TV
                    // unless they report greater than 4K resolutions.
                    if (!activity.getPackageManager().hasSystemFeature(PackageManager.FEATURE_TELEVISION) ||
                            (width > 3840 || height > 2160)) {
                        addNativeResolutionEntries(width, height, hasInsets, false);
                    }

                    if ((width >= 3840 || height >= 2160) && maxSupportedResW < 3840) {
                        maxSupportedResW = 3840;
                    }
                    else if ((width >= 2560 || height >= 1440) && maxSupportedResW < 2560) {
                        maxSupportedResW = 2560;
                    }
                    else if ((width >= 1920 || height >= 1080) && maxSupportedResW < 1920) {
                        maxSupportedResW = 1920;
                    }

                    if (candidate.getRefreshRate() > maxSupportedFps) {
                        maxSupportedFps = candidate.getRefreshRate();
                    }
                }

                // This must be called to do runtime initialization before calling functions that evaluate
                // decoder lists.
                MediaCodecHelper.initialize(getContext(), GlPreferences.readPreferences(requireContext()).glRenderer);

                MediaCodecInfo avcDecoder = MediaCodecHelper.findProbableSafeDecoder("video/avc", -1);
                MediaCodecInfo hevcDecoder = MediaCodecHelper.findProbableSafeDecoder("video/hevc", -1);

                if (avcDecoder != null) {
                    Range<Integer> avcWidthRange = avcDecoder.getCapabilitiesForType("video/avc").getVideoCapabilities().getSupportedWidths();

                    LimeLog.info("AVC supported width range: "+avcWidthRange.getLower()+" - "+avcWidthRange.getUpper());

                    // If 720p is not reported as supported, ignore all results from this API
                    if (avcWidthRange.contains(1280)) {
                        if (avcWidthRange.contains(3840) && maxSupportedResW < 3840) {
                            maxSupportedResW = 3840;
                        }
                        else if (avcWidthRange.contains(1920) && maxSupportedResW < 1920) {
                            maxSupportedResW = 1920;
                        }
                        else if (maxSupportedResW < 1280) {
                            maxSupportedResW = 1280;
                        }
                    }
                }

                if (hevcDecoder != null) {
                    Range<Integer> hevcWidthRange = hevcDecoder.getCapabilitiesForType("video/hevc").getVideoCapabilities().getSupportedWidths();

                    LimeLog.info("HEVC supported width range: "+hevcWidthRange.getLower()+" - "+hevcWidthRange.getUpper());

                    // If 720p is not reported as supported, ignore all results from this API
                    if (hevcWidthRange.contains(1280)) {
                        if (hevcWidthRange.contains(3840) && maxSupportedResW < 3840) {
                            maxSupportedResW = 3840;
                        }
                        else if (hevcWidthRange.contains(1920) && maxSupportedResW < 1920) {
                            maxSupportedResW = 1920;
                        }
                        else if (maxSupportedResW < 1280) {
                            maxSupportedResW = 1280;
                        }
                    }
                }

                LimeLog.info("Maximum resolution slot: "+maxSupportedResW);

                if (maxSupportedResW != 0) {
                    if (maxSupportedResW < 3840) {
                        // 4K is unsupported
                        removeEntryFromListAndSetValue(PreferenceConfiguration.RESOLUTION_PREF_STRING, PreferenceConfiguration.RES_4K, PreferenceConfiguration.RES_1440P);
                    }
                    if (maxSupportedResW < 2560) {
                        // 1440p is unsupported
                        removeEntryFromListAndSetValue(PreferenceConfiguration.RESOLUTION_PREF_STRING, PreferenceConfiguration.RES_1440P, PreferenceConfiguration.RES_1080P);
                    }
                    if (maxSupportedResW < 1920) {
                        // 1080p is unsupported
                        removeEntryFromListAndSetValue(PreferenceConfiguration.RESOLUTION_PREF_STRING, PreferenceConfiguration.RES_1080P, PreferenceConfiguration.RES_720P);
                    }
                    // Never remove 720p
                }
            }
            else {
                // We can get the true metrics via the getRealMetrics() function (unlike the lies
                // that getWidth() and getHeight() tell to us).
                DisplayMetrics metrics = new DisplayMetrics();
                display.getRealMetrics(metrics);
                int width = Math.max(metrics.widthPixels, metrics.heightPixels);
                int height = Math.min(metrics.widthPixels, metrics.heightPixels);
                addNativeResolutionEntries(width, height, false, false);
            }

            arrangeResolutions(display);

            if (!PreferenceConfiguration.readPreferences(this.getActivity()).unlockFps) {
                // We give some extra room in case the FPS is rounded down
                if (maxSupportedFps < 118) {
                    removeEntryFromListAndSetValue(PreferenceConfiguration.FPS_PREF_STRING, "120", "90");
                }
                if (maxSupportedFps < 88) {
                    // 1080p is unsupported
                    removeEntryFromListAndSetValue(PreferenceConfiguration.FPS_PREF_STRING, "90", "60");
                }
                // Never remove 30 FPS or 60 FPS
            }
            addNativeFrameRateEntry(maxSupportedFps, false);

            // Android L introduces the drop duplicate behavior of releaseOutputBuffer()
            // that the unlock FPS option relies on to not massively increase latency.
            findPreference(PreferenceConfiguration.UNLOCK_FPS_STRING).setOnPreferenceChangeListener(new Preference.OnPreferenceChangeListener() {
                @Override
                public boolean onPreferenceChange(Preference preference, Object newValue) {
                    // HACK: We need to let the preference change succeed before reinitializing to ensure
                    // it's reflected in the new layout.
                    reloadSettings();

                    // Allow the original preference change to take place
                    return true;
                }
            });

            // Remove HDR preference for devices below Nougat
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
                LimeLog.info("Excluding HDR toggle based on OS");
                remove("checkbox_enable_hdr");
            }
            else {
                Display.HdrCapabilities hdrCaps = display.getHdrCapabilities();
                Log.d("HDR CAP", display + "");
                // We must now ensure our display is compatible with HDR10
                boolean foundHdr10 = false;
                if (hdrCaps != null) {
                    // getHdrCapabilities() returns null on Lenovo Lenovo Mirage Solo (vega), Android 8.0
                    for (int hdrType : hdrCaps.getSupportedHdrTypes()) {
                        if (hdrType == Display.HdrCapabilities.HDR_TYPE_HDR10) {
                            foundHdr10 = true;
                            break;
                        }
                    }
                }

                if (!foundHdr10) {
                    LimeLog.info("Excluding HDR toggle based on display capabilities");
                        remove("checkbox_enable_hdr");
                }
                else if (PreferenceConfiguration.isShieldAtvFirmwareWithBrokenHdr()) {
                    LimeLog.info("Disabling HDR toggle on old broken SHIELD TV firmware");
                        TwoStatePreference hdrPref = findPreference("checkbox_enable_hdr");
                    hdrPref.setEnabled(false);
                    hdrPref.setChecked(false);
                    hdrPref.setSummary("Update the firmware on your NVIDIA SHIELD Android TV to enable HDR");
                }
            }

            appendPreferenceEntry(findPreference(PreferenceConfiguration.RESOLUTION_PREF_STRING), getString(R.string.set_enter_value), ENTER_VALUE);
            appendPreferenceEntry(findPreference(PreferenceConfiguration.FPS_PREF_STRING), getString(R.string.set_enter_value), ENTER_VALUE);
            ((SeekBarPreference) findPreference(PreferenceConfiguration.BITRATE_PREF_STRING)).typing =
                    () -> openCustomValue(PreferenceConfiguration.CUSTOM_BITRATE_PREF_STRING);

            // Add a listener to the FPS and resolution preference
            // so the bitrate can be auto-adjusted
            findPreference(PreferenceConfiguration.RESOLUTION_PREF_STRING).setOnPreferenceChangeListener(new Preference.OnPreferenceChangeListener() {
                @Override
                public boolean onPreferenceChange(Preference preference, Object newValue) {
                    SharedPreferences prefs = getPrefs();
                    String valueStr = (String) newValue;
                    if (valueStr.equals(ENTER_VALUE)) {
                        openCustomValue(PreferenceConfiguration.CUSTOM_RESOLUTION_PREF_STRING);
                        return false;
                    }

                    // Write the new bitrate value
                    resetBitrateToDefault(prefs, valueStr, null);

                    // Allow the original preference change to take place
                    return true;
                }
            });
            findPreference(PreferenceConfiguration.FPS_PREF_STRING).setOnPreferenceChangeListener(new Preference.OnPreferenceChangeListener() {
                @Override
                public boolean onPreferenceChange(Preference preference, Object newValue) {
                    SharedPreferences prefs = getPrefs();
                    String valueStr = (String) newValue;
                    if (valueStr.equals(ENTER_VALUE)) {
                        openCustomValue(PreferenceConfiguration.CUSTOM_REFRESH_RATE_PREF_STRING);
                        return false;
                    }

                    // Write the new bitrate value
                    resetBitrateToDefault(prefs, null, valueStr);

                    // Allow the original preference change to take place
                    return true;
                }
            });

            findPreference("checkbox_enable_perf_logging").setOnPreferenceChangeListener(new Preference.OnPreferenceChangeListener() {
                @Override
                public boolean onPreferenceChange(Preference preference, Object newValue) {
                    Boolean loggingEnabled = (Boolean) newValue;

                    if(!loggingEnabled) {
                        new PerformanceDataTracker().clearLogs(preference.getContext());
                    }

                    // Allow the original preference change to take place
                    return true;
                }
            });

            Preference _pref;
            _pref = findPreference("edit_screen_controls");
            if (_pref != null) {
                _pref.setOnPreferenceClickListener(preference -> {
                    startActivity(new Intent(requireActivity(), OverlayEditorActivity.class));
                    return true;
                });
            }

            _pref = findPreference("try_touch");
            if (_pref != null) {
                _pref.setOnPreferenceClickListener(preference -> {
                    startActivity(new Intent(requireActivity(), OverlayEditorActivity.class).putExtra(OverlayEditorActivity.TRY, true));
                    return true;
                });
            }

            _pref = findPreference("keyboard_service");
            if (_pref != null) {
                // Newer versions of Android do it without the service
                _pref.setVisible(!KeyboardCapture.isBuiltIn());
                if (KeyboardCapture.isServiceOn(requireContext())) _pref.setSummary(R.string.summary_keyboard_service_on);
                _pref.setOnPreferenceClickListener(preference -> {
                    startActivity(new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS));
                    return true;
                });
            }

            _pref = findPreference("arrange_quick_menu");
            if (_pref != null) {
                _pref.setOnPreferenceClickListener(preference -> {
                    QuickMenuArranger.show(requireActivity(), null);
                    return true;
                });
            }

            _pref = findPreference("lsfg_dll");
            if (_pref != null) {
                showLossless();
                _pref.setOnPreferenceClickListener(preference -> {
                    startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),
                            PICK_LOSSLESS_DLL);
                    return true;
                });
            }

            _pref = findPreference("import_keyboard_file");
            if (_pref != null) {
                _pref.setOnPreferenceClickListener(new Preference.OnPreferenceClickListener() {
                    @Override
                    public boolean onPreferenceClick(Preference preference) {
                        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                        intent.addCategory(Intent.CATEGORY_OPENABLE);
                        intent.setType("application/json");
                        startActivityForResult(intent, READ_REQUEST_CODE);
                        return false;
                    }
                });
            }

            _pref = findPreference("import_special_button_file");
            if (_pref != null) {
                _pref.setOnPreferenceClickListener(new Preference.OnPreferenceClickListener() {
                    @Override
                    public boolean onPreferenceClick(Preference preference) {
                        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                        intent.addCategory(Intent.CATEGORY_OPENABLE);
                        intent.setType("application/json");
                        startActivityForResult(intent, READ_REQUEST_SPECIAL_CODE);
                        return false;
                    }
                });
            }

            _pref = findPreference("share_performance_logs");
            if (_pref != null) {
                _pref.setOnPreferenceClickListener(new Preference.OnPreferenceClickListener() {
                    @Override
                    public boolean onPreferenceClick(Preference preference) {
                        Context context = preference.getContext();
                        PerformanceDataTracker tracker = new PerformanceDataTracker();
                        String logs = tracker.getLog(context);

                        if (logs == null || logs.trim().isEmpty()) {
                            Toast.makeText(context, context.getString(R.string.toast_no_logs), Toast.LENGTH_SHORT).show();
                            return false;
                        }

                        String prefixMessage = context.getString(R.string.email_prefix_message);
                        String emailRecipient = context.getString(R.string.email_recipient);
                        String emailSubject = context.getString(R.string.email_subject);
                        String chooserTitle = context.getString(R.string.email_chooser_title);
                        String noEmailClientsMsg = context.getString(R.string.toast_no_email_clients);

                        try {
                            File cacheDir = context.getCacheDir();
                            File logFile = new File(cacheDir, "artemistics_logs.txt");
                            try (FileOutputStream fos = new FileOutputStream(logFile)) {
                                fos.write(logs.getBytes(StandardCharsets.UTF_8));
                            }

                            Uri logFileUri = FileProvider.getUriForFile(context,
                                    context.getPackageName() + ".fileprovider",
                                    logFile);

                            Intent emailIntent = new Intent(Intent.ACTION_SEND);
                            emailIntent.setType("text/plain");
                            emailIntent.putExtra(Intent.EXTRA_EMAIL, new String[]{emailRecipient});
                            emailIntent.putExtra(Intent.EXTRA_SUBJECT, emailSubject);
                            emailIntent.putExtra(Intent.EXTRA_TEXT, prefixMessage);
                            emailIntent.putExtra(Intent.EXTRA_STREAM, logFileUri);

                            emailIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);

                            context.startActivity(Intent.createChooser(emailIntent, chooserTitle));
                        } catch (IOException e) {
                            Log.d("PerformanceDataTracker", "Error creating log file");
                        } catch (android.content.ActivityNotFoundException ex) {
                            Toast.makeText(context, noEmailClientsMsg, Toast.LENGTH_SHORT).show();
                        }
                        return false;
                    }
                });
            }

            _pref = findPreference("export_keyboard_file");
            if (_pref != null) {
                _pref.setOnPreferenceClickListener(new Preference.OnPreferenceClickListener() {
                    @Override
                    public boolean onPreferenceClick(Preference preference) {
                        File file = new File(requireActivity().getExternalCacheDir(),"export_settings");
                        if(!file.exists()){
                            file.mkdir();
                        }
                        File file1= getLayoutFile(file);
                        if(file1==null){
                            Toast.makeText(requireActivity(),getString(R.string.pref_error_occurred),Toast.LENGTH_SHORT).show();
                            return false;
                        }
                        Uri uri;
                        Intent intent = new Intent(Intent.ACTION_SEND);
                        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        String authority= BuildConfig.APPLICATION_ID+".fileprovider";
                        uri = FileProvider.getUriForFile(requireActivity(),authority,file1);
                        intent.putExtra(Intent.EXTRA_STREAM, uri);
                        intent.setType("application/json");
                        startActivity(Intent.createChooser(intent,getString(R.string.pref_save_keyboard_profile)));
                        return false;
                    }
                });
            }

            _pref = findPreference("pref_debug_info");
            if (_pref != null) {
                _pref.setOnPreferenceClickListener(new Preference.OnPreferenceClickListener() {
                    @Override
                    public boolean onPreferenceClick(@NonNull Preference preference) {
                        Intent intent=new Intent(requireActivity(), DebugInfoActivity.class);
                        requireActivity().startActivity(intent);
                        return false;
                    }
                });
            }

            EditTextPreference bitrateEditPref = findPreference(PreferenceConfiguration.CUSTOM_BITRATE_PREF_STRING);
            if (bitrateEditPref != null) {
                bitrateEditPref.setOnPreferenceChangeListener((preference, newValue) -> {
                    String value = (String) newValue;
                    if (TextUtils.isEmpty(value)) {
                        Toast.makeText(getActivity(), getString(R.string.pref_enter_value_0_9999), Toast.LENGTH_SHORT).show();
                        return false;
                    }
                    int bitrate;
                    try {
                        bitrate = (int) (Float.parseFloat(value) * 1000);
                    } catch (NumberFormatException e) {
                        bitrate = 0;
                    }
                    if (bitrate <= 0) {
                        Toast.makeText(getActivity(), getString(R.string.pref_enter_value_0_9999), Toast.LENGTH_SHORT).show();
                        return false;
                    }
                    getPrefs().edit().putInt(PreferenceConfiguration.BITRATE_PREF_STRING, bitrate).apply();
                    Toast.makeText(getActivity(), getString(R.string.pref_set_success), Toast.LENGTH_SHORT).show();
                    return true;
                });
            }

            Preference presetPref = findPreference("device_preset_apply");
            if (presetPref != null) {
                presetPref.setOnPreferenceClickListener(preference -> {
                    DevicePreset.apply(requireActivity());
                    Toast.makeText(getActivity(), getString(R.string.device_preset_applied,
                            DevicePreset.describe(requireActivity())), Toast.LENGTH_LONG).show();
                    reloadSettings();
                    return true;
                });
            }

            EditTextPreference resolutionEditPref = findPreference(PreferenceConfiguration.CUSTOM_RESOLUTION_PREF_STRING);
            if (resolutionEditPref != null) {
                resolutionEditPref.setOnPreferenceChangeListener((preference, newValue) -> {
                    String value = (String) newValue;
                    if (TextUtils.isEmpty(value)) {
                        Toast.makeText(getActivity(), getString(R.string.pref_enter_value_0_9999), Toast.LENGTH_SHORT).show();
                        return false;
                    }

                    // Verify format: [width]x[height]
                    String[] resolutionSegments = value.split("x");
                    if (resolutionSegments.length != 2) {
                        Toast.makeText(getActivity(), getString(R.string.pref_error_occurred), Toast.LENGTH_SHORT).show();
                        return false;
                    }

                    try {
                        int width = Integer.parseInt(resolutionSegments[0]);
                        int height = Integer.parseInt(resolutionSegments[1]);
                        
                        if (width <= 0 || height <= 0) {
                            Toast.makeText(getActivity(), getString(R.string.pref_error_occurred), Toast.LENGTH_SHORT).show();
                            return false;
                        }

                        // Nearly the shape of the panel: make it exact, so there are no thin bars
                        int[] exact = DevicePreset.snapToPanel(getActivity(), width, height);
                        String snapped = exact[0] + "x" + exact[1];
                        if (!snapped.equals(value)) {
                            Toast.makeText(getActivity(), getString(R.string.custom_resolution_snapped, snapped), Toast.LENGTH_LONG).show();
                        }

                        // Use the value right away and reload settings
                        getPrefs().edit().putString(PreferenceConfiguration.RESOLUTION_PREF_STRING, snapped).apply();
                        resetBitrateToDefault(getPrefs(), snapped, null);
                        editAndReload(PreferenceConfiguration.CUSTOM_RESOLUTION_PREF_STRING, snapped);

                        // The preference would store the text that was typed
                        return snapped.equals(value);
                    } catch (NumberFormatException e) {
                        Toast.makeText(getActivity(), getString(R.string.pref_error_occurred), Toast.LENGTH_SHORT).show();
                        return false;
                    }
                });
            }

            EditTextPreference customRefreshRatePref = findPreference(PreferenceConfiguration.CUSTOM_REFRESH_RATE_PREF_STRING);
            if (customRefreshRatePref != null) {
                customRefreshRatePref.setOnPreferenceChangeListener((preference, newValue) -> {
                    String value = (String) newValue;
                    if (TextUtils.isEmpty(value)) {
                        Toast.makeText(getActivity(), getString(R.string.pref_enter_value_0_9999), Toast.LENGTH_SHORT).show();
                        return false;
                    }
                    
                    try {
                        float refreshRate = Float.parseFloat(value);
                        if (refreshRate <= 0) {
                            Toast.makeText(getActivity(), getString(R.string.pref_enter_value_0_9999), Toast.LENGTH_SHORT).show();
                            return false;
                        }
                        
                        // Format to max 3 decimal places
                        String formattedValue = String.format(Locale.ROOT, "%.3f", refreshRate);
                        // Remove trailing zeros
                        formattedValue = formattedValue.replaceAll("0+$", "").replaceAll("\\.$", "");

                        // Use the value right away, written like the entry of the list
                        String fps = refreshRate == Math.round(refreshRate) ? Integer.toString(Math.round(refreshRate)) : Float.toString(Float.parseFloat(formattedValue));
                        getPrefs().edit().putString(PreferenceConfiguration.FPS_PREF_STRING, fps).apply();
                        resetBitrateToDefault(getPrefs(), null, fps);
                        editAndReload(PreferenceConfiguration.CUSTOM_REFRESH_RATE_PREF_STRING, formattedValue);

                        return true;
                    } catch (NumberFormatException e) {
                        Toast.makeText(getActivity(), getString(R.string.pref_error_occurred), Toast.LENGTH_SHORT).show();
                        return false;
                    }
                });
            }
        }

        private void removeEntryFromListAndSetValue(String resolutionPrefString, String entryToRemove, String nextDefault) {
            removeValue(resolutionPrefString, entryToRemove, new Runnable() {
                @Override
                public void run() {
                    SharedPreferences prefs = getPrefs();
                    setValue(resolutionPrefString, nextDefault);
                    resetBitrateToDefault(prefs, null, null);
                }
            });
        }

        private void editAndReload(String prefKey, String newVal) {
            SharedPreferences prefs = getPrefs();
            prefs.edit().putString(prefKey, newVal).apply();

            reloadSettings();
        }

        protected void reloadSettings() {
            // HACK: We need to let the preference change succeed before reinitializing to ensure
            // it's reflected in the new layout.
            final Handler h = new Handler();
            h.postDelayed(new Runnable() {
                @Override
                public void run() {
                    // Ensure the activity is still open when this timeout expires
                    StreamSettings settingsActivity = (StreamSettings) SettingsFragment.this.getActivity();
                    if (settingsActivity != null) {
                        settingsActivity.reloadSettings();
                    }
                }
            }, 500);
        }

        int READ_REQUEST_CODE = 1001;
        int READ_REQUEST_SPECIAL_CODE = 1002;
        private static final int PICK_LOSSLESS_DLL = 1003;

        private void showLossless() {
            Preference dll = findPreference("lsfg_dll");
            if (dll == null) {
                return;
            }
            Context context = requireContext().getApplicationContext();
            // Asks the GPU and reads the file, so not on this thread
            new Thread(() -> {
                String missing = LsfgScreen.missing();
                LsfgScreen.Dll found = LsfgScreen.inspect(LsfgScreen.dll(context));
                say(dll, missing != null ? context.getString(R.string.lsfg_unavailable, missing, LsfgScreen.gpu()) :
                        found.good() ? context.getString(R.string.lsfg_dll_ready, found.shaders) : context.getString(R.string.lsfg_dll_none));
            }).start();
        }

        private void takeLossless(Uri uri) {
            Preference dll = findPreference("lsfg_dll");
            Context context = requireContext().getApplicationContext();
            say(dll, context.getString(R.string.lsfg_dll_reading));
            new Thread(() -> {
                String text;
                try {
                    LsfgScreen.Dll found = LsfgScreen.take(context, uri);
                    text = found.good() ? context.getString(R.string.lsfg_dll_ready, found.shaders) : context.getString(R.string.lsfg_dll_bad);
                } catch (IOException | SecurityException e) {
                    text = context.getString(R.string.lsfg_dll_unread, e.getMessage());
                }
                say(dll, text);
            }).start();
        }

        private void say(Preference preference, String text) {
            new Handler(Looper.getMainLooper()).post(() -> {
                preference.setSummary(text);
                if (board != null) board.show();
            });
        }

        @Override
        public void onActivityResult(int requestCode, int resultCode, Intent data) {
            super.onActivityResult(requestCode, resultCode, data);
            if (requestCode == PICK_LOSSLESS_DLL && resultCode == Activity.RESULT_OK && data != null && data.getData() != null) {
                takeLossless(data.getData());
                return;
            }
            if (requestCode == READ_REQUEST_CODE && resultCode == Activity.RESULT_OK && data.getData() != null) {
                try {
                    Uri uri = data.getData();
                    String json = FileUriUtils.openUriForRead(getActivity(), uri);
                    if (TextUtils.isEmpty(json)) {
                        Toast.makeText(getActivity(), getString(R.string.pref_empty_file), Toast.LENGTH_SHORT).show();
                        return;
                    }
                    String name = LayoutImport.importFile(requireActivity(), json);
                    Toast.makeText(getActivity(), getString(R.string.set_layout_imported, name), Toast.LENGTH_SHORT).show();
                } catch (Exception e) {
                    e.printStackTrace();
                    Toast.makeText(getActivity(), getString(R.string.pref_error_occurred) + e.getMessage(), Toast.LENGTH_SHORT).show();
                }
                return;
            }

            if (requestCode == READ_REQUEST_SPECIAL_CODE && resultCode == Activity.RESULT_OK && data.getData() != null) {
                try {
                    Uri uri = data.getData();
                    String json = FileUriUtils.openUriForRead(getActivity(), uri);
                    if (TextUtils.isEmpty(json)) {
                        Toast.makeText(getActivity(), getString(R.string.pref_empty_file), Toast.LENGTH_SHORT).show();
                        return;
                    }
                    SharedPreferences.Editor prefEditor = getActivity().getSharedPreferences(GameMenu.PREF_NAME, Activity.MODE_PRIVATE).edit();
                    prefEditor.putString(GameMenu.KEY_NAME, json);
                    prefEditor.apply();
                    Toast.makeText(getActivity(), getString(R.string.pref_import_success), Toast.LENGTH_SHORT).show();
                } catch (Exception e) {
                    e.printStackTrace();
                    Toast.makeText(getActivity(), getString(R.string.pref_error_occurred) + e.getMessage(), Toast.LENGTH_SHORT).show();
                }
            }
        }

        /** The layout of the on-screen buttons in use as a file, or null. */
        private File getLayoutFile(File folder) {
            try {
                String json = LayoutImport.export(requireActivity());
                File file = new File(folder, "artemis_layout.json");
                return FileUriUtils.writerFileString(file, json) ? file : null;
            } catch (JSONException e) {
                return null;
            }
        }

        //获取所有设置项配置文件
        private File getAllJsonData(File file){
            SharedPreferences pref = getPrefs();
            Map<String,?> map = pref.getAll();
            //获取适配电脑的数据库信息
//            List<ComputerDetails> map= new ComputerDatabaseManager(context).getAllComputers();
            File file1= new File(file,"allJSON.json");
            String jsonStr=new Gson().toJson(map);
            if(!FileUriUtils.writerFileString(file1,jsonStr)){
                return null;
            }
            return file1;
        }
    }
}


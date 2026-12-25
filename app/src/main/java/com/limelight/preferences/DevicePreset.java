package com.limelight.preferences;

import android.app.Activity;
import android.content.SharedPreferences;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import android.os.Build;
import android.view.Display;

import androidx.preference.PreferenceManager;

import com.limelight.LimeLog;
import com.limelight.utils.DisplayTuning;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** Video settings derived from the panel of the device the app is running on. */
public final class DevicePreset {
    // Raise this when the values improve, so that updated installations get them too
    private static final int VERSION = 2;
    private static final String SIGNATURE = "signature";
    private static final String LEGACY_APPLIED_PREF_STRING = "device_preset_applied";

    private final int width, height, fps, bitrateKbps;

    private DevicePreset(Activity activity) {
        Display display = activity.getWindowManager().getDefaultDisplay();
        int[] panel = panelSize(display);
        // Above roughly 5 megapixels, 120 FPS costs far more bandwidth and heat than the extra
        // sharpness is worth, so large tablets stream at three quarters of the panel size.
        int[] size = (long) panel[0] * panel[1] > 5_000_000 ?
                DisplayTuning.scaleExact(panel[0], panel[1], 0.75) : panel;
        width = size[0];
        height = size[1];

        float fastest = display.getRefreshRate();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            for (Display.Mode mode : display.getSupportedModes()) {
                fastest = Math.max(fastest, mode.getRefreshRate());
            }
        }
        fps = fastest >= 118 ? 120 : fastest >= 88 ? 90 : 60;
        bitrateKbps = DisplayTuning.suggestBitrateKbps(width, height, fps);
    }

    /** Panel size in landscape. */
    static int[] panelSize(Display display) {
        int w, h;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            w = display.getMode().getPhysicalWidth();
            h = display.getMode().getPhysicalHeight();
        } else {
            android.graphics.Point p = new android.graphics.Point();
            display.getRealSize(p);
            w = p.x;
            h = p.y;
        }
        return new int[]{Math.max(w, h), Math.min(w, h)};
    }

    /** Makes a size that is within 4% of the panel's aspect ratio match it exactly, keeping the number of lines. */
    static int[] snapToPanel(Activity activity, int width, int height) {
        int[] panel = panelSize(activity.getWindowManager().getDefaultDisplay());
        double typed = (double) Math.max(width, height) / Math.min(width, height);
        if (Math.abs(typed * panel[1] / panel[0] - 1) > 0.04) {
            return new int[]{width, height};
        }
        int[] size = DisplayTuning.sizeForHeight(panel[0], panel[1], Math.min(width, height));
        return height > width ? new int[]{size[1], size[0]} : size;
    }

    private static String deviceName() {
        String model = Build.MODEL.toUpperCase(Locale.ROOT);
        if (model.matches("PLK110|CPH27(45|47|49)")) {
            return "OnePlus 15";
        }
        if (model.equals("OPD2512")) {
            return "OPPO Pad 5 Pro";
        }
        return Build.MANUFACTURER + " " + Build.MODEL;
    }

    public static String describe(Activity activity) {
        DevicePreset p = new DevicePreset(activity);
        return deviceName() + ": " + p.width + "x" + p.height + ", " + p.fps + " FPS, " + p.bitrateKbps / 1000 + " Mbps";
    }

    static String resolution(Activity activity) {
        DevicePreset p = new DevicePreset(activity);
        return p.width + "x" + p.height;
    }

    /**
     * Snapdragon 8 Gen 2 and newer hold every decoded frame behind a fence unless told otherwise.
     * Asks the decoder itself whether it has that switch, instead of keeping a list of chips.
     */
    private static boolean hasSnapdragonFence() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return false;
        }
        for (MediaCodecInfo info : new MediaCodecList(MediaCodecList.REGULAR_CODECS).getCodecInfos()) {
            if (info.isEncoder() || !info.getName().startsWith("c2.qti.hevc.decoder")) {
                continue;
            }
            MediaCodec codec = null;
            try {
                codec = MediaCodec.createByCodecName(info.getName());
                for (String key : codec.getSupportedVendorParameters()) {
                    if (key.startsWith("vendor.qti-ext-output-fence") || key.startsWith("vendor.qti-ext-output-sw-fence")) {
                        return true;
                    }
                }
            } catch (Exception e) {
                LimeLog.warning("Couldn't query " + info.getName() + ": " + e);
            } finally {
                if (codec != null) {
                    codec.release();
                }
            }
        }
        return false;
    }

    private Map<String, Object> values() {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put(PreferenceConfiguration.RESOLUTION_PREF_STRING, width + "x" + height);
        values.put(PreferenceConfiguration.FPS_PREF_STRING, String.valueOf(fps));
        values.put(PreferenceConfiguration.BITRATE_PREF_STRING, bitrateKbps);
        values.put(PreferenceConfiguration.VIDEO_SCALE_MODE_PREF_STRING, "fit");
        values.put(PreferenceConfiguration.FRAME_PACING_PREF_STRING, "latency");
        values.put(PreferenceConfiguration.ENFORCE_DISPLAY_MODE_PREF_STRING, true);
        values.put(PreferenceConfiguration.ENABLE_ULTRA_LOW_LATENCY_PREF_STRING, hasSnapdragonFence());
        return values;
    }

    /** Values the settings have when nobody touched them. */
    private static Object untouchedValue(String key) {
        switch (key) {
            case PreferenceConfiguration.RESOLUTION_PREF_STRING: return PreferenceConfiguration.DEFAULT_RESOLUTION;
            case PreferenceConfiguration.FPS_PREF_STRING: return PreferenceConfiguration.DEFAULT_FPS;
            case PreferenceConfiguration.BITRATE_PREF_STRING: return PreferenceConfiguration.getDefaultBitrate(
                    PreferenceConfiguration.DEFAULT_RESOLUTION, PreferenceConfiguration.DEFAULT_FPS);
            case PreferenceConfiguration.VIDEO_SCALE_MODE_PREF_STRING: return "fit";
            case PreferenceConfiguration.FRAME_PACING_PREF_STRING: return "latency";
            default: return false;
        }
    }

    /** Remembers the values of the preset, to tell them apart from what the user changed. */
    private static SharedPreferences state(Activity activity) {
        return activity.getSharedPreferences("device_preset", Activity.MODE_PRIVATE);
    }

    private static String signature(Activity activity) {
        DevicePreset p = new DevicePreset(activity);
        return VERSION + "/" + Build.MODEL + "/" + p.width + "x" + p.height + "@" + p.fps;
    }

    private static void write(Activity activity, Map<String, Object> values, boolean onlyUntouched) {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(activity), state = state(activity);
        Map<String, ?> current = prefs.getAll();
        // The first version of this preset only left a flag, and wrote the same values as this one
        boolean legacy = current.containsKey(LEGACY_APPLIED_PREF_STRING);
        SharedPreferences.Editor edit = prefs.edit(), stateEdit = state.edit();
        boolean customSize = false;
        for (Map.Entry<String, Object> e : values.entrySet()) {
            String key = e.getKey();
            Object value = e.getValue(), now = current.get(key);
            boolean oldKey = legacy && !key.equals(PreferenceConfiguration.ENABLE_ULTRA_LOW_LATENCY_PREF_STRING);
            Object expected = state.contains(key) ? state.getString(key, null) : oldKey ? value : untouchedValue(key);
            boolean touched = now != null && !String.valueOf(now).equals(String.valueOf(expected));
            if (key.equals(PreferenceConfiguration.RESOLUTION_PREF_STRING) || key.equals(PreferenceConfiguration.FPS_PREF_STRING)) {
                customSize |= touched;
            } else if (key.equals(PreferenceConfiguration.BITRATE_PREF_STRING)) {
                // Belongs to the resolution and frame rate it was chosen for
                touched |= customSize;
            }
            stateEdit.putString(key, String.valueOf(value));
            if (onlyUntouched && touched) {
                continue;
            }
            if (value instanceof Boolean) {
                edit.putBoolean(key, (Boolean) value);
            } else if (value instanceof Integer) {
                edit.putInt(key, (Integer) value);
            } else {
                edit.putString(key, (String) value);
            }
        }
        edit.remove(LEGACY_APPLIED_PREF_STRING).apply();
        stateEdit.putString(SIGNATURE, signature(activity)).apply();
    }

    /** Whether every setting still has the value the preset gave it. */
    static boolean isInUse(SharedPreferences prefs, Activity activity) {
        SharedPreferences state = state(activity);
        for (Map.Entry<String, ?> e : state.getAll().entrySet()) {
            if (!e.getKey().equals(SIGNATURE) && !e.getValue().equals(String.valueOf(prefs.getAll().get(e.getKey())))) {
                return false;
            }
        }
        return state.contains(SIGNATURE);
    }

    /** Sets everything, including settings the user changed. */
    public static void apply(Activity activity) {
        write(activity, new DevicePreset(activity).values(), false);
    }

    /**
     * Applies the preset by itself on OPPO, OnePlus and realme devices: on the first run, after an
     * update that improves it, and when the panel changes. Settings the user changed are left alone.
     */
    public static boolean applyAutomatically(Activity activity) {
        if (!DisplayTuning.isColorOsFamily() || signature(activity).equals(state(activity).getString(SIGNATURE, null))) {
            return false;
        }
        Map<String, ?> before = PreferenceManager.getDefaultSharedPreferences(activity).getAll();
        write(activity, new DevicePreset(activity).values(), true);
        Map<String, Object> after = new HashMap<>(PreferenceManager.getDefaultSharedPreferences(activity).getAll());
        after.put(LEGACY_APPLIED_PREF_STRING, before.get(LEGACY_APPLIED_PREF_STRING));
        for (Map.Entry<String, Object> e : after.entrySet()) {
            if (e.getValue() != null && !e.getValue().equals(before.get(e.getKey()))) {
                return true;
            }
        }
        return false;
    }
}

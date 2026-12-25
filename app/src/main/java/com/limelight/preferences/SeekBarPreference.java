package com.limelight.preferences;

import android.content.Context;
import android.util.AttributeSet;

import androidx.preference.Preference;

import java.util.Locale;

/** A number within limits. {@link SettingsBoard} shows it as a slider right in the list. */
public class SeekBarPreference extends Preference {
    private static final String ANDROID_SCHEMA_URL = "http://schemas.android.com/apk/res/android";
    private static final String SEEKBAR_SCHEMA_URL = "http://schemas.moonlight-stream.com/apk/res/seekbar";

    private final String suffix;
    final int defaultValue, max, min, step, divisor;
    /** Runs instead of the usual question when the user wants to type a value. */
    Runnable typing;

    public SeekBarPreference(Context context, AttributeSet attrs) {
        super(context, attrs);
        int suffixId = attrs.getAttributeResourceValue(ANDROID_SCHEMA_URL, "text", 0);
        suffix = suffixId == 0 ? attrs.getAttributeValue(ANDROID_SCHEMA_URL, "text") : context.getString(suffixId);
        defaultValue = attrs.getAttributeIntValue(ANDROID_SCHEMA_URL, "defaultValue", PreferenceConfiguration.getDefaultBitrate(context));
        max = attrs.getAttributeIntValue(ANDROID_SCHEMA_URL, "max", 100);
        min = attrs.getAttributeIntValue(SEEKBAR_SCHEMA_URL, "min", 1);
        step = attrs.getAttributeIntValue(SEEKBAR_SCHEMA_URL, "step", 1);
        divisor = attrs.getAttributeIntValue(SEEKBAR_SCHEMA_URL, "divisor", 1);
        int message = attrs.getAttributeResourceValue(ANDROID_SCHEMA_URL, "dialogMessage", 0);
        if (message != 0 && getSummary() == null) setSummary(message);
    }

    String format(int value) {
        String text = divisor != 1 ? String.format((Locale) null, value % divisor == 0 ? "%.0f" : "%.1f", value / (float) divisor) : String.valueOf(value);
        return suffix == null ? text : suffix.length() > 1 ? text + " " + suffix : text + suffix;
    }

    int getValue() {
        return getPersistedInt(defaultValue);
    }

    /** Stores a value the user has chosen. */
    void choose(int chosen) {
        if (callChangeListener(chosen)) persistInt(chosen);
    }
}

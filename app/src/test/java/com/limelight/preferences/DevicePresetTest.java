package com.limelight.preferences;

import static org.junit.Assert.*;

import android.app.Activity;
import android.app.Application;
import android.content.SharedPreferences;

import androidx.preference.PreferenceManager;

import com.limelight.utils.DisplayTuning;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowBuild;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = {33}, application = Application.class)
public class DevicePresetTest {
    private Activity activity(String manufacturer, String model, String qualifiers) {
        ShadowBuild.setManufacturer(manufacturer);
        ShadowBuild.setBrand(manufacturer);
        ShadowBuild.setModel(model);
        RuntimeEnvironment.setQualifiers(qualifiers);
        return Robolectric.buildActivity(Activity.class).get();
    }

    private SharedPreferences prefs(Activity a) {
        return PreferenceManager.getDefaultSharedPreferences(a);
    }

    private static final String PHONE = "w1272dp-h2772dp-port-mdpi", TABLET = "w3392dp-h2400dp-land-mdpi";

    @Test public void phoneStreamsAtPanelSize() {
        Activity a = activity("OnePlus", "CPH2747", PHONE);
        assertTrue(DevicePreset.applyAutomatically(a));
        assertEquals("2772x1272", prefs(a).getString("list_resolution", null));
        assertEquals("latency", prefs(a).getString("frame_pacing", null));
        assertTrue(prefs(a).getBoolean("checkbox_enforce_display_mode", false));
        assertTrue(DevicePreset.describe(a).startsWith("OnePlus 15: 2772x1272"));
        assertTrue(DevicePreset.isInUse(prefs(a), a));
        assertFalse("nothing to do the second time", DevicePreset.applyAutomatically(a));
    }

    @Test public void tabletStreamsAtThreeQuarters() {
        Activity a = activity("OPPO", "OPD2512", TABLET);
        assertTrue(DevicePreset.applyAutomatically(a));
        assertEquals("2544x1800", prefs(a).getString("list_resolution", null));
    }

    @Test public void worksAfterTheXmlDefaultsWereWritten() {
        Activity a = activity("OPPO", "OPD2512", TABLET);
        PreferenceManager.setDefaultValues(a, com.limelight.R.xml.preferences, true);
        assertTrue(DevicePreset.applyAutomatically(a));
        assertEquals("2544x1800", prefs(a).getString("list_resolution", null));
        // The simulated panel runs at 60 Hz
        assertEquals("60", prefs(a).getString("list_fps", null));
        assertEquals(DisplayTuning.suggestBitrateKbps(2544, 1800, 60), prefs(a).getInt("seekbar_bitrate_kbps", 0));
        assertTrue(DevicePreset.isInUse(prefs(a), a));
    }

    @Test public void keepsWhatTheUserChanged() {
        Activity a = activity("OPPO", "OPD2512", TABLET);
        prefs(a).edit().putString("list_resolution", "1920x1080").putInt("seekbar_bitrate_kbps", 25000).commit();
        assertTrue(DevicePreset.applyAutomatically(a));
        assertEquals("1920x1080", prefs(a).getString("list_resolution", null));
        assertEquals("bitrate goes with the resolution", 25000, prefs(a).getInt("seekbar_bitrate_kbps", 0));
        assertTrue(prefs(a).getBoolean("checkbox_enforce_display_mode", false));
        assertFalse(DevicePreset.isInUse(prefs(a), a));
        DevicePreset.apply(a);
        assertEquals("2544x1800", prefs(a).getString("list_resolution", null));
        assertTrue(DevicePreset.isInUse(prefs(a), a));
    }

    @Test public void updatesTheFirstVersionOfThePreset() {
        Activity a = activity("OPPO", "OPD2512", TABLET);
        prefs(a).edit().putBoolean("device_preset_applied", true).putString("list_resolution", "2544x1800")
                .putString("list_fps", "120").putInt("seekbar_bitrate_kbps", 40000).putString("frame_pacing", "balanced")
                .putBoolean("checkbox_enforce_display_mode", true).commit();
        DevicePreset.applyAutomatically(a);
        assertEquals("changed by the user", 40000, prefs(a).getInt("seekbar_bitrate_kbps", 0));
        assertEquals("changed by the user", "balanced", prefs(a).getString("frame_pacing", null));
        assertTrue(prefs(a).contains("checkbox_ultra_low_latency"));
        assertFalse(prefs(a).contains("device_preset_applied"));
    }

    @Test public void adaptsToAnotherPanelUnlessChanged() {
        Activity a = activity("OPPO", "OPD2512", TABLET);
        DevicePreset.applyAutomatically(a);
        a = activity("OnePlus", "CPH2747", PHONE);
        assertTrue(DevicePreset.applyAutomatically(a));
        assertEquals("2772x1272", prefs(a).getString("list_resolution", null));
    }

    @Test public void leavesOtherBrandsAlone() {
        Activity a = activity("Google", "Pixel 9", PHONE);
        assertFalse(DevicePreset.applyAutomatically(a));
        assertFalse(prefs(a).contains("list_resolution"));
    }

    @Test public void customSizeSnapsToThePanel() {
        Activity a = activity("OPPO", "OPD2512", "w3392dp-h2400dp-land-mdpi");
        assertArrayEquals(new int[]{2544, 1800}, DevicePreset.snapToPanel(a, 2560, 1800));
        assertArrayEquals(new int[]{1800, 2544}, DevicePreset.snapToPanel(a, 1800, 2560));
        assertArrayEquals("a deliberate 16:9 is kept", new int[]{2560, 1440}, DevicePreset.snapToPanel(a, 2560, 1440));
    }
}

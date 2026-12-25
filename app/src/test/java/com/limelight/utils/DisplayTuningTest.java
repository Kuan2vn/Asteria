package com.limelight.utils;

import static org.junit.Assert.*;

import com.limelight.utils.DisplayTuning.Mode;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

public class DisplayTuningTest {
    // Panel modes modelled on the published specs; the real mode lists still have to be read on the devices.
    private static final Mode P60 = new Mode(1, 1272, 2772, 60f), P90 = new Mode(2, 1272, 2772, 90f),
            P120 = new Mode(3, 1272, 2772, 120.00001f), P165 = new Mode(4, 1272, 2772, 165f),
            PF120 = new Mode(5, 1080, 2354, 120f);
    private static final List<Mode> PHONE = Arrays.asList(P60, P90, P120, P165, PF120);
    private static final Mode T60 = new Mode(1, 3392, 2400, 60f), T120 = new Mode(2, 3392, 2400, 119.99f),
            T144 = new Mode(3, 3392, 2400, 144f), TS120 = new Mode(4, 2688, 1900, 120f);
    private static final List<Mode> TABLET = Arrays.asList(T60, T120, T144, TS120);

    @Test public void picks120WithoutChangingPanelResolution() {
        for (Mode now : Arrays.asList(P60, P90, P120, P165)) assertSame(P120, DisplayTuning.pickMode(PHONE, now, 120, false));
        for (Mode now : Arrays.asList(T60, T120, T144)) assertSame(T120, DisplayTuning.pickMode(TABLET, now, 120, false));
    }

    @Test public void otherFrameRates() {
        assertSame(P165, DisplayTuning.pickMode(PHONE, P60, 165, false));
        assertSame(T144, DisplayTuning.pickMode(TABLET, T60, 144, false));
        assertSame(P120, DisplayTuning.pickMode(PHONE, P60, 60, false));
        assertSame(P60, DisplayTuning.pickMode(PHONE, P120, 60, true));
        assertSame(P165, DisplayTuning.pickMode(PHONE, P60, 240, false));
    }

    private static String join(List<int[]> sizes) {
        StringBuilder out = new StringBuilder();
        for (int[] s : sizes) out.append(s[0]).append('x').append(s[1]).append(' ');
        return out.toString().trim();
    }

    @Test public void usualLineCountsInTheShapeOfThePanel() {
        assertEquals("1046x480 1308x600 1570x720 1962x900 2354x1080 2772x1272 3138x1440",
                join(DisplayTuning.panelSizes(2772, 1272)));
        assertEquals("678x480 848x600 1018x720 1272x900 1526x1080 2036x1440 2262x1600 2544x1800 3052x2160 3392x2400",
                join(DisplayTuning.panelSizes(3392, 2400)));
        assertEquals("1280x720 1920x1080", join(DisplayTuning.panelSizes(1920, 1080)).replaceAll(".*(1280x720).*(1920x1080).*", "$1 $2"));
        for (int[] panel : new int[][]{{2772, 1272}, {3392, 2400}, {2560, 1440}, {3000, 2120}, {1920, 1200}}) {
            List<int[]> sizes = DisplayTuning.panelSizes(panel[0], panel[1]);
            assertEquals(1, sizes.stream().filter(s -> s[0] == panel[0] && s[1] == panel[1]).count());
            for (int[] s : sizes) {
                assertEquals(0, s[0] % 2 + s[1] % 2);
                // Off by at most half a pixel pair
                assertEquals((double) s[1] * panel[0] / panel[1], s[0], 1);
            }
        }
        assertArrayEquals(new int[]{2544, 1800}, DisplayTuning.scaleExact(3392, 2400, 0.75));
    }

    @Test public void aspectFitsInsideBox() {
        for (double r : new double[]{16 / 9.0, 1.6, 1.5, 4 / 3.0, 21 / 9.0, 1, 0.5}) {
            int[] s = DisplayTuning.fitAspect(2544, 1800, r);
            assertTrue(s[0] <= 2544 && s[1] <= 1800);
            assertEquals(0, s[0] % 2 + s[1] % 2);
            assertEquals(r, (double) s[0] / s[1], r * 0.002);
        }
    }

    @Test public void windowSizeFollowsTheWindow() {
        for (int[] w : new int[][]{{1700, 1000}, {900, 1500}, {1200, 1200}, {3392, 1100}, {600, 380}}) {
            int[] s = DisplayTuning.fitWindow(2544, 1800, w[0], w[1]);
            double want = DisplayTuning.clampRatio((double) w[0] / w[1]);
            assertEquals(want, (double) s[0] / s[1], want * 0.003);
            assertTrue(s[0] <= 2544 && s[1] <= 2544);
            // About 900 lines, or all that fits in the box when the window is very flat
            assertTrue(Math.min(s[0], s[1]) >= Math.min(890, 2544 / Math.max(want, 1 / want) - 2));
        }
    }

    @Test public void everyMenuAspectGivesAUsableSize() {
        int[][] boxes = {{2772, 1272}, {2310, 1060}, {3392, 2400}, {2544, 1800}, {1920, 1080}, {1280, 720}};
        for (String aspect : DisplayTuning.ASPECTS) {
            double[] parsed = DisplayTuning.parseAspect(aspect);
            assertNotNull(aspect, parsed);
            for (int[] box : boxes) {
                double r = parsed[0];
                int[] size = r >= 1 ? DisplayTuning.fitAspect(box[0], box[1], r) : DisplayTuning.fitAspect(box[1], box[0], r);
                String what = aspect + " in " + box[0] + "x" + box[1] + " -> " + size[0] + "x" + size[1];
                assertEquals(what, r, (double) size[0] / size[1], r * 0.01);
                assertTrue(what, size[0] % 2 == 0 && size[1] % 2 == 0 && Math.min(size[0], size[1]) >= 256);
                assertTrue(what, Math.max(size[0], size[1]) <= box[0] && Math.min(size[0], size[1]) <= box[1]);
            }
        }
    }

    @Test public void parsesAspects() {
        assertEquals(21 / 9.0, DisplayTuning.parseAspect("21:9")[0], 1e-9);
        assertEquals(2.35, DisplayTuning.parseAspect("2,35")[0], 1e-9);
        assertArrayEquals(new double[]{1.6, 2560, 1600}, DisplayTuning.parseAspect("2560 × 1600"), 1e-9);
        for (String bad : new String[]{"", "abc", "0:9", "9:0", "100x100", "x", "5:1", "99999x2000"}) {
            assertNull(bad, DisplayTuning.parseAspect(bad));
        }
    }

    @Test public void recognisesTheFamily() {
        assertTrue(DisplayTuning.isColorOsFamily("OnePlus", "OnePlus"));
        assertTrue(DisplayTuning.isColorOsFamily("OPPO", "OPPO"));
        assertFalse(DisplayTuning.isColorOsFamily("Google", "google"));
    }

    @Test public void bitrateStaysWithinWifi5() {
        assertEquals(46500, DisplayTuning.suggestBitrateKbps(2772, 1272, 120));
        assertEquals(60000, DisplayTuning.suggestBitrateKbps(2544, 1800, 120));
    }
}

package com.limelight.utils;

import android.os.Build;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Display mode and stream size arithmetic. Free of Android state so it can be unit tested. */
public final class DisplayTuning {
    private DisplayTuning() {}

    public static final class Mode {
        public final int id, width, height;
        public final float hz;

        public Mode(int id, int width, int height, float hz) {
            this.id = id;
            this.width = width;
            this.height = height;
            this.hz = hz;
        }
    }

    public static boolean isColorOsFamily() {
        return isColorOsFamily(Build.MANUFACTURER, Build.BRAND);
    }

    static boolean isColorOsFamily(String manufacturer, String brand) {
        String s = (manufacturer + " " + brand).toLowerCase(Locale.ROOT);
        return s.contains("oppo") || s.contains("oneplus") || s.contains("realme");
    }

    static boolean isGoodMatch(float hz, float fps) {
        int r = Math.round(hz), f = Math.max(1, Math.round(fps));
        return r >= f && r % f <= 3;
    }

    /**
     * Picks a refresh rate without ever changing the panel resolution. ColorOS does not switch the
     * panel resolution for an app, and asking for it can lose the refresh rate request as well.
     */
    public static Mode pickMode(List<Mode> modes, Mode current, float fps, boolean preferLowest) {
        Mode best = current;
        boolean bestGood = isGoodMatch(current.hz, fps);
        for (Mode m : modes) {
            if (m.width != current.width || m.height != current.height) {
                continue;
            }
            boolean good = isGoodMatch(m.hz, fps);
            boolean better;
            if (good != bestGood) {
                better = good;
            } else if (good) {
                better = preferLowest ? m.hz < best.hz : m.hz > best.hz;
            } else {
                better = m.hz > best.hz;
            }
            if (better) {
                best = m;
                bestGood = good;
            }
        }
        return best;
    }

    private static int gcd(int a, int b) {
        return b == 0 ? a : gcd(b, a % b);
    }

    private static int even(double v) {
        return Math.max(2, (int) Math.round(v / 2) * 2);
    }

    /** Scales a size, keeping the aspect ratio exact whenever even dimensions allow it. */
    public static int[] scaleExact(int width, int height, double scale) {
        int g = gcd(width, height), rw = width / g, rh = height / g;
        int step = (rw % 2 == 0 && rh % 2 == 0) ? 1 : 2;
        if (g / step >= 4) {
            int k = Math.max(step, Math.min(g / step * step, (int) Math.round(g * scale / step) * step));
            return new int[]{rw * k, rh * k};
        }
        return new int[]{even(width * scale), even(height * scale)};
    }

    /** Size with the given number of lines and the aspect ratio of the panel, exact to the nearest pixel pair. */
    public static int[] sizeForHeight(int panelWidth, int panelHeight, int height) {
        return new int[]{even((double) height * panelWidth / panelHeight), height & ~1};
    }

    private static final int[] HEIGHTS = {480, 600, 720, 900, 1080, 1440, 1600, 1800, 2160};

    /** The usual line counts (480p, 720p, 1080p...) in the shape of the panel, plus the panel size itself. */
    public static List<int[]> panelSizes(int width, int height) {
        List<int[]> out = new ArrayList<>();
        boolean panelAdded = false;
        for (int h : HEIGHTS) {
            if (!panelAdded && h >= height * 0.97) {
                out.add(new int[]{width, height});
                panelAdded = true;
            }
            // Above the panel size only 1440p is offered: a sharper downscaled picture on phones
            if (h < height * 0.97 || (h == 1440 && height < 1400)) {
                out.add(sizeForHeight(width, height, h));
            }
        }
        if (!panelAdded) {
            out.add(new int[]{width, height});
        }
        return out;
    }

    /** Largest even size of the given aspect ratio that fits in the box. */
    public static int[] fitAspect(int boxWidth, int boxHeight, double ratio) {
        double w = Math.min(boxWidth, boxHeight * ratio);
        return new int[]{Math.min(even(w), boxWidth & ~1), Math.min(even(w / ratio), boxHeight & ~1)};
    }

    /**
     * Stream size for a floating window: its aspect ratio, inside the configured resolution, and not
     * much larger than what the window can show (but never below 900 lines, to keep the PC usable).
     */
    public static int[] fitWindow(int boxWidth, int boxHeight, int windowWidth, int windowHeight) {
        double ratio = clampRatio((double) windowWidth / windowHeight);
        int[] full = fitAspect(Math.max(boxWidth, boxHeight), ratio >= 1 ? Math.min(boxWidth, boxHeight)
                : Math.max(boxWidth, boxHeight), ratio);
        double scale = Math.max(1.25 * windowWidth / full[0], 900.0 / Math.min(full[0], full[1]));
        if (scale >= 1) {
            return full;
        }
        return new int[]{even(full[0] * scale), even(full[1] * scale)};
    }

    /** Aspect ratios offered in the in-stream menu. */
    public static final String[] ASPECTS = {"16:9", "16:10", "3:2", "4:3", "21:9", "32:9", "1:1", "9:16"};

    public static double clampRatio(double ratio) {
        return Math.max(0.25, Math.min(4.0, ratio));
    }

    /** Parses "21:9", "2.35" or "2560x1600". Returns {ratio, 0, 0} or {ratio, width, height}, or null. */
    public static double[] parseAspect(String text) {
        try {
            String s = text.trim().toLowerCase(Locale.ROOT).replace(',', '.').replace('×', 'x').replace(" ", "");
            if (s.contains("x")) {
                String[] p = s.split("x");
                int w = Integer.parseInt(p[0]) & ~1, h = Integer.parseInt(p[1]) & ~1;
                if (p.length != 2 || w < 256 || h < 256 || w > 8192 || h > 8192) {
                    return null;
                }
                double r = (double) w / h;
                return r == clampRatio(r) ? new double[]{r, w, h} : null;
            }
            double r;
            if (s.contains(":")) {
                String[] p = s.split(":");
                r = Double.parseDouble(p[0]) / Double.parseDouble(p[1]);
            } else {
                r = Double.parseDouble(s);
            }
            return r == clampRatio(r) ? new double[]{r, 0, 0} : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** HEVC bitrate that stays sharp without saturating a 5 GHz Wi-Fi 5 link. */
    public static int suggestBitrateKbps(int width, int height, float fps) {
        double kbps = (double) width * height * fps * 0.11 / 1000;
        return (int) Math.max(8000, Math.min(60000, Math.round(kbps / 500) * 500));
    }
}

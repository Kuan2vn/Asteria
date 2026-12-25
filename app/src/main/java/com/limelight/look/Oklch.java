package com.limelight.look;

/** Colour arithmetic: lightness, chroma and hue as the eye sees them, and contrast between two colours. */
final class Oklch {
    private Oklch() {
    }

    static int rgb(double r, double g, double b) {
        return 0xFF000000 | clamp(r) << 16 | clamp(g) << 8 | clamp(b);
    }

    private static int clamp(double v) {
        return (int) Math.round(Math.max(0, Math.min(255, v)));
    }

    static int mix(int a, int b, double share) {
        return rgb(red(a) + (red(b) - red(a)) * share, green(a) + (green(b) - green(a)) * share, blue(a) + (blue(b) - blue(a)) * share);
    }

    static int alpha(int color, double alpha) {
        return color & 0xFFFFFF | clamp(alpha * 255) << 24;
    }

    private static int red(int c) {
        return c >> 16 & 255;
    }

    private static int green(int c) {
        return c >> 8 & 255;
    }

    private static int blue(int c) {
        return c & 255;
    }

    private static double linear(int v) {
        double x = v / 255.0;
        return x <= .04045 ? x / 12.92 : Math.pow((x + .055) / 1.055, 2.4);
    }

    static double luminance(int c) {
        return .2126 * linear(red(c)) + .7152 * linear(green(c)) + .0722 * linear(blue(c));
    }

    static double contrast(int a, int b) {
        double x = luminance(a), y = luminance(b);
        return (Math.max(x, y) + .05) / (Math.min(x, y) + .05);
    }

    /** Lightness 0 to 1, chroma, hue in degrees. */
    static double[] of(int c) {
        double r = linear(red(c)), g = linear(green(c)), b = linear(blue(c));
        double l = Math.cbrt(.4122214708 * r + .5363325363 * g + .0514459929 * b);
        double m = Math.cbrt(.2119034982 * r + .6806995451 * g + .1073969566 * b);
        double s = Math.cbrt(.0883024619 * r + .2817188376 * g + .6299787005 * b);
        double x = 1.9779984951 * l - 2.428592205 * m + .4505937099 * s;
        double y = .0259040371 * l + .7827717662 * m - .808675766 * s;
        return new double[]{.2104542553 * l + .793617785 * m - .0040720468 * s, Math.hypot(x, y),
                (Math.toDegrees(Math.atan2(y, x)) + 360) % 360};
    }

    /** What the screen cannot show loses chroma, never lightness or hue. */
    static int color(double lightness, double chroma, double hue) {
        double w = Math.toRadians(hue);
        double[] v = new double[3];
        for (int i = 0; i < 61; i++) {
            double c = chroma * (1 - i / 60.0), a = c * Math.cos(w), b = c * Math.sin(w);
            double l = Math.pow(lightness + .3963377774 * a + .2158037573 * b, 3);
            double m = Math.pow(lightness - .1055613458 * a - .0638541728 * b, 3);
            double s = Math.pow(lightness - .0894841775 * a - 1.291485548 * b, 3);
            v[0] = 4.0767416621 * l - 3.3077115913 * m + .2309699292 * s;
            v[1] = -1.2684380046 * l + 2.6097574011 * m - .3413193965 * s;
            v[2] = -.0041960863 * l - .7034186147 * m + 1.707614701 * s;
            if (Math.min(v[0], Math.min(v[1], v[2])) > -.002 && Math.max(v[0], Math.max(v[1], v[2])) < 1.002) break;
        }
        for (int i = 0; i < 3; i++) {
            double x = Math.max(0, Math.min(1, v[i]));
            v[i] = 255 * (x <= .0031308 ? 12.92 * x : 1.055 * Math.pow(x, 1 / 2.4) - .055);
        }
        return rgb(v[0], v[1], v[2]);
    }

    /** Pushes a colour towards another one until it can be read on the background. */
    static int reach(int color, int to, int background, double wanted) {
        int out = color;
        for (double k = .05; contrast(out, background) < wanted && k <= 1.001; k += .05) out = mix(color, to, k);
        return out;
    }

    /** The lightest colour of the same hue that can be read on all backgrounds. Mixing in black would make it dull. */
    static int deepen(int color, double wanted, int... backgrounds) {
        double[] c = of(color);
        int out = color(c[0], c[1], c[2]);
        while (c[0] > .05 && !readable(out, wanted, backgrounds)) out = color(c[0] -= .005, c[1], c[2]);
        return out;
    }

    private static boolean readable(int color, double wanted, int[] backgrounds) {
        for (int background : backgrounds) {
            if (contrast(color, background) < wanted) return false;
        }
        return true;
    }

    static int turn(int color, double degrees) {
        double[] c = of(color);
        return color(c[0], c[1], (c[2] + degrees + 360) % 360);
    }
}

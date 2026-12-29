// SPDX-License-Identifier: GPL-3.0-or-later
package dev.n3on.lsfg;

import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.util.Log;
import android.view.Surface;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * Shows a decoder's pictures with LSFG ones in between: the decoder draws on {@link #input}, this draws on the screen.
 * LSFG itself is not part of the app. Its shaders are read from the Lossless.dll of a Lossless Scaling the user owns.
 */
public final class LsfgScreen {
    /** The same order as VideoScreen::State. */
    public enum State { STARTING, RUNNING, RESTING, NO_ROOM, OFF, FAILED, LOST, HDR }

    public static final class Stats {
        public State state = State.STARTING;
        public float inFps, outFps;
        /** GPU time for one real picture and those before it. */
        public float gpuMs;
        /** How much later than at once the real pictures are handed to the screen. */
        public float holdMs, leadMs;
        /** From a real picture's arrival until it is seen, 0 while the screen has not told. */
        public float screenMs;
        public int dropped, taken;
    }

    public static final class Options {
        public int width, height;
        public double refreshRate, fps;
        /** Pictures between two real ones: 1 doubles, up to 4. */
        public int between = 1;
        /** The decoder's pictures carry the time they are due, as a player's do. */
        public boolean due;
        public boolean lsfg4;
    }

    private static final String TAG = "Lsfg";
    private static boolean loaded, loadFailed;
    private static String[] look;

    /** Where the decoder draws. */
    public final Surface input;
    private long handle;
    private final float[] raw = new float[9];
    private int between, turn, space;
    private double refreshRate, fps;

    private LsfgScreen(long handle, Surface input, Options o) {
        this.handle = handle;
        this.input = input;
        between = o.between;
        refreshRate = o.refreshRate;
        fps = o.fps;
    }

    // --- can it run here ---

    private static synchronized boolean load() {
        if (!loaded && !loadFailed) {
            try {
                System.loadLibrary("lsfg_video");
                loaded = true;
            } catch (UnsatisfiedLinkError e) {
                loadFailed = true;
                Log.w(TAG, "No library for this processor: " + e);
            }
        }
        return loaded;
    }

    private static synchronized String[] look() {
        if (look == null) {
            look = Build.VERSION.SDK_INT < 29 ? new String[]{"", "Android 10"} : load() ? lookHere() : new String[]{"", "arm64"};
            Log.i(TAG, "GPU " + look[0] + (look[1].isEmpty() ? " can run it" : " lacks " + look[1]));
        }
        return look;
    }

    private static String[] lookHere() {
        String[] found = lookNative();
        // Adreno 5xx and 6xx have the features on paper; LSFG hangs or crawls on them.
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("Adreno[^0-9]*([0-9]{3})").matcher(found[0]);
        if (found[1].isEmpty() && m.find() && Integer.parseInt(m.group(1)) < 700) {
            found[1] = "Adreno 7xx";
        }
        return found;
    }

    /** The GPU's name. */
    public static String gpu() { return look()[0]; }

    /** Null when it can run here, else in a word or two what is missing. The first call takes a moment. */
    public static String missing() { return look()[1].isEmpty() ? null : look()[1]; }

    // --- the user's Lossless.dll ---

    private static File place(Context c) { return new File(new File(c.getNoBackupFilesDir(), "lsfg"), "Lossless.dll"); }

    /**
     * Where the user's DLL is, or would be. An APK someone packed for themselves can carry their own copy as
     * assets/lsfg/Lossless.dll, which is taken over once; the published ones never carry it.
     */
    public static synchronized File dll(Context c) {
        File file = place(c);
        if (file.length() == 0) {
            try (InputStream in = c.getAssets().open("lsfg/Lossless.dll")) {
                Log.i(TAG, "Took the DLL packed with this APK, status " + keep(in, file).status);
            } catch (java.io.FileNotFoundException none) {
                // The usual case.
            } catch (IOException e) {
                Log.w(TAG, "The DLL packed with this APK could not be taken: " + e);
            }
        }
        return file;
    }

    public static boolean hasDll(Context c) { return dll(c).length() > 0; }

    /** What a DLL holds: 0 good, 1 not there, 2 unreadable, 3 not a DLL, 4 no LSFG in it. */
    public static final class Dll {
        public int status = 1, shaders;
        public boolean lsfg4;
        public boolean good() { return status == 0; }
    }

    public static Dll inspect(File file) {
        Dll dll = new Dll();
        if (file.length() > 0 && load()) {
            int[] found = inspect(file.getPath());
            dll.status = found[0];
            dll.shaders = found[1];
            dll.lsfg4 = found[2] != 0;
        }
        return dll;
    }

    /** Copies the picked file in when LSFG is in it, and leaves the one there was otherwise. Not for the main thread. */
    public static Dll take(Context c, Uri from) throws IOException {
        try (InputStream in = c.getContentResolver().openInputStream(from)) {
            if (in == null) throw new IOException("nothing to read");
            return keep(in, place(c));
        }
    }

    private static Dll keep(InputStream in, File to) throws IOException {
        File part = new File(to.getPath() + ".part");
        //noinspection ResultOfMethodCallIgnored
        to.getParentFile().mkdirs();
        try (OutputStream out = new FileOutputStream(part)) {
            byte[] buffer = new byte[1 << 16];
            long all = 0;
            for (int n; (n = in.read(buffer)) > 0; ) {
                all += n;
                if (all > 100_000_000) throw new IOException("too big");
                out.write(buffer, 0, n);
            }
        }
        Dll dll = inspect(part);
        if (!dll.good() || !part.renameTo(to)) {
            //noinspection ResultOfMethodCallIgnored
            part.delete();
            if (dll.good()) throw new IOException("cannot keep it");
        }
        return dll;
    }

    // --- running ---

    /** Null when it did not start; the reason is in the log. {@code window} must not belong to a decoder or a player any more. */
    public static LsfgScreen open(Context c, Surface window, Options o) {
        if (missing() != null || !hasDll(c)) {
            return null;
        }
        File cache = new File(c.getCacheDir(), "lsfg");
        //noinspection ResultOfMethodCallIgnored
        cache.mkdirs();
        Surface[] input = new Surface[1];
        String[] why = new String[1];
        long handle = open(window, dll(c).getPath(), cache.getPath(), o.width, o.height, o.refreshRate, o.fps, o.between,
                o.due, o.lsfg4 ? 1 : 0, input, why);
        if (handle == 0) {
            Log.w(TAG, "Did not start: " + why[0]);
            return null;
        }
        return new LsfgScreen(handle, input[0], o);
    }

    /** Call this after the decoder has been given back. The window is free again afterwards. */
    public synchronized void close() {
        if (handle != 0) {
            close(handle);
            handle = 0;
            input.release();
        }
    }

    public synchronized void setBetween(int count) { between = count; send(); }

    public synchronized void setRefreshRate(double hz) { refreshRate = hz; send(); }

    public synchronized void setFps(double fps) { this.fps = fps; send(); }

    /** Quarter turns clockwise. */
    public synchronized void setTurn(int quarters) { turn = quarters; send(); }

    /** The colours as in MediaFormat's KEY_COLOR_STANDARD, _RANGE and _TRANSFER, 0 for those not known. */
    public synchronized void setColors(int standard, int range, int transfer) {
        // MediaFormat: 1 = BT.709, 2 = BT.601 PAL, 4 = BT.601 NTSC, 6 = BT.2020 as in DataSpace.
        space = standard << 16 | (transfer == 6 ? 7 : transfer == 7 ? 8 : 0) << 22 | (range == 1 ? 1 : range == 2 ? 2 : 0) << 27;
        send();
    }

    /** The next picture does not follow the last one. */
    public synchronized void jump() {
        if (handle != 0) jump(handle);
    }

    public synchronized Stats stats() {
        Stats s = new Stats();
        if (handle != 0) {
            readStats(handle, raw);
            s.state = State.values()[(int) raw[0]];
            s.inFps = raw[1];
            s.outFps = raw[2];
            s.gpuMs = raw[3];
            s.holdMs = raw[4];
            s.leadMs = raw[5];
            s.screenMs = raw[6];
            s.dropped = (int) raw[7];
            s.taken = (int) raw[8];
        }
        return s;
    }

    /** Why LSFG does not run, for the log. */
    public synchronized String why() { return handle == 0 ? "" : why(handle); }

    private void send() {
        if (handle != 0) set(handle, between, refreshRate, fps, turn, space);
    }

    private static native long open(Surface window, String dll, String cache, int width, int height, double refresh,
                                    double fps, int between, boolean due, int model, Surface[] input, String[] why);
    private static native void close(long handle);
    private static native void set(long handle, int between, double refresh, double fps, int turn, int space);
    private static native void jump(long handle);
    private static native void readStats(long handle, float[] out);
    private static native String why(long handle);
    private static native String[] lookNative();
    private static native int[] inspect(String path);
}

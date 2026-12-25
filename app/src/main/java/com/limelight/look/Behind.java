package com.limelight.look;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Rect;
import android.graphics.Shader;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.view.PixelCopy;
import android.view.SurfaceView;
import android.view.View;
import android.view.Window;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;

/** A small picture of what lies behind glass, once sharp and once blurred, and where it is on the screen. */
public final class Behind {
    /** The drawing behind the pages of the app. */
    static Behind page;
    /** What is under an open card: the stream, or the page. Null when unknown. */
    static Behind front;

    final Bitmap sharp, soft;
    final BitmapShader sharpShader, softShader;
    final float x, y, width, height;
    /** The stream can be anything, so glass has to work harder to keep text readable. */
    final boolean stream;

    private Behind(Bitmap sharp, Bitmap soft, float x, float y, float width, float height, boolean stream) {
        this.sharp = sharp;
        this.soft = soft;
        this.x = x;
        this.y = y;
        this.width = Math.max(1, width);
        this.height = Math.max(1, height);
        this.stream = stream;
        sharpShader = shader(sharp);
        softShader = shader(soft);
    }

    private static BitmapShader shader(Bitmap bitmap) {
        BitmapShader shader = new BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        if (Build.VERSION.SDK_INT >= 33) shader.setFilterMode(BitmapShader.FILTER_MODE_LINEAR);
        return shader;
    }

    static Behind of(Bitmap picture, float x, float y, float width, float height, boolean stream) {
        return new Behind(picture, blur(picture), x, y, width, height, stream);
    }

    private static Bitmap blur(Bitmap from) {
        return new Blur().of(from, false);
    }

    /** Half the size, two passes of a box blur both ways. Keeps its memory, for pictures that follow each other. */
    private static final class Blur {
        private int[] a = {}, b = {}, last = {};

        /** @return null if only changes are wanted and there is none to speak of */
        Bitmap of(Bitmap from, boolean onlyChanges) {
            Bitmap half = Bitmap.createScaledBitmap(from, Math.max(1, from.getWidth() / 2), Math.max(1, from.getHeight() / 2), true);
            int w = half.getWidth(), h = half.getHeight(), radius = Math.max(2, Math.max(w, h) / 60);
            if (a.length != w * h) {
                a = new int[w * h];
                b = new int[w * h];
            }
            half.getPixels(a, 0, w, 0, 0, w, h);
            if (half != from) half.recycle();
            if (onlyChanges) {
                if (last.length == a.length && !differs(a, last)) return null;
                if (last.length != a.length) last = new int[a.length];
                System.arraycopy(a, 0, last, 0, a.length);
            }
            for (int i = 0; i < 2; i++) {
                box(a, b, w, h, radius);
                box(b, a, h, w, radius);
            }
            Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            out.setPixels(a, 0, w, 0, 0, w, h);
            return out;
        }
    }

    /** Whether more than one of 500 pixels has changed enough to be seen through a blur. */
    static boolean differs(int[] a, int[] b) {
        int count = 0, most = a.length / 500;
        for (int i = 0; i < a.length; i++) {
            int p = a[i], q = b[i];
            if (p == q) continue;
            if (Math.abs((p >> 16 & 255) - (q >> 16 & 255)) + Math.abs((p >> 8 & 255) - (q >> 8 & 255)) + Math.abs((p & 255) - (q & 255)) > 12 && ++count > most) return true;
        }
        return false;
    }

    /** Blurs along the rows and turns the picture over, so a second call does the columns. */
    static void box(int[] from, int[] to, int w, int h, int radius) {
        int count = 2 * radius + 1;
        for (int y = 0; y < h; y++) {
            int row = y * w, r = 0, g = 0, b = 0;
            for (int i = -radius; i <= radius; i++) {
                int c = from[row + Math.max(0, Math.min(w - 1, i))];
                r += c >> 16 & 255;
                g += c >> 8 & 255;
                b += c & 255;
            }
            for (int x = 0; x < w; x++) {
                to[x * h + y] = 0xFF000000 | r / count << 16 | g / count << 8 | b / count;
                int in = from[row + Math.min(w - 1, x + radius + 1)], out = from[row + Math.max(0, x - radius)];
                r += (in >> 16 & 255) - (out >> 16 & 255);
                g += (in >> 8 & 255) - (out >> 8 & 255);
                b += (in & 255) - (out & 255);
            }
        }
    }

    // ---- Views made of glass ----

    private static final List<WeakReference<View>> glass = new ArrayList<>();

    static void watch(View view) {
        for (int i = glass.size() - 1; i >= 0; i--) {
            View other = glass.get(i).get();
            if (other == null) glass.remove(i);
            else if (other == view) return;
        }
        glass.add(new WeakReference<>(view));
    }

    static void redraw() {
        for (int i = glass.size() - 1; i >= 0; i--) {
            View view = glass.get(i).get();
            if (view == null) glass.remove(i);
            else if (view.isAttachedToWindow() && view.isShown()) view.invalidate();
        }
    }

    // ---- Copies of the screen, only while a card is open ----

    private static HandlerThread thread;
    private static Handler worker;
    private static final Handler main = new Handler(Looper.getMainLooper());
    /** Goes up whenever a copy still on its way is no longer wanted. */
    private static volatile int turn;

    private static void prepare() {
        if (worker != null) return;
        thread = new HandlerThread("glass", android.os.Process.THREAD_PRIORITY_DISPLAY);
        thread.start();
        worker = new Handler(thread.getLooper());
    }

    /** Cards that are open right now, and the screen the pictures are of. */
    private static int cards;
    private static WeakReference<Activity> source = new WeakReference<>(null);

    /** Looks at what is under this card for as long as it is on the screen. */
    public static void under(View card, Activity screen) {
        if (screen == null) return;
        card.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View view) {
                if (cards++ > 0 && source.get() == screen && front != null) return;
                source = new WeakReference<>(screen);
                SurfaceView stream = screen instanceof Look.OnStream ? ((Look.OnStream) screen).streamPicture() : null;
                if (stream != null) follow(stream, Look.streamGlassPause());
                else capture(screen.getWindow());
            }

            @Override
            public void onViewDetachedFromWindow(View view) {
                if (--cards == 0) clear();
            }
        });
    }

    /** The one shown before, which a view may still be drawing. */
    private static Behind before;

    /** Forgets what was behind the last card. */
    private static void clear() {
        turn++;
        front = before = null;
    }

    /** One picture of the page a card opens on. */
    private static void capture(Window window) {
        clear();
        View decor = window.getDecorView();
        if (!Look.wantsCopies() || Build.VERSION.SDK_INT < 33 || decor.getWidth() < 16 || decor.getHeight() < 16) return;
        prepare();
        int now = turn;
        int[] at = new int[2];
        decor.getLocationOnScreen(at);
        Bitmap copy = Bitmap.createBitmap(Math.max(16, decor.getWidth() / 6), Math.max(16, decor.getHeight() / 6), Bitmap.Config.ARGB_8888);
        float width = decor.getWidth(), height = decor.getHeight();
        try {
            PixelCopy.request(window, copy, result -> {
                if (result == PixelCopy.SUCCESS && now == turn) show(of(copy, at[0], at[1], width, height, false), now);
            }, worker);
        } catch (IllegalArgumentException ignored) {
            // The window has just lost its surface
        }
    }

    private static void show(Behind behind, int wanted) {
        main.post(() -> {
            if (wanted != turn) return;
            // Many pictures a second, so their memory is given back at once
            if (before != null && before.stream) before.soft.recycle();
            before = front;
            front = behind;
            redraw();
        });
    }

    /**
     * Follows the stream until {@link #clear}.
     *
     * @param pauseMs between two copies, 0 to take only one
     */
    private static void follow(SurfaceView stream, int pauseMs) {
        clear();
        if (!Look.wantsCopies() || Build.VERSION.SDK_INT < 33 || stream == null) return;
        prepare();
        int now = turn;
        worker.post(new Runnable() {
            private final Blur blur = new Blur();
            private Bitmap copy;
            private Behind last;
            private int failed, still;

            @Override
            public void run() {
                int w = stream.getWidth(), h = stream.getHeight();
                if (now != turn) return;
                if (w < 16 || h < 16 || !stream.getHolder().getSurface().isValid()) {
                    retry();
                    return;
                }
                // Large enough for glass, small enough to be free. Zoomed streams can be huge.
                float scale = Math.min(1 / 6f, 500f / Math.max(w, h));
                int copyW = Math.max(16, Math.round(w * scale)), copyH = Math.max(16, Math.round(h * scale));
                if (copy == null || copy.getWidth() != copyW || copy.getHeight() != copyH) {
                    copy = Bitmap.createBitmap(copyW, copyH, Bitmap.Config.ARGB_8888);
                }
                try {
                    PixelCopy.request(stream, (Rect) null, copy, result -> {
                        if (now != turn) return;
                        if (result != PixelCopy.SUCCESS) {
                            retry();
                            return;
                        }
                        failed = 0;
                        int[] at = new int[2];
                        stream.getLocationOnScreen(at);
                        float width = w * stream.getScaleX(), height = h * stream.getScaleY();
                        boolean moved = last == null || last.x != at[0] || last.y != at[1] || last.width != width || last.height != height;
                        Bitmap soft = blur.of(copy, !moved);
                        // A desktop often stands still. Then there is nothing to draw, and a look now and then is enough.
                        still = soft == null ? still + 1 : 0;
                        if (soft != null) {
                            last = new Behind(soft, soft, at[0], at[1], width, height, true);
                            show(last, now);
                        }
                        if (pauseMs > 0) worker.postDelayed(this, Math.min(330, pauseMs * (1 + still / 3)));
                    }, worker);
                } catch (IllegalArgumentException e) {
                    retry();
                }
            }

            private void retry() {
                if (now == turn && failed++ < 20) worker.postDelayed(this, Math.min(1500, 100L * failed));
            }
        });
    }
}

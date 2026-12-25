package com.limelight.look;

import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Build;
import android.os.SystemClock;
import android.view.Choreographer;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;

import java.lang.ref.WeakReference;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/**
 * Lies behind a page. The still part is drawn once in the background and shared by all pages. The drifting part rests
 * when nobody has touched the page for a while, in another window, and whenever the page is out of sight.
 */
@SuppressLint("ViewConstructor")
final class Backdrop extends View implements Choreographer.FrameCallback {
    private static final long REST_AFTER_MS = 8000;
    /** Largest still picture, about the size of a phone screen. */
    private static final float MOST_PIXELS = 3.4e6f;

    private static final class Still {
        String key;
        Bitmap picture;
        Scene scene;
        Behind behind;

        /** At once, a picture this large should not wait for the garbage collector. */
        void free() {
            if (picture != null) picture.recycle();
            picture = null;
            scene.free();
        }
    }

    private static final Executor worker = Executors.newSingleThreadExecutor();
    /** The last one, also for the next page that opens. */
    private static Still shared;
    /** Runs on while pages change, so nothing jumps. */
    private static double seconds;

    private static final List<WeakReference<Backdrop>> all = new ArrayList<>();

    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final RectF box = new RectF();
    private Still still;
    /** Stands in while the large picture is made again. */
    private Bitmap small;
    private String wanted;
    private Palette palette;
    private long lastFrame, lastTouch;
    private float speed;
    private boolean running, skipped, watching;

    Backdrop(Context context) {
        super(context);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        all.add(new WeakReference<>(this));
    }

    /** The pages below a stream need no large pictures. They are made again when a page is seen again. */
    static void release() {
        Set<Still> unused = new HashSet<>(), used = new HashSet<>();
        if (shared != null) unused.add(shared);
        for (int i = all.size() - 1; i >= 0; i--) {
            Backdrop view = all.get(i).get();
            if (view == null) {
                all.remove(i);
            } else if (view.still != null && view.getWindowVisibility() == VISIBLE) {
                used.add(view.still);
            } else if (view.still != null) {
                unused.add(view.still);
                view.small = view.still.behind.sharp;
                view.still = null;
                view.wanted = null;
            }
        }
        unused.removeAll(used);
        if (unused.contains(shared)) shared = null;
        for (Still still : unused) still.free();
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility == VISIBLE && still == null) prepare();
    }

    void refresh() {
        palette = Look.now;
        prepare();
        lastTouch = SystemClock.uptimeMillis();
        wake();
        invalidate();
    }

    private void prepare() {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0 || palette == null) return;
        Palette p = palette;
        boolean drawing = Look.deco;
        String key = p.id + '|' + p.fill + '|' + w + 'x' + h + '|' + drawing;
        wanted = key;
        if (shared != null && key.equals(shared.key)) {
            use(shared);
            return;
        }
        float dp = getResources().getDisplayMetrics().density, scale = Math.min(1, (float) Math.sqrt(MOST_PIXELS / w / h));
        worker.execute(() -> {
            Still made = new Still();
            made.key = key;
            made.scene = new Scene(p, dp);
            made.picture = Bitmap.createBitmap(Math.round(w * scale), Math.round(h * scale), Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(made.picture);
            canvas.scale(made.picture.getWidth() / (float) w, made.picture.getHeight() / (float) h);
            made.scene.build(canvas, w, h, drawing);
            Bitmap small = Bitmap.createScaledBitmap(made.picture, Math.max(16, w / 5), Math.max(16, h / 5), true);
            post(() -> {
                int[] at = new int[2];
                getLocationOnScreen(at);
                made.behind = Behind.of(small, at[0], at[1], w, h, false);
                shared = made;
                if (key.equals(wanted)) use(made);
            });
        });
    }

    private void use(Still made) {
        still = made;
        small = null;
        Behind.page = made.behind;
        Behind.redraw();
        invalidate();
        wake();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        super.onSizeChanged(w, h, oldW, oldH);
        // Not while the keyboard slides in: the page only gets shorter for a while
        if (w == oldW && h < oldH && still != null) return;
        prepare();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (palette == null) return;
        if (still == null || still.picture == null) {
            canvas.drawColor(palette.ground);
            if (small == null) return;
            box.set(0, 0, getWidth(), getHeight());
            canvas.drawBitmap(small, null, box, paint);
            return;
        }
        // The picture keeps its size when the keyboard makes the page shorter
        float scale = getWidth() / (float) still.picture.getWidth();
        box.set(0, 0, getWidth(), still.picture.getHeight() * scale);
        canvas.drawBitmap(still.picture, null, box, paint);
        if (Look.deco && Look.move) still.scene.draw(canvas, getWidth(), Math.round(box.height()), seconds);
    }

    // ---- Motion ----

    private boolean mayMove() {
        return still != null && still.scene.moves() && Look.deco && Look.move && isAttachedToWindow() && hasWindowFocus() &&
                getWindowVisibility() == VISIBLE && (Build.VERSION.SDK_INT < 26 || ValueAnimator.areAnimatorsEnabled());
    }

    private void wake() {
        if (running || !mayMove()) return;
        running = true;
        lastFrame = 0;
        Choreographer.getInstance().postFrameCallback(this);
    }

    @Override
    public void doFrame(long now) {
        boolean go = mayMove() && SystemClock.uptimeMillis() - lastTouch < REST_AFTER_MS;
        if (lastFrame != 0 && now - lastFrame < (Look.smooth ? 15_000_000L : 39_000_000L)) {
            next();
            return;
        }
        double passed = lastFrame == 0 ? 0 : Math.min(.08, (now - lastFrame) / 1e9);
        lastFrame = now;
        speed += ((go ? 1 : 0) - speed) * (1 - (float) Math.exp(-passed / .42));
        if (!go && (speed < .02f || !mayMove())) {
            running = false;
            speed = 0;
            return;
        }
        seconds += passed * speed;
        invalidate();
        next();
    }

    /** Everything drifts slowly, so 24 pictures a second do, or 60 if the user wants. A fast screen is not woken in between. */
    private void next() {
        Choreographer.getInstance().postFrameCallbackDelayed(this, Look.smooth ? 12 : 36);
    }

    @Override
    public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused) {
            lastTouch = SystemClock.uptimeMillis();
            if (still != null && still.behind != null) Behind.page = still.behind;
            wake();
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (watching) return;
        watching = true;
        // The page above gets all touches, so they are noticed on their way through the window
        for (Context c = getContext(); c instanceof ContextWrapper; c = ((ContextWrapper) c).getBaseContext()) {
            if (!(c instanceof Activity)) continue;
            Window window = ((Activity) c).getWindow();
            Window.Callback next = window.getCallback();
            window.setCallback((Window.Callback) Proxy.newProxyInstance(Window.Callback.class.getClassLoader(), new Class<?>[]{Window.Callback.class}, (proxy, method, args) -> {
                if (args != null && args.length == 1 && args[0] instanceof MotionEvent) {
                    lastTouch = SystemClock.uptimeMillis();
                    wake();
                }
                try {
                    return method.invoke(next, args);
                } catch (InvocationTargetException e) {
                    throw e.getCause() == null ? e : e.getCause();
                }
            }));
            return;
        }
    }
}

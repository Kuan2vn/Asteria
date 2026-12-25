package com.limelight.overlay;

import static com.limelight.overlay.InputCodes.*;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.View;

/** Touchpad with a row for the two mouse buttons at the bottom. */
@SuppressLint("ViewConstructor")
final class TouchpadView extends View implements TouchpadGestures.Output, TouchpadGestures.Timer {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final TouchpadGestures gestures = new TouchpadGestures(this, this);
    private final InputDispatcher dispatcher;
    private final InputSink sink;
    private final OverlayStore store;
    private final Mm mm;
    private OverlayTheme theme;
    private int opacity;
    private boolean leftDown, rightDown, zooming, switching;

    TouchpadView(Context context, InputDispatcher dispatcher, InputSink sink, OverlayStore store, Mm mm) {
        super(context);
        this.dispatcher = dispatcher;
        this.sink = sink;
        this.store = store;
        this.mm = mm;
        applySettings();
    }

    void applySettings() {
        gestures.pointerSpeed = store.pointerSpeed / 100f;
        gestures.scrollSpeed = store.scrollSpeed / 100f;
        gestures.naturalScroll = store.naturalScroll;
    }

    void setLook(OverlayTheme theme, int opacity) {
        this.theme = theme;
        this.opacity = opacity;
        invalidate();
    }

    private float buttonHeight() {
        return Math.min(getHeight() * 0.24f, Math.max(5.5f, Math.min(9, getHeight() / mm.y * 0.17f)) * mm.y);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (theme == null) return;
        float buttons = buttonHeight(), gap = 0.5f * mm.x, corner = 1.6f * mm.x;
        rect.set(gap, gap, getWidth() - gap, getHeight() - buttons - gap / 2);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(theme.fillColor(opacity, false));
        canvas.drawRoundRect(rect, corner, corner, paint);
        drawButton(canvas, gap, getWidth() / 2f - gap / 2, buttons, corner, leftDown);
        drawButton(canvas, getWidth() / 2f + gap / 2, getWidth() - gap, buttons, corner, rightDown);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1, 0.12f * mm.x));
        paint.setColor(theme.strokeColor(Math.round(opacity * 0.5f)));
        canvas.drawRoundRect(rect, corner, corner, paint);
    }

    private void drawButton(Canvas canvas, float left, float right, float height, float corner, boolean down) {
        float gap = 0.5f * mm.y;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(theme.fillColor(opacity, down));
        canvas.drawRoundRect(left, getHeight() - height + gap / 2, right, getHeight() - gap, corner, corner, paint);
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int index = event.getActionIndex();
        long time = event.getEventTime();
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                getParent().requestDisallowInterceptTouchEvent(true);
                if (android.os.Build.VERSION.SDK_INT >= 30) requestUnbufferedDispatch(event);
            case MotionEvent.ACTION_POINTER_DOWN:
                float x = event.getX(index), y = event.getY(index);
                int button = y < getHeight() - buttonHeight() ? 0 :
                        x < getWidth() / 2f ? TouchpadGestures.LEFT : TouchpadGestures.RIGHT;
                gestures.down(event.getPointerId(index), x / mm.x, y / mm.y, button, time);
                break;
            case MotionEvent.ACTION_MOVE:
                for (int i = 0; i < event.getPointerCount(); i++) {
                    gestures.set(event.getPointerId(i), event.getX(i) / mm.x, event.getY(i) / mm.y);
                }
                gestures.moved(time);
                break;
            case MotionEvent.ACTION_POINTER_UP:
            case MotionEvent.ACTION_UP:
                gestures.up(event.getPointerId(index), time);
                break;
            case MotionEvent.ACTION_CANCEL:
                gestures.cancel();
                break;
        }
        return true;
    }

    void release() {
        gestures.cancel();
    }

    @Override
    protected void onDetachedFromWindow() {
        gestures.cancel();
        super.onDetachedFromWindow();
    }

    @Override
    public void move(int dx, int dy) {
        sink.mouseMove(dx, dy);
    }

    @Override
    public void button(int button, boolean down) {
        if (button == TouchpadGestures.LEFT) leftDown = down;
        else rightDown = down;
        invalidate();
        if (down) dispatcher.press(MOUSE_LEFT + button - 1);
        else dispatcher.release(MOUSE_LEFT + button - 1);
    }

    @Override
    public void scroll(int vertical, int horizontal) {
        sink.scroll(vertical, horizontal);
    }

    @Override
    public void zoom(int amount) {
        if (!zooming) {
            zooming = true;
            dispatcher.press(VK_CTRL);
        }
        sink.scroll(amount, 0);
    }

    @Override
    public void zoomEnd() {
        if (zooming) {
            zooming = false;
            dispatcher.release(VK_CTRL);
        }
    }

    @Override
    public void tap(int fingers) {
        if (fingers > 3) {
            dispatcher.tap(VK_LWIN, (int) 'N');
        } else if (store.middleClickOnThreeFingers) {
            dispatcher.tap(MOUSE_MIDDLE);
        } else {
            dispatcher.tap(VK_LWIN, (int) 'S');
        }
    }

    @Override
    public void swipe(int fingers, int right, int down) {
        if (down != 0) {
            dispatcher.tap(VK_LWIN, down < 0 ? VK_TAB : (int) 'D');
        } else if (fingers == 3) {
            if (!switching) {
                switching = true;
                dispatcher.press(VK_ALT);
            }
            if (right > 0) dispatcher.tap(VK_TAB);
            else dispatcher.tap(VK_SHIFT, VK_TAB);
        } else {
            // The desktops follow the fingers
            dispatcher.tap(VK_CTRL, VK_LWIN, right > 0 ? 0x25 : 0x27);
        }
    }

    @Override
    public void swipeEnd() {
        if (switching) {
            switching = false;
            // After the last Tab came up
            handler.postDelayed(() -> dispatcher.release(VK_ALT), InputDispatcher.TAP_MS + 20);
        }
    }

    @Override
    public void start(Runnable runnable, long delay) {
        handler.postDelayed(runnable, delay);
    }

    @Override
    public void stop(Runnable runnable) {
        handler.removeCallbacks(runnable);
    }
}

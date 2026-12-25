package com.limelight.overlay;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

import java.util.Collections;

/** What is left of a tucked window: half a tile at the edge of the screen. A tap brings the window back. */
@SuppressLint("ViewConstructor")
final class EdgeTab extends View {
    private static final float SHOWN = 0.56f;

    final int size;
    boolean right;
    private final int icon;
    private final Runnable open;
    private final Mm mm;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private float downX, downY, startY;
    private boolean moved;

    EdgeTab(Context context, Mm mm, int icon, String title, boolean tablet, Runnable open) {
        super(context);
        this.mm = mm;
        this.icon = icon;
        this.open = open;
        size = mm.w(tablet ? 14 : 12.5f);
        setContentDescription(title);
    }

    void place(float centerY) {
        View area = (View) getParent();
        setX(right ? area.getWidth() - size * SHOWN : -size * (1 - SHOWN));
        setY(Math.max(0, Math.min(area.getHeight() - size, centerY - size / 2f)));
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            // The system would take a touch at the edge for its back gesture
            setSystemGestureExclusionRects(Collections.singletonList(new Rect(0, 0, r - l, b - t)));
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        rect.set(0, 0, size, size);
        paint.setColor(0xE61A1D23);
        canvas.drawRoundRect(rect, size * 0.24f, size * 0.24f, paint);
        // The icon sits in the visible half
        float middle = right ? size * SHOWN / 2 : size * (1 - SHOWN / 2), r = size * SHOWN * 0.38f;
        paint.setColor(0xFFE9ECF2);
        canvas.drawCircle(middle, size / 2f, r, paint);
        rect.set(middle - r, size / 2f - r, middle + r, size / 2f + r);
        OverlayTheme.drawIcon(canvas, getContext(), icon, rect, 0.68f, 0xFF1A1D23);
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        View area = (View) getParent();
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = event.getRawX();
                downY = event.getRawY();
                startY = getY();
                moved = false;
                break;
            case MotionEvent.ACTION_MOVE:
                float dx = event.getRawX() - downX, dy = event.getRawY() - downY;
                if (!moved && Math.hypot(dx, dy) < 2 * mm.x) break;
                moved = true;
                int[] origin = new int[2];
                area.getLocationOnScreen(origin);
                right = event.getRawX() - origin[0] > area.getWidth() / 2f;
                place(startY + dy + size / 2f);
                invalidate();
                break;
            case MotionEvent.ACTION_UP:
                if (!moved) {
                    performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                    open.run();
                }
                break;
        }
        return true;
    }
}

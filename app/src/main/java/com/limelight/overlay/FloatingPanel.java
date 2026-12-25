package com.limelight.overlay;

import android.annotation.SuppressLint;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;

import com.limelight.R;

/** Window with a title bar: menu, a grip to move it, a button to tuck it into the edge and one to close it. */
@SuppressLint("ViewConstructor")
final class FloatingPanel extends ViewGroup {
    interface Owner {
        void onMenu(FloatingPanel panel);

        void onTuck(FloatingPanel panel);

        void onClose(FloatingPanel panel);

        /** Any new place or size, also while a finger is still pulling. */
        void onMoved();

        /** Moved or resized by hand. */
        void onArranged(FloatingPanel panel);
    }

    final String key;
    final View content;
    final int icon;
    OverlayStore.WindowState state = new OverlayStore.WindowState();

    private final Owner owner;
    private final Mm mm;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF card = new RectF();
    private final Grip grip;
    private final ImageView menu, tuck, close;
    private final int bar, frame, margin;
    private OverlayTheme theme = OverlayTheme.ALL[0];
    private int opacity = 60;
    /** Size of the content at 100%. */
    private float baseWidth, baseHeight;

    private boolean resizing, resizeLeft;
    private float downX, downY, startWidth, startHeight;

    FloatingPanel(Ui ui, Mm mm, String key, String title, int icon, View content, boolean tablet, Owner owner) {
        super(ui.context);
        this.mm = mm;
        this.key = key;
        this.icon = icon;
        this.content = content;
        this.owner = owner;
        setWillNotDraw(false);
        bar = mm.h(tablet ? 7.5f : 6);
        frame = mm.w(0.9f);
        // Room around the card where the corners can still be grabbed; other touches there go to the stream
        margin = mm.w(2.6f);
        menu = button(ui, R.drawable.ic_ov_more, title, () -> owner.onMenu(this));
        grip = new Grip(title);
        tuck = button(ui, R.drawable.ic_ov_tuck, ui.string(R.string.ov_tuck), () -> owner.onTuck(this));
        close = button(ui, R.drawable.ic_ov_close, ui.string(R.string.ov_close), () -> owner.onClose(this));
        addView(menu);
        addView(grip);
        addView(tuck);
        addView(close);
        addView(content);
    }

    private ImageView button(Ui ui, int icon, String description, Runnable action) {
        ImageView view = ui.iconButton(icon, description, 0xFFFFFFFF, action);
        int pad = Math.round(bar * 0.2f);
        view.setPadding(pad, pad, pad, pad);
        return view;
    }

    void setLook(OverlayTheme theme, int opacity) {
        this.theme = theme;
        this.opacity = opacity;
        int color = theme.textColor(Math.max(opacity, 40), false);
        for (ImageView view : new ImageView[]{menu, tuck, close}) {
            view.getDrawable().mutate().setTint(color | 0xFF000000);
            view.getDrawable().setAlpha(color >>> 24);
        }
        invalidate();
        grip.invalidate();
    }

    void setBase(float width, float height) {
        baseWidth = width;
        baseHeight = height;
    }

    private View area() {
        return (View) getParent();
    }

    /** Puts the window where its state says, as far as the screen has room. */
    void arrange() {
        View area = area();
        if (area == null || area.getWidth() == 0) return;
        int width = Math.round(Math.min(baseWidth * state.width, area.getWidth() - 2 * frame)) + 2 * (frame + margin);
        int height = Math.round(Math.min(baseHeight * state.height, area.getHeight() - bar - frame)) + bar + frame + 2 * margin;
        LayoutParams params = getLayoutParams();
        if (params.width != width || params.height != height) {
            params.width = width;
            params.height = height;
            setLayoutParams(params);
        }
        moveTo(state.x * area.getWidth() - width / 2f, state.y * area.getHeight() - height / 2f, width, height);
    }

    private void moveTo(float x, float y, int width, int height) {
        View area = area();
        setX(Math.max(-margin, Math.min(area.getWidth() - width + margin, x)));
        setY(Math.max(-margin, Math.min(area.getHeight() - height + margin, y)));
        owner.onMoved();
    }

    /** The visible card, in pixels of the area. Known before the first layout. */
    RectF bounds() {
        LayoutParams params = getLayoutParams();
        return new RectF(getX() + margin, getY() + margin, getX() + params.width - margin, getY() + params.height - margin);
    }

    private void remember() {
        View area = area();
        state.x = (getX() + getLayoutParams().width / 2f) / area.getWidth();
        state.y = (getY() + getLayoutParams().height / 2f) / area.getHeight();
        owner.onArranged(this);
    }

    /** Changes the size around the center. */
    void resize(float width, float height) {
        state.width = clampScale(width);
        state.height = clampScale(height);
        arrange();
    }

    private static float clampScale(float scale) {
        return Math.max(0.5f, Math.min(2.5f, scale));
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int width = MeasureSpec.getSize(widthSpec), height = MeasureSpec.getSize(heightSpec);
        setMeasuredDimension(width, height);
        int inner = Math.max(0, width - 2 * (frame + margin));
        content.measure(exactly(inner), exactly(Math.max(0, height - bar - frame - 2 * margin)));
        int button = Math.min(Math.round(bar * 1.35f), inner / 5);
        for (View view : new View[]{menu, tuck, close}) {
            view.measure(exactly(button), exactly(bar));
        }
        grip.measure(exactly(inner - 3 * button), exactly(bar));
    }

    private static int exactly(int size) {
        return MeasureSpec.makeMeasureSpec(size, MeasureSpec.EXACTLY);
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int x = margin + frame;
        for (View view : new View[]{menu, grip, tuck, close}) {
            view.layout(x, margin, x + view.getMeasuredWidth(), margin + bar);
            x += view.getMeasuredWidth();
        }
        content.layout(margin + frame, margin + bar, margin + frame + content.getMeasuredWidth(),
                margin + bar + content.getMeasuredHeight());
    }

    @Override
    protected void onDraw(Canvas canvas) {
        card.set(margin, margin, getWidth() - margin, getHeight() - margin);
        float corner = 2.4f * mm.x;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(theme.panelColor(opacity));
        canvas.drawRoundRect(card, corner, corner, paint);
        // Arcs around the lower corners: pull them to resize
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(0.45f * mm.x);
        paint.setColor(OverlayTheme.fade(0xFFFFFFFF, Math.max(opacity, 35), resizing ? 1.7f : 0.9f));
        float out = 0.75f * mm.x;
        card.inset(-out, -out);
        float size = 2 * (corner + out);
        canvas.drawArc(card.right - size, card.bottom - size, card.right, card.bottom, 8, 74, false, paint);
        canvas.drawArc(card.left, card.bottom - size, card.left + size, card.bottom, 98, 74, false, paint);
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                float x = event.getX(), y = event.getY(), reach = 9 * mm.x;
                boolean low = y > getHeight() - margin - frame - mm.y;
                resizeLeft = x < reach;
                resizing = low && (resizeLeft || x > getWidth() - reach);
                if (!resizing) {
                    // The card swallows stray touches, the empty room around it does not
                    return x > margin && x < getWidth() - margin && y > margin && y < getHeight() - margin;
                }
                downX = event.getRawX();
                downY = event.getRawY();
                startWidth = getWidth() - 2 * (frame + margin);
                startHeight = getHeight() - bar - frame - 2 * margin;
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (resizing) {
                    float right = getX() + getWidth(), top = getY();
                    float left = getX(), dx = event.getRawX() - downX;
                    state.width = clampScale((startWidth + (resizeLeft ? -dx : dx)) / baseWidth);
                    state.height = clampScale((startHeight + event.getRawY() - downY) / baseHeight);
                    // The opposite corner stays where it is
                    int width = Math.round(Math.min(baseWidth * state.width, area().getWidth() - 2 * frame)) + 2 * (frame + margin);
                    int height = Math.round(Math.min(baseHeight * state.height, area().getHeight() - bar - frame)) + bar + frame + 2 * margin;
                    getLayoutParams().width = width;
                    getLayoutParams().height = height;
                    requestLayout();
                    moveTo(resizeLeft ? right - width : left, top, width, height);
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (resizing) {
                    resizing = false;
                    remember();
                    invalidate();
                }
                return true;
        }
        return true;
    }

    private final class Grip extends View {
        private final RectF pill = new RectF();
        private float offsetX, offsetY;
        private boolean held;

        Grip(String title) {
            super(FloatingPanel.this.getContext());
            setContentDescription(title);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = Math.min(getWidth() * 0.6f, 14 * mm.x), h = Math.max(2, 0.9f * mm.y);
            pill.set((getWidth() - w) / 2, (getHeight() - h) / 2, (getWidth() + w) / 2, (getHeight() + h) / 2);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(held ? Ui.FILL : theme.textColor(Math.max(opacity, 40), false));
            canvas.drawRoundRect(pill, h / 2, h / 2, paint);
        }

        @SuppressLint("ClickableViewAccessibility")
        @Override
        public boolean onTouchEvent(MotionEvent event) {
            FloatingPanel panel = FloatingPanel.this;
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    held = true;
                    offsetX = panel.getX() - event.getRawX();
                    offsetY = panel.getY() - event.getRawY();
                    invalidate();
                    break;
                case MotionEvent.ACTION_MOVE:
                    panel.moveTo(event.getRawX() + offsetX, event.getRawY() + offsetY, panel.getWidth(), panel.getHeight());
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    held = false;
                    invalidate();
                    remember();
                    int[] origin = new int[2];
                    area().getLocationOnScreen(origin);
                    float x = event.getRawX() - origin[0];
                    // Pushed against the side of the screen
                    if (event.getActionMasked() == MotionEvent.ACTION_UP && (x < 3 * mm.x || x > area().getWidth() - 3 * mm.x)) {
                        owner.onTuck(panel);
                    }
                    break;
            }
            return true;
        }
    }
}

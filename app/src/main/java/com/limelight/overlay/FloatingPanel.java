package com.limelight.overlay;

import android.annotation.SuppressLint;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;

import com.limelight.R;

/**
 * Window with a title bar: menu, a grip to move it, a corner to resize it, a button to tuck it into the edge and one to
 * close it. A keyboard that is split has its left half in here, and the right one at the other edge, so making it smaller
 * leaves more of the picture in the middle. Its pad for commands can be pulled anywhere, or into an edge.
 */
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

        /** From now on width and height grow together, or each for itself again. */
        void onLocked(FloatingPanel panel);

        /** The pad for commands was put away. */
        default void onTools(FloatingPanel panel) {
        }
    }

    /** Limits of the size, compared to the one it comes in. */
    private static final float LEAST = 0.5f, MOST = 2.5f;

    final String key;
    final View content;
    final int icon;
    OverlayStore.WindowState state = new OverlayStore.WindowState();

    private final Owner owner;
    private final Mm mm;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF card = new RectF();
    private final Grip grip;
    private final ImageView menu, size, tuck, close;
    private final Ui ui;
    private final int bar, frame, margin;
    /** Height at the lower edge of the screen that has to stay free. */
    int strip;
    /** Room between the halves and the sides of the screen, where thumbs hardly reach. */
    int side;
    /** Only the keys, without a window behind them. */
    boolean bare;
    private OverlayTheme theme = OverlayTheme.ALL[0];
    private int opacity = 60;
    /** Size of the content at 100%. */
    private float baseWidth, baseHeight;

    private boolean resizing, pulled, pullsLeft, pullsTop;
    private float downX, downY, startWidth, startHeight;

    FloatingPanel(Ui ui, Mm mm, String key, String title, int icon, View content, boolean tablet, Owner owner) {
        super(ui.context);
        this.ui = ui;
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
        size = button(ui, R.drawable.ic_ov_size, ui.string(R.string.ov_pull_size), this::flipLock);
        size.setOnTouchListener((v, event) -> {
            // At the top, because the lower corners are off the screen when the window lies at its edge
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) grab(event, false, true);
            else pull(event, v::performClick);
            return true;
        });
        tuck = button(ui, R.drawable.ic_ov_tuck, ui.string(R.string.ov_tuck), () -> owner.onTuck(this));
        close = button(ui, R.drawable.ic_ov_close, ui.string(R.string.ov_close), () -> owner.onClose(this));
        if (content instanceof KeyboardView) {
            ((KeyboardView) content).tools.grip = mm.h(4.5f);
            ((KeyboardView) content).tools.pull = this::pullTools;
        }
        addView(menu);
        addView(grip);
        addView(size);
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
        tint();
        invalidate();
        grip.invalidate();
    }

    private void tint() {
        int color = barColor();
        for (ImageView view : new ImageView[]{menu, size, tuck, close}) {
            boolean lit = view == size && state.locked;
            view.getDrawable().mutate().setTint(lit ? Ui.ACCENT : color | 0xFF000000);
            view.getDrawable().setAlpha(lit ? 255 : color >>> 24);
        }
    }

    /** Without a window the bar lies on the picture itself, so it is light on dark in every look. */
    private int barColor() {
        return bare ? 0xE6FFFFFF : theme.textColor(Math.max(opacity, 40), false);
    }

    /** After its state was changed or replaced. */
    void showLock() {
        size.setImageDrawable(ui.icon(state.locked ? R.drawable.ic_ov_lock : R.drawable.ic_ov_size, 0xFFFFFFFF));
        tint();
        invalidate();
    }

    private void flipLock() {
        state.locked = !state.locked;
        showLock();
        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        owner.onLocked(this);
    }

    /** The keyboard with its right half apart, or null. */
    private KeyboardView split() {
        return content instanceof KeyboardView && ((KeyboardView) content).style().isSplit() ? (KeyboardView) content : null;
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
        LayoutParams params = getLayoutParams();
        fit(params);
        moveTo(state.x * area.getWidth() - params.width / 2f, state.y * area.getHeight() - params.height / 2f, params.width, params.height);
    }

    /** Most room for the content. */
    private float mostWidth() {
        return split() != null ? area().getWidth() / 2f - 2 * frame - side : area().getWidth() - 2 * frame;
    }

    private float mostHeight() {
        return area().getHeight() - bar - Math.max(strip, frame);
    }

    /** Takes over the size of the state. */
    private void fit(LayoutParams params) {
        int width = Math.round(Math.min(baseWidth * state.width, mostWidth())) + 2 * (frame + margin);
        int height = Math.round(Math.min(baseHeight * state.height, mostHeight())) + bar + frame + 2 * margin;
        if (params.width == width && params.height == height) return;
        params.width = width;
        params.height = height;
        setLayoutParams(params);
    }

    private void moveTo(float x, float y, int width, int height) {
        View area = area();
        KeyboardView halves = split();
        setX(halves != null ? side - margin : Math.max(-margin, Math.min(area.getWidth() - width + margin, x)));
        setY(Math.max(-margin, Math.min(area.getHeight() - Math.max(0, strip - frame) - height + margin, y)));
        if (content instanceof KeyboardView) {
            View wing = ((KeyboardView) content).wing;
            wing.setVisibility(halves != null ? getVisibility() : GONE);
            if (halves != null) {
                halves.wing.frame = frame;
                LayoutParams params = wing.getLayoutParams();
                params.width = width - 2 * margin;
                params.height = height - 2 * margin - bar + frame;
                wing.setLayoutParams(params);
                wing.setX(area.getWidth() - side - params.width);
                wing.setY(getY() + margin + bar - frame);
                placeTools(params.width, params.height);
            }
        }
        owner.onMoved();
    }

    boolean hasTools() {
        return split() != null && split().style().toolRows() > 0;
    }

    /** Above the right half until it was pulled somewhere else. */
    private void placeTools(int width, int height) {
        if (!hasTools()) return;
        KeyboardView keys = split();
        View tools = keys.tools, area = area();
        keys.tools.frame = frame;
        LayoutParams params = tools.getLayoutParams();
        params.width = width;
        params.height = Math.round((height - 2 * frame) / keys.rows() * keys.style().toolRows() * KeyboardView.TOOL) + 2 * frame + keys.tools.grip;
        tools.setLayoutParams(params);
        float x = keys.wing.getX(), y = keys.wing.getY() - params.height;
        if (state.toolsX >= 0) {
            x = state.toolsX * area.getWidth() - width / 2f;
            y = state.toolsY * area.getHeight() - params.height / 2f;
        } else if (y < 0 && area.getWidth() - 2 * (width + side) >= width) {
            // No room above, but between the hands
            x = (area.getWidth() - width) / 2f;
            y = keys.wing.getY() + height - params.height;
        }
        x = Math.max(0, Math.min(area.getWidth() - width, x));
        for (RectF half : new RectF[]{bounds(), place(keys.wing)}) {
            // Never on the letters or the bar while there is room above them
            boolean over = x < half.right && x + width > half.left && y < half.bottom && y + params.height > half.top;
            if (over && half.top >= params.height) y = half.top - params.height;
        }
        tools.setX(x);
        tools.setY(Math.max(0, Math.min(area.getHeight() - Math.max(0, strip - frame) - params.height, y)));
    }

    private float toolsX, toolsY, pullX, pullY;

    private void pullTools(int action, float x, float y) {
        View tools = split().tools, area = area();
        int width = tools.getWidth();
        if (action == MotionEvent.ACTION_DOWN) {
            toolsX = tools.getX();
            toolsY = tools.getY();
            pullX = x;
            pullY = y;
        } else if (action == MotionEvent.ACTION_MOVE) {
            tools.setX(Math.max(-0.7f * width, Math.min(area.getWidth() - 0.3f * width, toolsX + x - pullX)));
            tools.setY(Math.max(0, Math.min(area.getHeight() - Math.max(0, strip - frame) - tools.getHeight(), toolsY + y - pullY)));
            owner.onMoved();
        } else if (action == MotionEvent.ACTION_UP) {
            boolean tapped = Math.hypot(x - pullX, y - pullY) < 2 * mm.x;
            float out = Math.max(-tools.getX(), tools.getX() + width - area.getWidth());
            state.toolsHidden = tapped || out > 0.2f * width;
            if (!tapped) {
                // Where it comes back lies within the screen
                float left = Math.max(0, Math.min(area.getWidth() - width, tools.getX()));
                state.toolsX = (left + width / 2f) / area.getWidth();
                state.toolsY = (tools.getY() + tools.getHeight() / 2f) / area.getHeight();
            }
            arrange();
            owner.onArranged(this);
            if (state.toolsHidden) {
                tools.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                owner.onTools(this);
            }
        } else {
            arrange();
        }
    }

    @Override
    public void setVisibility(int visibility) {
        super.setVisibility(visibility);
        if (split() != null) split().wing.setVisibility(visibility);
    }

    /** What it hides, in pixels of the area. */
    RectF[] cards() {
        if (split() == null) return new RectF[]{bounds()};
        View tools = split().tools;
        return tools.getVisibility() == VISIBLE ? new RectF[]{bounds(), place(split().wing), place(tools)} : new RectF[]{bounds(), place(split().wing)};
    }

    private static RectF place(View view) {
        LayoutParams size = view.getLayoutParams();
        return new RectF(view.getX(), view.getY(), view.getX() + size.width, view.getY() + size.height);
    }

    boolean covers(float x, float y) {
        for (RectF card : cards()) {
            if (getVisibility() == VISIBLE && card.contains(x, y)) return true;
        }
        return false;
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

    /** Changes the size. In the lower part of the screen the lower edge stays, or a keyboard would come loose from the edge there. */
    void resize(float width, float height) {
        float low = bounds().bottom;
        state.width = clampScale(width);
        state.height = clampScale(height);
        if (state.y > 0.5f) state.y = (low + margin - getSizeFor(state.height) / 2f) / area().getHeight();
        arrange();
    }

    /** With its lower edge there, as far as the screen has room. */
    void standOn(float low) {
        LayoutParams params = getLayoutParams();
        moveTo(getX(), low + margin - params.height, params.width, params.height);
        remember();
    }

    private float getSizeFor(float height) {
        return Math.min(baseHeight * height, mostHeight()) + bar + frame + 2 * margin;
    }

    private static float clampScale(float scale) {
        return Math.max(LEAST, Math.min(MOST, scale));
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int width = MeasureSpec.getSize(widthSpec), height = MeasureSpec.getSize(heightSpec);
        setMeasuredDimension(width, height);
        int inner = Math.max(0, width - 2 * (frame + margin));
        content.measure(exactly(inner), exactly(Math.max(0, height - bar - frame - 2 * margin)));
        int button = Math.min(Math.round(bar * 1.35f), inner / 6);
        for (View view : new View[]{menu, size, tuck, close}) {
            view.measure(exactly(button), exactly(bar));
        }
        grip.measure(exactly(inner - 4 * button), exactly(bar));
    }

    private static int exactly(int size) {
        return MeasureSpec.makeMeasureSpec(size, MeasureSpec.EXACTLY);
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int x = margin + frame;
        for (View view : new View[]{menu, grip, size, tuck, close}) {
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
        if (bare) {
            // Something to hold the window by, and to see its buttons on any picture
            paint.setColor(OverlayTheme.fade(0xFF14171D, Math.max(30, opacity), 0.6f));
            canvas.drawRoundRect(card.left, card.top, card.right, card.top + bar, bar / 2f, bar / 2f, paint);
        } else {
            canvas.drawRoundRect(card, corner, corner, paint);
        }
        if (split() != null) return;
        // Arcs around the lower corners: pull them to resize
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(0.45f * mm.x);
        paint.setColor(state.locked ? Ui.ACCENT : OverlayTheme.fade(0xFFFFFFFF, Math.max(opacity, 35), resizing ? 1.7f : 0.9f));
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
                boolean low = split() == null && y > getHeight() - margin - frame - mm.y;
                if (low && (x < reach || x > getWidth() - reach)) {
                    grab(event, x < reach, false);
                    return true;
                }
                // The card swallows stray touches, the empty room around it does not
                return x > margin && x < getWidth() - margin && y > margin && y < getHeight() - margin;
            default:
                pull(event, this::flipLock);
                return true;
        }
    }

    private void grab(MotionEvent event, boolean left, boolean top) {
        resizing = true;
        pulled = false;
        pullsLeft = left;
        pullsTop = top;
        downX = event.getRawX();
        downY = event.getRawY();
        startWidth = getWidth() - 2 * (frame + margin);
        startHeight = getHeight() - bar - frame - 2 * margin;
        invalidate();
    }

    /** @param tap what happens when the finger did not move */
    private void pull(MotionEvent event, Runnable tap) {
        if (!resizing) return;
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_MOVE) {
            float dx = (event.getRawX() - downX) * (pullsLeft ? -1 : 1), dy = (event.getRawY() - downY) * (pullsTop ? -1 : 1);
            if (!pulled && Math.hypot(dx, dy) < 1.5f * mm.x) return;
            pulled = true;
            float width = startWidth + dx, height = startHeight + dy;
            if (state.locked) {
                // Along the diagonal, and no further than both sides can go
                float grow = 1 + (dx * startWidth + dy * startHeight) / (startWidth * startWidth + startHeight * startHeight);
                float most = Math.min(Math.min(mostWidth(), baseWidth * MOST) / startWidth, Math.min(mostHeight(), baseHeight * MOST) / startHeight);
                float least = Math.max(baseWidth * LEAST / startWidth, baseHeight * LEAST / startHeight);
                grow = Math.max(Math.min(1, least), Math.min(Math.max(1, most), grow));
                width = startWidth * grow;
                height = startHeight * grow;
            }
            state.width = clampScale(width / baseWidth);
            state.height = clampScale(height / baseHeight);
            // The opposite corner stays where it is
            LayoutParams params = getLayoutParams();
            float right = getX() + params.width, bottom = getY() + params.height;
            fit(params);
            moveTo(pullsLeft ? right - params.width : getX(), pullsTop ? bottom - params.height : getY(), params.width, params.height);
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            resizing = false;
            if (pulled) remember();
            else if (action == MotionEvent.ACTION_UP) tap.run();
            invalidate();
        }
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
            paint.setColor(held ? Ui.FILL : barColor());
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
                    if (split() == null && event.getActionMasked() == MotionEvent.ACTION_UP && (x < 3 * mm.x || x > area().getWidth() - 3 * mm.x)) {
                        owner.onTuck(panel);
                    }
                    break;
            }
            return true;
        }
    }
}

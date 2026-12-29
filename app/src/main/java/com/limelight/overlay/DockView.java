package com.limelight.overlay;

import android.annotation.SuppressLint;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;

import com.limelight.R;

/** The lower part of the screen as keyboard and touchpad, with the picture above it. */
@SuppressLint("ViewConstructor")
final class DockView extends ViewGroup {
    static final int BOTH = 0, KEYBOARD = 1, TOUCHPAD = 2;

    interface Owner {
        void onDockMenu();

        void onDockClose();

        /** While dragging and when done. */
        void onDockHeight(boolean done);
    }

    private final Mm mm;
    private final OverlayStore store;
    private final Owner owner;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    final KeyboardView keyboard;
    final TouchpadView touchpad;
    private final ImageView menu, close;
    private final Handle handle;
    private final int bar;
    /** Width and height of a key in millimetres, in the chosen size. */
    private float[] key = {8, 7};
    private OverlayTheme theme = OverlayTheme.ALL[0];

    DockView(Ui ui, Mm mm, OverlayStore store, KeyboardView keyboard, TouchpadView touchpad, boolean tablet, Owner owner) {
        super(ui.context);
        this.mm = mm;
        this.store = store;
        this.owner = owner;
        this.keyboard = keyboard;
        this.touchpad = touchpad;
        setWillNotDraw(false);
        bar = mm.h(tablet ? 7 : 5.5f);
        menu = ui.iconButton(R.drawable.ic_ov_more, ui.string(R.string.ov_dock), 0xFFFFFFFF, owner::onDockMenu);
        close = ui.iconButton(R.drawable.ic_ov_close, ui.string(R.string.ov_close), 0xFFFFFFFF, owner::onDockClose);
        int pad = Math.round(bar * 0.2f);
        menu.setPadding(pad, pad, pad, pad);
        close.setPadding(pad, pad, pad, pad);
        handle = new Handle();
        handle.setContentDescription(ui.string(R.string.ov_dock_height));
        addView(menu);
        addView(handle);
        addView(close);
        addView(keyboard);
        addView(keyboard.wing);
        addView(keyboard.tools);
        addView(touchpad);
        showContent();
    }

    /** Height at the lower edge of the screen that has to stay free. */
    private int strip;

    void showContent() {
        keyboard.setVisibility(store.dockContent == TOUCHPAD ? GONE : VISIBLE);
        keyboard.wing.setVisibility(store.dockContent != TOUCHPAD && keyboard.style().isSplit() ? VISIBLE : GONE);
        keyboard.tools.setVisibility(store.dockContent != TOUCHPAD && keyboard.style().toolRows() > 0 ? VISIBLE : GONE);
        touchpad.setVisibility(store.dockContent == KEYBOARD ? GONE : VISIBLE);
        requestLayout();
    }

    void setLook(OverlayTheme theme) {
        this.theme = theme;
        int color = theme.textColor(100, false) | 0xFF000000;
        menu.getDrawable().mutate().setTint(color);
        close.getDrawable().mutate().setTint(color);
        // Nothing to see behind it, so it is not transparent
        keyboard.setLook(theme, 100);
        touchpad.setLook(theme, 100);
        invalidate();
        handle.invalidate();
    }

    /** Height in millimetres when the user has not chosen one. */
    static float defaultHeight(float width, float height, int content, float keys) {
        if (height > width) {
            float pad = Math.min(60, width * 0.55f);
            return Math.min(height * 0.62f, content == KEYBOARD ? keys : content == TOUCHPAD ? pad : keys + pad);
        }
        return Math.min(height * 0.62f, keys);
    }

    /** The keyboard in one of the sizes it comes in. */
    void setKeys(int size, View area, int strip) {
        this.strip = strip;
        key = keyboard.style().keySize(size, area.getWidth() / mm.x, area.getHeight() / mm.y, keyboard.across(), keyboard.rows());
        showContent();
    }

    int heightFor(View area) {
        float width = area.getWidth() / mm.x, height = area.getHeight() / mm.y;
        float chosen = height > width ? store.dockHeightPortrait : store.dockHeightLandscape;
        float around = (bar + strip) / mm.y + 0.8f;
        float mms = chosen > 0 ? chosen * height : Math.min(height * 0.62f, around + defaultHeight(width, height, store.dockContent, (keyboard.rows() + (height > width ? tools() : 0)) * key[1]));
        return Math.round(Math.max(height * 0.2f, Math.min(height * 0.75f, mms)) * mm.y);
    }

    /** Rows of letters that the pad for commands would take. */
    private float tools() {
        return keyboard.style().toolRows() * KeyboardView.TOOL;
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int width = MeasureSpec.getSize(widthSpec), height = MeasureSpec.getSize(heightSpec);
        setMeasuredDimension(width, height);
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int width = r - l, height = b - t, button = Math.round(bar * 1.6f), gap = mm.w(0.8f);
        put(menu, gap, 0, button, bar);
        put(close, width - button - gap, 0, button, bar);
        put(handle, button + gap, 0, width - 2 * (button + gap), bar);
        int top = bar, room = height - bar - gap - strip, wide = width - 2 * gap;
        boolean split = keyboard.style().isSplit(), beside = wide > room * 1.6f;
        int keysWide = Math.min(wide, mm.w(keyboard.across() * key[0]));
        if (split && store.dockContent != TOUCHPAD && (beside || store.dockContent == KEYBOARD)) {
            // The touchpad between the hands, below the commands
            int half = Math.min(mm.w(keyboard.acrossView() * key[0]), (wide - (store.dockContent == BOTH ? mm.w(45) : 0)) / 2 - gap);
            put(keyboard, gap, top, half, room);
            put(keyboard.wing, width - gap - half, top, half, room);
            int pad = store.dockContent == BOTH ? Math.min(wide - 2 * (half + gap), mm.w(130)) : 0;
            int commands = Math.round(tools() * room / keyboard.rows()), middle = wide - 2 * (half + gap);
            if (commands > 0) {
                int broad = Math.min(middle, half);
                put(keyboard.tools, (width - broad) / 2, top, broad, commands);
                commands += gap;
            }
            put(touchpad, (width - pad) / 2, top + commands, pad, room - commands);
            return;
        }
        if (store.dockContent != BOTH && !split || store.dockContent == TOUCHPAD) {
            View only = store.dockContent == KEYBOARD ? keyboard : touchpad;
            int w = store.dockContent == KEYBOARD ? keysWide : Math.min(wide, mm.w(160));
            put(only, (width - w) / 2, top, w, room);
        } else if (beside) {
            int keys = Math.round(wide * share(wide));
            int pad = Math.min(wide - keys - gap, mm.w(130));
            int left = (width - keys - pad - gap) / 2;
            put(keyboard, left, top, keys, room);
            put(touchpad, left + keys + gap, top, pad, room);
        } else {
            int keys = Math.min(Math.round(room * 0.6f), mm.h((keyboard.rows() + tools()) * key[1])), left = (width - keysWide) / 2;
            int half = split ? (keysWide - gap) / 2 : keysWide, commands = Math.round(keys * tools() / (keyboard.rows() + tools()));
            if (commands > 0) {
                put(keyboard.tools, left, top, keysWide, commands);
                top += commands;
                keys -= commands;
                room -= commands;
            }
            put(keyboard, left, top, half, keys);
            if (split) put(keyboard.wing, left + keysWide - half, top, half, keys);
            put(touchpad, left, top + keys + gap, keysWide, room - keys - gap);
        }
    }

    /** Part of the width for the keyboard when the touchpad is beside it. */
    float share(int wide) {
        return store.dockKeyboardShare > 0 ? store.dockKeyboardShare :
                Math.max(0.45f, Math.min(0.76f, mm.w(keyboard.across() * key[0]) / (float) Math.max(1, wide)));
    }

    private static void put(View view, int x, int y, int width, int height) {
        width = Math.max(0, width);
        height = Math.max(0, height);
        view.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY));
        view.layout(x, y, x + width, y + height);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        canvas.drawColor(theme.panelColor(100) | 0xFF000000);
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        return true;
    }

    private final class Handle extends View {
        private float grabbed;
        private boolean held;

        Handle() {
            super(DockView.this.getContext());
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = 14 * mm.x, h = Math.max(2, 0.9f * mm.y), x = (getWidth() - w) / 2, y = (getHeight() - h) / 2;
            paint.setColor(held ? Ui.FILL : theme.textColor(60, false));
            canvas.drawRoundRect(x, y, x + w, y + h, h / 2, h / 2, paint);
        }

        @SuppressLint("ClickableViewAccessibility")
        @Override
        public boolean onTouchEvent(MotionEvent event) {
            View area = (View) DockView.this.getParent();
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    grabbed = DockView.this.getHeight() + event.getRawY();
                    held = true;
                    break;
                case MotionEvent.ACTION_MOVE:
                    float share = Math.max(0.2f, Math.min(0.75f, (grabbed - event.getRawY()) / area.getHeight()));
                    if (area.getHeight() / mm.y > area.getWidth() / mm.x) store.dockHeightPortrait = share;
                    else store.dockHeightLandscape = share;
                    owner.onDockHeight(false);
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    held = false;
                    owner.onDockHeight(true);
                    break;
            }
            invalidate();
            return true;
        }
    }
}

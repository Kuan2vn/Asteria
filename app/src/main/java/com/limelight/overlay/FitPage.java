package com.limelight.overlay;

import android.annotation.SuppressLint;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import com.limelight.R;
import com.limelight.look.Behind;
import com.limelight.look.Block;

/** Learns where the thumbs rest and how large the screen really is. Holds for all layouts on this screen. */
@SuppressLint("ViewConstructor")
final class FitPage extends FrameLayout {
    /** A bank card is the same everywhere (ISO 7810 ID-1), in millimetres. */
    private static final float CARD_LONG = 85.6f, CARD_SHORT = 53.98f, CARD_CORNER = 3.18f;
    private static final int HOLD = 800;

    private final OverlayManager manager;
    private final Ui ui;
    private final Mm mm;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final LinearLayout card, body;
    private boolean measuring;
    /** Fingers on the page, by pointer id: where each one came to rest. */
    private final android.util.SparseArray<float[]> fingers = new android.util.SparseArray<>();
    private final Runnable held = this::remember;

    FitPage(OverlayManager manager) {
        super(manager.ui.context);
        this.manager = manager;
        ui = manager.ui;
        mm = manager.mm;
        setWillNotDraw(false);
        card = ui.column();
        card.setBackground(new Block(card, Block.FLOAT, 22, 0));
        Behind.under(card, Ui.screen(ui.context));
        card.setClickable(true);
        LinearLayout top = ui.row();
        top.setPadding(ui.dp(20), ui.dp(8), ui.dp(6), 0);
        top.addView(ui.text(ui.string(R.string.ov_fit), 17, Ui.TEXT), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        ImageView cross = ui.iconButton(R.drawable.ic_ov_close, ui.string(R.string.ov_close), Ui.HINT, () -> manager.closeLayer(this));
        cross.setPadding(ui.dp(10), ui.dp(10), ui.dp(10), ui.dp(10));
        top.addView(cross, new LinearLayout.LayoutParams(ui.dp(42), ui.dp(42)));
        card.addView(top);
        body = ui.column();
        body.setPadding(ui.dp(16), 0, ui.dp(16), ui.dp(14));
        ScrollView scroll = new ScrollView(ui.context);
        scroll.addView(body);
        card.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        addView(card, new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT));
        fill();
    }

    private void fill() {
        body.removeAllViews();
        OverlayStore.Screen screen = manager.screen();
        if (measuring) {
            body.addView(ui.note(ui.string(R.string.ov_fit_card)));
            body.addView(ui.slider(ui.string(R.string.ov_fit_frame), 500, 2000, 5, Math.round(screen.correction * 1000), v -> inches(v / 1000f / screen.correction), v -> {
                screen.correction = v / 1000f;
                manager.arrange();
                invalidate();
            }, manager.store::saveScreens));
            LinearLayout actions = ui.row();
            actions.addView(ui.button(0, ui.string(R.string.ov_fit_as_told), false, () -> {
                screen.correction = 1;
                changed();
            }), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            LinearLayout.LayoutParams second = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
            second.leftMargin = ui.dp(8);
            actions.addView(ui.button(0, ui.string(R.string.ov_done), true, () -> measure(false)), second);
            body.addView(actions);
            return;
        }
        OverlayStore.Grip grip = manager.grip();
        boolean known = grip.left != null || grip.right != null;
        body.addView(ui.text(ui.string(!manager.isWholeScreen() ? R.string.ov_fit_window : known ? R.string.ov_fit_known : R.string.ov_fit_hold), 15, Ui.TEXT));
        body.addView(ui.note(ui.string(R.string.ov_fit_all)));
        body.addView(ui.slider(ui.string(R.string.ov_fit_size), LayoutSheets.SMALLEST, LayoutSheets.LARGEST, 5, Math.round(grip.size * 100), v -> v + "%", v -> {
            manager.grip().size = v / 100f;
            manager.arrange();
        }, manager.store::saveScreens));
        body.addView(ui.entry(R.drawable.ic_ov_window, ui.context.getString(R.string.ov_fit_screen, inches(1)), ui.string(R.string.ov_fit_screen_hint), Ui.TEXT,
                () -> measure(true)));
        if (known || grip.size != 1 || grip.gap != 1) {
            body.addView(ui.entry(R.drawable.ic_ov_reset, ui.string(R.string.ov_fit_reset), null, Ui.TEXT, () -> {
                grip.left = grip.right = null;
                grip.size = grip.gap = 1;
                changed();
            }));
        }
    }

    /** Diagonal of the screen, as it would be with another correction. */
    private String inches(float times) {
        OverlayStore.Screen screen = manager.screen();
        return String.format(java.util.Locale.getDefault(), "%.1f″", Math.hypot(screen.width / mm.x, screen.height / mm.y) / 25.4 / times);
    }

    private void changed() {
        manager.store.saveScreens();
        manager.arrange();
        fill();
        invalidate();
    }

    private void measure(boolean on) {
        measuring = on;
        fill();
        requestLayout();
        invalidate();
    }

    /** The card leaves the thumbs free: in the middle, or at the top while upright. Measuring, it makes room for the frame. */
    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int width = MeasureSpec.getSize(widthSpec), height = MeasureSpec.getSize(heightSpec), margin = ui.dp(12);
        boolean upright = height > width;
        LayoutParams params = (LayoutParams) card.getLayoutParams();
        params.setMargins(margin, margin, margin, margin);
        params.width = Math.min(ui.dp(measuring ? 320 : 340), width - 2 * margin);
        // Not as wide as the frame leaves room for: it would change under the finger on the slider
        if (measuring && !upright) params.width = Math.min(params.width, width * 2 / 5);
        params.gravity = upright ? Gravity.CENTER_HORIZONTAL | (measuring ? Gravity.BOTTOM : Gravity.TOP) :
                Gravity.CENTER_VERTICAL | (measuring ? Gravity.END : Gravity.CENTER_HORIZONTAL);
        super.onMeasure(widthSpec, heightSpec);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float line = ui.dp(2);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(line);
        paint.setColor(Ui.ACCENT);
        if (measuring) {
            canvas.drawColor(0xE6101418);
            boolean upright = getHeight() > getWidth();
            float w = (upright ? CARD_SHORT : CARD_LONG) * mm.x, h = (upright ? CARD_LONG : CARD_SHORT) * mm.y;
            float left = upright ? (getWidth() - w) / 2 : ui.dp(12), top = upright ? ui.dp(12) : (getHeight() - h) / 2;
            canvas.drawRoundRect(left, top, left + w, top + h, CARD_CORNER * mm.x, CARD_CORNER * mm.y, paint);
            return;
        }
        OverlayStore.Grip grip = manager.grip();
        if (fingers.size() == 0) {
            int[] margins = manager.margins();
            if (grip.left != null) thumb(canvas, grip.left[0] - margins[0], getHeight() + margins[2] - grip.left[1], 6);
            if (grip.right != null) thumb(canvas, getWidth() + margins[1] - grip.right[0], getHeight() + margins[2] - grip.right[1], 6);
        }
        for (int i = 0; i < fingers.size(); i++) thumb(canvas, fingers.valueAt(i)[0], fingers.valueAt(i)[1], 9);
    }

    private void thumb(Canvas canvas, float x, float y, float radius) {
        canvas.drawCircle(x, y, radius * mm.x, paint);
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (measuring) return true;
        boolean moved = false;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_POINTER_DOWN: {
                int i = event.getActionIndex();
                fingers.put(event.getPointerId(i), new float[]{event.getX(i), event.getY(i)});
                moved = true;
                break;
            }
            case MotionEvent.ACTION_MOVE:
                for (int i = 0; i < event.getPointerCount(); i++) {
                    float[] at = fingers.get(event.getPointerId(i));
                    // A resting thumb still rolls a little
                    if (at == null || Math.hypot(event.getX(i) - at[0], event.getY(i) - at[1]) < 2 * mm.x) continue;
                    at[0] = event.getX(i);
                    at[1] = event.getY(i);
                    moved = true;
                }
                break;
            case MotionEvent.ACTION_POINTER_UP:
                fingers.remove(event.getPointerId(event.getActionIndex()));
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                fingers.clear();
                break;
        }
        if (moved || fingers.size() == 0) removeCallbacks(held);
        if (moved) postDelayed(held, HOLD);
        invalidate();
        return true;
    }

    private void remember() {
        if (!manager.isWholeScreen()) return;
        OverlayStore.Grip grip = manager.grip();
        int[] margins = manager.margins();
        for (int i = 0; i < fingers.size(); i++) {
            float[] at = fingers.valueAt(i);
            float up = getHeight() - at[1] + margins[2];
            boolean left = at[0] < getWidth() / 2f;
            if (left) grip.left = new float[]{at[0] + margins[0], up};
            else grip.right = new float[]{getWidth() - at[0] + margins[1], up};
            for (OverlayLayout layout : manager.store.layouts) layout.backToThumbs(getHeight() > getWidth(), left, !left);
        }
        manager.store.save();
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        changed();
    }

    @Override
    protected void onDetachedFromWindow() {
        removeCallbacks(held);
        super.onDetachedFromWindow();
    }
}

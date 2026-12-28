package com.limelight.overlay;

import android.annotation.SuppressLint;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

import com.limelight.look.Look;

import java.util.ArrayList;
import java.util.List;

/** The real buttons of a layout on a small picture of this screen. */
@SuppressLint("ViewConstructor")
final class LayoutPreview extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Mm mm;
    private final Area area;
    private final OverlayLayout layout;
    private final List<ItemView> views = new ArrayList<>();
    /** One button that is pointed out, or null. */
    private OverlayItem marked;

    LayoutPreview(OverlayManager manager, OverlayLayout layout) {
        super(manager.ui.context);
        this.layout = layout;
        mm = manager.mm;
        area = manager.area(false);
    }

    /** After the layout was changed. */
    void renew() {
        views.clear();
        invalidate();
    }

    void mark(OverlayItem item) {
        marked = item;
        invalidate();
    }

    /** The button at a point of this view. What lies on an area comes first. */
    OverlayItem itemAt(float x, float y) {
        OverlayItem found = null;
        x *= area.width * mm.x / getWidth();
        y *= area.height * mm.y / getHeight();
        for (ItemView view : views) {
            boolean hit = x >= view.getLeft() && x < view.getRight() && y >= view.getTop() && y < view.getBottom();
            if (hit && (found == null || found.isZone() || !view.item.isZone())) found = view.item;
        }
        return found;
    }

    /** Only for the pictures that are scrolled to. */
    private void build() {
        OverlayTheme theme = OverlayTheme.find(layout.theme);
        List<RectF> places = layout.places(area);
        for (OverlayItem item : layout.stacked()) {
            RectF r = places.get(layout.items.indexOf(item));
            ItemView view = new ItemView(getContext(), item, null, null, mm);
            view.right = r.centerX() > area.width / 2;
            view.setLook(theme, layout);
            view.layout(mm.w(r.left), mm.h(r.top), mm.w(r.right), mm.h(r.bottom));
            views.add(view);
        }
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int w = MeasureSpec.getSize(widthSpec);
        setMeasuredDimension(w, Math.round(w * area.height / area.width));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (views.isEmpty()) build();
        float w = getWidth(), h = getHeight(), corner = h * 0.08f;
        // Frames leave their colour behind, and its transparency would count here
        paint.setColor(0xFF000000);
        paint.setShader(new LinearGradient(0, 0, w, h, 0xFF3D6FA8, 0xFFB46A8C, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(0, 0, w, h, corner, corner, paint);
        canvas.scale(w / (area.width * mm.x), h / (area.height * mm.y));
        paint.setShader(null);
        for (ItemView view : views) {
            // Areas cannot be seen while playing, so they are shown here
            if (view.item.isZone()) drawFrame(canvas, view, 0x24FFFFFF, 0x8CFFFFFF, 0.35f * mm.x);
            canvas.save();
            canvas.translate(view.getLeft(), view.getTop());
            view.draw(canvas);
            canvas.restore();
        }
        for (ItemView view : views) {
            if (view.item == marked) drawFrame(canvas, view, Look.alpha(Ui.ACCENT, .25), Ui.ACCENT, 0.9f * mm.x);
        }
    }

    private void drawFrame(Canvas canvas, ItemView view, int fill, int line, float width) {
        float corner = view.item.isZone() ? 1.6f * mm.x : Math.min(view.getWidth(), view.getHeight()) / 2f;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(fill);
        canvas.drawRoundRect(view.getLeft(), view.getTop(), view.getRight(), view.getBottom(), corner, corner, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(width);
        paint.setColor(line);
        canvas.drawRoundRect(view.getLeft(), view.getTop(), view.getRight(), view.getBottom(), corner, corner, paint);
        paint.setStyle(Paint.Style.FILL);
    }
}

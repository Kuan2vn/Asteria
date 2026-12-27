package com.limelight.overlay;

import android.annotation.SuppressLint;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/** The real buttons of a layout on a small picture of this screen. */
@SuppressLint("ViewConstructor")
final class LayoutPreview extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Mm mm;
    private final float width, height;
    private final OverlayLayout layout;
    private final List<ItemView> views = new ArrayList<>();

    LayoutPreview(OverlayManager manager, OverlayLayout layout) {
        super(manager.ui.context);
        this.layout = layout;
        mm = manager.mm;
        width = Math.max(manager.areaWidthMm(), manager.areaHeightMm());
        height = Math.min(manager.areaWidthMm(), manager.areaHeightMm());
    }

    /** Only for the pictures that are scrolled to. */
    private void build() {
        OverlayTheme theme = OverlayTheme.find(layout.theme);
        for (OverlayItem item : layout.items) {
            RectF r = layout.place(item, width, height);
            ItemView view = new ItemView(getContext(), item, null, null, mm);
            view.right = r.centerX() > width / 2;
            view.setLook(theme, layout);
            view.layout(mm.w(r.left), mm.h(r.top), mm.w(r.right), mm.h(r.bottom));
            views.add(view);
        }
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int w = MeasureSpec.getSize(widthSpec);
        setMeasuredDimension(w, Math.round(w * height / width));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (views.isEmpty()) build();
        float w = getWidth(), h = getHeight(), corner = h * 0.08f;
        paint.setShader(new LinearGradient(0, 0, w, h, 0xFF3D6FA8, 0xFFB46A8C, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(0, 0, w, h, corner, corner, paint);
        canvas.scale(w / (width * mm.x), h / (height * mm.y));
        for (ItemView view : views) {
            canvas.save();
            canvas.translate(view.getLeft(), view.getTop());
            view.draw(canvas);
            canvas.restore();
        }
    }
}

package com.limelight.overlay;

import android.annotation.SuppressLint;
import android.view.Gravity;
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

/** Small card on top of the stream. The picture stays visible, so changes show right away. */
@SuppressLint("ViewConstructor")
final class Sheet extends FrameLayout {
    final LinearLayout content;
    private final LinearLayout card;
    private final Ui ui;
    private final Runnable close;
    private int widest = 360;

    Sheet(Ui ui, String title, int gravity, Runnable close) {
        super(ui.context);
        this.ui = ui;
        this.close = close;
        card = ui.column();
        card.setBackground(new Block(card, Block.FLOAT, 22, 0));
        Behind.under(card, Ui.screen(ui.context));
        card.setClickable(true);
        LinearLayout top = ui.row();
        top.setPadding(ui.dp(20), ui.dp(8), ui.dp(6), 0);
        top.addView(ui.text(title, 17, Ui.TEXT), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        ImageView cross = ui.iconButton(R.drawable.ic_ov_close, ui.string(R.string.ov_close), Ui.HINT, close);
        cross.setPadding(ui.dp(10), ui.dp(10), ui.dp(10), ui.dp(10));
        top.addView(cross, new LinearLayout.LayoutParams(ui.dp(42), ui.dp(42)));
        card.addView(top);
        content = ui.column();
        content.setPadding(ui.dp(16), 0, ui.dp(16), ui.dp(16));
        ScrollView scroll = new ScrollView(ui.context);
        scroll.addView(content);
        card.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        LayoutParams params = new LayoutParams(ui.dp(360), ViewGroup.LayoutParams.WRAP_CONTENT, gravity);
        int margin = ui.dp(12);
        params.setMargins(margin, margin, margin, margin);
        addView(card, params);
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        LayoutParams params = (LayoutParams) card.getLayoutParams();
        params.width = Math.min(ui.dp(widest), View.MeasureSpec.getSize(widthSpec) - ui.dp(24));
        super.onMeasure(widthSpec, heightSpec);
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_UP) close.run();
        return true;
    }

    /** For a page with a lot to show. Returns the width it gets, in dp. */
    int widen() {
        widest = 880;
        android.util.DisplayMetrics screen = getResources().getDisplayMetrics();
        return Math.min(widest, Math.round((getWidth() > 0 ? getWidth() : screen.widthPixels) / screen.density) - 24);
    }

    static int beside(View view, View root) {
        return Gravity.CENTER_VERTICAL | (view.getX() + view.getWidth() / 2f > root.getWidth() / 2f ? Gravity.START : Gravity.END);
    }
}

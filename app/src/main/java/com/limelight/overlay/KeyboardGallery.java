package com.limelight.overlay;

import android.annotation.SuppressLint;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.Space;

import com.limelight.R;
import com.limelight.look.Block;

/** All arrangements of the keyboard, as they would lie on this screen, with what each is good for. */
final class KeyboardGallery {
    private static final int[] USES = {R.string.ov_keys_table, R.string.ov_keys_held};

    private KeyboardGallery() {
    }

    static void open(OverlayManager manager, LayoutSheets.OnStyle pick) {
        Sheet sheet = manager.openSheet(manager.ui.string(R.string.ov_keys_all), Gravity.CENTER);
        Ui ui = manager.ui;
        boolean twoColumns = sheet.widen() >= 640;
        for (int use = 0; use < USES.length; use++) {
            sheet.content.addView(ui.heading(ui.string(USES[use])));
            LinearLayout row = null;
            for (KeyboardStyle style : KeyboardStyle.ALL) {
                if (style.use != use) continue;
                if (row == null || !twoColumns || row.getChildCount() == 2) {
                    row = ui.row();
                    LinearLayout.LayoutParams below = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    below.topMargin = ui.dp(8);
                    sheet.content.addView(row, below);
                }
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1);
                if (row.getChildCount() > 0) params.leftMargin = ui.dp(8);
                row.addView(card(manager, style, () -> {
                    manager.closeLayer(sheet);
                    pick.pick(style);
                }), params);
            }
            if (row != null && twoColumns && row.getChildCount() == 1) {
                LinearLayout.LayoutParams empty = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1);
                empty.leftMargin = ui.dp(8);
                row.addView(new Space(ui.context), empty);
            }
        }
    }

    private static View card(OverlayManager manager, KeyboardStyle style, Runnable picked) {
        Ui ui = manager.ui;
        Picture picture = new Picture(manager, style);
        boolean chosen = manager.keyboardStyle() == style;
        LinearLayout card = ui.column();
        card.setPadding(ui.dp(8), ui.dp(8), ui.dp(8), ui.dp(10));
        card.addView(picture, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout title = ui.row();
        title.setPadding(ui.dp(4), ui.dp(8), ui.dp(4), 0);
        title.addView(ui.text(ui.string(style.name), 15, Ui.TEXT), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        if (chosen) title.addView(ui.text(ui.string(R.string.ov_keys_chosen), 12, Ui.ACCENT));
        card.addView(title);
        View facts = ui.text(ui.context.getString(R.string.ov_keys_facts, picture.key[0], picture.keyboard.countKeys(),
                Math.round(100f * picture.high / manager.root.getHeight())), 12, Ui.ACCENT);
        View hint = ui.text(ui.string(style.hint), 12, Ui.HINT);
        for (View words : new View[]{facts, hint}) {
            words.setPadding(ui.dp(4), ui.dp(2), ui.dp(4), 0);
            card.addView(words);
        }
        card.setContentDescription(ui.string(style.name) + ". " + ui.string(style.hint));
        card.setBackground(Block.pressable(card, Block.TILE, 14, 0));
        card.setOnClickListener(v -> picked.run());
        ui.ring(card, ui.dp(14));
        return card;
    }

    /** The lower part of the screen with the keyboard in the size it comes in. */
    @SuppressLint("ViewConstructor")
    static final class Picture extends View {
        final KeyboardView keyboard;
        final float[] key;
        final int wide, high;
        private final Mm mm;
        private final int screen, shown;
        private final OverlayTheme theme;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path round = new Path();

        Picture(OverlayManager manager, KeyboardStyle style) {
            super(manager.ui.context);
            mm = manager.mm;
            keyboard = new KeyboardView(getContext(), mm, false, (code, down) -> {
            });
            keyboard.setTyping(manager.store.typing, new TouchLearning());
            manager.dress(keyboard, style);
            theme = OverlayTheme.find(manager.store.active().theme);
            keyboard.setLook(theme, 100);
            View root = manager.root;
            screen = root.getWidth();
            key = style.keySize(style.usualSize(manager.isTablet()), screen / mm.x, root.getHeight() / mm.y, keyboard.across(), keyboard.rows());
            wide = style.isSplit() ? screen : Math.round(key[0] * keyboard.across() * mm.x);
            high = Math.round(key[1] * keyboard.rows() * mm.y);
            shown = Math.min(root.getHeight(), Math.round(high * 1.12f));
        }

        @Override
        protected void onMeasure(int widthSpec, int heightSpec) {
            int width = MeasureSpec.getSize(widthSpec);
            setMeasuredDimension(width, Math.round(width * shown / (float) screen));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight(), corner = 8 * getResources().getDisplayMetrics().density;
            round.reset();
            round.addRoundRect(0, 0, w, h, corner, corner, Path.Direction.CW);
            canvas.clipPath(round);
            paint.setShader(new LinearGradient(0, 0, w, h, 0xFF3D6FA8, 0xFFB46A8C, Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, w, h, paint);
            paint.setShader(null);
            canvas.scale(w / screen, w / screen);
            float edge = 0.9f * mm.x, x = (screen - wide) / 2f, y = shown - high - edge;
            paint.setColor(theme.panelColor(100));
            if (keyboard.style().isSplit()) {
                float half = key[0] * keyboard.across() / 2 * mm.x;
                canvas.drawRoundRect(-edge, y - edge, half + edge, shown + edge, 2.4f * mm.x, 2.4f * mm.x, paint);
                canvas.drawRoundRect(screen - half - edge, y - edge, screen + edge, shown + edge, 2.4f * mm.x, 2.4f * mm.x, paint);
                canvas.translate(0, y);
                keyboard.picture(canvas, screen, high, half);
            } else {
                canvas.drawRoundRect(x - edge, y - edge, x + wide + edge, shown + edge, 2.4f * mm.x, 2.4f * mm.x, paint);
                canvas.translate(x, y);
                keyboard.picture(canvas, wide, high, 0);
            }
        }
    }
}

package com.limelight.look;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.limelight.R;
import com.limelight.overlay.Ui;

/** Small pictures of the schemes and blocks to choose from. */
public final class LookSamples {
    /** Colours that go well with most schemes. The first place is for the scheme's own. */
    private static final String[] ACCENTS = {"", "ff8a1f", "ff5e5b", "e85d9e", "9b7bff", "4c8dff", "1fb8a6", "6fbf3b", "f2b705"};
    private static final int[] BLOCK_NAMES = {R.string.look_block_glass, R.string.look_block_solid, R.string.look_block_clay,
            R.string.look_block_comic, R.string.look_block_line, R.string.look_block_flat};

    private static int tab = -1;

    private LookSamples() {
    }

    /** Lays out its children in as many equal columns as fit. */
    @SuppressLint("ViewConstructor")
    private static final class Grid extends ViewGroup {
        private final int least, gap;

        Grid(Ui ui, int leastDp) {
            super(ui.context);
            least = ui.dp(leastDp);
            gap = ui.dp(8);
        }

        private int columns(int width) {
            int most = Math.max(1, (width + gap) / (least + gap));
            // Nobody likes a last one alone in its row
            while (most > 2 && getChildCount() <= 6 && getChildCount() % most == 1) most--;
            while (most > 3 && getChildCount() == 6 && 6 % most != 0) most--;
            return most;
        }

        @Override
        protected void onMeasure(int widthSpec, int heightSpec) {
            int width = MeasureSpec.getSize(widthSpec), columns = columns(width), one = (width - gap * (columns - 1)) / columns, height = 0, line = 0;
            for (int i = 0; i < getChildCount(); i++) {
                getChildAt(i).measure(MeasureSpec.makeMeasureSpec(one, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
                if (i % columns == 0) {
                    height += line;
                    line = 0;
                }
                line = Math.max(line, getChildAt(i).getMeasuredHeight() + gap);
            }
            setMeasuredDimension(width, Math.max(0, height + line - gap));
        }

        @Override
        protected void onLayout(boolean changed, int l, int t, int r, int b) {
            int width = r - l, columns = columns(width), one = (width - gap * (columns - 1)) / columns, y = 0, line = 0;
            for (int i = 0; i < getChildCount(); i++) {
                View child = getChildAt(i);
                if (i > 0 && i % columns == 0) {
                    y += line;
                    line = 0;
                }
                int x = i % columns * (one + gap);
                child.layout(x, y, x + one, y + child.getMeasuredHeight());
                line = Math.max(line, child.getMeasuredHeight() + gap);
            }
        }
    }

    private static View cell(Ui ui, View sample, float heightDp, String name, boolean chosen, Runnable pick) {
        LinearLayout cell = ui.column();
        cell.setPadding(ui.dp(2), ui.dp(2), ui.dp(2), ui.dp(2));
        cell.addView(sample, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(heightDp)));
        TextView label = ui.text(name, 12, chosen ? Ui.ACCENT : Look.now.text2);
        label.setGravity(Gravity.CENTER);
        label.setSingleLine();
        label.setEllipsize(TextUtils.TruncateAt.END);
        label.setPadding(0, ui.dp(4), 0, ui.dp(2));
        cell.addView(label, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        cell.setBackground(Block.touch(cell, 14));
        ui.ring(cell, ui.dp(14));
        cell.setSelected(chosen);
        cell.setContentDescription(chosen ? name + ", " + ui.string(R.string.look_chosen) : name);
        cell.setOnClickListener(v -> pick.run());
        return cell;
    }

    /** Schemes with a drawing, light ones and dark ones. A tap stores the scheme where it applies. */
    public static View palettes(Ui ui, Runnable changed) {
        Context context = ui.context;
        boolean follow = Look.preferences(context).getBoolean(Look.FOLLOW, false);
        String day = Look.preferences(context).getString(Look.DAY, Look.DEFAULT_DAY), night = Look.preferences(context).getString(Look.NIGHT, Look.DEFAULT);
        String current = Look.paletteId(context);
        LinearLayout column = ui.column();
        Grid grid = new Grid(ui, 92);
        if (tab < 0) tab = kindOf(Palette.find(current));
        Runnable fill = () -> {
            grid.removeAllViews();
            for (Palette palette : Palette.ALL) {
                if (kindOf(palette) != tab) continue;
                boolean chosen = follow ? palette.id.equals(day) || palette.id.equals(night) : palette.id.equals(current);
                String name = palette.title(context);
                if (follow && chosen) name = ui.string(palette.light ? R.string.look_day : R.string.look_night) + ": " + name;
                grid.addView(cell(ui, new Sample(ui, palette, chosen), 62, name, chosen, () -> {
                    // The accent belonged to the last scheme
                    Look.preferences(context).edit().putString(Look.slot(context, palette), palette.id).remove(Look.ACCENT).apply();
                    changed.run();
                }));
            }
        };
        fill.run();
        column.addView(ui.choices(new String[]{ui.string(R.string.look_tab_drawn), ui.string(R.string.look_tab_light), ui.string(R.string.look_tab_dark)}, tab, index -> {
            tab = index;
            fill.run();
        }));
        LinearLayout.LayoutParams wide = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        wide.topMargin = ui.dp(6);
        column.addView(grid, wide);
        return column;
    }

    private static int kindOf(Palette palette) {
        return palette.deco != null ? 0 : palette.light ? 1 : 2;
    }

    /** Dots with accents, the scheme's own first. */
    public static View accents(Ui ui, Runnable changed) {
        String current = Look.preferences(ui.context).getString(Look.ACCENT, "");
        LinearLayout row = ui.row();
        for (String accent : ACCENTS) {
            boolean chosen = accent.equals(current);
            int color = accent.isEmpty() ? Palette.find(Look.paletteId(ui.context)).fill : 0xFF000000 | Integer.parseInt(accent, 16);
            View dot = new View(ui.context) {
                private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

                @Override
                protected void onDraw(Canvas canvas) {
                    float r = getWidth() / 2f, dp = ui.dp(1);
                    paint.setStyle(Paint.Style.FILL);
                    paint.setColor(color);
                    canvas.drawCircle(r, r, r - 6 * dp, paint);
                    if (!chosen) return;
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(2 * dp);
                    paint.setColor(Ui.TEXT);
                    canvas.drawCircle(r, r, r - 2.5f * dp, paint);
                }
            };
            dot.setContentDescription(accent.isEmpty() ? ui.string(R.string.look_accent_own) : "#" + accent);
            dot.setBackground(Block.touch(dot, 21));
            ui.ring(dot, ui.dp(21));
            dot.setOnClickListener(v -> {
                Look.preferences(ui.context).edit().putString(Look.ACCENT, accent).apply();
                changed.run();
            });
            row.addView(dot, new LinearLayout.LayoutParams(ui.dp(42), ui.dp(42)));
        }
        return ui.sideways(row);
    }

    public static View blocks(Ui ui, Runnable changed) {
        Grid grid = new Grid(ui, 92);
        for (int i = 0; i < Look.BLOCKS.length; i++) {
            String id = Look.BLOCKS[i];
            grid.addView(cell(ui, new BlockSample(ui, i, Look.block == i), 62, ui.string(BLOCK_NAMES[i]), Look.block == i, () -> {
                Look.preferences(ui.context).edit().putString(Look.BLOCK, id).apply();
                changed.run();
            }));
        }
        return grid;
    }

    /** A little page: ground, a card with lines of text, an accent and the drawing. */
    @SuppressLint("ViewConstructor")
    private static class Sample extends View {
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Path clip = new Path();
        final RectF box = new RectF();
        final Palette p;
        final float dp;
        private final boolean chosen;

        Sample(Ui ui, Palette palette, boolean chosen) {
            super(ui.context);
            p = palette.ready();
            this.chosen = chosen;
            dp = ui.dp(1);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight(), corner = 12 * dp;
            canvas.save();
            clip.rewind();
            box.set(0, 0, w, h);
            clip.addRoundRect(box, corner, corner, Path.Direction.CW);
            canvas.clipPath(clip);
            inside(canvas, w, h);
            canvas.restore();
            box.inset(dp / 2, dp / 2);
            paint.setShader(null);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(chosen ? 2.5f * dp : dp);
            paint.setColor(chosen ? Ui.ACCENT : Oklch.alpha(Look.now.text, .16));
            if (chosen) box.inset(dp * .75f, dp * .75f);
            canvas.drawRoundRect(box, corner, corner, paint);
            paint.setStyle(Paint.Style.FILL);
        }

        void inside(Canvas canvas, float w, float h) {
            new Scene(p, dp).ground(canvas, Math.round(w), Math.round(h));
            float left = w * .1f, top = h * .3f;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(p.card);
            box.set(left, top, w * .66f, h * .86f);
            canvas.drawRoundRect(box, 6 * dp, 6 * dp, paint);
            line(canvas, left + 7 * dp, top + 8 * dp, w * .26f, p.text);
            line(canvas, left + 7 * dp, top + 15 * dp, w * .38f, p.hint);
            line(canvas, left + 7 * dp, top + 22 * dp, w * .2f, p.fill);
            canvas.save();
            canvas.translate(w * .8f, h * .42f);
            canvas.scale(dp * .95f, dp * .95f);
            if (p.deco != null) {
                Scene.chip(canvas, p);
            } else {
                paint.setColor(p.fill);
                canvas.drawCircle(0, 0, 8, paint);
            }
            canvas.restore();
        }

        void line(Canvas canvas, float x, float y, float width, int color) {
            paint.setShader(null);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(color);
            canvas.drawRoundRect(x, y - 1.3f * dp, x + width, y + 1.3f * dp, 1.3f * dp, 1.3f * dp, paint);
        }
    }

    /** A block of one kind over something colourful, so glass shows what it does. */
    @SuppressLint("ViewConstructor")
    private static final class BlockSample extends Sample {
        private final int kind;
        private Bitmap picture;
        private Behind behind;

        BlockSample(Ui ui, int kind, boolean chosen) {
            super(ui, Look.now, chosen);
            this.kind = kind;
        }

        @Override
        void inside(Canvas canvas, float w, float h) {
            if (picture == null || picture.getWidth() != getWidth() || picture.getHeight() != getHeight()) {
                picture = Bitmap.createBitmap(getWidth(), getHeight(), Bitmap.Config.ARGB_8888);
                paintBehind(new Canvas(picture), w, h);
                behind = Behind.of(picture, 0, 0, w, h, false);
            }
            canvas.drawBitmap(picture, 0, 0, null);
            box.set(w * .13f, h * .2f, w * .87f, h * .8f);
            RectF block = new RectF(box);
            // The same corner looks too round on something this small
            Block.draw(canvas, kind, p, block, Math.min(14, Block.cornerOf(kind) * .5f) * dp, dp * .8f, Block.CARD, 0, 0, 0, behind);
            line(canvas, w * .22f, h * .42f, w * .3f, p.text);
            line(canvas, w * .22f, h * .58f, w * .42f, p.hint);
            paint.setColor(p.fill);
            canvas.drawCircle(w * .74f, h * .42f, 3.2f * dp, paint);
        }

        private void paintBehind(Canvas canvas, float w, float h) {
            new Scene(p, dp).ground(canvas, Math.round(w), Math.round(h));
            paint.setStyle(Paint.Style.FILL);
            int a = p.deco == null ? p.fill : p.d1, b = p.deco == null ? Oklch.turn(p.fill, 60) : p.d3;
            paint.setShader(new LinearGradient(0, 0, w * .5f, h, a, Oklch.mix(a, p.ground, .4), Shader.TileMode.CLAMP));
            canvas.drawCircle(w * .16f, h * .3f, h * .36f, paint);
            paint.setShader(new LinearGradient(w * .5f, 0, w, h, b, Oklch.mix(b, p.ground, .4), Shader.TileMode.CLAMP));
            canvas.drawCircle(w * .86f, h * .74f, h * .4f, paint);
            paint.setShader(null);
        }
    }
}

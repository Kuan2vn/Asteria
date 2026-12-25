package com.limelight.overlay;

import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.ClipDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.text.InputType;
import android.text.TextUtils;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.recyclerview.widget.RecyclerView;

import com.limelight.R;
import com.limelight.look.Behind;
import com.limelight.look.Block;
import com.limelight.look.Look;
import com.limelight.look.Palette;

/** The few building blocks of the panels that open on top of the stream. */
public final class Ui {
    public interface OnInt {
        void set(int value);
    }

    public interface OnBool {
        void set(boolean value);
    }

    public interface OnText {
        void set(String value);
    }

    public interface Format {
        String of(int value);
    }

    /** Colours of the chosen look. ACCENT is for words and icons, FILL for areas with ON_FILL on top. */
    public static int CARD, RAISED, TEXT, HINT, ACCENT, FILL, ON_FILL, WARNING, OFF;

    public static void useLook() {
        Palette p = Look.now;
        CARD = p.card;
        RAISED = p.raised;
        TEXT = p.text;
        HINT = p.hint;
        ACCENT = p.accent;
        FILL = p.fill;
        ON_FILL = p.onFill;
        WARNING = p.danger;
        OFF = Look.mix(p.card, p.text, p.light ? .24 : .3);
    }

    static {
        useLook();
    }

    public final Context context;
    private final float density;

    public Ui(Context context) {
        Look.load(context);
        this.context = new ContextThemeWrapper(context, Look.now.light ? android.R.style.Theme_Material_Light : android.R.style.Theme_Material);
        density = context.getResources().getDisplayMetrics().density;
    }

    /** The screen this belongs to, null when there is none. */
    public static Activity screen(Context context) {
        while (context instanceof ContextWrapper) {
            if (context instanceof Activity) return (Activity) context;
            context = ((ContextWrapper) context).getBaseContext();
        }
        return null;
    }

    public int dp(float value) {
        return Math.round(value * density);
    }

    public String string(int id) {
        return context.getString(id);
    }

    public static GradientDrawable round(int color, float radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(radius);
        return shape;
    }

    /** Ring around what a gamepad or keyboard has selected. */
    public void ring(View view, float radius) {
        if (android.os.Build.VERSION.SDK_INT < 23) return;
        GradientDrawable ring = round(0, radius);
        ring.setStroke(dp(2), ACCENT);
        android.graphics.drawable.StateListDrawable states = new android.graphics.drawable.StateListDrawable();
        states.addState(new int[]{android.R.attr.state_focused}, ring);
        states.addState(new int[0], new android.graphics.drawable.ColorDrawable(0));
        view.setForeground(states);
    }

    public LinearLayout column() {
        LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        return column;
    }

    public LinearLayout row() {
        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        return row;
    }

    public TextView text(String text, float size, int color) {
        TextView view = new TextView(context);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(color);
        return view;
    }

    public TextView heading(String text) {
        TextView view = text(text, 12.5f, ACCENT);
        view.setPadding(0, dp(12), 0, dp(4));
        return view;
    }

    public TextView note(String text) {
        TextView view = text(text, 12.5f, HINT);
        view.setPadding(0, dp(2), 0, dp(6));
        return view;
    }

    /** Pill with an optional icon. */
    public TextView button(int icon, String text, boolean strong, Runnable action) {
        int color = strong ? ON_FILL : TEXT;
        TextView view = text(text, 14, color);
        view.setGravity(Gravity.CENTER);
        view.setSingleLine();
        view.setEllipsize(TextUtils.TruncateAt.END);
        view.setPadding(dp(14), 0, dp(14), 0);
        view.setMinHeight(dp(38));
        view.setBackground(Block.pressable(view, Block.TILE, 19, strong ? FILL : 0));
        ring(view, dp(19));
        if (icon != 0) {
            Drawable drawable = icon(icon, color);
            drawable.setBounds(0, 0, dp(18), dp(18));
            view.setCompoundDrawables(drawable, null, null, null);
            view.setCompoundDrawablePadding(dp(text.isEmpty() ? 0 : 8));
            // Keeps the icon next to the text when the button is wider than both
            view.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
                int free = Math.round(r - l - view.getPaint().measureText(text) - dp(18) - view.getCompoundDrawablePadding());
                int side = Math.max(dp(14), free / 2);
                if (r - l != or - ol && side != v.getPaddingLeft()) v.post(() -> v.setPadding(side, 0, side, 0));
            });
        }
        view.setOnClickListener(v -> action.run());
        return view;
    }

    public Drawable icon(int icon, int color) {
        Drawable drawable = androidx.core.content.ContextCompat.getDrawable(context, icon).mutate();
        drawable.setTint(color);
        return drawable;
    }

    public ImageView iconButton(int icon, String description, int color, Runnable action) {
        ImageView view = new ImageView(context);
        view.setImageDrawable(icon(icon, color));
        view.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        view.setContentDescription(description);
        view.setBackground(Block.touch(view, 40));
        ring(view, dp(40));
        view.setOnClickListener(v -> action.run());
        return view;
    }

    /** Full-width entry of a list. */
    public View entry(int icon, String title, String hint, int color, Runnable action) {
        LinearLayout row = row();
        row.setMinimumHeight(dp(46));
        row.setPadding(dp(4), dp(5), dp(4), dp(5));
        row.setBackground(Block.touch(row, 12));
        ring(row, dp(12));
        if (icon != 0) {
            ImageView image = new ImageView(context);
            image.setImageDrawable(icon(icon, color == TEXT ? HINT : color));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(22), dp(22));
            params.setMargins(dp(4), 0, dp(14), 0);
            row.addView(image, params);
        }
        LinearLayout words = column();
        words.addView(text(title, 15, color));
        if (hint != null) words.addView(text(hint, 12.5f, HINT));
        row.addView(words, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        row.setOnClickListener(v -> action.run());
        return row;
    }

    /** Square switch with an icon, for what is used most. */
    public View tile(int icon, String title, boolean on, Runnable action) {
        int color = on ? ON_FILL : TEXT;
        LinearLayout tile = column();
        tile.setGravity(Gravity.CENTER);
        tile.setPadding(dp(4), dp(8), dp(4), dp(7));
        tile.setBackground(Block.pressable(tile, Block.TILE, -1, on ? FILL : 0));
        ring(tile, dp(Block.corner(Block.TILE)));
        ImageView image = new ImageView(context);
        image.setImageDrawable(icon(icon, on ? ON_FILL : ACCENT));
        tile.addView(image, new LinearLayout.LayoutParams(dp(24), dp(24)));
        TextView name = text(title, 12.5f, color);
        name.setGravity(Gravity.CENTER);
        name.setMaxLines(2);
        name.setPadding(0, dp(4), 0, 0);
        tile.addView(name);
        tile.setOnClickListener(v -> action.run());
        tile.setContentDescription(title);
        return tile;
    }

    public View toggle(String title, String hint, boolean on, OnBool change) {
        return toggle(0, title, hint, on, change);
    }

    public View toggle(int icon, String title, String hint, boolean on, OnBool change) {
        LinearLayout row = (LinearLayout) entry(icon, title, hint, TEXT, () -> {
        });
        Toggle toggle = new Toggle(context, on);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(44), dp(26));
        params.leftMargin = dp(12);
        row.addView(toggle, params);
        row.setOnClickListener(v -> {
            toggle.set(!toggle.on);
            change.set(toggle.on);
        });
        return row;
    }

    /** Only shows a state, the row around it is what gets touched. */
    public static final class Toggle extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF box = new RectF();
        private float place;
        boolean on;

        public Toggle(Context context, boolean on) {
            super(context);
            this.on = on;
            place = on ? 1 : 0;
        }

        /** Without a movement, for a row that is used again for something else. */
        public void put(boolean on) {
            this.on = on;
            place = on ? 1 : 0;
            invalidate();
        }

        public void set(boolean on) {
            if (this.on == on) return;
            this.on = on;
            ValueAnimator slide = ValueAnimator.ofFloat(place, on ? 1 : 0);
            slide.setDuration(160);
            slide.addUpdateListener(a -> {
                place = (float) a.getAnimatedValue();
                invalidate();
            });
            slide.start();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float h = getHeight(), w = getWidth(), r = h / 2;
            float alpha = isEnabled() ? 1 : .4f;
            box.set(0, 0, w, h);
            paint.setColor(Look.alpha(Look.mix(OFF, FILL, place), alpha));
            canvas.drawRoundRect(box, r, r, paint);
            paint.setColor(Look.alpha(Look.mix(Look.now.light ? 0xFFFFFFFF : TEXT, ON_FILL, place), alpha));
            canvas.drawCircle(r + (w - h) * place, r, r * (.62f + .1f * place), paint);
        }
    }

    /** The last callback runs when the finger is lifted, for work too slow to do on the way. */
    public View slider(String title, int min, int max, int step, int value, Format format, OnInt change, Runnable done) {
        LinearLayout column = column();
        column.setPadding(dp(4), dp(6), dp(4), dp(2));
        LinearLayout top = row();
        top.addView(text(title, 15, TEXT), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView shown = text(format.of(value), 14, HINT);
        top.addView(shown);
        column.addView(top);
        SeekBar bar = bar();
        bar.setMax((max - min) / step);
        bar.setProgress(Math.round((value - min) / (float) step));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser) return;
                int now = min + progress * step;
                shown.setText(format.of(now));
                change.set(now);
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                if (done != null) done.run();
            }
        });
        column.addView(bar);
        return column;
    }

    /** A slim slider in the colours of the look. */
    public SeekBar bar() {
        SeekBar bar = new SeekBar(context);
        GradientDrawable track = round(OFF, dp(2)), done = round(FILL, dp(2)), thumb = round(FILL, dp(9));
        track.setSize(dp(4), dp(4));
        done.setSize(dp(4), dp(4));
        thumb.setSize(dp(18), dp(18));
        thumb.setStroke(dp(2.5f), CARD);
        LayerDrawable layers = new LayerDrawable(new Drawable[]{track, new ClipDrawable(done, Gravity.START, ClipDrawable.HORIZONTAL)});
        layers.setId(0, android.R.id.background);
        layers.setId(1, android.R.id.progress);
        if (Build.VERSION.SDK_INT >= 23) {
            for (int i = 0; i < 2; i++) {
                layers.setLayerHeight(i, dp(4));
                layers.setLayerGravity(i, Gravity.CENTER_VERTICAL | Gravity.FILL_HORIZONTAL);
            }
        }
        bar.setProgressDrawable(layers);
        bar.setThumb(thumb);
        bar.setThumbOffset(dp(9));
        bar.setSplitTrack(false);
        bar.setBackground(null);
        bar.setPadding(dp(10), dp(8), dp(10), dp(8));
        return bar;
    }

    /** One choice out of a few, side by side. */
    public View choices(String[] names, int selected, OnInt pick) {
        LinearLayout row = row();
        TextView[] views = new TextView[names.length];
        for (int i = 0; i < names.length; i++) {
            int index = i;
            views[i] = button(0, names[i], i == selected, () -> {
                for (int k = 0; k < views.length; k++) {
                    views[k].setBackground(Block.pressable(views[k], Block.TILE, 19, k == index ? FILL : 0));
                    views[k].setTextColor(k == index ? ON_FILL : TEXT);
                }
                pick.set(index);
            });
            LinearLayout.LayoutParams params = wrap();
            params.setMargins(0, dp(4), dp(8), dp(4));
            row.addView(views[i], params);
        }
        return sideways(row);
    }

    public View sideways(View content) {
        HorizontalScrollView scroll = new HorizontalScrollView(context);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.addView(content);
        return scroll;
    }

    public static LinearLayout.LayoutParams wrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    LinearLayout.LayoutParams spaced(int left, int top, int right, int bottom) {
        LinearLayout.LayoutParams params = wrap();
        params.setMargins(dp(left), dp(top), dp(right), dp(bottom));
        return params;
    }

    /**
     * Shows a window with a title, scrolling content and buttons that stay in place.
     *
     * @param action next to the title, may be null
     */
    public AlertDialog card(Activity screen, String title, View action, View content, View footer, int widthDp) {
        LinearLayout card = column();
        card.setBackground(new Block(card, Block.FLOAT, -1, 0));
        Behind.under(card, screen);
        LinearLayout top = row();
        top.setPadding(dp(20), dp(10), dp(16), dp(4));
        top.setMinimumHeight(dp(title.isEmpty() ? 14 : 50));
        if (!title.isEmpty()) {
            TextView name = text(title, 18, TEXT);
            name.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            top.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        }
        if (action != null) top.addView(action);
        card.addView(top);
        content.setPadding(dp(16), 0, dp(16), dp(12));
        View body = content;
        // A list scrolls by itself
        if (!(content instanceof RecyclerView)) {
            ScrollView scroll = new ScrollView(context);
            scroll.setVerticalScrollBarEnabled(false);
            // Shows that there is more
            scroll.setVerticalFadingEdgeEnabled(true);
            scroll.setFadingEdgeLength(dp(22));
            scroll.addView(content);
            body = scroll;
        }
        card.addView(body, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        if (footer != null) {
            footer.setPadding(dp(16), dp(8), dp(16), dp(12));
            card.addView(footer);
        }
        FrameLayout frame = new FrameLayout(context);
        // Room for the shadow of the card
        frame.setPadding(dp(14), dp(8), dp(14), dp(18));
        frame.setClipToPadding(false);
        frame.addView(card);

        AlertDialog dialog = new AlertDialog.Builder(context).setView(frame).create();
        dialog.setCanceledOnTouchOutside(true);
        Window window = dialog.getWindow();
        View behind = screen.getWindow().getDecorView();
        if (window != null) {
            // Without focus at first, the bars of the system stay hidden
            window.addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
            window.getDecorView().setSystemUiVisibility(behind.getSystemUiVisibility());
        }
        dialog.show();
        if (window != null) {
            window.clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
            // The card brings its own background and width
            window.setBackgroundDrawable(new ColorDrawable(0));
            window.setDimAmount(Look.kind() == Block.GLASS ? .28f : .4f);
            int room = behind.getWidth() > 0 ? behind.getWidth() : context.getResources().getDisplayMetrics().widthPixels;
            window.setLayout(Math.min(dp(widthDp + 28), room), ViewGroup.LayoutParams.WRAP_CONTENT);
            window.setGravity(Gravity.CENTER);
        }
        return dialog;
    }

    /** Asked in a window of its own, so the keys typed there never reach the PC. */
    public void askText(String title, String value, String hint, OnText done) {
        askText(title, null, value, hint, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES, done);
    }

    public void askText(String title, String note, String value, String hint, int inputType, OnText done) {
        EditText input = field(value, hint);
        input.setInputType(inputType);
        LinearLayout content = column();
        if (note != null) content.addView(note(note));
        LinearLayout.LayoutParams wide = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        wide.setMargins(dp(4), dp(4), dp(4), dp(4));
        content.addView(input, wide);
        AlertDialog dialog = question(title, content, string(android.R.string.ok), () -> done.set(input.getText().toString().trim()));
        input.setOnEditorActionListener((view, action, event) -> {
            if (event != null && event.getAction() != android.view.KeyEvent.ACTION_DOWN) return true;
            dialog.dismiss();
            done.set(input.getText().toString().trim());
            return true;
        });
        input.requestFocus();
        if (dialog.getWindow() != null) dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
    }

    /** Text field in the colours of the look. */
    public EditText field(String value, String hint) {
        EditText input = new EditText(context);
        input.setText(value);
        input.setHint(hint);
        input.setTextSize(15);
        input.setTextColor(TEXT);
        input.setHintTextColor(HINT);
        input.setHighlightColor(Look.alpha(FILL, .35));
        input.setSelectAllOnFocus(true);
        input.setSingleLine();
        GradientDrawable box = round(Look.now.field, dp(12));
        box.setStroke(dp(1), Look.now.line);
        input.setBackground(box);
        input.setPadding(dp(14), dp(10), dp(14), dp(10));
        if (Build.VERSION.SDK_INT >= 29) input.setTextCursorDrawable(cursor());
        return input;
    }

    private Drawable cursor() {
        GradientDrawable line = round(ACCENT, dp(1));
        line.setSize(dp(2), dp(20));
        return line;
    }

    public void confirm(String question, String yes, Runnable action) {
        LinearLayout content = column();
        TextView words = text(question, 14.5f, Look.now.text2);
        words.setPadding(dp(4), dp(2), dp(4), dp(6));
        content.addView(words);
        question("", content, yes, action);
    }

    private AlertDialog question(String title, View content, String yes, Runnable action) {
        AlertDialog[] dialog = new AlertDialog[1];
        LinearLayout footer = row();
        LinearLayout.LayoutParams half = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        half.rightMargin = dp(10);
        footer.addView(button(0, string(android.R.string.cancel), false, () -> dialog[0].dismiss()), half);
        footer.addView(button(0, yes, true, () -> {
            dialog[0].dismiss();
            action.run();
        }), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        dialog[0] = card(screen(context), title, null, content, footer, 400);
        return dialog[0];
    }

    /** One line of a list to pick from. */
    public View option(String name, boolean on, Runnable action) {
        LinearLayout row = (LinearLayout) entry(0, name, null, on ? Look.now.onChosen : TEXT, action);
        row.setPadding(dp(14), dp(5), dp(12), dp(5));
        if (on) {
            row.setBackground(new RippleDrawable(ColorStateList.valueOf(Look.alpha(FILL, .25)), round(Look.now.chosen, dp(12)), null));
            ImageView check = new ImageView(context);
            check.setImageDrawable(icon(R.drawable.ic_ov_check, Look.now.onChosen));
            row.addView(check, new LinearLayout.LayoutParams(dp(20), dp(20)));
            row.setContentDescription(name + ", " + string(R.string.look_chosen));
        }
        return row;
    }

    /** Pick one out of a list. */
    public AlertDialog pick(String title, String note, CharSequence[] names, int selected, OnInt picked) {
        AlertDialog[] dialog = new AlertDialog[1];
        LinearLayout list = column();
        if (note != null && !note.isEmpty()) list.addView(note(note));
        View[] rows = new View[names.length];
        for (int i = 0; i < names.length; i++) {
            int index = i;
            rows[i] = option(names[i].toString(), i == selected, () -> {
                dialog[0].dismiss();
                picked.set(index);
            });
            list.addView(rows[i]);
        }
        dialog[0] = card(screen(context), title, null, list, null, 440);
        if (selected >= 0 && selected < rows.length) {
            rows[selected].post(() -> {
                // Long lists open where the current choice is
                View scroll = (View) list.getParent();
                scroll.scrollTo(0, Math.max(0, rows[selected].getTop() - scroll.getHeight() / 2));
                if (!rows[selected].isInTouchMode()) rows[selected].requestFocus();
            });
        }
        return dialog[0];
    }

    /** Wraps its children onto as many lines as needed. */
    @SuppressLint("ViewConstructor")
    public static final class Flow extends ViewGroup {
        private final int gap;

        public Flow(Context context, int gap) {
            super(context);
            this.gap = gap;
        }

        @Override
        protected void onMeasure(int widthSpec, int heightSpec) {
            int width = MeasureSpec.getSize(widthSpec);
            measureChildren(MeasureSpec.makeMeasureSpec(width, MeasureSpec.AT_MOST),
                    MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
            setMeasuredDimension(width, arrange(width, false));
        }

        @Override
        protected void onLayout(boolean changed, int l, int t, int r, int b) {
            arrange(r - l, true);
        }

        private int arrange(int width, boolean place) {
            int x = 0, y = 0, line = 0;
            for (int i = 0; i < getChildCount(); i++) {
                View child = getChildAt(i);
                int w = child.getMeasuredWidth(), h = child.getMeasuredHeight();
                if (x > 0 && x + w > width) {
                    x = 0;
                    y += line + gap;
                    line = 0;
                }
                if (place) child.layout(x, y, x + w, y + h);
                x += w + gap;
                line = Math.max(line, h);
            }
            return y + line;
        }
    }
}

package com.limelight.overlay;

import static com.limelight.overlay.InputCodes.*;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;

import androidx.core.content.ContextCompat;

import com.limelight.R;
import com.limelight.look.Look;
import com.limelight.look.Palette;

/** Looks of the on-screen controls. Everything is drawn, so it stays sharp at any size. */
final class OverlayTheme {
    static final String DEFAULT = "glass";
    /** Takes its colours from the look of the app. */
    private static final String APP = "app";

    // How the A, B, X and Y buttons stand out
    private static final int PLAIN = 0, LETTERS = 1, SYMBOLS = 2, FILLED = 3, ARCADE = 4;

    final String id;
    final int name;
    private final int top, bottom, pressed, stroke, text, textPressed;
    private final float strokeMm;
    /** 0 for square corners, 1 for fully round. */
    private final float roundness;
    private final int faces;
    /** Dark labels need more of the bright body behind them, or they vanish on a dark picture. */
    private final float body;
    private boolean glow, bevel, pictures;

    private OverlayTheme(String id, int name, int top, int bottom, int pressed, int stroke, float strokeMm,
                         int text, int textPressed, float roundness, int faces) {
        this.id = id;
        this.name = name;
        this.top = top;
        this.bottom = bottom;
        this.pressed = pressed;
        this.stroke = stroke;
        this.strokeMm = strokeMm;
        this.text = text;
        this.textPressed = textPressed;
        this.roundness = roundness;
        this.faces = faces;
        body = Color.green(text) < 0x80 ? 1.25f : 1;
    }

    static final OverlayTheme[] ALL = {
            new OverlayTheme("glass", R.string.ov_theme_glass, 0xFF566173, 0xFF12161D, 0xFFE9EEF7, 0xE6FFFFFF, 0.18f,
                    0xFFFFFFFF, 0xFF12161D, 0.55f, PLAIN),
            new OverlayTheme("outline", R.string.ov_theme_outline, 0, 0, 0xB3FFFFFF, 0xFFFFFFFF, 0.28f,
                    0xFFFFFFFF, 0xFF101010, 0.45f, PLAIN),
            new OverlayTheme("solid", R.string.ov_theme_solid, 0xFF252A33, 0xFF252A33, 0xFF7A8CFF, 0, 0,
                    0xFFFFFFFF, 0xFFFFFFFF, 0.4f, PLAIN),
            new OverlayTheme("light", R.string.ov_theme_light, 0xFFFFFFFF, 0xFFDDE2EA, 0xFF5B8DEF, 0x66000000, 0.12f,
                    0xFF1B2027, 0xFFFFFFFF, 0.55f, PLAIN),
            new OverlayTheme("xbox", R.string.ov_theme_xbox, 0xFF2B2B2B, 0xFF141414, 0xFFF2F2F2, 0x80FFFFFF, 0.14f,
                    0xFFFFFFFF, 0xFF141414, 0.5f, LETTERS),
            new OverlayTheme("playstation", R.string.ov_theme_playstation, 0xFF27304A, 0xFF111728, 0xFFDCE6FF, 0x808FA6D9, 0.16f,
                    0xFFFFFFFF, 0xFF111728, 0.7f, SYMBOLS),
            new OverlayTheme("retro", R.string.ov_theme_retro, 0xFFC9C5D2, 0xFF8E8A9C, 0xFF5D5A6B, 0xFF4A4758, 0.2f,
                    0xFF2E2B3A, 0xFFFFFFFF, 0.35f, FILLED).bevel(),
            new OverlayTheme("neon", R.string.ov_theme_neon, 0xFF0B1220, 0xFF0B1220, 0xFFFF3DAE, 0xFF22E6FF, 0.3f,
                    0xFFB8F8FF, 0xFFFFFFFF, 0.6f, PLAIN).glow(),
            new OverlayTheme("artemis", R.string.ov_theme_artemis, 0xFF3A3A3A, 0xFF3A3A3A, 0xFFBDBDBD, 0x99FFFFFF, 0.15f,
                    0xFFFFFFFF, 0xFF202020, 0.4f, PLAIN).pictures(),
            new OverlayTheme("psp", R.string.ov_theme_psp, 0x4D1A1D24, 0x4D1A1D24, 0xCCFFFFFF, 0xF2FFFFFF, 0.2f,
                    0xFFFFFFFF, 0xFF16181D, 0.8f, SYMBOLS),
            new OverlayTheme("arcade", R.string.ov_theme_arcade, 0xFF4A4F5C, 0xFF20232B, 0xFFFFFFFF, 0xFF0E1014, 0.35f,
                    0xFFFFFFFF, 0xFF16181D, 0.5f, ARCADE).bevel(),
            app(),
    };

    private static OverlayTheme app() {
        Palette p = Look.now;
        int solid = 0xFF000000;
        return new OverlayTheme(APP, R.string.ov_theme_app, Look.mix(p.raised | solid, p.accent | solid, 0.12), p.card | solid, p.fill | solid,
                Look.alpha(p.accent, 0.9), 0.18f, p.text | solid, p.onFill | solid, 0.55f, PLAIN);
    }

    private OverlayTheme glow() {
        glow = true;
        return this;
    }

    private OverlayTheme bevel() {
        bevel = true;
        return this;
    }

    private OverlayTheme pictures() {
        pictures = true;
        return this;
    }

    static OverlayTheme find(String id) {
        for (OverlayTheme theme : ALL) {
            if (theme.id.equals(id)) return id.equals(APP) ? app() : theme;
        }
        return ALL[0];
    }

    // The drawing below runs on the main thread only, so the tools can be shared
    private static final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final RectF rect = new RectF();
    private static final Path path = new Path(), edge = new Path(), outline = new Path();

    /** Fills fade first, outlines later and labels last, so faint buttons stay readable. */
    static int fade(int color, int opacity, float strength) {
        if (opacity <= 0) return 0;
        float amount = Math.min(1, opacity / 100f * strength + (strength > 1 ? 0.12f : 0));
        return color & 0xFFFFFF | Math.round((color >>> 24) * amount) << 24;
    }

    int fillColor(int opacity, boolean down) {
        return fade(down ? pressed : (bottom >>> 24) == 0 ? 0x33000000 : bottom, opacity, down ? 1.4f : body);
    }

    int textColor(int opacity, boolean down) {
        return fade(down ? textPressed : text, opacity, 1.7f);
    }

    int strokeColor(int opacity) {
        return fade(stroke, opacity, 1.2f);
    }

    float corner(float width, float height) {
        return Math.min(width, height) / 2 * roundness;
    }

    private static int faceColor(int style, int code) {
        switch (code) {
            case PAD_A: return style == SYMBOLS ? 0xFF8DB4F5 : style == FILLED ? 0xFFC8414F : style == ARCADE ? 0xFF2FA84F : 0xFF6CC24A;
            case PAD_B: return style == SYMBOLS ? 0xFFFF7A78 : style == FILLED ? 0xFFE0B13C : style == ARCADE ? 0xFFD93A3A : 0xFFF0524F;
            case PAD_X: return style == SYMBOLS ? 0xFFF08CC8 : style == FILLED ? 0xFF4A6FC4 : style == ARCADE ? 0xFF2F7BE0 : 0xFF4FA3F7;
            case PAD_Y: return style == SYMBOLS ? 0xFF5FD6A8 : style == FILLED ? 0xFF4FA05E : style == ARCADE ? 0xFFE5A81C : 0xFFFFC83D;
            case PAD_LB: return 0xFF1BA3A3;
            case PAD_RB: return 0xFFE8742A;
            case PAD_LT: return 0xFFC5508F;
            default: return 0xFF7A4FD0;
        }
    }

    /** Whether the button has a colour of its own in this theme. */
    private boolean isColored(int code) {
        return faces != PLAIN && ButtonShape.isFace(code) || faces == ARCADE && code >= PAD_A && code <= PAD_RT;
    }

    void drawButton(Canvas canvas, Context context, Mm mm, float width, float height, int code, String label,
                    boolean down, int opacity) {
        drawButton(canvas, context, mm, width, height, code, label, down, opacity, ButtonShape.of("", "", code, width, height), false, false);
    }

    /** The shape is one of {@link ButtonShape}, and right for a button of the right hand. Small arrows show that it can be pulled. */
    void drawButton(Canvas canvas, Context context, Mm mm, float width, float height, int code, String label,
                    boolean down, int opacity, String shape, boolean right, boolean arrows) {
        boolean round = shape.equals(ButtonShape.ROUND);
        if (pictures && (round || shape.equals(ButtonShape.SOFT) || shape.equals(ButtonShape.SHOULDER)) &&
                drawPicture(canvas, context, width, height, code, down, opacity)) {
            return;
        }
        if (shape.equals(ButtonShape.HIDDEN) && !down) return;
        float line = strokeMm * mm.x, inset = line / 2 + (glow ? 0.9f * mm.x : 0.15f * mm.x);
        rect.set(inset, inset, width - inset, height - inset);
        ButtonShape.fit(shape, rect);
        ButtonShape.outline(outline, shape, rect, corner(rect.width(), rect.height()), right);
        boolean colored = isColored(code), filled = colored && (faces == FILLED || faces == ARCADE);
        int own = colored ? faceColor(faces, code) : 0;

        drawShape(canvas, mm, line, down, opacity, filled ? own : 0);

        int color = down ? textPressed : filled ? 0xFFFFFFFF : colored ? own : text;
        color = fade(color, opacity, 1.7f);
        if (arrows) drawArrows(canvas, rect, fade(color, 100, 0.55f));
        if (colored && faces == SYMBOLS) {
            drawSymbol(canvas, code, width / 2, height / 2, Math.min(rect.width(), rect.height()) * 0.21f, color, mm.x * 0.42f);
            return;
        }
        int icon = label.isEmpty() ? InputCodes.icon(code) : 0;
        if (icon != 0) {
            drawIcon(canvas, context, icon, rect, 0.52f, color);
        } else {
            String shown = !label.isEmpty() ? label : faces == SYMBOLS ? sonyName(context, code) : InputCodes.label(context, code);
            drawLabel(canvas, shown, rect, color, round ? shown.length() > 1 ? 0.38f : 0.46f : 0.42f);
        }
    }

    /** What the other gestures press, in small: the four directions, the long press, and beyond the rim of a stick. */
    void drawMore(Canvas canvas, Context context, float width, float height, OverlayItem item, boolean down, int opacity) {
        if (item.more.isEmpty() || item.type.equals(OverlayItem.DPAD)) return;
        float half = Math.min(width, height) / 2, x = width / 2, y = height / 2;
        if (item.type.equals(OverlayItem.STICK)) {
            drawSmall(canvas, context, item.more.get(OverlayItem.RIM), x, y - half * 0.76f, half * 0.26f, down, opacity);
            return;
        }
        boolean ways = item.drag.equals(OverlayItem.WAYS);
        for (int i = 0; ways && i < 4; i++) {
            float away = half * 0.66f;
            drawSmall(canvas, context, item.more.get(OverlayItem.WAY[i]), x + (i == 2 ? -away : i == 3 ? away : 0),
                    y + (i == 0 ? -away : i == 1 ? away : 0), half * 0.36f, down, opacity);
        }
        if (!ways || !item.more.containsKey(OverlayItem.WAY[1])) {
            drawSmall(canvas, context, item.more.get(OverlayItem.HOLD), x, y + half * 0.62f, half * 0.32f, down, opacity);
        }
    }

    private void drawSmall(Canvas canvas, Context context, OverlayItem action, float x, float y, float size, boolean down, int opacity) {
        if (action == null) return;
        int code = action.singleCode();
        boolean colored = isColored(code);
        int color = fade(down ? textPressed : colored ? faceColor(faces, code) : text, opacity, 1.6f);
        if (colored && faces == SYMBOLS) {
            drawSymbol(canvas, code, x, y, size * 0.32f, color, size * 0.12f);
            return;
        }
        RectF area = new RectF(x - size, y - size / 2, x + size, y + size / 2);
        drawLabel(canvas, code != 0 && faces == SYMBOLS && action.label.isEmpty() ? sonyName(context, code) : action.title(context), area, color, 0.92f);
    }

    /** One small triangle on each side, pointing out. */
    private static void drawArrows(Canvas canvas, RectF area, int color) {
        paint.reset();
        paint.setAntiAlias(true);
        paint.setColor(color);
        float half = Math.min(area.width(), area.height()) / 2, a = half * 0.11f, away = half * 0.78f;
        for (int i = 0; i < 4; i++) {
            float dx = i == 2 ? -1 : i == 3 ? 1 : 0, dy = i == 0 ? -1 : i == 1 ? 1 : 0;
            drawTriangle(canvas, area.centerX() + dx * away, area.centerY() + dy * away, dx, dy, a);
        }
    }

    private static void drawTriangle(Canvas canvas, float x, float y, float dx, float dy, float a) {
        path.reset();
        path.moveTo(x + dx * a, y + dy * a);
        path.lineTo(x - dx * a * 0.6f + dy * a, y - dy * a * 0.6f + dx * a);
        path.lineTo(x - dx * a * 0.6f - dy * a, y - dy * a * 0.6f - dx * a);
        path.close();
        canvas.drawPath(path, paint);
    }

    /**
     * A key of the keyboard. Flat, with keys that type characters lighter than the others, so the eye finds the letters.
     *
     * @param corner what Shift or a pull down types, or null
     * @param side   -1 or 1 to write at the left or right end instead of in the middle
     */
    void drawKey(Canvas canvas, Context context, Mm mm, RectF area, float gap, int code, String label, String corner, boolean command,
                 int side, boolean down, boolean locked, int opacity, int ink) {
        rect.set(area.left + gap, area.top + gap, area.right - gap, area.bottom - gap);
        float high = rect.height(), wide = rect.width();
        float round = Math.min(Math.min(high, wide) * 0.42f * roundness, 1.7f * mm.x);
        paint.reset();
        paint.setAntiAlias(true);
        boolean clear = (bottom >>> 24) < 0x80;
        int back = clear ? command ? 0x66000000 : 0x38000000 : command ? Look.mix(Look.mix(bottom, top, 0.2), 0xFF000000, dark() ? 0.18 : 0.1) :
                Look.mix(bottom, top, dark() ? 0.62 : 0.8);
        // Enter is the one to find without looking
        if (code == 0x0D && !clear) back = Look.mix(back, pressed, 0.3);
        // Nothing lies behind such keys. Like subtitles, light letters with a dark rim can be read on any picture
        boolean bare = ink > opacity && !down;
        halo = bare ? 0xD9000000 : 0;
        if (bare && !dark()) back = command ? 0xFF14171D : code == 0x0D ? 0xFF4A505C : 0xFF2B303A;
        if (!clear && opacity >= 90) {
            // The edge of a real key, seen from above
            float deep = Math.min(0.32f * mm.y, high * 0.05f);
            paint.setColor(fade(Look.mix(back, 0xFF000000, 0.5), opacity, body));
            canvas.drawRoundRect(rect, round, round, paint);
            rect.bottom -= deep;
        }
        paint.setColor(down ? fade(pressed, opacity, 1.4f) : fade(back, opacity, body));
        canvas.drawRoundRect(rect, round, round, paint);
        if (clear || glow || bare) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.min(clear || glow ? strokeMm : 0.16f, 0.16f) * mm.x);
            paint.setColor(bare ? 0x59FFFFFF : fade(stroke, opacity, command ? 0.7f : 1.1f));
            canvas.drawRoundRect(rect, round, round, paint);
        }
        int color = bare && !dark() ? fade(0xFFFFFFFF, ink, 1.7f) : textColor(ink, down), faint = fade(color, 100, 0.62f);
        if (code == 0x08 || code == VK_LWIN || code == APP_DISPLAY) {
            float shift = side * Math.max(0, wide - high * 0.95f) / 2;
            rect.offset(shift, 0);
            drawIcon(canvas, context, code == 0x08 ? R.drawable.ic_ov_backspace : InputCodes.icon(code), rect, 0.44f, color);
            rect.offset(-shift, 0);
        } else if (command) {
            boolean arrow = label.length() == 1;
            float size = Math.min(high * (arrow ? 0.46f : high < 7 * mm.y ? 0.34f : 0.26f), 3.4f * mm.y);
            write(canvas, label, side, rect.centerX(), rect.centerY(), size, Math.min(high * 0.24f, wide * 0.16f), arrow || down ? color : fade(color, 100, 0.88f));
        } else if (!label.isEmpty()) {
            boolean letter = Character.isLetter(label.charAt(0));
            boolean two = corner != null && !letter && high > 4 * mm.y;
            float size = Math.min(Math.min(high * (two ? 0.38f : 0.44f), wide * 0.56f), 6.5f * mm.y);
            write(canvas, label, 0, rect.centerX(), rect.centerY() + (two ? high * 0.16f : 0), size, 0, color);
            // The sign above its digit as on real keys, the one of a letter out of the way
            if (two) write(canvas, corner, 0, rect.centerX(), rect.centerY() - high * 0.24f, size * 0.72f, 0, faint);
            else if (corner != null && high > 5 * mm.y) write(canvas, corner, 0, rect.right - wide * 0.17f, rect.top + high * 0.2f, size * 0.55f, 0, faint);
            if (label.equals("F") || label.equals("J")) {
                // To be found by the eye, as the bump is by the finger
                float half = wide * 0.1f, y = rect.bottom - high * 0.13f, thick = Math.max(1, 0.22f * mm.y);
                paint.reset();
                paint.setAntiAlias(true);
                paint.setColor(faint);
                canvas.drawRoundRect(rect.centerX() - half, y - thick / 2, rect.centerX() + half, y + thick / 2, thick, thick, paint);
            }
        }
        halo = 0;
        if (locked) {
            paint.reset();
            paint.setAntiAlias(true);
            paint.setColor(color);
            canvas.drawCircle(rect.right - 1.2f * mm.x, rect.top + 1.2f * mm.y, 0.5f * mm.x, paint);
        }
    }

    /** Light text means a dark theme. */
    private boolean dark() {
        return Color.green(text) >= 0x80;
    }

    /** Colour around the letters where they are written on the picture itself. 0 for none. */
    private static int halo;

    /** Around the point, or from the left or right edge of the shared rect. Smaller where the key is too narrow. */
    private static void write(Canvas canvas, String label, int side, float x, float y, float size, float margin, int color) {
        paint.reset();
        paint.setAntiAlias(true);
        paint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        paint.setColor(color);
        paint.setTextSize(size);
        if (halo != 0) paint.setShadowLayer(size * 0.14f, 0, 0, halo);
        float room = rect.width() - 2 * Math.min(margin, rect.width() * 0.1f), wide = paint.measureText(label);
        if (wide > room) paint.setTextSize(size * room / wide);
        paint.setTextAlign(side < 0 ? Paint.Align.LEFT : side > 0 ? Paint.Align.RIGHT : Paint.Align.CENTER);
        canvas.drawText(label, side < 0 ? rect.left + margin : side > 0 ? rect.right - margin : x, y - (paint.ascent() + paint.descent()) / 2, paint);
    }

    /** Backdrop of a floating window. */
    int panelColor(int opacity) {
        int base = (bottom >>> 24) == 0 ? 0xFF101215 : bottom;
        float light = (0.3f * Color.red(base) + 0.6f * Color.green(base) + 0.1f * Color.blue(base)) / 255;
        int back = light > 0.5f ? 0xFFB9BEC8 : 0xFF0B0D11;
        return fade(back, opacity, 0.85f);
    }

    /** Draws the shared outline, which fills the shared rect. */
    private void drawShape(Canvas canvas, Mm mm, float line, boolean down, int opacity, int fill) {
        paint.reset();
        paint.setAntiAlias(true);
        paint.setStyle(Paint.Style.FILL);
        if (bevel && !down) {
            // Only the edge below the button, so the shade does not darken a see-through body
            paint.setColor(fade(faces == ARCADE ? 0xFF0A0B0E : 0xFF2E2B3A, opacity, 1.2f));
            outline.offset(0, 0.35f * mm.y, edge);
            edge.op(outline, Path.Op.DIFFERENCE);
            canvas.drawPath(edge, paint);
        }
        int from = fill != 0 ? lighten(fill) : top, to = fill != 0 ? fill : bottom;
        boolean shiny = !down && from != to;
        if (down) {
            paint.setColor(fade(pressed, opacity, 1.4f));
        } else if ((to >>> 24) == 0) {
            // Outlines keep a hint of shade, or white lines vanish on a white picture
            paint.setColor(fade(0x40000000, opacity, 1.2f));
        } else if (from == to) {
            paint.setColor(fade(to, opacity, body));
        } else {
            paint.setShader(new LinearGradient(0, rect.top, 0, rect.bottom, fade(from, opacity, body), fade(to, opacity, body),
                    Shader.TileMode.CLAMP));
        }
        canvas.drawPath(outline, paint);
        if (shiny) {
            // Light from above
            paint.setShader(new LinearGradient(0, rect.top, 0, rect.top + rect.height() * 0.55f, fade(0x40FFFFFF, opacity, 1.2f), 0x00FFFFFF,
                    Shader.TileMode.CLAMP));
            canvas.drawPath(outline, paint);
        }
        paint.setShader(null);
        if (line > 0) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(line);
            int color = down && glow ? pressed : stroke;
            if (glow) {
                // A soft halo out of a few wide faint lines works on every device
                for (int i = 3; i > 0; i--) {
                    paint.setStrokeWidth(line + i * 0.45f * mm.x);
                    paint.setColor(fade(color & 0xFFFFFF | 0x2C000000, opacity, 1.4f));
                    canvas.drawPath(outline, paint);
                }
                paint.setStrokeWidth(line);
            }
            color = fade(color, opacity, 1.2f);
            paint.setColor(color);
            if (shiny && !bevel) {
                paint.setShader(new LinearGradient(0, rect.top, 0, rect.bottom, color, fade(color, 45, 1), Shader.TileMode.CLAMP));
            }
            canvas.drawPath(outline, paint);
            paint.setShader(null);
        }
    }

    private static int lighten(int color) {
        return Color.rgb(Math.min(255, Color.red(color) + 50), Math.min(255, Color.green(color) + 50),
                Math.min(255, Color.blue(color) + 50));
    }

    private static String sonyName(Context context, int code) {
        switch (code) {
            case PAD_LB: return "L1";
            case PAD_RB: return "R1";
            case PAD_LT: return "L2";
            case PAD_RT: return "R2";
            case PAD_BACK: return "Create";
            case PAD_START: return "Options";
            case PAD_GUIDE: return "PS";
            default: return InputCodes.label(context, code);
        }
    }

    private static void drawSymbol(Canvas canvas, int code, float cx, float cy, float r, int color, float line) {
        paint.reset();
        paint.setAntiAlias(true);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(line);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setColor(color);
        switch (code) {
            case PAD_A:
                canvas.drawLine(cx - r, cy - r, cx + r, cy + r, paint);
                canvas.drawLine(cx - r, cy + r, cx + r, cy - r, paint);
                break;
            case PAD_B:
                canvas.drawCircle(cx, cy, r * 1.15f, paint);
                break;
            case PAD_X:
                canvas.drawRect(cx - r, cy - r, cx + r, cy + r, paint);
                break;
            default:
                path.reset();
                path.moveTo(cx, cy - r * 1.25f);
                path.lineTo(cx + r * 1.2f, cy + r * 0.8f);
                path.lineTo(cx - r * 1.2f, cy + r * 0.8f);
                path.close();
                canvas.drawPath(path, paint);
                break;
        }
    }

    static void drawIcon(Canvas canvas, Context context, int icon, RectF area, float share, int color) {
        Drawable drawable = ContextCompat.getDrawable(context, icon);
        if (drawable == null) return;
        drawable = drawable.mutate();
        float half = Math.min(area.width(), area.height()) * share / 2;
        drawable.setBounds(Math.round(area.centerX() - half), Math.round(area.centerY() - half),
                Math.round(area.centerX() + half), Math.round(area.centerY() + half));
        drawable.setTint(color | 0xFF000000);
        drawable.setAlpha(color >>> 24);
        drawable.draw(canvas);
    }

    /** One line, or two when the text is long and the button is tall enough, as large as fits. */
    static void drawLabel(Canvas canvas, String label, RectF area, int color, float share) {
        paint.reset();
        paint.setAntiAlias(true);
        paint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setColor(color);
        float room = area.width() * 0.86f, size = area.height() * share;
        String second = null;
        paint.setTextSize(size);
        int split = splitAt(label);
        if (split > 0 && paint.measureText(label) > room * 1.25f) {
            second = label.substring(split).trim();
            label = label.substring(0, split).trim();
            size = Math.min(size, area.height() * 0.34f);
            paint.setTextSize(size);
        }
        float widest = Math.max(paint.measureText(label), second == null ? 0 : paint.measureText(second));
        if (widest > room) {
            size *= room / widest;
            paint.setTextSize(size);
        }
        float middle = area.centerY() - (paint.ascent() + paint.descent()) / 2;
        if (second == null) {
            canvas.drawText(label, area.centerX(), middle, paint);
        } else {
            canvas.drawText(label, area.centerX(), middle - size * 0.58f, paint);
            canvas.drawText(second, area.centerX(), middle + size * 0.58f, paint);
        }
    }

    /** The space or plus sign nearest to the middle. */
    static int splitAt(String label) {
        int best = -1;
        for (int i = 1; i < label.length() - 1; i++) {
            char c = label.charAt(i);
            if ((c == ' ' || c == '+') && (best < 0 || Math.abs(i - label.length() / 2) < Math.abs(best - label.length() / 2))) {
                best = i;
            }
        }
        return best < 0 ? -1 : best + 1;
    }

    /** The knob position goes from -1 to 1 on both axes. */
    void drawStick(Canvas canvas, Mm mm, float width, float height, float centerX, float centerY,
                   float knobX, float knobY, boolean down, boolean clicked, int opacity, String label) {
        float line = Math.max(strokeMm, 0.14f) * mm.x;
        float radius = Math.min(width, height) / 2 - line - (glow ? mm.x : 0);
        float knob = radius * (label.isEmpty() ? 0.46f : 0.6f), travel = radius - knob * 0.55f;
        rect.set(centerX - radius, centerY - radius, centerX + radius, centerY + radius);
        paint.reset();
        paint.setAntiAlias(true);
        // A bowl: clear in the middle, darker towards the rim
        int base = (bottom >>> 24) < 0x80 ? 0xFF000000 : bottom;
        paint.setShader(new RadialGradient(centerX, centerY, radius, new int[]{fade(base, opacity, 0.35f), fade(base, opacity, 0.45f), fade(base, opacity, 0.8f)},
                new float[]{0, 0.6f, 1}, Shader.TileMode.CLAMP));
        canvas.drawCircle(centerX, centerY, radius, paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(line);
        int rim = (stroke >>> 24) == 0 ? 0x66FFFFFF : stroke;
        paint.setColor(fade(clicked ? pressed : rim, opacity, down ? 1.2f : 0.8f));
        canvas.drawCircle(centerX, centerY, radius, paint);

        float x = centerX + knobX * travel, y = centerY + knobY * travel;
        rect.set(x - knob, y - knob, x + knob, y + knob);
        ButtonShape.outline(outline, ButtonShape.ROUND, rect, 0, false);
        drawShape(canvas, mm, line, clicked, opacity, 0);
        if (!label.isEmpty()) {
            drawLabel(canvas, label, rect, textColor(opacity, clicked), 0.62f);
            return;
        }
        // The hollow for the thumb
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(line * 0.8f);
        paint.setColor(fade(clicked ? textPressed : rim, opacity, 0.5f));
        canvas.drawCircle(x, y, knob * 0.68f, paint);
    }

    /** Directions are the PAD_*_FLAG bits: up 1, down 2, left 4, right 8. The shape is empty for a cross. */
    void drawDpad(Canvas canvas, Mm mm, float width, float height, int directions, int opacity, String shape) {
        if (shape.equals(ButtonShape.HIDDEN) && directions == 0) return;
        float line = Math.max(strokeMm, 0.14f) * mm.x, pad = line + (glow ? mm.x : 0);
        float size = Math.min(width, height) - 2 * pad, arm = size * 0.34f;
        float cx = width / 2, cy = height / 2;
        if (shape.equals(ButtonShape.ARROWS)) {
            drawArrowKeys(canvas, mm, cx, cy, size, directions, opacity, line);
            return;
        }
        float half = size / 2, in = arm / 2, c = arm * 0.3f * Math.max(0.3f, roundness);
        boolean disc = shape.equals(ButtonShape.DISC);
        if (disc) {
            rect.set(cx - half, cy - half, cx + half, cy + half);
            ButtonShape.outline(outline, ButtonShape.ROUND, rect, 0, false);
            drawShape(canvas, mm, line, false, opacity, 0);
            // The cross lies on the disc
            half *= 0.8f;
            in *= 0.8f;
        }
        rect.set(cx - in, cy - half, cx + in, cy + half);
        outline.reset();
        outline.addRoundRect(rect, c, c, Path.Direction.CW);
        rect.set(cx - half, cy - in, cx + half, cy + in);
        edge.reset();
        edge.addRoundRect(rect, c, c, Path.Direction.CW);
        outline.op(edge, Path.Op.UNION);
        rect.set(cx - half, cy - half, cx + half, cy + half);
        drawShape(canvas, mm, disc ? line * 0.7f : line, false, opacity, 0);

        // Pressed arms light up
        paint.reset();
        paint.setAntiAlias(true);
        paint.setColor(fade(pressed, opacity, 1.4f));
        canvas.save();
        canvas.clipPath(outline);
        if ((directions & 1) != 0) canvas.drawRect(cx - in, cy - half, cx + in, cy - in, paint);
        if ((directions & 2) != 0) canvas.drawRect(cx - in, cy + in, cx + in, cy + half, paint);
        if ((directions & 4) != 0) canvas.drawRect(cx - half, cy - in, cx - in, cy + in, paint);
        if ((directions & 8) != 0) canvas.drawRect(cx + in, cy - in, cx + half, cy + in, paint);
        canvas.restore();
        for (int i = 0; i < 4; i++) {
            float dx = i == 2 ? -1 : i == 3 ? 1 : 0, dy = i == 0 ? -1 : i == 1 ? 1 : 0, away = half - in;
            paint.setColor(textColor(opacity, (directions & 1 << i) != 0));
            drawTriangle(canvas, cx + dx * away, cy + dy * away, dx, dy, in * 0.4f);
        }
    }

    /** Four separate keys, each with a point towards the middle. */
    private void drawArrowKeys(Canvas canvas, Mm mm, float cx, float cy, float size, int directions, int opacity, float line) {
        float half = size / 2, wide = size * 0.17f, tip = size * 0.045f, neck = tip + wide * 0.95f, c = wide * 0.45f;
        for (int i = 0; i < 4; i++) {
            boolean lit = (directions & 1 << i) != 0;
            outline.reset();
            outline.moveTo(0, -tip);
            outline.lineTo(-wide, -neck);
            outline.lineTo(-wide, -half + c);
            outline.quadTo(-wide, -half, -wide + c, -half);
            outline.lineTo(wide - c, -half);
            outline.quadTo(wide, -half, wide, -half + c);
            outline.lineTo(wide, -neck);
            outline.close();
            turn.reset();
            turn.setRotate(new int[]{0, 180, -90, 90}[i]);
            turn.postTranslate(cx, cy);
            outline.transform(turn);
            outline.computeBounds(rect, true);
            drawShape(canvas, mm, line, lit, opacity, 0);
            float dx = i == 2 ? -1 : i == 3 ? 1 : 0, dy = i == 0 ? -1 : i == 1 ? 1 : 0, away = half * 0.68f;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(textColor(opacity, lit));
            drawTriangle(canvas, cx + dx * away, cy + dy * away, dx, dy, wide * 0.42f);
        }
    }

    private static final android.graphics.Matrix turn = new android.graphics.Matrix();

    /** The button pictures Artemis came with. */
    private static boolean drawPicture(Canvas canvas, Context context, float width, float height, int code, boolean down, int opacity) {
        int id;
        switch (code) {
            case PAD_A: id = down ? R.drawable.facebutton_a_press : R.drawable.facebutton_a; break;
            case PAD_B: id = down ? R.drawable.facebutton_b_press : R.drawable.facebutton_b; break;
            case PAD_X: id = down ? R.drawable.facebutton_x_press : R.drawable.facebutton_x; break;
            case PAD_Y: id = down ? R.drawable.facebutton_y_press : R.drawable.facebutton_y; break;
            case PAD_LB: id = down ? R.drawable.facebutton_l_press : R.drawable.facebutton_l; break;
            case PAD_RB: id = down ? R.drawable.facebutton_r_press : R.drawable.facebutton_r; break;
            case PAD_LT: id = down ? R.drawable.facebutton_zl_press : R.drawable.facebutton_zl; break;
            case PAD_RT: id = down ? R.drawable.facebutton_zr_press : R.drawable.facebutton_zr; break;
            case PAD_L3: id = down ? R.drawable.facebutton_l3_press : R.drawable.facebutton_l3; break;
            case PAD_R3: id = down ? R.drawable.facebutton_r3_press : R.drawable.facebutton_r3; break;
            case PAD_BACK: id = down ? R.drawable.facebutton_minus_press : R.drawable.facebutton_minus; break;
            case PAD_START: id = down ? R.drawable.facebutton_plus_press : R.drawable.facebutton_plus; break;
            case PAD_TOUCHPAD: id = down ? R.drawable.facebutton_touchpad : R.drawable.facebutton_touchpad_press; break;
            default: return false;
        }
        Drawable drawable = ContextCompat.getDrawable(context, id);
        if (drawable == null) return false;
        drawable = drawable.mutate();
        // Keep the shape of the picture inside the button
        float w = drawable.getIntrinsicWidth(), h = drawable.getIntrinsicHeight();
        float scale = w > 0 && h > 0 ? Math.min(width / w, height / h) : 1;
        float pw = w > 0 ? w * scale : width, ph = h > 0 ? h * scale : height;
        drawable.setBounds(Math.round((width - pw) / 2), Math.round((height - ph) / 2),
                Math.round((width + pw) / 2), Math.round((height + ph) / 2));
        drawable.setAlpha(Math.round(255 * Math.min(1, opacity / 100f * 1.2f)));
        drawable.draw(canvas);
        return true;
    }
}

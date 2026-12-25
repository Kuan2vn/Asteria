package com.limelight.overlay;

import static com.limelight.overlay.InputCodes.*;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;

import androidx.core.content.ContextCompat;

import com.limelight.R;

/** Looks of the on-screen controls. Everything is drawn, so it stays sharp at any size. */
final class OverlayTheme {
    static final String DEFAULT = "glass";

    // How the A, B, X and Y buttons stand out
    private static final int PLAIN = 0, LETTERS = 1, SYMBOLS = 2, FILLED = 3;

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
    };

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
            if (theme.id.equals(id)) return theme;
        }
        return ALL[0];
    }

    // The drawing below runs on the main thread only, so the tools can be shared
    private static final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final RectF rect = new RectF();
    private static final Path path = new Path(), edge = new Path();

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
            case PAD_A: return style == SYMBOLS ? 0xFF8DB4F5 : style == FILLED ? 0xFFC8414F : 0xFF6CC24A;
            case PAD_B: return style == SYMBOLS ? 0xFFFF7A78 : style == FILLED ? 0xFFE0B13C : 0xFFF0524F;
            case PAD_X: return style == SYMBOLS ? 0xFFF08CC8 : style == FILLED ? 0xFF4A6FC4 : 0xFF4FA3F7;
            default: return style == SYMBOLS ? 0xFF5FD6A8 : style == FILLED ? 0xFF4FA05E : 0xFFFFC83D;
        }
    }

    private static boolean isFace(int code) {
        return code >= PAD_A && code <= PAD_Y;
    }

    private static boolean isRound(int code) {
        return isFace(code) || code == PAD_L3 || code == PAD_R3 || code == PAD_GUIDE;
    }

    void drawButton(Canvas canvas, Context context, Mm mm, float width, float height, int code, String label,
                    boolean down, int opacity) {
        if (pictures && drawPicture(canvas, context, width, height, code, down, opacity)) {
            return;
        }
        float line = strokeMm * mm.x, inset = line / 2 + (glow ? 0.9f * mm.x : 0.15f * mm.x);
        rect.set(inset, inset, width - inset, height - inset);
        boolean round = isRound(code);
        if (round) {
            float side = Math.min(rect.width(), rect.height()) / 2, cx = width / 2, cy = height / 2;
            rect.set(cx - side, cy - side, cx + side, cy + side);
        }
        float corner = round ? rect.width() / 2 : corner(rect.width(), rect.height());
        boolean face = isFace(code) && faces != PLAIN;
        int faceColor = face ? faceColor(faces, code) : 0;

        drawShape(canvas, mm, corner, line, down, opacity, faces == FILLED && face ? faceColor : 0);

        int color = down ? textPressed : face && faces != FILLED ? faceColor : faces == FILLED && face ? 0xFFFFFFFF : text;
        color = fade(color, opacity, 1.7f);
        if (face && faces == SYMBOLS) {
            drawSymbol(canvas, code, width / 2, height / 2, rect.width() * 0.21f, color, mm.x * 0.42f);
            return;
        }
        int icon = label.isEmpty() ? InputCodes.icon(code) : 0;
        if (icon != 0) {
            drawIcon(canvas, context, icon, rect, 0.52f, color);
        } else {
            String shown = !label.isEmpty() ? label : faces == SYMBOLS ? sonyName(context, code) : InputCodes.label(context, code);
            drawLabel(canvas, shown, rect, color, round ? 0.46f : 0.42f);
        }
    }

    /** A key of the keyboard: the shape of the buttons, with what Shift types in the corner. */
    void drawKey(Canvas canvas, Context context, Mm mm, RectF area, float gap, int code, String label, String shifted,
                 boolean down, boolean locked, int opacity) {
        rect.set(area.left + gap, area.top + gap, area.right - gap, area.bottom - gap);
        float corner = Math.min(corner(rect.width(), rect.height()), 1.6f * mm.x) * 0.8f;
        drawShape(canvas, mm, corner, Math.min(strokeMm, 0.12f) * mm.x, down, opacity, 0);
        int color = textColor(opacity, down);
        int icon = code == VK_LWIN ? InputCodes.icon(code) : 0;
        if (icon != 0) {
            drawIcon(canvas, context, icon, rect, 0.42f, color);
        } else if (!label.isEmpty()) {
            drawLabel(canvas, label, rect, color, label.length() == 1 ? 0.5f : 0.36f);
        }
        if (shifted != null && rect.height() > 4 * mm.y) {
            paint.setTextSize(rect.height() * 0.24f);
            paint.setColor(fade(down ? textPressed : text, opacity, 1.1f));
            canvas.drawText(shifted, rect.right - rect.width() * 0.2f, rect.top + rect.height() * 0.3f, paint);
        }
        if (locked) {
            paint.reset();
            paint.setAntiAlias(true);
            paint.setColor(color);
            canvas.drawCircle(rect.right - 0.9f * mm.x, rect.top + 0.9f * mm.y, 0.4f * mm.x, paint);
        }
    }

    /** Backdrop of a floating window. */
    int panelColor(int opacity) {
        int base = (bottom >>> 24) == 0 ? 0xFF101215 : bottom;
        float light = (0.3f * Color.red(base) + 0.6f * Color.green(base) + 0.1f * Color.blue(base)) / 255;
        int back = light > 0.5f ? 0xFFB9BEC8 : 0xFF0B0D11;
        return fade(back, opacity, 0.85f);
    }

    /** Draws the shared rect. */
    private void drawShape(Canvas canvas, Mm mm, float corner, float line, boolean down, int opacity, int fill) {
        paint.reset();
        paint.setAntiAlias(true);
        paint.setStyle(Paint.Style.FILL);
        if (bevel && !down) {
            // Only the edge below the button, so the shade does not darken a see-through body
            paint.setColor(fade(0xFF2E2B3A, opacity, 1.2f));
            path.reset();
            path.addRoundRect(rect, corner, corner, Path.Direction.CW);
            rect.offset(0, 0.35f * mm.y);
            edge.reset();
            edge.addRoundRect(rect, corner, corner, Path.Direction.CW);
            rect.offset(0, -0.35f * mm.y);
            edge.op(path, Path.Op.DIFFERENCE);
            canvas.drawPath(edge, paint);
        }
        if (down) {
            paint.setColor(fade(pressed, opacity, 1.4f));
        } else {
            int from = fill != 0 ? lighten(fill) : top, to = fill != 0 ? fill : bottom;
            if ((to >>> 24) == 0) {
                // Outlines keep a hint of shade, or white lines vanish on a white picture
                paint.setColor(fade(0x40000000, opacity, 1.2f));
            } else if (from == to) {
                paint.setColor(fade(to, opacity, body));
            } else {
                paint.setShader(new LinearGradient(0, rect.top, 0, rect.bottom, fade(from, opacity, body), fade(to, opacity, body),
                        Shader.TileMode.CLAMP));
            }
        }
        canvas.drawRoundRect(rect, corner, corner, paint);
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
                    canvas.drawRoundRect(rect, corner, corner, paint);
                }
                paint.setStrokeWidth(line);
            }
            paint.setColor(fade(color, opacity, 1.2f));
            canvas.drawRoundRect(rect, corner, corner, paint);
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
                   float knobX, float knobY, boolean down, boolean clicked, int opacity) {
        float line = Math.max(strokeMm, 0.14f) * mm.x;
        float radius = Math.min(width, height) / 2 - line - (glow ? mm.x : 0);
        float knob = radius * 0.46f, travel = radius - knob * 0.55f;
        rect.set(centerX - radius, centerY - radius, centerX + radius, centerY + radius);
        paint.reset();
        paint.setAntiAlias(true);
        paint.setColor(fade((bottom >>> 24) == 0 ? 0xFF000000 : bottom, opacity, 0.55f));
        canvas.drawCircle(centerX, centerY, radius, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(line);
        paint.setColor(fade((stroke >>> 24) == 0 ? 0x66FFFFFF : stroke, opacity, down ? 1.2f : 0.8f));
        canvas.drawCircle(centerX, centerY, radius, paint);

        float x = centerX + knobX * travel, y = centerY + knobY * travel;
        rect.set(x - knob, y - knob, x + knob, y + knob);
        drawShape(canvas, mm, knob, line, clicked, opacity, 0);
    }

    /** Directions are the PAD_*_FLAG bits: up 1, down 2, left 4, right 8. */
    void drawDpad(Canvas canvas, Mm mm, float width, float height, int directions, int opacity) {
        float line = Math.max(strokeMm, 0.14f) * mm.x, pad = line + (glow ? mm.x : 0);
        float size = Math.min(width, height) - 2 * pad, arm = size * 0.34f;
        float l = (width - size) / 2, t = (height - size) / 2, r = l + size, b = t + size;
        float cx = width / 2, cy = height / 2, c = arm * 0.3f * Math.max(0.3f, roundness);
        path.reset();
        path.addRoundRect(new RectF(cx - arm / 2, t, cx + arm / 2, b), c, c, Path.Direction.CW);
        Path across = new Path();
        across.addRoundRect(new RectF(l, cy - arm / 2, r, cy + arm / 2), c, c, Path.Direction.CW);
        path.op(across, Path.Op.UNION);
        paint.reset();
        paint.setAntiAlias(true);
        paint.setColor(fade((bottom >>> 24) == 0 ? 0x40000000 : bottom, opacity, body));
        canvas.drawPath(path, paint);

        // Pressed arms light up
        paint.setColor(fade(pressed, opacity, 1.4f));
        canvas.save();
        canvas.clipPath(path);
        float in = arm / 2;
        if ((directions & 1) != 0) canvas.drawRect(cx - in, t, cx + in, cy - in, paint);
        if ((directions & 2) != 0) canvas.drawRect(cx - in, cy + in, cx + in, b, paint);
        if ((directions & 4) != 0) canvas.drawRect(l, cy - in, cx - in, cy + in, paint);
        if ((directions & 8) != 0) canvas.drawRect(cx + in, cy - in, r, cy + in, paint);
        canvas.restore();

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(line);
        paint.setColor(fade((stroke >>> 24) == 0 ? 0x66FFFFFF : stroke, opacity, 1.2f));
        canvas.drawPath(path, paint);

        paint.setStyle(Paint.Style.FILL);
        float a = arm * 0.2f, away = size / 2 - arm * 0.5f;
        for (int i = 0; i < 4; i++) {
            boolean lit = (directions & 1 << i) != 0;
            float dx = i == 2 ? -1 : i == 3 ? 1 : 0, dy = i == 0 ? -1 : i == 1 ? 1 : 0;
            float tx = cx + dx * away, ty = cy + dy * away;
            paint.setColor(textColor(opacity, lit));
            path.reset();
            path.moveTo(tx + dx * a, ty + dy * a);
            path.lineTo(tx - dx * a * 0.6f + dy * a, ty - dy * a * 0.6f + dx * a);
            path.lineTo(tx - dx * a * 0.6f - dy * a, ty - dy * a * 0.6f - dx * a);
            path.close();
            canvas.drawPath(path, paint);
        }
    }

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

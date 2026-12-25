package com.limelight.look;

import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.view.View;
import android.view.ViewTreeObserver;

/** What cards and buttons are made of: glass, solid, clay, comic, thin lines or nothing at all. */
public final class Block extends Drawable {
    public static final int GLASS = 0, SOLID = 1, CLAY = 2, COMIC = 3, LINE = 4, FLAT = 5;

    /** A group of settings on the page. */
    public static final int CARD = 0;
    /** A window on top of the page or the stream. */
    public static final int FLOAT = 1;
    /** A button inside of a card. */
    public static final int TILE = 2;

    private static final String SHAPE =
            "uniform float4 box; uniform float corner, dp;\n"
            + "float edge(float2 p, out float2 n) {\n"
            + "  float2 h = (box.zw - box.xy) * .5, q = p - (box.xy + box.zw) * .5, a = abs(q) - h + corner;\n"
            + "  n = (a.x > 0. && a.y > 0. ? normalize(a) : a.x > a.y ? float2(1., 0.) : float2(0., 1.)) * float2(q.x < 0. ? -1. : 1., q.y < 0. ? -1. : 1.);\n"
            + "  return length(max(a, 0.)) + min(max(a.x, a.y), 0.) - corner;\n"
            + "}\n";

    /** Blurs and tints what is behind, bends it at the edge, and catches light from the upper left. */
    private static final String GLASS_CODE = SHAPE
            + "uniform shader sharp, soft; uniform float2 sharpSize, softSize; uniform float4 place; uniform float blur, tint, bend, light, dim;\n"
            + "layout(color) uniform half4 color;\n"
            + "half3 look(float2 p) {\n"
            + "  float2 q = clamp((p - place.xy) / place.zw, 0., 1.);\n"
            + "  return mix(sharp.eval(q * sharpSize).rgb, soft.eval(q * softSize).rgb, blur);\n"
            + "}\n"
            + "half4 main(float2 p) {\n"
            + "  float2 n; float s = edge(p, n), a = smoothstep(.6, -.6, s);\n"
            + "  if (a <= 0.) return half4(0.);\n"
            + "  float deep = min(18. * dp, min(box.z - box.x, box.w - box.y) * .46), m = pow(1. - clamp(-s / deep, 0., 1.), 2.2);\n"
            + "  float2 u = n * m * deep * 1.25 * bend;\n"
            + "  half3 c = m < .01 ? look(p) : half3(look(p - u * .92).r, look(p - u).g, look(p - u * 1.08).b);\n"
            + "  float l = dot(c, half3(.3, .59, .11));\n"
            + "  c = clamp(mix(half3(l), c, 1.35), 0., 1.) * (1. - dim * l);\n"
            + "  c = mix(c, color.rgb, tint);\n"
            + "  float k = clamp((p.y - box.y) / (150. * dp), 0., 1.), rim = smoothstep(1.5 * dp, .1 * dp, abs(s + .75 * dp));\n"
            + "  float up = pow(max(dot(n, float2(-.33, -.944)), 0.), 2.), down = pow(max(dot(n, float2(.33, .944)), 0.), 3.);\n"
            + "  if (light > .5) {\n"
            + "    c = mix(c, half3(1.), .22 * (1. - k) + rim * (.5 + .45 * up) + m * .10);\n"
            + "  } else {\n"
            + "    c += .055 * (1. - k) + rim * (.09 + .42 * up + .16 * down) + m * .03;\n"
            + "  }\n"
            + "  return half4(clamp(c, 0., 1.) * a, a);\n"
            + "}\n";

    /** Swollen above, darker towards the lower edge. */
    private static final String CLAY_CODE = SHAPE
            + "layout(color) uniform half4 color; uniform float light;\n"
            + "half4 main(float2 p) {\n"
            + "  float2 n; float s = edge(p, n), a = smoothstep(.6, -.6, s) * color.a, small = min(box.z - box.x, box.w - box.y);\n"
            + "  float t = min(8. * dp, small * .3), b = min(12. * dp, small * .42);\n"
            + "  half3 c = color.rgb;\n"
            + "  c += (light > .5 ? .5 : .26) * pow(1. - clamp(-s / t, 0., 1.), 1.7) * max(-n.y, 0.);\n"
            + "  c *= 1. - (light > .5 ? .16 : .5) * pow(1. - clamp(-s / b, 0., 1.), 1.4) * max(n.y, 0.);\n"
            + "  return half4(clamp(c, 0., 1.) * a, a);\n"
            + "}\n";

    private static final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Path path = new Path();
    private static final RectF inner = new RectF();
    private static Object glassShader, clayShader;

    static float cornerOf(int kind) {
        return new float[]{22, 22, 26, 14, 16, 14}[kind];
    }

    /** Corner of a card in dp. */
    public static float corner(int role) {
        switch (Look.block) {
            case CLAY: return role == TILE ? 18 : 26;
            case COMIC: return role == TILE ? 10 : 14;
            case LINE: return role == TILE ? 12 : 16;
            case FLAT: return role == TILE ? 12 : 14;
            default: return role == TILE ? 16 : role == FLOAT ? 26 : 22;
        }
    }

    /**
     * Draws a block, on the main thread only.
     *
     * @param color 0 for the usual one of the scheme, else the solid colour of something chosen or strong
     * @param x where the canvas is on the screen, so glass finds what is behind it
     */
    static void draw(Canvas canvas, RectF box, float corner, float dp, int role, int color, float x, float y) {
        draw(canvas, Look.block, Look.now, box, corner, dp, role, color, x, y, role == FLOAT ? Behind.front : Behind.page);
    }

    static void draw(Canvas canvas, int kind, Palette p, RectF box, float corner, float dp, int role, int color, float x, float y, Behind behind) {
        if (box.width() <= 0 || box.height() <= 0) return;
        corner = Math.min(corner, Math.min(box.width(), box.height()) / 2);
        paint.reset();
        paint.setAntiAlias(true);
        boolean tile = role == TILE;
        switch (kind) {
            case GLASS:
                if (tile) {
                    // Glass on glass would only be murky
                    paint.setColor(color != 0 ? color : p.light ? Oklch.alpha(p.raised, .8) : Oklch.alpha(p.text, .09));
                    canvas.drawRoundRect(box, corner, corner, paint);
                    shine(canvas, box, corner, dp, p.light ? .95f : .34f, p.light ? .5f : .07f);
                    break;
                }
                if (p.light && role == CARD) shadow(canvas, box, corner, p.shade, .32f, 12 * dp, 5 * dp);
                float clear = Look.clear;
                if (Build.VERSION.SDK_INT >= 33 && behind != null && !behind.sharp.isRecycled()) {
                    if (glassShader == null) glassShader = new RuntimeShader(GLASS_CODE);
                    RuntimeShader shader = (RuntimeShader) glassShader;
                    shape(shader, box, corner, dp);
                    shader.setInputShader("sharp", behind.sharpShader);
                    shader.setInputShader("soft", behind.softShader);
                    shader.setFloatUniform("sharpSize", behind.sharp.getWidth(), behind.sharp.getHeight());
                    shader.setFloatUniform("softSize", behind.soft.getWidth(), behind.soft.getHeight());
                    shader.setFloatUniform("place", behind.x - x, behind.y - y, behind.width, behind.height);
                    shader.setFloatUniform("bend", Look.bend ? 1 : 0);
                    // Text on a busy picture needs more blur and more body than text on a calm page
                    shader.setFloatUniform("blur", role == FLOAT ? 1 : Math.max(0, Math.min(1, 1.1f - clear)));
                    float body = role != FLOAT ? (p.light ? .82f - .5f * clear : .76f - .5f * clear) :
                            p.light ? .9f - .22f * clear : .86f - .3f * clear;
                    shader.setFloatUniform("tint", body);
                    shader.setFloatUniform("dim", behind.stream && !p.light ? .4f : 0);
                    shader.setFloatUniform("light", p.light ? 1 : 0);
                    shader.setColorUniform("color", role == FLOAT ? p.card : Oklch.mix(p.card, p.raised, p.light ? 0 : .25));
                    paint.setShader(shader);
                    canvas.drawRect(box.left - 1, box.top - 1, box.right + 1, box.bottom + 1, paint);
                } else {
                    paint.setColor(Oklch.alpha(p.card, role == FLOAT ? .96 : .84 - .4 * clear));
                    canvas.drawRoundRect(box, corner, corner, paint);
                    shine(canvas, box, corner, dp, p.light ? 1 : .26f, p.light ? .6f : .08f);
                }
                break;
            case SOLID:
                if (!tile) shadow(canvas, box, corner, p.shade, p.light ? .4f : .62f, 14 * dp, 6 * dp);
                paint.setColor(color != 0 ? color : tile ? p.raised : p.card);
                canvas.drawRoundRect(box, corner, corner, paint);
                shine(canvas, box, corner, dp, p.light ? .9f : .13f, 0);
                break;
            case CLAY:
                if (!tile) shadow(canvas, box, corner, p.shade, p.light ? .5f : .6f, 12 * dp, 7 * dp);
                int body = color != 0 ? color : Oklch.mix(tile ? p.raised : p.card, p.fill, tile ? .1 : .06);
                if (Build.VERSION.SDK_INT >= 33) {
                    if (clayShader == null) clayShader = new RuntimeShader(CLAY_CODE);
                    RuntimeShader shader = (RuntimeShader) clayShader;
                    shape(shader, box, corner, dp);
                    shader.setColorUniform("color", body);
                    shader.setFloatUniform("light", p.light ? 1 : 0);
                    paint.setShader(shader);
                    canvas.drawRect(box.left - 1, box.top - 1, box.right + 1, box.bottom + 1, paint);
                } else {
                    paint.setColor(body);
                    canvas.drawRoundRect(box, corner, corner, paint);
                    shine(canvas, box, corner, dp, .4f, 0);
                }
                break;
            case COMIC:
                float drop = (tile ? 2.5f : 4) * dp, pen = 2 * dp;
                inner.set(box.left, box.top, box.right - drop, box.bottom - drop);
                inner.offset(drop, drop);
                paint.setColor(tile && color == p.fill ? p.text : p.fill);
                canvas.drawRoundRect(inner, corner, corner, paint);
                inner.offset(-drop, -drop);
                paint.setColor(color != 0 ? color : tile ? p.raised : p.card);
                canvas.drawRoundRect(inner, corner, corner, paint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(pen);
                paint.setColor(p.light ? p.text : Oklch.mix(p.text, p.ground, .12));
                inner.inset(pen / 2, pen / 2);
                canvas.drawRoundRect(inner, corner - pen / 2, corner - pen / 2, paint);
                break;
            case LINE:
                paint.setColor(color != 0 ? color : role == FLOAT ? Oklch.alpha(p.card, .97) : tile ? 0 : Oklch.alpha(p.ground, .55));
                canvas.drawRoundRect(box, corner, corner, paint);
                if (color != 0) break;
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(dp);
                paint.setColor(Oklch.alpha(p.text, p.light ? .24 : .26));
                inner.set(box);
                inner.inset(dp / 2, dp / 2);
                canvas.drawRoundRect(inner, corner, corner, paint);
                break;
            default:
                paint.setColor(color != 0 ? color : role == FLOAT ? p.card : tile ? Oklch.alpha(p.text, .08) : Oklch.alpha(p.ground, .6));
                canvas.drawRoundRect(box, corner, corner, paint);
        }
        paint.setShader(null);
    }

    private static void shape(RuntimeShader shader, RectF box, float corner, float dp) {
        if (Build.VERSION.SDK_INT < 33) return;
        shader.setFloatUniform("box", box.left, box.top, box.right, box.bottom);
        shader.setFloatUniform("corner", corner);
        shader.setFloatUniform("dp", dp);
    }

    /** Only outside of the block, or it would show through glass. */
    private static void shadow(Canvas canvas, RectF box, float corner, int color, float strength, float blur, float down) {
        if (Build.VERSION.SDK_INT < 28) return;
        canvas.save();
        path.reset();
        path.addRoundRect(box, corner, corner, Path.Direction.CW);
        canvas.clipOutPath(path);
        paint.setColor(color);
        paint.setShadowLayer(blur, 0, down, Oklch.alpha(color, strength));
        canvas.drawRoundRect(box, corner, corner, paint);
        paint.clearShadowLayer();
        canvas.restore();
    }

    /** Light on the upper edge that fades on the way down. */
    private static void shine(Canvas canvas, RectF box, float corner, float dp, float above, float below) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp);
        paint.setColor(0xFFFFFFFF);
        paint.setShader(new LinearGradient(0, box.top, 0, box.top + Math.min(box.height(), 40 * dp),
                Oklch.alpha(0xFFFFFF, above), Oklch.alpha(0xFFFFFF, below), Shader.TileMode.CLAMP));
        inner.set(box);
        inner.inset(dp / 2, dp / 2);
        canvas.drawRoundRect(inner, corner - dp / 2, corner - dp / 2, paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
    }

    // ---- As the background of a view ----

    private final View view;
    private final float corner, dp;
    private final int role, color;
    private final int[] at = new int[2];
    private final RectF box = new RectF();

    /**
     * @param corner in dp, below 0 for the usual one
     * @param color 0 for the usual one
     */
    public Block(View view, int role, float corner, int color) {
        this.view = view;
        this.role = role;
        this.color = color;
        dp = view.getResources().getDisplayMetrics().density;
        this.corner = (corner < 0 ? corner(role) : corner) * dp;
        if (Look.block == GLASS && role != TILE) Behind.watch(view);
        if (Look.block == GLASS && role == CARD) {
            view.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                // Something else is behind the glass once it has been scrolled
                private final ViewTreeObserver.OnScrollChangedListener moved = view::invalidate;

                @Override
                public void onViewAttachedToWindow(View v) {
                    v.getViewTreeObserver().addOnScrollChangedListener(moved);
                }

                @Override
                public void onViewDetachedFromWindow(View v) {
                    v.getViewTreeObserver().removeOnScrollChangedListener(moved);
                }
            });
        }
    }

    @Override
    public void draw(Canvas canvas) {
        box.set(getBounds());
        if (role != TILE) view.getLocationOnScreen(at);
        draw(canvas, box, corner, dp, role, color, at[0], at[1]);
    }

    @Override
    public void setAlpha(int alpha) {
    }

    @Override
    public void setColorFilter(ColorFilter filter) {
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }

    @Override
    public void getOutline(Outline outline) {
        outline.setRoundRect(getBounds(), Math.min(corner, Math.min(getBounds().width(), getBounds().height()) / 2f));
        outline.setAlpha(0);
    }

    public static Drawable round(int color, float radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(radius);
        return shape;
    }

    /** A block that answers to touch. */
    public static Drawable pressable(View view, int role, float corner, int color) {
        Block block = new Block(view, role, corner, color);
        return new RippleDrawable(ColorStateList.valueOf(Look.ripple()), block, round(0xFFFFFFFF, block.corner));
    }

    /** Touch only, without a body. */
    public static Drawable touch(View view, float corner) {
        return new RippleDrawable(ColorStateList.valueOf(Look.ripple()), null, round(0xFFFFFFFF, corner * view.getResources().getDisplayMetrics().density));
    }
}

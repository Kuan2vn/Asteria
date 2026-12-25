package com.limelight.look;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;

import androidx.core.graphics.PathParser;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The drawings behind the pages, taken over from Cone and Rạp Đêm: a part that stands still and is drawn once, and a few
 * small pictures that drift. Measures of the still part are those of the original 1600 x 1000 sheet.
 */
final class Scene {
    private static final int FALL = 0, RISE = 1, POUR = 2, DRIFT = 3, BLINK = 4, ROAM = 5, SWAY = 6;

    private interface Body {
        void draw(Canvas canvas);
    }

    private interface Spot {
        void at(float x, float y, int index);
    }

    private static final class Piece {
        int how, picture;
        /** Place across the screen from 0 to 1, height from 0 to 1, size in dp, seconds for one round, start within it. */
        float x, y, size, period, start, side, spin, opacity = 1;
    }

    private final Palette p;
    private final float dp;
    private int seed = 7;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF rect = new RectF();
    private final Map<String, Path> paths = new HashMap<>();
    private float strength = 1;

    final List<Piece> pieces = new ArrayList<>();
    private final List<Bitmap> pictures = new ArrayList<>();
    /** Pixels of the pictures per dp of their size. */
    private final List<float[]> pictureBoxes = new ArrayList<>();

    Scene(Palette palette, float dp) {
        p = palette;
        this.dp = dp;
    }

    private float random(float from, float to) {
        seed = (int) ((seed * 16807L) % 2147483647L);
        return from + (to - from) * (seed / 2147483647f);
    }

    // ---- Drawing tools ----

    private Path path(String data) {
        Path path = paths.get(data);
        if (path == null) {
            path = PathParser.createPathFromPathData(data);
            paths.put(data, path);
        }
        return path;
    }

    private void fill(int color, float opacity) {
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Oklch.alpha(color, Color.alpha(color) / 255f * opacity * strength));
    }

    private void stroke(int color, float width, float opacity) {
        fill(color, opacity);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(width);
        paint.setStrokeCap(Paint.Cap.ROUND);
    }

    private void shape(Canvas c, String data, int color, float opacity) {
        fill(color, opacity);
        c.drawPath(path(data), paint);
    }

    private void line(Canvas c, String data, int color, float width, float opacity) {
        stroke(color, width, opacity);
        c.drawPath(path(data), paint);
    }

    private void circle(Canvas c, float x, float y, float r, int color, float opacity) {
        fill(color, opacity);
        c.drawCircle(x, y, r, paint);
    }

    private void oval(Canvas c, float x, float y, float rx, float ry, int color, float opacity) {
        fill(color, opacity);
        rect.set(x - rx, y - ry, x + rx, y + ry);
        c.drawOval(rect, paint);
    }

    private void at(Canvas c, float x, float y, float turn, float scale, float opacity, Body body) {
        c.save();
        c.translate(x, y);
        c.rotate(turn);
        c.scale(scale, scale);
        float before = strength;
        strength *= opacity;
        body.draw(c);
        strength = before;
        c.restore();
    }

    /** Evenly spread, never in rows. */
    private void spread(int across, int down, float width, float height, Spot spot) {
        for (int i = 0; i < across * down; i++) {
            float x = (i % across + random(.08f, .92f)) * width / across;
            float y = (i / across + random(.08f, .92f)) * height / down;
            spot.at(x, y, i);
        }
    }

    /** Covers the whole page with the 1600 x 1000 sheet. */
    private void sheet(Canvas c, int width, int height, Body body) {
        float scale = Math.max(width / 1600f, height / 1000f);
        at(c, (width - 1600 * scale) / 2, (height - 1000 * scale) / 2, 0, scale, 1, body);
    }

    /** The lowest third, 1600 x 300. */
    private void low(Canvas c, int width, int height, float opacity, Body body) {
        float scale = Math.max(width / 1600f, height * .3f / 300);
        at(c, (width - 1600 * scale) / 2, height - 300 * scale, 0, scale, opacity, body);
    }

    private void corner(Canvas c, int width, int height, float w, float h, boolean right, boolean top, Body body) {
        float scale = Math.min((top ? .8f : 1) * dp, width * (top ? .82f : .62f) / w);
        at(c, right ? width - w * scale : 0, top ? 0 : height - h * scale, 0, scale, 1, body);
    }

    // ---- Things to draw ----

    private static final String PETAL = "M0 0C-7-4-9-12-5-17C-3.5-19.2-1.3-19.2 0-16.6C1.3-19.2 3.5-19.2 5-17C9-12 7-4 0 0Z";
    private static final String ROUND_PETAL = "M0 0C-8-3-10.5-13-4.5-16.8C-1.5-18.4 1.5-18.4 4.5-16.8C10.5-13 8-3 0 0Z";
    private static final String MAPLE = "M0-11L2.2-6.5L5-8L4.3-2.8L7.5-5.5L8.5-3.5L11-4L9.5 .3L11 1.5L5 5.5L5.7 7.8L.6 7L.6 12L-.6 12L-.6 7L-5.7 7.8L-5 5.5L-11 1.5L-9.5 .3L-11-4L-8.5-3.5L-7.5-5.5L-4.3-2.8L-5-8L-2.2-6.5Z";
    private static final String SPARK = "M0-10C.8-2 2-.8 10 0C2 .8 .8 2 0 10C-.8 2-2 .8-10 0C-2-.8-.8-2 0-10Z";
    private static final String CLOUD = "M-46 14a17 17 0 0 1 3-33.5a27 27 0 0 1 50-9a21 21 0 0 1 34 13.5a15 15 0 0 1-1 29z";
    private static final String BOUGH = "M560-14C480 22 420 22 340 40C280 54 220 50 140 26M430 24C420 60 424 84 400 112M300 48C268 34 250 16 214 4M508 6C512 50 492 74 498 108";
    private static final String LEAF = "M0 0C-5-8-4-18 0-24C4-18 5-8 0 0Z";
    private static final float[][] ON_BOUGH = {{140, 26, 1.05f}, {168, 36, 1.35f}, {204, 44, 1}, {214, 6, 1.1f}, {240, 16, 1.3f}, {262, 50, 1.5f},
            {300, 48, 1.15f}, {336, 40, 1.7f}, {372, 30, 1.2f}, {400, 112, 1.05f}, {414, 84, 1.4f}, {424, 54, 1.1f}, {436, 22, 1.8f},
            {474, 12, 1.25f}, {498, 108, 1.15f}, {502, 74, 1.55f}, {508, 40, 1.2f}, {528, 4, 1.9f}};
    private static final float[][] IN_CORNER = {{40, 150, 2.2f}, {92, 178, 1.5f}, {30, 92, 1.3f}, {140, 188, 1.1f}, {78, 122, .9f}};

    private Body flower(String petal, int color, int middle) {
        return c -> {
            for (int i = 0; i < 5; i++) {
                c.save();
                c.rotate(i * 72);
                shape(c, petal, color, 1);
                c.restore();
            }
            for (int i = 0; i < 5; i++) {
                c.save();
                c.rotate(i * 72 + 36);
                line(c, "M0 0L0-7", middle, .9f, 1);
                circle(c, 0, -8, 1.3f, middle, 1);
                c.restore();
            }
            circle(c, 0, 0, 1.8f, middle, 1);
        };
    }

    private Body daisy() {
        return c -> {
            for (int i = 0; i < 12; i++) {
                c.save();
                c.rotate(i * 30);
                oval(c, 0, -9, 2.5f, 6.5f, p.d1, 1);
                stroke(p.d3, .7f, 1);
                c.drawOval(rect, paint);
                c.restore();
            }
            circle(c, 0, 0, 4.2f, p.d2, 1);
        };
    }

    private Body flake(int color) {
        return c -> {
            for (int i = 0; i < 6; i++) {
                c.save();
                c.rotate(i * 60);
                line(c, "M0 0L0-10M0-6.5l-2.6-2.2M0-6.5l2.6-2.2M0-3.6l-1.8-1.5M0-3.6l1.8-1.5", color, 1, 1);
                c.restore();
            }
        };
    }

    private Body sprig() {
        return c -> {
            line(c, "M0 0C2-30-2-60 0-92", p.d3, 2, 1);
            line(c, "M0-8C-9-14-12-22-13-30M0-14C9-20 11-27 12-34", p.d3, 1.6f, 1);
            for (int i = 0; i < 9; i++) {
                for (int side = -1; side <= 1; side += 2) {
                    float y = (side < 0 ? -44 : -47) - i * 6.5f;
                    c.save();
                    c.rotate(side < 0 ? 24 : -24, side * 4.5f, y);
                    oval(c, side * 4.5f, y, 4.4f, 3.3f, (i % 2 == 1) == (side < 0) ? p.d1 : p.d2, 1);
                    c.restore();
                }
            }
            oval(c, 0, -106, 3.2f, 4.5f, p.d1, 1);
        };
    }

    private Body lantern(int body, int glow) {
        return c -> {
            line(c, "M0-60L0-19", p.d3, 1.2f, 1);
            shape(c, "M-7-20h14v4h-14z", glow, 1);
            oval(c, 0, 0, 20, 16.5f, body, 1);
            for (float rx : new float[]{12, 4}) {
                rect.set(-rx, -16.5f, rx, 16.5f);
                stroke(p.d3, 1, .55f);
                c.drawOval(rect, paint);
            }
            oval(c, 0, 0, 11, 10, glow, .45f);
            shape(c, "M-6 15.5h12v3.6h-12z", glow, 1);
            line(c, "M-3 19v13M0 19v16M3 19v13", glow, 1.3f, 1);
        };
    }

    private void pine(Canvas c, int color, float x, float h) {
        Path tree = new Path();
        float[][] steps = {{.17f, .36f}, {-.07f, 0}, {.15f, .3f}, {-.08f, 0}, {.16f, .34f}, {-.66f, 0}, {.16f, -.34f}, {-.08f, 0}, {.15f, -.3f}, {-.07f, 0}};
        tree.moveTo(x, 300 - h);
        for (float[] step : steps) tree.rLineTo(step[0] * h, step[1] * h);
        tree.close();
        fill(color, 1);
        c.drawPath(tree, paint);
    }

    private void bough(Canvas c, int width, int height, int wood, Body one) {
        corner(c, width, height, 560, 200, true, true, k -> {
            line(k, BOUGH, wood, 4.5f, 1);
            for (float[] spot : ON_BOUGH) at(k, spot[0], spot[1], random(0, 72), spot[2], 1, one);
        });
    }

    private void glow(Canvas c, float x, float y, float rx, float ry, float turn, int color, float opacity) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFFFFFFFF);
        RadialGradient light = new RadialGradient(0, 0, 1, Oklch.alpha(color, opacity), Oklch.alpha(color, 0), Shader.TileMode.CLAMP);
        paint.setShader(light);
        c.save();
        c.translate(x, y);
        c.rotate(turn);
        c.scale(rx, ry);
        c.drawCircle(0, 0, 1, paint);
        c.restore();
        paint.setShader(null);
    }

    /** The colours of the page itself. */
    void ground(Canvas c, int w, int h) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFFFFFFFF);
        if (p.page.length == 1) {
            c.drawColor(p.page[0]);
        } else {
            paint.setShader(new LinearGradient(0, 0, w, h, p.page, null, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, paint);
            paint.setShader(null);
        }
        if (p.glow1 != 0) {
            glow(c, w * .04f, -h * .05f, w * .72f, h * .6f, 0, p.glow1, Color.alpha(p.glow1) / 255f);
            glow(c, w * 1.02f, h * .1f, w * .62f, h * .66f, 0, p.glow2, Color.alpha(p.glow2) / 255f);
            glow(c, w * .58f, h * 1.08f, w * .72f, h * .46f, 0, p.glow3, Color.alpha(p.glow3) / 255f);
        }
    }

    // ---- Scenes ----

    private void pieces(int how, int count, float small, float large, float fast, float slow, float boxX, float boxY, float boxW, float boxH, Body... bodies) {
        int first = pictures.size();
        for (Body body : bodies) {
            // The largest size any of them has
            float scale = large * dp / boxW;
            Bitmap picture = Bitmap.createBitmap(Math.max(2, Math.round(boxW * scale)), Math.max(2, Math.round(boxH * scale)), Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(picture);
            c.scale(scale, scale);
            c.translate(-boxX, -boxY);
            body.draw(c);
            pictures.add(picture);
            pictureBoxes.add(new float[]{large * dp, how == SWAY ? 0 : .5f});
        }
        for (int i = 0; i < count; i++) {
            Piece piece = new Piece();
            piece.how = how;
            piece.picture = first + i % bodies.length;
            piece.x = random(0, 1);
            piece.y = random(.04f, .92f);
            piece.size = random(small, large) * dp;
            piece.period = random(fast, slow);
            piece.start = random(0, 1);
            piece.side = random(-.14f, .14f);
            piece.spin = random(260, 900);
            pieces.add(piece);
        }
    }

    /** Nothing may be drawn afterwards. */
    void free() {
        for (Bitmap picture : pictures) picture.recycle();
        pictures.clear();
    }

    /** Draws what stands still and lays out what moves. Slow, so not on the main thread. */
    void build(Canvas c, int w, int h, boolean withDrawing) {
        ground(c, w, h);
        if (p.deco == null || !withDrawing) return;
        switch (p.deco) {
            case "sakura": {
                Body flower = flower(PETAL, p.d1, p.d3);
                bough(c, w, h, p.light ? 0xFFC99AA5 : 0xFF5A3548, flower);
                corner(c, w, h, 230, 200, false, false, k -> {
                    for (float[] s : IN_CORNER) at(k, s[0], s[1], random(0, 72), s[2], 1, flower);
                });
                sheet(c, w, h, k -> spread(10, 6, 1600, 1000, (x, y, i) -> at(k, x, y, random(0, 360), random(.55f, 1.2f), p.light ? .8f : .5f, q -> shape(q, PETAL, p.d2, 1))));
                pieces(FALL, 16, 14, 26, 16, 30, -12, -24, 24, 28, q -> shape(q, PETAL, p.d1, 1));
                break;
            }
            case "mai": {
                Body flower = flower(ROUND_PETAL, p.d1, p.d3);
                bough(c, w, h, p.light ? 0xFFB08A55 : 0xFF5B4322, flower);
                corner(c, w, h, 230, 200, false, false, k -> {
                    for (float[] s : IN_CORNER) at(k, s[0], s[1], random(0, 72), s[2], 1, flower);
                });
                sheet(c, w, h, k -> spread(10, 6, 1600, 1000, (x, y, i) -> at(k, x, y, random(0, 360), random(.5f, 1.1f), .75f, q -> shape(q, ROUND_PETAL, p.d2, 1))));
                pieces(FALL, 14, 14, 26, 16, 30, -12, -24, 24, 28, q -> shape(q, ROUND_PETAL, p.d1, 1));
                break;
            }
            case "lavender": {
                Body sprig = sprig();
                float[][] left = {{28, 196, -9, 1.45f}, {64, 198, 3, 1.6f}, {104, 198, -4, 1.25f}, {138, 198, 9, 1.35f}, {176, 198, 2, 1}, {208, 198, 13, .85f}};
                float[][] right = {{290, 198, 6, 1.5f}, {250, 198, -5, 1.35f}, {212, 198, 4, 1.5f}, {170, 198, -10, 1.05f}, {132, 198, 3, .8f}};
                sheet(c, w, h, k -> spread(11, 6, 1600, 1000, (x, y, i) -> at(k, x, y, random(0, 180), random(.6f, 1.2f), .7f, q -> oval(q, 0, 0, 4, 7, p.d2, 1))));
                corner(c, w, h, 260, 190, false, false, k -> {
                    for (float[] s : left) at(k, s[0], s[1], s[2], s[3], 1, sprig);
                });
                corner(c, w, h, 300, 190, true, false, k -> {
                    for (float[] s : right) at(k, s[0], s[1], s[2], s[3], 1, sprig);
                });
                pieces(FALL, 12, 9, 16, 20, 34, -12, -24, 24, 28, q -> oval(q, 0, -10, 4.5f, 8, p.d1, 1));
                break;
            }
            case "cloud":
                sheet(c, w, h, k -> {
                    spread(5, 4, 1600, 1000, (x, y, i) -> at(k, x, y, 0, random(.8f, 1.9f), .55f, q -> shape(q, CLOUD, i % 2 == 1 ? p.d2 : p.d1, 1)));
                    spread(12, 5, 1600, 1000, (x, y, i) -> at(k, x, y, 0, random(.25f, .6f), .9f, q -> shape(q, SPARK, p.d3, 1)));
                });
                pieces(DRIFT, 6, 90, 190, 46, 95, -52, -46, 104, 66, q -> shape(q, CLOUD, p.d1, .75f), q -> shape(q, CLOUD, p.d2, .75f));
                break;
            case "daisy": {
                Body daisy = daisy();
                sheet(c, w, h, k -> spread(9, 5, 1600, 1000, (x, y, i) -> at(k, x, y, random(0, 360), random(.5f, .9f), .35f, q -> shape(q, LEAF, p.d3, 1))));
                float[][] left = {{34, 96, 1.9f}, {84, 118, 1.4f}, {128, 104, 1.7f}, {176, 124, 1.2f}, {222, 116, 1.35f}};
                float[][] right = {{306, 92, 2}, {256, 118, 1.4f}, {214, 102, 1.6f}, {160, 124, 1.25f}, {104, 114, 1.5f}, {52, 128, 1.1f}};
                for (int side = 0; side < 2; side++) {
                    float[][] flowers = side == 0 ? left : right;
                    int blades = side == 0 ? 16 : 19;
                    corner(c, w, h, side == 0 ? 280 : 340, 150, side == 1, false, k -> {
                        for (int i = 0; i < blades; i++) at(k, 8 + i * 17.5f, 156, random(-26, 26), random(1.3f, 2.6f), .6f, q -> shape(q, LEAF, p.d3, 1));
                        for (float[] s : flowers) at(k, s[0], s[1], random(0, 30), s[2], 1, daisy);
                    });
                }
                pieces(FALL, 12, 10, 17, 16, 30, -12, -24, 24, 28, q -> {
                    oval(q, 0, -10, 3, 8, p.d1, 1);
                    stroke(p.d3, .8f, 1);
                    q.drawOval(rect, paint);
                });
                break;
            }
            case "sea":
                low(c, w, h, .42f, k -> {
                    for (int row = 0; row < 11; row++) {
                        for (int column = -1; column < 21; column++) {
                            float x = column * 80 + (row % 2) * 40, y = 110 + row * 20;
                            strength = .42f * Math.min(1, (row + 1) / 7f);
                            for (int r = 37; r > 5; r -= 9) {
                                stroke(p.d1, 1.6f, 1);
                                rect.set(x - r, y - r, x + r, y + r);
                                k.drawArc(rect, 210, 120, false, paint);
                            }
                        }
                    }
                });
                sheet(c, w, h, k -> spread(8, 5, 1600, 1000, (x, y, i) -> {
                    stroke(p.d2, 1.6f, 1);
                    k.drawCircle(x, y, random(3, 9), paint);
                }));
                pieces(RISE, 10, 9, 20, 18, 32, -12, -12, 24, 24, q -> {
                    stroke(p.d1, 1.5f, 1);
                    q.drawCircle(0, 0, 8, paint);
                });
                break;
            case "stars": {
                glow(c, w * .5f, h * .45f, Math.max(w, h) * .7f, Math.min(w, h) * .26f, -24, p.d2, .2f);
                float[][] joints = {{1130, 120}, {1200, 166}, {1284, 148}, {1346, 214}, {1442, 204}, {1264, 240}, {210, 690}, {268, 650}, {340, 680}, {374, 754}};
                sheet(c, w, h, k -> {
                    spread(22, 13, 1600, 1000, (x, y, i) -> circle(k, x, random(0, 1000), random(.5f, 1.7f), random(0, 1) > .7f ? p.d2 : p.d1, random(.2f, .75f)));
                    line(k, "M1130 120l70 46l84-18l62 66l96-10M1284 148l-20 92M210 690l58-40l72 30l34 74", p.d2, 1, .4f);
                    for (float[] s : joints) circle(k, s[0], s[1], 3, p.d3, 1);
                });
                pieces(BLINK, 20, 8, 18, 3, 8, -12, -12, 24, 24, q -> shape(q, SPARK, p.d3, 1));
                break;
            }
            case "neon": {
                float horizon = h * .76f, r = Math.min(w, h) * .3f;
                sheet(c, w, h, k -> spread(16, 5, 1600, 560, (x, y, i) -> circle(k, x, y, random(.5f, 1.5f), p.d2, random(.2f, .7f))));
                paint.setStyle(Paint.Style.FILL);
                for (float y = 0; y < r; y += r * .07f) {
                    // The sun in slices, thinner towards the horizon
                    float thick = r * .07f * (.45f + .55f * y / r);
                    c.save();
                    c.clipRect(0, horizon - y - thick, w, horizon - y);
                    paint.setShader(new LinearGradient(0, horizon - r, 0, horizon, Oklch.alpha(p.d3, .4), Oklch.alpha(p.d1, .4), Shader.TileMode.CLAMP));
                    c.drawCircle(w / 2f, horizon, r, paint);
                    c.restore();
                }
                paint.setShader(null);
                stroke(p.d1, 1.5f * dp, .6f);
                c.drawLine(0, horizon, w, horizon, paint);
                stroke(p.d1, 1.2f * dp, .4f);
                for (int i = -14; i <= 14; i++) c.drawLine(w / 2f + i * w * .035f, horizon, w / 2f + i * w * .19f, h, paint);
                stroke(p.d2, 1.2f * dp, .34f);
                for (float k = .04f; k < 1; k = k * 1.34f + .03f) c.drawLine(0, horizon + (h - horizon) * k, w, horizon + (h - horizon) * k, paint);
                pieces(BLINK, 12, 5, 10, 3, 8, -12, -12, 24, 24, q -> shape(q, SPARK, p.d2, 1));
                break;
            }
            case "firefly":
                low(c, w, h, 1, k -> {
                    for (int i = 0; i < 22; i++) pine(k, p.d2, 20 + i * 76 + random(0, 20), random(130, 230));
                    for (int i = 0; i < 16; i++) pine(k, p.d3, 50 + i * 104 + random(0, 30), random(70, 150));
                });
                pieces(ROAM, 22, 12, 26, 9, 20, -12, -12, 24, 24, q -> {
                    circle(q, 0, 0, 11, p.d1, .16f);
                    circle(q, 0, 0, 6, p.d1, .3f);
                    circle(q, 0, 0, 2.6f, p.d1, 1);
                });
                break;
            case "snow":
                sheet(c, w, h, k -> spread(9, 5, 1600, 800, (x, y, i) -> at(k, x, y, random(0, 60), random(.7f, 1.5f), .5f, flake(p.d2))));
                low(c, w, h, 1, k -> {
                    shape(k, "M0 240C260 150 520 270 800 214C1080 158 1340 150 1600 226L1600 300L0 300z", p.d3, 1);
                    for (int i = 0; i < 9; i++) pine(k, p.raised, 90 + i * 176 + random(0, 60), random(80, 150));
                    shape(k, "M0 282C300 232 640 296 960 262C1280 228 1420 246 1600 272L1600 300L0 300z", p.field, 1);
                });
                pieces(FALL, 12, 11, 22, 18, 34, -12, -12, 24, 24, flake(p.d1));
                pieces(FALL, 16, 4, 8, 12, 24, -12, -12, 24, 24, q -> circle(q, 0, 0, 7, p.d1, .8f));
                break;
            case "aurora":
                sheet(c, w, h, k -> spread(18, 8, 1600, 1000, (x, y, i) -> circle(k, x, y, random(.5f, 1.4f), 0xFFFFFFFF, random(.15f, .6f))));
                break;
            case "rain":
                low(c, w, h, 1, k -> {
                    int[] colors = {p.d1, p.d2, p.d3};
                    for (int i = 0; i < 46; i++) circle(k, random(0, 1600), random(90, 300), random(8, 34), colors[i % 3], random(.07f, .24f));
                });
                pieces(POUR, 34, 26, 60, 1.1f, 2.2f, -24, -24, 48, 48, q -> line(q, "M0-24L0 24", p.d2, 1.2f, .5f));
                break;
            case "maple": {
                int[] colors = {p.d1, p.d2, p.d3};
                sheet(c, w, h, k -> spread(8, 5, 1600, 1000, (x, y, i) -> at(k, x, y, random(0, 360), random(.8f, 1.5f), .32f, q -> shape(q, MAPLE, p.d3, 1))));
                corner(c, w, h, 560, 200, true, true, k -> {
                    line(k, BOUGH, 0xFF4A2A1C, 4.5f, 1);
                    int i = 0;
                    for (float[] s : ON_BOUGH) {
                        int color = colors[i++ % 3];
                        at(k, s[0], s[1], random(0, 360), s[2] * 1.45f, 1, q -> shape(q, MAPLE, color, 1));
                    }
                });
                corner(c, w, h, 230, 200, false, false, k -> {
                    int i = 0;
                    for (float[] s : IN_CORNER) {
                        int color = colors[i++ % 3];
                        at(k, s[0], s[1], random(0, 360), s[2] * 1.35f, .85f, q -> shape(q, MAPLE, color, 1));
                    }
                });
                pieces(FALL, 14, 16, 30, 14, 26, -12, -12, 24, 25, q -> shape(q, MAPLE, p.d1, 1), q -> shape(q, MAPLE, p.d2, 1), q -> shape(q, MAPLE, p.d3, 1));
                break;
            }
            case "lantern":
                low(c, w, h, 1, k -> {
                    for (int i = 0; i < 40; i++) circle(k, random(0, 1600), random(60, 300), random(5, 26), i % 3 != 0 ? p.d2 : p.d1, random(.05f, .18f));
                });
                pieces(SWAY, 11, 30, 88, 4.5f, 7, -24, -60, 48, 98, lantern(p.d1, p.d2), lantern(p.d2, 0xFFFFE2A8));
                for (int i = 0; i < pieces.size(); i++) {
                    // A string of small ones above, a few large faint ones below
                    Piece piece = pieces.get(i);
                    boolean large = i >= 8;
                    piece.x = large ? new float[]{.12f, .4f, .74f}[i - 8] : .36f + i * .085f;
                    piece.y = large ? .5f + .08f * (i - 8) : 0;
                    piece.size = (large ? 78 + 5 * (i - 8) : i % 2 == 0 ? 36 : 28) * dp;
                    piece.opacity = large ? .16f : 1;
                }
                break;
            case "bubble":
                paint.setStyle(Paint.Style.FILL);
                for (int i = 0; i < 5; i++) {
                    float x = w * (.08f + i * .19f), wide = w * random(.05f, .11f);
                    Path ray = new Path();
                    ray.moveTo(x, 0);
                    ray.lineTo(x + wide, 0);
                    ray.lineTo(x + wide * 2.4f - w * .16f, h * .8f);
                    ray.lineTo(x - wide - w * .16f, h * .8f);
                    ray.close();
                    paint.setShader(new LinearGradient(0, 0, 0, h * .8f, Oklch.alpha(p.d1, .1), Oklch.alpha(p.d1, 0), Shader.TileMode.CLAMP));
                    c.drawPath(ray, paint);
                }
                paint.setShader(null);
                low(c, w, h, 1, k -> {
                    for (int i = 0; i < 30; i++) {
                        float x = 14 + i * 54 + random(0, 18), tall = random(60, 200);
                        Path weed = new Path();
                        weed.moveTo(x, 300);
                        weed.cubicTo(x - 26, 300 - tall * .3f, x + 24, 300 - tall * .6f, x - 4, 300 - tall);
                        weed.cubicTo(x + 40, 300 - tall * .62f, x - 2, 300 - tall * .3f, x + 18, 300);
                        weed.close();
                        fill(i % 3 != 0 ? p.d2 : p.d3, 1);
                        k.drawPath(weed, paint);
                    }
                });
                pieces(RISE, 20, 8, 30, 12, 28, -12, -12, 24, 24, q -> {
                    circle(q, 0, 0, 10, p.d1, .08f);
                    stroke(p.d1, 1.3f, .7f);
                    q.drawCircle(0, 0, 10, paint);
                    line(q, "M-6-2a6.5 6.5 0 0 1 4-4", p.d1, 1.5f, 1);
                });
                break;
        }
    }

    // ---- Motion ----

    private final Matrix matrix = new Matrix();

    boolean moves() {
        return !pieces.isEmpty() || "aurora".equals(p.deco);
    }

    /** Draws the drifting pieces as they are after so many seconds. */
    void draw(Canvas c, int w, int h, double seconds) {
        if ("aurora".equals(p.deco)) {
            veil(c, w, h, seconds / 26, p.d1, .32f, 0);
            veil(c, w, h, seconds / 34, p.d3, .3f, .42f);
            veil(c, w, h, seconds / 21, p.d2, .26f, .2f);
        } else if ("stars".equals(p.deco)) {
            double t = seconds / 17 % 1;
            if (t > .94) {
                float k = (float) ((t - .94) / .06), x = w * (.78f - .5f * k), y = h * (.08f + .24f * k), tail = 110 * dp;
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(1.6f * dp);
                paint.setColor(0xFFFFFFFF);
                paint.setShader(new LinearGradient(x, y, x + tail, y - tail * .48f, Oklch.alpha(0xFFFFFF, .9 * (1 - k)), 0x00FFFFFF, Shader.TileMode.CLAMP));
                c.drawLine(x, y, x + tail, y - tail * .48f, paint);
                paint.setShader(null);
            }
        }
        for (Piece piece : pieces) {
            float t = (float) ((seconds / piece.period + piece.start) % 1), x = piece.x * w, y, turn = 0, scale = 1, opacity = piece.opacity;
            switch (piece.how) {
                case FALL:
                    x += piece.side * w * (t < .5f ? 2 * t : 1 - 1.6f * (t - .5f));
                    y = h * (-.08f + 1.16f * t);
                    turn = piece.spin * t;
                    break;
                case RISE:
                    x += Math.sin(t * Math.PI * 3) * 13 * dp;
                    y = h * (1.06f - 1.16f * t);
                    break;
                case POUR:
                    x += (.11f - .22f * t) * h * .5f;
                    y = h * (-.12f + 1.22f * t);
                    turn = 6;
                    break;
                case DRIFT:
                    x = w * (-.3f + 1.6f * t);
                    y = piece.y * h;
                    break;
                case BLINK: {
                    float k = 1 - Math.abs(2 * t - 1);
                    y = piece.y * h;
                    opacity *= .1f + .9f * k;
                    scale = .5f + .5f * k;
                    break;
                }
                case ROAM:
                    x += Math.sin(t * 2 * Math.PI) * piece.side * w;
                    y = piece.y * h + (float) Math.sin(t * 4 * Math.PI) * .05f * h;
                    opacity *= .08f + .92f * (float) Math.pow(Math.sin(t * 2 * Math.PI), 2);
                    break;
                default:
                    y = piece.y * h;
                    turn = 3.5f * (float) Math.sin(t * 2 * Math.PI);
            }
            Bitmap picture = pictures.get(piece.picture);
            float[] box = pictureBoxes.get(piece.picture);
            scale *= piece.size / box[0];
            matrix.setTranslate(-picture.getWidth() / 2f, -picture.getHeight() * box[1]);
            matrix.postScale(scale, scale);
            matrix.postRotate(turn);
            matrix.postTranslate(x, y);
            paint.setShader(null);
            paint.setColor(Oklch.alpha(0xFFFFFF, Math.max(0, Math.min(1, opacity))));
            c.drawBitmap(picture, matrix, paint);
        }
    }

    private void veil(Canvas c, int w, int h, double rounds, int color, float opacity, float offset) {
        float k = .5f - .5f * (float) Math.cos(rounds * Math.PI);
        glow(c, w * (.32f + offset + .2f * k), h * (.12f + .05f * k), w * (.5f + .07f * k), h * (.2f + .06f * k), -9 + 14 * k, color, opacity);
    }

    /** A little picture of the drawing for the colour chooser, about 40 x 40 around the middle. */
    static void chip(Canvas c, Palette palette) {
        Scene s = new Scene(palette, 1);
        Palette p = palette;
        switch (p.deco) {
            case "sakura": s.flower(PETAL, p.d1, p.d3).draw(c); break;
            case "mai": s.flower(ROUND_PETAL, p.d1, p.d3).draw(c); break;
            case "lavender": s.at(c, 0, 18, 0, .34f, 1, s.sprig()); break;
            case "cloud": s.at(c, 0, 3, 0, .38f, 1, q -> s.shape(q, CLOUD, 0xFFFFFFFF, 1)); break;
            case "daisy": s.daisy().draw(c); break;
            case "sea":
                for (int r = 14; r > 1; r -= 4) {
                    s.stroke(p.d1, 1.7f, 1);
                    s.rect.set(-r, 6 - r, r, 6 + r);
                    c.drawArc(s.rect, 180, 180, false, s.paint);
                }
                break;
            case "stars":
                s.shape(c, SPARK, p.d3, 1);
                s.circle(c, -9, 7, 1.2f, p.d1, 1);
                s.circle(c, 10, -8, 1.4f, p.d2, 1);
                break;
            case "neon":
                s.circle(c, 0, 0, 10, p.d3, 1);
                s.line(c, "M-10 2L10 2M-10 5L10 5M-10 8L10 8", p.raised, 1.4f, 1);
                s.line(c, "M-14 11L14 11", p.d1, 1.8f, 1);
                break;
            case "firefly":
                s.circle(c, 0, 0, 9, p.d1, .25f);
                s.circle(c, 0, 0, 3.5f, p.d1, 1);
                s.circle(c, -11, 8, 1.7f, p.d1, 1);
                break;
            case "snow": s.flake(p.d1).draw(c); break;
            case "aurora":
                s.line(c, "M-13 8C-8-10-3 6 2-6C6-10 11-8 13 2", p.d1, 4, .85f);
                s.line(c, "M-13 12C-7-2-2 10 4 0C8-4 12-2 13 7", p.d3, 2.5f, .8f);
                break;
            case "rain":
                s.circle(c, -5, 3, 7, p.d1, .7f);
                s.circle(c, 6, 5, 6, p.d2, .7f);
                s.circle(c, 2, -6, 5, p.d3, .65f);
                break;
            case "maple": s.shape(c, MAPLE, p.d1, 1); break;
            case "lantern": s.at(c, 0, 3, 0, .55f, 1, s.lantern(p.d1, p.d2)); break;
            default:
                s.stroke(p.d1, 1.5f, 1);
                c.drawCircle(-4, 3, 7, s.paint);
                c.drawCircle(7, -6, 4, s.paint);
        }
    }
}

package com.limelight.overlay;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.util.DisplayMetrics;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.io.FileOutputStream;
import java.util.Arrays;

/** Not a test: draws the keyboards into the folder named by KEYBOARD_PICTURES. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class KeyboardPictures {
    @Test public void draw() throws Exception {
        String folder = System.getenv("KEYBOARD_PICTURES");
        org.junit.Assume.assumeTrue(folder != null);
        Context context = ApplicationProvider.getApplicationContext();
        DisplayMetrics metrics = new DisplayMetrics();
        metrics.setTo(context.getResources().getDisplayMetrics());
        metrics.xdpi = metrics.ydpi = 150;
        metrics.densityDpi = 150;
        Mm mm = new Mm(metrics);
        for (KeyboardStyle style : KeyboardStyle.ALL) {
            KeyboardView view = new KeyboardView(context, mm, false, (code, down) -> { });
            view.setStyle(style, false, Arrays.asList("Copy", "Paste", "Undo", "Alt+Tab"));
            String theme = System.getenv("KEYBOARD_THEME");
            view.setLook(OverlayTheme.find(theme == null ? "glass" : theme), 100);
            float[] key = style.keySize(KeyboardStyle.LARGEST, 251, 178, view.across(), view.rows());
            boolean split = style.isSplit();
            int half = mm.w(key[0] * view.acrossView()), w = split ? mm.w(251) : half, h = Math.round(mm.h(key[1] * view.rows()) / (1 - view.toolShare()));
            view.bare = split;
            view.layout(0, 0, split ? half : w, h);
            if (System.getenv("KEYBOARD_PAGE") != null) {
                java.lang.reflect.Field page = KeyboardView.class.getDeclaredField("page");
                page.setAccessible(true);
                page.set(view, 1);
            }
            Bitmap picture = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(picture);
            canvas.drawColor(split ? 0xFF5B7FA0 : 0xFF0B0D11);
            view.picture(canvas, w, h, half);
            System.out.println(style.id + " " + key[0] + " x " + key[1] + " mm, " + view.countKeys() + " keys, " + h / mm.y);
            try (FileOutputStream out = new FileOutputStream(folder + "/" + style.id + ".png")) {
                picture.compress(Bitmap.CompressFormat.PNG, 100, out);
            }
        }
    }
}

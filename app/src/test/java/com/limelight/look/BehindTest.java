package com.limelight.look;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.Arrays;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, application = android.app.Application.class)
public class BehindTest {
    @Test
    public void noiseIsNoChangeButAMovingWindowIs() {
        int[] a = new int[28000], b;
        Arrays.fill(a, 0xFF406080);
        b = a.clone();
        assertFalse(Behind.differs(a, b));
        // What video compression does to a picture that stands still
        for (int i = 0; i < b.length; i++) b[i] = 0xFF406080 + (i % 3) * 0x010101;
        assertFalse(Behind.differs(a, b));
        // A blinking cursor can't be seen through the blur
        b = a.clone();
        for (int i = 0; i < 20; i++) b[i] = 0xFFFFFFFF;
        assertFalse(Behind.differs(a, b));
        for (int i = 0; i < 300; i++) b[i] = 0xFFFFFFFF;
        assertTrue(Behind.differs(a, b));
    }

    @Test
    public void blurKeepsAnEvenColourAndSoftensAnEdge() {
        int w = 40, h = 20;
        int[] a = new int[w * h], b = new int[w * h];
        Arrays.fill(a, 0xFF336699);
        Behind.box(a, b, w, h, 3);
        Behind.box(b, a, h, w, 3);
        for (int c : a) assertEquals(0xFF336699, c);
        for (int i = 0; i < a.length; i++) a[i] = i % w < w / 2 ? 0xFF000000 : 0xFFFFFFFF;
        Behind.box(a, b, w, h, 3);
        Behind.box(b, a, h, w, 3);
        int middle = a[10 * w + w / 2] & 255;
        assertTrue(middle > 90 && middle < 180);
    }
}

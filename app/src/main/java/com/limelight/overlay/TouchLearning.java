package com.limelight.overlay;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/**
 * Learns where the fingers of the user land on each letter. The keys stay where they are drawn, only the borders between
 * them move: that made typing on glass faster without more mistakes, while keys that move as well did not help (Findlater
 * and Wobbrock, CHI 2012).
 * <p>
 * It keeps how far off the middle of a key the taps are on average, as a share of a key, so it holds for any size. Nothing
 * about what was typed is kept.
 */
final class TouchLearning {
    /** The middle of a key always stays its own. */
    private static final float MOST = 0.3f, OUTLIER = 0.95f;
    private static final int KNOWN = 150;
    /** How many taps it takes before the average of a hand, or of a letter, counts for more than the assumption before. */
    private static final float HAND = 60, LETTER = 14;
    /** Fingers land a bit lower than the eye aims. */
    private static final float LOWER = 0.06f;
    private static final String LEFT = "QWERTASDFGZXCVB";

    private static final class Tap {
        final char letter;
        final float x, y, dx, dy;

        Tap(char letter, float x, float y, float dx, float dy) {
            this.letter = letter;
            this.x = x;
            this.y = y;
            this.dx = dx;
            this.dy = dy;
        }
    }

    private final float[] count = new float[26], meanX = new float[26], meanY = new float[26], offX = new float[26], offY = new float[26];
    private boolean stale = true;
    boolean changed;

    /** Letters of the current word. They count once it is finished, and not if they were erased. */
    private final ArrayDeque<Tap> waiting = new ArrayDeque<>();
    private Tap erased;

    /** How far off the middle of the key a tap for this letter lands, in keys. */
    float dx(char letter) {
        refresh();
        return offX[letter - 'A'];
    }

    float dy(char letter) {
        refresh();
        return offY[letter - 'A'];
    }

    /** A letter was tapped there, with the middle and the size of its key. */
    void tap(char letter, float x, float y, float middleX, float middleY, float width, float height) {
        Tap wrong = erased;
        erased = null;
        if (wrong != null && wrong.letter != letter) {
            // One letter erased and the one beside it typed: that tap was meant for this key, which says the most
            float dx = (wrong.x - middleX) / width, dy = (wrong.y - middleY) / height;
            if (Math.abs(dx) < 1.1f && Math.abs(dy) < 1.1f) add(letter, clamp(dx, 0.7f), clamp(dy, 0.7f), 3);
        }
        waiting.add(new Tap(letter, x, y, (x - middleX) / width, (y - middleY) / height));
        if (waiting.size() > 10) count(waiting.poll());
    }

    void backspace() {
        // Only right after the letter: whoever erases more has changed their mind
        erased = erased == null ? waiting.pollLast() : null;
        if (erased == null) waiting.clear();
    }

    /** The word is finished. */
    void settle() {
        // Single letters are steering or shortcuts, not typing
        if (waiting.size() > 1) for (Tap tap : waiting) count(tap);
        forget();
    }

    void forget() {
        waiting.clear();
        erased = null;
    }

    private void count(Tap tap) {
        add(tap.letter, tap.dx, tap.dy, 1);
    }

    private void add(char letter, float dx, float dy, float weight) {
        if (Math.abs(dx) > OUTLIER || Math.abs(dy) > OUTLIER) return;
        int i = letter - 'A';
        count[i] = Math.min(count[i] + weight, KNOWN);
        meanX[i] += (dx - meanX[i]) * weight / count[i];
        meanY[i] += (dy - meanY[i]) * weight / count[i];
        stale = changed = true;
    }

    private void refresh() {
        if (!stale) return;
        stale = false;
        for (int hand = 0; hand < 2; hand++) {
            float all = HAND, x = 0, y = HAND * LOWER;
            for (int i = 0; i < 26; i++) {
                if (handOf(i) != hand) continue;
                all += count[i];
                x += count[i] * meanX[i];
                y += count[i] * meanY[i];
            }
            for (int i = 0; i < 26; i++) {
                if (handOf(i) != hand) continue;
                offX[i] = clamp((count[i] * meanX[i] + LETTER * x / all) / (count[i] + LETTER), MOST);
                offY[i] = clamp((count[i] * meanY[i] + LETTER * y / all) / (count[i] + LETTER), MOST);
            }
        }
    }

    private static int handOf(int letter) {
        return LEFT.indexOf('A' + letter) >= 0 ? 0 : 1;
    }

    private static float clamp(float value, float most) {
        return Math.max(-most, Math.min(most, value));
    }

    @Override
    public String toString() {
        List<String> parts = new ArrayList<>();
        for (int i = 0; i < 26; i++) {
            if (count[i] >= 1) parts.add((char) ('A' + i) + ":" + (int) count[i] + ":" + Math.round(meanX[i] * 1000) + ":" + Math.round(meanY[i] * 1000));
        }
        return android.text.TextUtils.join(";", parts);
    }

    static TouchLearning from(String text) {
        TouchLearning learning = new TouchLearning();
        for (String part : text.split(";")) {
            String[] fields = part.split(":");
            if (fields.length != 4 || fields[0].length() != 1) continue;
            int i = fields[0].charAt(0) - 'A';
            if (i < 0 || i > 25) continue;
            try {
                learning.count[i] = Math.max(0, Math.min(KNOWN, Integer.parseInt(fields[1])));
                learning.meanX[i] = clamp(Integer.parseInt(fields[2]) / 1000f, OUTLIER);
                learning.meanY[i] = clamp(Integer.parseInt(fields[3]) / 1000f, OUTLIER);
            } catch (NumberFormatException e) {
                learning.count[i] = 0;
            }
        }
        return learning;
    }
}

package com.limelight.overlay;

import org.json.JSONArray;
import org.json.JSONException;

/**
 * Lets a finger turn the camera of a gamepad game as in a mobile game: as far as it swipes. A game turns at the speed the stick asks
 * for, so a swipe is kept as a way still to go, which the tilted stick pays off. That way slow swipes are not lost in the dead zone of
 * the game, and what was faster than it can turn follows a moment later.
 */
final class Swipe {
    /** What has to be known about a game. It is stored with the layout. */
    static final class Game {
        /** Percent: how far a swipe turns, and the same up and down compared to sideways. */
        int speed = 100, upright = 100;
        /** Percent of the tilt that the game ignores, and the power it raises the rest to, times 100. */
        int dead = 15, curve = 100;
        /** Milliseconds the camera may go on after the finger has stopped. */
        int coast = 120;

        boolean isUsual() {
            return speed == 100 && upright == 100 && dead == 15 && curve == 100 && coast == 120;
        }

        JSONArray toJson() {
            return new JSONArray().put(speed).put(upright).put(dead).put(curve).put(coast);
        }

        static Game fromJson(JSONArray a) throws JSONException {
            Game game = new Game();
            if (a == null) return game;
            game.speed = Math.max(10, Math.min(500, a.getInt(0)));
            game.upright = Math.max(10, Math.min(300, a.getInt(1)));
            game.dead = Math.max(0, Math.min(60, a.getInt(2)));
            game.curve = Math.max(50, Math.min(300, a.getInt(3)));
            game.coast = Math.max(0, Math.min(1000, a.getInt(4)));
            return game;
        }
    }

    /** Millimetres per second for which the stick goes all the way, and the seconds over which a movement is spread. */
    static final float FULL = 130, SMOOTH = 0.03f;
    /** Too little to tilt the stick for, in millimetres. */
    private static final float LEAST = 0.03f;

    Game game = new Game();
    /** The way still to go, in millimetres. */
    private float x, y;
    /** Millimetres per second that the stick has been asking for since then. */
    private float speed;
    private long since;
    /** From -1 to 1, y pointing down. */
    float tiltX, tiltY;

    void add(float dx, float dy) {
        dx *= game.speed / 100f;
        dy *= game.speed / 100f * game.upright / 100f;
        float far = (float) Math.hypot(x, y), back = far == 0 ? 0 : -(dx * x + dy * y) / far, late = far - FULL * SMOOTH;
        if (back > 0 && late > 0) {
            // Turning back drops what is late, and a finger that only trembles does not
            float keep = 1 - Math.min(late, 4 * back) / far;
            x *= keep;
            y *= keep;
        }
        x += dx;
        y += dy;
        far = (float) Math.hypot(x, y);
        float most = FULL * (SMOOTH + game.coast / 1000f);
        if (far > most) {
            x *= most / far;
            y *= most / far;
        }
    }

    /** Tilts the stick for the next few milliseconds. Returns whether there is more to go. */
    boolean step(long now) {
        float far = (float) Math.hypot(x, y), left = Math.max(0, far - speed * (now - since) / 1000f);
        since = now;
        if (far > 0) {
            x *= left / far;
            y *= left / far;
        }
        if (left < LEAST) {
            // Kept for a finger that creeps
            speed = tiltX = tiltY = 0;
            return false;
        }
        speed = Math.min(FULL, left / SMOOTH);
        float dead = game.dead / 100f, tilt = dead + (1 - dead) * (float) Math.pow(speed / FULL, 100f / game.curve);
        tiltX = x / left * tilt;
        tiltY = y / left * tilt;
        return true;
    }

    void stop() {
        x = y = speed = tiltX = tiltY = 0;
    }
}

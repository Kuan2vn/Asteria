package com.limelight.look;

import static org.junit.Assert.*;

import org.junit.Test;

import java.util.HashSet;
import java.util.Set;

/** Every scheme has to be readable in every kind of block, also with an accent of the user's own. */
public class PaletteTest {
    private static void assertReadable(String what, int text, int ground, double wanted) {
        assertTrue(what + " " + Oklch.contrast(text, ground), Oklch.contrast(text, ground) >= wanted);
    }

    private static void check(String id, Palette p) {
        for (int ground : new int[]{p.ground, p.card, p.raised, p.field}) {
            assertReadable(id + " text", p.text, ground, 7);
            assertReadable(id + " text2", p.text2, ground, 4.4);
            assertReadable(id + " hint", p.hint, ground, 3);
        }
        assertReadable(id + " accent", p.accent, p.card, 4.4);
        assertReadable(id + " on fill", p.onFill, p.fill, 4.4);
        assertReadable(id + " on chosen", p.onChosen, p.chosen, 4.4);
        assertReadable(id + " danger", p.danger, p.card, 4);
        assertEquals(id, p.light, Oklch.luminance(p.ground) > .4);
    }

    @Test public void allSchemesAreReadable() {
        for (Palette p : Palette.ALL) check(p.id, Palette.find(p.id));
    }

    @Test public void ownAccentsStayReadable() {
        for (Palette p : Palette.ALL) {
            for (int accent : new int[]{0xFF2F6BFF, 0xFFFFE14D, 0xFFE5484D, 0xFF101010, 0xFFFFFFFF, 0xFF2FBF71}) {
                check(p.id + " " + Integer.toHexString(accent), Palette.find(p.id).withAccent(accent));
            }
        }
    }

    @Test public void idsAreUniqueAndDefaultsExist() {
        Set<String> ids = new HashSet<>();
        for (Palette p : Palette.ALL) assertTrue(p.id, ids.add(p.id));
        assertTrue(ids.contains(Look.DEFAULT));
        assertTrue(ids.contains(Look.DEFAULT_DAY));
        assertFalse(Palette.find(Look.DEFAULT).light);
        assertTrue(Palette.find(Look.DEFAULT_DAY).light);
        // A scheme removed later must not break the app
        assertEquals(Look.DEFAULT, Palette.find("gone").id);
    }
}

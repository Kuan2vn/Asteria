package com.limelight;

import static com.limelight.QuickMenu.Item.*;
import static org.junit.Assert.*;

import android.content.Context;

import androidx.test.core.app.ApplicationProvider;

import com.limelight.overlay.Ui;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

@Config(sdk = {33}, shadows = {com.limelight.shadows.ShadowMoonBridge.class, com.limelight.shadows.ShadowGameManager.class})
@RunWith(RobolectricTestRunner.class)
public class QuickMenuTest {
    private static void assertComplete(QuickMenu menu) {
        Set<QuickMenu.Item> all = new HashSet<>(menu.quick);
        all.addAll(menu.other);
        assertEquals(QuickMenu.Item.values().length, menu.quick.size() + menu.other.size());
        assertEquals(QuickMenu.Item.values().length, all.size());
    }

    @Test public void freshInstallShowsWhatIsUsedMost() {
        QuickMenu menu = QuickMenu.parse("");
        assertComplete(menu);
        assertEquals(KEYBOARD, menu.quick.get(0));
        // Fills two rows of six and four rows of three
        assertEquals(13, menu.quick.size());
        assertTrue(menu.other.contains(SERVER_COMMANDS));
    }

    @Test public void idsAreUniqueAndSafeToStore() {
        Set<String> ids = new HashSet<>();
        for (QuickMenu.Item item : QuickMenu.Item.values()) {
            assertTrue(item.id, item.id.matches("[a-z_]+"));
            assertTrue(item.id, ids.add(item.id));
        }
    }

    @Test public void orderSurvivesStoring() {
        QuickMenu menu = QuickMenu.parse(QuickMenu.format(Arrays.asList(ROTATE, KEYBOARD), Arrays.asList(ZOOM, DOCK)));
        assertComplete(menu);
        assertEquals(Arrays.asList(ROTATE, KEYBOARD), menu.quick.subList(0, 2));
        assertEquals(Arrays.asList(ZOOM, DOCK), menu.other.subList(0, 2));
    }

    @Test public void unknownDoubleAndNewEntriesAreHandled() {
        QuickMenu menu = QuickMenu.parse("gone,stats,stats,|,stats,keyboard");
        assertComplete(menu);
        assertEquals(STATS, menu.quick.get(0));
        assertEquals(KEYBOARD, menu.other.get(0));
        // Not in the stored text, so it takes its usual place
        assertTrue(menu.quick.contains(GAMEPAD));
    }

    @Test public void everythingCanGoToOneSide() {
        QuickMenu menu = QuickMenu.parse(QuickMenu.format(Arrays.asList(), Arrays.asList(QuickMenu.Item.values())));
        assertTrue(menu.quick.isEmpty());
        assertComplete(menu);
        menu = QuickMenu.parse(QuickMenu.format(Arrays.asList(QuickMenu.Item.values()), Arrays.asList()));
        assertTrue(menu.other.isEmpty());
        assertComplete(menu);
    }

    @Test public void arrangingIsKeptAndCanBeReset() {
        Context context = ApplicationProvider.getApplicationContext();
        QuickMenuArranger arranger = new QuickMenuArranger(new Ui(context));
        arranger.switchSection(KEYBOARD);
        arranger.switchSection(ROTATE);
        QuickMenu menu = QuickMenu.load(context);
        assertComplete(menu);
        assertEquals(KEYBOARD, menu.other.get(0));
        assertEquals(ROTATE, menu.quick.get(menu.quick.size() - 1));

        assertFalse("above the first heading", arranger.move(3, 0));
        assertTrue(arranger.move(arranger.indexOf(ROTATE), 1));
        assertEquals(ROTATE, QuickMenu.load(context).quick.get(0));

        arranger.reset();
        assertEquals(QuickMenu.parse("").quick, QuickMenu.load(context).quick);
    }
}

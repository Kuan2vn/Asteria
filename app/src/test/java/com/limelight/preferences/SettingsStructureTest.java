package com.limelight.preferences;

import static org.junit.Assert.*;

import org.junit.Test;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import java.io.File;
import java.util.HashSet;
import java.util.Set;

import javax.xml.parsers.DocumentBuilderFactory;

/** Every setting must be reachable: the pages are found through the category keys. */
public class SettingsStructureTest {
    private static final String NS = "http://schemas.android.com/apk/res/android";

    @Test public void everyPageHasALinkAndKeysAreUnique() throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        Element root = factory.newDocumentBuilder().parse(new File("src/main/res/xml/preferences.xml")).getDocumentElement();
        Set<String> keys = new HashSet<>(), pages = new HashSet<>(), links = new HashSet<>();
        NodeList all = root.getElementsByTagName("*");
        for (int i = 0; i < all.getLength(); i++) {
            Element e = (Element) all.item(i);
            String key = e.getAttributeNS(NS, "key");
            assertFalse(e.getTagName() + " has no key", key.isEmpty());
            assertTrue("duplicate " + key, keys.add(key));
            if (e.getTagName().equals("PreferenceCategory")) {
                assertEquals(key, 2, key.split("\\.").length);
                assertSame("categories are not nested", root, e.getParentNode());
                pages.add(key.split("\\.")[0]);
            } else {
                assertEquals(key, "PreferenceCategory", ((Element) e.getParentNode()).getTagName());
                if (key.startsWith("open.")) {
                    links.add(key.substring("open.".length()));
                }
            }
        }
        for (int i = 0; i < all.getLength(); i++) {
            Element e = (Element) all.item(i);
            String master = e.getAttributeNS(NS, "dependency");
            if (!master.isEmpty()) {
                // Details come below their main setting, in the same section
                boolean above = false;
                for (Node n = e.getPreviousSibling(); n != null; n = n.getPreviousSibling()) {
                    above |= n instanceof Element && ((Element) n).getAttributeNS(NS, "key").equals(master);
                }
                assertTrue(e.getAttributeNS(NS, "key") + " is not below " + master, above);
            }
        }
        assertTrue(pages.remove("main"));
        // Opened from the lists of the same setting
        assertTrue(pages.remove("custom"));
        assertEquals(pages, links);
    }

    /** A shortcut to a setting that is gone would silently disappear. */
    @Test public void planOnlyNamesExistingSettings() throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        Element root = factory.newDocumentBuilder().parse(new File("src/main/res/xml/preferences.xml")).getDocumentElement();
        Set<String> sections = new HashSet<>(), settings = new HashSet<>();
        NodeList all = root.getElementsByTagName("*");
        for (int i = 0; i < all.getLength(); i++) {
            Element e = (Element) all.item(i);
            (e.getTagName().equals("PreferenceCategory") ? sections : settings).add(e.getAttributeNS(NS, "key"));
        }
        for (String key : SettingsPlan.ADVANCED) assertTrue(key, settings.contains(key));
        for (String key : SettingsPlan.MENU.keySet()) assertTrue(key, settings.contains(key));
        for (String section : SettingsPlan.RELATED.keySet()) {
            assertTrue(section, sections.contains(section));
            for (String key : SettingsPlan.RELATED.get(section)) assertTrue(section + " -> " + key, settings.contains(key));
        }
    }

    @Test public void searchIgnoresAccents() {
        assertEquals("do tre va do muot", StreamSettings.SettingsFragment.searchable("Độ trễ và độ mượt"));
    }
}

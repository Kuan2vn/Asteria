package com.limelight.utils;

import com.google.gson.Gson;

import java.util.List;
import java.util.ArrayList;

public class KeyConfigHelper {
    public static class ShortcutFile {
        public List<Shortcut> data;
        
        // Default constructor for Gson
        public ShortcutFile() {
            this.data = new ArrayList<>();
        }
        public ShortcutFile(List<Shortcut> data) {
            this.data = data;
        }
    }

    public static class Shortcut {
        public String id;
        public String name;
        public boolean sticky = false;  // Default to false
        public List<String> keys;

        // Default constructor for Gson
        public Shortcut() {
            this.keys = new ArrayList<>();
        }
        
        public Shortcut(String id, String name, boolean sticky, List<String> keys) {
            this.id = id;
            this.name = name;
            this.sticky = sticky;
            this.keys = keys;
        }
    }

    /** Windows keys of a shortcut, given as "0x.." or as the name of a constant in KeyMapper. */
    public static short[] toCodes(Shortcut shortcut) {
        short[] codes = new short[shortcut.keys.size()];
        for (int i = 0; i < codes.length; i++) {
            String key = shortcut.keys.get(i);
            if (key.startsWith("0x")) {
                codes[i] = (short) Integer.parseInt(key.substring(2), 16);
            } else if (key.startsWith("VK_")) {
                try {
                    codes[i] = (short) KeyMapper.class.getDeclaredField(key).getInt(null);
                } catch (ReflectiveOperationException e) {
                    throw new IllegalArgumentException("Unknown key code: " + key, e);
                }
            } else {
                throw new IllegalArgumentException("Unknown key code: " + key);
            }
        }
        return codes;
    }

    public static ShortcutFile parseShortcutFile(String json) {
        Gson gson = new Gson();
        return gson.fromJson(json, ShortcutFile.class);
    }
}

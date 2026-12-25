package com.limelight.look;

import static com.limelight.look.Oklch.*;

import com.limelight.R;

/**
 * Colour schemes, taken over from Cone. Dark ones are written down; light ones are computed from hues, because a light
 * scheme is not a dark one with the background swapped: nearly white page with two faint glows, white cards, a vivid
 * accent, and a pale patch of the accent behind what is chosen.
 */
public final class Palette {
    private static final int WHITE = 0xFFFFFFFF;
    private static final int NONE = 0;

    public final String id;
    /** Resource id, or 0 when {@link #label} is a proper name. */
    public final int name;
    public final String label;
    public final boolean light;
    /** Kind of drawing behind the pages, null for none, and its three colours. */
    public final String deco;
    public final int d1, d2, d3;

    private final String recipe;
    private boolean ready;

    /** The page: one colour, or two or three that run into each other. */
    public int[] page;
    /** Faint lights in the corners of the page. */
    public int glow1, glow2, glow3;
    public int ground, card, raised, field, line, text, text2, hint;
    /** Accent that can be read as text. */
    public int accent;
    /** Vivid accent for solid areas, and the text on it. */
    public int fill, onFill;
    /** What is chosen, and the text on it. */
    public int chosen, onChosen;
    /** Colour of shadows. */
    public int shade;
    public int danger;

    private Palette(String id, int name, String label, boolean light, String recipe, String deco) {
        this.id = id;
        this.name = name;
        this.label = label;
        this.light = light;
        this.recipe = recipe;
        String[] d = deco == null ? null : deco.split(" ");
        this.deco = d == null ? null : d[0];
        d1 = d == null ? 0 : hex(d[1]);
        d2 = d == null ? 0 : hex(d[2]);
        d3 = d == null ? 0 : hex(d[3]);
    }

    private static int hex(String text) {
        return 0xFF000000 | Integer.parseInt(text, 16);
    }

    /** Five levels from the ground up, three levels of text, accent. */
    private static Palette dark(String id, int name, String label, String recipe) {
        return new Palette(id, name, label, false, recipe, null);
    }

    /** Keys as explained in {@link #computeLight}. */
    private static Palette light(String id, int name, String label, String recipe) {
        return new Palette(id, name, label, true, recipe, null);
    }

    private static Palette drawn(String id, int name, boolean light, String recipe, String deco) {
        return new Palette(id, name, null, light, recipe, deco);
    }

    /** The ids are stored, so they must not change. */
    public static final Palette[] ALL = {
            drawn("hanami", R.string.pal_hanami, true, "page=238,.016 bloom=.05,235,.055,356 t=278 fill=.7,.2,358 more=245,300", "sakura f78fb9 ffcadd e56e9c"),
            drawn("hoamai", R.string.pal_hoamai, true, "page=92,.032 bloom=.11,91,.06,58 card=fffefa t=30 fill=.645,.23,27 more=72,152", "mai fbc62e ffe07d ee9322"),
            drawn("oaihuong", R.string.pal_oaihuong, true, "page=300,.012 bloom=.055,298,.048,338 t=292 fill=.65,.2,294 more=350,192", "lavender a896ea cdbdf7 93be8b"),
            drawn("mayhong", R.string.pal_mayhong, true, "pages=.952,.042,55,.942,.05,2,.945,.04,285 t=325 fill=.69,.21,4 more=296,45", "cloud ffffff fff0f5 fffaf0"),
            drawn("dongco", R.string.pal_dongco, true, "pages=.935,.05,232,.972,.022,160,.972,.05,116 t=152 fill=.72,.19,145 more=78,245", "daisy ffffff ffcf4a 86cb6c"),
            drawn("songbien", R.string.pal_songbien, true, "pages=.982,.022,86,.968,.026,150,.955,.03,222 bloom=.055,76,.045,225 card=fffefb t=248 fill=.66,.155,242 more=32,190", "sea 6fb0de bfe0ef 4b8fc4"),
            drawn("sakuradem", R.string.pal_sakuradem, false, "1a0f1d 221427 321d38 45294c 5b415f fdf0f6 c9a9be 988192 ff9ec4", "sakura e77fa8 8a4a6b ffd1e1"),
            drawn("ngansao", R.string.pal_ngansao, false, "0a0d22 10142e 1a2044 282f5c 3f466f f2f4ff a6afd6 8186a4 ffd479", "stars ffffff 8fa2ff ffe3a3"),
            drawn("neon", R.string.pal_neon, false, "140a2c 1b0f39 2a1854 3c2472 523c80 fcefff bba3dc 907faa ff5fd2", "neon ff4fc3 35e0ff ffc24b"),
            drawn("domdom", R.string.pal_domdom, false, "0a1410 0f1c16 172b21 223d2f 3a5245 f0f8ee 9fb9a6 798c80 e5e76a", "firefly e9f07a 12261c 1b3527"),
            drawn("tuyetdem", R.string.pal_tuyetdem, false, "0f1a2c 152238 1f304c 2d4265 435676 f3f8ff a7bad4 8491a6 9fd8ff", "snow e8f4ff 5e7ca6 1a2b45"),
            drawn("cucquang", R.string.pal_cucquang, false, "08151c 0d1e27 142d38 1f404d 35545f ecfbf8 9abdbf 768e92 6ff0c0", "aurora 3cf2a8 3fa9f5 a66bff"),
            drawn("muapho", R.string.pal_muapho, false, "0e111b 141926 1f2638 2d374f 434c62 eff3fb a3aec6 818798 ffb35c", "rain ffb35c 5bc8ff ff6fa8"),
            drawn("laphong", R.string.pal_laphong, false, "1b0e0a 24140e 351e15 4a2b1e 5f4235 fdf2e9 c9aa97 988175 ff9248", "maple e4572e f29e38 a63a1e"),
            drawn("denlong", R.string.pal_denlong, false, "1b090d 250e13 38161d 4f212a 63393f fff3e6 d0a9a3 9b7f7c ffc24d", "lantern e8413a ffb347 7a1b1f"),
            drawn("daybien", R.string.pal_daybien, false, "061824 0a2231 103347 1a485f 325b6f e9f9ff 96bccb 7b95a1 5fe0e6", "bubble 9be7f0 1f6e86 2fa58c"),

            light("light", R.string.pal_light, null, "page=85,.014 bloom=.05,78,.042,40 card=fffdf9 t=50 fill=.71,.18,45 more=175,88"),
            light("snow", R.string.pal_snow, null, "lead=f6f6f8 t=285 ct=.004 fill=.62,.195,256 more=22,148"),
            light("sky", R.string.pal_sky, null, "page=248,.01 bloom=.045,245,.038,300 t=262 fill=.65,.19,254 more=58,355"),
            light("cobalt", R.string.pal_cobalt, null, "page=268,.008 bloom=.045,268,.04,45 t=270 fill=.57,.245,263 more=32,192"),
            light("lagoon", R.string.pal_lagoon, null, "page=205,.014 bloom=.055,202,.045,98 t=218 fill=.71,.125,208 more=38,82"),
            light("mint", R.string.pal_mint, null, "page=168,.014 bloom=.06,166,.065,125 t=168 fill=.74,.155,163 more=48,240"),
            light("sakura", R.string.pal_sakura, null, "page=355,.012 bloom=.048,356,.042,62 t=355 fill=.68,.21,4 more=135,312"),
            light("peach", R.string.pal_peach, null, "page=52,.014 bloom=.062,62,.045,14 t=38 fill=.71,.19,38 more=2,182"),
            light("lavender", R.string.pal_lavender, null, "page=300,.012 bloom=.055,298,.048,338 t=292 fill=.65,.2,294 more=350,192"),
            light("passion", R.string.pal_passion, null, "page=102,.032 bloom=.11,101,.05,350 t=312 fill=.62,.22,310 more=38,168"),
            light("salt", R.string.pal_salt, null, "page=72,.016 bloom=.055,74,.04,42 card=fffdf8 t=48 fill=.69,.135,58 more=155,88"),
            light("redwhite", R.string.pal_redwhite, null, "page=20,.006 bloom=.04,18,.03,40 t=18 ct=.035 fill=.655,.235,19 more=252,148"),
            light("ghlight", NONE, "GitHub Light", "lead=f6f8fa t=250 text=1f2328,59636e solid=0969da"),
            light("onelight", NONE, "One Light", "lead=fafafa t=275 text=383a42,696c77 solid=4078f2"),
            light("latte", NONE, "Catppuccin Latte", "lead=eff1f5 bloom=.04,305,.038,262 t=280 text=4c4f69,5c5f77 solid=8839ef"),
            light("dawn", NONE, "Rosé Pine Dawn", "lead=faf4ed bloom=.035,28,.05,82 card=fffaf3 t=285 text=575279,6a6588 solid=d7827e"),
            light("flexlight", NONE, "Flexoki", "lead=fffcf0 bloom=.045,96,.03,180 card=fffefa t=95 text=100f0f,6f6e69 solid=24837b"),
            light("sollight", NONE, "Solarized Light", "lead=fdf6e3 bloom=.055,88,.03,205 card=fffcf3 t=220 text=073642,586e75 solid=268bd2"),
            light("everlight", NONE, "Everforest Light", "lead=f8f5e4 bloom=.06,112,.045,78 card=fffbef t=230 text=3a464c,5c6a72 solid=8da101"),
            light("gruvlight", NONE, "Gruvbox Light", "lead=f9f5d7 bloom=.07,92,.05,62 card=fffdf0 t=60 text=3c3836,665c54 solid=d65d0e"),
            light("nordlight", R.string.pal_nordlight, null, "lead=eceff4 bloom=.03,235,.03,290 t=265 text=2e3440,4c566a solid=5e81ac"),

            dark("coral", R.string.pal_coral, null, "0b0c22 13142e 1c1d3d 28294f 383a66 f3f1ff b9b6d8 8f8cb4 ffb38a"),
            dark("warm", R.string.pal_warm, null, "0e0c0b 171412 211d1a 2d2823 3b342e f6f1ec bdb2a7 93877c ff8a1f"),
            dark("oled", R.string.pal_oled, null, "000000 0b0a09 161412 221f1b 312c27 f6f1ec bdb2a7 93877c ff8a1f"),
            dark("mono", R.string.pal_mono, null, "0e0e0f 161617 202022 2c2c2f 3c3c40 f4f4f5 b8b8bd 8b8b92 e8e8ea"),
            dark("artemis", R.string.pal_artemis, null, "121318 1b1e25 23272f 2d323d 414755 f2f4f8 c3c8d2 a9b0bd b8a6ff"),
            dark("leaf", R.string.pal_leaf, null, "0a0a0a 121212 1f1f1f 2a2a2a 3d3d3d ffffff b8b8b8 909090 1ed760"),
            dark("amber", R.string.pal_amber, null, "15181a 1d2124 282d31 343a3f 474f55 f3f4f5 b9c0c5 8d969c e5a00d"),
            dark("redblack", R.string.pal_redblack, null, "0f0f0f 181818 242424 323232 454545 f1f1f1 b4b4b4 909090 ff3b4e"),
            dark("cinema", R.string.pal_cinema, null, "130a0b 1c1011 291819 382224 4b2e31 f8ecea ccb0ae a08482 ff5a52"),
            dark("ocean", R.string.pal_ocean, null, "07131a 0d1c25 152a35 1f3846 2f4c5d eaf6f8 abc6cf 7f9ea9 2dd4bf"),
            dark("mocha", NONE, "Catppuccin Mocha", "11111b 1e1e2e 28283a 363749 494b60 cdd6f4 bac2de 9399b2 cba6f7"),
            dark("macchiato", NONE, "Catppuccin Macchiato", "181926 24273a 2f3348 3c4058 51566f cad3f5 b8c0e0 939ab7 f5a97f"),
            dark("tokyo", NONE, "Tokyo Night", "16161e 1a1b26 24283b 2f344d 3f4668 d5dcfb a9b1d6 787c99 7aa2f7"),
            dark("dracula", NONE, "Dracula", "21222c 282a36 343746 44475a 585b74 f8f8f2 c3c5d6 8a90b2 ff79c6"),
            dark("nord", NONE, "Nord", "272c36 2e3440 3b4252 434c5e 566076 eceff4 d0d7e3 9aa5b8 88c0d0"),
            dark("gruvbox", NONE, "Gruvbox", "1d2021 282828 32302f 3c3836 504945 ebdbb2 d5c4a1 a89984 fabd2f"),
            dark("rose", NONE, "Rosé Pine", "191724 1f1d2e 26233a 312e48 403d5a e0def4 b3afcc 908caa ebbcba"),
            dark("moon", NONE, "Rosé Pine Moon", "1d1b2e 232136 2a273f 393552 4c4868 e0def4 b9b5d0 908caa c4a7e7"),
            dark("kanagawa", NONE, "Kanagawa", "16161d 1f1f28 2a2a37 363646 4a4a5e dcd7ba c8c093 928f85 7e9cd8"),
            dark("ghdark", NONE, "GitHub Dark", "0d1117 151b23 212830 2d343d 3d444d f0f6fc b7bfc8 9198a1 4493f8"),
            dark("monokai", NONE, "Monokai Pro", "19181a 221f22 2d2a2e 403e41 5b595c fcfcfa c1c0c0 939293 ffd866"),
            dark("nightowl", NONE, "Night Owl", "010e1a 011627 0b2539 163650 26506f d6deeb a9bccf 7f97ad 7fdbca"),
            dark("vesper", NONE, "Vesper", "0b0b0b 101010 1c1c1c 282828 3a3a3a ffffff b4b4b4 8f8f8f ffc799"),
            dark("poimandres", NONE, "Poimandres", "14161f 1b1e28 252937 303340 454a5e e4f0fb a6accd 8087a8 5de4c7"),
            dark("onedark", NONE, "One Dark", "1b1f25 21252b 2a2f37 363c47 4a5160 dfe3ea abb2bf 828997 61afef"),
            dark("forest", NONE, "Everforest", "232a2e 2d353b 343f44 3d484d 4f5b61 e0d6b8 b6b8a2 9da9a0 a7c080"),
            dark("soldark", NONE, "Solarized Dark", "00222b 002b36 073642 14444f 2a5862 eee8d5 a9b7b7 839496 2aa198"),
            dark("flexdark", NONE, "Flexoki Dark", "100f0f 1c1b1a 282726 343331 4b4946 e6e4d9 b7b5ac 878580 da702c"),
            dark("synth", NONE, "Synthwave", "1d1628 241b2f 30243f 412f56 574173 ffffff cbb8e6 9d88bd ff7edb"),
    };

    public static Palette find(String id) {
        for (Palette palette : ALL) {
            if (palette.id.equals(id)) return palette.ready();
        }
        return find(Look.DEFAULT);
    }

    public Palette ready() {
        if (!ready) {
            if (light) computeLight();
            else computeDark();
            ready = true;
        }
        return this;
    }

    private void computeDark() {
        String[] parts = recipe.split(" ");
        int[] c = new int[parts.length];
        for (int i = 0; i < c.length; i++) c[i] = hex(parts[i]);
        ground = c[0];
        page = new int[]{ground};
        card = mix(c[1], c[2], .4);
        field = c[2];
        raised = c[3];
        line = c[4];
        text = reach(c[5], WHITE, c[3], 8);
        text2 = reach(c[6], text, c[3], 5.5);
        hint = reach(c[7], text, c[3], 4.5);
        fill = c[8];
        onFill = contrast(fill, 0xFF160B00) > contrast(fill, WHITE) ? 0xFF160B00 : WHITE;
        accent = reach(fill, WHITE, c[3], 4.5);
        chosen = mix(card, fill, .2);
        onChosen = reach(fill, WHITE, chosen, 4.6);
        glow1 = alpha(fill, .17);
        glow2 = alpha(turn(fill, 70), .13);
        glow3 = alpha(turn(fill, -60), .11);
        shade = 0xFF000000;
        danger = reach(0xFFFF6F61, WHITE, c[3], 4.5);
    }

    private String part(String key) {
        for (String part : recipe.split(" ")) {
            if (part.startsWith(key + "=")) return part.substring(key.length() + 1);
        }
        return null;
    }

    private static double[] numbers(String text) {
        if (text == null) return new double[0];
        String[] parts = text.split(",");
        double[] out = new double[parts.length];
        for (int i = 0; i < out.length; i++) out[i] = Double.parseDouble(parts[i]);
        return out;
    }

    /**
     * page: hue and chroma, pages: three colours across the page, lead: a published page colour; bloom: chroma and hue of
     * the two glows; t: hue of the text, ct: its chroma, text: published text colours; fill or solid: the accent.
     */
    private void computeLight() {
        double[] own = numbers(part("page")), many = numbers(part("pages")), bloom = numbers(part("bloom"));
        double hue = Double.parseDouble(part("t")), ct = part("ct") == null ? .05 : Double.parseDouble(part("ct"));
        if (part("lead") != null) {
            page = new int[]{hex(part("lead"))};
        } else if (many.length > 0) {
            page = new int[]{color(many[0], many[1], many[2]), color(many[3], many[4], many[5]), color(many[6], many[7], many[8])};
        } else {
            page = new int[]{color(.983, own[1], own[0])};
        }
        ground = page[page.length / 2];
        card = part("card") == null ? WHITE : hex(part("card"));
        int lit1 = bloom.length > 0 ? color(.945, bloom[0], bloom[1]) : ground, lit2 = bloom.length > 0 ? color(.945, bloom[2], bloom[3]) : ground;
        glow1 = bloom.length > 0 ? lit1 : 0;
        glow2 = bloom.length > 0 ? lit2 : 0;
        glow3 = bloom.length > 0 ? alpha(lit1, .6) : 0;

        double[] f = numbers(part("fill"));
        int raw = part("solid") != null ? hex(part("solid")) : color(f[0], f[1], f[2]);
        double[] accentParts = of(raw);
        double c = accentParts[1], h = accentParts[2];
        // White on the accent, or dark when white would need a dull accent
        int full = deepen(raw, 3, WHITE);
        boolean white = of(full)[0] > accentParts[0] - .045;
        fill = white ? deepen(raw, 4.5, WHITE) : raw;
        onFill = white ? WHITE : color(.27, .06, h);
        chosen = color(.93, Math.min(.055, c * .35), h);
        raised = color(.95, Math.min(.026, c * .2), h);
        field = color(.965, Math.min(.018, c * .15), h);
        line = color(.87, Math.min(.045, c * .3), h);
        int[] grounds = {page[0], page[page.length - 1], lit1, lit2, card, chosen, raised};
        String[] published = part("text") == null ? null : part("text").split(",");
        text = published == null ? color(.3, ct, hue) : deepen(hex(published[0]), 7, grounds);
        text2 = deepen(published == null ? color(.475, ct * .9, hue) : hex(published[1]), 5, grounds);
        hint = deepen(color(.56, ct * .8, hue), 4.5, grounds);
        accent = deepen(raw, 4.5, grounds);
        onChosen = deepen(raw, 4.6, chosen);
        shade = color(.62, Math.min(.12, c * .7), h);
        danger = deepen(0xFFB3261E, 4.6, grounds);
    }

    /** The same scheme with an accent of the user's own. */
    Palette withAccent(int own) {
        Palette copy = new Palette(id, name, label, light, light ? recipe.replaceAll("(fill|solid)=\\S+", "solid=" + String.format("%06x", own & 0xFFFFFF)) :
                recipe.substring(0, recipe.lastIndexOf(' ') + 1) + String.format("%06x", own & 0xFFFFFF),
                deco == null ? null : String.format("%s %06x %06x %06x", deco, d1 & 0xFFFFFF, d2 & 0xFFFFFF, d3 & 0xFFFFFF));
        return copy.ready();
    }

    public String title(android.content.Context context) {
        return label != null ? label : context.getString(name);
    }
}

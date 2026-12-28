package com.limelight.overlay;

import static com.limelight.overlay.InputCodes.*;
import static com.limelight.overlay.OverlayItem.*;
import static com.limelight.overlay.OverlayItem.PAD_LEFT;
import static com.limelight.overlay.OverlayItem.PAD_RIGHT;

import com.limelight.R;

import java.util.List;
import java.util.Locale;

/**
 * Arrangements for kinds of games. A copy of a real gamepad is hard to play on glass, so these follow what the players of
 * Better xCloud share for touch: everything lies in a ring around the resting thumb, the shoulder buttons come down to
 * it, firing and aiming are one finger, and pushing the stick beyond its rim runs. Games of one kind mostly differ in
 * which button attacks, dodges and runs, so that is what tells the presets apart.
 */
final class LayoutPresets {
    /** One card of the gallery. */
    static final class Preset {
        final int template, group, name, hint;
        /** Shown to the player, each with other names of the game after a bar. A name after "=" has to match in full. */
        final String[] games;

        private Preset(int template, int group, int name, int hint, String... games) {
            this.template = template;
            this.group = group;
            this.name = name;
            this.hint = hint;
            this.games = games;
        }

        static String shown(String game) {
            return game.split("\\|")[0].replace("=", "");
        }

        /** The one of the games that an app of the host with this name is, or null. */
        String gameOf(String app) {
            String plain = app == null ? "" : plain(app);
            for (String game : games) {
                for (String name : game.split("\\|")) {
                    if (name.startsWith("=") ? plain.equals(plain(name)) : plain.contains(plain(name))) return shown(game);
                }
            }
            return null;
        }

        private static String plain(String name) {
            return name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
        }
    }

    /** Goes up when buttons of presets get other places. */
    static final int VERSION = 2;

    static final int[] GROUPS = {R.string.ov_group_shoot, R.string.ov_group_melee, R.string.ov_group_role, R.string.ov_group_race, R.string.ov_group_plain};

    static final Preset[] ALL = {
            new Preset(OverlayLayout.SHOOTER, 0, R.string.ov_layout_shooter, R.string.ov_layout_shooter_hint,
                    "Call of Duty: WWII|Call of Duty", "Resident Evil Village|Resident Evil 8"),
            new Preset(OverlayLayout.LEFT_AIM, 0, R.string.ov_layout_left_aim, R.string.ov_layout_left_aim_hint),
            new Preset(OverlayLayout.THIRD_PERSON, 0, R.string.ov_layout_third, R.string.ov_layout_third_hint,
                    "=Control|Control Ultimate Edition", "Uncharted"),
            new Preset(OverlayLayout.STEALTH, 0, R.string.ov_layout_stealth, R.string.ov_layout_stealth_hint, "The Last of Us", "Hitman"),
            new Preset(OverlayLayout.OPEN_WORLD, 0, R.string.ov_layout_open, R.string.ov_layout_open_hint,
                    "GTA V|Grand Theft Auto V|GTA 5", "Red Dead Redemption 2|RDR2"),
            new Preset(OverlayLayout.CLAW, 0, R.string.ov_layout_claw, R.string.ov_layout_claw_hint),
            new Preset(OverlayLayout.ACTION, 1, R.string.ov_layout_action, R.string.ov_layout_action_hint, "Elden Ring", "Sekiro"),
            new Preset(OverlayLayout.AXE, 1, R.string.ov_layout_axe, R.string.ov_layout_axe_hint, "God of War Ragnarök|God of War"),
            new Preset(OverlayLayout.SWORD, 1, R.string.ov_layout_sword, R.string.ov_layout_sword_hint,
                    "The Witcher 3|Witcher 3", "Batman: Arkham Knight|Arkham Knight"),
            new Preset(OverlayLayout.BRAWL, 1, R.string.ov_layout_brawl, R.string.ov_layout_brawl_hint, "Yakuza 0", "Control Resonant"),
            new Preset(OverlayLayout.SKILLS, 1, R.string.ov_layout_skills, R.string.ov_layout_skills_hint,
                    "Marvel's Spider-Man 2|Spider-Man", "Stellar Blade"),
            new Preset(OverlayLayout.STYLISH, 1, R.string.ov_layout_stylish, R.string.ov_layout_stylish_hint, "Devil May Cry 5|Devil May Cry"),
            new Preset(OverlayLayout.GHOST, 1, R.string.ov_layout_ghost, R.string.ov_layout_ghost_hint, "Phantom Blade Zero"),
            new Preset(OverlayLayout.MAGIC, 2, R.string.ov_layout_magic, R.string.ov_layout_magic_hint, "Hogwarts Legacy"),
            new Preset(OverlayLayout.TURNS, 2, R.string.ov_layout_turns, R.string.ov_layout_turns_hint,
                    "Persona 5 Royal|Persona 5", "Persona 3 Reload|Persona 3"),
            new Preset(OverlayLayout.TACTICS, 2, R.string.ov_layout_tactics, R.string.ov_layout_tactics_hint, "Baldur's Gate 3"),
            new Preset(OverlayLayout.RACING, 3, R.string.ov_layout_racing, R.string.ov_layout_racing_hint, "Forza Horizon 5|Forza"),
            new Preset(OverlayLayout.KOMBAT, 3, R.string.ov_layout_kombat, R.string.ov_layout_kombat_hint, "Mortal Kombat 11|Mortal Kombat"),
            new Preset(OverlayLayout.FIGHTING, 3, R.string.ov_layout_fighting, R.string.ov_layout_fighting_hint),
            new Preset(OverlayLayout.FEW, 4, R.string.ov_layout_few, R.string.ov_layout_few_hint, "Megabonk"),
            new Preset(OverlayLayout.PSP, 4, R.string.ov_layout_psp, R.string.ov_layout_psp_hint),
            new Preset(OverlayLayout.GAMEPAD, 4, R.string.ov_layout_gamepad_only, R.string.ov_layout_gamepad_only_hint),
            new Preset(OverlayLayout.GAMEPAD_AND_SHORTCUTS, 4, R.string.ov_layout_gamepad, R.string.ov_layout_gamepad_hint),
            new Preset(OverlayLayout.KEYBOARD_AND_MOUSE, 4, R.string.ov_layout_keys, R.string.ov_layout_keys_hint),
            new Preset(OverlayLayout.EMPTY, 4, R.string.ov_layout_empty, R.string.ov_layout_empty_hint)};

    /** The preset for an app of the host, or null. */
    static Preset forApp(String name) {
        for (Preset preset : ALL) {
            if (preset.gameOf(name) != null) return preset;
        }
        return null;
    }

    /** The preset a layout was made from, or null. Copies of it end with a number. */
    static Preset named(Ui ui, String layout) {
        String name = layout.replaceAll(" \\d+$", "");
        for (Preset preset : ALL) {
            if (ui.string(preset.name).equals(name)) return preset;
        }
        return null;
    }

    /** Center of a ring from the corner of the screen, and how far its buttons are from there, in face buttons. */
    static final float CENTER = 2.55f;
    private static final float RING = 1.88f;
    /** The large button between the thumb and the corner, which takes the room of two. */
    private static final float WIDE = 2.3f;
    /** The dodge lies right of the attack, a little lower: between the thumb and the edge there is just room for it. */
    private static final float BESIDE = 2.7f, NEAR = 1.83f;

    private final List<OverlayItem> items;
    private final float u, low, width, height;
    /** Height of the free areas for a thumb in mm: up to the small buttons at the top, but not all over a tablet. */
    private final float tall;

    private LayoutPresets(OverlayLayout layout, float u, float low) {
        items = layout.items;
        this.u = u;
        this.low = low;
        width = layout.landscapeWidth / u;
        height = layout.landscapeHeight / u;
        tall = Math.min(7.5f * u - low, layout.landscapeHeight - 1.8f * u);
    }

    static void fill(OverlayLayout layout, int template, float u, float low) {
        LayoutPresets p = new LayoutPresets(layout, u, low);
        if (template != OverlayLayout.PSP) layout.shape = ButtonShape.ROUND;
        switch (template) {
            case OverlayLayout.SHOOTER: p.shooter(); break;
            case OverlayLayout.LEFT_AIM: p.leftAim(); break;
            case OverlayLayout.THIRD_PERSON: p.thirdPerson(PAD_L3); break;
            case OverlayLayout.STEALTH: p.thirdPerson(PAD_LB); break;
            case OverlayLayout.OPEN_WORLD: p.openWorld(); break;
            case OverlayLayout.ACTION: p.action(); break;
            case OverlayLayout.AXE: p.axe(); break;
            case OverlayLayout.SWORD: p.sword(PAD_A); break;
            case OverlayLayout.BRAWL: p.brawl(); break;
            case OverlayLayout.SKILLS: p.skills(); break;
            case OverlayLayout.STYLISH: p.stylish(); break;
            case OverlayLayout.GHOST: p.ghost(); break;
            case OverlayLayout.MAGIC: p.magic(); break;
            case OverlayLayout.TURNS: p.menus(PAD_RT); break;
            case OverlayLayout.TACTICS: p.menus(0); break;
            case OverlayLayout.CLAW: p.claw(); p.liftMiddle(layout); break;
            case OverlayLayout.RACING: p.racing(); break;
            case OverlayLayout.FIGHTING: p.fighting(true, new Integer[][]{{PAD_X, PAD_A}, {PAD_Y, PAD_B}, {PAD_RB, PAD_RT}}); layout.dpad = ButtonShape.DISC; break;
            case OverlayLayout.KOMBAT: p.fighting(false, new Integer[][]{{PAD_LT, PAD_RT}, {PAD_LT}, {PAD_LB}}); layout.dpad = ButtonShape.DISC; break;
            case OverlayLayout.FEW: p.few(); break;
            case OverlayLayout.PSP: p.psp(); layout.dpad = ButtonShape.ARROWS; break;
        }
    }

    private void shooter() {
        moving(button(PAD_L3));
        right(control(STICK, PAD_RIGHT), 0, 0, 2.4f);
        right(button(PAD_RB).drag(PAD_RIGHT), 1, RING, 1.1f);
        right(button(PAD_B), 2, RING, 1.1f);
        right(button(PAD_A), 3, RING, 1.1f);
        right(button(PAD_X), 4, RING, 1.1f);
        right(button(PAD_RT).drag(PAD_RIGHT), 5.5f, WIDE, 1.65f);
        right(button(PAD_Y), 7, RING, 1.1f);
        right(button(PAD_R3), 8, RING, 1.05f);
        corner();
    }

    /** One thumb aims, the other one fires, so pulling the trigger does not move the picture. */
    private void leftAim() {
        camera(0).on(TWICE);
        // Above the buttons there is little room on a phone and much on a tablet
        float high = Math.max(1.7f, Math.min(3.4f, height + low / u - 6.15f));
        items.add(OverlayItem.zone(PAD_RIGHT).at(1, 1, -2.9f * u, low - (5 + high / 2) * u, 5.2f * u, high * u));
        left(control(STICK, PAD_LEFT).on(RIM, PAD_L3), 0, 0, 2.4f);
        left(control(DPAD, PAD_DPAD), 3, 2.6f, 1.9f);
        OverlayItem aim = button(PAD_LT).drag(PAD_RIGHT);
        aim.gain = 70;
        left(aim, 1.2f, RING + 0.05f, 1.25f);
        left(button(PAD_LB).drag(PAD_LEFT), 8.05f, RING, 1.05f);
        left(OverlayItem.nub(PAD_RIGHT), 6.85f, RING, 1.05f);
        right(button(PAD_RT), 0, 0, 2.2f);
        right(button(PAD_A), 5.5f, WIDE, 1.55f);
        right(button(PAD_X), 7.1f, RING, 1.2f);
        right(button(PAD_Y), 8.1f, RING, 1.15f);
        right(button(PAD_RB), 1.1f, RING, 1.15f);
        right(button(PAD_B), 2.2f, RING, 1.15f);
        right(button(PAD_R3), 3.5f, RING, 1.15f);
        corner();
    }

    /** Where the thumb lies: firing. Beside it the power, the grenade or listening, which is held while looking around. */
    private void thirdPerson(int run) {
        OverlayItem camera = camera(0);
        if (run == PAD_LB) camera.on(HOLD, PAD_RB);
        moving(button(run));
        right(button(PAD_RT).drag(PAD_RIGHT), 0, 0, 2.2f);
        right(button(PAD_RB).drag(PAD_RIGHT), 5.5f, WIDE, 1.6f);
        right(button(PAD_Y), 7.1f, RING, 1.15f);
        right(button(PAD_X), 8.1f, RING, 1.15f);
        right(button(PAD_R3), 1.3f, RING, 1.1f);
        right(button(PAD_B), BESIDE, NEAR, 1.35f);
        right(button(PAD_A), 3.85f, RING, 1.25f);
        corner();
    }

    /** A is hit again and again to sprint, so the rim does that. The wheel of weapons is held and picked with the right stick. */
    private void openWorld() {
        camera(0);
        moving(button(PAD_A).repeat(), PAD_RIGHT);
        left(button(PAD_L3, PAD_R3), 1, RING, 1.05f);
        left(button(PAD_L3), 2, RING, 1);
        right(button(PAD_RT).drag(PAD_RIGHT), 0, 0, 2.2f);
        right(button(PAD_A), 5.5f, WIDE, 1.55f);
        right(button(PAD_RB), 7.1f, RING, 1.2f);
        right(button(PAD_B), 8.1f, RING, 1.15f);
        right(button(PAD_Y), 1.1f, RING, 1.15f);
        right(button(PAD_X), 2.2f, RING, 1.15f);
        right(button(PAD_R3), 3.5f, RING, 1.15f);
        corner();
    }

    /** Holding B runs. Y with LB or RB takes a weapon in both hands. */
    private void action() {
        camera(PAD_R3);
        moving(button(PAD_B));
        right(button(PAD_RB).drag(PAD_RIGHT), 0, 0, 2.1f);
        right(button(PAD_R3), 6.75f, RING, 1.05f);
        right(button(PAD_X), 7.7f, RING, 1.1f);
        right(button(PAD_Y).drag(WAYS).on(WAY[2], PAD_LB).on(WAY[3], PAD_RB), 8.65f, RING, 1.15f);
        right(button(PAD_RT).drag(PAD_RIGHT), 1.65f, RING, 1.15f);
        right(button(PAD_B), BESIDE, NEAR, 1.35f);
        right(button(PAD_A), 3.85f, RING, 1.25f);
        corner();
    }

    private void axe() {
        camera(PAD_R3);
        moving(button(PAD_L3));
        left(button(PAD_L3, PAD_R3), 1, RING, 1.05f);
        right(button(PAD_RB).drag(PAD_RIGHT), 0, 0, 2.1f);
        right(button(PAD_RT).drag(PAD_RIGHT), 6.85f, RING, 1.3f);
        right(button(PAD_X), 7.8f, RING, 1.15f);
        right(button(PAD_Y), 8.75f, RING, 1.15f);
        right(button(PAD_B), 1.65f, RING, 1.15f);
        right(button(PAD_A), BESIDE, NEAR, 1.35f);
        right(button(PAD_R3), 3.8f, RING, 1.05f);
        corner();
    }

    /** X is under the thumb, the dodge right of it, the heavy blow left. Two more go above, at 8.75 and 1.65. */
    private void strikes(int dodge) {
        right(button(PAD_X).drag(PAD_RIGHT), 0, 0, 2.1f);
        right(button(dodge), BESIDE, NEAR, 1.35f);
        right(button(PAD_Y), 6.85f, RING, 1.35f);
        right(button(PAD_A), 3.85f, RING + 0.05f, 1.35f);
        right(button(PAD_RT).drag(PAD_RIGHT), 7.8f, RING, 1.15f);
        corner();
    }

    private void sword(int run) {
        camera(PAD_R3);
        moving(button(run));
        strikes(PAD_B);
        left(button(PAD_L3), 1, RING, 1);
        right(button(PAD_RB), 8.75f, RING, 1.15f);
        right(button(PAD_R3), 1.65f, RING, 1.05f);
    }

    /** RB is held for the stance or the lock while the stick moves, so the left thumb does both. */
    private void brawl() {
        camera(PAD_R3);
        moving(button(PAD_L3));
        strikes(PAD_B);
        left(button(PAD_RB).drag(PAD_LEFT), 1, RING, 1.1f);
        right(button(PAD_L3), 8.75f, RING, 1.05f);
        right(button(PAD_R3), 1.65f, RING, 1.05f);
    }

    /** Held with a face button, LB and RB are skills: one finger pulls towards the face button. */
    private void skills() {
        camera(PAD_R3);
        moving(button(PAD_L3));
        strikes(PAD_B);
        left(button(PAD_L3, PAD_R3), 1, RING, 1.05f);
        right(button(PAD_LB).faceWays(), 8.75f, RING + 0.05f, 1.25f);
        right(button(PAD_RB).faceWays(), 1.65f, RING + 0.05f, 1.25f);
    }

    private void ghost() {
        camera(PAD_R3);
        moving(button(PAD_RB));
        strikes(PAD_RB);
        left(button(PAD_L3), 1, RING, 1);
        right(button(PAD_LB).drag(WAYS).on(WAY[0], PAD_Y).on(WAY[2], PAD_X), 8.75f, RING + 0.05f, 1.25f);
        right(button(PAD_B), 1.65f, RING, 1.15f);
    }

    /** The left thumb holds the lock and gives the direction, the right one strikes. */
    private void stylish() {
        camera(0);
        left(control(STICK, PAD_LEFT), 0, 0, 2.4f);
        left(control(DPAD, PAD_DPAD), 3, 2.65f, 2.15f);
        left(button(PAD_RB).drag(PAD_LEFT), 7.1f, RING, 1.25f);
        left(button(PAD_LB), 8.2f, RING, 1.1f);
        left(button(PAD_L3), 1.2f, RING, 1);
        right(button(PAD_Y), 0, 0, 2.1f);
        // Not as far left as elsewhere, the d-pad is large
        right(button(PAD_X), 7.05f, RING, 1.35f);
        right(button(PAD_LT), 8.05f, RING, 1.2f);
        right(button(PAD_RT), 8.95f, RING, 1.15f);
        right(button(PAD_R3), 1.8f, RING, 1);
        right(button(PAD_B), BESIDE, NEAR, 1.35f);
        right(button(PAD_A), 3.85f, RING + 0.05f, 1.35f);
        corner();
    }

    /** One finger casts: a tap is the basic spell, a pull holds RT and presses the spell. */
    private void magic() {
        camera(PAD_R3);
        moving(button(PAD_L3));
        right(button(PAD_RT).faceWays(), 0, 0, 2.35f);
        right(button(PAD_Y), 6.85f, RING + 0.05f, 1.35f);
        right(button(PAD_RB), 7.8f, RING + 0.05f, 1.15f);
        right(button(PAD_LB, PAD_RB), 8.75f, RING + 0.05f, 1.15f);
        right(button(PAD_X), 1.65f, RING + 0.05f, 1.15f);
        right(button(PAD_B), BESIDE, RING, 1.3f);
        right(button(PAD_A), 3.85f, RING + 0.05f, 1.25f);
        left(button(PAD_R3), 1, RING, 1);
        corner();
    }

    /** Menus are walked with a large d-pad. Where the stick clicks into another mode, it does so only by its own button. */
    private void menus(int run) {
        camera(0);
        OverlayItem stick = control(STICK, PAD_LEFT);
        if (run == 0) stick.on(TWICE);
        else stick.on(RIM, run);
        left(stick, 0, 0, 2.4f);
        left(control(DPAD, PAD_DPAD), 3, 2.65f, 2.15f);
        left(button(PAD_LT), 7, RING, 1.15f);
        left(button(PAD_LB), 8, RING, 1.15f);
        left(button(PAD_L3), 1, RING, 1);
        right(button(PAD_A), 0, 0, 2.1f);
        right(button(PAD_B), 5.5f, 2.2f, 1.4f);
        right(button(PAD_X), 7.05f, RING, 1.25f);
        right(button(PAD_Y), 8.1f, RING, 1.25f);
        right(button(PAD_RB), 1.2f, RING, 1.15f);
        right(button(PAD_RT), 2.3f, RING, 1.15f);
        right(button(PAD_R3), 3.6f, RING, 1.05f);
        corner();
    }

    /** Both thumbs land wherever they like and the picture stays clear. */
    private void few() {
        OverlayItem camera = camera(PAD_A);
        Placement p = camera.landscape;
        p.width = Math.min(width / 2, 8) * u;
        p.dx = -p.width / 2;
        OverlayItem stick = control(STICK, PAD_LEFT).on(TWICE).shape(ButtonShape.HIDDEN).at(0, 1, p.width / 2, p.dy, p.width, p.height);
        stick.free = true;
        stick.gain = 150;
        items.add(stick);
        right(button(PAD_A), 0, 0, 2.1f);
        right(button(PAD_B), 5.5f, WIDE, 1.55f);
        right(button(PAD_X), 7.05f, RING, 1.15f);
        right(button(PAD_Y), 8.1f, RING, 1.15f);
        int[] rare = {PAD_LT, PAD_LB, PAD_RB, PAD_RT};
        for (int i = 0; i < 4; i++) items.add(button(rare[i]).at(0, 0, (0.85f + 1.25f * i) * u, 0.7f * u, 1.15f * u, 0.7f * u));
        corner();
    }

    /** The shoulder buttons are for the index fingers, above the thumbs. */
    private void claw() {
        left(control(STICK, PAD_LEFT).on(RIM, PAD_L3), 0, 0, 2.4f);
        left(control(DPAD, PAD_DPAD), 3, 2.6f, 1.9f);
        right(control(STICK, PAD_RIGHT), 0, 0, 2.4f);
        right(button(PAD_R3), 1, RING, 1);
        right(button(PAD_B), 2, RING, 1.1f);
        right(button(PAD_A), 4, RING, 1.1f);
        right(button(PAD_X), 5.5f, RING + 0.1f, 1.2f);
        right(button(PAD_Y), 7, RING, 1.1f);
        float high = low - 6.35f * u;
        items.add(button(PAD_LT).at(0, 1, 1.45f * u, high, 2.4f * u, 1.2f * u));
        items.add(button(PAD_LB).at(0, 1, 3.8f * u, high, 2 * u, 1.2f * u));
        items.add(button(PAD_RT).at(1, 1, -1.45f * u, high, 2.4f * u, 1.2f * u));
        items.add(button(PAD_RB).at(1, 1, -3.8f * u, high, 2 * u, 1.2f * u));
        middle(0, 0.6f);
    }

    private void racing() {
        left(control(STICK, PAD_LEFT), 0, 0, 2.4f);
        left(control(DPAD, PAD_DPAD), 3, 2.6f, 1.9f);
        left(button(PAD_LB).drag(PAD_LEFT), 8, RING, 1.1f);
        // A finger can slide from one pedal to the other
        right(button(PAD_RT), 0, 0, 2.3f);
        right(button(PAD_LT), 5.5f, WIDE, 1.65f);
        right(button(PAD_RB), 1, RING, 1.1f);
        right(button(PAD_A), 2, RING, 1.1f);
        right(button(PAD_X), 3, RING, 1.1f);
        right(button(PAD_B), 4, RING, 1.1f);
        right(button(PAD_Y), 7, RING, 1.1f);
        right(button(PAD_R3), 8, RING, 1.05f);
        corner();
    }

    /** Six buttons in two rows like an arcade stick, with the pairs that need two fingers above them. */
    private void fighting(boolean shoulders, Integer[][] pairs) {
        items.add(control(DPAD, PAD_DPAD).at(0, 1, 2.35f * u, low - 2.5f * u, 4 * u, 4 * u));
        int[][] rows = {{PAD_A, PAD_B, PAD_RT}, {PAD_X, PAD_Y, PAD_RB}};
        float[] x = {4.1f, 2.6f, 1.1f}, y = {1.05f, 1.4f, 1.25f};
        for (int row = 0; row < 2; row++) {
            for (int i = 0; i < 3; i++) {
                items.add(button(rows[row][i]).at(1, 1, -x[i] * u, low - (y[i] + 1.5f * row) * u, 1.4f * u, 1.4f * u));
            }
        }
        for (int i = 0; i < 3; i++) {
            items.add(button(pairs[i]).at(1, 1, -x[i] * u, low - (y[i] + 2.75f) * u, 1.35f * u, 0.8f * u));
        }
        if (shoulders) {
            items.add(button(PAD_LB).at(0, 1, 1.35f * u, low - 5.3f * u, 1.9f * u, 0.95f * u));
            items.add(button(PAD_LT).at(0, 1, 3.45f * u, low - 5.3f * u, 1.9f * u, 0.95f * u));
        }
        middle(0, 0.6f);
    }

    private void psp() {
        items.add(control(DPAD, PAD_DPAD).at(0, 1, 1.95f * u, low - 4.35f * u, 2.9f * u, 2.9f * u));
        items.add(control(STICK, PAD_LEFT).at(0, 1, 2.6f * u, low - 1.4f * u, 2.4f * u, 2.4f * u));
        int[] faces = {PAD_A, PAD_B, PAD_X, PAD_Y};
        float[][] at = {{2.45f, 2}, {1.15f, 3.3f}, {3.75f, 3.3f}, {2.45f, 4.6f}};
        for (int i = 0; i < 4; i++) {
            items.add(button(faces[i]).at(1, 1, -at[i][0] * u, low - at[i][1] * u, 1.3f * u, 1.3f * u));
        }
        items.add(button(PAD_LB).at(0, 1, 1.75f * u, low - 6.5f * u, 2.8f * u, 1.05f * u));
        items.add(button(PAD_RB).at(1, 1, -1.75f * u, low - 6.5f * u, 2.8f * u, 1.05f * u));
        items.add(button(PAD_BACK).at(0.5f, 1, -0.85f * u, -0.55f * u, 1.45f * u, 0.7f * u));
        items.add(button(PAD_START).at(0.5f, 1, 0.85f * u, -0.55f * u, 1.45f * u, 0.7f * u));
    }

    /** The camera turns with a finger anywhere between the two rings. It goes first, so the buttons on it keep their touches. */
    private OverlayItem camera(int tap) {
        float from = CENTER + 2.6f, room = Math.max(2.2f, Math.min(4.6f, width - from - 6.2f));
        OverlayItem camera = control(STICK, PAD_RIGHT).shape(ButtonShape.HIDDEN).at(1, 1, -(from + room / 2) * u, -0.3f * u - tall / 2, room * u, tall);
        camera.free = true;
        // Two quick taps would press it three times
        if (tap != 0) camera.on(TAP, tap).on(TWICE);
        items.add(camera);
        return camera;
    }

    private void moving(OverlayItem beyondRim) {
        moving(beyondRim, PAD_LEFT);
    }

    /** The left thumb runs, and can block or aim meanwhile: the shoulder buttons there move the stick too. */
    private void moving(OverlayItem beyondRim, String pulledShoulder) {
        left(control(STICK, PAD_LEFT).on(RIM, beyondRim), 0, 0, 2.4f);
        left(control(DPAD, PAD_DPAD), 3, 2.6f, 1.9f);
        left(button(PAD_LT).drag(PAD_LEFT), 7, RING, 1.1f);
        OverlayItem shoulder = button(PAD_LB).drag(pulledShoulder);
        // The wheel of weapons wants a stick that stays tilted, however the camera turns
        if (pulledShoulder.equals(PAD_RIGHT)) shoulder.camera = OverlayItem.TILT;
        left(shoulder, 8, RING, 1.1f);
    }

    private void corner() {
        items.add(button(PAD_START).at(1, 0, -0.95f * u, 0.7f * u, 1.35f * u, 0.7f * u));
        items.add(button(PAD_BACK).at(1, 0, -2.45f * u, 0.7f * u, 1.35f * u, 0.7f * u));
        items.add(button(PAD_GUIDE).at(1, 0, -3.7f * u, 0.7f * u, 0.8f * u, 0.8f * u));
    }

    private void middle(float x, float y) {
        items.add(button(PAD_BACK).at(0.5f, 0, (x - 1.25f) * u, y * u, 1.35f * u, 0.7f * u));
        items.add(button(PAD_GUIDE).at(0.5f, 0, x * u, y * u, 0.8f * u, 0.8f * u));
        items.add(button(PAD_START).at(0.5f, 0, (x + 1.25f) * u, y * u, 1.35f * u, 0.7f * u));
    }

    /** Held upright, the shoulder buttons of both sides come close, so the last three go above them. */
    private void liftMiddle(OverlayLayout layout) {
        layout.portraitWidth = layout.landscapeHeight;
        layout.portraitHeight = layout.landscapeWidth;
        float scale = Math.min(1, layout.portraitWidth / (layout.landscapeWidth * 0.8f));
        for (OverlayItem item : items.subList(items.size() - 3, items.size())) {
            Placement p = item.landscape;
            item.portrait = new Placement(0.5f, 1, p.dx * scale, Math.min(p.dy - layout.landscapeHeight, low - 7.6f * u) * scale, p.width * scale, p.height * scale);
        }
    }

    private void left(OverlayItem item, float slot, float away, float size) {
        ring(item, 0, CENTER, slot, away, size);
    }

    private void right(OverlayItem item, float slot, float away, float size) {
        ring(item, 1, -CENTER, slot, away, size);
    }

    /** Eight slots go round clockwise, the first one right of the top. */
    private void ring(OverlayItem item, float edge, float center, float slot, float away, float size) {
        double angle = Math.toRadians(22.5 + 45 * (slot - 1));
        float x = center + away * (float) Math.sin(angle), y = -CENTER - away * (float) Math.cos(angle);
        items.add(item.at(edge, 1, x * u, low + y * u, size * u, size * u));
    }
}

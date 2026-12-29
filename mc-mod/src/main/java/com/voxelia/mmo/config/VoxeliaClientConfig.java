package com.voxelia.mmo.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Client-only config: the skills HUD's visibility, mode and placement, and the
 * feedback toggles (XP popups, ability-ready chime). Lives in
 * config/voxelia_mmo-client.toml.
 */
public final class VoxeliaClientConfig {
    private VoxeliaClientConfig() {}

    public enum Anchor { TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT }

    /** FULL: every skill plus the ability. ABILITY: just the selected ability. */
    public enum HudMode { FULL, ABILITY }

    public static final ModConfigSpec SPEC;

    private static final ModConfigSpec.BooleanValue SHOW_HUD;
    private static final ModConfigSpec.BooleanValue HUD_PANEL;
    private static final ModConfigSpec.BooleanValue SHOW_SIDEBAR;
    private static final ModConfigSpec.EnumValue<Anchor> ANCHOR;
    private static final ModConfigSpec.IntValue OFFSET_X;
    private static final ModConfigSpec.IntValue OFFSET_Y;
    private static final ModConfigSpec.EnumValue<HudMode> HUD_MODE;
    private static final ModConfigSpec.BooleanValue XP_POPUPS;
    private static final ModConfigSpec.BooleanValue READY_CHIME;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.comment("Voxelia MMO — skills HUD (client only).").push("hud");
        SHOW_HUD = b.comment("Show the skills HUD overlay (toggle in-game with /voxelia hud).")
            .define("showHud", true);
        HUD_PANEL = b.comment("Draw a scoreboard-style background panel behind the HUD.")
            .define("hudPanel", true);
        SHOW_SIDEBAR = b.comment("Show the scoreboard-style skill sidebar on the right (toggle with /voxelia sidebar).")
            .define("showSidebar", false);
        ANCHOR = b.comment("Which screen corner the HUD anchors to.")
            .defineEnum("anchor", Anchor.TOP_LEFT);
        OFFSET_X = b.comment("Horizontal offset in pixels from the anchored corner.")
            .defineInRange("offsetX", 4, 0, 8000);
        OFFSET_Y = b.comment("Vertical offset in pixels from the anchored corner.")
            .defineInRange("offsetY", 4, 0, 8000);
        HUD_MODE = b.comment("FULL shows every skill plus your selected ability; ABILITY shows just the ability.")
            .defineEnum("hudMode", HudMode.FULL);
        b.pop();

        b.comment("Feedback.").push("feedback");
        XP_POPUPS = b.comment("Show a small XP popup beside the hotbar when a skill gains XP.")
            .define("xpPopups", true);
        READY_CHIME = b.comment("Play a soft chime when your selected ability comes off cooldown.")
            .define("abilityReadyChime", true);
        b.pop();
        SPEC = b.build();
    }

    /**
     * Sets a value AND writes the file. ConfigValue.set alone only changes it in memory
     * (its javadoc says so), which is why the Menu's display toggles used to reset on restart.
     */
    private static <T> void persist(ModConfigSpec.ConfigValue<T> value, T newValue) {
        if (value.get().equals(newValue)) return;
        value.set(newValue);
        value.save();
    }

    public static boolean showHud() { return SHOW_HUD.get(); }
    public static void setShowHud(boolean v) { persist(SHOW_HUD, v); }
    public static boolean hudPanel() { return HUD_PANEL.get(); }
    public static boolean showSidebar() { return SHOW_SIDEBAR.get(); }
    public static void setShowSidebar(boolean v) { persist(SHOW_SIDEBAR, v); }
    public static Anchor anchor() { return ANCHOR.get(); }
    public static void setAnchor(Anchor a) { persist(ANCHOR, a); }
    public static int offsetX() { return OFFSET_X.get(); }
    public static int offsetY() { return OFFSET_Y.get(); }
    public static HudMode hudMode() { return HUD_MODE.get(); }
    public static void setHudMode(HudMode m) { persist(HUD_MODE, m); }
    public static boolean xpPopups() { return XP_POPUPS.get(); }
    public static void setXpPopups(boolean v) { persist(XP_POPUPS, v); }
    public static boolean abilityReadyChime() { return READY_CHIME.get(); }
}

package com.voxelia.mmo.skill;

/**
 * Player-facing descriptions of each skill's signature ability and the level-gated
 * passives, plus how long each ability's effect runs. Shared by both sides so the
 * Skill Detail screen, the ability wheel and the HUD describe exactly what
 * {@code Abilities} does. Keep this in step with that class.
 */
public final class AbilityInfo {
    private AbilityInfo() {}

    /** One line on what the ability does when you press it. */
    public static String description(Skill skill) {
        return switch (skill) {
            case MINING -> "Haste II and Night Vision for 13 seconds.";
            case FORAGING -> "Bone-meals up to 16 plants around you.";
            case COMBAT -> "Strength and Speed for 6 seconds.";
            case FARMING -> "Regeneration II for 6 seconds, plus saturation.";
            case ACROBATICS -> "Dash forward and up, then drift down slowly.";
            case FISHING -> "Drags nearby creatures to you and slows them.";
            case EXCAVATION -> "Digs out up to 120 shovel blocks around you.";
            case DEFENSE -> "5 seconds of 90% less damage, reflecting blows.";
            case COOKING -> "Full heal and hunger, Regeneration, +4 hearts.";
            case ALCHEMY -> "Cleanses bad effects, then grants Resistance II.";
            case ARCHERY -> "Looses a fan of seven arrows where you're facing.";
        };
    }

    /**
     * How long the ability keeps working after you press it, in game ticks — the HUD
     * shows this as an "active" timer. 0 for abilities that act instantly.
     */
    public static int activeTicks(Skill skill) {
        return switch (skill) {
            case MINING -> 260;
            case COMBAT -> 120;
            case FARMING -> 120;
            case DEFENSE -> 100;
            case ALCHEMY -> 160;
            default -> 0;
        };
    }

    /** Passive perks that unlock at a level, by their Milestones kind name. */
    public static String passiveName(String kind) {
        return switch (kind) {
            case "HASTE" -> "Haste";
            case "TELEKINESIS" -> "Telekinesis";
            case "LAST_STAND" -> "Last Stand";
            case "WELL_FED" -> "Well Fed";
            default -> kind;
        };
    }

    public static String passiveDescription(String kind) {
        return switch (kind) {
            case "HASTE" -> "Haste while you hold a pickaxe.";
            case "TELEKINESIS" -> "Mined drops go straight to your inventory.";
            case "LAST_STAND" -> "Resistance kicks in below 35% health.";
            case "WELL_FED" -> "Saturation and a short regen after eating.";
            default -> "";
        };
    }
}

package com.cartoonhero;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Gameplay balance. A SERVER config ({@code config/cartoonhero-server.toml}; a copy
 * in a world's {@code serverconfig} folder overrides it for that world). NeoForge
 * syncs it to connecting clients, which lets the client predict energy costs with
 * exactly the numbers the server will enforce.
 */
public final class HeroConfig {
    public static final ModConfigSpec SPEC;

    public static final ModConfigSpec.IntValue HERO_MODE_SECONDS;
    public static final ModConfigSpec.IntValue COOLDOWN_SECONDS;
    public static final ModConfigSpec.DoubleValue ENERGY_REGEN_PER_SECOND;
    public static final ModConfigSpec.IntValue DOUBLE_JUMP_COST;
    public static final ModConfigSpec.IntValue DASH_COST;
    public static final ModConfigSpec.IntValue GROUND_POUND_COST;
    public static final ModConfigSpec.DoubleValue SHOCKWAVE_RADIUS;
    public static final ModConfigSpec.DoubleValue SHOCKWAVE_DAMAGE;
    public static final ModConfigSpec.DoubleValue DASH_DAMAGE;
    public static final ModConfigSpec.BooleanValue HIT_PLAYERS;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();

        builder.push("hero_mode");
        HERO_MODE_SECONDS = builder
                .comment("How long one transformation lasts, in seconds.")
                .defineInRange("duration_seconds", 30, 5, 600);
        COOLDOWN_SECONDS = builder
                .comment("Emblem cooldown in seconds, counted from the moment you transform.")
                .defineInRange("cooldown_seconds", 45, 0, 3600);
        builder.pop();

        builder.push("energy");
        ENERGY_REGEN_PER_SECOND = builder
                .comment("Hero energy (out of 100) regained per second, after a one-second pause following any move.",
                        "Transforming always refills the meter.")
                .defineInRange("regen_per_second", 10.0, 0.0, 100.0);
        DOUBLE_JUMP_COST = builder
                .comment("Energy spent by a double jump.")
                .defineInRange("double_jump_cost", 20, 0, 100);
        DASH_COST = builder
                .comment("Energy spent by a dash.")
                .defineInRange("dash_cost", 30, 0, 100);
        GROUND_POUND_COST = builder
                .comment("Energy spent by a ground pound.")
                .defineInRange("ground_pound_cost", 40, 0, 100);
        builder.pop();

        builder.push("combat");
        SHOCKWAVE_RADIUS = builder
                .comment("Radius in blocks of the ground pound shockwave.")
                .defineInRange("shockwave_radius", 4.0, 1.0, 12.0);
        SHOCKWAVE_DAMAGE = builder
                .comment("Shockwave damage at the centre (half-hearts). It falls off to half at the edge,",
                        "and grows up to double for a pound started 20 or more blocks up.")
                .defineInRange("shockwave_damage", 6.0, 0.0, 40.0);
        DASH_DAMAGE = builder
                .comment("Damage dealt to each enemy you dash through (half-hearts).")
                .defineInRange("dash_damage", 3.0, 0.0, 40.0);
        HIT_PLAYERS = builder
                .comment("Whether hero moves can hurt other players. Also requires PvP to be enabled on the server.",
                        "Pets, villagers and other peaceful mobs are never hit; neutral mobs only once they are angry.")
                .define("hit_players", false);
        builder.pop();

        SPEC = builder.build();
    }

    private HeroConfig() {
    }
}

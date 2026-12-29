package com.succession;

import java.util.List;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Server-side knobs: config/succession-server.toml, overridable per world from
 * serverconfig/. Defaults aim for change you notice over a play session: bare dirt
 * greens within minutes, a meadow forms within the hour, and woodland follows over a
 * few hours where the biome is wooded.
 */
public final class SuccessionConfig {

    public static final ModConfigSpec SPEC;

    public static final ModConfigSpec.IntValue INTERVAL_TICKS;
    public static final ModConfigSpec.IntValue SAMPLES_PER_PLAYER;
    public static final ModConfigSpec.IntValue RADIUS;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> DIMENSIONS;

    public static final ModConfigSpec.DoubleValue SPROUT_CHANCE;
    public static final ModConfigSpec.DoubleValue SAPLING_CHANCE;
    public static final ModConfigSpec.IntValue MEADOW_THRESHOLD;

    public static final ModConfigSpec.IntValue CLAIM_LIGHT;
    public static final ModConfigSpec.BooleanValue PARTICLES;

    public static final ModConfigSpec.BooleanValue REPLANT;
    public static final ModConfigSpec.IntValue REPLANT_DELAY_TICKS;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();

        b.comment("How the land around players is sampled.").push("sampling");
        INTERVAL_TICKS = b
                .comment("Ticks between sampling rounds (20 ticks = 1 second).")
                .defineInRange("intervalTicks", 20, 1, 1200);
        SAMPLES_PER_PLAYER = b
                .comment("Surface spots examined around each player per round. Work scales with this, never with world size.")
                .defineInRange("samplesPerPlayer", 8, 0, 256);
        RADIUS = b
                .comment("Horizontal distance from a player that can be sampled. Only chunks that are already ticking are touched.")
                .defineInRange("radius", 24, 4, 96);
        DIMENSIONS = b
                .comment("Dimensions where land heals and felled trees are replanted.")
                .defineListAllowEmpty("dimensions", List.of("minecraft:overworld"),
                        () -> "minecraft:overworld",
                        o -> o instanceof String s && ResourceLocation.tryParse(s) != null);
        b.pop();

        b.comment("How quickly each stage of succession advances.").push("growth");
        SPROUT_CHANCE = b
                .comment("Chance that a sampled patch of bare, sunlit grass sprouts grass, ferns or one of the biome's own flowers.")
                .defineInRange("sproutChance", 0.2, 0.0, 1.0);
        SAPLING_CHANCE = b
                .comment("Chance that a sampled spot in an established meadow sprouts a sapling, in a fully wooded biome",
                        "next to a parent tree. Sparser biomes (savanna, plains) scale this down to match how wooded they",
                        "are naturally; treeless ones (desert, badlands) never grow trees.")
                .defineInRange("saplingChance", 0.03, 0.0, 1.0);
        MEADOW_THRESHOLD = b
                .comment("How many of the 48 surrounding grass blocks must already carry plants before shrubs, tall grass",
                        "or saplings appear. This is what makes bare ground go grass -> meadow -> scrub -> woodland.")
                .defineInRange("meadowThreshold", 16, 0, 48);
        b.pop();

        b.comment("Keeping out of the players' way.").push("respect");
        CLAIM_LIGHT = b
                .comment("Ground lit by block light (torches, lanterns, campfires...) at or above this level counts as",
                        "claimed and is left alone: light your base and nothing grows in it. 1 = any artificial light,",
                        "16 = never treat light as a claim.")
                .defineInRange("claimLightLevel", 1, 1, 16);
        PARTICLES = b
                .comment("Show a few happy-villager sparkles where something sprouts.")
                .define("particles", true);
        b.pop();

        b.comment("Felled trees growing back where they stood.").push("replanting");
        REPLANT = b
                .comment("Replant a sapling of the same species where a natural tree's trunk stood on soil.")
                .define("enabled", true);
        REPLANT_DELAY_TICKS = b
                .comment("Ticks between felling the trunk and the sapling appearing (6000 = 5 minutes).",
                        "Pending replants are saved with the world.")
                .defineInRange("delayTicks", 6000, 0, 240_000);
        b.pop();

        SPEC = b.build();
    }

    private SuccessionConfig() {}

    public static boolean isActiveIn(ServerLevel level) {
        return DIMENSIONS.get().contains(level.dimension().location().toString());
    }
}

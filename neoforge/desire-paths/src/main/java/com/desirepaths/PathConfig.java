package com.desirepaths;

import java.util.List;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * The server config: {@code config/desirepaths-server.toml}, which a copy in a
 * world's {@code serverconfig/} folder overrides for that world alone.
 *
 * <p>It is a server config because wear is world state: every player on a
 * server must see the same ground, so the server alone decides how it wears.
 */
final class PathConfig {

    private static final String KEY = DesirePaths.MODID + ".configuration.";

    static final ModConfigSpec SPEC;

    private static final ModConfigSpec.IntValue STEPS_PER_STAGE;
    private static final ModConfigSpec.IntValue SNOW_STEPS_PER_LAYER;
    private static final ModConfigSpec.ConfigValue<List<? extends String>> WEARABLE_BLOCKS;
    private static final ModConfigSpec.BooleanValue TRAMPLE_SNOW;
    private static final ModConfigSpec.DoubleValue SPRINT_MULTIPLIER;
    private static final ModConfigSpec.DoubleValue MOUNT_MULTIPLIER;
    private static final ModConfigSpec.DoubleValue VILLAGER_MULTIPLIER;
    private static final ModConfigSpec.DoubleValue ANIMAL_MULTIPLIER;
    private static final ModConfigSpec.BooleanValue CREATIVE_WEARS;
    private static final ModConfigSpec.LongValue RECLAIM_DELAY;
    private static final ModConfigSpec.IntValue MAX_CHANGES_PER_SWEEP;
    private static final ModConfigSpec.BooleanValue FEEDBACK;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();

        b.comment("How the ground gives way underfoot.").translation(KEY + "wear").push("wear");
        STEPS_PER_STAGE = b
                .comment("Footfalls that wear ground one stage: grass -> coarse dirt -> dirt path.",
                        "A footfall is stepping onto a block; standing still or jumping in place never counts.")
                .translation(KEY + "stepsPerStage")
                .defineInRange("stepsPerStage", WearRules.DEFAULT_STEPS_PER_STAGE, 1, 1000);
        WEARABLE_BLOCKS = b
                .comment("Ground that wears into coarse dirt and then a dirt path, and grows back as itself.",
                        "Coarse dirt may be listed too (it wears straight to a path). Dirt is left out by default",
                        "because players build with it.")
                .translation(KEY + "wearableBlocks")
                .defineListAllowEmpty("wearableBlocks", WearRules.DEFAULT_WEARABLE_BLOCKS,
                        () -> "minecraft:dirt", PathConfig::isBlockId);
        TRAMPLE_SNOW = b
                .comment("Whether snow layers are packed down underfoot, one layer at a time, until the ground shows.")
                .translation(KEY + "trampleSnow")
                .define("trampleSnow", WearRules.DEFAULT_TRAMPLE_SNOW);
        SNOW_STEPS_PER_LAYER = b
                .comment("Footfalls that pack one layer of snow away. Snow is soft, so this is lower than stepsPerStage.")
                .translation(KEY + "snowStepsPerLayer")
                .defineInRange("snowStepsPerLayer", WearRules.DEFAULT_SNOW_STEPS_PER_LAYER, 1, 1000);
        b.pop();

        b.comment("Who wears the ground, and how hard. A multiplier scales one footfall; 0 leaves no trace.")
                .translation(KEY + "walkers").push("walkers");
        SPRINT_MULTIPLIER = b
                .comment("A sprinting player. (Sneaking players always tread lightly and leave no trace.)")
                .translation(KEY + "sprintMultiplier")
                .defineInRange("sprintMultiplier", WearRules.DEFAULT_SPRINT_MULTIPLIER, 0.0, 10.0);
        MOUNT_MULTIPLIER = b
                .comment("A horse, camel, pig or other mount under a rider.")
                .translation(KEY + "mountMultiplier")
                .defineInRange("mountMultiplier", WearRules.DEFAULT_MOUNT_MULTIPLIER, 0.0, 10.0);
        VILLAGER_MULTIPLIER = b
                .comment("A grown villager, so villages grow roads between beds, workstations and the bell.")
                .translation(KEY + "villagerMultiplier")
                .defineInRange("villagerMultiplier", WearRules.DEFAULT_VILLAGER_MULTIPLIER, 0.0, 10.0);
        ANIMAL_MULTIPLIER = b
                .comment("A grown animal wandering on its own. Off by default: herds would grind pastures bare,",
                        "and sheep need grass to regrow their wool.")
                .translation(KEY + "animalMultiplier")
                .defineInRange("animalMultiplier", WearRules.DEFAULT_ANIMAL_MULTIPLIER, 0.0, 10.0);
        CREATIVE_WEARS = b
                .comment("Whether creative-mode players wear paths. Off so building and scouting leave lawns alone.")
                .translation(KEY + "creativeWears")
                .define("creativeWears", WearRules.DEFAULT_CREATIVE_WEARS);
        b.pop();

        b.comment("How abandoned paths grow back. Only ground this mod wore is ever reclaimed.")
                .translation(KEY + "reclaim").push("reclaim");
        RECLAIM_DELAY = b
                .comment("Ticks a worn block must go untrodden before it recovers one stage (24000 = one day).",
                        "Time is counted on the chunk's own clock, which only runs while a player is nearby,",
                        "the same clock that grows crops: paths in places nobody visits are left as they were.")
                .translation(KEY + "reclaimDelayTicks")
                .defineInRange("reclaimDelayTicks", WearRules.DEFAULT_RECLAIM_DELAY, 20L, 100_000_000L);
        MAX_CHANGES_PER_SWEEP = b
                .comment("Most blocks reclaim may change in one sweep of a dimension (a sweep starts every 10 seconds),",
                        "so regrowth after a long absence trickles in instead of landing in one tick.")
                .translation(KEY + "maxChangesPerSweep")
                .defineInRange("maxChangesPerSweep", WearRules.DEFAULT_MAX_CHANGES_PER_SWEEP, 1, 10_000);
        b.pop();

        b.comment("What you see and hear.").translation(KEY + "feedback").push("feedback");
        FEEDBACK = b
                .comment("Whether ground changing stage kicks up a little dust and a soft step sound.")
                .translation(KEY + "stageFeedback")
                .define("stageFeedback", WearRules.DEFAULT_FEEDBACK);
        b.pop();

        SPEC = b.build();
    }

    private static volatile WearRules rules = WearRules.defaults();

    private PathConfig() {
    }

    /** The rules in force right now; defaults until the server's config file has loaded. */
    static WearRules rules() {
        return rules;
    }

    static void onConfigChanged(ModConfigEvent event) {
        if (event.getConfig().getSpec() == SPEC && SPEC.isLoaded()) {
            rules = new WearRules(
                    STEPS_PER_STAGE.get(),
                    SNOW_STEPS_PER_LAYER.get(),
                    RECLAIM_DELAY.get(),
                    SPRINT_MULTIPLIER.get(),
                    MOUNT_MULTIPLIER.get(),
                    VILLAGER_MULTIPLIER.get(),
                    ANIMAL_MULTIPLIER.get(),
                    CREATIVE_WEARS.get(),
                    TRAMPLE_SNOW.get(),
                    WearRules.resolveBlocks(WEARABLE_BLOCKS.get()),
                    MAX_CHANGES_PER_SWEEP.get(),
                    FEEDBACK.get());
        }
    }

    private static boolean isBlockId(Object value) {
        return value instanceof String s && ResourceLocation.tryParse(s) != null;
    }
}

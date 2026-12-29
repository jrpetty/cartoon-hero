package com.desirepaths;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/**
 * One consistent snapshot of the tuning knobs.
 *
 * <p>The live config is baked into a fresh instance whenever it loads or
 * reloads, so a footfall or sweep never sees half an edit. Tests build their
 * own instances, which keeps them independent of whatever the server's config
 * file says.
 *
 * @param stepsPerStage       footfalls that wear ground one stage (grass → coarse dirt → path)
 * @param snowStepsPerLayer   footfalls that pack one layer of snow away
 * @param reclaimDelay        ticks of the chunk's own clock a worn block must go untrodden before it recovers a stage
 * @param sprintMultiplier    weight of a sprinting player's footfall
 * @param mountMultiplier     weight of a ridden mount's footfall
 * @param villagerMultiplier  weight of a villager's footfall; 0 keeps villagers off the ground's memory
 * @param animalMultiplier    weight of an animal's footfall; 0 keeps animals off the ground's memory
 * @param creativeWears       whether creative-mode players wear paths
 * @param trampleSnow         whether snow layers are packed down underfoot
 * @param wearableBlocks      ground that wears via coarse dirt into a path
 * @param maxChangesPerSweep  block changes reclaim may make in one sweep of a dimension
 * @param feedback            whether a stage change kicks up dust and a soft sound
 */
record WearRules(
        int stepsPerStage,
        int snowStepsPerLayer,
        long reclaimDelay,
        double sprintMultiplier,
        double mountMultiplier,
        double villagerMultiplier,
        double animalMultiplier,
        boolean creativeWears,
        boolean trampleSnow,
        Set<Block> wearableBlocks,
        int maxChangesPerSweep,
        boolean feedback) {

    private static final Logger LOGGER = LogUtils.getLogger();

    /** Ground that wears by default: the soft natural surfaces, not dirt, which players build with. */
    static final List<String> DEFAULT_WEARABLE_BLOCKS = List.of(
            "minecraft:grass_block",
            "minecraft:podzol",
            "minecraft:mycelium",
            "minecraft:rooted_dirt");

    static final int DEFAULT_STEPS_PER_STAGE = 12;
    static final int DEFAULT_SNOW_STEPS_PER_LAYER = 4;
    static final long DEFAULT_RECLAIM_DELAY = 24_000L;
    static final double DEFAULT_SPRINT_MULTIPLIER = 1.5;
    static final double DEFAULT_MOUNT_MULTIPLIER = 2.0;
    static final double DEFAULT_VILLAGER_MULTIPLIER = 0.5;
    // Off by default: herds would grind pastures bare, and sheep need grass to regrow wool.
    static final double DEFAULT_ANIMAL_MULTIPLIER = 0.0;
    static final boolean DEFAULT_CREATIVE_WEARS = false;
    static final boolean DEFAULT_TRAMPLE_SNOW = true;
    static final int DEFAULT_MAX_CHANGES_PER_SWEEP = 128;
    static final boolean DEFAULT_FEEDBACK = true;

    static WearRules defaults() {
        return new WearRules(
                DEFAULT_STEPS_PER_STAGE,
                DEFAULT_SNOW_STEPS_PER_LAYER,
                DEFAULT_RECLAIM_DELAY,
                DEFAULT_SPRINT_MULTIPLIER,
                DEFAULT_MOUNT_MULTIPLIER,
                DEFAULT_VILLAGER_MULTIPLIER,
                DEFAULT_ANIMAL_MULTIPLIER,
                DEFAULT_CREATIVE_WEARS,
                DEFAULT_TRAMPLE_SNOW,
                resolveBlocks(DEFAULT_WEARABLE_BLOCKS),
                DEFAULT_MAX_CHANGES_PER_SWEEP,
                DEFAULT_FEEDBACK);
    }

    /**
     * Turns configured ids into blocks, skipping (with a warning) ids that name
     * no block, and the ones that are themselves stages of wear: a dirt path is
     * already as worn as ground gets, and snow has its own switch.
     */
    static Set<Block> resolveBlocks(Collection<? extends String> ids) {
        Set<Block> blocks = new LinkedHashSet<>();
        for (String id : ids) {
            ResourceLocation key = ResourceLocation.tryParse(id);
            Block block = key == null ? null : BuiltInRegistries.BLOCK.getOptional(key).orElse(null);
            if (block == null || block == Blocks.AIR) {
                LOGGER.warn("Desire Paths: ignoring wearable block '{}': no such block", id);
            } else if (block == Blocks.DIRT_PATH || block == Blocks.SNOW) {
                LOGGER.warn("Desire Paths: ignoring wearable block '{}': it is a stage of wear, not ground", id);
            } else {
                blocks.add(block);
            }
        }
        return Set.copyOf(blocks);
    }
}

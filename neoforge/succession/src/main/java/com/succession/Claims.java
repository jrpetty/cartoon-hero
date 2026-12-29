package com.succession;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;

/** How Succession recognises ground that players are using, so the wild never grows into their way. */
public final class Claims {

    /**
     * Blocks whose surroundings stay free of saplings and shrubs: paths (including the ones
     * Desire Paths wears into grass), farmland, beds, storage, workstations, doors, fences.
     */
    public static final TagKey<Block> KEEPS_CLEAR =
            TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(SuccessionMod.MODID, "keeps_clear"));

    /** How far woody growth stays from anything in {@link #KEEPS_CLEAR}. */
    public static final int KEEP_CLEAR_RADIUS = 2;

    private Claims() {}

    /**
     * Players light what they claim — bases, farms, yards — and the overworld surface has
     * almost no natural block light, so block light (not sunlight) is a cheap, reliable
     * "someone lives here" signal that needs no scanning and no bookkeeping.
     */
    public static boolean isClaimed(ServerLevel level, BlockPos pos) {
        return level.getBrightness(LightLayer.BLOCK, pos) >= SuccessionConfig.CLAIM_LIGHT.getAsInt();
    }

    /** Whether anything in {@link #KEEPS_CLEAR} lies within {@link #KEEP_CLEAR_RADIUS} of {@code spot}, a block up or down. */
    public static boolean keepsClearNear(ServerLevel level, BlockPos spot) {
        int r = KEEP_CLEAR_RADIUS;
        for (BlockPos pos : BlockPos.betweenClosed(spot.offset(-r, -1, -r), spot.offset(r, 1, r))) {
            if (level.getBlockState(pos).is(KEEPS_CLEAR)) {
                return true;
            }
        }
        return false;
    }
}

package com.desirepaths;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * How each kind of ground wears down, one stage at a time.
 *
 * <pre>
 *   grass / podzol / mycelium / rooted dirt  ->  coarse dirt  ->  dirt path
 *   coarse dirt                              ->  dirt path
 *   snow (n layers)  ->  n-1 layers  ->  ...  ->  1 layer  ->  bare ground
 * </pre>
 *
 * <p>Stage 0 is always the block exactly as the mod first found it (its
 * <em>origin</em>), so reclaim walks the same chain backwards and gives back
 * podzol where there was podzol, and three layers of snow where there were three.
 */
final class Ground {

    private Ground() {
    }

    static boolean isSnow(BlockState state) {
        return state.is(Blocks.SNOW);
    }

    /** The most worn stage {@code origin} can reach. */
    static int maxStage(BlockState origin) {
        if (isSnow(origin)) {
            return origin.getValue(SnowLayerBlock.LAYERS);
        }
        return origin.is(Blocks.COARSE_DIRT) ? 1 : 2;
    }

    /** What the ground looks like at {@code stage}; air once snow is packed away entirely. */
    static BlockState stateAt(BlockState origin, int stage) {
        if (stage == 0) {
            return origin;
        }
        if (isSnow(origin)) {
            int layers = origin.getValue(SnowLayerBlock.LAYERS) - stage;
            return layers > 0 ? origin.setValue(SnowLayerBlock.LAYERS, layers) : Blocks.AIR.defaultBlockState();
        }
        return stage >= maxStage(origin) ? Blocks.DIRT_PATH.defaultBlockState() : Blocks.COARSE_DIRT.defaultBlockState();
    }

    /**
     * Whether {@code current} is still what this mod left there. If it isn't,
     * a player, a piston, an explosion or plain vanilla has changed the block
     * since, and it is no longer this mod's to wear or to undo.
     *
     * <p>Blocks are compared by type rather than exact state, so incidental
     * properties (grass turning snowy) don't break the claim; snow compares
     * its depth, because the depth <em>is</em> the stage.
     */
    static boolean matches(BlockState current, BlockState origin, int stage) {
        BlockState expected = stateAt(origin, stage);
        if (expected.isAir()) {
            return current.isAir();
        }
        if (isSnow(expected)) {
            return isSnow(current) && current.getValue(SnowLayerBlock.LAYERS).equals(expected.getValue(SnowLayerBlock.LAYERS));
        }
        return current.is(expected.getBlock());
    }
}

package dev.structint.world;

import dev.structint.Config;
import dev.structint.core.SnowLoad;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BubbleColumnBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Decides what each block <em>is</em> to the structural system: whether it can bear load at
 * all, whether it is a foundation anchor, and — if it is a structural block — what its span is.
 *
 * <p>All of this is pure state inspection (tags + collision shape); it holds no world data and
 * is safe to call from the grid adapter on the server thread.
 */
public final class BlockClassifier {

    /**
     * Whether a block participates in the system. This is the gate for being managed, being an
     * anchor, and being a structural cell.
     *
     * <p><b>Every</b> block participates — full cubes, slabs, stairs, walls, fences, panes, bars,
     * chains, trapdoors, torches, carpets, plants, redstone, signs, … — so any player-placed block
     * must trace a valid load path or it falls. The only things excluded are air, fluids (water
     * and lava), and an explicit {@code structint:exempt} tag (the small escape hatch for special
     * blocks like scaffolding). The {@code level}/{@code pos} parameters are retained for API
     * stability and possible future shape-aware rules.
     */
    @SuppressWarnings("unused")
    public static boolean isLoadBearing(BlockState state, BlockGetter level, BlockPos pos) {
        if (state.isAir()) {
            return false;
        }
        Block block = state.getBlock();
        if (block instanceof LiquidBlock || block instanceof BubbleColumnBlock) {
            return false; // water/lava (and the bubble columns living in water) are not structural
        }
        if (block instanceof BaseFireBlock) {
            // Fire replaces the block it burns. Treating it as a removal means a burning support
            // brings down what it held at once, rather than when the fire finally goes out.
            return false;
        }
        return !state.is(StructuralTags.EXEMPT);
    }

    /** A piston block in mid-move: real again in two or three ticks, judged only then. */
    public static boolean isInMotion(BlockState state) {
        return state.is(Blocks.MOVING_PISTON);
    }

    /** The largest span any material is configured with — the anchors' reach must exceed it. */
    public static int largestConfiguredSpan() {
        return Math.max(Math.max(Math.max(Config.SPAN_DIRT.get(), Config.SPAN_GENERIC.get()),
                        Math.max(Config.SPAN_WOOD.get(), Config.SPAN_STONE.get())),
                Math.max(Config.SPAN_REINFORCED.get(), Config.SPAN_METAL.get()));
    }

    public static boolean isFoundation(BlockState state) {
        return state.is(StructuralTags.FOUNDATIONS);
    }

    private static boolean isSlabOrStairs(BlockState state) {
        return state.getBlock() instanceof SlabBlock || state.getBlock() instanceof StairBlock;
    }

    /**
     * Whether a <em>natural</em> (non-player) block may act as a terrain anchor. Only genuinely
     * solid ground qualifies — full cubes, slabs and stairs. This keeps natural grass, flowers,
     * vines, snow layers, torches, etc. from becoming free infinite-reach anchors that hold up
     * player builds, while player-placed versions of those blocks still participate as structural.
     */
    public static boolean isSturdySupport(BlockState state, BlockGetter level, BlockPos pos) {
        return isSlabOrStairs(state) || state.isCollisionShapeFullBlock(level, pos);
    }

    /**
     * Whether a collapsing block may safely become a vanilla {@code FallingBlockEntity}. Only
     * single-cell, self-contained shapes (full cubes, slabs, stairs) without a block entity
     * qualify; everything else — doors/beds/tall plants (multi-cell), torches/carpets/rails/etc.
     * (can't survive a free fall), and containers/signs (block entities) — is dropped in place
     * instead, so nothing is voided, duplicated, or left as a corrupt half-block.
     */
    public static boolean canFallAsEntity(BlockState state, BlockGetter level, BlockPos pos) {
        if (state.hasBlockEntity()) {
            return false;
        }
        return isSlabOrStairs(state) || state.isCollisionShapeFullBlock(level, pos);
    }

    private static boolean isWoodenShape(BlockState state) {
        return state.is(BlockTags.WOODEN_SLABS) || state.is(BlockTags.WOODEN_STAIRS);
    }

    /**
     * Resolves the material span for a block. Explicit structural tags win (so a pack can place a
     * block in any tier); otherwise slabs/stairs are classified by material (wooden → wood,
     * anything else → stone); everything else load-bearing is generic.
     */
    public static int spanOf(BlockState state) {
        Integer tagged = taggedSpan(state);
        return tagged != null ? tagged : Config.SPAN_GENERIC.get();
    }

    /**
     * How deep the snow resting on a block is, in vanilla snow layers (0 when there is none).
     * A snow <em>block</em> (and powder snow) counts as a full-depth cover.
     */
    public static int snowDepthOf(BlockState above) {
        if (above.is(Blocks.SNOW)) {
            return above.getValue(SnowLayerBlock.LAYERS);
        }
        if (above.is(Blocks.SNOW_BLOCK) || above.is(Blocks.POWDER_SNOW)) {
            return SnowLoad.FULL_DEPTH;
        }
        return 0;
    }

    /** True when snow load is switched on at all — lets callers skip the look-up above a block. */
    public static boolean snowLoadEnabled() {
        return Config.SNOW_LOAD_LAYERS_PER_SPAN.get() > 0 && Config.SNOW_LOAD_MAX_PENALTY.get() > 0;
    }

    /**
     * The span of a block <em>if</em> it is a recognized structural material (by tag, or as a
     * slab/stair). Returns {@code null} for unclassified blocks, so tooltips appear for real
     * building materials rather than spamming every full block in the game.
     */
    public static Integer taggedSpan(BlockState state) {
        if (state.is(StructuralTags.STRUCTURAL_METAL)) {
            return Config.SPAN_METAL.get();
        }
        if (state.is(StructuralTags.STRUCTURAL_REINFORCED)) {
            return Config.SPAN_REINFORCED.get();
        }
        if (state.is(StructuralTags.STRUCTURAL_STONE)) {
            return Config.SPAN_STONE.get();
        }
        if (state.is(StructuralTags.STRUCTURAL_WOOD)) {
            return Config.SPAN_WOOD.get();
        }
        if (state.is(StructuralTags.STRUCTURAL_DIRT)) {
            return Config.SPAN_DIRT.get();
        }
        if (isSlabOrStairs(state)) {
            return isWoodenShape(state) ? Config.SPAN_WOOD.get() : Config.SPAN_STONE.get();
        }
        return null;
    }

    private BlockClassifier() {
    }
}

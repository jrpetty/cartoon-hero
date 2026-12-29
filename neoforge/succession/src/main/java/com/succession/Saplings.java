package com.succession;

import java.util.Map;

import javax.annotation.Nullable;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Which sapling grows a given tree, judged from the blocks the tree is made of. */
public final class Saplings {

    private static final Map<Block, Block> BY_LOG = Map.of(
            Blocks.OAK_LOG, Blocks.OAK_SAPLING,
            Blocks.SPRUCE_LOG, Blocks.SPRUCE_SAPLING,
            Blocks.BIRCH_LOG, Blocks.BIRCH_SAPLING,
            Blocks.JUNGLE_LOG, Blocks.JUNGLE_SAPLING,
            Blocks.ACACIA_LOG, Blocks.ACACIA_SAPLING,
            Blocks.DARK_OAK_LOG, Blocks.DARK_OAK_SAPLING,
            Blocks.MANGROVE_LOG, Blocks.MANGROVE_PROPAGULE,
            Blocks.CHERRY_LOG, Blocks.CHERRY_SAPLING);

    // Azalea trees have oak trunks; only their leaves say what they are.
    private static final Map<Block, Block> AZALEA_BY_LEAVES = Map.of(
            Blocks.AZALEA_LEAVES, Blocks.AZALEA,
            Blocks.FLOWERING_AZALEA_LEAVES, Blocks.FLOWERING_AZALEA);

    private static final Map<Block, Block> BY_LEAVES = Map.of(
            Blocks.OAK_LEAVES, Blocks.OAK_SAPLING,
            Blocks.SPRUCE_LEAVES, Blocks.SPRUCE_SAPLING,
            Blocks.BIRCH_LEAVES, Blocks.BIRCH_SAPLING,
            Blocks.JUNGLE_LEAVES, Blocks.JUNGLE_SAPLING,
            Blocks.ACACIA_LEAVES, Blocks.ACACIA_SAPLING,
            Blocks.DARK_OAK_LEAVES, Blocks.DARK_OAK_SAPLING,
            Blocks.MANGROVE_LEAVES, Blocks.MANGROVE_PROPAGULE,
            Blocks.CHERRY_LEAVES, Blocks.CHERRY_SAPLING,
            Blocks.AZALEA_LEAVES, Blocks.AZALEA,
            Blocks.FLOWERING_AZALEA_LEAVES, Blocks.FLOWERING_AZALEA);

    private Saplings() {}

    /**
     * The sapling for a tree with this trunk and canopy, or null if the trunk isn't one a
     * sapling grows (stripped logs, wood blocks, nether stems). The trunk decides, so a jungle
     * bush's oak leaves don't make it an oak; azalea trees, whose trunks are oak, are the exception.
     */
    @Nullable
    public static Block forTree(Block log, @Nullable Block leaves) {
        if (leaves != null && AZALEA_BY_LEAVES.containsKey(leaves)) {
            return AZALEA_BY_LEAVES.get(leaves);
        }
        Block sapling = BY_LOG.get(log);
        return sapling != null ? sapling : byName(log, "_log");
    }

    /** The sapling that a natural canopy of these leaves seeds, or null. */
    @Nullable
    public static Block forLeaves(Block leaves) {
        Block sapling = BY_LEAVES.get(leaves);
        return sapling != null ? sapling : byName(leaves, "_leaves");
    }

    /** Leaves that grew there (worldgen or a sapling); players can only ever place persistent ones. */
    public static boolean isNaturalLeaves(BlockState state) {
        return state.getBlock() instanceof LeavesBlock && !state.getOptionalValue(LeavesBlock.PERSISTENT).orElse(false);
    }

    /** Dark oak has no single-sapling tree: it only ever grows from a 2x2. */
    public static boolean needsFour(Block sapling) {
        return sapling == Blocks.DARK_OAK_SAPLING;
    }

    /**
     * Modded trees usually follow vanilla naming ({@code mod:redwood_log} grows from
     * {@code mod:redwood_sapling}); accept that only if the result is a tagged sapling.
     */
    @Nullable
    private static Block byName(Block block, String suffix) {
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
        if (!id.getPath().endsWith(suffix) || id.getPath().startsWith("stripped_")) {
            return null;
        }
        String base = id.getPath().substring(0, id.getPath().length() - suffix.length());
        return BuiltInRegistries.BLOCK
                .getOptional(ResourceLocation.fromNamespaceAndPath(id.getNamespace(), base + "_sapling"))
                .filter(b -> b.defaultBlockState().is(BlockTags.SAPLINGS))
                .orElse(null);
    }
}

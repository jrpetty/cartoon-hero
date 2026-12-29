package com.voxelia.mmo.progression;

import com.voxelia.mmo.config.VoxeliaConfig;
import com.voxelia.mmo.registry.VoxeliaAttachments;
import com.voxelia.mmo.skill.PlacedBlocks;
import com.voxelia.mmo.skill.XpRates;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Remembers which XP-paying blocks a player placed, so breaking them again pays no
 * XP and gets no skill Fortune. Without this, placing and breaking one block of
 * stone (or a log, or sand) is an infinite XP farm, and skill Fortune on a placed
 * log or dirt block duplicates it forever.
 *
 * <p>Data lives on each chunk ({@link VoxeliaAttachments#PLACED_BLOCKS}); a chunk
 * nobody built in carries nothing.
 */
public final class PlacedBlockTracker {
    private PlacedBlockTracker() {}

    // Placed blocks broken this tick, so the drops handler (which runs after the
    // break handler has already forgotten the position) knows to skip Fortune.
    private static final Set<String> BROKEN_THIS_TICK = new HashSet<>();

    /** Records a player placement, if the block is one that pays XP when broken. */
    public static void markPlaced(ServerLevel level, BlockPos pos, BlockState placed) {
        if (!VoxeliaConfig.ignorePlacedBlocks() || !XpRates.trackWhenPlaced(placed)) return;
        LevelChunk chunk = level.getChunkAt(pos);
        if (chunk.getData(VoxeliaAttachments.PLACED_BLOCKS.get()).add(pos.asLong())) chunk.setUnsaved(true);
    }

    /** True if a player placed the block at {@code pos}. Never creates chunk data. */
    public static boolean isPlaced(ServerLevel level, BlockPos pos) {
        LevelChunk chunk = level.getChunkAt(pos);
        return chunk.hasData(VoxeliaAttachments.PLACED_BLOCKS.get())
            && chunk.getData(VoxeliaAttachments.PLACED_BLOCKS.get()).contains(pos.asLong());
    }

    /**
     * Called as a block is broken: forgets the position and returns whether a player
     * had placed it (so the break pays nothing). Respects the config switch.
     */
    public static boolean consumeOnBreak(ServerLevel level, BlockPos pos) {
        boolean placed = forget(level, pos);
        if (placed) BROKEN_THIS_TICK.add(key(level, pos));
        return placed && VoxeliaConfig.ignorePlacedBlocks();
    }

    /** For the drops handler: was this position a placed block broken this tick? */
    public static boolean brokenPlacedThisTick(ServerLevel level, BlockPos pos) {
        return VoxeliaConfig.ignorePlacedBlocks() && BROKEN_THIS_TICK.contains(key(level, pos));
    }

    /** Clears the per-tick break memory (called at the end of every server tick). */
    public static void endTick() {
        if (!BROKEN_THIS_TICK.isEmpty()) BROKEN_THIS_TICK.clear();
    }

    /** Forgets a position (block gone some other way: explosion, piston, fell). Returns whether it was recorded. */
    public static boolean forget(ServerLevel level, BlockPos pos) {
        LevelChunk chunk = level.getChunkAt(pos);
        if (!chunk.hasData(VoxeliaAttachments.PLACED_BLOCKS.get())) return false;
        PlacedBlocks data = chunk.getData(VoxeliaAttachments.PLACED_BLOCKS.get());
        boolean was = data.remove(pos.asLong());
        if (was) chunk.setUnsaved(true);
        return was;
    }

    /** Records a position directly (a placed block that moved or landed somewhere new). */
    public static void remember(ServerLevel level, BlockPos pos) {
        LevelChunk chunk = level.getChunkAt(pos);
        if (chunk.getData(VoxeliaAttachments.PLACED_BLOCKS.get()).add(pos.asLong())) chunk.setUnsaved(true);
    }

    /**
     * A piston is about to move {@code pushed} one block toward {@code dir} and destroy
     * {@code destroyed}: placed blocks keep their "placed" mark at the new position.
     */
    public static void pistonMove(ServerLevel level, List<BlockPos> pushed, List<BlockPos> destroyed, Direction dir) {
        for (BlockPos pos : destroyed) forget(level, pos);
        List<BlockPos> moved = new ArrayList<>();
        for (BlockPos pos : pushed) {
            if (forget(level, pos)) moved.add(pos.relative(dir));
        }
        for (BlockPos pos : moved) remember(level, pos);
    }

    private static String key(ServerLevel level, BlockPos pos) {
        return level.dimension().location() + "|" + pos.asLong();
    }
}

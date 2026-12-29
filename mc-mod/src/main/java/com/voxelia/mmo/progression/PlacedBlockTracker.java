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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
    // Piston destinations already handled this tick, so touching structures are moved once.
    private static final Set<String> MOVED_THIS_TICK = new HashSet<>();
    // Blocks an explosion listed, with their state then; checked once the tick is over.
    private static final Map<String, Pending> EXPLODED = new LinkedHashMap<>();

    private record Pending(ServerLevel level, BlockPos pos, BlockState state) {}

    /** Records a player placement, if the block is one that pays XP when broken. */
    public static void markPlaced(ServerLevel level, BlockPos pos, BlockState placed) {
        if (!VoxeliaConfig.ignorePlacedBlocks() || !XpRates.trackWhenPlaced(placed)) return;
        if (!EXPLODED.isEmpty()) EXPLODED.remove(key(level, pos)); // built after the blast: keep it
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

    /**
     * End of every server tick: settles explosions and clears the per-tick memory. An
     * explosion's block list includes blocks it never breaks — wind charges, and mobs
     * when mobGriefing is off — and a protection mod may still spare some, so a mark is
     * only forgotten where the block really changed.
     */
    public static void endTick() {
        if (!EXPLODED.isEmpty()) {
            for (Pending p : EXPLODED.values()) {
                if (p.level().isLoaded(p.pos()) && p.level().getBlockState(p.pos()) != p.state()) forget(p.level(), p.pos());
            }
            EXPLODED.clear();
        }
        if (!BROKEN_THIS_TICK.isEmpty()) BROKEN_THIS_TICK.clear();
        if (!MOVED_THIS_TICK.isEmpty()) MOVED_THIS_TICK.clear();
    }

    /** Notes blocks an explosion is about to hit; see {@link #endTick}. */
    public static void explosion(ServerLevel level, List<BlockPos> affected) {
        for (BlockPos pos : affected) {
            if (!level.isLoaded(pos)) continue;
            // Only spots that are marked matter; the first record of a spot this tick wins.
            if (isPlaced(level, pos)) EXPLODED.putIfAbsent(key(level, pos), new Pending(level, pos.immutable(), level.getBlockState(pos)));
        }
    }

    /** Claims a piston destination for this tick; false if it was already handled. */
    public static boolean claimMoved(ServerLevel level, BlockPos pos) {
        return MOVED_THIS_TICK.add(key(level, pos));
    }

    /**
     * A sticky piston pulled blocks one step back toward it ({@code facing} is the
     * piston's facing): each block that landed at a destination came from the spot one
     * further along {@code facing}, and keeps its mark.
     */
    public static void pullMove(ServerLevel level, List<BlockPos> destinations, Direction facing) {
        List<BlockPos> sources = new ArrayList<>(destinations.size());
        for (BlockPos d : destinations) sources.add(d.relative(facing));
        pistonMove(level, sources, List.of(), facing.getOpposite());
    }

    /** Forgets all per-tick state (when the server stops; singleplayer reuses it per world). */
    public static void clearAll() {
        EXPLODED.clear();
        BROKEN_THIS_TICK.clear();
        MOVED_THIS_TICK.clear();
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
        if (!EXPLODED.isEmpty()) EXPLODED.remove(key(level, pos));
        LevelChunk chunk = level.getChunkAt(pos);
        if (chunk.getData(VoxeliaAttachments.PLACED_BLOCKS.get()).add(pos.asLong())) chunk.setUnsaved(true);
    }

    /**
     * A piston is about to move {@code pushed} one block toward {@code dir} and destroy
     * {@code destroyed}. Each block's new spot takes its mark exactly: a placed block stays
     * placed, and a natural one stays natural even where an old mark was left on the empty
     * spot it moves into (a placed block that burned or popped off there, say).
     */
    public static void pistonMove(ServerLevel level, List<BlockPos> pushed, List<BlockPos> destroyed, Direction dir) {
        for (BlockPos pos : destroyed) forget(level, pos);
        List<BlockPos> placed = new ArrayList<>(), natural = new ArrayList<>();
        for (BlockPos pos : pushed) (forget(level, pos) ? placed : natural).add(pos.relative(dir));
        for (BlockPos pos : natural) forget(level, pos);
        for (BlockPos pos : placed) remember(level, pos);
    }

    private static String key(ServerLevel level, BlockPos pos) {
        return level.dimension().location() + "|" + pos.asLong();
    }
}

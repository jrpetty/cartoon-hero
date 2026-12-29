package com.succession;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Set;

import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Felled trees grow back where they stood. Breaking a log of a natural tree's trunk — one
 * standing on soil, crowned by natural (non-persistent) leaves — schedules a sapling of that
 * tree's species for the spot where the trunk met the ground, after a delay. Any trunk log
 * will do, so trees brought down whole by tree-felling mods come back too. A 2x2 trunk comes
 * back as a 2x2: giant spruces and jungle trees return as giants, and dark oaks, which only
 * grow from a 2x2, return at all.
 *
 * <p>The canopy must be this tree's own: leaves touching the trunk that rises from the
 * stump, or, if the trunk was felled from the top, leaves above the stump that the cut has
 * left to decay. A log wall or post beside someone else's tree has neither, and leaves a
 * player places are persistent, so they never count. If the stump has been built over or
 * lit up by the time the sapling is due, nothing is planted.
 *
 * <p>Mangroves are left out: their trunks stand on roots, not soil, and nothing could take
 * root where they stood.
 */
public final class TreeReplanter {

    /** Enough to follow a giant jungle trunk and its branches up to its crown. */
    private static final int MAX_TRUNK_LOGS = 256;
    /** How far a trunk is followed down from the broken log to the ground, and how far its branches may spread. */
    private static final int TRUNK_HEIGHT = 32;
    private static final int TRUNK_SPREAD = 8;
    /** A severed crown hangs over its stump: within this many blocks sideways, and this high. */
    private static final int SEVERED_CROWN_RADIUS = 2;
    private static final int SEVERED_CROWN_HEIGHT = 16;
    private static final int CHECK_INTERVAL = 20;

    private TreeReplanter() {}

    /** Called for a log a player has just broken, before it's removed (the whole tree is still standing). */
    public static void onLogBroken(ServerLevel level, BlockPos pos, BlockState log) {
        if (!SuccessionConfig.REPLANT.getAsBoolean() || !SuccessionConfig.isActiveIn(level) || !log.is(BlockTags.LOGS)) {
            return;
        }
        BlockPos base = groundedBase(level, pos, log.getBlock());
        if (base == null || !level.isAreaLoaded(base, TRUNK_SPREAD + 1)) {
            return; // a branch, a log not standing on soil, or a tree at the edge of the loaded world
        }
        Block leaves = naturalCanopy(level, base, log.getBlock());
        if (leaves == null) {
            return; // no canopy of its own: a log wall, a post, a lone placed log
        }
        Block sapling = Saplings.forTree(log.getBlock(), leaves);
        if (sapling == null) {
            return;
        }
        ReplantSchedule schedule = ReplantSchedule.get(level);
        long due = level.getGameTime() + SuccessionConfig.REPLANT_DELAY_TICKS.getAsInt();
        BlockPos square = trunkSquare(level, base, log.getBlock());
        if (Saplings.needsFour(sapling)) {
            // One replant per dark oak, keyed by its square's north-west corner; felling the
            // rest of the trunk finds that entry again and restarts its clock.
            BlockPos corner = square != null ? square : pendingSquare(schedule, base, sapling);
            if (corner != null) {
                schedule.schedule(corner, sapling, due);
            }
        } else if (square != null) {
            for (BlockPos cell : BlockPos.betweenClosed(square, square.offset(1, 0, 1))) {
                schedule.schedule(cell, sapling, due);
            }
        } else {
            schedule.schedule(base, sapling, due);
        }
    }

    public static void onLevelTick(ServerLevel level) {
        if (level.getGameTime() % CHECK_INTERVAL == 0L
                && SuccessionConfig.REPLANT.getAsBoolean()
                && SuccessionConfig.isActiveIn(level)) {
            replantDue(level, level.getGameTime());
        }
    }

    /** Plants every scheduled sapling due by {@code now} whose surroundings are loaded; returns how many took. */
    public static int replantDue(ServerLevel level, long now) {
        int planted = 0;
        for (ReplantSchedule.Pending p : ReplantSchedule.get(level).takeDue(now, pos -> level.isAreaLoaded(pos, 1))) {
            if (replant(level, p.pos(), p.sapling())) {
                planted++;
            }
        }
        return planted;
    }

    private static boolean replant(ServerLevel level, BlockPos pos, Block sapling) {
        if (Saplings.needsFour(sapling)) {
            return replantSquare(level, pos, sapling);
        }
        if (!canReplant(level, pos, sapling)) {
            return false;
        }
        level.setBlockAndUpdate(pos, sapling.defaultBlockState());
        SuccessionEngine.sparkle(level, pos, 6);
        return true;
    }

    /**
     * Dark oak only grows from a 2x2, so it comes back as the whole square its trunk stood on
     * or not at all — never as lone saplings that could never grow.
     */
    private static boolean replantSquare(ServerLevel level, BlockPos corner, Block sapling) {
        for (BlockPos cell : BlockPos.betweenClosed(corner, corner.offset(1, 0, 1))) {
            if (!canReplant(level, cell, sapling)) {
                return false;
            }
        }
        for (BlockPos cell : BlockPos.betweenClosed(corner, corner.offset(1, 0, 1))) {
            level.setBlockAndUpdate(cell, sapling.defaultBlockState());
            SuccessionEngine.sparkle(level, cell, 4);
        }
        return true;
    }

    /**
     * Ground the sapling can live on, holding nothing more than what it would push aside (air,
     * grass, a dusting of snow), and not since built over or lit up by a player.
     */
    private static boolean canReplant(ServerLevel level, BlockPos pos, Block sapling) {
        BlockState here = level.getBlockState(pos);
        return (here.isAir() || here.canBeReplaced())
                && here.getFluidState().isEmpty()
                && !Claims.isClaimed(level, pos)
                && sapling.defaultBlockState().canSurvive(level, pos);
    }

    /** Follows the trunk down from {@code pos} to its lowest log; returns it if it stands on soil, else null. */
    @Nullable
    private static BlockPos groundedBase(ServerLevel level, BlockPos pos, Block log) {
        BlockPos.MutableBlockPos cursor = pos.mutable();
        for (int i = 0; i < TRUNK_HEIGHT && level.getBlockState(cursor.below()).is(log); i++) {
            cursor.move(Direction.DOWN);
        }
        return level.getBlockState(cursor.below()).is(BlockTags.DIRT) ? cursor.immutable() : null;
    }

    /** The north-west corner of a 2x2 trunk of {@code log} standing on soil that includes {@code base}, or null. */
    @Nullable
    private static BlockPos trunkSquare(ServerLevel level, BlockPos base, Block log) {
        for (int ox = -1; ox <= 0; ox++) {
            for (int oz = -1; oz <= 0; oz++) {
                BlockPos corner = base.offset(ox, 0, oz);
                boolean trunk = true;
                for (BlockPos cell : BlockPos.betweenClosed(corner, corner.offset(1, 0, 1))) {
                    if (!level.getBlockState(cell).is(log) || !level.getBlockState(cell.below()).is(BlockTags.DIRT)) {
                        trunk = false;
                        break;
                    }
                }
                if (trunk) {
                    return corner;
                }
            }
        }
        return null;
    }

    /** A square already scheduled for this sapling that includes {@code base} (its trunk partly felled), or null. */
    @Nullable
    private static BlockPos pendingSquare(ReplantSchedule schedule, BlockPos base, Block sapling) {
        for (int ox = -1; ox <= 0; ox++) {
            for (int oz = -1; oz <= 0; oz++) {
                BlockPos corner = base.offset(ox, 0, oz);
                if (schedule.at(corner).filter(p -> p.sapling() == sapling).isPresent()) {
                    return corner;
                }
            }
        }
        return null;
    }

    /** The leaves crowning the tree whose trunk rises from {@code base}, or null if it isn't a natural tree. */
    @Nullable
    private static Block naturalCanopy(ServerLevel level, BlockPos base, Block log) {
        Block touching = leavesTouchingTrunk(level, base, log);
        return touching != null ? touching : severedCrownAbove(level, base);
    }

    /**
     * Follows the trunk up from the stump — sideways and diagonally too, for branches and
     * leaning acacia trunks — and returns the first natural leaves touching it.
     */
    @Nullable
    private static Block leavesTouchingTrunk(ServerLevel level, BlockPos base, Block log) {
        Set<BlockPos> trunk = new HashSet<>();
        Deque<BlockPos> frontier = new ArrayDeque<>();
        trunk.add(base);
        frontier.add(base);
        while (!frontier.isEmpty() && trunk.size() <= MAX_TRUNK_LOGS) {
            BlockPos pos = frontier.poll();
            for (Direction side : Direction.values()) {
                BlockState touching = level.getBlockState(pos.relative(side));
                if (Saplings.isNaturalLeaves(touching)) {
                    return touching.getBlock();
                }
            }
            for (BlockPos next : BlockPos.betweenClosed(pos.offset(-1, 0, -1), pos.offset(1, 1, 1))) {
                boolean nearTrunk = Math.abs(next.getX() - base.getX()) <= TRUNK_SPREAD && Math.abs(next.getZ() - base.getZ()) <= TRUNK_SPREAD;
                if (nearTrunk && level.getBlockState(next).is(log) && trunk.add(next.immutable())) {
                    frontier.add(next.immutable());
                }
            }
        }
        return null;
    }

    /**
     * A tree felled from the top leaves its crown hanging over the stump, cut off from any log,
     * so its leaves have started to decay — unlike a neighbouring tree's, which are still held.
     */
    @Nullable
    private static Block severedCrownAbove(ServerLevel level, BlockPos base) {
        int r = SEVERED_CROWN_RADIUS;
        for (BlockPos pos : BlockPos.betweenClosed(base.offset(-r, 1, -r), base.offset(r, SEVERED_CROWN_HEIGHT, r))) {
            BlockState state = level.getBlockState(pos);
            if (Saplings.isNaturalLeaves(state)
                    && state.getOptionalValue(LeavesBlock.DISTANCE).orElse(0) == LeavesBlock.DECAY_DISTANCE) {
                return state.getBlock();
            }
        }
        return null;
    }
}

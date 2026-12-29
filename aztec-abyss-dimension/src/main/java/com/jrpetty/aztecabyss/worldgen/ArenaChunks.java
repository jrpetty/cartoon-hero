package com.jrpetty.aztecabyss.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;

import java.util.Comparator;

/**
 * Keeps the whole of an arena awake while somebody is fighting in it.
 *
 * <p>The Bridge is a hundred and thirty blocks from the door you arrive at to
 * the gate the horde comes out of. On a server whose view distance is eight
 * chunks or less, that gate was not loaded: the wave was put into a place that
 * did not exist yet, nothing could be found when the living were counted, and
 * the round was declared won with nobody having seen an enemy. On the last
 * round the boss went the same way, and so did the run.
 *
 * <p>So the arena holds its own ground, whatever the server's view distance is.
 * The hold lapses by itself fifteen seconds after it was last renewed, which
 * means a crash or a forgotten cleanup cannot leave chunks loaded for ever.
 */
public final class ArenaChunks {

    private static final TicketType<ChunkPos> HOLD =
            TicketType.create("aztecabyss_arena", Comparator.comparingLong(ChunkPos::toLong), 300);
    /** The ticket distance at which the chunk itself still moves its mobs. */
    private static final int AWAKE = 2;
    /** Past this many chunks it is a landscape and not an arena, and is left to the players' own view. */
    private static final int MOST = 400;

    private ArenaChunks() {
    }

    /** Renews the hold over everything inside {@code area}. Call it every few seconds. */
    public static void hold(ServerLevel level, AABB area) {
        int x0 = ((int) Math.floor(area.minX)) >> 4;
        int x1 = ((int) Math.floor(area.maxX)) >> 4;
        int z0 = ((int) Math.floor(area.minZ)) >> 4;
        int z1 = ((int) Math.floor(area.maxZ)) >> 4;
        if ((long) (x1 - x0 + 1) * (z1 - z0 + 1) > MOST) {
            return;
        }
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                ChunkPos at = new ChunkPos(x, z);
                level.getChunkSource().addRegionTicket(HOLD, at, AWAKE, at);
            }
        }
    }

    /** Whether a mob put at every one of these places would be able to move. */
    public static boolean awake(ServerLevel level, BlockPos... places) {
        for (BlockPos p : places) {
            if (!level.isPositionEntityTicking(p)) {
                return false;
            }
        }
        return true;
    }
}

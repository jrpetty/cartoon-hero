package com.jrpetty.aztecabyss.maze;

import com.jrpetty.aztecabyss.worldgen.Bulk;
import com.jrpetty.aztecabyss.worldgen.Deco;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * Where the Grievers go.
 *
 * <p>They had one behaviour: appear near a runner, chase them, and at dawn be
 * teleported to a map corner and deleted. Both ends of that were nothing. They
 * came from nowhere, which meant the maze had no geography of danger - every
 * corridor was equally likely to produce one, so no corridor was frightening for
 * a reason. And they left by being removed, which is the least interesting way
 * for a monster to stop existing.
 *
 * <p>A Griever hole fixes both ends with one object. Sixteen of them, sunk
 * through the floor at fixed points across the map, each a shaft down into a
 * chamber. They come <em>up</em> out of the nearest one at dusk and they go back
 * down the nearest one at dawn, in front of you, with the sound of something
 * heavy going into a hole.
 *
 * <h2>What that buys</h2>
 *
 * <p>The map acquires danger you can learn. Knowing where the holes are is worth
 * something a chart cannot tell you - a route that threads between four of them
 * is a bad route however short it is, and a Runner who has charted the holes has
 * knowledge the Glade will actually plan around.
 *
 * <p>It also gives dawn a picture. "The scraping fades" was a line of text; a
 * dozen things turning round mid-chase and walking away down a hole is an event.
 */
public final class GrieverHoles {

    /** Holes across the maze, laid out on a four by four grid. */
    private static final int PER_AXIS = 4;
    public static final int COUNT = PER_AXIS * PER_AXIS;

    /** Rows stamped per hole while the map is being built. */
    private static final int ROWS_PER_HOLE = 12;
    public static final int SLICES = COUNT * ROWS_PER_HOLE;
    /** The bedrock under the water at the bottom of one: the lowest block in the maze. */
    static final int BOTTOM_Y = MazeData.FLOOR_Y - ROWS_PER_HOLE;

    /** How far below the corridor floor the chamber sits. */
    private static final int DEPTH = 9;

    private static final BlockState AIR = Blocks.AIR.defaultBlockState();

    private GrieverHoles() {
    }

    /**
     * Where hole {@code i} is.
     *
     * <p>Spread evenly and then nudged by an odd multiplier so the grid is not
     * legible as a grid - sixteen holes at exactly regular intervals would be a
     * pattern you learn once and never think about again, which is the opposite
     * of the point.
     */
    public static BlockPos hole(int i) {
        int gx = i % PER_AXIS;
        int gz = i / PER_AXIS;
        int step = MazeData.GRID / PER_AXIS;
        int cellX = gx * step + step / 2 + (i * 7) % 5 - 2;
        int cellZ = gz * step + step / 2 + (i * 11) % 5 - 2;
        cellX = Math.max(2, Math.min(MazeData.GRID - 3, cellX));
        cellZ = Math.max(2, Math.min(MazeData.GRID - 3, cellZ));
        // Never in the clearing. A hole in the Glade would make the one safe
        // place on the map the most dangerous one on it.
        if (MazeData.inGlade(cellX, cellZ)) {
            cellX = cellX < MazeData.GRID / 2 ? MazeData.GLADE_MIN_CELL - 4 : MazeData.GLADE_MAX_CELL + 4;
        }
        return new BlockPos(
                MazeData.corridorMin(cellX) + 1,
                MazeData.FLOOR_Y,
                MazeData.corridorMin(cellZ) + 1);
    }

    /** The nearest hole to a position, for coming up out of or going back down. */
    public static BlockPos nearest(BlockPos to) {
        BlockPos best = hole(0);
        double bestD = Double.MAX_VALUE;
        for (int i = 0; i < COUNT; i++) {
            BlockPos h = hole(i);
            double d = h.distSqr(to);
            if (d < bestD) {
                bestD = d;
                best = h;
            }
        }
        return best;
    }

    /** The nearest hole that is at least {@code min} blocks away. */
    public static BlockPos nearestBeyond(BlockPos to, int min) {
        BlockPos best = null;
        double bestD = Double.MAX_VALUE;
        double floor = (double) min * min;
        for (int i = 0; i < COUNT; i++) {
            BlockPos h = hole(i);
            double d = h.distSqr(to);
            if (d >= floor && d < bestD) {
                bestD = d;
                best = h;
            }
        }
        return best == null ? nearest(to) : best;
    }

    /** Whether a hole goes down through this cell's floor. */
    static boolean isHole(int cx, int cz) {
        for (int i = 0; i < COUNT; i++) {
            BlockPos h = hole(i);
            if (h.getX() / MazeData.CELL == cx && h.getZ() / MazeData.CELL == cz) {
                return true;
            }
        }
        return false;
    }

    /** One hole, a course at a time from the corridor floor down. */
    static void stampSlice(ServerLevel level, int slice) {
        Bulk.Writer w = Bulk.writer(level);
        BlockPos h = hole(slice / ROWS_PER_HOLE);
        int row = slice % ROWS_PER_HOLE;
        int y = MazeData.FLOOR_Y - row;
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                int far = Math.max(Math.abs(dx), Math.abs(dz));
                int x = h.getX() + dx;
                int z = h.getZ() + dz;
                float worn = Deco.hashUnit(x, y, z, 0x40);
                BlockState rock = (worn < 0.5f ? Blocks.DEEPSLATE : worn < 0.8f ? Blocks.COBBLED_DEEPSLATE
                        : worn < 0.92f ? Blocks.SCULK : Blocks.CRACKED_DEEPSLATE_BRICKS).defaultBlockState();
                if (row == 0) {
                    // The rim, so the mouth can be made out from the far end of a
                    // corridor and not only by the person going into it.
                    if (far == 2) {
                        w.set(x, y, z, (worn < 0.6f ? Blocks.CRACKED_DEEPSLATE_BRICKS : worn < 0.85f
                                ? Blocks.COBBLED_DEEPSLATE : Blocks.SCULK).defaultBlockState());
                    } else if (far < 2) {
                        w.set(x, y, z, AIR);
                        w.set(x, y + 1, z, AIR);
                        w.set(x, y + 2, z, AIR);
                    }
                } else if (row < DEPTH) {
                    if (far <= 2) {
                        w.set(x, y, z, far < 2 ? AIR : rock);
                    }
                } else if (row < DEPTH + 2) {
                    // The den: a block wider all round than the shaft, except for
                    // the bit of wall the ladder is on, which goes to the bottom.
                    w.set(x, y, z, far == 3 || dx == 2 && dz == 0 ? rock : AIR);
                } else {
                    // Water where the shaft comes down. Falling in should cost
                    // somebody the climb, not the run.
                    w.set(x, y, z, far < 2 ? Blocks.WATER.defaultBlockState() : rock);
                    w.set(x, y - 1, z, Blocks.BEDROCK.defaultBlockState());
                }
            }
        }
        // One ladder, water to daylight, with nothing missing out of it. It used
        // to stop three blocks short of the floor of the den, and whoever fell in
        // stayed in.
        boolean wet = row == DEPTH + 2;
        w.set(h.getX() + 1, y, h.getZ(), Blocks.LADDER.defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.WEST)
                .setValue(BlockStateProperties.WATERLOGGED, wet));
        if (wet) {
            w.set(h.getX() - 2, y + 1, h.getZ() - 2, Blocks.SOUL_LANTERN.defaultBlockState());
            w.set(h.getX() - 2, y + 1, h.getZ() + 1, Blocks.BONE_BLOCK.defaultBlockState());
        }
    }

    /**
     * Solid ground beside a hole to put something on.
     *
     * <p>Spawning one <em>in</em> the mouth would drop it straight back down the
     * shaft it was supposed to be climbing out of. The middle of the next cell
     * along, because they are nearly as wide as the corridor: anywhere else and
     * one side of it starts inside the wall.
     */
    public static BlockPos mouthSpawn(ServerLevel level, BlockPos h) {
        int cx = h.getX() / MazeData.CELL;
        int cz = h.getZ() / MazeData.CELL;
        MazeData.Layout layout = MazeRuntime.todaysLayout(level);
        for (net.minecraft.core.Direction d : net.minecraft.core.Direction.Plane.HORIZONTAL) {
            int nx = cx + d.getStepX();
            int nz = cz + d.getStepZ();
            if (MazePlan.walkable(nx, nz) && !isHole(nx, nz) && MazeData.isOpen(cx, cz, nx, nz, layout)) {
                return MazePlan.middle(nx, nz);
            }
        }
        return null;
    }
}

package com.jrpetty.aztecabyss.maze;

import com.jrpetty.aztecabyss.worldgen.Bulk;
import com.jrpetty.aztecabyss.worldgen.Deco;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * The Dead Glade: somebody else's clearing, and what became of it.
 *
 * <p>The maze had exactly two destinations - the way out, and back home - and
 * everything between them was corridor you crossed as fast as you could. That
 * makes exploration a pure cost: the only reason to turn down an unknown
 * corridor was that it might be the way out, and if it wasn't, the trip was
 * wasted. A map with one prize in it is a puzzle, not a place.
 *
 * <p>So there is a second clearing out there. A group came up before you, built
 * the same things you built, and did not get out. It is smaller than yours,
 * ruined, and it is the only place in the maze that is worth reaching for a
 * reason other than escape.
 *
 * <h2>Where it is, and why not the middle</h2>
 *
 * <p>The obvious answer is the centre of the map. The centre of the map is your
 * Glade - cells 40 to 55 of 96, dead middle - so the Dead Glade sits deep in the
 * south-west instead, about twenty cells past your own wall and at least twenty
 * from any exit. Far enough that reaching it is a decision about how to spend a
 * day, and not on the way to anything.
 *
 * <h2>What is in it</h2>
 *
 * <p>Their charts, which is the real reward. Reading the lectern in their map
 * room marks everything they had surveyed onto your Glade's chart - a large
 * region around their clearing, free, that your Runners would otherwise spend
 * days walking. Once per game, and it is worth the trip.
 *
 * <p>And their supplies, which they did not get to use.
 *
 * <h2>It stays put; the way in does not</h2>
 *
 * <p>The camp is fixed - the same cells, the same buildings, for the life of the
 * world - and the maze reshapes around it every night like it reshapes around
 * everything else. What changes is where its wall has fallen in: three breaches,
 * chosen from its own name so a preset always opens the same ones, and no two of
 * the seven presets share a set. Learning "on day four you go in from the east"
 * is a real thing a veteran can know.
 *
 * <p>The breaches are picked from the ones that open onto corridor a runner can
 * actually reach, not by hash alone. That distinction is not theoretical: on one
 * of the seven presets, hash-alone put every single breach on unreachable
 * corridor, and the camp would simply have been sealed for a day with nothing to
 * say why.
 */
public final class DeadGlade {

    /** North-west corner, in cells. Deep south-west, clear of every exit. */
    public static final int CELL_X = 16;
    public static final int CELL_Z = 70;
    /**
     * Ten cells against your sixteen.
     *
     * <p>Smaller on purpose. It has to read as the same kind of place without
     * competing with home, and a ruin the size of the Glade would be a second
     * settlement rather than a warning.
     */
    public static final int SPAN_CELLS = 10;

    private static final int Y = MazeData.FLOOR_Y;

    /** How far their survey reached, in cells, from the middle of their camp. */
    private static final int CHART_RADIUS = 14;

    private DeadGlade() {
    }

    public static int minBlock() {
        return CELL_X * MazeData.CELL;
    }

    public static int maxBlock() {
        return (CELL_X + SPAN_CELLS) * MazeData.CELL - 1;
    }

    public static int minBlockZ() {
        return CELL_Z * MazeData.CELL;
    }

    public static int maxBlockZ() {
        return (CELL_Z + SPAN_CELLS) * MazeData.CELL - 1;
    }

    public static int centreX() {
        return (minBlock() + maxBlock()) / 2;
    }

    public static int centreZ() {
        return (minBlockZ() + maxBlockZ()) / 2;
    }

    /** Where their charts are kept. The one block here worth right-clicking. */
    public static BlockPos lectern() {
        return new BlockPos(centreX() + 12, Y + 1, centreZ() - 8);
    }

    /** Does the camp stand on this cell? Nothing in the maze runs through it, and none of the moving walls are in it. */
    public static boolean coversCell(int cellX, int cellZ) {
        return cellX >= CELL_X && cellX < CELL_X + SPAN_CELLS
                && cellZ >= CELL_Z && cellZ < CELL_Z + SPAN_CELLS;
    }

    public static boolean inside(BlockPos at) {
        return at.getX() >= minBlock() && at.getX() <= maxBlock()
                && at.getZ() >= minBlockZ() && at.getZ() <= maxBlockZ();
    }

    // ------------------------------------------------------------------
    // Building
    // ------------------------------------------------------------------

    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    /** Nothing is built in this strip inside the wall, so a breach anywhere always lets out onto open ground. */
    private static final int VERGE = 4;

    private static BlockState s(Block b) {
        return b.defaultBlockState();
    }

    public static void build(ServerLevel level) {
        Bulk.Writer w = Bulk.writer(level);
        int x0 = minBlock();
        int z0 = minBlockZ();
        ground(w);
        theirBox(level, w);
        hut(w, x0 + 7, z0 + 8, 9, 7, 0);
        hut(w, x0 + 21, z0 + 6, 8, 7, 1);
        hut(w, x0 + 8, z0 + 21, 7, 8, 2);
        field(level, w, x0 + 41, z0 + 43);
        graves(level, w, x0 + 6, z0 + 40);
        mapRoom(level, w);
        gallowsTree(w, x0 + 28, z0 + 43);
        carcass(level, w, x0 + 42, z0 + 9);
        snags(w);
        rubble(w);
        undergrowth(w);
        // Walled last, so nothing scattered writes over the perimeter. The
        // breaches themselves are cut by the reshape, which runs straight after
        // the build and every night after that.
        for (int x = minBlock(); x <= maxBlock(); x++) {
            MazeStone.fallenColumn(w, x, minBlockZ());
            MazeStone.fallenColumn(w, x, maxBlockZ());
        }
        for (int z = minBlockZ() + 1; z < maxBlockZ(); z++) {
            MazeStone.fallenColumn(w, minBlock(), z);
            MazeStone.fallenColumn(w, maxBlock(), z);
        }
        restock(level);
    }

    /**
     * Ground that lost.
     *
     * <p>Your Glade is grass with worn paths through it. This is the same
     * clearing after nobody tended it: podzol and coarse dirt where the paths
     * were, gravel where things fell, and the grass only holding on at the
     * edges. The contrast is the whole point - it should be recognisably the
     * same kind of place and obviously finished.
     */
    private static void ground(Bulk.Writer w) {
        for (int x = minBlock(); x <= maxBlock(); x++) {
            for (int z = minBlockZ(); z <= maxBlockZ(); z++) {
                double d = Math.hypot(x - centreX(), z - centreZ());
                float v = MazeStone.noise(x, z, 8, 0x71) * 0.75f + Deco.hashUnit(x, 0, z, 0x72) * 0.25f
                        + (float) Math.max(-0.22, Math.min(0.16, (d - 20) * 0.012));
                BlockState top = s(v < 0.24f ? Blocks.GRAVEL : v < 0.40f ? Blocks.COARSE_DIRT
                        : v < 0.52f ? Blocks.PODZOL : v < 0.58f ? Blocks.ROOTED_DIRT
                        : v < 0.78f ? Blocks.GRASS_BLOCK : Blocks.MOSS_BLOCK);
                w.column(x, z, Y - 3, Y - 1, s(Blocks.DIRT));
                w.set(x, Y, z, top);
                w.column(x, z, Y + 1, MazeData.WALL_TOP_Y, AIR);
            }
        }
    }

    /**
     * Their Box, fallen in.
     *
     * <p>The same deepslate cage as yours, which is the detail that should land
     * hardest: it is not a different structure, it is your structure with the
     * bars torn open and the lift never coming again.
     */
    private static void theirBox(ServerLevel level, Bulk.Writer w) {
        int cx = centreX();
        int cz = centreZ();
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                int far = Math.max(Math.abs(dx), Math.abs(dz));
                float worn = Deco.hashUnit(cx + dx, 1, cz + dz, 0x73);
                w.set(cx + dx, Y, cz + dz, s(far == 4 ? worn < 0.5f ? Blocks.COBBLED_DEEPSLATE : Blocks.GRAVEL
                        : far == 3 ? Blocks.CRACKED_DEEPSLATE_BRICKS
                        : worn < 0.6f ? Blocks.EXPOSED_COPPER : Blocks.OXIDIZED_COPPER));
                if (far != 3) {
                    continue;
                }
                boolean corner = Math.abs(dx) == 3 && Math.abs(dz) == 3;
                // Broken off at different heights, so it reads as collapsed
                // rather than as a shorter cage. The west side is simply gone.
                int stands = corner ? 3 + (int) (worn * 3) : dx == -3 ? 0 : (int) (worn * 4.6f);
                for (int h = 1; h <= stands; h++) {
                    w.set(cx + dx, Y + h, cz + dz, s(corner ? Blocks.DEEPSLATE_BRICKS : Blocks.IRON_BARS));
                }
                if (corner) {
                    w.set(cx + dx, Y + stands + 1, cz + dz, s(Blocks.DEEPSLATE_BRICK_WALL));
                }
            }
        }
        // The one side of the cage that is still whole, and what they wrote on it.
        for (int dx = -1; dx <= 1; dx++) {
            w.column(cx + dx, cz - 3, Y + 1, Y + 2, s(Blocks.DEEPSLATE_BRICKS));
        }
        w.set(cx, Y + 1, cz, s(Blocks.CHEST));
        w.set(cx + 2, Y + 1, cz - 2, s(Blocks.COBWEB));
        w.set(cx + 2, Y + 1, cz + 2, s(Blocks.COBWEB));
        MazeSigns.wall(level, new BlockPos(cx, Y + 2, cz - 2), Direction.SOUTH,
                "§8— THE BOX —", "§0It stopped", "§0coming.");
    }

    /**
     * What is left of a hut: one end of it, roof and all, and the rest going
     * down to nothing. Whole columns only, so no wall is ever held up by a
     * wall that has gone.
     */
    private static void hut(Bulk.Writer w, int x0, int z0, int wide, int deep, int kind) {
        Block plank = kind == 1 ? Blocks.SPRUCE_PLANKS : Blocks.DARK_OAK_PLANKS;
        Block stair = kind == 1 ? Blocks.SPRUCE_STAIRS : Blocks.DARK_OAK_STAIRS;
        Block post = kind == 1 ? Blocks.SPRUCE_LOG : Blocks.DARK_OAK_LOG;
        int z1 = z0 + deep - 1;
        for (int dx = 0; dx < wide; dx++) {
            for (int dz = 0; dz < deep; dz++) {
                int x = x0 + dx;
                int z = z0 + dz;
                float worn = Deco.hashUnit(x, 2, z, 0x74 + kind);
                boolean edge = dx == 0 || dx == wide - 1 || dz == 0 || dz == deep - 1;
                boolean corner = (dx == 0 || dx == wide - 1) && (dz == 0 || dz == deep - 1);
                if (!edge) {
                    w.set(x, Y, z, s(worn < 0.72f - dx * 0.05f ? plank : worn < 0.9f
                            ? Blocks.COARSE_DIRT : Blocks.ROOTED_DIRT));
                    continue;
                }
                w.set(x, Y, z, s(worn < 0.5f ? Blocks.COBBLESTONE : Blocks.MOSSY_COBBLESTONE));
                int stands = dx <= 2 ? 4 : Math.round(4.2f - (dx - 2) * 0.9f + worn * 1.6f - 0.8f);
                boolean door = dz == deep - 1 && (dx == 3 || dx == 4);
                if (door) {
                    continue;
                }
                stands = corner ? Math.max(2, stands) : Math.max(0, Math.min(4, stands));
                for (int h = 1; h <= stands; h++) {
                    w.set(x, Y + h, z, corner ? MazeStone.upright(post)
                            : s(h == 1 ? worn < 0.5f ? Blocks.MOSSY_COBBLESTONE : Blocks.COBBLESTONE : plank));
                }
            }
        }
        // The window in the end that stands.
        w.set(x0, Y + 2, z0 + deep / 2, AIR);
        w.set(x0, Y + 3, z0 + deep / 2, AIR);
        // And the roof over that end, down to where it let go.
        int half = deep / 2;
        for (int dx = -1; dx <= 3; dx++) {
            for (int k = 0; k <= half; k++) {
                if (dx == 3 && Deco.hashUnit(x0, k, z0, 0x75) < 0.5f) {
                    continue;
                }
                int y = Y + 4 + k;
                int north = z0 - 1 + k;
                int south = z1 + 1 - k;
                w.set(x0 + dx, y, north, Deco.stairs(stair, Direction.SOUTH));
                w.set(x0 + dx, y, south, Deco.stairs(stair, Direction.NORTH));
                if (dx == 0) {
                    for (int z = north + 1; z < south; z++) {
                        if (y > Y + 4) {
                            w.set(x0, y, z, s(plank));
                        }
                    }
                }
                if (k == half) {
                    for (int z = north + 1; z < south; z++) {
                        w.set(x0 + dx, y, z, s(plank));
                    }
                }
            }
        }
        // What came down, lying where it landed.
        for (int dx = 0; dx < 4; dx++) {
            w.set(x0 + wide - 4 + dx, Y + 1, z0 + 2, MazeStone.lying(post, Direction.Axis.X));
        }
        w.set(x0 + 1, Y + 1, z0 + 1, s(Blocks.BARREL).setValue(BlockStateProperties.FACING, Direction.UP));
        w.set(x0 + 1, Y + 1, z1 - 1, s(Blocks.HAY_BLOCK));
        w.set(x0 + 1, Y + 4, z0 + 1, s(Blocks.COBWEB));
        w.set(x0 + 2, Y + 1, z1 - 1, s(kind == 0 ? Blocks.BROWN_CARPET : Blocks.GRAY_CARPET));
    }

    /** A field that went to seed, still fenced by somebody who cared. */
    private static void field(ServerLevel level, Bulk.Writer w, int x0, int z0) {
        for (int dx = -1; dx <= 12; dx++) {
            for (int dz = -1; dz <= 9; dz++) {
                int x = x0 + dx;
                int z = z0 + dz;
                boolean edge = dx == -1 || dx == 12 || dz == -1 || dz == 9;
                float worn = Deco.hashUnit(x, 3, z, 0x76);
                if (!edge) {
                    w.set(x, Y, z, s(dz % 3 == 2 ? Blocks.PACKED_MUD : worn < 0.3f ? Blocks.ROOTED_DIRT : Blocks.COARSE_DIRT));
                    if (dz % 3 != 2 && worn > 0.72f) {
                        w.set(x, Y + 1, z, s(Blocks.DEAD_BUSH));
                    }
                } else if (worn > 0.2f && !(dz == -1 && (dx == 5 || dx == 6))) {
                    // The fence, mostly still standing. Mostly is what makes it sad.
                    w.set(x, Y + 1, z, s(Blocks.DARK_OAK_FENCE));
                }
            }
        }
        // Whoever was left standing guard over it.
        int sx = x0 + 8;
        int sz = z0 + 5;
        w.set(sx, Y, sz, s(Blocks.PACKED_MUD));
        w.set(sx, Y + 1, sz, s(Blocks.DARK_OAK_FENCE));
        w.set(sx, Y + 2, sz, s(Blocks.HAY_BLOCK));
        w.set(sx, Y + 3, sz, s(Blocks.CARVED_PUMPKIN).setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
        board(level, w, x0 + 4, z0 - 2, "§2THE FIELD", "§0We ate well", "§0for a while.");
    }

    /**
     * Their Deadheads, and it is bigger than yours.
     *
     * <p>Two dozen graves for a camp of this size, and one more dug and not
     * filled in. Nobody has to say what happened here.
     */
    private static void graves(ServerLevel level, Bulk.Writer w, int x0, int z0) {
        for (int i = 0; i < 25; i++) {
            int x = x0 + i % 5 * 4;
            int z = z0 + i / 5 * 3 + (i % 2);
            float worn = Deco.hashUnit(x, 4, z, 0x77);
            for (int dz = 0; dz <= 1; dz++) {
                w.set(x, Y, z + dz, s(worn < 0.5f ? Blocks.COARSE_DIRT : Blocks.PODZOL));
            }
            if (i == 24) {
                w.set(x, Y, z + 1, AIR);
                w.set(x, Y + 1, z, s(Blocks.COBBLESTONE_WALL));
                w.set(x + 1, Y + 1, z + 1, s(Blocks.COARSE_DIRT));
                continue;
            }
            w.set(x, Y + 1, z, s(worn < 0.35f ? Blocks.MOSSY_COBBLESTONE_WALL : worn < 0.6f ? Blocks.COBBLESTONE_WALL
                    : worn < 0.8f ? Blocks.MOSSY_STONE_BRICK_SLAB : Blocks.COBBLED_DEEPSLATE_WALL));
        }
        board(level, w, x0 + 9, z0 - 3, "§8ALL OF THEM", "§0We stopped", "§0counting.");
    }

    /** A notice nailed to a post, facing north. */
    private static void board(ServerLevel level, Bulk.Writer w, int x, int z, String... lines) {
        w.column(x, z, Y + 1, Y + 2, MazeStone.upright(Blocks.STRIPPED_DARK_OAK_LOG));
        w.set(x, Y + 3, z, Deco.slab(Blocks.DARK_OAK_SLAB, false));
        w.set(x, Y, z - 1, s(Blocks.GRAVEL));
        w.set(x, Y + 1, z - 1, AIR);
        MazeSigns.wall(level, new BlockPos(x, Y + 2, z - 1), Direction.NORTH, lines);
    }

    /**
     * Their map room, and the charts inside it.
     *
     * <p>Deepslate, like yours, because it is the one thing any group in here
     * would build to last. The lectern is the reason the whole camp exists.
     */
    private static void mapRoom(ServerLevel level, Bulk.Writer w) {
        BlockPos lec = lectern();
        int x0 = lec.getX() - 4;
        int z0 = lec.getZ() - 3;
        for (int dx = -1; dx <= 9; dx++) {
            for (int dz = -1; dz <= 7; dz++) {
                int x = x0 + dx;
                int z = z0 + dz;
                float worn = Deco.hashUnit(x, 5, z, 0x78);
                boolean outside = dx < 0 || dx > 8 || dz < 0 || dz > 6;
                boolean edge = !outside && (dx == 0 || dx == 8 || dz == 0 || dz == 6);
                if (outside) {
                    w.set(x, Y, z, s(worn < 0.5f ? Blocks.COBBLED_DEEPSLATE : Blocks.GRAVEL));
                    // The eave, all the way round, resting against the roof.
                    w.set(x, Y + 5, z, Deco.slab(Blocks.DEEPSLATE_TILE_SLAB, false));
                    continue;
                }
                w.set(x, Y, z, s(edge ? Blocks.POLISHED_DEEPSLATE : worn < 0.3f
                        ? Blocks.CRACKED_DEEPSLATE_TILES : Blocks.DEEPSLATE_TILES));
                if (edge) {
                    // Still standing, unlike everything else here. Cracked, not
                    // collapsed: they built this one properly.
                    boolean pier = (dx == 0 || dx == 8) && (dz == 0 || dz == 6);
                    for (int h = 1; h <= 4; h++) {
                        w.set(x, Y + h, z, s(pier ? Blocks.POLISHED_DEEPSLATE
                                : Deco.hashUnit(x, h, z, 0x79) < 0.28f ? Blocks.CRACKED_DEEPSLATE_BRICKS
                                : Blocks.DEEPSLATE_BRICKS));
                    }
                }
                w.set(x, Y + 5, z, s(Blocks.DEEPSLATE_TILES));
                if (dx > 0 && dx < 8 && dz > 0 && dz < 6) {
                    w.set(x, Y + 6, z, Deco.slab(Blocks.DEEPSLATE_TILE_SLAB, false));
                }
            }
        }
        for (int dx = 3; dx <= 5; dx++) {
            w.column(x0 + dx, z0 + 6, Y + 1, Y + 3, AIR);
        }
        w.set(x0, Y + 2, z0 + 3, s(Blocks.IRON_BARS));
        w.set(x0 + 8, Y + 2, z0 + 3, s(Blocks.IRON_BARS));
        w.set(x0 + 1, Y + 4, z0 + 1, Deco.hangingLantern(false));
        w.set(x0 + 7, Y + 4, z0 + 5, Deco.hangingLantern(false));
        w.set(x0 + 7, Y + 4, z0 + 1, s(Blocks.COBWEB));
        w.column(x0 + 1, z0 + 1, Y + 1, Y + 2, s(Blocks.BOOKSHELF));
        w.column(x0 + 2, z0 + 1, Y + 1, Y + 1, s(Blocks.BOOKSHELF));
        w.column(x0 + 7, z0 + 1, Y + 1, Y + 2, s(Blocks.BOOKSHELF));
        w.set(x0 + 6, Y + 1, z0 + 1, s(Blocks.CARTOGRAPHY_TABLE));
        w.set(lec, s(Blocks.LECTERN).setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH));
        MazeSigns.wall(level, new BlockPos(lec.getX(), Y + 3, z0 + 1), Direction.SOUTH,
                "§6THE CHARTS", "§0Everything", "§0we mapped.", "§8Read them.");
    }

    /** A bough: logs laid end to end, each touching the last. Returns where it stopped. */
    private static BlockPos limb(Bulk.Writer w, Block wood, int x, int y, int z, double dx, double dy, double dz, int n) {
        BlockPos at = new BlockPos(x, y, z);
        for (int i = 1; i <= n; i++) {
            at = new BlockPos((int) Math.round(x + dx * i), (int) Math.round(y + dy * i), (int) Math.round(z + dz * i));
            w.set(at, s(wood));
        }
        return at;
    }

    /** The tree in the middle of the camp. It has been dead longer than they have. */
    private static void gallowsTree(Bulk.Writer w, int x, int z) {
        Block wood = Blocks.DARK_OAK_WOOD;
        for (int dx = 0; dx <= 1; dx++) {
            for (int dz = 0; dz <= 1; dz++) {
                w.column(x + dx, z + dz, Y, Y + 10, s(wood));
            }
        }
        w.column(x, z, Y + 11, Y + 17, s(wood));
        for (int[] root : new int[][]{{-1, 0, 2}, {0, 2, 1}, {2, 1, 3}, {1, -1, 2}, {-1, 1, 1}, {2, 0, 1}, {0, -1, 1}}) {
            w.column(x + root[0], z + root[1], Y, Y + root[2], s(wood));
        }
        limb(w, wood, x, Y + 13, z, -0.8, 0.6, 0.2, 5);
        limb(w, wood, x, Y + 16, z, 0.6, 0.8, -0.5, 4);
        limb(w, wood, x, Y + 11, z, 0.3, 0.6, 0.9, 6);
        limb(w, wood, x + 1, Y + 9, z, 0.9, 0.4, -0.5, 5);
        BlockPos over = limb(w, wood, x, Y + 9, z, -1.0, 0.25, -0.4, 7);
        BlockPos other = limb(w, wood, x + 1, Y + 10, z + 1, 0.9, 0.2, 0.5, 5);
        for (BlockPos end : new BlockPos[]{over, other}) {
            for (int i = 1; i <= 3; i++) {
                w.set(end.below(i), Deco.chain(Direction.Axis.Y));
            }
            w.set(end.below(4), Deco.hangingLantern(true));
        }
        w.set(x - 1, Y + 9, z + 1, s(Blocks.COBWEB));
    }

    /** They killed one. It is still lying where it fell. */
    private static void carcass(ServerLevel level, Bulk.Writer w, int x0, int z0) {
        for (int dx = -2; dx <= 13; dx++) {
            for (int dz = -5; dz <= 5; dz++) {
                double out = Math.hypot((dx - 5.5) / 8.0, dz / 5.0);
                if (out + Deco.hashUnit(x0 + dx, 6, z0 + dz, 0x7A) * 0.4 < 1.05) {
                    w.set(x0 + dx, Y, z0 + dz, s(out < 0.75 ? Blocks.SCULK : Blocks.COARSE_DIRT));
                }
            }
        }
        BlockState bone = s(Blocks.BONE_BLOCK);
        BlockState along = MazeStone.lying(Blocks.BONE_BLOCK, Direction.Axis.X);
        for (int dx = 0; dx <= 11; dx++) {
            w.set(x0 + dx, Y + 1, z0, along);
        }
        for (int dx = 2; dx <= 8; dx += 2) {
            int high = dx == 2 || dx == 8 ? 3 : 4;
            for (int side = -1; side <= 1; side += 2) {
                w.set(x0 + dx, Y + 1, z0 + side, bone);
                w.set(x0 + dx, Y + 1, z0 + side * 2, bone);
                w.column(x0 + dx, z0 + side * 3, Y + 1, Y + high - 1, bone);
                w.set(x0 + dx, Y + high, z0 + side * 2, bone);
            }
        }
        // The head, and the metal that was in it.
        for (int dx = -2; dx <= -1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                w.set(x0 + dx, Y + 1, z0 + dz, bone);
            }
        }
        w.set(x0 - 2, Y + 2, z0 - 1, s(Blocks.OXIDIZED_CUT_COPPER));
        w.set(x0 - 2, Y + 2, z0 + 1, s(Blocks.OXIDIZED_CUT_COPPER));
        w.set(x0 - 1, Y + 2, z0, s(Blocks.SCULK));
        w.set(x0 + 5, Y + 2, z0, s(Blocks.SOUL_LANTERN));
        board(level, w, x0 + 1, z0 + 7, "§4WE KILLED ONE", "§0It did not", "§0help.");
    }

    /** Dead trees, on their own, where the wood used to be. */
    private static void snags(Bulk.Writer w) {
        int[][] at = {{34, 11, 7}, {38, 6, 5}, {51, 25, 8}, {48, 32, 6}, {53, 37, 7}, {24, 17, 5}, {19, 34, 7},
                {8, 34, 6}, {35, 52, 7}, {24, 53, 6}, {36, 35, 5}, {50, 20, 6}};
        for (int[] a : at) {
            int x = minBlock() + a[0];
            int z = minBlockZ() + a[1];
            int seed = Deco.hash(x, 0, z, 0x7B);
            w.column(x, z, Y + 1, Y + a[2], MazeStone.upright(Blocks.SPRUCE_LOG));
            double turn = (seed & 1023) / 1023.0 * Math.PI * 2.0;
            limb(w, Blocks.SPRUCE_WOOD, x, Y + a[2] - 2, z, Math.cos(turn), 0.5, Math.sin(turn), 2);
            limb(w, Blocks.SPRUCE_WOOD, x, Y + a[2] - 3, z, -Math.cos(turn), 0.6, -Math.sin(turn), 2);
        }
    }

    /** Fallen stone, in heaps rather than sprinkled, each one lying up against itself. */
    private static void rubble(Bulk.Writer w) {
        for (int i = 0; i < 34; i++) {
            int x = minBlock() + VERGE + 1 + (Deco.hash(i, 0, 1, 0x7C) & 0xFFFF) % (SPAN_CELLS * MazeData.CELL - 2 * VERGE - 2);
            int z = minBlockZ() + VERGE + 1 + (Deco.hash(i, 1, 2, 0x7C) & 0xFFFF) % (SPAN_CELLS * MazeData.CELL - 2 * VERGE - 2);
            boolean clear = true;
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    clear &= w.state(x + dx, Y + 1, z + dz).isAir() && turf(w.state(x + dx, Y, z + dz));
                }
            }
            if (!clear) {
                continue;
            }
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    float roll = Deco.hashUnit(x + dx, 7, z + dz, 0x7D);
                    if (dx == 0 && dz == 0) {
                        w.set(x, Y + 1, z, s(Blocks.MOSSY_COBBLESTONE));
                        if (roll < 0.6f) {
                            w.set(x, Y + 2, z, s(roll < 0.3f ? Blocks.STONE_BRICK_SLAB : Blocks.MOSSY_STONE_BRICK_SLAB));
                        }
                    } else if (roll < 0.62f) {
                        w.set(x + dx, Y + 1, z + dz, s(roll < 0.2f ? Blocks.COBBLESTONE_SLAB
                                : roll < 0.4f ? Blocks.MOSSY_COBBLESTONE_SLAB : roll < 0.52f
                                ? Blocks.CRACKED_STONE_BRICKS : Blocks.MOSSY_STONE_BRICK_SLAB));
                    }
                }
            }
        }
    }

    private static boolean turf(BlockState ground) {
        return ground.is(Blocks.GRASS_BLOCK) || ground.is(Blocks.MOSS_BLOCK) || ground.is(Blocks.PODZOL)
                || ground.is(Blocks.COARSE_DIRT) || ground.is(Blocks.ROOTED_DIRT) || ground.is(Blocks.GRAVEL);
    }

    private static void undergrowth(Bulk.Writer w) {
        for (int x = minBlock() + 1; x < maxBlock(); x++) {
            for (int z = minBlockZ() + 1; z < maxBlockZ(); z++) {
                BlockState ground = w.state(x, Y, z);
                if (!turf(ground) || ground.is(Blocks.GRAVEL) || !w.state(x, Y + 1, z).isAir()) {
                    continue;
                }
                float roll = Deco.hashUnit(x, 8, z, 0x7E);
                boolean green = ground.is(Blocks.GRASS_BLOCK) || ground.is(Blocks.MOSS_BLOCK);
                if (roll < 0.05f) {
                    w.set(x, Y + 1, z, s(Blocks.DEAD_BUSH));
                } else if (green && roll < 0.30f) {
                    w.set(x, Y + 1, z, s(roll < 0.24f ? Blocks.SHORT_GRASS : Blocks.FERN));
                } else if (ground.is(Blocks.MOSS_BLOCK) && roll > 0.8f) {
                    w.set(x, Y + 1, z, s(Blocks.MOSS_CARPET));
                }
            }
        }
    }

    /** What they left behind, put back for each new game. */
    static void restock(ServerLevel level) {
        fill(level, new BlockPos(centreX(), Y + 1, centreZ()),
                new ItemStack(Items.IRON_INGOT, 6),
                new ItemStack(Items.STRING, 8),
                new ItemStack(Items.TORCH, 16),
                MazeSerum.create());
        fill(level, new BlockPos(minBlock() + 8, Y + 1, minBlockZ() + 9),
                new ItemStack(Items.BREAD, 3), new ItemStack(Items.WHEAT_SEEDS, 8));
        fill(level, new BlockPos(minBlock() + 22, Y + 1, minBlockZ() + 7),
                new ItemStack(Items.ARROW, 12), new ItemStack(Items.LEATHER, 4), new ItemStack(Items.COAL, 6));
        fill(level, new BlockPos(minBlock() + 9, Y + 1, minBlockZ() + 22),
                new ItemStack(Items.PAPER, 6), new ItemStack(Items.GLASS_BOTTLE, 3), new ItemStack(Items.GOLDEN_APPLE));
    }

    // ------------------------------------------------------------------
    // The wall, and the ways in
    // ------------------------------------------------------------------

    /** Breaches cut per night. Enough to vary the approach, few enough to hunt. */
    private static final int BREACHES = 3;
    /** Ten possible breaches a side, four sides. */
    private static final int PER_SIDE = SPAN_CELLS;
    public static final int CANDIDATES = PER_SIDE * 4;

    /** Which side candidate {@code i} is on: 0 west, 1 east, 2 north, 3 south. */
    private static int side(int i) {
        return i / PER_SIDE;
    }

    private static int along(int i) {
        return i % PER_SIDE;
    }

    /** The maze cell a breach opens onto, outside the wall. */
    public static int[] candidateOutside(int i) {
        int k = along(i);
        return switch (side(i)) {
            case 0 -> new int[]{CELL_X - 1, CELL_Z + k};
            case 1 -> new int[]{CELL_X + SPAN_CELLS, CELL_Z + k};
            case 2 -> new int[]{CELL_X + k, CELL_Z - 1};
            default -> new int[]{CELL_X + k, CELL_Z + SPAN_CELLS};
        };
    }

    /**
     * Every cell you can reach from a Glade door with the camp sealed.
     *
     * <p>The whole point of asking: a breach onto a pocket of maze nobody can
     * get to is a camp nobody can enter. The old code picked breaches by hash
     * alone, and on one of the seven presets every single one of them opened
     * onto unreachable corridor - the camp would simply have been sealed for a
     * day, with nothing to say why.
     */
    private static boolean[] reachableFromDoors(MazeData.Layout layout) {
        boolean[] seen = new boolean[MazeData.GRID * MazeData.GRID];
        java.util.ArrayDeque<int[]> queue = new java.util.ArrayDeque<>();
        for (int[] door : MazeBuilder.DOOR_CELLS) {
            seen[door[1] * MazeData.GRID + door[0]] = true;
            queue.add(new int[]{door[0], door[1]});
        }
        int[][] steps = {{0, -1}, {0, 1}, {-1, 0}, {1, 0}};
        while (!queue.isEmpty()) {
            int[] at = queue.poll();
            for (int[] step : steps) {
                int nx = at[0] + step[0];
                int nz = at[1] + step[1];
                if (nx < 0 || nz < 0 || nx >= MazeData.GRID || nz >= MazeData.GRID) {
                    continue;
                }
                if (seen[nz * MazeData.GRID + nx] || MazeData.inGlade(nx, nz)
                        || coversCell(nx, nz)) {
                    continue;
                }
                if (!MazeData.isOpen(at[0], at[1], nx, nz, layout)) {
                    continue;
                }
                seen[nz * MazeData.GRID + nx] = true;
                queue.add(new int[]{nx, nz});
            }
        }
        return seen;
    }

    /**
     * Tonight's ways in, chosen from the breaches that actually go somewhere.
     *
     * <p>Deterministic from the layout's own name, so the same preset always
     * opens the same wall and a veteran can genuinely learn "on day four you go
     * in from the east". Across the seven presets no two share a set, so the
     * approach really does move.
     */
    public static java.util.List<Integer> breachesFor(MazeData.Layout layout) {
        java.util.List<Integer> usable = new java.util.ArrayList<>();
        boolean[] reach = reachableFromDoors(layout);
        for (int i = 0; i < CANDIDATES; i++) {
            int[] out = candidateOutside(i);
            if (out[0] < 0 || out[1] < 0 || out[0] >= MazeData.GRID || out[1] >= MazeData.GRID) {
                continue;
            }
            if (reach[out[1] * MazeData.GRID + out[0]]) {
                usable.add(i);
            }
        }
        java.util.List<Integer> picked = new java.util.ArrayList<>();
        if (usable.isEmpty()) {
            return picked;
        }
        // Spread across distinct faces before doubling up on one. The north
        // face has far more reachable candidates than the others - usually ten
        // of ten against nought-to-four - so a flat pick landed all three
        // breaches on the same wall on some presets, and "the way in moves"
        // quietly became "you always come in from the north".
        java.util.List<Integer> faces = new java.util.ArrayList<>();
        for (int i : usable) {
            int f = i / PER_SIDE;
            if (!faces.contains(f)) {
                faces.add(f);
            }
        }
        int h = layout.name().hashCode() & 0x7FFFFFFF;
        for (int n = 0; n < BREACHES; n++) {
            int face = faces.get((h + n) % faces.size());
            java.util.List<Integer> onFace = new java.util.ArrayList<>();
            for (int i : usable) {
                if (i / PER_SIDE == face && !picked.contains(i)) {
                    onFace.add(i);
                }
            }
            if (onFace.isEmpty()) {
                continue;
            }
            picked.add(onFace.get((h + n * 3) % onFace.size()));
        }
        return picked;
    }

    /**
     * Shuts yesterday's ways in and opens today's.
     *
     * <p>Run with the nightly reshape, so the camp stays put while the maze
     * rearranges itself around it and the way in is somewhere else in the
     * morning.
     */
    public static void applyBreaches(ServerLevel level, MazeData.Layout layout) {
        if (layout == null) {
            return;
        }
        Bulk.Writer w = Bulk.writer(level);
        java.util.List<Integer> open = breachesFor(layout);
        for (int i = 0; i < CANDIDATES; i++) {
            boolean stands = !w.state(at(i, 2, 0).getX(), Y + 2, at(i, 2, 0).getZ()).isAir();
            if (open.contains(i) || !stands) {
                breach(w, i, open.contains(i));
            }
        }
    }

    /** A column of candidate {@code i}: 1 to 4 across, {@code in} blocks inside the camp's wall. */
    private static BlockPos at(int i, int across, int in) {
        int k = along(i) * MazeData.CELL + across;
        return switch (side(i)) {
            case 0 -> new BlockPos(minBlock() + in, Y, minBlockZ() + k);
            case 1 -> new BlockPos(maxBlock() - in, Y, minBlockZ() + k);
            case 2 -> new BlockPos(minBlock() + k, Y, minBlockZ() + in);
            default -> new BlockPos(minBlock() + k, Y, maxBlockZ() - in);
        };
    }

    /**
     * One collapsed section, as wide as the corridor behind it.
     *
     * <p>Both skins of it: the camp's own wall, and the maze's, which backs onto
     * it. Only the inner one used to come down, so what looked like a way out
     * from inside was a hollow with a wall at the back of it.
     */
    private static void breach(Bulk.Writer w, int i, boolean open) {
        for (int across = MazeData.CORRIDOR_MIN; across <= MazeData.CORRIDOR_MAX; across++) {
            BlockPos camp = at(i, across, 0);
            BlockPos maze = at(i, across, -1);
            boolean flank = across == MazeData.CORRIDOR_MIN || across == MazeData.CORRIDOR_MAX;
            MazeStone.fallenColumn(w, camp.getX(), camp.getZ());
            MazeStone.wallColumn(w, maze.getX(), maze.getZ());
            // A ragged head, higher in the middle, so it reads as fallen rather
            // than as a doorway somebody cut.
            int head = (flank ? 4 : 7) + (int) (Deco.hashUnit(camp.getX(), i, camp.getZ(), 0x7F) * 3);
            if (open) {
                w.column(camp.getX(), camp.getZ(), Y + 1, Y + head, AIR);
                w.column(maze.getX(), maze.getZ(), Y + 1, Y + head - 1, AIR);
                w.set(camp.getX(), Y, camp.getZ(), s(Blocks.COBBLESTONE));
                w.set(maze.getX(), Y, maze.getZ(), s(Blocks.MOSSY_COBBLESTONE));
            }
            for (int in = 1; in <= 2; in++) {
                BlockPos spill = at(i, across, in);
                float roll = Deco.hashUnit(spill.getX(), 9, spill.getZ(), 0x7F);
                w.set(spill.getX(), Y + 1, spill.getZ(), !open || !flank || roll > 0.7f ? AIR
                        : s(roll < 0.35f && in == 1 ? Blocks.MOSSY_COBBLESTONE : Blocks.MOSSY_COBBLESTONE_SLAB));
            }
        }
    }

    // ------------------------------------------------------------------
    // The charts
    // ------------------------------------------------------------------

    /**
     * Reading their survey.
     *
     * <p>Marks everything within {@link #CHART_RADIUS} cells of their camp onto
     * the Glade's chart - a large region your Runners would otherwise spend days
     * walking, handed over in one go. That is the reason to come here, and it is
     * deliberately information rather than loot: a chest of iron would make this
     * a supply run, and the one thing this place should change is what the Glade
     * <em>knows</em>.
     *
     * <p>Once per game. Their notes do not get better on a second reading.
     */
    public static boolean readCharts(ServerLevel level, ServerPlayer who) {
        if (level.getServer() == null) {
            return false;
        }
        MazeCharts charts = MazeCharts.get(level.getServer());
        int cellX = centreX() / MazeData.CELL;
        int cellZ = centreZ() / MazeData.CELL;

        int fresh = 0;
        for (int dx = -CHART_RADIUS; dx <= CHART_RADIUS; dx++) {
            for (int dz = -CHART_RADIUS; dz <= CHART_RADIUS; dz++) {
                int x = cellX + dx;
                int z = cellZ + dz;
                if (x < 0 || z < 0 || x >= MazeData.GRID || z >= MazeData.GRID) {
                    continue;
                }
                if (MazeData.inGlade(x, z)) {
                    continue;
                }
                if (charts.chart(who.getUUID(), x, z, null)) {
                    fresh++;
                }
            }
        }
        MazeClock clock = MazeClock.get(level);
        int today = clock.day();
        // One reading a day, and a day of this game: a player who read them all
        // last time round was told for ever after that there was nothing new.
        int reading = clock.session() * 100 + today + 1;
        if (fresh == 0) {
            // The survey is spent, but the notes keep drying: a return visit on
            // a later day hands over the newly legible pages. The walk back out
            // here is the price of the next three days of intel.
            if (who.getPersistentData().getInt(NOTES_DAY) != reading) {
                who.getPersistentData().putInt(NOTES_DAY, reading);
                who.getInventory().placeItemBackInInventory(loreBook(clock.session(), today));
                who.displayClientMessage(Component.literal(
                        "§6✦ More of the notes have dried. §7The next days are legible."), false);
                level.playSound(null, who.blockPosition(), SoundEvents.BOOK_PAGE_TURN,
                        SoundSource.BLOCKS, 1.0F, 0.8F);
                return true;
            }
            who.displayClientMessage(Component.literal(
                    "§7You have already read these. §8Nothing here you do not know."), true);
            return false;
        }
        for (ServerPlayer p : level.players()) {
            p.displayClientMessage(Component.literal(
                    "§6§l✦ THEIR CHARTS §r§7— §f" + who.getGameProfile().getName()
                            + "§7 read the Dead Glade's survey. §f" + fresh
                            + "§7 cells added to the chart."), false);
            level.playSound(null, p.blockPosition(), SoundEvents.BEACON_ACTIVATE,
                    SoundSource.BLOCKS, 1.0F, 1.3F);
        }
        // Charting is a Runner's trade, so it pays a Runner's day.
        MazeDayWork.get(level).add(level, who, MazeJobs.RUNNER, Math.min(fresh, 40));
        // And the real prize: the last group kept notes, and the maze repeats.
        who.getPersistentData().putInt(NOTES_DAY, reading);
        who.getInventory().placeItemBackInInventory(loreBook(clock.session(), today));
        who.displayClientMessage(Component.literal(
                "§6✦ Among the charts: a bound notebook. §7The last group kept notes."), false);
        return true;
    }

    // ------------------------------------------------------------------
    // The Last Group's Notes
    // ------------------------------------------------------------------

    /** PersistentData key: the game and day a Notes volume was last handed over. */
    private static final String NOTES_DAY = "aztecabyss_notes_day";

    /** How many days of the calendar one volume of the notes covers. */
    private static final int NOTES_WINDOW = 3;

    /**
     * The lectern's second reward: a written book quoting the door calendar.
     * The maze moves in the same order for ever, so the previous group's diary
     * genuinely predicts tomorrow. It reads as
     * lore and functions as intel, which is the best kind of reward: the
     * words are only worth carrying home because they are true.
     *
     * <p>Only a three-day window is legible per visit - today and the two
     * nights after it. A book that named every portal for the whole game made
     * finding the camp once into solving the game; a diary that keeps drying
     * makes the camp somewhere you go BACK to, through corridors that have
     * moved since last time.
     */
    private static ItemStack loreBook(int session, int fromDay) {
        java.util.List<net.minecraft.server.network.Filterable<Component>> pages =
                new java.util.ArrayList<>();
        pages.add(net.minecraft.server.network.Filterable.passThrough(Component.literal(
                "We counted the days.\n\nThe maze counts them too. It repeats - the same"
                        + " doors on the same nights, the same way out on the same"
                        + " mornings.\n\nNobody believed us either.\n\n   - the ones"
                        + " before")));
        int limit = Math.max(1, com.jrpetty.aztecabyss.config.AbyssConfig.MAZE_DAY_LIMIT.get());
        // The raid forecast, in the fiction's voice, from the real calendar -
        // so it stays true if the schedule is ever retuned. This page is in
        // every volume: the wall is everyone's problem on every visit.
        StringBuilder tested = new StringBuilder();
        StringBuilder came = new StringBuilder();
        for (int d = 0; d < limit; d++) {
            if (!MazeRaid.raidNight(d)) {
                continue;
            }
            StringBuilder onto = MazeRaid.probeNight(d) ? tested : came;
            if (!onto.isEmpty()) {
                onto.append(", and the ");
            }
            onto.append(ordinal(d + 1));
        }
        pages.add(net.minecraft.server.network.Filterable.passThrough(Component.literal(
                "They tried the wall while we slept."
                        + (tested.isEmpty() ? "" : "\n\nTested it on the " + tested + " night.")
                        + (came.isEmpty() ? "" : "\n\nCame in strength on the " + came + ".")
                        + "\n\nCount the nights. They do.")));
        int first = Math.max(0, Math.min(fromDay, limit - 1));
        int last = Math.min(limit - 1, first + NOTES_WINDOW - 1);
        for (int day = first; day <= last; day++) {
            StringBuilder page = new StringBuilder();
            page.append("DAY ").append(day + 1).append("\n\n");
            if (day == 0) {
                page.append("The maze wakes the way it always wakes.\n\n");
            } else {
                java.util.Set<String> moved = MazeDoors.changedOvernight(MazeDoors.page(session, day));
                int opened = 0;
                int closed = 0;
                java.util.Map<String, Integer> where = new java.util.LinkedHashMap<>();
                for (String id : moved) {
                    MazeData.TogglePoint tp = MazeData.togglePoints().get(id);
                    if (tp == null) {
                        continue;
                    }
                    if (MazeDoors.dayState(MazeDoors.page(session, day)).contains(id)) {
                        opened++;
                    } else {
                        closed++;
                    }
                    int[] e = MazeBuilder.parseEdge(tp.edge());
                    if (e != null) {
                        where.merge(MazePlan.name(MazeBuilder.sectionOf(e[0], e[1])), 1, Integer::sum);
                    }
                }
                page.append("In the night, ").append(opened).append(" ways open and ")
                        .append(closed).append(" close");
                if (!where.isEmpty()) {
                    page.append(" - most of it ");
                    String busiest = null;
                    int most = 0;
                    for (var e : where.entrySet()) {
                        if (e.getValue() > most) {
                            most = e.getValue();
                            busiest = e.getKey();
                        }
                    }
                    page.append("in ").append(busiest);
                }
                page.append(".\n\n");
            }
            MazeData.Exit ex = MazeData.exit(MazeDoors.exitOn(MazeDoors.page(session, day)));
            if (ex != null) {
                int section = MazePlan.sectionOfExit(ex);
                page.append("The door stands in ").append(MazePlan.name(section))
                        .append(", ").append(MazePlan.where(section)).append(".");
            }
            pages.add(net.minecraft.server.network.Filterable.passThrough(
                    Component.literal(page.toString())));
        }
        if (last < limit - 1) {
            // The mechanic, said in the fiction's voice: come back for more.
            pages.add(net.minecraft.server.network.Filterable.passThrough(Component.literal(
                    "The ink beyond here has run.\n\nDamp gets into everything in this"
                            + " place.\n\nCome back when more has dried.")));
        } else {
            pages.add(net.minecraft.server.network.Filterable.passThrough(Component.literal(
                    "If you are reading this, we did not carry it out.\n\nCarry it out.")));
        }
        ItemStack book = new ItemStack(net.minecraft.world.item.Items.WRITTEN_BOOK);
        book.set(net.minecraft.core.component.DataComponents.WRITTEN_BOOK_CONTENT,
                new net.minecraft.world.item.component.WrittenBookContent(
                        net.minecraft.server.network.Filterable.passThrough(
                                "The Last Group's Notes, days " + (first + 1) + "-" + (last + 1)),
                        "the ones before", 0, pages, true));
        return book;
    }

    /** "third", "fifth" - the notes count nights the way people do. */
    private static String ordinal(int n) {
        return switch (n) {
            case 1 -> "first";
            case 2 -> "second";
            case 3 -> "third";
            case 4 -> "fourth";
            case 5 -> "fifth";
            case 6 -> "sixth";
            case 7 -> "seventh";
            case 8 -> "eighth";
            case 9 -> "ninth";
            case 10 -> "tenth";
            default -> n + "th";
        };
    }

    // ------------------------------------------------------------------

    private static void fill(ServerLevel level, BlockPos at, ItemStack... items) {
        BlockEntity be = level.getBlockEntity(at);
        if (!(be instanceof Container box)) {
            return;
        }
        box.clearContent();
        for (int i = 0; i < items.length && i < box.getContainerSize(); i++) {
            box.setItem(i, items[i]);
        }
    }
}

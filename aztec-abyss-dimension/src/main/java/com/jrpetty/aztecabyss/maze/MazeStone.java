package com.jrpetty.aztecabyss.maze;

import com.jrpetty.aztecabyss.worldgen.Bulk;
import com.jrpetty.aztecabyss.worldgen.Deco;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * What the walls and the floor of the maze are made of, everywhere.
 *
 * <p>A pure function of position. The builder, the nightly reshape and the
 * inspector all ask the same question here and get the same answer, so a wall
 * that slides back at midnight is block for block the wall that was there - the
 * reshape used to grow a plain grey patch in whatever it closed.
 *
 * <h2>How a wall is put together</h2>
 *
 * <p>Two blocks thick and forty high, one block belonging to each of the cells
 * it stands between. A flat face that size looks like a loading screen however
 * it is textured, so it has a skeleton: a post at every cell corner, a dark
 * plinth, a band above head height and another near the top, and most walls are
 * cut back a block below the top band on <em>one</em> side. That throws a line of
 * pillars down every corridor, and leaves a niche between each pair of them for
 * things to stand in without taking any of the corridor. Only ever one side,
 * because both would be a hole.
 *
 * <h2>How it is weathered</h2>
 *
 * <p>In patches. Every block used to roll its own dice, which from any distance
 * is television static. Here a smooth noise picks a place along a run of blocks
 * chosen to sit next to each other - clean stone, cracked, mossy, moss - and the
 * dice only roughen the edges, so damp spreads down a wall in a shape.
 */
final class MazeStone {

    /** Courses from the bottom of the wall. */
    static final int HEIGHT = MazeData.WALL_TOP_Y - MazeData.WALL_BASE_Y + 1;
    static final int BAND = 5;
    static final int LINTEL = 34;

    static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final BlockState FILLER = Blocks.BARRIER.defaultBlockState();

    /** One section's stone: the run its walls weather along, its floor, and its trim. */
    record Palette(BlockState[] wall, BlockState[] floor, BlockState plinth, BlockState post,
                   BlockState band, BlockState accent) {
    }

    private static BlockState s(Block b) {
        return b.defaultBlockState();
    }

    private static BlockState[] run(Block... blocks) {
        BlockState[] out = new BlockState[blocks.length];
        for (int i = 0; i < blocks.length; i++) {
            out[i] = blocks[i].defaultBlockState();
        }
        return out;
    }

    private static final Palette[] PALETTES = {
            // 0 The Hive: black stone going red and soft.
            new Palette(
                    run(Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.POLISHED_BLACKSTONE_BRICKS,
                            Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS, Blocks.BLACKSTONE, Blocks.BLACKSTONE,
                            Blocks.RED_NETHER_BRICKS, Blocks.NETHER_WART_BLOCK, Blocks.NETHER_WART_BLOCK),
                    run(Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.BLACKSTONE, Blocks.BLACKSTONE,
                            Blocks.BLACKSTONE, Blocks.SOUL_SOIL, Blocks.NETHERRACK, Blocks.NETHER_WART_BLOCK),
                    s(Blocks.POLISHED_BLACKSTONE), s(Blocks.POLISHED_BLACKSTONE_BRICKS),
                    s(Blocks.CHISELED_POLISHED_BLACKSTONE), s(Blocks.RED_NETHER_BRICKS)),
            // 1 The Rustworks: tuff and copper, all of it waxed so it never changes.
            new Palette(
                    run(Blocks.STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS, Blocks.TUFF_BRICKS, Blocks.TUFF_BRICKS,
                            Blocks.WAXED_OXIDIZED_CUT_COPPER, Blocks.WAXED_WEATHERED_CUT_COPPER,
                            Blocks.WAXED_EXPOSED_CUT_COPPER, Blocks.WAXED_CUT_COPPER),
                    run(Blocks.DEEPSLATE_TILES, Blocks.DEEPSLATE_TILES, Blocks.TUFF_BRICKS, Blocks.POLISHED_TUFF,
                            Blocks.TUFF_BRICKS, Blocks.WAXED_WEATHERED_CUT_COPPER, Blocks.WAXED_OXIDIZED_CUT_COPPER),
                    s(Blocks.DEEPSLATE_TILES), s(Blocks.POLISHED_TUFF),
                    s(Blocks.CHISELED_TUFF_BRICKS), s(Blocks.WAXED_CHISELED_COPPER)),
            // 2 The Overgrowth: old stone losing to moss.
            new Palette(
                    run(Blocks.STONE_BRICKS, Blocks.STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS,
                            Blocks.MOSSY_STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS,
                            Blocks.MOSSY_COBBLESTONE, Blocks.MOSS_BLOCK),
                    run(Blocks.STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS, Blocks.MOSSY_COBBLESTONE,
                            Blocks.COARSE_DIRT, Blocks.MOSS_BLOCK, Blocks.MOSS_BLOCK, Blocks.MOSS_BLOCK),
                    s(Blocks.MOSSY_COBBLESTONE), s(Blocks.COBBLED_DEEPSLATE),
                    s(Blocks.CHISELED_STONE_BRICKS), s(Blocks.LIME_TERRACOTTA)),
            // 3 The Boneyard: sandstone, bleached.
            new Palette(
                    run(Blocks.ANDESITE, Blocks.STONE_BRICKS, Blocks.SANDSTONE, Blocks.SMOOTH_SANDSTONE,
                            Blocks.CUT_SANDSTONE, Blocks.SMOOTH_SANDSTONE, Blocks.END_STONE_BRICKS, Blocks.BONE_BLOCK),
                    run(Blocks.PACKED_MUD, Blocks.COARSE_DIRT, Blocks.SMOOTH_SANDSTONE, Blocks.SANDSTONE,
                            Blocks.SMOOTH_SANDSTONE, Blocks.CUT_SANDSTONE, Blocks.BONE_BLOCK),
                    s(Blocks.PACKED_MUD), s(Blocks.CUT_SANDSTONE),
                    s(Blocks.CHISELED_SANDSTONE), s(Blocks.YELLOW_TERRACOTTA)),
            // 4 The Cistern: stone that has been under water.
            new Palette(
                    run(Blocks.STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS, Blocks.STONE_BRICKS, Blocks.PRISMARINE_BRICKS,
                            Blocks.PRISMARINE, Blocks.PRISMARINE, Blocks.DARK_PRISMARINE, Blocks.DARK_PRISMARINE),
                    run(Blocks.STONE_BRICKS, Blocks.MOSSY_COBBLESTONE, Blocks.PRISMARINE_BRICKS,
                            Blocks.PRISMARINE, Blocks.PRISMARINE, Blocks.CLAY, Blocks.DARK_PRISMARINE),
                    s(Blocks.DARK_PRISMARINE), s(Blocks.DARK_PRISMARINE),
                    s(Blocks.PRISMARINE_BRICKS), s(Blocks.CYAN_TERRACOTTA)),
            // 5 The Frost Gallery: white stone and old ice. No ice underfoot: it is a place to run.
            new Palette(
                    run(Blocks.STONE_BRICKS, Blocks.POLISHED_ANDESITE, Blocks.DIORITE, Blocks.POLISHED_DIORITE,
                            Blocks.CALCITE, Blocks.SNOW_BLOCK, Blocks.PACKED_ICE, Blocks.PACKED_ICE),
                    run(Blocks.POLISHED_ANDESITE, Blocks.POLISHED_DIORITE, Blocks.SNOW_BLOCK, Blocks.SNOW_BLOCK,
                            Blocks.CALCITE, Blocks.SNOW_BLOCK, Blocks.SNOW_BLOCK),
                    s(Blocks.POLISHED_ANDESITE), s(Blocks.POLISHED_ANDESITE),
                    s(Blocks.POLISHED_DIORITE), s(Blocks.BLUE_ICE)),
            // 6 The Hollow: deepslate with crystal in the cracks.
            new Palette(
                    run(Blocks.DEEPSLATE_BRICKS, Blocks.DEEPSLATE_BRICKS, Blocks.CRACKED_DEEPSLATE_BRICKS,
                            Blocks.DEEPSLATE_TILES, Blocks.DEEPSLATE_TILES, Blocks.SMOOTH_BASALT,
                            Blocks.SMOOTH_BASALT, Blocks.AMETHYST_BLOCK),
                    run(Blocks.DEEPSLATE_TILES, Blocks.POLISHED_DEEPSLATE, Blocks.DEEPSLATE_TILES,
                            Blocks.COBBLED_DEEPSLATE, Blocks.SMOOTH_BASALT, Blocks.SMOOTH_BASALT, Blocks.AMETHYST_BLOCK),
                    s(Blocks.POLISHED_DEEPSLATE), s(Blocks.SMOOTH_BASALT),
                    s(Blocks.CHISELED_DEEPSLATE), s(Blocks.AMETHYST_BLOCK)),
            // 7 The Bloom: pale stone, blossom, soft ground.
            new Palette(
                    run(Blocks.STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS, Blocks.STONE_BRICKS, Blocks.POLISHED_ANDESITE,
                            Blocks.DIORITE, Blocks.POLISHED_DIORITE, Blocks.WHITE_TERRACOTTA, Blocks.PINK_TERRACOTTA),
                    run(Blocks.STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS, Blocks.MOSS_BLOCK, Blocks.GRASS_BLOCK,
                            Blocks.MOSS_BLOCK, Blocks.GRASS_BLOCK, Blocks.MOSS_BLOCK),
                    s(Blocks.MOSSY_STONE_BRICKS), s(Blocks.STRIPPED_CHERRY_LOG),
                    s(Blocks.CHERRY_PLANKS), s(Blocks.MAGENTA_TERRACOTTA)),
    };

    /** The paving of the old roads. The same everywhere, so a road is a road in any section. */
    private static final BlockState[] PAVING = run(Blocks.SMOOTH_STONE, Blocks.POLISHED_ANDESITE,
            Blocks.SMOOTH_STONE, Blocks.ANDESITE, Blocks.STONE_BRICKS);

    /** The walls that move. They look like machinery, because they are. */
    private static final BlockState SLAB = s(Blocks.POLISHED_DEEPSLATE);
    private static final BlockState SLAB_EDGE = s(Blocks.DEEPSLATE_TILES);
    private static final BlockState SLAB_BAND = s(Blocks.CHISELED_DEEPSLATE);
    /** What they run on, left showing in the floor when they are drawn back. */
    private static final BlockState TRACK = s(Blocks.DEEPSLATE_TILES);

    private MazeStone() {
    }

    static Palette palette(int section) {
        return PALETTES[section];
    }

    // ------------------------------------------------------------------
    // Noise
    // ------------------------------------------------------------------

    private static float smooth(float t) {
        return t * t * (3.0f - 2.0f * t);
    }

    /** Smooth value noise over the ground plane, 0 to 1. */
    static float noise(int x, int z, int scale, int salt) {
        int gx = Math.floorDiv(x, scale);
        int gz = Math.floorDiv(z, scale);
        float fx = smooth((x - gx * scale) / (float) scale);
        float fz = smooth((z - gz * scale) / (float) scale);
        float a = Deco.hashUnit(gx, 0, gz, salt);
        float b = Deco.hashUnit(gx + 1, 0, gz, salt);
        float c = Deco.hashUnit(gx, 0, gz + 1, salt);
        float d = Deco.hashUnit(gx + 1, 0, gz + 1, salt);
        return (a + (b - a) * fx) * (1 - fz) + (c + (d - c) * fx) * fz;
    }

    private static float level(int x, int z, int gy, int salt) {
        int scale = 6;
        int gx = Math.floorDiv(x, scale);
        int gz = Math.floorDiv(z, scale);
        float fx = smooth((x - gx * scale) / (float) scale);
        float fz = smooth((z - gz * scale) / (float) scale);
        float a = Deco.hashUnit(gx, gy, gz, salt);
        float b = Deco.hashUnit(gx + 1, gy, gz, salt);
        float c = Deco.hashUnit(gx, gy, gz + 1, salt);
        float d = Deco.hashUnit(gx + 1, gy, gz + 1, salt);
        return (a + (b - a) * fx) * (1 - fz) + (c + (d - c) * fx) * fz;
    }

    /** Stretches noise, which bunches round the middle, out towards both ends. */
    private static float spread(float v) {
        return Math.max(0.0f, Math.min(0.9999f, (v - 0.5f) * 1.75f + 0.5f));
    }

    private static BlockState along(BlockState[] run, float v) {
        return run[(int) (v * run.length)];
    }

    // ------------------------------------------------------------------
    // Where one section becomes the next
    // ------------------------------------------------------------------

    /**
     * The section whose stone this column is cut from.
     *
     * <p>Ragged by a few blocks at the seams, so one section grows into the next
     * instead of changing at a ruled line through the middle of a corridor.
     */
    static int sectionAt(int x, int z) {
        int jx = x + (int) (noise(x, z, 5, 0x51) * 14.0f) - 7;
        int jz = z + (int) (noise(x, z, 5, 0x52) * 14.0f) - 7;
        return MazeBuilder.sectionOf(Math.floorDiv(jx, MazeData.CELL), Math.floorDiv(jz, MazeData.CELL));
    }

    // ------------------------------------------------------------------
    // Standing wall
    // ------------------------------------------------------------------

    /** How many courses this column has lost off the top, 0 to 4. */
    static int brokenTop(int x, int z) {
        int lx = Math.floorMod(x, MazeData.CELL);
        int lz = Math.floorMod(z, MazeData.CELL);
        boolean post = (lx == 0 || lx == MazeData.CELL - 1) && (lz == 0 || lz == MazeData.CELL - 1);
        if (post) {
            return 0;
        }
        float n = noise(x, z, 7, 0x70) * 0.85f + Deco.hashUnit(x, 1, z, 0x71) * 0.15f;
        return n < 0.58f ? 0 : Math.min(4, 1 + (int) ((n - 0.58f) * 16.0f));
    }

    /**
     * Whether the wall between two cells is cut back on the near cell's side.
     *
     * @param cx the cell whose half of the wall is being asked about
     */
    static boolean cutBack(int cx, int cz, Direction side) {
        int nx = cx + side.getStepX();
        int nz = cz + side.getStepZ();
        if (!MazePlan.walkable(cx, cz) || !MazePlan.walkable(nx, nz)
                || MazeData.toggleBetween(cx, cz, nx, nz) != null) {
            return false;
        }
        boolean first = nx > cx || nz > cz;
        int roll = Math.floorMod(Deco.hash(Math.min(cx, nx), side.getAxis() == Direction.Axis.X ? 1 : 2,
                Math.min(cz, nz), 0xC07), 10);
        return first ? roll < 4 : roll >= 4 && roll < 8;
    }

    /** One column of standing wall, all forty courses. */
    static void wallColumn(Bulk.Writer w, int x, int z) {
        int cx = Math.floorDiv(x, MazeData.CELL);
        int cz = Math.floorDiv(z, MazeData.CELL);
        int lx = x - cx * MazeData.CELL;
        int lz = z - cz * MazeData.CELL;
        boolean edgeX = lx == 0 || lx == MazeData.CELL - 1;
        boolean edgeZ = lz == 0 || lz == MazeData.CELL - 1;
        boolean post = edgeX && edgeZ;
        boolean cut = !post && (edgeX
                ? cutBack(cx, cz, lx == 0 ? Direction.WEST : Direction.EAST)
                : cutBack(cx, cz, lz == 0 ? Direction.NORTH : Direction.SOUTH));

        Palette p = PALETTES[sectionAt(x, z)];
        int top = HEIGHT - 1 - brokenTop(x, z);
        float low = level(x, z, 0, 0x33);
        float high = level(x, z, 1, 0x33);
        int at = 0;
        for (int h = 0; h < HEIGHT; h++) {
            int gy = h / 7;
            if (gy != at) {
                at = gy;
                low = high;
                high = level(x, z, gy + 1, 0x33);
            }
            BlockState state;
            if (h > top) {
                // Fallen away, but nobody is climbing over it.
                state = FILLER;
            } else if (cut && h > 0 && h < LINTEL) {
                state = AIR;
            } else if (h == BAND || h == LINTEL) {
                state = post ? p.accent() : p.band();
            } else if (h < 2) {
                state = p.plinth();
            } else if (post) {
                state = p.post();
            } else {
                float t = smooth((h - gy * 7) / 7.0f);
                float v = low + (high - low) * t;
                // Damp gathers at the foot, and the top is rained clean.
                v += h < 9 ? (9 - h) * 0.018f : h > 24 ? (24 - h) * 0.011f : 0.0f;
                v = spread(v * 0.86f + Deco.hashUnit(x, h, z, 0x34) * 0.14f);
                state = along(p.wall(), v);
            }
            w.set(x, MazeData.WALL_BASE_Y + h, z, state);
        }
    }

    // ------------------------------------------------------------------
    // The walls that move
    // ------------------------------------------------------------------

    /**
     * One column of a moving wall, shut.
     *
     * <p>Recognisable on purpose. A runner who learns what these look like can
     * tell at a glance which walls are going to be somewhere else tomorrow.
     *
     * @param across 1 to 4, along the face
     */
    static void movingColumn(Bulk.Writer w, int x, int z, int across) {
        boolean edge = across == MazeData.CORRIDOR_MIN || across == MazeData.CORRIDOR_MAX;
        for (int h = 0; h < HEIGHT; h++) {
            w.set(x, MazeData.WALL_BASE_Y + h, z,
                    h % 8 == 4 ? SLAB_BAND : edge ? SLAB_EDGE : SLAB);
        }
        w.set(x, MazeData.FLOOR_Y, z, TRACK);
    }

    /** The same column with the wall drawn back: air, and the track it runs in. */
    static void movingGap(Bulk.Writer w, int x, int z) {
        for (int h = 0; h < HEIGHT; h++) {
            w.set(x, MazeData.WALL_BASE_Y + h, z, AIR);
        }
        w.set(x, MazeData.FLOOR_Y, z, TRACK);
    }

    // ------------------------------------------------------------------
    // The Glade's own wall, its doors, and the wall round the Dead Glade
    // ------------------------------------------------------------------

    private static final BlockState[] GLADE = run(Blocks.STONE_BRICKS, Blocks.STONE_BRICKS, Blocks.STONE_BRICKS,
            Blocks.CRACKED_STONE_BRICKS, Blocks.STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS,
            Blocks.MOSSY_STONE_BRICKS, Blocks.MOSSY_COBBLESTONE);
    private static final BlockState[] FALLEN = run(Blocks.CRACKED_STONE_BRICKS, Blocks.STONE_BRICKS,
            Blocks.CRACKED_STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS, Blocks.MOSSY_COBBLESTONE,
            Blocks.MOSSY_STONE_BRICKS, Blocks.MOSSY_COBBLESTONE, Blocks.MOSS_BLOCK);
    private static final BlockState DARK = s(Blocks.DEEPSLATE_BRICKS);
    private static final BlockState STUD = s(Blocks.WAXED_WEATHERED_COPPER);

    /** Weathering at one block of a flat face, 0 to 1. */
    private static float weather(int a, int b, int h) {
        int gy = h / 7;
        float low = level(a, b, gy, 0x35);
        float t = smooth((h - gy * 7) / 7.0f);
        float v = low + (level(a, b, gy + 1, 0x35) - low) * t;
        v += h < 9 ? (9 - h) * 0.018f : h > 24 ? (24 - h) * 0.008f : 0.0f;
        return spread(v * 0.86f + Deco.hashUnit(a, h, b, 0x36) * 0.14f);
    }

    /**
     * The wall round the clearing: courses, not rubble. It is the first thing
     * anybody sees and the only wall they will ever stand still and look at, so
     * it is built to look like it was meant to keep something out.
     */
    static BlockState gladeWall(int face, int along, int h) {
        if (h == HEIGHT - 1) {
            return Math.floorMod(along, 4) < 2 ? DARK : FILLER;
        }
        if (h == HEIGHT - 2 || h == 2) {
            return SLAB;
        }
        if (h < 2) {
            return DARK;
        }
        if (h == LINTEL) {
            return s(Blocks.CHISELED_STONE_BRICKS);
        }
        if (h == 13 || h == 24) {
            return s(Blocks.POLISHED_ANDESITE);
        }
        return along(GLADE, weather(along + face * 1000, face * 77, h));
    }

    /** How far the wall stands out into the clearing here: 0 between buttresses. */
    static int buttress(int face, int along, int h) {
        int door = MazeBuilder.doorAlong(face);
        int off = along - door;
        if (off == -1 || off == 0 || off == 5 || off == 6) {
            return h < 28 ? 2 : h < 37 ? 1 : 0;
        }
        if (off > -9 && off < 15 || along < MazeData.gladeMinBlock() + 6 || along > MazeData.gladeMaxBlock() - 6) {
            return 0;
        }
        int at = Math.floorMod(along, 12);
        return at == 0 || at == 11 ? h < 4 ? 2 : h < 31 ? 1 : 0 : 0;
    }

    static BlockState buttressStone(int face, int along, int h) {
        if (h == 3 || h == 27 || h == 30 || h == 36) {
            return SLAB_BAND;
        }
        return h < 2 ? SLAB_EDGE : Deco.hashUnit(along, h, face, 0x37) < 0.12f
                ? s(Blocks.CRACKED_DEEPSLATE_BRICKS) : DARK;
    }

    /**
     * One upright slice of one of the four great doors, all the way through.
     *
     * @param lane 1 to 4, across the doorway
     */
    static void doorColumn(Bulk.Writer w, int door, int lane, boolean shut) {
        int cx = MazeBuilder.DOOR_CELLS[door][0] * MazeData.CELL;
        int cz = MazeBuilder.DOOR_CELLS[door][1] * MazeData.CELL;
        boolean edge = lane == MazeData.CORRIDOR_MIN || lane == MazeData.CORRIDOR_MAX;
        for (int d = 0; d < MazeData.CELL; d++) {
            int x = cx + (door % 2 == 0 ? lane : d);
            int z = cz + (door % 2 == 0 ? d : lane);
            w.set(x, MazeData.FLOOR_Y, z, TRACK);
            for (int h = 0; h < HEIGHT; h++) {
                w.set(x, MazeData.WALL_BASE_Y + h, z, !shut ? AIR
                        : h % 10 == 9 ? SLAB_BAND
                        : edge ? SLAB_EDGE
                        : h % 10 == 4 ? STUD : SLAB);
            }
        }
    }

    /** One column of the wall round the other clearing. Older, and sorrier. */
    static void fallenColumn(Bulk.Writer w, int x, int z) {
        int top = HEIGHT - 1 - Math.min(4, brokenTop(x, z) * 2);
        for (int h = 0; h < HEIGHT; h++) {
            w.set(x, MazeData.WALL_BASE_Y + h, z, h > top ? FILLER : h < 2 ? s(Blocks.COBBLED_DEEPSLATE)
                    : along(FALLEN, weather(x, z, h)));
        }
    }

    // ------------------------------------------------------------------
    // Underfoot
    // ------------------------------------------------------------------

    /** The floor of one corridor column. */
    static BlockState floor(int x, int z) {
        int cx = Math.floorDiv(x, MazeData.CELL);
        int cz = Math.floorDiv(z, MazeData.CELL);
        int road = MazePlan.roadAt(cx, cz);
        if (road > 0) {
            int lx = x - cx * MazeData.CELL;
            int lz = z - cz * MazeData.CELL;
            boolean midX = lx == 2 || lx == 3;
            boolean midZ = lz == 2 || lz == 3;
            boolean paved = midX && midZ
                    || midZ && lx < 2 && MazePlan.roadBetween(cx, cz, cx - 1, cz)
                    || midZ && lx > 3 && MazePlan.roadBetween(cx, cz, cx + 1, cz)
                    || midX && lz < 2 && MazePlan.roadBetween(cx, cz, cx, cz - 1)
                    || midX && lz > 3 && MazePlan.roadBetween(cx, cz, cx, cz + 1);
            float worn = Deco.hashUnit(x, 2, z, 0x61);
            if (paved ? worn < (road == 1 ? 0.92f : 0.55f) : road == 1 && worn < 0.16f) {
                return along(PAVING, Deco.hashUnit(x, 3, z, 0x62));
            }
        }
        float v = spread(noise(x, z, 6, 0x63) * 0.82f + Deco.hashUnit(x, 4, z, 0x64) * 0.18f);
        return along(PALETTES[sectionAt(x, z)].floor(), v);
    }

    /** Whether a plant will live on this. */
    static boolean soil(BlockState floor) {
        return floor.is(Blocks.MOSS_BLOCK) || floor.is(Blocks.GRASS_BLOCK)
                || floor.is(Blocks.COARSE_DIRT) || floor.is(Blocks.DIRT);
    }

    static BlockState upright(Block log) {
        return log.defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.Y);
    }

    static BlockState lying(Block log, Direction.Axis axis) {
        return log.defaultBlockState().setValue(BlockStateProperties.AXIS, axis);
    }
}

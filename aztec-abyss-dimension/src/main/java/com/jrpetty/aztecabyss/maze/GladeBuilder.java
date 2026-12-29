package com.jrpetty.aztecabyss.maze;

import com.jrpetty.aztecabyss.worldgen.Bulk;
import com.jrpetty.aztecabyss.worldgen.Deco;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

import java.util.ArrayList;
import java.util.List;

/**
 * The Glade: the ninety-six-block clearing the maze is wrapped around, and the
 * only ground in this world that is not trying to kill you.
 *
 * <p>It is where every run starts and ends, where you wait out the night, and the
 * one place you ever stand still long enough to look at anything. So it is laid
 * out as a place people have been living in for a while, with a reason for where
 * each thing is:
 *
 * <ul>
 *   <li><b>The middle</b> is worn bare. The Box, and round it everything you need
 *       in the first minute: the trades straight in front of you as you walk out
 *       of the cage, the bell on one side and the fire on the other.</li>
 *   <li><b>A road to each door</b>, and lamps down all four, so whichever way you
 *       come in at dusk there is a line of light to run along.</li>
 *   <li><b>South-west</b> the Longhouse, where every desk is, and past it the
 *       hill where the ones who did not come back are buried.</li>
 *   <li><b>North-west</b> the lake and the wood. Nothing to do there, on
 *       purpose.</li>
 *   <li><b>North-east</b> the houses, the Map Room, and the one very old
 *       tree.</li>
 *   <li><b>South-east</b> the orchard, the store barn and the field.</li>
 * </ul>
 *
 * <p>Built in {@link #STAGES stages}, ground first, and every stage knows where
 * all the others stand from the same few functions: how high the ground is, where
 * the roads run, what is spoken for. Nothing is found out by looking at what an
 * earlier stage happened to leave there, which is how trees used to end up
 * growing through roofs.
 */
public final class GladeBuilder {

    private static final int Y = MazeData.FLOOR_Y;
    private static final int CX = MazeData.SPAWN_X;
    private static final int CZ = MazeData.SPAWN_Z;

    private static final int SLICES = 12;
    private static final int GROWTH = 4;
    private static final int PIECES = 13;
    public static final int STAGES = SLICES + PIECES + GROWTH;

    private static final BlockState AIR = Blocks.AIR.defaultBlockState();

    private GladeBuilder() {
    }

    /** Does one piece of the build. */
    static void stage(ServerLevel level, int stage) {
        Bulk.Writer w = Bulk.writer(level);
        if (stage < SLICES) {
            int wide = (max() - min() + 1) / SLICES;
            ground(w, min() + stage * wide, min() + stage * wide + wide - 1);
            return;
        }
        int piece = stage - SLICES;
        if (piece >= PIECES) {
            int wide = (max() - min() + 1) / GROWTH;
            int from = min() + (piece - PIECES) * wide;
            undergrowth(w, from, from + wide - 1);
            return;
        }
        switch (piece) {
            case 0 -> theBox(level, w);
            case 1 -> board(level, w);
            case 2 -> MazeBell.build(level, w);
            case 3 -> fire(w);
            case 4 -> longhouse(level, w);
            case 5 -> mapRoom(level, w);
            case 6 -> homestead(w);
            case 7 -> field(level, w);
            case 8 -> barn(level, w);
            case 9 -> deadheads(level, w);
            case 10 -> lakeside(w);
            case 11 -> woods(w);
            default -> lamps(w);
        }
    }

    private static int min() {
        return MazeData.gladeMinBlock();
    }

    private static int max() {
        return MazeData.gladeMaxBlock();
    }

    private static BlockState s(Block b) {
        return b.defaultBlockState();
    }

    // ------------------------------------------------------------------
    // The lie of the land
    // ------------------------------------------------------------------

    /** Hills: x, z, radius, height. The graves, the old oak, and the bank above the lake. */
    private static final double[][] HILLS = {{256, 320, 13, 3.6}, {325, 273, 11, 3.8}, {248, 274, 9, 2.6}};
    private static final int OAK_X = 325;
    private static final int OAK_Z = 273;

    /** How many blocks the ground stands above the floor of the maze here. */
    private static int rise(int x, int z) {
        double most = 0.0;
        for (double[] hill : HILLS) {
            double t = 1.0 - Math.hypot(x - hill[0], z - hill[1]) / hill[2];
            if (t > 0.0) {
                most = Math.max(most, hill[3] * t * t * (3.0 - 2.0 * t));
            }
        }
        return (int) Math.floor(most + 0.12);
    }

    /** The top block of the ground. */
    private static int top(int x, int z) {
        return Y + rise(x, z);
    }

    /** Below nought in the lake, and further below the further out. */
    private static double shore(int x, int z) {
        double a = Math.hypot(x - 259, z - 256) - 8.4;
        double b = Math.hypot(x - 267, z - 263) - 7.0;
        return Math.min(a, b) + (MazeStone.noise(x, z, 4, 0x1A) - 0.5) * 2.4;
    }

    private static int depth(int x, int z) {
        double out = -shore(x, z);
        return out <= 0.0 ? 0 : out < 1.6 ? 1 : out < 3.8 ? 2 : 3;
    }

    /** The lesser ways, end to end, in blocks. */
    private static final double[][] WAYS = {
            {287, 290, 287, 297},                                   // out of the cage
            {298, 278, 298, 272},                                   // the Map Room
            {298, 272, 296.5, 263}, {296.5, 263, 296.5, 253.5},     // the houses
            {296.5, 253.5, 321, 253.5},
            {274, 293, 270, 296},                                   // the Longhouse
            {277, 297.5, 266, 307},                                 // the graves
            {297, 297.5, 306, 308}, {306, 308, 318, 309.5},         // the barn and the field
            {281, 274, 280, 266}, {280, 266, 276, 264.5},           // the lookout and the jetty
    };

    /** 0 for grass, 1 for the ragged edge of a road, 2 for the road. */
    private static int way(int x, int z) {
        double d = Math.hypot(x - CX, z - CZ);
        double wobble = (Deco.hashUnit(x, 5, z, 0x1B) - 0.5) * 0.9;
        double off = Math.abs(d - 14.0) - 1.4;
        if (d > 13.0) {
            off = Math.min(off, Math.abs(x - 290.5) - 1.6 + (z < CZ ? 0 : 999));
            off = Math.min(off, Math.abs(x - 284.5) - 1.6 + (z > CZ ? 0 : 999));
            off = Math.min(off, Math.abs(z - 290.5) - 1.6 + (x > CX ? 0 : 999));
            off = Math.min(off, Math.abs(z - 284.5) - 1.6 + (x < CX ? 0 : 999));
        }
        for (double[] a : WAYS) {
            double dx = a[2] - a[0];
            double dz = a[3] - a[1];
            double t = Math.max(0.0, Math.min(1.0,
                    ((x - a[0]) * dx + (z - a[1]) * dz) / (dx * dx + dz * dz)));
            off = Math.min(off, Math.hypot(x - a[0] - dx * t, z - a[1] - dz * t) - 1.1);
        }
        off += wobble;
        return off <= 0.0 ? 2 : off <= 1.0 ? 1 : 0;
    }

    /** What is spoken for, corner to corner, with room to walk round it. Trees keep out of these. */
    private static final int[][] TAKEN = {
            {272, 272, 302, 302},       // the middle
            {256, 288, 272, 304},       // the Longhouse
            {296, 264, 311, 279},       // the Map Room
            {295, 241, 331, 264},       // the houses
            {305, 309, 332, 332},       // the field
            {309, 295, 327, 310},       // the barn
            {244, 308, 269, 331},       // the graves
            {275, 257, 285, 267},       // the lookout
            {266, 261, 278, 268},       // the jetty
            {316, 264, 334, 282},       // the old oak
    };

    private static boolean taken(int x, int z) {
        for (int[] r : TAKEN) {
            if (x >= r[0] && x <= r[2] && z >= r[1] && z <= r[3]) {
                return true;
            }
        }
        return false;
    }

    private static final BlockState[] ROAD = {s(Blocks.COBBLESTONE), s(Blocks.ANDESITE), s(Blocks.GRAVEL),
            s(Blocks.STONE_BRICKS), s(Blocks.MOSSY_COBBLESTONE), s(Blocks.COBBLESTONE), s(Blocks.PACKED_MUD)};

    /** Turf over soil over stone, and the bed of the lake. */
    private static void ground(Bulk.Writer w, int fromX, int toX) {
        for (int x = fromX; x <= toX; x++) {
            for (int z = min(); z <= max(); z++) {
                int up = top(x, z);
                w.column(x, z, Y - 6, Y - 5, s(Blocks.STONE));
                w.column(x, z, Y - 4, up - 1, s(Blocks.DIRT));
                int deep = depth(x, z);
                float roll = Deco.hashUnit(x, 1, z, 0x1C);
                if (deep > 0) {
                    w.set(x, Y - deep, z, s(roll < 0.45f ? Blocks.SAND : roll < 0.75f ? Blocks.GRAVEL : Blocks.CLAY));
                    w.column(x, z, Y - deep + 1, Y, s(Blocks.WATER));
                    continue;
                }
                double bank = shore(x, z);
                int way = way(x, z);
                double d = Math.hypot(x - CX, z - CZ);
                BlockState turf;
                if (bank < 1.3 && roll < 0.55f) {
                    turf = s(roll < 0.35f ? Blocks.SAND : Blocks.MUD);
                } else if (way == 2 && roll < 0.93f) {
                    turf = ROAD[(int) (Deco.hashUnit(x, 2, z, 0x1D) * ROAD.length)];
                } else if (way == 1 && roll < 0.55f || d < 13 && roll < 0.95 - Math.max(0, d - 6) * 0.09) {
                    // Trodden bare, worst round the Box where everybody stands.
                    float pick = Deco.hashUnit(x, 3, z, 0x1E);
                    turf = s(pick < 0.5f ? Blocks.COARSE_DIRT : pick < 0.8f ? Blocks.ROOTED_DIRT : Blocks.GRAVEL);
                } else if (Math.hypot(x - 256, z - 320) < 13 && roll < 0.6f) {
                    turf = s(Blocks.PODZOL);
                } else if (MazeStone.noise(x, z, 9, 0x1F) > 0.74f && roll < 0.7f) {
                    turf = s(roll < 0.4f ? Blocks.MOSS_BLOCK : Blocks.COARSE_DIRT);
                } else {
                    turf = s(Blocks.GRASS_BLOCK);
                }
                w.set(x, up, z, turf);
            }
        }
    }

    // ------------------------------------------------------------------
    // Carpentry
    // ------------------------------------------------------------------

    private static BlockState stair(Block block, Direction up) {
        return Deco.stairs(block, up);
    }

    private static void box(Bulk.Writer w, int x0, int x1, int y0, int y1, int z0, int z1, BlockState state) {
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                w.column(x, z, y0, y1, state);
            }
        }
    }

    /** A stone foundation set into the ground, and a floor on it. */
    private static void footing(Bulk.Writer w, int x0, int x1, int z0, int z1, BlockState rim, BlockState floor) {
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                w.set(x, Y, z, x == x0 || x == x1 || z == z0 || z == z1 ? rim : floor);
            }
        }
    }

    /**
     * A shallow roof of slabs, half a block up for each block in.
     *
     * @param y      the course the eaves sit in
     * @param alongX which way the ridge runs
     * @param beam   what the wall line is roofed with, so the posts carry something
     */
    private static void lowRoof(Bulk.Writer w, int x0, int x1, int z0, int z1, int y, boolean alongX,
                                Block slab, BlockState beam, BlockState gable) {
        int span = alongX ? z1 - z0 : x1 - x0;
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                int a = alongX ? z - z0 : x - x0;
                int in = Math.min(a, span - a);
                boolean ridge = a * 2 == span;
                w.set(x, y + in / 2, z, in == 1 || ridge && in % 2 == 1 ? beam : Deco.slab(slab, in % 2 == 1));
                boolean end = alongX ? x == x0 + 1 || x == x1 - 1 : z == z0 + 1 || z == z1 - 1;
                if (end && in > 1) {
                    w.column(x, z, y, y + in / 2 - 1, gable);
                }
            }
        }
    }

    /** A pitched roof of stairs, ridge along x, with the eaves a block proud all round. */
    private static void highRoof(Bulk.Writer w, int x0, int x1, int z0, int z1, int y, Block stairs, Block ridge,
                                 BlockState gable) {
        for (int i = 0; z0 - 1 + i <= z1 + 1 - i; i++) {
            int north = z0 - 1 + i;
            int south = z1 + 1 - i;
            for (int x = x0 - 1; x <= x1 + 1; x++) {
                if (north == south) {
                    w.set(x, y + i, north, s(ridge));
                    continue;
                }
                w.set(x, y + i, north, stair(stairs, Direction.SOUTH));
                w.set(x, y + i, south, stair(stairs, Direction.NORTH));
                if ((x == x0 || x == x1) && i > 0) {
                    for (int z = north + 1; z < south; z++) {
                        w.set(x, y + i, z, gable);
                    }
                }
            }
        }
    }

    private static void bed(Bulk.Writer w, int x, int y, int z, Direction head, Block kind) {
        BlockState bed = s(kind).setValue(BedBlock.FACING, head);
        w.set(x, y, z, bed.setValue(BedBlock.PART, BedPart.FOOT));
        w.set(x + head.getStepX(), y, z + head.getStepZ(), bed.setValue(BedBlock.PART, BedPart.HEAD));
    }

    private static void lantern(Bulk.Writer w, int x, int y, int z, boolean hanging) {
        w.set(x, y, z, hanging ? Deco.hangingLantern(false) : s(Blocks.LANTERN));
    }

    // ------------------------------------------------------------------
    // The middle
    // ------------------------------------------------------------------

    /**
     * The Box: the lift they all arrived in, with its cage still standing open.
     *
     * <p>Lit from underneath, through the grating, because that is the direction
     * everything in here came from.
     */
    private static void theBox(ServerLevel level, Bulk.Writer w) {
        BlockState post = s(Blocks.POLISHED_DEEPSLATE);
        BlockState beam = MazeStone.lying(Blocks.POLISHED_BASALT, Direction.Axis.X);
        BlockState beamZ = MazeStone.lying(Blocks.POLISHED_BASALT, Direction.Axis.Z);
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                int far = Math.max(Math.abs(dx), Math.abs(dz));
                int x = CX + dx;
                int z = CZ + dz;
                if (far == 4) {
                    w.set(x, Y, z, s((dx + dz) % 2 == 0 ? Blocks.CRACKED_DEEPSLATE_BRICKS : Blocks.DEEPSLATE_BRICKS));
                    continue;
                }
                boolean corner = Math.abs(dx) == 3 && Math.abs(dz) == 3;
                if (far < 3) {
                    boolean solid = dx == 0 || dz == 0;
                    w.set(x, Y - 1, z, s(Blocks.OCHRE_FROGLIGHT));
                    w.set(x, Y, z, s(solid && far > 0 ? Blocks.POLISHED_DEEPSLATE
                            : Blocks.WAXED_WEATHERED_COPPER_GRATE));
                } else {
                    w.set(x, Y, z, s(Blocks.DEEPSLATE_TILES));
                    if (corner) {
                        w.column(x, z, Y + 1, Y + 6, post);
                        lantern(w, x, Y + 7, z, false);
                    } else if (!(dz == 3 && Math.abs(dx) <= 1)) {
                        w.column(x, z, Y + 1, Y + 4, s(Blocks.IRON_BARS));
                    }
                    if (!corner) {
                        w.set(x, Y + 5, z, s(Blocks.DEEPSLATE_TILES));
                        w.set(x, Y + 6, z, Math.abs(dz) == 3 ? beam : beamZ);
                    }
                }
                if (far < 3 && (dx == 0 || dz == 0)) {
                    w.set(x, Y + 6, z, far == 0 ? s(Blocks.CHISELED_DEEPSLATE) : dz == 0 ? beam : beamZ);
                }
            }
        }
        w.set(CX, Y + 5, CZ, Deco.chain(Direction.Axis.Y));
        lantern(w, CX, Y + 4, CZ, true);
        w.column(CX, CZ - 3, Y + 1, Y + 4, post);
        // Over the staples, not in among them.
        MazeSigns.wall(level, new BlockPos(CX, Y + 4, CZ - 2), Direction.SOUTH,
                "§8— THE BOX —", "§0You came up", "§0in this.");
    }

    private static final int BOARD_X = CX - 5;
    private static final int BOARD_Z = CZ + 12;
    private static final Block[] TRADE_COLOUR = {Blocks.LIGHT_BLUE_WOOL, Blocks.ORANGE_WOOL,
            Blocks.WHITE_WOOL, Blocks.GREEN_WOOL};

    /**
     * The trades, straight ahead of the cage door.
     *
     * <p>It used to stand with its back to the Box, so the first thing anybody
     * saw in this place was the wrong side of four posts.
     */
    private static void board(ServerLevel level, Bulk.Writer w) {
        String[][] posts = {
                {"§1§lRUNNER", "§0the corridors", "", "§8right-click"},
                {"§6§lBUILDER", "§0the forge", "", "§8right-click"},
                {"§4§lMED-JACK", "§0the stung", "", "§8right-click"},
                {"§2§lTRACK-HOE", "§0the field", "", "§8right-click"},
        };
        int last = BOARD_X + (posts.length - 1) * 3;
        for (int x = BOARD_X - 1; x <= last + 1; x++) {
            int i = Math.floorMod(x - BOARD_X, 3);
            w.set(x, Y, BOARD_Z, s(Blocks.COBBLESTONE));
            w.set(x, Y + 5, BOARD_Z, MazeStone.lying(Blocks.STRIPPED_DARK_OAK_LOG, Direction.Axis.X));
            if (i == 0) {
                w.column(x, BOARD_Z, Y + 1, Y + 3, MazeStone.upright(Blocks.STRIPPED_DARK_OAK_LOG));
                w.set(x, Y + 4, BOARD_Z, s(TRADE_COLOUR[(x - BOARD_X) / 3]));
            } else if (x > BOARD_X && x < last) {
                w.column(x, BOARD_Z, Y + 1, Y + 3, s(Blocks.SPRUCE_PLANKS));
                w.set(x, Y + 4, BOARD_Z, s(Blocks.SPRUCE_FENCE));
            }
        }
        for (int x = BOARD_X - 2; x <= last + 2; x++) {
            for (int dz = -1; dz <= 1; dz++) {
                w.set(x, Y + 6, BOARD_Z + dz, Deco.slab(Blocks.SPRUCE_SLAB, false));
            }
        }
        for (int i = 0; i < posts.length; i++) {
            int x = BOARD_X + i * 3;
            MazeSigns.wall(level, new BlockPos(x, Y + 3, BOARD_Z - 1), Direction.NORTH, posts[i]);
            MazeSigns.wall(level, rosterSign(i), Direction.NORTH, "§8nobody");
        }
        for (int x : new int[]{BOARD_X - 1, BOARD_X + 4, BOARD_X + 5, last + 1}) {
            lantern(w, x, Y + 5, BOARD_Z - 1, true);
        }
    }

    /** Which trade's part of the board this is, or null. All of it answers, not just the sign. */
    static String tradeAt(BlockPos at) {
        int i = Math.floorDiv(at.getX() - BOARD_X + 1, 3);
        int h = at.getY() - Y;
        return (at.getZ() == BOARD_Z || at.getZ() == BOARD_Z - 1) && h >= 0 && h <= 6
                && i >= 0 && i < MazeJobs.ALL.size() ? MazeJobs.ALL.get(i) : null;
    }

    /** Where a trade's roster sign hangs, in job-board order. */
    private static BlockPos rosterSign(int i) {
        return new BlockPos(BOARD_X + i * 3, Y + 2, BOARD_Z - 1);
    }

    /** What each roster sign currently says, so unchanged boards are left alone. */
    private static final String[] ROSTER_DRAWN = new String[MazeJobs.ALL.size()];

    /**
     * Who has taken what, written on the board rather than kept in a command.
     *
     * <p>The trade board told you the four jobs existed and nothing whatsoever
     * about which of them anybody was doing. Working out whether the Glade
     * already had a Med-jack meant asking out loud and hoping somebody was
     * listening - for a decision the whole supply system now hangs on, since a
     * trade with nobody in it is a quota nobody fills and a crate that does not
     * come up.
     *
     * <p>Redrawn only when it changes. A sign block entity rewritten every second
     * is a packet to every client every second, for a board that changes about
     * four times a game.
     */
    public static void refreshRoster(ServerLevel level) {
        if (level.getServer() == null) {
            return;
        }
        MazeJobs jobs = MazeJobs.get(level.getServer());
        for (int i = 0; i < MazeJobs.ALL.size(); i++) {
            String job = MazeJobs.ALL.get(i);
            java.util.List<String> names = new java.util.ArrayList<>();
            for (ServerPlayer p : level.players()) {
                if (jobs.is(p.getUUID(), job)) {
                    String line = p.getGameProfile().getName()
                            + " §8" + jobs.levelOf(p.getUUID(), job);
                    // A Runner's number is their chart: how much of the maze
                    // they personally hold. The board is where you look to see
                    // who to ask about the north-east.
                    if (MazeJobs.RUNNER.equals(job)) {
                        line += " §b" + MazeCharts.get(level.getServer())
                                .myPercent(p.getUUID()) + "%";
                    }
                    names.add(line);
                }
            }
            String[] lines = new String[]{"§8nobody", "", "", ""};
            if (!names.isEmpty()) {
                for (int n = 0; n < 4; n++) {
                    // Four names fit. A fifth becomes "+N more" on the last line,
                    // because a truncated list that does not say it is truncated
                    // is worse than no list.
                    if (n == 3 && names.size() > 4) {
                        lines[n] = "§8+" + (names.size() - 3) + " more";
                    } else if (n < names.size()) {
                        lines[n] = "§f" + names.get(n);
                    } else {
                        lines[n] = "";
                    }
                }
            }
            // A separator no player name or level can contain.
            String joined = String.join("\n", lines);
            if (joined.equals(ROSTER_DRAWN[i])) {
                continue;
            }
            ROSTER_DRAWN[i] = joined;
            MazeSigns.write(level, rosterSign(i), false, lines);
        }
    }

    /** Forces the board to be rewritten, whatever it currently says. */
    public static void forgetRoster() {
        java.util.Arrays.fill(ROSTER_DRAWN, null);
    }

    /** The fire everybody ends up round, on a bale so the smoke goes up over the wall. */
    private static void fire(Bulk.Writer w) {
        int x = CX + 10;
        int z = CZ;
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                double d = Math.hypot(dx, dz);
                if (d < 1.6) {
                    w.set(x + dx, Y, z + dz, s(dx == 0 && dz == 0 ? Blocks.HAY_BLOCK : Blocks.COBBLESTONE));
                } else if (d < 4.3 && Deco.hashUnit(x + dx, 6, z + dz, 0x20) < 0.8f) {
                    w.set(x + dx, Y, z + dz, s(Deco.hashUnit(x + dx, 7, z + dz, 0x20) < 0.5f
                            ? Blocks.COARSE_DIRT : Blocks.GRAVEL));
                }
            }
        }
        w.set(x, Y + 1, z, s(Blocks.CAMPFIRE).setValue(BlockStateProperties.SIGNAL_FIRE, true));
        for (int[] c : new int[][]{{-1, -1}, {1, -1}, {-1, 1}, {1, 1}}) {
            w.set(x + c[0], Y + 1, z + c[1], Deco.slab(Blocks.COBBLESTONE_SLAB, false));
        }
        for (int i = -1; i <= 1; i++) {
            w.set(x + i, Y + 1, z - 3, stair(Blocks.SPRUCE_STAIRS, Direction.NORTH));
            w.set(x + i, Y + 1, z + 3, stair(Blocks.SPRUCE_STAIRS, Direction.SOUTH));
            w.set(x + 3, Y + 1, z + i, MazeStone.lying(Blocks.STRIPPED_OAK_LOG, Direction.Axis.Z));
        }
    }

    // ------------------------------------------------------------------
    // The Longhouse
    // ------------------------------------------------------------------

    static final int HALL_X = CX - 28;
    static final int HALL_Z = CZ + 3;

    /**
     * One roof over every desk in the Glade, open on the side that faces the Box.
     *
     * <p>They used to stand about in the grass, each on a slab of its own. Here
     * they are in a row along the back wall, and if you know where one of them is
     * you know where they all are.
     */
    private static void longhouse(ServerLevel level, Bulk.Writer w) {
        int x0 = HALL_X;
        int x1 = HALL_X + 10;
        int z0 = HALL_Z;
        int z1 = HALL_Z + 12;
        footing(w, x0, x1, z0, z1, s(Blocks.COBBLESTONE), s(Blocks.SPRUCE_PLANKS));
        BlockState post = MazeStone.upright(Blocks.STRIPPED_DARK_OAK_LOG);
        for (int z = z0; z <= z1; z++) {
            w.column(x0, z, Y + 1, Y + 4, (z - z0) % 4 == 0 ? post : s(Blocks.SPRUCE_PLANKS));
            if ((z - z0) % 4 == 0) {
                w.column(x1, z, Y + 1, Y + 4, post);
            }
        }
        for (int z : new int[]{z0, z1}) {
            for (int x = x0 + 1; x < x1; x++) {
                if (x == x0 + 5) {
                    w.column(x, z, Y + 1, Y + 4, post);
                } else {
                    w.column(x, z, Y + 1, Y + 1, s(Blocks.SPRUCE_PLANKS));
                    w.column(x, z, Y + 2, Y + 3, s(Blocks.SPRUCE_FENCE));
                    w.set(x, Y + 4, z, s(Blocks.SPRUCE_PLANKS));
                }
            }
        }
        lowRoof(w, x0 - 1, x1 + 1, z0 - 1, z1 + 1, Y + 5, false, Blocks.DARK_OAK_SLAB,
                MazeStone.lying(Blocks.STRIPPED_DARK_OAK_LOG, Direction.Axis.Z), s(Blocks.SPRUCE_PLANKS));
        // Tie beams, and something to see by under each.
        for (int z = z0 + 4; z < z1; z += 4) {
            for (int x = x0 + 1; x < x1; x++) {
                w.set(x, Y + 5, z, MazeStone.lying(Blocks.STRIPPED_DARK_OAK_LOG, Direction.Axis.X));
            }
            lantern(w, x0 + 3, Y + 4, z, true);
            lantern(w, x0 + 8, Y + 4, z, true);
        }
        // A table down the middle, with what people left on it.
        for (int z = z0 + 4; z <= z0 + 8; z++) {
            w.set(x0 + 6, Y + 1, z, Deco.slab(Blocks.SPRUCE_SLAB, true));
            w.set(x0 + 5, Y + 1, z, stair(Blocks.SPRUCE_STAIRS, Direction.WEST));
            w.set(x0 + 7, Y + 1, z, stair(Blocks.SPRUCE_STAIRS, Direction.EAST));
        }
        w.set(x0 + 6, Y + 2, z0 + 5, s(Blocks.CANDLE).setValue(BlockStateProperties.CANDLES, 3)
                .setValue(BlockStateProperties.LIT, true));
        w.set(x0 + 6, Y + 2, z0 + 7, s(Blocks.FLOWER_POT));
        MazeStations.build(level, w);
    }

    // ------------------------------------------------------------------
    // The Map Room
    // ------------------------------------------------------------------

    private static final int MAP_X = CX + 16;
    private static final int MAP_Z = CZ - 15;

    /** The chart table in the middle of the Map Room. */
    public static BlockPos mapTable() {
        return new BlockPos(MAP_X, Y + 1, MAP_Z);
    }

    private static final Block[] MAP_TILES = {Blocks.RED_CONCRETE, Blocks.ORANGE_CONCRETE,
            Blocks.LIME_CONCRETE, Blocks.YELLOW_CONCRETE, Blocks.CYAN_CONCRETE, Blocks.LIGHT_BLUE_CONCRETE,
            Blocks.PURPLE_CONCRETE, Blocks.PINK_CONCRETE};

    /**
     * The one building in here meant to outlast the people using it.
     *
     * <p>The floor is the maze: eight wedges in the colours the chart uses, with
     * the table standing on the Glade. Each wall has the two sections that lie
     * beyond it, by name, so standing at the table and turning round is the
     * quickest way there is to learn the whole map.
     */
    private static void mapRoom(ServerLevel level, Bulk.Writer w) {
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                int far = Math.max(Math.abs(dx), Math.abs(dz));
                int x = MAP_X + dx;
                int z = MAP_Z + dz;
                w.set(x, Y, z, far == 4 ? s(Blocks.POLISHED_DEEPSLATE) : far == 0 ? s(Blocks.MOSS_BLOCK)
                        : s(MAP_TILES[MazeBuilder.sectionOf(MazeData.GRID / 2 + dx, MazeData.GRID / 2 + dz)]));
                if (far < 4) {
                    continue;
                }
                boolean corner = Math.abs(dx) == 4 && Math.abs(dz) == 4;
                boolean window = dx == 0 || dz == 0;
                w.column(x, z, Y + 1, Y + 4, s(corner ? Blocks.POLISHED_DEEPSLATE : Blocks.DEEPSLATE_BRICKS));
                if (window) {
                    w.column(x, z, Y + 2, Y + 3, s(Blocks.IRON_BARS));
                }
            }
        }
        for (int dz = -1; dz <= 1; dz++) {
            w.column(MAP_X - 4, MAP_Z + dz, Y + 1, Y + 3, AIR);
        }
        for (int dx = -5; dx <= 5; dx++) {
            for (int dz = -5; dz <= 5; dz++) {
                int in = 5 - Math.max(Math.abs(dx), Math.abs(dz));
                w.set(MAP_X + dx, Y + 5 + in / 2, MAP_Z + dz, in == 5 || in == 1
                        ? s(Blocks.DEEPSLATE_TILES) : Deco.slab(Blocks.DEEPSLATE_TILE_SLAB, in % 2 == 1));
                if (in == 2 || in == 4) {
                    // Each step of the roof has something under it, or it meets the last one at an edge only.
                    w.set(MAP_X + dx, Y + 4 + in / 2, MAP_Z + dz, Deco.slab(Blocks.DEEPSLATE_TILE_SLAB, true));
                }
            }
        }
        w.set(MAP_X, Y + 6, MAP_Z, Deco.chain(Direction.Axis.Y));
        w.set(MAP_X, Y + 5, MAP_Z, Deco.chain(Direction.Axis.Y));
        lantern(w, MAP_X, Y + 4, MAP_Z, true);
        for (int[] c : new int[][]{{-3, -3}, {3, -3}, {-3, 3}, {3, 3}}) {
            w.set(MAP_X + c[0], Y + 1, MAP_Z + c[1], s(Blocks.BOOKSHELF));
            lantern(w, MAP_X + c[0], Y + 2, MAP_Z + c[1], false);
        }
        w.set(MAP_X, Y + 1, MAP_Z, s(Blocks.LECTERN)
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.WEST));
        // Two to a wall, each on the side of the table it lies on.
        int[][] walls = {{-3, -2, 0}, {-2, -3, 1}, {2, -3, 2}, {3, -2, 3}, {3, 2, 4}, {2, 3, 5}, {-2, 3, 6}, {-3, 2, 7}};
        for (int[] at : walls) {
            Direction in = at[0] == -3 ? Direction.EAST : at[0] == 3 ? Direction.WEST
                    : at[1] == -3 ? Direction.SOUTH : Direction.NORTH;
            int section = at[2];
            MazeSigns.wall(level, new BlockPos(MAP_X + at[0], Y + 3, MAP_Z + at[1]), in, Blocks.DARK_OAK_WALL_SIGN,
                    true, MazePlan.coloured(section), "§7" + MazePlan.where(section),
                    "§7by the " + doorName(MazePlan.doorFor(section)) + " door",
                    section == MazePlan.HIVE ? "§cno way out" : "");
        }
        MazeSigns.wall(level, new BlockPos(MAP_X - 5, Y + 2, MAP_Z - 2), Direction.WEST,
                "§0§lTHE MAP ROOM", "§0Read the chart", "§0on the table.");
    }

    static String doorName(int door) {
        return switch (door) {
            case 0 -> "north";
            case 1 -> "east";
            case 2 -> "south";
            default -> "west";
        };
    }

    // ------------------------------------------------------------------
    // The houses
    // ------------------------------------------------------------------

    private static void homestead(Bulk.Writer w) {
        house(w, CX + 13, CZ - 42, 9, 7, Direction.SOUTH, Blocks.SPRUCE_PLANKS, Blocks.DARK_OAK_STAIRS,
                Blocks.DARK_OAK_SLAB, Blocks.RED_BED);
        house(w, CX + 25, CZ - 42, 8, 7, Direction.SOUTH, Blocks.OAK_PLANKS, Blocks.SPRUCE_STAIRS,
                Blocks.SPRUCE_SLAB, Blocks.BLUE_BED);
        house(w, CX + 12, CZ - 31, 8, 6, Direction.NORTH, Blocks.OAK_PLANKS, Blocks.DARK_OAK_STAIRS,
                Blocks.DARK_OAK_SLAB, Blocks.GREEN_BED);
        house(w, CX + 34, CZ - 31, 7, 6, Direction.NORTH, Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_STAIRS,
                Blocks.SPRUCE_SLAB, Blocks.YELLOW_BED);
        well(w, CX + 26, CZ - 28);
    }

    /**
     * A house: stone footing, a timber frame, a pitched roof, and somebody's
     * things in it.
     *
     * @param door the long side the door is on, north or south
     */
    private static void house(Bulk.Writer w, int x0, int z0, int wide, int deep, Direction door,
                              Block plank, Block roof, Block ridge, Block bed) {
        int x1 = x0 + wide - 1;
        int z1 = z0 + deep - 1;
        int mid = x0 + wide / 2;
        int front = door == Direction.SOUTH ? z1 : z0;
        int back = door == Direction.SOUTH ? z0 : z1;
        int in = door == Direction.SOUTH ? 1 : -1;
        footing(w, x0, x1, z0, z1, s(Blocks.COBBLESTONE), s(Blocks.SPRUCE_PLANKS));
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                boolean sideX = x == x0 || x == x1;
                boolean sideZ = z == z0 || z == z1;
                if (sideX && sideZ) {
                    w.column(x, z, Y + 1, Y + 3, MazeStone.upright(Blocks.STRIPPED_SPRUCE_LOG));
                } else if (sideX || sideZ) {
                    w.column(x, z, Y + 1, Y + 3, s(plank));
                    w.set(x, Y + 1, z, s(Blocks.COBBLESTONE));
                    boolean window = sideX ? z == (z0 + z1) / 2 : x == x0 + 2 || x == x1 - 2;
                    if (window) {
                        w.set(x, Y + 2, z, s(Blocks.GLASS_PANE));
                    }
                }
            }
        }
        highRoof(w, x0, x1, z0, z1, Y + 3, roof, ridge, s(plank));
        w.column(mid, front, Y + 1, Y + 2, AIR);
        // A beam across for the lamp, which also stops the gables being all sky inside.
        for (int z = z0 + 1; z < z1; z++) {
            w.set(mid, Y + 4, z, MazeStone.lying(Blocks.STRIPPED_SPRUCE_LOG, Direction.Axis.Z));
        }
        lantern(w, mid, Y + 3, (z0 + z1) / 2, true);

        Direction headTo = door.getOpposite();
        bed(w, x0 + 1, Y + 1, back + 2 * in, headTo, bed);
        bed(w, x1 - 1, Y + 1, back + 2 * in, headTo, bed);
        w.set(mid, Y + 1, back + in, s(Blocks.CRAFTING_TABLE));
        w.set(mid - 1, Y + 1, back + in, s(Blocks.BARREL).setValue(BlockStateProperties.FACING, Direction.UP));
        w.set(mid + 1, Y + 1, back + in, s(Blocks.FURNACE)
                .setValue(BlockStateProperties.HORIZONTAL_FACING, door));
        w.set(mid - 1, Y + 2, back + in, s(Blocks.POTTED_POPPY));
        w.set(mid, Y + 1, (z0 + z1) / 2, s(Blocks.BROWN_CARPET));
        // The chimney, up the end wall and clear of the ridge.
        int cz = (z0 + z1) / 2 + 1;
        int ridgeY = Y + 3 + (deep + 1) / 2;
        w.column(x1 + 1, cz, Y, ridgeY + 1, s(Blocks.COBBLESTONE));
        w.set(x1 + 1, ridgeY + 2, cz, s(Blocks.CAMPFIRE));
        w.set(x1 + 1, Y + 1, cz + 1, s(Blocks.BARREL).setValue(BlockStateProperties.FACING, Direction.UP));
        w.set(x0 - 1, Y + 1, front - in, s(Blocks.COMPOSTER));
    }

    private static void well(Bulk.Writer w, int x, int z) {
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                int far = Math.max(Math.abs(dx), Math.abs(dz));
                if (far == 2) {
                    if (Math.abs(dx) + Math.abs(dz) < 4) {
                        w.set(x + dx, Y, z + dz, s(Blocks.COBBLESTONE));
                    }
                } else if (far == 1) {
                    w.column(x + dx, z + dz, Y - 3, Y, s(Blocks.COBBLESTONE));
                    boolean corner = Math.abs(dx) + Math.abs(dz) == 2;
                    w.set(x + dx, Y + 1, z + dz, s(corner ? Blocks.STRIPPED_SPRUCE_LOG : Blocks.MOSSY_COBBLESTONE));
                    if (corner) {
                        w.column(x + dx, z + dz, Y + 2, Y + 3, s(Blocks.SPRUCE_FENCE));
                    }
                    w.set(x + dx, Y + 4, z + dz, Deco.slab(Blocks.SPRUCE_SLAB, false));
                } else {
                    w.set(x, Y - 3, z, s(Blocks.STONE));
                    w.column(x, z, Y - 2, Y, s(Blocks.WATER));
                    w.set(x, Y + 4, z, s(Blocks.SPRUCE_PLANKS));
                    lantern(w, x, Y + 3, z, true);
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // The field and the barn
    // ------------------------------------------------------------------

    public static final int FIELD_W = 20;
    public static final int FIELD_D = 16;

    public static int fieldX() {
        return MazeData.gladeMaxBlock() - 26;
    }

    public static int fieldZ() {
        return MazeData.gladeMaxBlock() - 22;
    }

    /** The field they feed themselves from, with a water channel down the middle. */
    private static void field(ServerLevel level, Bulk.Writer w) {
        int ox = fieldX();
        int oz = fieldZ();
        int gate = ox + FIELD_W / 2;
        RandomSource rng = RandomSource.create(0xF1E1D);
        for (int x = ox - 1; x <= ox + FIELD_W; x++) {
            for (int z = oz - 1; z <= oz + FIELD_D; z++) {
                if (x < ox || x == ox + FIELD_W || z < oz || z == oz + FIELD_D) {
                    boolean post = (x < ox || x == ox + FIELD_W) && (z < oz || z == oz + FIELD_D);
                    w.set(x, Y, z, s(Blocks.COARSE_DIRT));
                    w.set(x, Y + 1, z, post ? MazeStone.upright(Blocks.STRIPPED_SPRUCE_LOG) : s(Blocks.SPRUCE_FENCE));
                    continue;
                }
                if (z == oz + 8) {
                    w.set(x, Y, z, s(Blocks.WATER));
                    continue;
                }
                w.set(x, Y, z, s(Blocks.FARMLAND).setValue(BlockStateProperties.MOISTURE, 7));
                // In strips, the way a field is planted, and at all ages: a field
                // that starts at nothing is one nobody can work on day one.
                Block crop = switch ((x - ox) / 5) {
                    case 0 -> Blocks.WHEAT;
                    case 1 -> Blocks.CARROTS;
                    case 2 -> Blocks.POTATOES;
                    default -> z < oz + 8 ? Blocks.WHEAT : Blocks.BEETROOTS;
                };
                if (rng.nextInt(9) > 0) {
                    CropBlock kind = (CropBlock) crop;
                    w.set(x, Y + 1, z, kind.getStateForAge(rng.nextInt(kind.getMaxAge() + 1)));
                }
            }
        }
        for (int x = gate - 1; x <= gate + 1; x += 2) {
            w.set(x, Y + 1, oz - 1, MazeStone.upright(Blocks.STRIPPED_SPRUCE_LOG));
            lantern(w, x, Y + 2, oz - 1, false);
        }
        w.set(gate, Y + 1, oz - 1, s(Blocks.SPRUCE_FENCE_GATE)
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
        MazeSigns.wall(level, new BlockPos(gate + 1, Y + 1, oz - 2), Direction.NORTH,
                "§2THE FIELD", "§0Everything", "§0we eat.");
        // Somebody to keep the birds off. There are no birds.
        int sx = ox + 13;
        int sz = oz + 4;
        w.set(sx, Y, sz, s(Blocks.COARSE_DIRT));
        w.set(sx, Y + 1, sz, s(Blocks.SPRUCE_FENCE));
        w.set(sx, Y + 2, sz, s(Blocks.HAY_BLOCK));
        w.set(sx - 1, Y + 2, sz, s(Blocks.SPRUCE_FENCE));
        w.set(sx + 1, Y + 2, sz, s(Blocks.SPRUCE_FENCE));
        w.set(sx, Y + 3, sz, s(Blocks.CARVED_PUMPKIN)
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
    }

    /**
     * The field comes on overnight.
     *
     * <p>Not decoration and not a convenience. Vanilla crop growth needs light
     * and a random tick, and this is a bespoke dimension with a barrier lid over
     * most of it - relying on the vanilla rules here would mean the Track-hoe's
     * job quietly did not exist on some worlds and did on others, which is the
     * worst kind of bug because it looks like bad luck. Growing the field
     * explicitly at dawn makes the job work the same way everywhere.
     *
     * <p>It also gives the day counter something to be. A day in the Glade is
     * now a day the field moved, whether or not anybody ran the maze.
     */
    public static void growField(ServerLevel level, RandomSource rng, int greenThumb) {
        int ox = fieldX();
        int oz = fieldZ();
        for (int x = ox; x < ox + FIELD_W; x++) {
            for (int z = oz; z < oz + FIELD_D; z++) {
                BlockPos at = new BlockPos(x, Y + 1, z);
                BlockState state = level.getBlockState(at);
                if (!(state.getBlock() instanceof net.minecraft.world.level.block.CropBlock crop)) {
                    // Harvested ground reseeds itself. Somebody planted this field
                    // long before you arrived and it is not going to stop because
                    // the last Glader forgot to put a seed back.
                    if (state.isAir() && rng.nextInt(Math.max(1, 4 - greenThumb)) == 0
                            && level.getBlockState(at.below()).is(Blocks.FARMLAND)) {
                        int roll = rng.nextInt(3);
                        level.setBlock(at, roll == 0 ? Blocks.WHEAT.defaultBlockState()
                                : roll == 1 ? Blocks.CARROTS.defaultBlockState()
                                : Blocks.POTATOES.defaultBlockState(), 2);
                    }
                    continue;
                }
                if (crop.isMaxAge(state)) {
                    continue;
                }
                // growCrops rather than setting the age property directly: beetroot
                // and wheat do not share an age range, and the block already knows
                // its own. Twice, so a day is a visible step rather than a nudge.
                crop.growCrops(level, at, state);
                crop.growCrops(level, at, level.getBlockState(at));
                // Green Thumb: the field comes on further under a good farmer.
                for (int extra = 0; extra < greenThumb; extra++) {
                    BlockState now = level.getBlockState(at);
                    if (!(now.getBlock() instanceof net.minecraft.world.level.block.CropBlock c2)
                            || c2.isMaxAge(now)) {
                        break;
                    }
                    c2.growCrops(level, at, now);
                }
            }
        }
    }

    private static final int BARN_X = CX + 25;
    private static final int BARN_Z = CZ + 10;

    /** Where things are stored, in the order they are filled. Barrels, along the back of the barn. */
    static List<BlockPos> stores() {
        List<BlockPos> out = new ArrayList<>();
        for (int h = 1; h <= 3; h++) {
            for (int x = BARN_X + 1; x <= BARN_X + 10; x++) {
                out.add(new BlockPos(x, Y + h, BARN_Z + 1));
            }
        }
        return out;
    }

    /** The barn: hay, tools, and somewhere to put things. Open to the field. */
    private static void barn(ServerLevel level, Bulk.Writer w) {
        int x0 = BARN_X;
        int x1 = BARN_X + 11;
        int z0 = BARN_Z;
        int z1 = BARN_Z + 8;
        footing(w, x0, x1, z0, z1, s(Blocks.COBBLESTONE), s(Blocks.PACKED_MUD));
        BlockState post = MazeStone.upright(Blocks.STRIPPED_SPRUCE_LOG);
        for (int z = z0; z <= z1; z++) {
            boolean frame = (z - z0) % 4 == 0;
            w.column(x0, z, Y + 1, Y + 4, frame ? post : s(Blocks.SPRUCE_PLANKS));
            w.column(x1, z, Y + 1, Y + 4, frame ? post : s(Blocks.SPRUCE_PLANKS));
        }
        for (int x = x0 + 1; x < x1; x++) {
            w.column(x, z0, Y + 1, Y + 4, s(Blocks.SPRUCE_PLANKS));
            if (x == x0 + 4 || x == x1 - 4) {
                w.column(x, z1, Y + 1, Y + 4, post);
            }
        }
        lowRoof(w, x0 - 1, x1 + 1, z0 - 1, z1 + 1, Y + 5, true, Blocks.DARK_OAK_SLAB,
                MazeStone.lying(Blocks.STRIPPED_SPRUCE_LOG, Direction.Axis.X), s(Blocks.SPRUCE_PLANKS));
        for (int x : new int[]{x0 + 4, x1 - 4}) {
            for (int z = z0 + 1; z < z1; z++) {
                w.set(x, Y + 5, z, MazeStone.lying(Blocks.STRIPPED_SPRUCE_LOG, Direction.Axis.Z));
            }
            lantern(w, x, Y + 4, z0 + 4, true);
        }
        List<BlockPos> stores = stores();
        for (int i = 0; i < 10; i++) {
            w.set(stores.get(i), s(Blocks.BARREL).setValue(BlockStateProperties.FACING, Direction.SOUTH));
        }
        // Hay, up both ends, more at the bottom than the top.
        for (int z = z0 + 3; z <= z1 - 2; z++) {
            for (int x : new int[]{x0 + 1, x1 - 1}) {
                int high = 1 + (int) (Deco.hashUnit(x, 8, z, 0x24) * 2.6f);
                w.column(x, z, Y + 1, Y + high, s(Blocks.HAY_BLOCK));
            }
        }
        w.set(x0 + 5, Y + 1, z1 - 1, s(Blocks.COMPOSTER));
        w.set(x0 + 6, Y + 1, z1 - 1, s(Blocks.CAULDRON));
        MazeSigns.wall(level, new BlockPos(x0 + 4, Y + 2, z1 + 1), Direction.SOUTH,
                "§6THE BARN", "§0Shared stores,", "§0along the back.");
    }

    // ------------------------------------------------------------------
    // The Deadheads
    // ------------------------------------------------------------------

    /** The hill where the ones who did not come back are buried. */
    private static void deadheads(ServerLevel level, Bulk.Writer w) {
        int n = 0;
        for (int gx = 247; gx <= 265; gx += 3) {
            for (int gz = 312; gz <= 328; gz += 4) {
                if (Math.hypot(gx - 256, gz - 320) > 11.5 || Math.hypot(gx - 256, gz - 320) < 2.5
                        || Deco.hashUnit(gx, 9, gz, 0x25) < 0.12f) {
                    continue;
                }
                int up = top(gx, gz);
                Block stone = switch (n++ % 4) {
                    case 0 -> Blocks.MOSSY_COBBLESTONE_WALL;
                    case 1 -> Blocks.STONE_BRICK_WALL;
                    case 2 -> Blocks.MOSSY_STONE_BRICK_WALL;
                    default -> Blocks.COBBLESTONE_WALL;
                };
                w.set(gx, up, gz, s(Blocks.COBBLESTONE));
                w.set(gx, up + 1, gz, s(stone));
                for (int k = 1; k <= 2; k++) {
                    w.set(gx, top(gx, gz + k), gz + k, s(Blocks.COARSE_DIRT));
                }
                float tended = Deco.hashUnit(gx, 10, gz, 0x25);
                if (tended < 0.34f) {
                    w.set(gx, up + 2, gz, s(Blocks.SOUL_LANTERN));
                } else if (tended < 0.68f) {
                    w.set(gx, top(gx, gz + 1) + 1, gz + 1, s(tended < 0.5f ? Blocks.POPPY : Blocks.OXEYE_DAISY));
                }
            }
        }
        // The tree at the top has been dead longer than any of them.
        int up = top(256, 320);
        w.column(256, 320, up + 1, up + 9, s(Blocks.DARK_OAK_WOOD));
        w.column(257, 320, up + 1, up + 5, s(Blocks.DARK_OAK_WOOD));
        w.column(256, 321, up + 1, up + 2, s(Blocks.DARK_OAK_WOOD));
        for (double[] limb : new double[][]{{1.0, -0.2, 6, 5}, {-0.9, -0.3, 5, 4}, {0.3, 1.0, 7, 4}, {0.1, -1.0, 6, 4},
                {-0.8, 0.7, 8, 4}}) {
            BlockPos tip = DeadWood.limb(w, Blocks.DARK_OAK_WOOD, 256, up + (int) limb[2], 320,
                    limb[0], 0.55, limb[1], (int) limb[3]);
            DeadWood.twig(w, Blocks.DARK_OAK_FENCE, tip, 2);
        }
        DeadWood.twig(w, Blocks.DARK_OAK_FENCE, new BlockPos(256, up + 9, 320), 2);
        // A way in, with the name of the place on it.
        int gx = 264;
        int gz = 309;
        int at = top(gx, gz);
        w.column(gx, gz, at + 1, at + 2, s(Blocks.MOSSY_COBBLESTONE));
        w.set(gx, at + 3, gz, s(Blocks.SOUL_LANTERN));
        MazeSigns.wall(level, new BlockPos(gx, at + 2, gz - 1), Direction.NORTH,
                "§0§lTHE DEADHEADS", "§0They ran", "§0too.");
    }

    // ------------------------------------------------------------------
    // The lake, the lookout and the wood
    // ------------------------------------------------------------------

    private static void lakeside(Bulk.Writer w) {
        for (int x = 247; x <= 279; x++) {
            for (int z = 243; z <= 274; z++) {
                float roll = Deco.hashUnit(x, 11, z, 0x26);
                if (depth(x, z) > 0) {
                    if (depth(x, z) < 3 && roll < 0.12f) {
                        w.set(x, Y + 1, z, s(Blocks.LILY_PAD));
                    }
                    continue;
                }
                boolean wet = depth(x + 1, z) > 0 || depth(x - 1, z) > 0 || depth(x, z + 1) > 0 || depth(x, z - 1) > 0;
                if (wet && rise(x, z) == 0 && roll < 0.34f && !taken(x, z)
                        && !w.state(x, Y, z).is(Blocks.MUD)) {
                    w.column(x, z, Y + 1, Y + 2 + (int) (roll * 6), s(Blocks.SUGAR_CANE));
                }
            }
        }
        // A jetty, on posts that go to the bottom.
        for (int x = 268; x <= 277; x++) {
            for (int z = 264; z <= 265; z++) {
                w.set(x, Y + 1, z, Deco.slab(Blocks.SPRUCE_SLAB, false));
            }
            if (x == 268 || x == 272 || x == 276) {
                for (int z : new int[]{263, 266}) {
                    w.column(x, z, Y - 4, Y + 2, MazeStone.upright(Blocks.STRIPPED_SPRUCE_LOG));
                    if (x != 272) {
                        lantern(w, x, Y + 3, z, false);
                    }
                }
            }
        }
        lookout(w);
    }

    /** Somewhere to see the whole clearing from. Not over the wall; nothing sees over the wall. */
    private static void lookout(Bulk.Writer w) {
        int x0 = 278;
        int z0 = 260;
        BlockState post = MazeStone.upright(Blocks.STRIPPED_SPRUCE_LOG);
        for (int dx = 0; dx <= 4; dx++) {
            for (int dz = 0; dz <= 4; dz++) {
                int x = x0 + dx;
                int z = z0 + dz;
                boolean corner = dx % 4 == 0 && dz % 4 == 0;
                boolean rim = dx % 4 == 0 || dz % 4 == 0;
                w.set(x, Y, z, s(corner ? Blocks.COBBLESTONE : Blocks.PACKED_MUD));
                w.set(x, Y + 8, z, s(Blocks.SPRUCE_PLANKS));
                if (corner) {
                    w.column(x, z, Y + 1, Y + 11, post);
                } else if (rim) {
                    w.set(x, Y + 7, z, MazeStone.lying(Blocks.STRIPPED_SPRUCE_LOG,
                            dz % 4 == 0 ? Direction.Axis.X : Direction.Axis.Z));
                    w.set(x, Y + 9, z, s(Blocks.SPRUCE_FENCE));
                    w.set(x, Y + 4, z, s(Blocks.SPRUCE_FENCE));
                }
            }
        }
        for (int dx = -1; dx <= 5; dx++) {
            for (int dz = -1; dz <= 5; dz++) {
                int in = Math.min(Math.min(dx + 1, 5 - dx), Math.min(dz + 1, 5 - dz));
                w.set(x0 + dx, Y + 12 + in / 2, z0 + dz, in == 1 || in == 3 ? s(Blocks.DARK_OAK_PLANKS)
                        : Deco.slab(Blocks.DARK_OAK_SLAB, false));
            }
        }
        // The ladder goes up the inside of one post and through the deck.
        for (int dy = 1; dy <= 8; dy++) {
            w.set(x0 + 1, Y + dy, z0 + 4, s(Blocks.LADDER)
                    .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST));
        }
        w.set(x0 + 1, Y + 9, z0 + 4, AIR);
        lantern(w, x0 + 2, Y + 11, z0 + 1, true);
        w.set(x0 + 2, Y + 12, z0 + 1, s(Blocks.DARK_OAK_PLANKS));
    }

    private static void woods(Bulk.Writer w) {
        for (int gx = min() + 3; gx < max() - 3; gx += 5) {
            for (int gz = min() + 3; gz < max() - 3; gz += 5) {
                int x = gx + (int) (Deco.hashUnit(gx, 12, gz, 0x27) * 4);
                int z = gz + (int) (Deco.hashUnit(gx, 13, gz, 0x27) * 4);
                float roll = Deco.hashUnit(gx, 14, gz, 0x27);
                boolean wood = x < 286 && z < 262 || x < 254 && z < 282;
                boolean grove = x < 282 && z > 304;
                float chance = wood ? 0.80f : grove ? 0.62f : 0.0f;
                if (roll > chance || taken(x, z) || shore(x, z) < 2.2 || way(x, z) > 0
                        || way(x - 2, z) > 0 || way(x + 2, z) > 0 || way(x, z - 2) > 0 || way(x, z + 2) > 0
                        || x < min() + 4 || z < min() + 4 || x > max() - 4 || z > max() - 4) {
                    continue;
                }
                int kind = grove ? 2 : roll < 0.18f ? 1 : roll < 0.30f ? 2 : 0;
                tree(w, x, z, kind);
            }
        }
        // The orchard. The only apples in the world, so it is planted in rows.
        for (int x : new int[]{292, 299}) {
            for (int z = 310; z <= 331; z += 7) {
                tree(w, x, z, 3);
            }
        }
        oldOak(w);
    }

    /**
     * One tree.
     *
     * <p>Every leaf is placed persistent. These are not grown trees, and a leaf
     * that thinks it is too far from a log takes itself down over the first day -
     * which would be the end of apples.
     *
     * @param kind 0 oak, 1 birch, 2 dark oak, 3 an orchard oak
     */
    private static void tree(Bulk.Writer w, int x, int z, int kind) {
        int up = top(x, z);
        int grow = (int) (Deco.hashUnit(x, 15, z, 0x28) * 3);
        Block log = kind == 1 ? Blocks.BIRCH_LOG : kind == 2 ? Blocks.DARK_OAK_LOG : Blocks.OAK_LOG;
        Block leaf = kind == 1 ? Blocks.BIRCH_LEAVES : kind == 2 ? Blocks.DARK_OAK_LEAVES : Blocks.OAK_LEAVES;
        int tall = kind == 3 ? 4 : 5 + grow;
        w.set(x, up, z, s(Blocks.DIRT));
        w.column(x, z, up + 1, up + tall, MazeStone.upright(log));
        switch (kind) {
            case 1 -> blob(w, x, up + tall - 1, z, 2.1, 3.1, leaf);
            case 2 -> {
                blob(w, x, up + tall, z, 3.4, 1.7, leaf);
                blob(w, x + 1, up + tall - 1, z - 1, 2.6, 1.6, leaf);
            }
            case 3 -> blob(w, x, up + tall, z, 2.7, 2.0, leaf);
            default -> {
                blob(w, x, up + tall, z, 2.8, 2.2, leaf);
                blob(w, x + (grow == 0 ? 1 : -1), up + tall - 1, z + (grow == 1 ? 1 : -1), 2.3, 1.7, leaf);
            }
        }
    }

    private static void blob(Bulk.Writer w, int x, int y, int z, double r, double ry, Block leaf) {
        BlockState state = s(leaf).setValue(BlockStateProperties.PERSISTENT, true);
        int reach = (int) Math.ceil(r);
        int tall = (int) Math.ceil(ry);
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dz = -reach; dz <= reach; dz++) {
                for (int dy = -tall; dy <= tall; dy++) {
                    double v = (dx * dx + dz * dz) / (r * r) + dy * dy / (ry * ry);
                    if (v + Deco.hashUnit(x + dx, y + dy, z + dz, 0x29) * 0.28 < 1.0
                            && w.state(x + dx, y + dy, z + dz).isAir()) {
                        w.set(x + dx, y + dy, z + dz, state);
                    }
                }
            }
        }
    }

    /** The one tree in here that was here first. */
    private static void oldOak(Bulk.Writer w) {
        int up = top(OAK_X, OAK_Z);
        BlockState log = MazeStone.upright(Blocks.OAK_LOG);
        for (int dx = 0; dx <= 1; dx++) {
            for (int dz = 0; dz <= 1; dz++) {
                w.column(OAK_X + dx, OAK_Z + dz, up - 2, up + 7, log);
            }
        }
        // Roots, where the hill has worn away from them.
        for (int[] r : new int[][]{{-1, 0}, {2, 1}, {0, -1}, {1, 2}, {-1, 1}, {2, -1}}) {
            int x = OAK_X + r[0];
            int z = OAK_Z + r[1];
            w.column(x, z, top(x, z) + 1, up + 1, s(Blocks.OAK_WOOD));
        }
        double[][] limbs = {{4.5, 0.5, 3.2}, {-3.6, 1.2, 3.0}, {1.0, 4.4, 3.0}, {0.6, -3.8, 3.1},
                {3.4, -2.8, 2.6}, {-2.4, -2.6, 2.6}, {-2.2, 3.4, 2.5}, {3.6, 3.4, 2.5}};
        for (int i = 0; i < limbs.length; i++) {
            double[] a = limbs[i];
            int rise = 1 + i % 3;
            DeadWood.limb(w, Blocks.OAK_WOOD, OAK_X + (a[0] > 0 ? 1 : 0), up + 6, OAK_Z + (a[1] > 0 ? 1 : 0),
                    a[0] / 6.0, rise / 6.0, a[1] / 6.0, 6);
            blob(w, (int) Math.round(OAK_X + 0.5 + a[0]), up + 7 + rise, (int) Math.round(OAK_Z + 0.5 + a[1]),
                    a[2], 1.9, Blocks.OAK_LEAVES);
        }
        blob(w, OAK_X, up + 9, OAK_Z, 4.2, 2.4, Blocks.OAK_LEAVES);
    }

    // ------------------------------------------------------------------
    // Lamps, and what grows round everything
    // ------------------------------------------------------------------

    /** A post, an arm out over the road, and a lantern hung off it. */
    private static void lamp(Bulk.Writer w, int x, int z, Direction over) {
        int up = top(x, z);
        w.set(x, up, z, s(Blocks.COBBLESTONE));
        w.column(x, z, up + 1, up + 4, MazeStone.upright(Blocks.STRIPPED_SPRUCE_LOG));
        w.set(x + over.getStepX(), up + 4, z + over.getStepZ(), s(Blocks.SPRUCE_FENCE));
        lantern(w, x + over.getStepX(), up + 3, z + over.getStepZ(), true);
    }

    private static void lamps(Bulk.Writer w) {
        for (int k = 0; k < 4; k++) {
            int out = 20 + k * 8;
            boolean near = k % 2 == 0;
            lamp(w, near ? 294 : 287, CZ - out, near ? Direction.WEST : Direction.EAST);
            lamp(w, near ? 281 : 288, CZ + out + 1, near ? Direction.EAST : Direction.WEST);
            lamp(w, CX + out + 1, near ? 294 : 287, near ? Direction.NORTH : Direction.SOUTH);
            lamp(w, CX - out, near ? 281 : 288, near ? Direction.SOUTH : Direction.NORTH);
        }
        lamp(w, 304, 264, Direction.WEST);
        lamp(w, 309, 305, Direction.SOUTH);
        lamp(w, 270, 306, Direction.NORTH);
    }

    private static void undergrowth(Bulk.Writer w, int fromX, int toX) {
        for (int x = fromX; x <= toX; x++) {
            for (int z = min(); z <= max(); z++) {
                int up = top(x, z);
                BlockState soil = w.state(x, up, z);
                boolean turf = soil.is(Blocks.GRASS_BLOCK) || soil.is(Blocks.PODZOL) || soil.is(Blocks.MOSS_BLOCK);
                if (!turf || !w.state(x, up + 1, z).isAir() || way(x, z) > 0) {
                    continue;
                }
                float thick = MazeStone.noise(x, z, 7, 0x2A);
                float roll = Deco.hashUnit(x, 16, z, 0x2B);
                float pick = Deco.hashUnit(x, 17, z, 0x2B);
                boolean shade = x < 286 && z < 266 || x < 282 && z > 304;
                int wall = Math.min(Math.min(x - min(), max() - x), Math.min(z - min(), max() - z));
                if (wall < 3 && roll < 0.10f) {
                    w.set(x, up + 1, z, s(pick < 0.5f ? Blocks.AZALEA : Blocks.FLOWERING_AZALEA));
                    continue;
                }
                if (roll > 0.10f + thick * 0.62f) {
                    continue;
                }
                boolean room = w.state(x, up + 2, z).isAir();
                if (pick < 0.13f && room) {
                    BlockState plant = s(shade ? Blocks.LARGE_FERN : Blocks.TALL_GRASS);
                    w.set(x, up + 1, z, plant.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER));
                    w.set(x, up + 2, z, plant.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER));
                } else if (pick < 0.24f) {
                    // In drifts of one kind, not a sprinkling of everything.
                    Block[] kinds = {Blocks.POPPY, Blocks.CORNFLOWER, Blocks.OXEYE_DAISY, Blocks.DANDELION,
                            Blocks.AZURE_BLUET, Blocks.ALLIUM};
                    w.set(x, up + 1, z, s(kinds[(int) (Deco.hashUnit(x / 9, 18, z / 9, 0x2C) * kinds.length)]));
                } else if (shade && pick < 0.27f) {
                    w.set(x, up + 1, z, s(Blocks.SWEET_BERRY_BUSH).setValue(BlockStateProperties.AGE_3, 3));
                } else {
                    w.set(x, up + 1, z, s(shade && pick < 0.6f ? Blocks.FERN : Blocks.SHORT_GRASS));
                }
            }
        }
    }
}

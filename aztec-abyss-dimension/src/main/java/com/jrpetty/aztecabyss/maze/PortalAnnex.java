package com.jrpetty.aztecabyss.maze;

import com.jrpetty.aztecabyss.worldgen.Bulk;
import com.jrpetty.aztecabyss.worldgen.Deco;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The way out, and the last thing between you and it.
 *
 * <h2>Why the maze stops being square here</h2>
 *
 * <p>The maze is a perfect ninety-six by ninety-six square, which is right - it
 * is meant to read as something built rather than grown, and a square is the
 * most built shape there is. But the exit was a hole punched in that square's rim
 * and a lantern hung over it, so the most important place in the map was
 * architecturally identical to a wall with a gap in it. You could walk into the
 * end of your fourth day's search and not be sure you had found anything.
 *
 * <p>So the exit is the one place the square breaks. It protrudes: a long walled
 * lane running out of the maze into ground that is not maze at all, and a chamber
 * at the end of it. From inside a corridor the doorway now leads somewhere that
 * is visibly not more corridor, which is the entire job the exit was failing to
 * do.
 *
 * <h2>Why there is an army in it</h2>
 *
 * <p>Finding the way out was the whole game and also the end of it - you stepped
 * through and won. That makes the maze a search puzzle with no climax: the
 * hardest thing you ever do is the walking, and the moment of arrival asks
 * nothing of you at all.
 *
 * <p>Forty blocks of lane, ten wide, with sixty of them standing in it. You have
 * found the way out and you cannot have it. Everything the Glade spent the week
 * building - the forged gear, the rations, whoever is still alive - is for this,
 * and it happens in a corridor narrow enough that four people can hold a line and
 * one person almost certainly cannot.
 */
public final class PortalAnnex {

    /** How far the lane runs out of the maze. */
    public static final int LANE_LENGTH = 40;
    /** The chamber at the end. */
    private static final int ROOM_DEPTH = 16;
    private static final int LENGTH = LANE_LENGTH + ROOM_DEPTH;

    // Across, measured from the second lane of the corridor, so that everything
    // is centred on the line between 0 and 1: which is the middle of the gate.
    private static final int LANE_LO = -4;
    private static final int LANE_HI = 5;
    private static final int ROOM_LO = -7;
    private static final int ROOM_HI = 8;
    private static final int GATE_LO = -1;
    private static final int GATE_HI = 2;
    private static final int GATE_HIGH = 6;
    /** The widest an older annex ever was, so it is all cleared away. */
    private static final int CLEAR_LO = -10;
    private static final int CLEAR_HI = 9;
    /** An arch over the lane every so many rows. */
    private static final int BAY = 8;

    public static final String[] EXIT_IDS =
            {"exit_0", "exit_1", "exit_2", "exit_3", "exit_4", "exit_5", "exit_6"};

    /** How far outside the maze square an annex reaches, for sweeps. */
    public static final int REACH = LENGTH + 8;

    /** Total build slices across every exit. */
    public static final int SLICES = LENGTH * EXIT_IDS.length;

    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final BlockState DARK = Blocks.DEEPSLATE_BRICKS.defaultBlockState();
    private static final BlockState SMOOTH = Blocks.POLISHED_DEEPSLATE.defaultBlockState();
    private static final BlockState TILE = Blocks.DEEPSLATE_TILES.defaultBlockState();
    private static final BlockState CARVED = Blocks.CHISELED_DEEPSLATE.defaultBlockState();
    private static final BlockState GLOW = Blocks.PEARLESCENT_FROGLIGHT.defaultBlockState();

    private PortalAnnex() {
    }

    // ------------------------------------------------------------------
    // Where things are
    // ------------------------------------------------------------------

    private static int outX(String facing) {
        return "west".equals(facing) ? -1 : "east".equals(facing) ? 1 : 0;
    }

    private static int outZ(String facing) {
        return "north".equals(facing) ? -1 : "south".equals(facing) ? 1 : 0;
    }

    /** A point in an exit's annex: {@code d} blocks out from its gate, {@code a} across. */
    private static BlockPos at(MazeData.Exit ex, int d, int a, int y) {
        int[] p = MazeData.exitPortal(ex);
        int ox = outX(ex.facing());
        int oz = outZ(ex.facing());
        return new BlockPos(p[0] + ox * d + (oz != 0 ? a + 1 : 0), y, p[2] + oz * d + (ox != 0 ? a + 1 : 0));
    }

    /** A position in the annex's own terms: how far out, and how far across. */
    private static int[] local(MazeData.Exit ex, BlockPos where) {
        int[] p = MazeData.exitPortal(ex);
        int ox = outX(ex.facing());
        int oz = outZ(ex.facing());
        int dx = where.getX() - p[0];
        int dz = where.getZ() - p[2];
        return new int[]{dx * ox + dz * oz, (ox != 0 ? dz : dx) - 1};
    }

    /** Where the way out actually stands: the far end of the chamber. */
    public static BlockPos portalPos(MazeData.Exit ex) {
        return at(ex, LENGTH - 2, 0, MazeData.FLOOR_Y + 1);
    }

    /** The middle of the gate in the maze's outer wall. */
    public static BlockPos gatePos(MazeData.Exit ex) {
        return at(ex, 0, 0, MazeData.FLOOR_Y + 1);
    }

    /** Whether any exit's annex reaches into this chunk. */
    static boolean touchesChunk(int cx, int cz) {
        for (String id : EXIT_IDS) {
            MazeData.Exit ex = MazeData.exit(id);
            if (ex == null) {
                continue;
            }
            BlockPos a = at(ex, 0, CLEAR_LO, 0);
            BlockPos b = at(ex, LENGTH + 1, CLEAR_HI, 0);
            if (cx >= Math.min(a.getX(), b.getX()) >> 4 && cx <= Math.max(a.getX(), b.getX()) >> 4
                    && cz >= Math.min(a.getZ(), b.getZ()) >> 4 && cz <= Math.max(a.getZ(), b.getZ()) >> 4) {
                return true;
            }
        }
        return false;
    }

    /** Close enough to the ring to be through it. */
    public static boolean atPortal(MazeData.Exit ex, BlockPos where) {
        int[] l = local(ex, where);
        return l[0] >= LENGTH - 4 && l[0] <= LENGTH && l[1] >= -3 && l[1] <= 4
                && Math.abs(where.getY() - MazeData.FLOOR_Y) <= 8;
    }

    /**
     * True if this position is inside the lane - the trigger for the horde.
     *
     * <p>Measured in the annex's own coordinates rather than as a box, because a
     * box in world space would be four different boxes depending on which way the
     * exit faces and would be wrong for at least one of them.
     */
    public static boolean inLane(MazeData.Exit ex, BlockPos where) {
        int[] l = local(ex, where);
        return l[0] >= 1 && l[0] <= LENGTH && l[1] >= ROOM_LO && l[1] <= ROOM_HI
                && Math.abs(where.getY() - MazeData.FLOOR_Y) <= 20;
    }

    /** A spot in the lane to stand something in, spread along its length and clear of the pillars. */
    public static BlockPos laneSpot(MazeData.Exit ex, int index, int total) {
        int d = 6 + index * (LANE_LENGTH - 8) / Math.max(1, total);
        int a = LANE_LO + 1 + index * 7919 % (LANE_HI - LANE_LO - 1);
        return at(ex, d, a, MazeData.FLOOR_Y + 1);
    }

    // ------------------------------------------------------------------
    // Building it
    // ------------------------------------------------------------------

    /** Stamps one row of one exit's annex, floor to lid. */
    static void stampSlice(ServerLevel level, int slice) {
        MazeData.Exit ex = MazeData.exit(EXIT_IDS[slice / LENGTH]);
        if (ex == null) {
            return;
        }
        Bulk.Writer w = Bulk.writer(level);
        int d = slice % LENGTH + 1;
        boolean room = d > LANE_LENGTH;
        int lo = room ? ROOM_LO : LANE_LO;
        int hi = room ? ROOM_HI : LANE_HI;
        BlockState accent = MazeStone.palette(MazePlan.sectionOfExit(ex)).accent();

        for (int a = CLEAR_LO; a <= CLEAR_HI; a++) {
            BlockPos foot = at(ex, d, a, 0);
            int x = foot.getX();
            int z = foot.getZ();
            w.column(x, z, MazeBuilder.BED_Y, MazeBuilder.SKY_LID_Y, AIR);
            if (a < lo - 1 || a > hi + 1) {
                continue;
            }
            // The chamber is wider than the lane, so its first row has to close
            // off either side of the lane's mouth.
            boolean solid = a < lo || a > hi || d == LENGTH
                    || d == LANE_LENGTH + 1 && (a < LANE_LO || a > LANE_HI);
            w.set(x, MazeBuilder.BED_Y, z, Blocks.BEDROCK.defaultBlockState());
            w.set(x, MazeData.FLOOR_Y, z, floorAt(d, a, room));
            w.set(x, MazeBuilder.SKY_LID_Y, z, Blocks.BARRIER.defaultBlockState());
            if (solid) {
                for (int h = 0; h < MazeStone.HEIGHT; h++) {
                    w.set(x, MazeData.WALL_BASE_Y + h, z, wallAt(x, z, h, accent));
                }
            }
        }
        if (!room && d % BAY == BAY / 2) {
            arch(w, ex, d, accent);
        }
        if (d == LANE_LENGTH + 4 || d == LANE_LENGTH + 9) {
            for (int a : new int[]{ROOM_LO + 2, ROOM_HI - 2}) {
                pillar(w, ex, d, a, accent);
            }
        }
        if (d == 1) {
            gate(level, ex, false);
        }
        if (d == LENGTH) {
            ring(level, ex, false);
        }
    }

    private static BlockState wallAt(int x, int z, int h, BlockState accent) {
        if (h < 2 || h == MazeStone.HEIGHT - 2) {
            return SMOOTH;
        }
        if (h == MazeStone.HEIGHT - 1) {
            return Math.floorMod(x + z, 4) < 2 ? SMOOTH : Blocks.BARRIER.defaultBlockState();
        }
        if (h == MazeStone.BAND || h == MazeStone.LINTEL) {
            return accent;
        }
        if (h == 12 || h == 23) {
            return CARVED;
        }
        float v = MazeStone.noise(x + h, z - h, 5, 0x41) * 0.7f + Deco.hashUnit(x, h, z, 0x42) * 0.3f;
        return v < 0.42f ? DARK : v < 0.58f ? Blocks.CRACKED_DEEPSLATE_BRICKS.defaultBlockState() : TILE;
    }

    /** A lit line down the middle, all the way to the ring. */
    private static BlockState floorAt(int d, int a, boolean room) {
        if (a == 0 || a == 1) {
            return d % 4 == 0 && d < LENGTH - 2 ? GLOW : Blocks.AMETHYST_BLOCK.defaultBlockState();
        }
        double out = Math.hypot(d - (LANE_LENGTH + 8), a - 0.5);
        if (room && out > 5.2 && out < 6.4) {
            return Blocks.CRYING_OBSIDIAN.defaultBlockState();
        }
        return a == -1 || a == 2 ? CARVED : (d + a & 1) == 0 ? SMOOTH : TILE;
    }

    /** Two pillars and what they carry. The lamps are let into them, so there is nothing to fall down. */
    private static void arch(Bulk.Writer w, MazeData.Exit ex, int d, BlockState accent) {
        int[] under = {0, 14, 16, 17, 17};
        for (int a = LANE_LO; a <= LANE_HI; a++) {
            int in = Math.min(a - LANE_LO, LANE_HI - a);
            for (int h = under[in]; h <= 19; h++) {
                w.set(at(ex, d, a, MazeData.WALL_BASE_Y + h), h == 19 ? SMOOTH : in == 0 && h == 3 ? GLOW
                        : in == 0 ? h == 13 ? accent : h < 2 ? CARVED : SMOOTH : TILE);
            }
            if (in == 3) {
                for (int h = 16; h >= 13; h--) {
                    w.set(at(ex, d, a, MazeData.WALL_BASE_Y + h), Deco.chain(Direction.Axis.Y));
                }
                w.set(at(ex, d, a, MazeData.WALL_BASE_Y + 12), Deco.hangingLantern(true));
            }
        }
    }

    private static void pillar(Bulk.Writer w, MazeData.Exit ex, int d, int a, BlockState accent) {
        for (int h = 0; h <= 9; h++) {
            w.set(at(ex, d, a, MazeData.WALL_BASE_Y + h),
                    h == 0 || h == 9 ? CARVED : h == 4 ? accent : SMOOTH);
        }
        w.set(at(ex, d, a, MazeData.WALL_BASE_Y + 10), Blocks.SOUL_LANTERN.defaultBlockState());
    }

    // ------------------------------------------------------------------
    // Open and shut
    // ------------------------------------------------------------------

    /**
     * The gate in the outer wall. Shut, it is obviously a door and obviously not
     * today's; it used to be a patch of bedrock, which says nothing except that
     * something has gone wrong.
     */
    static void gate(ServerLevel level, MazeData.Exit ex, boolean open) {
        Bulk.Writer w = Bulk.writer(level);
        BlockState obsidian = Blocks.OBSIDIAN.defaultBlockState();
        BlockState crying = Blocks.CRYING_OBSIDIAN.defaultBlockState();
        for (int a = GATE_LO - 1; a <= GATE_HI + 1; a++) {
            boolean post = a < GATE_LO || a > GATE_HI;
            for (int h = 0; h <= GATE_HIGH + 1; h++) {
                BlockState state;
                if (h > GATE_HIGH) {
                    state = SMOOTH;
                } else if (post || h == GATE_HIGH) {
                    state = h == GATE_HIGH && !post || h == 3 ? open ? GLOW : crying : CARVED;
                } else if (open) {
                    state = AIR;
                } else {
                    state = (a == 0 || a == 1) && h % 2 == 1 ? crying : obsidian;
                }
                w.set(at(ex, 0, a, MazeData.WALL_BASE_Y + h), state);
            }
            if (!post) {
                w.set(at(ex, 0, a, MazeData.FLOOR_Y), SMOOTH);
            }
        }
    }

    /** The way out itself: a ring standing on the floor, with light in it on its day and nothing on the others. */
    static void ring(ServerLevel level, MazeData.Exit ex, boolean lit) {
        Bulk.Writer w = Bulk.writer(level);
        for (int a = -6; a <= 7; a++) {
            for (int h = 0; h <= 11; h++) {
                double r = Math.hypot(a - 0.5, h - 4.6);
                if (r > 6.1) {
                    continue;
                }
                int y = MazeData.WALL_BASE_Y + h;
                if (r > 4.7) {
                    boolean stud = (int) Math.floor(Math.atan2(h - 4.6, a - 0.5) * 8.0 / Math.PI + 16.5) % 2 == 0;
                    w.set(at(ex, LENGTH - 1, a, y), stud ? CARVED
                            : (lit ? Blocks.CRYING_OBSIDIAN : Blocks.OBSIDIAN).defaultBlockState());
                    continue;
                }
                double turn = Math.sin(r * 1.7 + Math.atan2(h - 4.6, a - 0.5) * 2.0);
                w.set(at(ex, LENGTH, a, y), lit ? GLOW : Blocks.BLACK_CONCRETE.defaultBlockState());
                w.set(at(ex, LENGTH - 1, a, y), (!lit ? Blocks.BLACK_STAINED_GLASS
                        : turn > 0.35 ? Blocks.MAGENTA_STAINED_GLASS : turn < -0.45 ? Blocks.BLUE_STAINED_GLASS
                        : Blocks.PURPLE_STAINED_GLASS).defaultBlockState());
            }
        }
    }

    /** Whether this exit's gate is standing open. */
    static boolean open(ServerLevel level, MazeData.Exit ex) {
        return level.getBlockState(gatePos(ex)).isAir();
    }
}

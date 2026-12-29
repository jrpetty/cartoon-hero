package com.jrpetty.aztecabyss.maze;

import com.jrpetty.aztecabyss.worldgen.Deco;
import net.minecraft.core.BlockPos;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.Comparator;
import java.util.List;

/**
 * The shape of the maze as it really stands: four doors, eight sections, seven
 * ways out, and the roads between them.
 *
 * <h2>What was wrong with the graph</h2>
 *
 * <p>The dataset is a list of open edges, and everything that asked "can you get
 * there" asked the dataset. The world did not match it. The lap round the
 * outside of the Glade is sealed when the map is stamped, and the dataset never
 * heard about it - so the routes the calendar vouched for all began by walking
 * down a corridor that was a wall. The base graph was also three hundred
 * separate pieces of maze that had never been joined up. What made it playable
 * was a hundred walls cut by force every morning, which never closed again: by
 * the second game in a world the maze was a grid of shortcuts, and on some days
 * half of it could not be walked to at all.
 *
 * <p>So the graph is finished here, once, when the dataset loads, and the
 * builder stamps exactly this. The ring round the Glade is closed in the data
 * as well as in the stone, eight roads and eight courts are laid, and every
 * stranded pocket is joined on by the fewest walls that will do it. After that
 * the base maze is one connected piece with every one of the two hundred moving
 * walls shut, which means no night can ever strand anybody - and nothing has to
 * be cut, so nothing erodes, and a chart stays true.
 *
 * <p>The {@code everyMazeDayCanBeSolved} game test walks a hundred and twenty days
 * of the calendar over it on every build, and the tour walks the real blocks.
 *
 * <h2>Why there are roads</h2>
 *
 * <p>The seven exits fall one to a section, with one section left over that has
 * no way out at all. That was already true of the data and nobody had ever been
 * told. Each door now has two roads out of it, one to the heart of each of the
 * two sections it serves; the paving runs on a little past the heart towards
 * that section's exit and then gives out, and after that it is maze.
 */
public final class MazePlan {

    public static final int SECTIONS = 8;

    /** The section with no exit in it. Something else lives there. */
    public static final int HIVE = 0;
    public static final int RUSTWORKS = 1;
    public static final int OVERGROWTH = 2;
    public static final int BONEYARD = 3;
    public static final int CISTERN = 4;
    public static final int FROST = 5;
    public static final int HOLLOW = 6;
    public static final int BLOOM = 7;

    /** In {@link MazeBuilder#sectionOf} order: clockwise from due west. */
    private static final String[] NAMES = {
            "The Hive", "The Rustworks", "The Overgrowth", "The Boneyard",
            "The Cistern", "The Frost Gallery", "The Hollow", "The Bloom"};

    private static final String[] WHERE = {
            "west-north-west", "north-north-west", "north-north-east", "east-north-east",
            "east-south-east", "south-south-east", "south-south-west", "west-south-west"};

    /** One line for the card when you first walk into it. */
    private static final String[] LINES = {
            "No way out of here. Something lives in it.",
            "Whatever moves the walls, it was built here.",
            "It has been growing over the stone for a long time.",
            "Something very large died here.",
            "Every drop in the Maze ends up here.",
            "It has never been warm on this side.",
            "The stone rings if you touch it.",
            "It is the only part of this place that is beautiful."};

    /** Full-strength hues, for charts and cards. Same order. */
    private static final int[] HUES = {
            0xFFD0423A, 0xFFDD8038, 0xFF7CBF3F, 0xFFE3CB6B,
            0xFF2FA7A0, 0xFF8FC4EE, 0xFF9A62D8, 0xFFE588BE};

    /** The section code used in chat, matching {@link #HUES} as nearly as it can. */
    private static final String[] CODES = {"§c", "§6", "§a", "§e", "§3", "§b", "§5", "§d"};

    /** The middle cell of each section's court. Chosen clear of every moving wall and Griever hole. */
    private static final int[][] COURTS = {
            {23, 38}, {37, 23}, {58, 23}, {73, 38}, {73, 57}, {58, 73}, {38, 73}, {23, 58}};

    /** Which way each door faces, and which two sections its roads go to. Doors N, E, S, W. */
    private static final int[][] OUTWARD = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};
    private static final int[][] SERVES = {{1, 2}, {3, 4}, {5, 6}, {7, 0}};

    /** How far each road runs straight out of its door before it forks. */
    private static final int AVENUE = 6;
    /** How much of the way from a court to its exit is still paved. */
    private static final double SPUR = 0.5;
    /** The paving past a court turns this often. */
    private static final int SPUR_RUN = 4;
    /** An exit nearer its court than this needs no help. */
    private static final int SPUR_MIN = 30;

    private static final BitSet ROAD_EDGES = new BitSet();
    private static final BitSet ROAD_CELLS = new BitSet();
    private static final BitSet SPUR_CELLS = new BitSet();

    private MazePlan() {
    }

    // ------------------------------------------------------------------
    // Sections
    // ------------------------------------------------------------------

    public static String name(int section) {
        return NAMES[Math.floorMod(section, SECTIONS)];
    }

    public static String line(int section) {
        return LINES[Math.floorMod(section, SECTIONS)];
    }

    public static String where(int section) {
        return WHERE[Math.floorMod(section, SECTIONS)];
    }

    public static int hue(int section) {
        return HUES[Math.floorMod(section, SECTIONS)];
    }

    /** The name in its own colour, for chat. */
    public static String coloured(int section) {
        int s = Math.floorMod(section, SECTIONS);
        return CODES[s] + NAMES[s];
    }

    /** The section a block stands in. Says nothing useful inside the Glade. */
    public static int sectionAt(BlockPos at) {
        return MazeBuilder.sectionOf(Math.floorDiv(at.getX(), MazeData.CELL),
                Math.floorDiv(at.getZ(), MazeData.CELL));
    }

    /** The section an exit stands in. */
    public static int sectionOfExit(MazeData.Exit exit) {
        return MazeBuilder.sectionOf(exit.cellX(), exit.cellZ());
    }

    /** Which of the four doors (N, E, S, W) a section's road leaves by. */
    public static int doorFor(int section) {
        for (int d = 0; d < SERVES.length; d++) {
            if (SERVES[d][0] == section || SERVES[d][1] == section) {
                return d;
            }
        }
        return 0;
    }

    public static int[] servedBy(int door) {
        return SERVES[door].clone();
    }

    // ------------------------------------------------------------------
    // Courts
    // ------------------------------------------------------------------

    /** The corner the four middle blocks of a cell share: stand something on exactly this and it is centred. */
    public static net.minecraft.core.BlockPos middle(int cx, int cz) {
        return new net.minecraft.core.BlockPos(cx * MazeData.CELL + 3, MazeData.FLOOR_Y + 1, cz * MazeData.CELL + 3);
    }

    public static int[] court(int section) {
        return COURTS[Math.floorMod(section, SECTIONS)].clone();
    }

    /** Which section's court this cell is part of, or -1. */
    public static int courtAt(int cx, int cz) {
        for (int s = 0; s < SECTIONS; s++) {
            if (Math.abs(COURTS[s][0] - cx) <= 1 && Math.abs(COURTS[s][1] - cz) <= 1) {
                return s;
            }
        }
        return -1;
    }

    /** The block in the middle of a court's floor. */
    public static BlockPos courtCentre(int section) {
        int[] c = court(section);
        return new BlockPos(c[0] * MazeData.CELL + 3, MazeData.FLOOR_Y, c[1] * MazeData.CELL + 3);
    }

    // ------------------------------------------------------------------
    // Roads
    // ------------------------------------------------------------------

    /** 0 for maze, 1 for road, 2 for the broken stretch past a court. */
    public static int roadAt(int cx, int cz) {
        int i = cz * MazeData.GRID + cx;
        return ROAD_CELLS.get(i) ? 1 : SPUR_CELLS.get(i) ? 2 : 0;
    }

    /** Whether the paving crosses from one cell to the next, rather than merely passing both. */
    public static boolean roadBetween(int ax, int az, int bx, int bz) {
        return ROAD_EDGES.get(MazeData.edgeId(ax, az, bx, bz));
    }

    // ------------------------------------------------------------------
    // Finishing the graph
    // ------------------------------------------------------------------

    /**
     * Turns the dataset's edges into the maze that gets built.
     *
     * @param open   base open edges by {@link MazeData#edgeId}; changed in place
     * @param moving edges a moving wall stands on; any that a road, a court or a
     *               join needs open for good is taken out, and stops moving
     * @param exits  the seven ways out
     */
    static void finish(BitSet open, BitSet moving, Iterable<MazeData.Exit> exits) {
        ROAD_EDGES.clear();
        ROAD_CELLS.clear();
        SPUR_CELLS.clear();

        // The lap round the outside of the Glade, closed for good.
        int lo = MazeData.GLADE_MIN_CELL - 1;
        int hi = MazeData.GLADE_MAX_CELL + 1;
        for (int i = lo; i < hi; i++) {
            for (int[] e : new int[][]{{i, lo, i + 1, lo}, {i, hi, i + 1, hi},
                    {lo, i, lo, i + 1}, {hi, i, hi, i + 1}}) {
                int id = MazeData.edgeId(e[0], e[1], e[2], e[3]);
                open.clear(id);
                moving.clear(id);
            }
        }
        BitSet never = new BitSet();
        for (int i = lo; i < hi; i++) {
            never.set(MazeData.edgeId(i, lo, i + 1, lo));
            never.set(MazeData.edgeId(i, hi, i + 1, hi));
            never.set(MazeData.edgeId(lo, i, lo, i + 1));
            never.set(MazeData.edgeId(hi, i, hi, i + 1));
        }

        for (int d = 0; d < OUTWARD.length; d++) {
            for (int s : SERVES[d]) {
                lay(road(d, s), ROAD_CELLS, open);
            }
        }
        for (MazeData.Exit exit : exits) {
            int[] c = court(sectionOfExit(exit));
            if (Math.abs(exit.cellX() - c[0]) + Math.abs(exit.cellZ() - c[1]) > SPUR_MIN) {
                lay(spur(c, exit), SPUR_CELLS, open);
            }
        }
        for (int[] c : COURTS) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx < 1) {
                        open.set(MazeData.edgeId(c[0] + dx, c[1] + dz, c[0] + dx + 1, c[1] + dz));
                    }
                    if (dz < 1) {
                        open.set(MazeData.edgeId(c[0] + dx, c[1] + dz, c[0] + dx, c[1] + dz + 1));
                    }
                }
            }
        }
        // The Dead Glade is walled, and the only ways in are the ones that fall
        // open for the day.
        for (int cx = 0; cx < MazeData.GRID; cx++) {
            for (int cz = 0; cz < MazeData.GRID; cz++) {
                if (DeadGlade.coversCell(cx, cz)) {
                    // And nothing moves inside it: there are no walls left to.
                    moving.clear(MazeData.edgeId(cx, cz, cx + 1, cz));
                    moving.clear(MazeData.edgeId(cx, cz, cx, cz + 1));
                }
                if (cx + 1 < MazeData.GRID
                        && DeadGlade.coversCell(cx, cz) != DeadGlade.coversCell(cx + 1, cz)) {
                    open.clear(MazeData.edgeId(cx, cz, cx + 1, cz));
                    moving.clear(MazeData.edgeId(cx, cz, cx + 1, cz));
                }
                if (cz + 1 < MazeData.GRID
                        && DeadGlade.coversCell(cx, cz) != DeadGlade.coversCell(cx, cz + 1)) {
                    open.clear(MazeData.edgeId(cx, cz, cx, cz + 1));
                    moving.clear(MazeData.edgeId(cx, cz, cx, cz + 1));
                }
            }
        }
        moving.andNot(open);

        // Join up whatever is still stranded, without touching a moving wall if
        // it can be helped; then, for a pocket that has nothing but moving walls
        // round it, take one of those out of service.
        int[] parent = new int[MazeData.GRID * MazeData.GRID];
        for (int i = 0; i < parent.length; i++) {
            parent[i] = i;
        }
        for (int cx = 0; cx < MazeData.GRID; cx++) {
            for (int cz = 0; cz < MazeData.GRID; cz++) {
                for (int k = 0; k < 2; k++) {
                    int nx = cx + (k == 0 ? 1 : 0);
                    int nz = cz + (k == 0 ? 0 : 1);
                    if (walkable(cx, cz) && walkable(nx, nz)
                            && open.get(MazeData.edgeId(cx, cz, nx, nz))) {
                        union(parent, cx, cz, nx, nz);
                    }
                }
            }
        }
        join(open, moving, never, parent, false);
        join(open, moving, never, parent, true);
        moving.andNot(open);
    }

    private static void join(BitSet open, BitSet moving, BitSet never, int[] parent, boolean anything) {
        record Wall(int order, int cx, int cz, int nx, int nz) {
        }
        List<Wall> walls = new ArrayList<>();
        for (int cx = 0; cx < MazeData.GRID; cx++) {
            for (int cz = 0; cz < MazeData.GRID; cz++) {
                for (int k = 0; k < 2; k++) {
                    int nx = cx + (k == 0 ? 1 : 0);
                    int nz = cz + (k == 0 ? 0 : 1);
                    if (!walkable(cx, cz) || !walkable(nx, nz)) {
                        continue;
                    }
                    int id = MazeData.edgeId(cx, cz, nx, nz);
                    if (open.get(id) || never.get(id) || (!anything && moving.get(id))) {
                        continue;
                    }
                    walls.add(new Wall(Deco.hash(cx, k, cz, 0x3E4D) & 0x7FFFFFFF, cx, cz, nx, nz));
                }
            }
        }
        walls.sort(Comparator.comparingInt(Wall::order).thenComparingInt(Wall::cx).thenComparingInt(Wall::cz));
        for (Wall w : walls) {
            if (union(parent, w.cx(), w.cz(), w.nx(), w.nz())) {
                open.set(MazeData.edgeId(w.cx(), w.cz(), w.nx(), w.nz()));
            }
        }
    }

    /** Corridor cells: on the map, not the Glade, not the Dead Glade. */
    static boolean walkable(int cx, int cz) {
        return cx >= 0 && cz >= 0 && cx < MazeData.GRID && cz < MazeData.GRID
                && !MazeData.inGlade(cx, cz) && !DeadGlade.coversCell(cx, cz);
    }

    private static boolean union(int[] parent, int ax, int az, int bx, int bz) {
        int a = find(parent, az * MazeData.GRID + ax);
        int b = find(parent, bz * MazeData.GRID + bx);
        if (a == b) {
            return false;
        }
        parent[a] = b;
        return true;
    }

    private static int find(int[] parent, int i) {
        while (parent[i] != i) {
            parent[i] = parent[parent[i]];
            i = parent[i];
        }
        return i;
    }

    private static void lay(List<int[]> path, BitSet cells, BitSet open) {
        for (int i = 0; i < path.size(); i++) {
            int[] at = path.get(i);
            cells.set(at[1] * MazeData.GRID + at[0]);
            if (i > 0) {
                int[] was = path.get(i - 1);
                int id = MazeData.edgeId(was[0], was[1], at[0], at[1]);
                open.set(id);
                ROAD_EDGES.set(id);
            }
        }
    }

    /**
     * The cells from a door to a court: straight out, then four long bends.
     *
     * <p>Long bends rather than a wander, because these are the only places in
     * the maze you can see sixty blocks down a corridor, and walls this tall
     * need that much corridor to look their height.
     */
    static List<int[]> road(int door, int section) {
        int[] from = MazeBuilder.DOOR_CELLS[door];
        int[] out = OUTWARD[door];
        int[] to = court(section);
        int[] fork = {from[0] + out[0] * AVENUE, from[1] + out[1] * AVENUE};
        int[] a;
        int[] b;
        int[] e;
        if (out[0] == 0) {
            int lat = to[0] - fork[0];
            int far = to[1] - fork[1];
            a = new int[]{fork[0] + Integer.signum(lat) * (Math.abs(lat) / 2), fork[1]};
            b = new int[]{a[0], fork[1] + Integer.signum(far) * (Math.abs(far) / 2)};
            e = new int[]{to[0], b[1]};
        } else {
            int lat = to[1] - fork[1];
            int far = to[0] - fork[0];
            a = new int[]{fork[0], fork[1] + Integer.signum(lat) * (Math.abs(lat) / 2)};
            b = new int[]{fork[0] + Integer.signum(far) * (Math.abs(far) / 2), a[1]};
            e = new int[]{b[0], to[1]};
        }
        List<int[]> path = new ArrayList<>();
        path.add(from.clone());
        for (int[] corner : new int[][]{fork, a, b, e, to}) {
            walk(path, corner);
        }
        return path;
    }

    private static void walk(List<int[]> path, int[] to) {
        int[] at = path.get(path.size() - 1).clone();
        while (at[0] != to[0] || at[1] != to[1]) {
            if (at[0] != to[0]) {
                at[0] += Integer.signum(to[0] - at[0]);
            } else {
                at[1] += Integer.signum(to[1] - at[1]);
            }
            path.add(at.clone());
        }
    }

    /** The paving past a court, towards the exit, until it gives out. */
    static List<int[]> spur(int[] court, MazeData.Exit exit) {
        int ex = exit.cellX();
        int ez = exit.cellZ();
        int x = court[0];
        int z = court[1];
        int left = (int) ((Math.abs(ex - x) + Math.abs(ez - z)) * SPUR);
        boolean alongX = Math.abs(ex - x) < Math.abs(ez - z);
        int run = SPUR_RUN;
        List<int[]> path = new ArrayList<>();
        path.add(new int[]{x, z});
        while (left > 0 && (x != ex || z != ez)) {
            int dx = Integer.signum(ex - x);
            int dz = Integer.signum(ez - z);
            if (alongX && dx == 0) {
                alongX = false;
            }
            if (!alongX && dz == 0) {
                alongX = true;
            }
            int nx = alongX ? x + dx : x;
            int nz = alongX ? z : z + dz;
            // Keep a cell clear of the Dead Glade's wall as well as out of it.
            if (DeadGlade.coversCell(nx, nz) || DeadGlade.coversCell(nx + dx, nz)) {
                alongX = !alongX;
                nx = alongX ? x + dx : x;
                nz = alongX ? z : z + dz;
            }
            x = nx;
            z = nz;
            path.add(new int[]{x, z});
            left--;
            if (--run == 0) {
                run = SPUR_RUN;
                alongX = !alongX;
            }
        }
        return path;
    }
}

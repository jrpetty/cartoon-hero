package com.jrpetty.aztecabyss.maze;

import com.jrpetty.aztecabyss.worldgen.Bulk;
import com.jrpetty.aztecabyss.worldgen.Deco;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Stamps the maze into a flat void dimension, a slice at a time.
 *
 * <p>At six blocks a cell the map is 576 x 576 with walls forty high - getting on
 * for fourteen million blocks, so it runs off a cursor for as long as a tick can
 * spare and picks up where it left off on the next one.
 *
 * <h2>In this order</h2>
 *
 * <ol>
 *   <li><b>Stone.</b> Every column of every cell, floor to lid, air included. A
 *       corridor is written as air rather than skipped, so a world that already
 *       had an older maze in it comes out exactly like a new one. Skipping them
 *       left the previous version's ivy and lamps hanging where its walls had
 *       been, and its invisible ceiling half way up the new ones.</li>
 *   <li><b>Dressing.</b> Arches, ivy, what stands in the niches. A pass of its
 *       own because an arch stands on two cells and a vine hangs off a wall that
 *       belongs to a third.</li>
 *   <li><b>Places.</b> The exits, the Griever holes, the two clearings, the
 *       eight courts, the shelters.</li>
 *   <li><b>Settling.</b> {@link MazeInspector} walks the result, joins up every
 *       fence and bar, and takes out anything that is not held up by
 *       something.</li>
 * </ol>
 *
 * <p>Moving walls are built <em>closed</em>, so the nightly reshape only has to
 * write the ones that change.
 */
public final class MazeBuilder {

    /** How long one tick may spend building. Under half of one, so the rest of the server still runs. */
    private static final long NANOS_PER_TICK = 24_000_000L;
    /** Give up waiting for the light to catch up after this many ticks. */
    private static final int LIGHT_PATIENCE = 60;

    private static final BlockState BEDROCK = Blocks.BEDROCK.defaultBlockState();
    private static final BlockState BARRIER = Blocks.BARRIER.defaultBlockState();
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();

    /**
     * The invisible lid, one block over the wall tops.
     *
     * <p>A runner cannot get above a forty-block wall by climbing it, and now
     * cannot by any other means either. The Glade has none: it is the one place
     * you are meant to be able to look up from.
     */
    static final int SKY_LID_Y = MazeData.WALL_TOP_Y + 1;
    /** Under everything. */
    static final int BED_Y = MazeData.FLOOR_Y - 7;

    /** Cells are stamped in eight by eight tiles, which are exactly three chunks square. */
    private static final int TILE = 8;
    private static final int TILES = MazeData.GRID / TILE;
    private static final int CELLS = MazeData.GRID * MazeData.GRID;

    /** Where the build has got to; -1 means there isn't one. */
    private static int cursor = -1;
    private static CompletableFuture<?> light;
    private static int waited;

    private MazeBuilder() {
    }

    /**
     * Where the "this world already has a maze" marker lives.
     *
     * <p>Down at the very bottom of the dimension, where nothing else is ever
     * written. It used to be inferred from the scenery at the spawn point, and
     * the scenery changed, so the maze restarted its build for ever and nobody
     * could get in.
     */
    private static final BlockPos BUILT_MARKER = new BlockPos(MazeData.SPAWN_X, 1, MazeData.SPAWN_Z);

    /**
     * A second marker recording which <em>version</em> of the geometry is down,
     * so a world built by an older version restamps itself the next time anybody
     * walks in, rather than waiting to be told to.
     */
    private static final BlockPos VERSION_MARKER = new BlockPos(MazeData.SPAWN_X, 2, MazeData.SPAWN_Z);

    /**
     * Bumped whenever the stamped shape of the map changes.
     *
     * <p>17: forty-block walls, eight sections, roads and courts, a joined-up
     * maze, a rebuilt Glade, and every exit and shelter redone.
     */
    private static final int GEOMETRY_VERSION = 19;

    /**
     * One distinctive block per version. The list has to grow with the number,
     * or the modulo wraps a new version onto an old marker.
     */
    private static final Block[] VERSION_BLOCKS = {
            Blocks.BEDROCK, Blocks.DEEPSLATE, Blocks.POLISHED_DEEPSLATE, Blocks.DEEPSLATE_BRICKS,
            Blocks.DEEPSLATE_TILES, Blocks.COBBLED_DEEPSLATE, Blocks.CHISELED_DEEPSLATE, Blocks.SMOOTH_BASALT,
            Blocks.TUFF, Blocks.CALCITE, Blocks.DRIPSTONE_BLOCK, Blocks.TUFF_BRICKS,
            Blocks.POLISHED_TUFF, Blocks.CHISELED_TUFF, Blocks.CRYING_OBSIDIAN, Blocks.SEA_LANTERN,
            Blocks.MOSSY_STONE_BRICKS, Blocks.AMETHYST_BLOCK,
    };

    private static Block versionBlock() {
        return VERSION_BLOCKS[Math.floorMod(GEOMETRY_VERSION, VERSION_BLOCKS.length)];
    }

    public static boolean isBuilt(ServerLevel level) {
        return level.getBlockState(BUILT_MARKER).is(Blocks.BEDROCK)
                && level.getBlockState(VERSION_MARKER).is(versionBlock());
    }

    public static boolean isBuilding() {
        return cursor >= 0;
    }

    /** Forces a full restamp of an already-built maze. */
    public static void forceRebuild(ServerLevel level) {
        MazeData.load();
        MazeSalvage.gather(level);
        MazeChests.get(level).lost();
        level.setBlock(BUILT_MARKER, AIR, 2);
        begin();
    }

    /** Kicks off a build if this world has never had one, or has an old one. */
    public static void beginIfNeeded(ServerLevel level) {
        MazeData.load();
        if (cursor < 0 && !isBuilt(level)) {
            // An older maze is about to be written over, Glade and all. Whatever
            // people had put by in it comes back in chests.
            if (!level.getBlockState(VERSION_MARKER).isAir()) {
                MazeSalvage.gather(level);
                MazeChests.get(level).lost();
            }
            begin();
        }
    }

    private static void begin() {
        cursor = 0;
        light = null;
        waited = 0;
    }

    /** How far along a running build is, 0-100. */
    public static int progressPercent() {
        return cursor < 0 ? 100 : (int) (cursor * 100L / total());
    }

    private static final int DRESS = CELLS;
    private static final int ANNEX = DRESS + CELLS;
    private static final int HOLES = ANNEX + PortalAnnex.SLICES;
    private static final int PLACES = HOLES + GrieverHoles.SLICES;
    /** Clearings and their walls: the Glade's own stages, then the rest of {@link #place}. */
    private static final int PLACE_STEPS = GladeBuilder.STAGES + 1 + 4 + MazePlan.SECTIONS + 1;
    private static final int SETTLE = PLACES + PLACE_STEPS;

    private static final int RELIGHT = SETTLE + MazeInspector.CHUNKS;

    private static int total() {
        // Twice over the light, to put it right and to see that it is, and then
        // twice more over anywhere that was not.
        return RELIGHT + 4 * MazeInspector.CHUNKS;
    }

    /** Advances a running build for as long as a tick can spare. */
    public static void tick(ServerLevel level) {
        if (cursor < 0) {
            return;
        }
        // Every block of wall is a job for the light engine as well, and it works
        // through them on a thread of its own. Building faster than it can keep
        // up does not finish any sooner, it just piles the jobs up in memory.
        if (light != null && !light.isDone() && waited++ < LIGHT_PATIENCE) {
            return;
        }
        waited = 0;
        long until = System.nanoTime() + NANOS_PER_TICK;
        Bulk.Writer w = Bulk.writer(level);
        int cell = 0;
        ChunkPos lit = null;
        do {
            if (cursor < ANNEX) {
                cell = cursor % CELLS;
                int tile = cell / (TILE * TILE);
                int in = cell % (TILE * TILE);
                int cx = tile % TILES * TILE + in % TILE;
                int cz = tile / TILES * TILE + in / TILE;
                if (cursor < DRESS) {
                    stampCell(w, cx, cz);
                } else {
                    MazeDressing.dress(w, cx, cz);
                }
                cell = cz * MazeData.GRID + cx;
            } else if (cursor < HOLES) {
                PortalAnnex.stampSlice(level, cursor - ANNEX);
            } else if (cursor < PLACES) {
                GrieverHoles.stampSlice(level, cursor - HOLES);
            } else if (cursor < SETTLE) {
                place(level, cursor - PLACES);
            } else if (cursor < RELIGHT) {
                MazeInspector.settleChunk(level, cursor - SETTLE);
            } else {
                ChunkPos at = MazeInspector.chunkAt((cursor - RELIGHT) % MazeInspector.CHUNKS);
                if (at != null) {
                    MazeLight.mendChunk(level, at.x, at.z, (cursor - RELIGHT) / MazeInspector.CHUNKS);
                    lit = at;
                }
            }
            cursor++;
        } while (cursor < total() && System.nanoTime() < until);

        if (cursor >= total()) {
            cursor = -1;
            light = null;
            MazeInspector.settled();
            MazeSalvage.putBack(level);
            // Stamped last, so a build interrupted by a crash or a restart counts
            // as unbuilt and simply runs again.
            level.setBlock(VERSION_MARKER, versionBlock().defaultBlockState(), 2);
            level.setBlock(BUILT_MARKER, BEDROCK, 2);
            return;
        }
        if (lit == null) {
            lit = new ChunkPos(cell % MazeData.GRID * MazeData.CELL >> 4, cell / MazeData.GRID * MazeData.CELL >> 4);
        }
        light = level.getChunkSource().getLightEngine().waitForPendingTasks(lit.x, lit.z);
    }

    /** One of the big set pieces. */
    private static void place(ServerLevel level, int step) {
        if (step < GladeBuilder.STAGES) {
            GladeBuilder.stage(level, step);
            return;
        }
        step -= GladeBuilder.STAGES;
        if (step == 0) {
            DeadGlade.build(level);
            return;
        }
        step--;
        if (step < 4) {
            gladeFace(level, step, MazeData.gladeMinBlock() - 1, MazeData.gladeMaxBlock() + 1);
            return;
        }
        step -= 4;
        if (step < MazePlan.SECTIONS) {
            MazeCourts.build(level, step);
            return;
        }
        ruins(level);
    }

    // ------------------------------------------------------------------
    // Cells
    // ------------------------------------------------------------------

    /**
     * One cell, every column of it from the floor to the lid.
     *
     * <p>Each cell only ever writes its own half of a shared wall, so neighbours
     * meet in the middle and no cell needs to know whether the next one has been
     * stamped yet.
     */
    private static void stampCell(Bulk.Writer w, int cx, int cz) {
        int ox = cx * MazeData.CELL;
        int oz = cz * MazeData.CELL;
        boolean glade = MazeData.inGlade(cx, cz);
        int court = MazePlan.courtAt(cx, cz);

        boolean openW = MazeData.isOpen(cx, cz, cx - 1, cz, null);
        boolean openE = MazeData.isOpen(cx, cz, cx + 1, cz, null);
        boolean openN = MazeData.isOpen(cx, cz, cx, cz - 1, null);
        boolean openS = MazeData.isOpen(cx, cz, cx, cz + 1, null);

        for (int lx = 0; lx < MazeData.CELL; lx++) {
            for (int lz = 0; lz < MazeData.CELL; lz++) {
                int x = ox + lx;
                int z = oz + lz;
                w.set(x, BED_Y, z, BEDROCK);
                // Whatever was dug here by an older maze is filled in again.
                w.column(x, z, BED_Y + 1, MazeData.FLOOR_Y - 1, AIR);
                if (glade) {
                    w.set(x, MazeData.FLOOR_Y, z, Blocks.GRASS_BLOCK.defaultBlockState());
                    w.column(x, z, MazeData.WALL_BASE_Y, SKY_LID_Y, AIR);
                    continue;
                }
                w.set(x, SKY_LID_Y, z, BARRIER);
                boolean solid = court >= 0
                        ? MazeCourts.solid(court, x, z, openW, openE, openN, openS)
                        : !isCorridor(lx, lz, openW, openE, openN, openS);
                if (!solid) {
                    w.set(x, MazeData.FLOOR_Y, z, MazeStone.floor(x, z));
                    w.column(x, z, MazeData.WALL_BASE_Y, MazeData.WALL_TOP_Y, AIR);
                    continue;
                }
                w.set(x, MazeData.FLOOR_Y, z, MazeStone.palette(MazeStone.sectionAt(x, z)).plinth());
                int across = movingAt(cx, cz, lx, lz);
                if (across > 0) {
                    MazeStone.movingColumn(w, x, z, across);
                } else {
                    MazeStone.wallColumn(w, x, z);
                }
            }
        }
    }

    /** How far along its face a column of moving wall is, or 0 for a column that is not one. */
    private static int movingAt(int cx, int cz, int lx, int lz) {
        boolean midX = lx >= MazeData.CORRIDOR_MIN && lx <= MazeData.CORRIDOR_MAX;
        boolean midZ = lz >= MazeData.CORRIDOR_MIN && lz <= MazeData.CORRIDOR_MAX;
        if (midZ && !midX) {
            return MazeData.toggleBetween(cx, cz, lx == 0 ? cx - 1 : cx + 1, cz) != null ? lz : 0;
        }
        if (midX && !midZ) {
            return MazeData.toggleBetween(cx, cz, cx, lz == 0 ? cz - 1 : cz + 1) != null ? lx : 0;
        }
        return 0;
    }

    /** Which of the eight sections a cell belongs to: wedges, clockwise from due west. */
    public static int sectionOf(int cx, int cz) {
        int mid = MazeData.GRID / 2;
        double angle = Math.atan2(cz - mid, cx - mid) + Math.PI;
        return (int) Math.floor(angle / (Math.PI * 2.0) * 8.0) % 8;
    }

    /** Corridors run four wide down the middle of a cell, with arms into open edges. */
    static boolean isCorridor(int lx, int lz, boolean openW, boolean openE, boolean openN, boolean openS) {
        boolean midX = lx >= MazeData.CORRIDOR_MIN && lx <= MazeData.CORRIDOR_MAX;
        boolean midZ = lz >= MazeData.CORRIDOR_MIN && lz <= MazeData.CORRIDOR_MAX;
        if (midX && midZ) {
            return true;
        }
        if (midZ) {
            return lx < MazeData.CORRIDOR_MIN ? openW : openE;
        }
        return midX && (lz < MazeData.CORRIDOR_MIN ? openN : openS);
    }

    // ------------------------------------------------------------------
    // The nightly reshape
    // ------------------------------------------------------------------

    /**
     * Opens or shuts one moving wall - the whole of what a reshape does.
     *
     * <p>Both halves of it: the outermost column of each cell on the side they
     * share, four across and the full height.
     */
    public static void setToggle(ServerLevel level, MazeData.TogglePoint tp, boolean open) {
        int[] c = parseEdge(tp.edge());
        if (c == null) {
            return;
        }
        Bulk.Writer w = Bulk.writer(level);
        writeHalf(w, c[0], c[1], c[2] - c[0], c[3] - c[1], open);
        writeHalf(w, c[2], c[3], c[0] - c[2], c[1] - c[3], open);
    }

    private static void writeHalf(Bulk.Writer w, int cx, int cz, int dx, int dz, boolean open) {
        for (int across = MazeData.CORRIDOR_MIN; across <= MazeData.CORRIDOR_MAX; across++) {
            int x = cx * MazeData.CELL + (dx == 0 ? across : dx > 0 ? MazeData.CELL - 1 : 0);
            int z = cz * MazeData.CELL + (dz == 0 ? across : dz > 0 ? MazeData.CELL - 1 : 0);
            if (open) {
                MazeStone.movingGap(w, x, z);
            } else {
                MazeStone.movingColumn(w, x, z, across);
            }
        }
    }

    // ------------------------------------------------------------------
    // The Glade's wall
    // ------------------------------------------------------------------

    /** The four cells the Glade's doors sit in, in build order N, E, S, W. */
    public static final int[][] DOOR_CELLS = {{48, 39}, {56, 48}, {47, 56}, {39, 47}};

    /** Where along its face each door's cell starts. */
    static int doorAlong(int face) {
        return DOOR_CELLS[face][face % 2 == 0 ? 0 : 1] * MazeData.CELL;
    }

    /** The line of blocks one face of the Glade's wall stands on. */
    static int faceLine(int face) {
        return face == 0 || face == 3 ? MazeData.gladeMinBlock() - 1 : MazeData.gladeMaxBlock() + 1;
    }

    /** A column of the Glade's wall, {@code out} blocks towards the maze from its face. */
    static BlockPos onFace(int face, int along, int y, int out) {
        return switch (face) {
            case 0 -> new BlockPos(along, y, faceLine(0) - out);
            case 1 -> new BlockPos(faceLine(1) + out, y, along);
            case 2 -> new BlockPos(along, y, faceLine(2) + out);
            default -> new BlockPos(faceLine(3) - out, y, along);
        };
    }

    /**
     * Part of one side of the wall round the Glade, buttresses and ivy and all.
     *
     * <p>Never touches the four doors, which have their own machinery. Mending a
     * hole after a raid writes only the stretch that was knocked about.
     */
    public static void gladeFace(ServerLevel level, int face, int from, int to) {
        Bulk.Writer w = Bulk.writer(level);
        int door = doorAlong(face);
        Direction outward = switch (face) {
            case 0 -> Direction.NORTH;
            case 1 -> Direction.EAST;
            case 2 -> Direction.SOUTH;
            default -> Direction.WEST;
        };
        for (int a = from; a <= to; a++) {
            if (a >= door + MazeData.CORRIDOR_MIN && a <= door + MazeData.CORRIDOR_MAX) {
                continue;
            }
            for (int h = 0; h < MazeStone.HEIGHT; h++) {
                w.set(onFace(face, a, MazeData.WALL_BASE_Y + h, 0), MazeStone.gladeWall(face, a, h));
            }
            if (a <= MazeData.gladeMinBlock() || a >= MazeData.gladeMaxBlock()) {
                continue;
            }
            int deep = MazeStone.buttress(face, a, 0);
            for (int out = 1; out <= deep; out++) {
                for (int h = 0; h < MazeStone.HEIGHT; h++) {
                    if (MazeStone.buttress(face, a, h) >= out) {
                        w.set(onFace(face, a, MazeData.WALL_BASE_Y + h, -out), MazeStone.buttressStone(face, a, h));
                    }
                }
            }
            if (deep == 0) {
                MazeDressing.gladeIvy(w, face, a, outward);
            }
        }
        if (from <= door && to >= door + MazeData.CELL) {
            doorway(level, w, face, outward);
        }
    }

    /** How high up the beam over a doorway is, and how low its lamps hang. */
    private static final int BEAM = 29;
    private static final int LAMP = 20;
    private static final String[] DOORS = {"NORTH DOOR", "EAST DOOR", "SOUTH DOOR", "WEST DOOR"};

    /**
     * What makes a doorway something you can find from the far side of the Glade:
     * a beam across it, two lamps on long chains, and a sign that says what is
     * out there.
     */
    private static void doorway(ServerLevel level, Bulk.Writer w, int face, Direction outward) {
        int door = doorAlong(face);
        for (int lane = MazeData.CORRIDOR_MIN; lane <= MazeData.CORRIDOR_MAX; lane++) {
            for (int h = BEAM; h < BEAM + 3; h++) {
                w.set(onFace(face, door + lane, MazeData.WALL_BASE_Y + h, -1), h == BEAM + 1
                        ? Blocks.WAXED_WEATHERED_CUT_COPPER.defaultBlockState()
                        : Blocks.POLISHED_DEEPSLATE.defaultBlockState());
            }
            if (lane == MazeData.CORRIDOR_MIN || lane == MazeData.CORRIDOR_MAX) {
                for (int h = LAMP + 1; h < BEAM; h++) {
                    w.set(onFace(face, door + lane, MazeData.WALL_BASE_Y + h, -1), Deco.chain(Direction.Axis.Y));
                }
                w.set(onFace(face, door + lane, MazeData.WALL_BASE_Y + LAMP, -1), Deco.hangingLantern(false));
            }
        }
        int[] beyond = MazePlan.servedBy(face);
        for (int side : new int[]{0, MazeData.CELL - 1}) {
            for (int h = 0; h < 3; h++) {
                w.set(onFace(face, door + side, MazeData.WALL_BASE_Y + h, -3), AIR);
            }
            MazeSigns.wall(level, onFace(face, door + side, MazeData.WALL_BASE_Y + 1, -3), outward.getOpposite(),
                    Blocks.DARK_OAK_WALL_SIGN, true,
                    "§f§l" + DOORS[face], MazePlan.coloured(beyond[0]), MazePlan.coloured(beyond[1]), "§7shuts at dusk");
        }
    }

    /** A buttress of the Glade's wall, or what is hung over a door. Inside the clearing, and still not yours to take down. */
    static boolean isButtress(BlockPos at) {
        int h = at.getY() - MazeData.WALL_BASE_Y;
        if (h < 0 || h >= MazeStone.HEIGHT) {
            return false;
        }
        for (int face = 0; face < 4; face++) {
            int in = Math.abs((face % 2 == 0 ? at.getZ() : at.getX()) - faceLine(face));
            int along = face % 2 == 0 ? at.getX() : at.getZ();
            if (in >= 1 && in <= MazeStone.buttress(face, along, h)) {
                return true;
            }
            int off = along - doorAlong(face);
            if (off >= 0 && off < MazeData.CELL
                    && (in == 1 && h >= LAMP && h < BEAM + 3 || in == 3 && h == 1)) {
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------
    // Three shelters, deep in the corridors
    // ------------------------------------------------------------------

    private static List<int[]> ruinCells;

    /**
     * Where the three shelters are: blind corners, far from each other, that no
     * moving wall touches. Off the way to anywhere, so nothing stood in one can
     * ever be in the way.
     */
    public static List<int[]> ruinCells() {
        if (ruinCells != null) {
            return ruinCells;
        }
        MazeData.load();
        List<int[]> out = new ArrayList<>();
        for (int i = 0; out.size() < 3 && i < 20000; i++) {
            int h = Deco.hash(0x201E, i, 0x5EED, 7) & 0x7FFFFFFF;
            int cx = 4 + h % (MazeData.GRID - 8);
            int cz = 4 + (h >> 8) % (MazeData.GRID - 8);
            if (!MazePlan.walkable(cx, cz) || MazePlan.roadAt(cx, cz) != 0 || MazePlan.courtAt(cx, cz) >= 0
                    || GrieverHoles.isHole(cx, cz)
                    || Math.max(Math.abs(cx - 47), Math.abs(cz - 47)) < 18) {
                continue;
            }
            int ways = 0;
            boolean moves = false;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                int nx = cx + d.getStepX();
                int nz = cz + d.getStepZ();
                ways += MazeData.isOpen(cx, cz, nx, nz, null) ? 1 : 0;
                moves |= MazeData.toggleBetween(cx, cz, nx, nz) != null;
            }
            boolean crowded = false;
            for (int[] have : out) {
                crowded |= Math.abs(have[0] - cx) + Math.abs(have[1] - cz) < 40;
            }
            if (ways == 1 && !moves && !crowded) {
                out.add(new int[]{cx, cz});
            }
        }
        ruinCells = List.copyOf(out);
        return ruinCells;
    }

    static boolean isRuin(int cx, int cz) {
        for (int[] c : ruinCells()) {
            if (c[0] == cx && c[1] == cz) {
                return true;
            }
        }
        return false;
    }

    /**
     * Somebody sheltered out here once: a tarpaulin of old timber across the end
     * of a blind corner, a fire that has not gone out, and what they left.
     */
    private static void ruins(ServerLevel level) {
        for (int[] cell : ruinCells()) {
            Direction mouth = Direction.NORTH;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                if (MazeData.isOpen(cell[0], cell[1], cell[0] + d.getStepX(), cell[1] + d.getStepZ(), null)) {
                    mouth = d;
                }
            }
            Direction back = mouth.getOpposite();
            Direction side = back.getClockWise();
            // The far left corner of the corridor, looking in; everything else is
            // measured from it.
            int bx = cell[0] * MazeData.CELL;
            int bz = cell[1] * MazeData.CELL;
            BlockPos corner = new BlockPos(
                    bx + pick(back.getStepX(), -side.getStepX()),
                    MazeData.FLOOR_Y,
                    bz + pick(back.getStepZ(), -side.getStepZ()));
            RandomSource rng = RandomSource.create(0x201E ^ ((long) cell[0] << 16 | cell[1]));

            for (int a = 0; a < 4; a++) {
                for (int in = 0; in < 4; in++) {
                    BlockPos at = corner.relative(side, a).relative(mouth, in);
                    for (int dy = 1; dy <= 6; dy++) {
                        level.setBlock(at.above(dy), AIR, 2);
                    }
                    if (rng.nextInt(3) != 0) {
                        level.setBlock(at, (rng.nextBoolean() ? Blocks.MOSSY_COBBLESTONE
                                : Blocks.CRACKED_STONE_BRICKS).defaultBlockState(), 2);
                    }
                }
            }
            // Two posts and a beam, and a roof of planks from the beam to the wall.
            for (int a : new int[]{0, 3}) {
                for (int dy = 1; dy <= 3; dy++) {
                    level.setBlock(corner.relative(side, a).relative(mouth, 1).above(dy),
                            MazeStone.upright(Blocks.STRIPPED_SPRUCE_LOG), 2);
                }
            }
            for (int a = 0; a < 4; a++) {
                BlockPos at = corner.relative(side, a);
                level.setBlock(at.relative(mouth, 1).above(4),
                        MazeStone.lying(Blocks.STRIPPED_SPRUCE_LOG, side.getAxis()), 2);
                level.setBlock(at.above(4), Blocks.SPRUCE_PLANKS.defaultBlockState(), 2);
            }
            BlockPos lamp = corner.relative(side, 2).relative(mouth, 1).above(3);
            level.setBlock(lamp, Blocks.LANTERN.defaultBlockState()
                    .setValue(BlockStateProperties.HANGING, true), 2);
            level.setBlock(corner.above(3), Blocks.COBWEB.defaultBlockState(), 2);
            level.setBlock(corner.relative(side, 3).above(1), Blocks.HAY_BLOCK.defaultBlockState(), 2);
            level.setBlock(corner.relative(side, 2).above(1), Blocks.HAY_BLOCK.defaultBlockState(), 2);
            level.setBlock(corner.relative(mouth, 3).above(1), Blocks.CAMPFIRE.defaultBlockState(), 2);
            BlockPos barrel = corner.above(1);
            level.setBlock(barrel, Blocks.BARREL.defaultBlockState()
                    .setValue(BlockStateProperties.FACING, Direction.UP), 2);
            if (level.getBlockEntity(barrel) instanceof Container box) {
                box.clearContent();
                box.setItem(10, new ItemStack(Items.BREAD, 3 + rng.nextInt(3)));
                box.setItem(12, new ItemStack(Items.TORCH, 6 + rng.nextInt(5)));
                box.setItem(14, new ItemStack(Items.STRING, 2 + rng.nextInt(3)));
                box.setItem(16, new ItemStack(Items.ARROW, 8 + rng.nextInt(9)));
            }
        }
    }

    private static int pick(int a, int b) {
        return a + b > 0 ? MazeData.CORRIDOR_MAX : MazeData.CORRIDOR_MIN;
    }

    /** "3,92>4,92" into {3, 92, 4, 92}, or null if it will not parse. */
    static int[] parseEdge(String edge) {
        int arrow = edge.indexOf('>');
        if (arrow < 0) {
            return null;
        }
        String[] a = edge.substring(0, arrow).split(",");
        String[] b = edge.substring(arrow + 1).split(",");
        if (a.length != 2 || b.length != 2) {
            return null;
        }
        try {
            return new int[]{Integer.parseInt(a[0].trim()), Integer.parseInt(a[1].trim()),
                    Integer.parseInt(b[0].trim()), Integer.parseInt(b[1].trim())};
        } catch (NumberFormatException e) {
            return null;
        }
    }
}

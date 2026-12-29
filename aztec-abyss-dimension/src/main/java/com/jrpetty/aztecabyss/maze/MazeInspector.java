package com.jrpetty.aztecabyss.maze;

import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Walks the finished maze looking for anything that is not right.
 *
 * <p>The builders put down millions of blocks by writing them straight into the
 * world, with none of the checks a player's hand goes through. That is the only
 * way to do it in a reasonable time, and it means the game will happily leave a
 * lantern hanging in the air, a fence that does not join on to the next one, or a
 * flower growing out of stone, until something nudges it and it pops off as an
 * item.
 *
 * <p>So the last thing every build does is {@link #settleChunk settle}: each
 * block that cares about its neighbours is asked, with the game's own rules,
 * whether it can be there and what shape it ought to be. It is given that shape,
 * or it is taken out.
 *
 * <p>{@link Survey} is the same question asked again afterwards with nothing
 * allowed to be wrong, plus the ones only a map can answer: is anything floating,
 * and can you walk to all of it. The test run fails on any answer but none.
 */
public final class MazeInspector {

    private static final Logger LOG = LogUtils.getLogger();
    private static final int FIRST = Math.floorDiv(-PortalAnnex.REACH, 16);
    private static final int LAST = Math.floorDiv(MazeData.SPAN - 1 + PortalAnnex.REACH, 16);
    private static final int ACROSS = LAST - FIRST + 1;
    /** How many chunks there are to go through. */
    public static final int CHUNKS = ACROSS * ACROSS;

    private static final int FLOOR = MazeData.FLOOR_Y;

    private static final Map<Block, Boolean> TOUCHY = new IdentityHashMap<>();
    private static int reshaped;
    private static int relit;
    private static final Map<String, Integer> REMOVED = new LinkedHashMap<>();

    private MazeInspector() {
    }

    /** Whether this is a block with an opinion about what is next to it. */
    private static boolean touchy(BlockState state) {
        return TOUCHY.computeIfAbsent(state.getBlock(), b ->
                // Crops want light as well as soil, and the light of a place this
                // new has not been worked out yet.
                b instanceof BushBlock && !(b instanceof CropBlock) && !(b instanceof MushroomBlock)
                        || b instanceof VineBlock || b instanceof MultifaceBlock || b instanceof GrowingPlantBlock
                        || b instanceof CarpetBlock || b instanceof SnowLayerBlock || b instanceof BaseTorchBlock
                        || b instanceof LanternBlock || b instanceof LadderBlock || b instanceof SignBlock
                        || b instanceof CrossCollisionBlock || b instanceof WallBlock || b instanceof StairBlock
                        || b instanceof FenceGateBlock || b instanceof BedBlock || b instanceof CandleBlock
                        || b instanceof SporeBlossomBlock || b instanceof AmethystClusterBlock
                        || b instanceof SugarCaneBlock || b instanceof BellBlock || b instanceof CampfireBlock
                        || b instanceof FaceAttachedHorizontalDirectionalBlock || b instanceof DoorBlock
                        || b instanceof BasePressurePlateBlock || b instanceof PointedDripstoneBlock);
    }

    private static boolean wanted(int cx, int cz) {
        int side = MazeData.SPAN / 16;
        return cx >= 0 && cz >= 0 && cx < side && cz < side || PortalAnnex.touchesChunk(cx, cz);
    }

    /** What this block should be, given what is round it: itself, itself in another shape, or nothing. */
    private static BlockState shouldBe(ServerLevel level, BlockPos at, BlockState state) {
        return state.canSurvive(level, at)
                ? Block.updateFromNeighbourShapes(state, level, at)
                : Blocks.AIR.defaultBlockState();
    }

    // ------------------------------------------------------------------
    // Settling
    // ------------------------------------------------------------------

    /** Puts one chunk right. */
    static void settleChunk(ServerLevel level, int index) {
        int cx = FIRST + index % ACROSS;
        int cz = FIRST + index / ACROSS;
        if (!wanted(cx, cz)) {
            return;
        }
        LevelChunk chunk = level.getChunk(cx, cz);
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        // Down and then up, because what hangs comes away from the bottom and what
        // stands comes away from the top. Again if anything moved.
        for (int pass = 0; pass < 6; pass++) {
            boolean moved = false;
            for (int i = 0; i < chunk.getSectionsCount(); i++) {
                int s = pass % 2 == 0 ? chunk.getSectionsCount() - 1 - i : i;
                LevelChunkSection section = chunk.getSection(s);
                if (section.hasOnlyAir() || !section.maybeHas(MazeInspector::touchy)) {
                    continue;
                }
                int base = level.getMinBuildHeight() + s * 16;
                for (int j = 0; j < 16; j++) {
                    int y = pass % 2 == 0 ? 15 - j : j;
                    for (int xz = 0; xz < 256; xz++) {
                        BlockState state = section.getBlockState(xz & 15, y, xz >> 4);
                        if (state.isAir() || !touchy(state)) {
                            continue;
                        }
                        at.set(cx * 16 + (xz & 15), base + y, cz * 16 + (xz >> 4));
                        BlockState now = shouldBe(level, at, state);
                        if (now == state) {
                            continue;
                        }
                        moved = true;
                        if (now.isAir()) {
                            REMOVED.merge(state.getBlock().getDescriptionId() + " at " + at.toShortString(),
                                    1, Integer::sum);
                        } else {
                            reshaped++;
                        }
                        level.setBlock(at.immutable(), now, 2 | 16);
                    }
                }
            }
            if (!moved) {
                break;
            }
        }
    }

    /** Says what settling did, once it is done. */
    static void settled() {
        LOG.info("Maze settled: {} blocks joined up, {} lit again, {} taken out{}", reshaped, relit, REMOVED.size(),
                REMOVED.isEmpty() ? "" : " - " + REMOVED.keySet().stream().limit(12).toList());
        reshaped = 0;
        relit = 0;
        REMOVED.clear();
    }

    // ------------------------------------------------------------------
    // The survey
    // ------------------------------------------------------------------

    /**
     * One full inspection. Takes a while, so it goes a few chunks at a time.
     */
    public static final class Survey {

        private static final int LOW = MazeBuilder.BED_Y;
        private static final int TALL = MazeData.WALL_TOP_Y - LOW + 1;
        private static final int X0 = FIRST * 16;
        private static final int WIDE = ACROSS * 16;

        private final ServerLevel level;
        private final List<String> faults = new ArrayList<>();
        private int faultCount;
        private int next;
        private long looked;
        private final BitSet solid = new BitSet(WIDE * WIDE * TALL);
        private final BitSet leafy = new BitSet(WIDE * WIDE * TALL);

        public Survey(ServerLevel level) {
            this.level = level;
        }

        private void fault(String what, BlockPos at) {
            faultCount++;
            if (faults.size() < 60) {
                faults.add(what + " at " + at.toShortString());
            }
        }

        public List<String> faults() {
            return faults;
        }

        public int faultCount() {
            return faultCount;
        }

        public long looked() {
            return looked;
        }

        /** Does a little more. True once every chunk has been seen and the map checked. */
        public boolean step(int chunks) {
            for (int i = 0; i < chunks && next < CHUNKS; i++) {
                chunk(next++);
            }
            if (next < CHUNKS) {
                return false;
            }
            if (next == CHUNKS) {
                next++;
                floating();
            }
            return true;
        }

        private static int id(int x, int y, int z) {
            return ((z - X0) * WIDE + (x - X0)) * TALL + (y - LOW);
        }

        private void chunk(int index) {
            int cx = FIRST + index % ACROSS;
            int cz = FIRST + index / ACROSS;
            if (!wanted(cx, cz)) {
                return;
            }
            LevelChunk chunk = level.getChunk(cx, cz);
            BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
            for (int x = cx * 16; x < cx * 16 + 16; x++) {
                for (int z = cz * 16; z < cz * 16 + 16; z++) {
                    for (int y = LOW; y <= MazeData.WALL_TOP_Y; y++) {
                        at.set(x, y, z);
                        BlockState state = chunk.getBlockState(at);
                        if (state.isAir()) {
                            continue;
                        }
                        looked++;
                        if (!state.is(Blocks.BARRIER)) {
                            solid.set(id(x, y, z));
                            if (state.is(BlockTags.LEAVES)) {
                                leafy.set(id(x, y, z));
                            }
                        }
                        if (touchy(state)) {
                            BlockState now = shouldBe(level, at, state);
                            if (now.isAir()) {
                                fault("nothing holds up " + state, at);
                            } else if (now != state) {
                                fault("wrong shape: " + state + ", should be " + now, at);
                            }
                        } else if (state.getBlock() instanceof FallingBlock
                                && FallingBlock.isFree(level.getBlockState(at.below()))) {
                            fault("about to fall: " + state, at);
                        } else if (state.getBlock() instanceof CropBlock
                                && !level.getBlockState(at.below()).is(Blocks.FARMLAND)) {
                            fault("crop off its field: " + state, at);
                        } else if (state.getBlock() instanceof ChestBlock
                                && level.getBlockState(at.above()).isRedstoneConductor(level, at.above())) {
                            fault("chest that will not open", at);
                        }
                    }
                }
            }
        }

        /**
         * Everything that can be reached from the ground, a face at a time. What
         * is left over is hanging in the air, or looks it: two blocks that only
         * meet at a corner have daylight between them from everywhere but head on.
         * Leaves are let off, because a ragged edge is what leaves have.
         */
        private void floating() {
            BitSet left = (BitSet) solid.clone();
            int[] queue = new int[1 << 20];
            int size = 0;
            for (int column = 0; column < WIDE * WIDE; column++) {
                for (int y : new int[]{LOW, FLOOR}) {
                    int i = column * TALL + (y - LOW);
                    if (left.get(i)) {
                        left.clear(i);
                        if (size == queue.length) {
                            queue = java.util.Arrays.copyOf(queue, size * 2);
                        }
                        queue[size++] = i;
                    }
                }
            }
            while (true) {
                while (size > 0) {
                    int i = queue[--size];
                    int y = i % TALL;
                    int column = i / TALL;
                    int x = column % WIDE;
                    int z = column / WIDE;
                    for (int dx = x > 0 ? -1 : 0; dx <= (x < WIDE - 1 ? 1 : 0); dx++) {
                        for (int dz = z > 0 ? -1 : 0; dz <= (z < WIDE - 1 ? 1 : 0); dz++) {
                            for (int dy = y > 0 ? -1 : 0; dy <= (y < TALL - 1 ? 1 : 0); dy++) {
                                int n = ((z + dz) * WIDE + x + dx) * TALL + y + dy;
                                if (left.get(n) && (Math.abs(dx) + Math.abs(dy) + Math.abs(dz) == 1
                                        || leafy.get(n))) {
                                    left.clear(n);
                                    if (size == queue.length) {
                                        queue = java.util.Arrays.copyOf(queue, size * 2);
                                    }
                                    queue[size++] = n;
                                }
                            }
                        }
                    }
                }
                int adrift = left.nextSetBit(0);
                if (adrift < 0) {
                    return;
                }
                int column = adrift / TALL;
                BlockPos at = new BlockPos(X0 + column % WIDE, LOW + adrift % TALL, X0 + column / WIDE);
                fault("floating: " + level.getBlockState(at), at);
                // Take the whole of it out in one go, so one island is one fault.
                left.clear(adrift);
                queue[size++] = adrift;
            }
        }
    }

    // ------------------------------------------------------------------
    // Can you walk it
    // ------------------------------------------------------------------

    /** How much of a block gets in the way of somebody walking: its height, 0 to 1 or more. */
    private static double bulk(ServerLevel level, BlockPos at) {
        BlockState state = level.getBlockState(at);
        if (state.isAir()) {
            return 0.0;
        }
        VoxelShape shape = state.getCollisionShape(level, at);
        return shape.isEmpty() ? 0.0 : shape.max(Direction.Axis.Y);
    }

    /**
     * Everywhere with nothing between it and the sky that is not in full light.
     *
     * <p>The walls move fourteen thousand blocks at a time and the light follows
     * when it can. Somewhere it never caught up is a black patch on a sunlit
     * wall. Works on either side: the server's idea of the light, or a client's.
     *
     * @return one line for each chunk with any in it; empty if the light is right
     */
    public static List<String> dark(Level level, int minX, int minZ, int maxX, int maxZ) {
        Map<Long, int[]> bad = new LinkedHashMap<>();
        underSky(level, minX, minZ, maxX, maxZ, at -> {
            int light = level.getBrightness(LightLayer.SKY, at);
            int[] seen = bad.computeIfAbsent(ChunkPos.asLong(at), k -> new int[]{0, 15, 0, 0, 0});
            seen[0]++;
            if (light < seen[1]) {
                seen[1] = light;
                seen[2] = at.getX();
                seen[3] = at.getY();
                seen[4] = at.getZ();
            }
        });
        List<String> out = new ArrayList<>();
        bad.values().forEach(s -> out.add("dark: " + s[0] + " blocks under open sky, down to " + s[1] + " at "
                + s[2] + ", " + s[3] + ", " + s[4]));
        return out;
    }

    /** Every block with nothing over it that is not fully lit. */
    private static void underSky(Level level, int minX, int minZ, int maxX, int maxZ, Consumer<BlockPos> dark) {
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                if (!level.hasChunk(x >> 4, z >> 4)) {
                    continue;
                }
                for (int y = level.getMaxBuildHeight() - 1; y > FLOOR; y--) {
                    BlockState state = level.getBlockState(at.set(x, y, z));
                    if (!state.isAir() && (state.getLightBlock(level, at) > 0 || state.useShapeForLightOcclusion())) {
                        break;
                    }
                    if (level.getBrightness(LightLayer.SKY, at) < 15) {
                        dark.accept(at);
                    }
                }
            }
        }
    }

    /**
     * Has the light worked out again wherever it was left wrong.
     *
     * <p>Millions of blocks go in faster than the light engine was written to
     * expect, and now and then it drops one. Asking about that one again is
     * enough.
     */
    static void relight(ServerLevel level, int index) {
        int cx = FIRST + index % ACROSS;
        int cz = FIRST + index / ACROSS;
        if (!wanted(cx, cz)) {
            return;
        }
        level.getChunk(cx, cz);
        underSky(level, cx << 4, cz << 4, (cx << 4) + 15, (cz << 4) + 15, at -> {
            relit++;
            level.getChunkSource().getLightEngine().checkBlock(at.immutable());
        });
    }

    /** The whole maze, as the server has it. */
    public static List<String> dark(ServerLevel level) {
        for (int cx = 0; cx <= MazeData.SPAN - 1 >> 4; cx++) {
            for (int cz = 0; cz <= MazeData.SPAN - 1 >> 4; cz++) {
                level.getChunk(cx, cz);
            }
        }
        return dark(level, 0, 0, MazeData.SPAN - 1, MazeData.SPAN - 1);
    }

    /** Whether somebody can stand on the maze floor in this column. */
    private static boolean standable(ServerLevel level, BlockPos.MutableBlockPos at, int x, int z) {
        at.set(x, FLOOR, z);
        BlockState floor = level.getBlockState(at);
        if (floor.getCollisionShape(level, at).isEmpty() && floor.getFluidState().isEmpty()) {
            return false;
        }
        return bulk(level, at.set(x, FLOOR + 1, z)) <= 0.6 && bulk(level, at.set(x, FLOOR + 2, z)) <= 0.0;
    }

    /**
     * Walks out of all four doors, block by block, with the walls as they stand
     * now, and reports whatever could not be got to.
     *
     * <p>At night the doors are shut, so it is walked from where somebody would be
     * who had been left outside them, and what is reported is the other thing:
     * that you can get back in.
     *
     * @return what is wrong; empty if a runner can reach every cell of the maze
     *         and the portal at the end of today's exit
     */
    public static List<String> walk(ServerLevel level, MazeData.Layout layout) {
        List<String> out = new ArrayList<>();
        int off = PortalAnnex.REACH;
        int wide = MazeData.SPAN + off * 2;
        BitSet seen = new BitSet(wide * wide);
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        java.util.ArrayDeque<int[]> queue = new java.util.ArrayDeque<>();
        // Only the middle of the Glade is a start: getting out through a door is
        // part of what is being tested.
        boolean shut = !MazeRuntime.doorsOpen();
        int[] home = {MazeData.SPAWN_X + 5, MazeData.SPAWN_Z + 1};
        if (shut) {
            for (int[] cell : new int[][]{{0, -1}, {1, 0}, {0, 1}, {-1, 0}}) {
                int[] door = MazeBuilder.DOOR_CELLS[queue.size()];
                BlockPos step = MazePlan.middle(door[0] + cell[0], door[1] + cell[1]);
                queue.add(new int[]{step.getX(), step.getZ()});
            }
        } else {
            queue.add(home);
        }
        for (int[] from : queue) {
            seen.set((from[1] + off) * wide + from[0] + off);
        }
        while (!queue.isEmpty()) {
            int[] c = queue.poll();
            for (Direction d : Direction.Plane.HORIZONTAL) {
                int x = c[0] + d.getStepX();
                int z = c[1] + d.getStepZ();
                if (x < -off || z < -off || x >= MazeData.SPAN + off || z >= MazeData.SPAN + off) {
                    continue;
                }
                int i = (z + off) * wide + x + off;
                if (seen.get(i)) {
                    continue;
                }
                seen.set(i);
                if (standable(level, at, x, z)) {
                    queue.add(new int[]{x, z});
                } else {
                    seen.clear(i);
                }
            }
        }
        if (shut && seen.get((home[1] + off) * wide + home[0] + off)) {
            out.add(layout.name() + ": the doors are shut and the Glade can be walked into");
        }
        for (int section = 0; section < MazePlan.SECTIONS; section++) {
            court(level, section, layout, out);
        }
        int missed = 0;
        for (int cx = 0; cx < MazeData.GRID; cx++) {
            for (int cz = 0; cz < MazeData.GRID; cz++) {
                if (!MazePlan.walkable(cx, cz) && !DeadGlade.coversCell(cx, cz) || shut && isDoor(cx, cz)) {
                    continue;
                }
                int in = MazePlan.courtAt(cx, cz);
                boolean got = false;
                for (int lx = 1; lx <= 4 && !got; lx++) {
                    for (int lz = 1; lz <= 4 && !got; lz++) {
                        got = seen.get((cz * MazeData.CELL + lz + off) * wide + cx * MazeData.CELL + lx + off);
                    }
                }
                // The middle of a court is where the landmark is.
                boolean landmark = in >= 0 && MazePlan.court(in)[0] == cx && MazePlan.court(in)[1] == cz;
                if (!got && !landmark && missed++ < 10) {
                    out.add(layout.name() + ": cannot walk to cell " + cx + "," + cz);
                }
                // A gap a runner fits through sideways is a gap a Griever does not
                // fit through at all.
                for (int k = 0; k < 2 && MazePlan.walkable(cx, cz); k++) {
                    int nx = cx + (k == 0 ? 1 : 0);
                    int nz = cz + (k == 0 ? 0 : 1);
                    if (!MazePlan.walkable(nx, nz) || !MazeData.isOpen(cx, cz, nx, nz, layout)
                            || in >= 0 && MazePlan.courtAt(nx, nz) == in || shut && isDoor(nx, nz)) {
                        continue;
                    }
                    int lanes = 0;
                    for (int a = 1; a <= 4; a++) {
                        int x = k == 0 ? nx * MazeData.CELL : cx * MazeData.CELL + a;
                        int z = k == 0 ? cz * MazeData.CELL + a : nz * MazeData.CELL;
                        lanes += standable(level, at, x, z)
                                && standable(level, at, k == 0 ? x - 1 : x, k == 0 ? z : z - 1) ? 1 : 0;
                    }
                    if (lanes < 4) {
                        out.add(layout.name() + ": only " + lanes + " lanes from " + cx + "," + cz
                                + " to " + nx + "," + nz);
                    }
                }
            }
        }
        if (missed > 10) {
            out.add(layout.name() + ": and " + (missed - 10) + " more cells");
        }
        for (String id : PortalAnnex.EXIT_IDS) {
            MazeData.Exit ex = MazeData.exit(id);
            BlockPos portal = PortalAnnex.portalPos(ex);
            boolean got = seen.get((portal.getZ() + off) * wide + portal.getX() + off);
            boolean live = id.equals(layout.exit());
            if (got != live) {
                out.add(layout.name() + ": " + id + (live ? " is today's way out and cannot be reached"
                        : " is meant to be sealed and is not"));
            }
        }
        return out;
    }

    private static boolean isDoor(int cx, int cz) {
        for (int[] door : MazeBuilder.DOOR_CELLS) {
            if (door[0] == cx && door[1] == cz) {
                return true;
            }
        }
        return false;
    }

    /** As much floor as a Griever stands on, and as much room as it has over it. */
    private static final int BODY = 4;

    /** Whether something that size fits with its corner here. */
    private static boolean fits(ServerLevel level, BlockPos.MutableBlockPos at, int x, int z) {
        for (int dx = 0; dx < BODY; dx++) {
            for (int dz = 0; dz < BODY; dz++) {
                if (!standable(level, at, x + dx, z + dz)
                        || bulk(level, at.set(x + dx, FLOOR + 3, z + dz)) > 0.0) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * Sends something the size of a Griever in at every way into a court and sees
     * that it can come out of every other.
     */
    private static void court(ServerLevel level, int section, MazeData.Layout layout, List<String> out) {
        int[] c = MazePlan.court(section);
        int x0 = (c[0] - 1) * MazeData.CELL;
        int z0 = (c[1] - 1) * MazeData.CELL;
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        List<int[]> gaps = new ArrayList<>();
        for (int i = -1; i <= 1; i++) {
            for (Direction d : Direction.Plane.HORIZONTAL) {
                int cx = c[0] + (d.getAxis() == Direction.Axis.X ? d.getStepX() : i);
                int cz = c[1] + (d.getAxis() == Direction.Axis.Z ? d.getStepZ() : i);
                if (MazePlan.walkable(cx + d.getStepX(), cz + d.getStepZ())
                        && MazeData.isOpen(cx, cz, cx + d.getStepX(), cz + d.getStepZ(), layout)) {
                    // Standing in the gap itself, half in and half out.
                    gaps.add(new int[]{cx * MazeData.CELL + 1 + d.getStepX() * 3, cz * MazeData.CELL + 1 + d.getStepZ() * 3});
                }
            }
        }
        if (gaps.isEmpty()) {
            out.add(layout.name() + ": there is no way into " + MazePlan.name(section) + "'s court");
            return;
        }
        int span = MazeData.CELL * 3 + 12;
        BitSet been = new BitSet(span * span);
        java.util.ArrayDeque<int[]> queue = new java.util.ArrayDeque<>();
        queue.add(gaps.get(0));
        been.set((gaps.get(0)[1] - z0 + 6) * span + gaps.get(0)[0] - x0 + 6);
        while (!queue.isEmpty()) {
            int[] b = queue.poll();
            for (Direction d : Direction.Plane.HORIZONTAL) {
                int lx = b[0] + d.getStepX() - x0;
                int lz = b[1] + d.getStepZ() - z0;
                int i = (lz + 6) * span + lx + 6;
                if (lx < -2 || lz < -2 || lx > MazeData.CELL * 3 - 2 || lz > MazeData.CELL * 3 - 2 || been.get(i)
                        || !fits(level, at, x0 + lx, z0 + lz)) {
                    continue;
                }
                been.set(i);
                queue.add(new int[]{x0 + lx, z0 + lz});
            }
        }
        for (int[] g : gaps) {
            if (!been.get((g[1] - z0 + 6) * span + g[0] - x0 + 6)) {
                out.add(layout.name() + ": a Griever cannot get through " + MazePlan.name(section) + "'s court between "
                        + gaps.get(0)[0] + "," + gaps.get(0)[1] + " and " + g[0] + "," + g[1]);
            }
        }
    }
}

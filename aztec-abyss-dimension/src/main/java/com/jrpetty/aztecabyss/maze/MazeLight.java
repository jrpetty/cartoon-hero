package com.jrpetty.aztecabyss.maze;

import com.jrpetty.aztecabyss.worldgen.Bulk;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Whether the light is right, and putting it right where it is not.
 *
 * <p>The game works light out on a thread of its own, after the blocks have gone
 * in, and a chunk that is put away before its turn comes keeps whatever light it
 * had. Building the maze and moving its walls does that to chunks by the hundred.
 * What is left behind is a patch of pitch black in the middle of a sunny lawn, in
 * a different place in every world.
 *
 * <p>The rule light follows is short: a block has the light it gives off, or the
 * most that any of its six neighbours can pass on, whichever is more. If that
 * holds for every block then all of the light is right, so that is what is
 * checked. Where it does not hold, asking the game about that one block again is
 * enough, and it spreads from there.
 */
public final class MazeLight {

    private static final int W = 18;
    private static final Direction[] ROUND = Direction.values();

    /** Somewhere the light is not what it should be. The position is reused: copy it to keep it. */
    @FunctionalInterface
    public interface Fault {
        void at(BlockPos pos, LightLayer layer, int is, int shouldBe);
    }

    private final Level level;
    private final int low;
    private final int tall;
    private final BlockState[] state;
    private final byte[] sky;
    private final byte[] lamp;
    private final BlockPos.MutableBlockPos here = new BlockPos.MutableBlockPos();
    private final BlockPos.MutableBlockPos next = new BlockPos.MutableBlockPos();

    /** Works on either side: with the server's idea of the light, or a client's. */
    public MazeLight(Level level) {
        this.level = level;
        // One under the lowest thing there is. That row is read, for what it does
        // to the one over it, and not judged.
        this.low = MazeBuilder.BED_Y - 1;
        this.tall = level.getMaxBuildHeight() - low;
        this.state = new BlockState[W * W * tall];
        this.sky = new byte[W * W * tall];
        this.lamp = new byte[W * W * tall];
    }

    private int id(int x, int y, int z) {
        return ((x + 1) * W + z + 1) * tall + y;
    }

    /** Whether this chunk and the four beside it are there to be looked at. */
    private boolean loaded(int cx, int cz) {
        return level.hasChunk(cx, cz) && level.hasChunk(cx - 1, cz) && level.hasChunk(cx + 1, cz)
                && level.hasChunk(cx, cz - 1) && level.hasChunk(cx, cz + 1);
    }

    /** Checks every block of one chunk, and one block of each chunk beside it. They have to be loaded. */
    private void check(int cx, int cz, Fault out) {
        int ox = cx << 4;
        int oz = cz << 4;
        read(level.getChunk(cx, cz), ox, oz, 0, 15, 0, 15);
        read(level.getChunk(cx - 1, cz), ox, oz, -1, -1, 0, 15);
        read(level.getChunk(cx + 1, cz), ox, oz, 16, 16, 0, 15);
        read(level.getChunk(cx, cz - 1), ox, oz, 0, 15, -1, -1);
        read(level.getChunk(cx, cz + 1), ox, oz, 0, 15, 16, 16);
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                column(ox, oz, x, z, out);
            }
        }
    }

    private void read(LevelChunk chunk, int ox, int oz, int x0, int x1, int z0, int z1) {
        var fromSky = level.getLightEngine().getLayerListener(LightLayer.SKY);
        var fromLamps = level.getLightEngine().getLayerListener(LightLayer.BLOCK);
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                int i = id(x, 0, z);
                for (int y = 0; y < tall; y++, i++) {
                    here.set(ox + x, low + y, oz + z);
                    state[i] = chunk.getBlockState(here);
                    sky[i] = (byte) fromSky.getLightValue(here);
                    lamp[i] = (byte) fromLamps.getLightValue(here);
                }
            }
        }
    }

    private void column(int ox, int oz, int x, int z, Fault out) {
        boolean open = true;
        BlockState over = Blocks.AIR.defaultBlockState();
        for (int y = tall - 1; y > 0; y--) {
            int i = id(x, y, z);
            BlockState block = state[i];
            here.set(ox + x, low + y, oz + z);
            int thick = block.getLightBlock(level, here);
            if (open) {
                next.set(ox + x, low + y + 1, oz + z);
                open = thick == 0 && !shut(over, next, block, here, Direction.DOWN);
            }
            over = block;
            int daylight = open ? 15 : 0;
            int lamplight = block.getLightEmission();
            int lost = Math.max(1, thick);
            if (lost < 15) {
                for (Direction d : ROUND) {
                    int ny = y + d.getStepY();
                    if (ny >= tall) {
                        continue;
                    }
                    int n = id(x + d.getStepX(), ny, z + d.getStepZ());
                    if (sky[n] - lost <= daylight && lamp[n] - lost <= lamplight) {
                        continue;
                    }
                    next.set(ox + x + d.getStepX(), low + ny, oz + z + d.getStepZ());
                    if (shut(state[n], next, block, here, d.getOpposite())) {
                        continue;
                    }
                    daylight = Math.max(daylight, sky[n] - lost);
                    lamplight = Math.max(lamplight, lamp[n] - lost);
                }
            }
            if (sky[i] != daylight) {
                out.at(here, LightLayer.SKY, sky[i], daylight);
            }
            if (lamp[i] != lamplight) {
                out.at(here, LightLayer.BLOCK, lamp[i], lamplight);
            }
        }
    }

    /** Whether the faces two blocks turn to each other leave no way through: a slab's flat side, the back of a stair. */
    private boolean shut(BlockState from, BlockPos fromAt, BlockState to, BlockPos toAt, Direction way) {
        VoxelShape a = face(from, fromAt, way);
        VoxelShape b = face(to, toAt, way.getOpposite());
        return !(a.isEmpty() && b.isEmpty()) && Shapes.faceShapeOccludes(a, b);
    }

    private VoxelShape face(BlockState block, BlockPos at, Direction side) {
        return block.canOcclude() && block.useShapeForLightOcclusion()
                ? block.getFaceOcclusionShape(level, at, side) : Shapes.empty();
    }

    /** What is wrong with the light in one chunk, in a line, or null if nothing is. */
    private String look(int cx, int cz) {
        int[] seen = {0, 0};
        String[] worst = {null};
        check(cx, cz, (at, layer, is, want) -> {
            seen[0]++;
            if (Math.abs(is - want) > seen[1]) {
                seen[1] = Math.abs(is - want);
                worst[0] = layer.name().toLowerCase(java.util.Locale.ROOT) + " light " + is + " where it should be "
                        + want + " at " + at.toShortString();
            }
        });
        return seen[0] == 0 ? null : "dark: " + seen[0] + " blocks, " + worst[0];
    }

    /** One line for each chunk near here that is lit wrongly, out of those that can be seen from this side. */
    public static List<String> near(Level level, BlockPos middle, int blocks) {
        MazeLight light = new MazeLight(level);
        List<String> out = new ArrayList<>();
        for (int cx = middle.getX() - blocks >> 4; cx <= middle.getX() + blocks >> 4; cx++) {
            for (int cz = middle.getZ() - blocks >> 4; cz <= middle.getZ() + blocks >> 4; cz++) {
                String wrong = light.loaded(cx, cz) ? light.look(cx, cz) : null;
                if (wrong != null) {
                    out.add(wrong);
                }
            }
        }
        return out;
    }

    // ------------------------------------------------------------------
    // Putting it right
    // ------------------------------------------------------------------

    private static MazeLight own;
    private static int mended;
    private static int turn;
    /** Chunks that were still wrong the last time the build looked at them. */
    private static final Set<Long> DOUBTFUL = new HashSet<>();

    private static MazeLight of(ServerLevel level) {
        if (own == null || own.level != level) {
            own = new MazeLight(level);
        }
        return own;
    }

    /** Has everything wrong in one chunk worked out again. The chunk is kept until it has been. */
    private int mend(ServerLevel at, int cx, int cz) {
        int[] wrong = {0};
        check(cx, cz, (pos, layer, is, want) -> {
            wrong[0]++;
            at.getChunkSource().getLightEngine().checkBlock(pos.immutable());
        });
        if (wrong[0] > 0) {
            Bulk.keep(at, cx, cz);
        }
        return wrong[0];
    }

    /**
     * The last stage of a build.
     *
     * @param pass 0 and 1 go over everything; after that, only what the one before was not happy with
     */
    static void mendChunk(ServerLevel level, int cx, int cz, int pass) {
        long id = ChunkPos.asLong(cx, cz);
        if (pass > 1 && !DOUBTFUL.contains(id)) {
            return;
        }
        int wrong = of(level).mend(level, cx, cz);
        mended += wrong;
        if (wrong > 0) {
            DOUBTFUL.add(id);
        } else {
            DOUBTFUL.remove(id);
        }
    }

    /** How many blocks the build had to have lit again, for the log. Starts the count over. */
    static int mended() {
        int n = mended;
        mended = 0;
        DOUBTFUL.clear();
        return n;
    }

    static void forget() {
        own = null;
        mended();
    }

    /** Chunk offsets out to six away, nearest first. */
    private static final List<int[]> ROUNDS = new ArrayList<>();

    static {
        for (int dx = -6; dx <= 6; dx++) {
            for (int dz = -6; dz <= 6; dz++) {
                ROUNDS.add(new int[]{dx, dz});
            }
        }
        ROUNDS.sort(java.util.Comparator.comparingInt(o -> o[0] * o[0] + o[1] * o[1]));
    }

    /**
     * Keeps an eye on the light round whoever is in here.
     *
     * <p>One chunk every fifth of a second, working outwards from each player in
     * turn. Walls move every night, and a hole in a wall is lit in a hurry.
     */
    static void patrol(ServerLevel level) {
        if (level.getGameTime() % 4L != 0L) {
            return;
        }
        List<ServerPlayer> all = level.players();
        ServerPlayer p = all.get(Math.floorMod(turn, all.size()));
        int[] o = ROUNDS.get(Math.floorMod(turn / all.size(), ROUNDS.size()));
        turn++;
        int cx = p.chunkPosition().x + o[0];
        int cz = p.chunkPosition().z + o[1];
        MazeLight light = of(level);
        if (light.loaded(cx, cz)) {
            light.mend(level, cx, cz);
        }
    }

    // ------------------------------------------------------------------
    // Being sure
    // ------------------------------------------------------------------

    /** Every chunk of the maze, a few at a time, with nothing put right: just what is wrong. */
    public static final class Sweep {

        private final ServerLevel level;
        private final MazeLight light;
        private final List<String> found = new ArrayList<>();
        private int next;
        private long nanos;

        public Sweep(ServerLevel level) {
            this.level = level;
            this.light = new MazeLight(level);
        }

        /** Does a little more. True once every chunk has been looked at. */
        public boolean step(int chunks) {
            long from = System.nanoTime();
            for (int i = 0; i < chunks && next < MazeInspector.CHUNKS; i++) {
                ChunkPos at = MazeInspector.chunkAt(next++);
                if (at == null) {
                    continue;
                }
                String wrong = light.look(at.x, at.z);
                if (wrong != null) {
                    found.add(wrong);
                    Bulk.keep(level, at.x, at.z);
                }
            }
            nanos += System.nanoTime() - from;
            return next >= MazeInspector.CHUNKS;
        }

        public List<String> found() {
            return found;
        }

        /** What looking at one chunk costs, in thousandths of a millisecond. */
        public long microsEach() {
            return nanos / 1000L / Math.max(1, next);
        }
    }
}

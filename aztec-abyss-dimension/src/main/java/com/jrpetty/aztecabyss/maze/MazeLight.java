package com.jrpetty.aztecabyss.maze;

import com.jrpetty.aztecabyss.worldgen.Bulk;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ClientboundLightUpdatePacket;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
        this.low = GrieverHoles.BOTTOM_Y - 1;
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
        return there(cx, cz) && there(cx - 1, cz) && there(cx + 1, cz) && there(cx, cz - 1) && there(cx, cz + 1);
    }

    /** Not {@code hasChunk}, which on a client says yes to everything. */
    private boolean there(int cx, int cz) {
        return level.getChunkSource().getChunkNow(cx, cz) != null;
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
        // There is a gap under the floor that nobody can get into or see. Round
        // the rim a little daylight finds its way in from the empty chunks outside,
        // and the game does not keep proper account of the light in those.
        int last = MazeData.SPAN - 1 >> 4;
        boolean rim = cx <= 0 || cz <= 0 || cx >= last || cz >= last;
        int lowest = rim ? MazeData.FLOOR_Y - low : 1;
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                column(ox, oz, x, z, lowest, out);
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

    private void column(int ox, int oz, int x, int z, int lowest, Fault out) {
        boolean open = true;
        BlockState over = Blocks.AIR.defaultBlockState();
        for (int y = tall - 1; y >= lowest; y--) {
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
    private int mend(int cx, int cz) {
        int[] wrong = {0};
        check(cx, cz, (pos, layer, is, want) -> {
            wrong[0]++;
            level.getLightEngine().checkBlock(pos.immutable());
        });
        if (wrong[0] > 0 && level instanceof ServerLevel server) {
            Bulk.keep(server, cx, cz);
        }
        return wrong[0];
    }

    /** How many steps the last stage of a build has. */
    static final int STEPS = 4 * MazeInspector.CHUNKS;
    /** How far in front chunks are sent for, so that their light has arrived by the time they are looked at. */
    private static final int AHEAD = 96;

    /**
     * The last stage of a build: twice over the light, to put it right and to see
     * that it is, and then twice more over anywhere that was not.
     *
     * @return the chunk looked at, or null if there was no need to
     */
    static ChunkPos mendStep(ServerLevel level, int step) {
        int pass = step / MazeInspector.CHUNKS;
        int index = step % MazeInspector.CHUNKS;
        for (int i = index == 0 ? 0 : AHEAD; i <= AHEAD && pass < 2; i++) {
            ChunkPos soon = index + i < MazeInspector.CHUNKS ? MazeInspector.chunkAt(index + i) : null;
            if (soon != null) {
                Bulk.keepRound(level, soon.x, soon.z);
            }
        }
        ChunkPos at = MazeInspector.chunkAt(index);
        if (at == null || pass > 1 && !DOUBTFUL.contains(at.toLong())) {
            return null;
        }
        long id = at.toLong();
        int wrong = of(level).mend(at.x, at.z);
        mended += wrong;
        if (wrong > 0) {
            DOUBTFUL.add(id);
        } else {
            DOUBTFUL.remove(id);
        }
        return at;
    }

    /** How many blocks the build had to have lit again, for the log. Starts the count over. */
    static int mended() {
        int n = mended;
        mended = 0;
        DOUBTFUL.clear();
        // All of that has just been looked at.
        Bulk.takeChanged();
        DUE.clear();
        return n;
    }

    static void forget() {
        own = null;
        mended();
    }

    /** Chunks to look at again, and when: the time, and how many times they have been sent for. */
    private static final Map<Long, long[]> DUE = new LinkedHashMap<>();

    /**
     * Looks again wherever the maze has just been changed.
     *
     * <p>Light does not cross into a chunk that is not loaded, and most of what
     * moves at midnight is nowhere near anybody. So each place that changed is
     * fetched along with everything round it, and gone over once it is all there. A
     * few at a time: midnight is busy enough.
     */
    private static void follow(ServerLevel level) {
        long now = level.getGameTime();
        for (long id : Bulk.takeChanged()) {
            again(ChunkPos.getX(id), ChunkPos.getZ(id), now, 0L);
        }
        int sent = 0;
        for (var it = DUE.entrySet().iterator(); it.hasNext() && sent < 3; ) {
            var e = it.next();
            long[] when = e.getValue();
            if (when[0] > now) {
                continue;
            }
            int cx = ChunkPos.getX(e.getKey());
            int cz = ChunkPos.getZ(e.getKey());
            MazeLight light = of(level);
            boolean there = when[1] > 0L && light.loaded(cx, cz);
            if (there && light.mend(cx, cz) == 0 || when[1] >= 8L) {
                it.remove();
                tell(level, new ChunkPos(cx, cz));
            } else {
                Bulk.keepRound(level, cx, cz);
                when[0] = now + 40L;
                when[1]++;
                sent++;
            }
            if (there) {
                return;
            }
        }
    }

    private static void again(int cx, int cz, long when, long asked) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                DUE.put(ChunkPos.asLong(cx + dx, cz + dz), new long[]{when, asked});
            }
        }
    }

    /**
     * Sends the light in a chunk to whoever can see it.
     *
     * <p>The game does not, as a rule. It sends the blocks and trusts each player's
     * own copy to come to the same answer, which it does unless it was sent the
     * chunk in between the blocks changing and the light catching up.
     */
    private static void tell(ServerLevel level, ChunkPos at) {
        List<ServerPlayer> seeing = level.getChunkSource().chunkMap.getPlayers(at, false);
        if (!seeing.isEmpty()) {
            var light = new ClientboundLightUpdatePacket(at, level.getLightEngine(), null, null);
            seeing.forEach(p -> p.connection.send(light));
        }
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
        follow(level);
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
        if (light.loaded(cx, cz) && light.mend(cx, cz) > 0) {
            again(cx, cz, level.getGameTime() + 10L, 1L);
        }
    }

    /**
     * The same patrol, over what one player's own game is drawing.
     *
     * <p>That is a separate copy of the light, worked out separately, and nothing
     * the server knows about its own says that this one is right.
     */
    public static final class Watch {

        private final MazeLight light;
        private int turn;
        private ChunkPos doubt;
        private int wait;

        public Watch(Level level) {
            this.light = new MazeLight(level);
        }

        public boolean isFor(Level level) {
            return light.level == level;
        }

        /** One chunk every other tick, nearest first. Call it every tick. */
        public void tick(ChunkPos middle) {
            if (doubt != null) {
                // Wrong once may only be the light on its way. Wrong twice is wrong.
                if (--wait <= 0) {
                    if (light.loaded(doubt.x, doubt.z)) {
                        light.mend(doubt.x, doubt.z);
                    }
                    doubt = null;
                }
                return;
            }
            if (++turn % 2 != 0) {
                return;
            }
            int[] o = ROUNDS.get(turn / 2 % ROUNDS.size());
            int cx = middle.x + o[0];
            int cz = middle.z + o[1];
            if (light.loaded(cx, cz) && light.look(cx, cz) != null) {
                doubt = new ChunkPos(cx, cz);
                wait = 10;
            }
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
        private final long[] asked = new long[MazeInspector.CHUNKS];
        private int sent;
        private int next;
        private long nanos;

        public Sweep(ServerLevel level) {
            this.level = level;
            this.light = new MazeLight(level);
        }

        /** Does a little more. True once every chunk has been looked at. */
        public boolean step(int chunks) {
            long now = level.getGameTime();
            // A chunk is there before its light is. So they are sent for well in
            // front, and none is looked at until it has been there a while.
            for (; sent < Math.min(MazeInspector.CHUNKS, next + 20 * chunks); sent++) {
                ChunkPos soon = MazeInspector.chunkAt(sent);
                asked[sent] = now;
                if (soon != null) {
                    Bulk.keepRound(level, soon.x, soon.z);
                }
            }
            long from = System.nanoTime();
            for (int i = 0; i < chunks && next < MazeInspector.CHUNKS; i++) {
                if (now < asked[next] + 40L) {
                    break;
                }
                ChunkPos at = MazeInspector.chunkAt(next);
                if (at != null && !light.loaded(at.x, at.z)) {
                    Bulk.keepRound(level, at.x, at.z);
                    break;
                }
                next++;
                if (at == null) {
                    continue;
                }
                String wrong = light.look(at.x, at.z);
                if (wrong != null) {
                    found.add(wrong);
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

package dev.structint.world;

import dev.structint.Config;
import dev.structint.core.CellRole;
import dev.structint.core.GridAccess;
import dev.structint.core.SnowLoad;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * Adapts a live server level to the solver's {@link GridAccess} view.
 *
 * <p>Role resolution per position:
 * <ul>
 *   <li>not loaded / air / fluid / non-full / exempt → {@link CellRole#EMPTY} (with one
 *       deliberate exception below for unloaded chunks);</li>
 *   <li>foundation block → {@link CellRole#ANCHOR};</li>
 *   <li>full solid block that is <b>not</b> player-managed → {@link CellRole#ANCHOR}
 *       (natural terrain, always stable);</li>
 *   <li>full solid block that <b>is</b> player-managed → {@link CellRole#STRUCTURAL}.</li>
 * </ul>
 *
 * <p><b>Unloaded-chunk fail-safe:</b> a position in an unloaded chunk is reported as
 * {@link CellRole#ANCHOR}. This means a structure running off the edge of loaded terrain is
 * considered supported there and is never collapsed because of something we cannot see — the
 * system stays strictly chunk-local and never chases work into unloaded chunks.
 *
 * <p>A short-lived per-instance role cache makes a single flood+solve pass cheap: each position
 * is classified at most once even though flood and solve both visit it repeatedly. Create a
 * fresh instance per logical edit (they are cheap) so the cache never goes stale.
 */
public final class LevelGridAccess implements GridAccess {

    private final ServerLevel level;
    private final boolean onlyPlayerPlaced = Config.ONLY_PLAYER_PLACED.get();
    private final boolean snowLoad = BlockClassifier.snowLoadEnabled();
    private final int snowLayersPerSpan = Config.SNOW_LOAD_LAYERS_PER_SPAN.get();
    private final int snowMaxPenalty = Config.SNOW_LOAD_MAX_PENALTY.get();
    private final int snowImmuneMinSpan = Config.SNOW_LOAD_IMMUNE_MIN_SPAN.get();
    /**
     * Span per block state. A solve asks for a block's span each time a neighbour reaches into
     * it, and resolving it walks the material tags; a build uses only a handful of distinct
     * states, so each is resolved once per pass.
     */
    private final Reference2IntOpenHashMap<BlockState> spanByState = new Reference2IntOpenHashMap<>();
    private final Reference2IntOpenHashMap<BlockState> kindByState = new Reference2IntOpenHashMap<>();
    private static final int KIND_IGNORED = 0;      // air, fluid, fire, exempt: invisible to the rules
    private static final int KIND_LOAD_BEARING = 1; // a building block: structural or terrain
    private static final int KIND_FIXED = 2;        // a foundation, or a block mid-piston-move
    /** Every chunk this pass has touched (null for unloaded), behind the one-entry fast path. */
    private final Long2ObjectOpenHashMap<LevelChunk> chunks = new Long2ObjectOpenHashMap<>();
    private final Long2ObjectOpenHashMap<CellRole> roleCache = new Long2ObjectOpenHashMap<>();
    private final Long2ObjectOpenHashMap<BlockState> stateCache = new Long2ObjectOpenHashMap<>();
    private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

    // One-entry chunk cache. A flood walks spatially coherent cells, so nearly every lookup
    // lands in the chunk the previous one did; this turns three chunk-map lookups per cell
    // (loaded? / block state / managed set) into roughly one per chunk.
    private long cachedChunkKey;
    private LevelChunk cachedChunk;
    private boolean hasCachedChunk;

    public LevelGridAccess(ServerLevel level) {
        this.level = level;
        spanByState.defaultReturnValue(-1);
        kindByState.defaultReturnValue(-1);
    }

    @Override
    public CellRole roleAt(int x, int y, int z) {
        return roleAt(BlockPos.asLong(x, y, z));
    }

    /** Packed keys share {@code BlockPos.asLong}'s layout, so the solver's longs index directly. */
    @Override
    public CellRole roleAt(long packed) {
        CellRole cached = roleCache.get(packed);
        if (cached != null) {
            return cached;
        }
        CellRole role = compute(packed);
        roleCache.put(packed, role);
        return role;
    }

    private CellRole compute(long packed) {
        int y = BlockPos.getY(packed);
        if (level.isOutsideBuildHeight(y)) {
            // Below the world floor reads as solid ground; above the ceiling is open air.
            return y < level.getMinBuildHeight() ? CellRole.ANCHOR : CellRole.EMPTY;
        }
        LevelChunk chunk = chunk(packed);
        if (chunk == null) {
            return CellRole.ANCHOR; // fail-safe: never collapse into the unloaded unknown
        }

        BlockState state = state(packed, chunk);
        int kind = kindOf(state);
        if (kind == KIND_FIXED) {
            // A foundation; or a block a piston is carrying through here — like an unloaded
            // chunk, never judge a structure on a transient: the piston hook re-checks once the
            // block has landed.
            return CellRole.ANCHOR;
        }
        if (kind == KIND_IGNORED) {
            return CellRole.EMPTY;
        }
        cursor.set(packed);
        if (!onlyPlayerPlaced || StructuralData.managed(chunk).contains(packed)) {
            return CellRole.STRUCTURAL; // player-placed (or all-blocks mode): subject to the rules
        }
        // Natural terrain: an anchor only if it is genuinely solid ground, so natural grass,
        // flowers, vines, snow, torches, etc. don't become free infinite-reach anchors.
        return BlockClassifier.isSturdySupport(state, level, cursor) ? CellRole.ANCHOR : CellRole.EMPTY;
    }

    @Override
    public int maxSpanAt(int x, int y, int z) {
        return maxSpanAt(BlockPos.asLong(x, y, z));
    }

    @Override
    public int maxSpanAt(long packed) {
        BlockState state = state(packed);
        int span = spanByState.getInt(state);
        if (span < 0) {
            span = BlockClassifier.spanOf(state);
            spanByState.put(state, span);
        }
        if (!snowLoad) {
            return span;
        }
        // Snow resting on the block eats into how far it can carry. Reading one cell up is cheap
        // and cached, and the penalty is a pure function of depth — clear the snow and the full
        // span is back on the next check.
        int depth = BlockClassifier.snowDepthOf(state(BlockPos.offset(packed, 0, 1, 0)));
        return SnowLoad.loadedSpan(span, depth, snowLayersPerSpan, snowMaxPenalty, snowImmuneMinSpan);
    }

    private BlockState state(long packed) {
        BlockState cached = stateCache.get(packed);
        if (cached != null) {
            return cached;
        }
        LevelChunk chunk = level.isOutsideBuildHeight(BlockPos.getY(packed)) ? null : chunk(packed);
        // Outside the world or in an unloaded chunk reads as void air, as Level#getBlockState
        // reports — but without Level's habit of loading the chunk to answer.
        BlockState s = chunk != null
                ? chunk.getBlockState(cursor.set(packed))
                : Blocks.VOID_AIR.defaultBlockState();
        stateCache.put(packed, s);
        return s;
    }

    private BlockState state(long packed, LevelChunk chunk) {
        BlockState cached = stateCache.get(packed);
        if (cached != null) {
            return cached;
        }
        BlockState s = chunk.getBlockState(cursor.set(packed));
        stateCache.put(packed, s);
        return s;
    }

    /** The loaded chunk holding {@code packed}, or {@code null}. Never loads or generates one. */
    private LevelChunk chunk(long packed) {
        int cx = BlockPos.getX(packed) >> 4;
        int cz = BlockPos.getZ(packed) >> 4;
        long key = ChunkPos.asLong(cx, cz);
        if (hasCachedChunk && key == cachedChunkKey) {
            return cachedChunk;
        }
        LevelChunk chunk = chunks.get(key);
        if (chunk == null && !chunks.containsKey(key)) {
            chunk = StructuralData.loadedChunk(level, cx, cz);
            chunks.put(key, chunk); // null too: an unloaded chunk stays unloaded for this pass
        }
        cachedChunk = chunk;
        cachedChunkKey = key;
        hasCachedChunk = true;
        return chunk;
    }

    /**
     * What a block state is to the system, independent of where it stands: resolved once per
     * distinct state per pass (a build uses a handful), instead of walking tags for every block.
     */
    private int kindOf(BlockState state) {
        int kind = kindByState.getInt(state);
        if (kind < 0) {
            if (BlockClassifier.isFoundation(state) || BlockClassifier.isInMotion(state)) {
                kind = KIND_FIXED;
            } else if (BlockClassifier.isLoadBearing(state, level, cursor)) {
                kind = KIND_LOAD_BEARING;
            } else {
                kind = KIND_IGNORED;
            }
            kindByState.put(state, kind);
        }
        return kind;
    }
}

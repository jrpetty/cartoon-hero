package dev.structint.world;

import dev.structint.Config;
import dev.structint.StructuralIntegrityMod;
import dev.structint.core.CellRole;
import dev.structint.core.LongHashSet;
import dev.structint.core.PackedPos;
import dev.structint.core.StructuralEngine;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.piston.PistonMovingBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.PrimitiveIterator;

/**
 * Orchestrates the whole runtime: receives block-edit notifications, schedules local stability
 * checks, and drains collapses under a per-tick budget. One instance of state per server level.
 *
 * <h2>Why edits are deferred to the tick</h2>
 * Place/break events fire mid-edit (on break the block is still present). Rather than reason
 * about that, we only record <em>that</em> a position changed and re-evaluate it on the next
 * level tick, by which point the world is settled. This also naturally batches bursts of edits.
 *
 * <h2>Completeness of a single solve</h2>
 * When we re-evaluate an edit we flood the affected cluster and solve it once. The solver only
 * ever relays support <em>through supported blocks</em>, so an unsupported block can never be
 * holding anything else up. That means one solve yields the <b>complete and final</b> set of
 * blocks that lose support from this edit — collapsing them cannot destabilise any block the
 * solve judged stable. We therefore do not need to re-flood after every collapse; we simply
 * stagger the already-known doomed set across ticks for a gradual, localized failure.
 */
public final class StructuralManager {

    private static final Map<ServerLevel, LevelStructuralState> STATES = new IdentityHashMap<>();

    private static LevelStructuralState state(ServerLevel level) {
        return STATES.computeIfAbsent(level, l -> new LevelStructuralState());
    }

    /** Carriers already accounted for this tick, so two pistons firing together never double-count. */
    private static final Map<ServerLevel, LongOpenHashSet> CARRIERS_SEEN = new IdentityHashMap<>();
    private static final Map<ServerLevel, Long> CARRIERS_SEEN_TICK = new IdentityHashMap<>();

    /** A piston moves at most 12 blocks, each at most 13 cells from the piston. */
    private static final int PISTON_REACH = 13;

    /**
     * True while this class itself is removing a block (a collapse). The removal fires a
     * neighbour notification like any other, but the solve that doomed the block already
     * accounted for it, so that notification carries no new information and is ignored.
     */
    private static boolean collapsing;

    /** Ticks a piston's blocks take to land; their real support is judged after this. */
    private static final int PISTON_SETTLE_TICKS = 4;

    public static void forget(ServerLevel level) {
        STATES.remove(level);
        CARRIERS_SEEN.remove(level);
        CARRIERS_SEEN_TICK.remove(level);
    }

    // ------------------------------------------------------------------ edit notifications

    /** A block was placed. Mark it (un)managed as appropriate and schedule a check. */
    public static void onBlockPlaced(ServerLevel level, BlockPos pos, BlockState state) {
        // Foundations are anchors, never managed structural blocks.
        if (BlockClassifier.isFoundation(state)) {
            StructuralData.setManaged(level, pos, false);
        } else if (BlockClassifier.isLoadBearing(state, level, pos)) {
            StructuralData.setManaged(level, pos, true);
        }
        // Re-checking the placed position's cluster catches an over-reaching placement that
        // must immediately fall, and is a no-op when the placement is well supported.
        state(level).enqueueChange(pos.asLong());
    }

    /**
     * Every block change that updates its neighbours ends up here — a player breaking a block,
     * an explosion, fire, flowing water or lava, leaf decay, an enderman, {@code /setblock} and
     * {@code /fill}, snowfall and snowmelt. It is the one place removals are noticed, so a
     * support taken out by <em>any</em> means brings down what it held, exactly as mining it
     * would.
     *
     * <p>It fires for a great many changes, so it stays cheap: a block that appeared or changed
     * shape is dismissed after one look unless it is snow on a tracked block, and a removal costs
     * a lookup in the chunk's player-block set (none at all for a chunk with no player builds).
     */
    public static void onNeighborNotify(ServerLevel level, BlockPos pos, BlockState state) {
        if (collapsing) {
            return; // our own collapse: already accounted for by the solve that doomed it
        }
        if (BlockClassifier.isLoadBearing(state, level, pos)) {
            // Placements and shape changes never weaken a structure — with one exception: snow,
            // whose depth sets the span of the block it rests on.
            if (BlockClassifier.snowDepthOf(state) > 0 && BlockClassifier.snowLoadEnabled()) {
                BlockPos below = pos.below();
                if (StructuralData.isManaged(level, below)) {
                    state(level).enqueueChange(below.asLong());
                }
            }
            return;
        }

        // Something was removed: air, fluid or fire now stands where a block was.
        LevelChunk chunk = StructuralData.loadedChunk(level, pos.getX() >> 4, pos.getZ() >> 4);
        if (chunk == null) {
            return;
        }
        ManagedBlocks managed = StructuralData.managed(chunk);
        long key = pos.asLong();
        if (managed.contains(key)) {
            if (isVacatedByPiston(level, pos)) {
                // Not a removal: a piston is carrying this block to the next cell. Its ownership
                // is handed over (and the structure re-checked) once the move completes.
                return;
            }
            // A player's block is gone. Forget it (so no stale record outlives it) and re-check
            // whatever it was holding up.
            managed.remove(key);
            chunk.setUnsaved(true);
            state(level).enqueueChange(key);
            return;
        }
        int localX = pos.getX() & 15;
        int localZ = pos.getZ() & 15;
        boolean interior = localX != 0 && localX != 15 && localZ != 0 && localZ != 15;
        if (interior && managed.isEmpty()) {
            return; // no player blocks anywhere near: the common case, decided in O(1)
        }
        // A natural block went: it matters only if a player's block was resting on or beside it.
        for (Direction side : Direction.values()) {
            BlockPos neighbour = pos.relative(side);
            boolean sameChunk = (neighbour.getX() >> 4) == (pos.getX() >> 4)
                    && (neighbour.getZ() >> 4) == (pos.getZ() >> 4);
            if (sameChunk ? managed.contains(neighbour.asLong()) : StructuralData.isManaged(level, neighbour)) {
                state(level).enqueueChange(key);
                return;
            }
        }
    }

    /**
     * Whether {@code pos} was just emptied by a piston picking its block up: a fresh moving-block
     * carrier sits next door, having travelled out of exactly this cell. (Vanilla notifies the
     * neighbours of each vacated cell as the move finishes, which would otherwise read as the
     * block being destroyed.)
     */
    private static boolean isVacatedByPiston(ServerLevel level, BlockPos pos) {
        for (Direction side : Direction.values()) {
            BlockPos next = pos.relative(side);
            LevelChunk chunk = StructuralData.loadedChunk(level, next.getX() >> 4, next.getZ() >> 4);
            if (chunk != null
                    && chunk.getBlockEntity(next) instanceof PistonMovingBlockEntity carrier
                    && !carrier.isSourcePiston()
                    && carrier.getProgress(0.0F) == 0.0F
                    && carrier.getMovementDirection() == side) {
                return true;
            }
        }
        return false;
    }

    /**
     * After a piston moves: carry each block's ownership to where it went, then re-check every
     * cell involved once the blocks have landed.
     *
     * <p>Pistons need this because they clear the cells they vacate without notifying neighbours,
     * and their blocks land two or three ticks later. Without it a pushed player block would
     * arrive as "natural" (a free anchor) and whatever rested on it would float.
     *
     * <p>Rather than predict the move, this reads what actually happened: each moved block is now
     * carried by a fresh {@link PistonMovingBlockEntity} at its destination, which knows the
     * direction it travelled. That works the same for pushes, sticky pulls, slime-block contraptions
     * and moves another mod adjusted, and a destination always ends up owned exactly as the block
     * that arrived there — even where the piston crushed a different player's block.
     */
    public static void onPistonMoved(ServerLevel level, BlockPos piston) {
        long now = level.getGameTime();
        Long seenTick = CARRIERS_SEEN_TICK.get(level);
        LongOpenHashSet seen = CARRIERS_SEEN.computeIfAbsent(level, l -> new LongOpenHashSet());
        if (seenTick == null || seenTick != now) {
            seen.clear();
            CARRIERS_SEEN_TICK.put(level, now);
        }

        LongArrayList from = new LongArrayList();
        LongArrayList to = new LongArrayList();
        List<Boolean> owned = new ArrayList<>();
        int minCx = (piston.getX() - PISTON_REACH) >> 4;
        int maxCx = (piston.getX() + PISTON_REACH) >> 4;
        int minCz = (piston.getZ() - PISTON_REACH) >> 4;
        int maxCz = (piston.getZ() + PISTON_REACH) >> 4;
        for (int cx = minCx; cx <= maxCx; cx++) {
            for (int cz = minCz; cz <= maxCz; cz++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) {
                    continue;
                }
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    if (!(be instanceof PistonMovingBlockEntity carrier) || carrier.isSourcePiston()
                            || carrier.getProgress(0.0F) != 0.0F) {
                        continue; // not a block this tick's move just picked up
                    }
                    BlockPos dest = carrier.getBlockPos();
                    if (dest.distManhattan(piston) > PISTON_REACH * 3 || !seen.add(dest.asLong())) {
                        continue;
                    }
                    BlockPos origin = dest.relative(carrier.getMovementDirection().getOpposite());
                    from.add(origin.asLong());
                    to.add(dest.asLong());
                    owned.add(StructuralData.isManaged(level, origin));
                }
            }
        }
        if (from.isEmpty()) {
            return;
        }

        // Read all ownership first, clear every origin, then stamp every destination: in a pushed
        // row each block lands where its neighbour started.
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int i = 0; i < from.size(); i++) {
            StructuralData.setManaged(level, cursor.set(from.getLong(i)), false);
        }
        for (int i = 0; i < to.size(); i++) {
            StructuralData.setManaged(level, cursor.set(to.getLong(i)), owned.get(i));
        }
        LevelStructuralState st = state(level);
        long due = now + PISTON_SETTLE_TICKS;
        for (int i = 0; i < from.size(); i++) {
            st.enqueueChangeAt(from.getLong(i), due);
            st.enqueueChangeAt(to.getLong(i), due);
        }
    }

    // ------------------------------------------------------------------ per-tick processing

    public static void tick(ServerLevel level) {
        LevelStructuralState st = STATES.get(level);
        if (st == null || st.idle()) {
            return;
        }
        st.releaseDue(level.getGameTime());
        processChanges(level, st);
        processCollapses(level, st);
        if (st.idle()) {
            // Keep the map small on quiet levels.
            STATES.remove(level);
        }
    }

    private static void processChanges(ServerLevel level, LevelStructuralState st) {
        int budget = Config.CHANGE_BUDGET_PER_TICK.get();
        // One grid + engine for the whole change phase: the world is not mutated here (collapses
        // run afterwards), so its per-pass role/state cache is valid and shared across origins.
        LevelGridAccess grid = new LevelGridAccess(level);
        StructuralEngine engine = newEngine(grid);
        // For the same reason, a cluster's answer cannot change within this phase. A burst of
        // edits (an explosion, a sweep of snow changes) often queues many origins inside one
        // structure; once that structure has been solved, every later origin in it is skipped.
        List<LongHashSet> solved = new ArrayList<>();
        List<LongHashSet> oversized = new ArrayList<>();
        long readyAt = level.getGameTime() + Config.COLLAPSE_WARN_DELAY_TICKS.get();

        int nodeBudget = Config.NODE_BUDGET_PER_TICK.get();
        int nodesUsed = 0;

        while (budget > 0 && nodesUsed < nodeBudget && st.hasChanges()) {
            long origin = st.pollChange();
            if (alreadyAnswered(grid, origin, solved, oversized)) {
                continue; // identical result already applied this tick — costs no budget
            }
            budget--;

            StructuralEngine.Evaluation ev = engine.evaluate(origin);
            nodesUsed += ev.visited.size();
            if (ev.overBudget) {
                StructuralIntegrityMod.LOGGER.debug(
                        "structint: structure near {} exceeds maxRegionNodes ({}); treated as stable",
                        PackedPos.toString(origin), Config.MAX_REGION_NODES.get());
                if (hasSingleSeed(grid, origin)) {
                    // The flood covered one structure, so that structure itself is oversized
                    // and any later flood reaching it will trip the budget too. (A flood that
                    // joined several structures proves nothing about each one alone.)
                    oversized.add(ev.visited);
                }
                continue;
            }
            if (ev.visited.isEmpty()) {
                continue; // nothing structural here
            }
            solved.add(ev.visited);

            for (PrimitiveIterator.OfLong it = ev.unsupported.longIterator(); it.hasNext(); ) {
                long pos = it.nextLong();
                if (st.enqueueCollapse(pos, readyAt)) {
                    // Newly doomed: creak now, fall after the warning window.
                    warn(level, pos);
                }
            }
            // A block the player has since propped back up: cancel its pending collapse.
            for (PrimitiveIterator.OfLong it = ev.stable.longIterator(); it.hasNext(); ) {
                st.cancelCollapse(it.nextLong());
            }
        }
    }

    /**
     * Whether evaluating {@code origin} now would just repeat a cluster already handled this
     * phase. A flood from {@code origin} covers exactly the clusters containing its structural
     * seed cells (itself if structural, otherwise its structural neighbours), so:
     * <ul>
     *   <li>if any seed lies in a structure already found oversized on its own, the flood
     *       would trip the same budget and change nothing;</li>
     *   <li>if every seed lies in a cluster already solved, the solve would reproduce the
     *       answer already applied.</li>
     * </ul>
     */
    private static boolean alreadyAnswered(LevelGridAccess grid, long origin,
                                           List<LongHashSet> solved, List<LongHashSet> oversized) {
        if (solved.isEmpty() && oversized.isEmpty()) {
            return false;
        }
        if (grid.roleAt(origin) == CellRole.STRUCTURAL) {
            return inAny(oversized, origin) || inAny(solved, origin);
        }
        boolean allSolved = true;
        for (int d = 0; d < 6; d++) {
            long seed = PackedPos.offset(origin, FACE_X[d], FACE_Y[d], FACE_Z[d]);
            if (grid.roleAt(seed) != CellRole.STRUCTURAL) {
                continue;
            }
            if (inAny(oversized, seed)) {
                return true;
            }
            if (allSolved && !inAny(solved, seed)) {
                allSolved = false;
            }
        }
        return allSolved; // also true with no structural seeds: the flood would be empty
    }

    /** Whether a flood from {@code origin} starts from exactly one structural cell. */
    private static boolean hasSingleSeed(LevelGridAccess grid, long origin) {
        if (grid.roleAt(origin) == CellRole.STRUCTURAL) {
            return true;
        }
        int seeds = 0;
        for (int d = 0; d < 6; d++) {
            if (grid.roleAt(PackedPos.offset(origin, FACE_X[d], FACE_Y[d], FACE_Z[d]))
                    == CellRole.STRUCTURAL) {
                seeds++;
            }
        }
        return seeds == 1;
    }

    private static boolean inAny(List<LongHashSet> clusters, long pos) {
        for (int i = 0, n = clusters.size(); i < n; i++) {
            if (clusters.get(i).contains(pos)) {
                return true;
            }
        }
        return false;
    }

    private static final int[] FACE_X = {1, -1, 0, 0, 0, 0};
    private static final int[] FACE_Y = {0, 0, 0, 0, 1, -1};
    private static final int[] FACE_Z = {0, 0, 1, -1, 0, 0};

    private static void processCollapses(ServerLevel level, LevelStructuralState st) {
        if (!Config.ENABLE_COLLAPSE.get()) {
            st.clearCollapses(); // we still track state, we just never drop blocks
            return;
        }
        int budget = Config.COLLAPSE_BUDGET_PER_TICK.get();
        long now = level.getGameTime();
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        while (budget > 0 && st.hasCollapses()) {
            long packed = st.peekCollapse();
            if (!st.isActiveCollapse(packed)) {
                st.dropCollapseHead(); // stale entry for a collapse that was cancelled — discard
                continue;
            }
            if (st.readyAt(packed) > now) {
                break; // head is still in its warning window; uniform delay ⇒ nothing after is ready
            }
            st.dropCollapseHead();
            cursor.set(PackedPos.x(packed), PackedPos.y(packed), PackedPos.z(packed));
            if (!StructuralData.isChunkLoaded(level, cursor)) {
                continue; // unloaded since it was doomed: never load a chunk just to drop a block
            }

            // No re-flood needed: the change-phase solve already produced the COMPLETE unsupported
            // set (removing unsupported blocks can never re-stabilise others), and any block a
            // player re-supported was cancelled in processChanges. Just confirm it is still a
            // collapsible block (not already gone, not a foundation).
            BlockState state = level.getBlockState(cursor);
            if (!BlockClassifier.isLoadBearing(state, level, cursor)
                    || BlockClassifier.isFoundation(state)) {
                continue;
            }

            collapse(level, cursor.immutable(), state);
            budget--;
        }
    }

    /**
     * The "creak" warning played the moment a block is first judged unsupported, before it falls:
     * a muffled version of the block's own break sound plus a puff of its crumbling texture, so a
     * failure is seen and heard a beat before it happens rather than blinking out of existence.
     */
    private static void warn(ServerLevel level, long packed) {
        if (!Config.COLLAPSE_WARNING_EFFECTS.get()) {
            return;
        }
        BlockPos pos = new BlockPos(PackedPos.x(packed), PackedPos.y(packed), PackedPos.z(packed));
        BlockState state = level.getBlockState(pos);
        if (state.isAir()) {
            return;
        }
        SoundType sound = state.getSoundType(level, pos, null);
        level.playSound(null, pos, sound.getHitSound(), SoundSource.BLOCKS,
                Math.max(0.35F, sound.getVolume() * 0.6F), sound.getPitch() * 0.7F);
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state),
                pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                6, 0.3, 0.3, 0.3, 0.0);
    }

    /**
     * Collapsing blocks hurt whatever they land on, scaled by the material's structural strength
     * (its span): a dirt clod stings, a metal girder is worse than an anvil. Damage-per-block-
     * fallen and the total cap both grow with span: stone (span 7) hits about like an anvil per
     * block fallen (2.25, capped at 21.5), a metal girder (span 20) reaches the anvil's cap of 40.
     * One knob scales both; 0 disables.
     */
    private static void applyImpactDamage(FallingBlockEntity entity, BlockState state) {
        double scale = Config.COLLAPSE_IMPACT_DAMAGE_SCALE.get();
        if (scale <= 0.0) {
            return;
        }
        int span = BlockClassifier.spanOf(state);
        float perBlockFallen = (float) (scale * (0.5 + 0.25 * span));
        int maxDamage = (int) Math.round(scale * Math.min(40.0, 4.0 + 2.5 * span));
        entity.setHurtsEntities(perBlockFallen, Math.max(1, maxDamage));
    }

    private static void collapse(ServerLevel level, BlockPos pos, BlockState state) {
        StructuralData.setManaged(level, pos, false);
        collapsing = true;
        try {
            dropBlock(level, pos, state);
        } finally {
            collapsing = false;
        }
    }

    private static void dropBlock(ServerLevel level, BlockPos pos, BlockState state) {
        if (BlockClassifier.canFallAsEntity(state, level, pos)) {
            // A single-cell, self-contained block: animate a vanilla falling block. It drops,
            // lands, and either settles as ground or breaks into an item. Removal of the source
            // block is handled by fall().
            FallingBlockEntity entity = FallingBlockEntity.fall(level, pos, state);
            if (entity != null) {
                // Tag it so we can re-mark the block as player-managed when it lands (see below).
                entity.setData(ModAttachments.FROM_COLLAPSE.get(), Boolean.TRUE);
                applyImpactDamage(entity, state);
            }
        } else {
            // Multi-cell blocks (doors/beds/tall plants), attachment blocks (torches, carpets,
            // rails, …) and block-entity blocks (chests, signs, …) can't fall as a single entity
            // without being voided, duplicated, or left as a corrupt half. Drop them in place
            // instead — vanilla removes the whole object and drops its items/contents once.
            level.destroyBlock(pos, true);
        }
    }

    /**
     * Called when a collapse-spawned falling block lands and re-forms into a block. Without this,
     * the landed block would be untracked and treated as natural terrain — letting players farm
     * free anchors by deliberately collapsing structures. We re-mark it as player-managed (so it
     * stays in the system) and re-check it (it is resting on something, so it stays put).
     */
    public static void onCollapsedBlockLanded(ServerLevel level, BlockPos pos, BlockState expected) {
        if (!StructuralData.isChunkLoaded(level, pos)) {
            return; // entity left via chunk-unload/dimension-change, not a real landing
        }
        if (level.getBlockState(pos) != expected) {
            return; // it broke into an item or merged elsewhere — nothing landed here
        }
        StructuralData.setManaged(level, pos, true);
        state(level).enqueueChange(pos.asLong());
    }

    private static StructuralEngine newEngine(LevelGridAccess grid) {
        // Anchors must out-reach every material, whatever the spans are tuned to.
        int cap = Math.max(Config.SUPPORT_CAP.get(), BlockClassifier.largestConfiguredSpan() + 1);
        return new StructuralEngine(grid, cap, Config.MAX_REGION_NODES.get());
    }

    private StructuralManager() {
    }
}

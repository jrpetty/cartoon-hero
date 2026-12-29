package com.desirepaths;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.objects.Object2LongOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.SpreadingSnowyDirtBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.shapes.VoxelShape;

import com.desirepaths.TrailMarks.Mark;

/**
 * "The ground remembers you."
 *
 * <p>Each time something steps onto a new block, that block banks a little
 * wear, weighted by how it was walked on: sprinting and hooves wear harder,
 * villagers lighter, a sneaking player not at all. Enough wear and the ground
 * drops a stage (see {@link Ground}). Each chunk remembers the ground the mod
 * has touched ({@link TrailMarks}), and a background sweep lets worn ground
 * nobody walks on any more grow back, one stage per reclaim delay.
 *
 * <p>What it promises:
 * <ul>
 *   <li>Only blocks this mod changed are ever changed back, and only while they
 *       are still exactly as it left them: natural village paths, a path a
 *       player shovelled, and anything built over a trail are never rewritten.</li>
 *   <li>Nothing here loads a chunk. Wear happens where an entity is standing,
 *       and reclaim only visits chunks that are already loaded.</li>
 *   <li>Work per tick is bounded: online players once a tick, mobs only when
 *       they cross into a new block, and the sweep a few chunks a tick.</li>
 * </ul>
 *
 * <p>Reclaim runs on each chunk's <em>inhabited time</em>, the clock vanilla
 * advances only while a player is near enough for crops to grow. A path is
 * reclaimed after a day of nobody using it while someone is around to see
 * it, never because the server sat on its own somewhere else.
 */
final class PathWear {

    /** Wear is counted in hundredths of a footfall so multipliers like 1.5 stay exact. */
    private static final int UNITS_PER_STEP = 100;
    /** Ticks between the starts of reclaim sweeps over a dimension. */
    private static final long SWEEP_INTERVAL = 200L;
    /** Chunks a sweep visits per tick: a few hundred trail chunks take a couple of seconds. */
    private static final int CHUNKS_PER_TICK = 8;
    /**
     * Chunk-clock time allowed to pass before a trail chunk is flagged for
     * saving. Vanilla never saves a chunk just because its clock moved; without
     * this, a server restarted more often than the reclaim delay would roll its
     * trail timers back every time and never regrow anything.
     */
    private static final long CHECKPOINT_INTERVAL = 1_200L;
    /** The raw light grass and mycelium need to creep back, as when they spread in vanilla. */
    private static final int REGROW_LIGHT = 9;

    /** One dimension's reclaim sweep: the loaded chunks that hold marks, and how far it has got. */
    private static final class Sweep {
        final LongOpenHashSet chunks = new LongOpenHashSet();
        long[] queue = new long[0];
        int queued;
        int cursor;
        int budget;
        long nextStart;
    }

    private final Supplier<WearRules> rules;
    private final Map<ResourceKey<Level>, Sweep> sweeps = new HashMap<>();
    /** The ground each online player last stood on, so standing still or jumping in place is no footfall. */
    private final Object2LongOpenHashMap<UUID> lastGround = new Object2LongOpenHashMap<>();

    PathWear(Supplier<WearRules> rules) {
        this.rules = rules;
        // No block packs to this (its x is past the world border), so a player's first footfall always counts.
        lastGround.defaultReturnValue(Long.MIN_VALUE);
    }

    // ------------------------------------------------------------------ events

    void onLevelTick(ServerLevel level) {
        for (ServerPlayer player : level.players()) {
            Entity body = player.getRootVehicle();
            if (!body.onGround()) {
                continue;
            }
            BlockPos ground = groundUnder(body);
            long packed = ground.asLong();
            if (lastGround.put(player.getUUID(), packed) != packed) {
                WearRules r = rules.get();
                int units = units(r, player, body);
                if (units > 0) {
                    wear(level, ground, units, body, r);
                }
            }
        }
        tickSweep(level);
    }

    /**
     * Mobs walk under their own AI during their tick, so crossing into a new
     * block shows up right after it. Players are followed from the level tick
     * instead, because their movement arrives in packets, not in their tick.
     */
    void onEntityTick(Entity entity) {
        // Cheapest test first: almost every entity tick stays inside one block.
        if (Mth.floor(entity.xo) == entity.getBlockX() && Mth.floor(entity.zo) == entity.getBlockZ()) {
            return;
        }
        // Arrows, items and minecarts cross blocks all the time, but only mobs have feet.
        if (entity instanceof Mob && entity.level() instanceof ServerLevel level) {
            footfall(level, entity);
        }
    }

    void onChunkLoad(ServerLevel level, LevelChunk chunk) {
        if (chunk.hasData(TrailMarks.TYPE)) {
            sweep(level).chunks.add(chunk.getPos().toLong());
        }
    }

    void onChunkUnload(ServerLevel level, ChunkPos pos) {
        Sweep sweep = sweeps.get(level.dimension());
        if (sweep != null) {
            sweep.chunks.remove(pos.toLong());
        }
    }

    /**
     * Something placed a block here. Whatever it is, it was put there on
     * purpose, so the mod lets go of the spot: re-placing the coarse dirt a
     * trail was made of must not leave it to be "reclaimed" into grass later.
     */
    void onBlockPlaced(ServerLevel level, BlockPos pos) {
        LevelChunk chunk = loadedChunk(level, pos);
        if (chunk != null) {
            chunk.getExistingData(TrailMarks.TYPE).ifPresent(trails -> {
                if (trails.marks.remove(TrailMarks.key(pos)) != null) {
                    chunk.setUnsaved(true);
                }
            });
        }
    }

    void onPlayerLogout(Player player) {
        lastGround.removeLong(player.getUUID());
    }

    void onLevelUnload(ServerLevel level) {
        sweeps.remove(level.dimension());
    }

    void onServerStopped() {
        sweeps.clear();
        lastGround.clear();
    }

    // -------------------------------------------------------------------- wear

    /**
     * One footfall of {@code walker} onto the ground beneath it (beneath its
     * mount, if it is riding). Returns whether the ground changed stage.
     */
    boolean footfall(ServerLevel level, Entity walker) {
        Entity body = walker.getRootVehicle();
        if (!body.onGround()) {
            return false;
        }
        WearRules r = rules.get();
        int units = units(r, walker, body);
        return units > 0 && wear(level, groundUnder(body), units, body, r);
    }

    /** The block a footfall lands on: the snow an entity is wading through, else whatever holds it up. */
    static BlockPos groundUnder(Entity body) {
        BlockPos feet = body.blockPosition();
        return Ground.isSnow(body.level().getBlockState(feet)) ? feet : body.getOnPos();
    }

    /** How heavily {@code walker} treads, in wear units, with {@code body} (itself or its mount) touching the ground. */
    private static int units(WearRules r, Entity walker, Entity body) {
        return (int) Math.round(weight(r, walker, body) * UNITS_PER_STEP);
    }

    private static double weight(WearRules r, Entity walker, Entity body) {
        if (walker instanceof Player player) {
            if (player.isSpectator() || player.isCreative() && !r.creativeWears()) {
                return 0;
            }
            if (body != player) {
                // Hooves and paws, not boats or minecarts sliding over the grass.
                return body instanceof LivingEntity ? r.mountMultiplier() : 0;
            }
            if (player.isSteppingCarefully()) {
                // The same care that keeps a sneaking player from setting off sculk sensors.
                return 0;
            }
            return player.isSprinting() ? r.sprintMultiplier() : 1;
        }
        // A mob carried by or carrying something is accounted for through its rider, if at all.
        // Children are light, and their play would scatter wear over every lawn in the village.
        if (walker.isPassenger() || walker.isVehicle()
                || !(walker instanceof LivingEntity living) || living.isBaby()) {
            return 0;
        }
        if (walker instanceof Villager) {
            return r.villagerMultiplier();
        }
        if (walker instanceof Animal) {
            return r.animalMultiplier();
        }
        return 0;
    }

    private static boolean canWear(WearRules r, BlockState state) {
        return Ground.isSnow(state) ? r.trampleSnow() : r.wearableBlocks().contains(state.getBlock());
    }

    /** Banks {@code units} of wear on the block at {@code pos}, dropping it a stage once enough has built up. */
    private boolean wear(ServerLevel level, BlockPos pos, int units, Entity cause, WearRules r) {
        LevelChunk chunk = loadedChunk(level, pos);
        if (chunk == null) {
            return false;
        }
        long now = chunk.getInhabitedTime();
        BlockState state = chunk.getBlockState(pos);
        int key = TrailMarks.key(pos);
        TrailMarks trails = chunk.getExistingData(TrailMarks.TYPE).orElse(null);
        Mark mark = trails == null ? null : trails.marks.get(key);

        if (trails != null) {
            // Walking ground the snow was packed off keeps that snow from drifting straight back onto a live trail.
            Mark packedSnow = trails.marks.get(TrailMarks.key(pos.above()));
            if (packedSnow != null && Ground.isSnow(packedSnow.origin)) {
                packedSnow.lastTrod = now;
                chunk.setUnsaved(true);
            }
        }
        if (mark != null && !Ground.matches(state, mark.origin, mark.stage)) {
            trails.marks.remove(key);
            chunk.setUnsaved(true);
            mark = null;
        }
        if (mark == null) {
            if (!canWear(r, state)) {
                return false;
            }
            if (trails == null) {
                trails = chunk.getData(TrailMarks.TYPE);
                sweep(level).chunks.add(chunk.getPos().toLong());
            }
            if (trails.marks.size() >= TrailMarks.MAX_MARKS) {
                return false;
            }
            mark = new Mark(state, 0, 0, 0L);
            trails.marks.put(key, mark);
        }
        mark.lastTrod = now;
        chunk.setUnsaved(true);

        if (mark.stage >= Ground.maxStage(mark.origin)) {
            // Already a path: walking it is what keeps it one.
            return false;
        }
        int cost = (Ground.isSnow(mark.origin) ? r.snowStepsPerLayer() : r.stepsPerStage()) * UNITS_PER_STEP;
        mark.wear = Math.min(cost, mark.wear + units);
        if (mark.wear < cost) {
            return false;
        }

        BlockState next = Ground.stateAt(mark.origin, mark.stage + 1);
        if (!makeRoom(level, pos, next, cause)) {
            // The wear stays banked: the ground gives way as soon as the obstacle is gone.
            return false;
        }
        level.setBlock(pos, next, Block.UPDATE_ALL);
        mark.stage++;
        mark.wear = 0;
        if (r.feedback()) {
            announce(level, pos, state, next, cause);
        }
        return true;
    }

    /**
     * Whether {@code next} may go in now. A dirt path needs open air above it,
     * like any path: grass and ferns growing there are trampled flat (without
     * scattering seeds), but a flower, a torch or anything else someone put
     * there holds the ground at its current stage.
     */
    private static boolean makeRoom(ServerLevel level, BlockPos pos, BlockState next, Entity cause) {
        if (!next.is(Blocks.DIRT_PATH)) {
            return true;
        }
        if (!next.canSurvive(level, pos)) {
            return false;
        }
        BlockPos abovePos = pos.above();
        BlockState above = level.getBlockState(abovePos);
        if (above.isAir() || above.getBlock() instanceof LiquidBlock) {
            return true;
        }
        if (above.canBeReplaced() && !above.hasBlockEntity()) {
            level.destroyBlock(abovePos, false, cause);
            return true;
        }
        return false;
    }

    /** A puff of what the ground was and a soft settling sound: there if you look for it, never a nuisance. */
    private static void announce(ServerLevel level, BlockPos pos, BlockState from, BlockState to, Entity cause) {
        VoxelShape shape = from.getShape(level, pos);
        double top = pos.getY() + (shape.isEmpty() ? 0.1 : shape.max(Direction.Axis.Y));
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, from),
                pos.getX() + 0.5, top, pos.getZ() + 0.5, 6, 0.3, 0.02, 0.3, 0.05);
        SoundType sound = (to.isAir() ? from : to).getSoundType(level, pos, cause);
        level.playSound((Player) null, pos, sound.getStepSound(), SoundSource.BLOCKS,
                sound.getVolume() * 0.4F, sound.getPitch() * 0.8F);
    }

    // ----------------------------------------------------------------- reclaim

    /**
     * Lets the ground in one chunk recover: footsteps that never wore anything
     * fade, and worn blocks untrodden for the reclaim delay grow back one stage.
     * Marks whose block someone else has changed since are dropped untouched.
     *
     * @param clock  the chunk's inhabited time (tests pass a later one to skip ahead)
     * @param budget the most blocks this call may change
     * @return how many blocks changed
     */
    int reclaim(ServerLevel level, LevelChunk chunk, long clock, int budget) {
        TrailMarks trails = chunk.getExistingData(TrailMarks.TYPE).orElse(null);
        if (trails == null) {
            return 0;
        }
        long delay = rules.get().reclaimDelay();
        int changes = 0;
        boolean dirty = false;

        ObjectIterator<Int2ObjectMap.Entry<Mark>> it = trails.marks.int2ObjectEntrySet().fastIterator();
        while (it.hasNext()) {
            Int2ObjectMap.Entry<Mark> entry = it.next();
            Mark mark = entry.getValue();
            if (clock - mark.lastTrod < delay) {
                continue;
            }
            if (mark.stage == 0) {
                it.remove();
                dirty = true;
                continue;
            }
            if (changes >= budget) {
                continue;
            }
            BlockPos pos = TrailMarks.pos(chunk.getPos(), entry.getIntKey());
            BlockState current = chunk.getBlockState(pos);
            if (!Ground.matches(current, mark.origin, mark.stage)) {
                it.remove();
                dirty = true;
                continue;
            }
            BlockState previous = regrowth(level, pos, mark);
            if (previous == null) {
                continue;
            }
            level.setBlock(pos, Block.pushEntitiesUp(current, previous, level, pos), Block.UPDATE_ALL);
            changes++;
            dirty = true;
            mark.stage--;
            mark.wear = 0;
            // The next stage back needs its own untrodden delay, counted on from this one.
            mark.lastTrod += delay;
            if (mark.stage == 0) {
                it.remove();
            }
        }

        if (trails.marks.isEmpty()) {
            chunk.removeData(TrailMarks.TYPE);
        } else if (dirty || clock - trails.checkpoint >= CHECKPOINT_INTERVAL) {
            trails.checkpoint = clock;
            chunk.setUnsaved(true);
        }
        return changes;
    }

    /** The stage {@code mark} grows back to, or null if it can't regrow here just now. */
    private static @Nullable BlockState regrowth(ServerLevel level, BlockPos pos, Mark mark) {
        BlockState previous = Ground.stateAt(mark.origin, mark.stage - 1);
        if (!previous.canSurvive(level, pos)) {
            // Snow needs solid ground to settle on; a path beneath it has to grow back first.
            return null;
        }
        if (mark.stage == 1) {
            // Grass and mycelium creep back only in good light, the same light they need to spread.
            if (previous.getBlock() instanceof SpreadingSnowyDirtBlock
                    && level.getMaxLocalRawBrightness(pos.above()) < REGROW_LIGHT) {
                return null;
            }
            // The original block, with its shape-dependent details (snowy grass) brought up to date.
            previous = Block.updateFromNeighbourShapes(previous, level, pos);
        }
        return previous;
    }

    private Sweep sweep(ServerLevel level) {
        return sweeps.computeIfAbsent(level.dimension(), key -> new Sweep());
    }

    /** Moves this dimension's reclaim sweep along by a few chunks, starting a new one when it is due. */
    private void tickSweep(ServerLevel level) {
        Sweep sweep = sweeps.get(level.dimension());
        if (sweep == null) {
            return;
        }
        if (sweep.cursor >= sweep.queued) {
            long now = level.getGameTime();
            if (now < sweep.nextStart || sweep.chunks.isEmpty()) {
                return;
            }
            sweep.nextStart = now + SWEEP_INTERVAL;
            sweep.queue = sweep.chunks.toArray(sweep.queue);
            sweep.queued = sweep.chunks.size();
            sweep.cursor = 0;
            sweep.budget = rules.get().maxChangesPerSweep();
        }
        for (int visited = 0; visited < CHUNKS_PER_TICK && sweep.cursor < sweep.queued; visited++) {
            long packed = sweep.queue[sweep.cursor++];
            LevelChunk chunk = level.getChunkSource().getChunkNow(ChunkPos.getX(packed), ChunkPos.getZ(packed));
            if (chunk != null) {
                sweep.budget -= reclaim(level, chunk, chunk.getInhabitedTime(), sweep.budget);
            }
            if (chunk == null || !chunk.hasData(TrailMarks.TYPE)) {
                sweep.chunks.remove(packed);
            }
        }
    }

    private static @Nullable LevelChunk loadedChunk(ServerLevel level, BlockPos pos) {
        return level.getChunkSource().getChunkNow(
                SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ()));
    }
}

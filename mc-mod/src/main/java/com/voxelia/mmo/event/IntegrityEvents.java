package com.voxelia.mmo.event;

import com.voxelia.mmo.VoxeliaMMO;
import com.voxelia.mmo.progression.FarmGuards;
import com.voxelia.mmo.progression.MobOrigin;
import com.voxelia.mmo.progression.PlacedBlockTracker;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.item.BoneMealItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.block.piston.PistonMovingBlockEntity;
import net.minecraft.world.level.block.piston.PistonStructureResolver;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.BabyEntitySpawnEvent;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.event.entity.living.LivingConversionEvent;
import net.neoforged.neoforge.event.entity.living.MobSplitEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.level.PistonEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Keeps XP honest on a multiplayer server: remembers which blocks players built (and
 * follows them through pistons, explosions and falling sand), marks what cobblestone
 * generators make, and tags mobs by where they came from. The XP handlers read both —
 * see {@link PlacedBlockTracker} and {@link MobOrigin}.
 */
@EventBusSubscriber(modid = VoxeliaMMO.MOD_ID)
public final class IntegrityEvents {
    private IntegrityEvents() {}

    private static final String PLACED_FALL = "voxelia_placed_fall";
    /** A piston moves at most 12 blocks; this bounds the search for what a pull moved. */
    private static final int PULL_SEARCH_CAP = 64;

    // Players whose current right-click is with bone meal. Whatever it grows — a tree, a
    // huge mushroom, a crop's next stage — arrives as a "placement", but nobody built it.
    // Decided afresh at the start of every hand's click, so it can't carry over to the
    // block in the other hand (bone meal on a block that can't grow passes the click on
    // to the off hand) or to any later click.
    private static final Set<UUID> USING_BONE_MEAL = new HashSet<>();

    /**
     * Remembers what a player builds. LOWEST: after claim and protection mods, so a
     * refused placement isn't recorded. Only blocks put into open space (air, water,
     * tall grass…) count — the same event fires when a tool changes a block in place
     * (stripping a log, tilling, waxing), and that block is still the natural one.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        if (USING_BONE_MEAL.contains(player.getUUID())) return; // it grew; nobody built it
        if (event instanceof BlockEvent.EntityMultiPlaceEvent multi) {
            for (BlockSnapshot snap : multi.getReplacedBlockSnapshots()) markBuilt(level, snap);
        } else {
            markBuilt(level, event.getBlockSnapshot());
        }
    }

    private static void markBuilt(ServerLevel level, BlockSnapshot snap) {
        BlockState replaced = snap.getState();
        if (!replaced.isAir() && !replaced.canBeReplaced()) return; // changed in place by a tool
        PlacedBlockTracker.markPlaced(level, snap.getPos(), level.getBlockState(snap.getPos()));
    }

    /** Each hand's click on a block starts here, before anything it does is placed. */
    @SubscribeEvent(priority = EventPriority.HIGHEST, receiveCanceled = true)
    public static void onClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getEntity() instanceof ServerPlayer player) noteHeld(player, event.getItemStack());
    }

    /** …and each hand's click in the air (after the block click passes) here. */
    @SubscribeEvent(priority = EventPriority.HIGHEST, receiveCanceled = true)
    public static void onClickItem(PlayerInteractEvent.RightClickItem event) {
        if (event.getEntity() instanceof ServerPlayer player) noteHeld(player, event.getItemStack());
    }

    private static void noteHeld(ServerPlayer player, ItemStack stack) {
        if (stack.getItem() instanceof BoneMealItem) USING_BONE_MEAL.add(player.getUUID());
        else USING_BONE_MEAL.remove(player.getUUID());
    }

    /**
     * Cobblestone, stone, obsidian and basalt made where lava meets water are a
     * generator's output, not rock from the world: they're remembered like a placed
     * block, so a cobblestone generator isn't an endless Mining farm.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onFluidPlace(BlockEvent.FluidPlaceBlockEvent event) {
        if (event.getLevel() instanceof ServerLevel level) {
            PlacedBlockTracker.markPlaced(level, event.getPos(), event.getNewState());
        }
    }

    /** A placed block a piston pushes stays "placed" where it lands. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onPiston(PistonEvent.Pre event) {
        if (!event.getPistonMoveType().isExtend) return; // pulls: see onPistonPulled
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        PistonStructureResolver resolver = event.getStructureHelper();
        if (resolver == null || !resolver.resolve()) return;
        PlacedBlockTracker.pistonMove(level, resolver.getToPush(), resolver.getToDestroy(),
            resolver.getPushDirection());
    }

    /**
     * A sticky piston's pull. Before it happens the piston head is still in the way, so
     * the pull can't be worked out in advance; afterwards every pulled block is a
     * just-started moving block one step closer to the piston, found by walking them
     * from where the head was. Without this, pulling a placed ore one block cleared its
     * mark — mine it for XP and Fortune, place it again, forever.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onPistonPulled(PistonEvent.Post event) {
        if (event.getPistonMoveType().isExtend || !(event.getLevel() instanceof ServerLevel level)) return;
        Direction facing = event.getDirection();
        BlockPos start = event.getPos().relative(facing);
        List<BlockPos> landed = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        queue.add(start);
        seen.add(start);
        while (!queue.isEmpty() && landed.size() < PULL_SEARCH_CAP) {
            BlockPos pos = queue.poll();
            if (!isFreshPull(level, pos, facing) || !PlacedBlockTracker.claimMoved(level, pos)) continue;
            landed.add(pos);
            for (Direction d : Direction.values()) {
                BlockPos next = pos.relative(d);
                if (seen.add(next)) queue.add(next);
            }
        }
        if (!landed.isEmpty()) PlacedBlockTracker.pullMove(level, landed, facing);
    }

    /**
     * A block this pull just set moving. getProgress(1) is how far it had got at its last
     * tick: 0 only until its first tick, which comes later in this same server tick — so
     * a block a neighbouring piston pulled the tick before (still moving, already ticked
     * once) isn't mistaken for one of ours and moved a second time.
     */
    private static boolean isFreshPull(ServerLevel level, BlockPos pos, Direction facing) {
        return level.isLoaded(pos)
            && level.getBlockEntity(pos) instanceof PistonMovingBlockEntity moving
            && !moving.isSourcePiston() && !moving.isExtending()
            && moving.getDirection() == facing && moving.getProgress(1f) == 0f;
    }

    /**
     * Blocks an explosion destroys are gone, so their spots are forgotten — but only
     * once the tick is over and only where the block really changed: the list also
     * holds blocks it never breaks (wind charges, mobs when mobGriefing is off, blocks a
     * protection mod spares), and forgetting those let a wind charge launder a placed
     * block. LOWEST, so the list is final.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onExplosion(ExplosionEvent.Detonate event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        Explosion.BlockInteraction how = event.getExplosion().getBlockInteraction();
        if (how == Explosion.BlockInteraction.KEEP || how == Explosion.BlockInteraction.TRIGGER_BLOCK) return;
        PlacedBlockTracker.explosion(level, event.getAffectedBlocks());
    }

    /**
     * Placed sand or gravel that starts to fall carries its "placed" mark with it… Only
     * a block that just left its spot: a falling block from a command or another mod
     * has no real start (it reads 0,0,0, maybe in a chunk nobody has loaded).
     */
    @SubscribeEvent
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() || !(event.getLevel() instanceof ServerLevel level)) return;
        if (!(event.getEntity() instanceof FallingBlockEntity falling)) return;
        BlockPos start = falling.getStartPos();
        if (!start.equals(falling.blockPosition()) || !level.isLoaded(start)) return;
        if (PlacedBlockTracker.forget(level, start)) falling.getPersistentData().putBoolean(PLACED_FALL, true);
    }

    /**
     * …and lands with it: the spot it lands on takes its mark exactly, so dropping a
     * placed block doesn't launder it, and natural sand landing where a placed block
     * once was (burned, popped off) doesn't pick up that old mark.
     */
    @SubscribeEvent
    public static void onEntityLeave(EntityLeaveLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        if (!(event.getEntity() instanceof FallingBlockEntity falling)) return;
        if (falling.getRemovalReason() != Entity.RemovalReason.DISCARDED) return; // unloaded mid-air, not landed
        BlockPos at = falling.blockPosition();
        if (!level.getBlockState(at).is(falling.getBlockState().getBlock())) return; // broke instead of landing
        if (falling.getPersistentData().getBoolean(PLACED_FALL)) PlacedBlockTracker.remember(level, at);
        else PlacedBlockTracker.forget(level, at);
    }

    /** Tags mobs from spawners, buckets, eggs and commands; see {@link MobOrigin}. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onFinalizeSpawn(FinalizeSpawnEvent event) {
        switch (event.getSpawnType()) {
            case SPAWNER, BUCKET -> MobOrigin.mark(event.getEntity(), MobOrigin.FARMED);
            case SPAWN_EGG, DISPENSER, COMMAND -> MobOrigin.mark(event.getEntity(), MobOrigin.CONJURED);
            default -> { }
        }
    }

    /** Bred animals are farmed. LOWEST, so a mod that swaps the baby has done so. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onBaby(BabyEntitySpawnEvent event) {
        if (event.getChild() != null) MobOrigin.mark(event.getChild(), MobOrigin.FARMED);
    }

    /** A mob that turns into another keeps its origin: a spawner zombie that drowns is still a farmed drowned. */
    @SubscribeEvent
    public static void onConvert(LivingConversionEvent.Post event) {
        MobOrigin.copy(event.getEntity(), event.getOutcome());
    }

    /** A slime or magma cube's children come from the same place it did. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onSplit(MobSplitEvent event) {
        for (Mob child : event.getChildren()) MobOrigin.copy(event.getParent(), child);
    }

    @SubscribeEvent
    public static void onServerTickEnd(ServerTickEvent.Post event) {
        PlacedBlockTracker.endTick();
        if (!USING_BONE_MEAL.isEmpty()) USING_BONE_MEAL.clear();
    }

    /**
     * Farm guards outlive a logout on purpose (relogging mustn't reset them); they're
     * dropped with everything else kept in memory when the server stops — singleplayer
     * reuses this JVM for the next world.
     */
    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        PlacedBlockTracker.clearAll();
        FarmGuards.clearAll();
        USING_BONE_MEAL.clear();
    }
}

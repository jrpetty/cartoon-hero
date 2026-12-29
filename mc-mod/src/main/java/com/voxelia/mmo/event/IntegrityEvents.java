package com.voxelia.mmo.event;

import com.voxelia.mmo.VoxeliaMMO;
import com.voxelia.mmo.progression.FarmGuards;
import com.voxelia.mmo.progression.MobOrigin;
import com.voxelia.mmo.progression.PlacedBlockTracker;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.block.piston.PistonStructureResolver;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.BabyEntitySpawnEvent;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.level.PistonEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Keeps XP honest on a multiplayer server: remembers which blocks players placed
 * (through pistons, explosions and falling sand too), and tags mobs by where they
 * came from. The XP handlers read both — see {@link PlacedBlockTracker} and
 * {@link MobOrigin}.
 */
@EventBusSubscriber(modid = VoxeliaMMO.MOD_ID)
public final class IntegrityEvents {
    private IntegrityEvents() {}

    private static final String PLACED_FALL = "voxelia_placed_fall";

    // LOWEST: after claim/protection mods, so a refused placement isn't recorded.
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer)) return;
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        PlacedBlockTracker.markPlaced(level, event.getPos(), event.getPlacedBlock());
    }

    /** A placed block pushed by a piston stays "placed" where it lands. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onPiston(PistonEvent.Pre event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        PistonStructureResolver resolver = event.getStructureHelper();
        if (resolver == null || !resolver.resolve()) return;
        PlacedBlockTracker.pistonMove(level, resolver.getToPush(), resolver.getToDestroy(),
            resolver.getPushDirection());
    }

    /** Blown-up blocks are gone; forget them so the spot doesn't stay marked. */
    @SubscribeEvent
    public static void onExplosion(ExplosionEvent.Detonate event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        for (BlockPos pos : event.getAffectedBlocks()) PlacedBlockTracker.forget(level, pos);
    }

    /**
     * Placed sand or gravel that starts to fall carries its "placed" mark with it…
     */
    @SubscribeEvent
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() || !(event.getLevel() instanceof ServerLevel level)) return;
        if (event.getEntity() instanceof FallingBlockEntity falling
            && PlacedBlockTracker.forget(level, falling.getStartPos())) {
            falling.getPersistentData().putBoolean(PLACED_FALL, true);
        }
    }

    /** …and is marked again where it lands, so dropping it doesn't launder it. */
    @SubscribeEvent
    public static void onEntityLeave(EntityLeaveLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        if (!(event.getEntity() instanceof FallingBlockEntity falling)) return;
        if (falling.getRemovalReason() != Entity.RemovalReason.DISCARDED) return; // unloaded mid-air, not landed
        if (!falling.getPersistentData().getBoolean(PLACED_FALL)) return;
        BlockPos at = falling.blockPosition();
        if (level.getBlockState(at).is(falling.getBlockState().getBlock())) PlacedBlockTracker.remember(level, at);
    }

    /** Tags mobs from spawners, buckets, eggs and commands; see {@link MobOrigin}. */
    @SubscribeEvent
    public static void onFinalizeSpawn(FinalizeSpawnEvent event) {
        switch (event.getSpawnType()) {
            case SPAWNER, BUCKET -> MobOrigin.mark(event.getEntity(), MobOrigin.FARMED);
            case SPAWN_EGG, DISPENSER, COMMAND -> MobOrigin.mark(event.getEntity(), MobOrigin.CONJURED);
            default -> { }
        }
    }

    /** Bred animals are farmed. */
    @SubscribeEvent
    public static void onBaby(BabyEntitySpawnEvent event) {
        if (event.getChild() != null) MobOrigin.mark(event.getChild(), MobOrigin.FARMED);
    }

    @SubscribeEvent
    public static void onServerTickEnd(ServerTickEvent.Post event) {
        PlacedBlockTracker.endTick();
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        FarmGuards.forget(event.getEntity().getUUID());
    }
}

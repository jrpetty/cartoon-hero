package dev.structint.event;

import dev.structint.StructuralIntegrityMod;
import dev.structint.world.ModAttachments;
import dev.structint.world.StructuralManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.level.PistonEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * Bridges vanilla/NeoForge game events to the {@link StructuralManager}. All work is
 * server-side only; the client never runs the structural rules.
 *
 * <p>Hooks used:
 * <ul>
 *   <li>{@link BlockEvent.EntityPlaceEvent} — a player placed a block → it joins the system;</li>
 *   <li>{@link BlockEvent.NeighborNotifyEvent} — any block change that updates its neighbours
 *       (breaking, explosions, fire, fluids, commands, snow) → re-check what it affected;</li>
 *   <li>{@link PistonEvent} — pistons move blocks without neighbour updates → carry player
 *       ownership along with the moved blocks and re-check once they land;</li>
 *   <li>{@link EntityLeaveLevelEvent} — a collapsed block landed → it stays a player block;</li>
 *   <li>{@link LevelTickEvent.Post} — drain the per-level work queues under budget;</li>
 *   <li>{@link LevelEvent.Unload} — drop per-level state.</li>
 * </ul>
 */
@EventBusSubscriber(modid = StructuralIntegrityMod.MODID)
public final class StructuralEventHandler {

    /**
     * Lowest priority, and only if nobody cancelled it: claim and protection mods cancel
     * placements, and a cancelled placement must not leave a block marked as the player's.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.isCanceled() || !(event.getLevel() instanceof ServerLevel level)
                || !(event.getEntity() instanceof Player)) {
            return; // only players build; an enderman's dropped block is part of the landscape
        }
        if (event instanceof BlockEvent.EntityMultiPlaceEvent multi) {
            // Beds, doors and tall plants place several cells at once: every one is the player's.
            for (BlockSnapshot part : multi.getReplacedBlockSnapshots()) {
                BlockPos pos = part.getPos();
                StructuralManager.onBlockPlaced(level, pos, level.getBlockState(pos));
            }
            return;
        }
        StructuralManager.onBlockPlaced(level, event.getPos(), event.getPlacedBlock());
    }

    /** Sees the change even if a listener cancels the neighbour updates — the block still changed. */
    @SubscribeEvent(receiveCanceled = true)
    public static void onNeighborNotify(BlockEvent.NeighborNotifyEvent event) {
        if (event.getLevel() instanceof ServerLevel level) {
            StructuralManager.onNeighborNotify(level, event.getPos(), event.getState());
        }
    }

    /** Fires only for a move that actually happened (never after a cancelled Pre). */
    @SubscribeEvent
    public static void onPistonMoved(PistonEvent.Post event) {
        if (event.getLevel() instanceof ServerLevel level) {
            StructuralManager.onPistonMoved(level, event.getPos());
        }
    }

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (event.getLevel() instanceof ServerLevel level) {
            StructuralManager.tick(level);
        }
    }

    @SubscribeEvent
    public static void onFallingBlockLanded(EntityLeaveLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        if (!(event.getEntity() instanceof FallingBlockEntity falling)) {
            return;
        }
        if (!falling.getData(ModAttachments.FROM_COLLAPSE.get())) {
            return; // not one of ours (a normal sand/gravel fall)
        }
        // The entity removes itself in the same tick it places its block, so the block is present
        // now. Re-mark it as player-managed at its resting position.
        StructuralManager.onCollapsedBlockLanded(level, falling.blockPosition(), falling.getBlockState());
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) {
            StructuralManager.forget(level);
        }
    }

    private StructuralEventHandler() {
    }
}

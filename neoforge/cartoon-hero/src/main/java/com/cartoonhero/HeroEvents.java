package com.cartoonhero;

import com.cartoonhero.network.HeroStatusPayload;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Server-side game events that drive {@link HeroAbilities}. */
final class HeroEvents {
    private HeroEvents() {
    }

    static void register(IEventBus bus) {
        bus.addListener(HeroEvents::onPlayerTick);
        bus.addListener(HeroEvents::onFall);
        bus.addListener(HeroEvents::onLogin);
        bus.addListener(HeroEvents::onRespawn);
        bus.addListener(HeroEvents::onChangeDimension);
        bus.addListener(HeroEvents::onStartTracking);
    }

    private static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!event.getEntity().level().isClientSide()) {
            HeroAbilities.serverTick(event.getEntity());
        }
    }

    private static void onFall(LivingFallEvent event) {
        if (event.getEntity() instanceof Player player && !player.level().isClientSide() && HeroAbilities.absorbsFall(player)) {
            event.setCanceled(true);
        }
    }

    // The client keeps its own copy of the hero state on the local player, which is
    // rebuilt on login, respawn and dimension change: resend the truth each time.
    private static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        resync(event.getEntity());
    }

    private static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        resync(event.getEntity());
    }

    private static void onChangeDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        resync(event.getEntity());
    }

    private static void resync(Player player) {
        if (player instanceof ServerPlayer serverPlayer) {
            HeroAbilities.sync(serverPlayer);
            PacketDistributor.sendToPlayer(serverPlayer, new HeroStatusPayload(serverPlayer.getId(), HeroAbilities.isHero(serverPlayer)));
        }
    }

    /** Whoever starts seeing a player learns whether to draw their cape (also clearing any stale answer). */
    private static void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.getTarget() instanceof Player target && event.getEntity() instanceof ServerPlayer tracker) {
            PacketDistributor.sendToPlayer(tracker, new HeroStatusPayload(target.getId(), HeroAbilities.isHero(target)));
        }
    }
}

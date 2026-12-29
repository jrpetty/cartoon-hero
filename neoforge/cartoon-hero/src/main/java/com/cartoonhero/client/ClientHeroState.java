package com.cartoonhero.client;

import com.cartoonhero.HeroAbilities;

import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;

/** Which players this client should draw as heroes (caped). */
public final class ClientHeroState {
    private static final IntSet HERO_IDS = new IntOpenHashSet();

    private ClientHeroState() {
    }

    static void setHero(int entityId, boolean hero) {
        if (hero) {
            HERO_IDS.add(entityId);
        } else {
            HERO_IDS.remove(entityId);
        }
    }

    /** The local player's own effects are synced, so they need no packet; everyone else does. */
    static boolean isHero(Player player) {
        return HeroAbilities.isHero(player) || HERO_IDS.contains(player.getId());
    }

    static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        HERO_IDS.clear();
    }
}

package com.cartoonhero.client;

import com.cartoonhero.HeroAbilities;
import com.cartoonhero.network.HeroEnergyPayload;
import com.cartoonhero.network.HeroStatusPayload;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

/** Client-bound packet handlers. Only ever invoked on the client's main thread. */
public final class ClientPayloadHandlers {
    private ClientPayloadHandlers() {
    }

    public static void energy(HeroEnergyPayload payload) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null) {
            HeroAbilities.acceptSync(player, payload.energy(), payload.regenDelay(), payload.ackSeq());
        }
    }

    public static void status(HeroStatusPayload payload) {
        ClientHeroState.setHero(payload.entityId(), payload.active());
    }
}

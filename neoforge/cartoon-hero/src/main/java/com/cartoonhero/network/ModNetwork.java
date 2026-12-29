package com.cartoonhero.network;

import com.cartoonhero.HeroAbilities;
import com.cartoonhero.client.ClientPayloadHandlers;

import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class ModNetwork {
    private static final String PROTOCOL_VERSION = "1";

    private ModNetwork() {
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar(PROTOCOL_VERSION);
        registrar.playToServer(AbilityPayload.TYPE, AbilityPayload.STREAM_CODEC,
                (payload, context) -> HeroAbilities.handleRequest(context.player(), payload.ability(), payload.seq()));
        // Lambdas, not method references: the client handler class must only be
        // resolved when a packet actually arrives, which never happens on a dedicated server.
        registrar.playToClient(HeroEnergyPayload.TYPE, HeroEnergyPayload.STREAM_CODEC,
                (payload, context) -> ClientPayloadHandlers.energy(payload));
        registrar.playToClient(HeroStatusPayload.TYPE, HeroStatusPayload.STREAM_CODEC,
                (payload, context) -> ClientPayloadHandlers.status(payload));
    }
}

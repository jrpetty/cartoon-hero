package com.cartoonhero.network;

import com.cartoonhero.CartoonHero;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to client: the authoritative hero energy reading for the local player.
 *
 * @param regenDelay ticks until energy starts refilling, so the client's own regen prediction lines up
 * @param ackSeq     the latest move request the server had handled when it took this reading
 */
public record HeroEnergyPayload(float energy, int regenDelay, int ackSeq) implements CustomPacketPayload {
    public static final Type<HeroEnergyPayload> TYPE = new Type<>(CartoonHero.id("energy"));
    public static final StreamCodec<FriendlyByteBuf, HeroEnergyPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.FLOAT, HeroEnergyPayload::energy,
            ByteBufCodecs.VAR_INT, HeroEnergyPayload::regenDelay,
            ByteBufCodecs.VAR_INT, HeroEnergyPayload::ackSeq,
            HeroEnergyPayload::new);

    @Override
    public Type<HeroEnergyPayload> type() {
        return TYPE;
    }
}

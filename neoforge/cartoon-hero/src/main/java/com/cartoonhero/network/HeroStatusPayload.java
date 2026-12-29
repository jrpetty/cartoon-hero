package com.cartoonhero.network;

import com.cartoonhero.CartoonHero;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to client: whether a player is in Hero Mode. Status effects of other
 * players are not synced by vanilla, yet every viewer needs this to draw the cape.
 */
public record HeroStatusPayload(int entityId, boolean active) implements CustomPacketPayload {
    public static final Type<HeroStatusPayload> TYPE = new Type<>(CartoonHero.id("status"));
    public static final StreamCodec<FriendlyByteBuf, HeroStatusPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, HeroStatusPayload::entityId,
            ByteBufCodecs.BOOL, HeroStatusPayload::active,
            HeroStatusPayload::new);

    @Override
    public Type<HeroStatusPayload> type() {
        return TYPE;
    }
}

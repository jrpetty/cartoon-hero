package com.cartoonhero.network;

import com.cartoonhero.CartoonHero;
import com.cartoonhero.HeroAbility;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.codec.NeoForgeStreamCodecs;

/**
 * Client to server: "I just performed this move." The client has already moved;
 * the server validates, charges energy and applies the consequences.
 *
 * @param seq the client's move counter, echoed back so stale energy readings can be ignored
 */
public record AbilityPayload(HeroAbility ability, int seq) implements CustomPacketPayload {
    public static final Type<AbilityPayload> TYPE = new Type<>(CartoonHero.id("ability"));
    public static final StreamCodec<FriendlyByteBuf, AbilityPayload> STREAM_CODEC = StreamCodec.composite(
            NeoForgeStreamCodecs.enumCodec(HeroAbility.class), AbilityPayload::ability,
            ByteBufCodecs.VAR_INT, AbilityPayload::seq,
            AbilityPayload::new);

    @Override
    public Type<AbilityPayload> type() {
        return TYPE;
    }
}

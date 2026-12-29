package com.jrpetty.aztecabyss.network;

import com.jrpetty.aztecabyss.AztecAbyssConstants;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/**
 * Server -> client: the gods are offering, and these are the cards.
 *
 * @param cards   each a blessing's ordinal times eight plus the rank it would become
 * @param rerolls how many times the player may still ask for others
 * @param ticks   how long before the gods choose for them
 * @param opening true for the first offer of a run, which is choosing a patron
 */
public record BlessingOfferPayload(List<Integer> cards, int rerolls, int ticks, boolean opening)
        implements CustomPacketPayload {

    public static final Type<BlessingOfferPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(AztecAbyssConstants.MOD_ID, "blessing_offer"));

    public static final StreamCodec<RegistryFriendlyByteBuf, BlessingOfferPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()), BlessingOfferPayload::cards,
                    ByteBufCodecs.VAR_INT, BlessingOfferPayload::rerolls,
                    ByteBufCodecs.VAR_INT, BlessingOfferPayload::ticks,
                    ByteBufCodecs.BOOL, BlessingOfferPayload::opening,
                    BlessingOfferPayload::new);

    @Override
    public Type<BlessingOfferPayload> type() {
        return TYPE;
    }
}

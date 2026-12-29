package com.jrpetty.aztecabyss.network;

import com.jrpetty.aztecabyss.AztecAbyssConstants;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Client -> server: the card taken, 0 to 2, or one of the two requests below.
 *
 * <p>Only an index travels. What the cards were is the server's to know, so
 * there is nothing here a client could ask for that it was not offered.
 */
public record BlessingChoicePayload(int choice) implements CustomPacketPayload {

    /** Spend a reroll: other cards, please. */
    public static final int REROLL = 10;
    /** Show me the offer again - the key, after the screen was closed. */
    public static final int REOPEN = 11;

    public static final Type<BlessingChoicePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(AztecAbyssConstants.MOD_ID, "blessing_choice"));

    public static final StreamCodec<RegistryFriendlyByteBuf, BlessingChoicePayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, BlessingChoicePayload::choice,
                    BlessingChoicePayload::new);

    @Override
    public Type<BlessingChoicePayload> type() {
        return TYPE;
    }
}

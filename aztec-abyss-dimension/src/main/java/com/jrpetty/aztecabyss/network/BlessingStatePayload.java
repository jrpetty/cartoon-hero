package com.jrpetty.aztecabyss.network;

import com.jrpetty.aztecabyss.AztecAbyssConstants;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/**
 * Server -> client: what this player is carrying, in the order it was taken.
 *
 * @param held    each a blessing's ordinal times eight plus its rank; empty when the run is over
 * @param pending whether an offer is waiting to be answered
 */
public record BlessingStatePayload(List<Integer> held, boolean pending) implements CustomPacketPayload {

    public static final Type<BlessingStatePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(AztecAbyssConstants.MOD_ID, "blessing_state"));

    public static final StreamCodec<RegistryFriendlyByteBuf, BlessingStatePayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()), BlessingStatePayload::held,
                    ByteBufCodecs.BOOL, BlessingStatePayload::pending,
                    BlessingStatePayload::new);

    @Override
    public Type<BlessingStatePayload> type() {
        return TYPE;
    }
}

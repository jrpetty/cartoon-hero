package com.voxelia.mmo.network;

import com.voxelia.mmo.VoxeliaMMO;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Client -> server: refund every talent point spent in one skill (Skill ordinal). */
public record RefundTalentsPacket(int skill) implements CustomPacketPayload {

    public static final Type<RefundTalentsPacket> TYPE =
        new Type<>(ResourceLocation.fromNamespaceAndPath(VoxeliaMMO.MOD_ID, "refund_talents"));

    public static final StreamCodec<RegistryFriendlyByteBuf, RefundTalentsPacket> STREAM_CODEC =
        StreamCodec.composite(
            ByteBufCodecs.VAR_INT, RefundTalentsPacket::skill,
            RefundTalentsPacket::new);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }

    public static void handle(RefundTalentsPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                VoxeliaNetwork.handleRefundTalents(player, packet.skill());
            }
        });
    }
}

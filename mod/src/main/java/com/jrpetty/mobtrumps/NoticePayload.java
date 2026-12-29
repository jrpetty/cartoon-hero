package com.jrpetty.mobtrumps;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server -> client: something worth telling the player, shown as a card in the
 * corner of the screen. See {@link Notice}.
 *
 * @param key   notices with the same non-empty key replace each other in place
 * @param icon  item id drawn beside the words
 * @param color of the title and the frame, as 0xRRGGBB
 */
public record NoticePayload(String key, String icon, String title, String text, int color)
        implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<NoticePayload> TYPE =
            new CustomPacketPayload.Type<>(
                    ResourceLocation.fromNamespaceAndPath(MobTrumps.MODID, "notice"));

    public static final StreamCodec<ByteBuf, NoticePayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.STRING_UTF8, NoticePayload::key,
                    ByteBufCodecs.STRING_UTF8, NoticePayload::icon,
                    ByteBufCodecs.STRING_UTF8, NoticePayload::title,
                    ByteBufCodecs.STRING_UTF8, NoticePayload::text,
                    ByteBufCodecs.INT, NoticePayload::color,
                    NoticePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}

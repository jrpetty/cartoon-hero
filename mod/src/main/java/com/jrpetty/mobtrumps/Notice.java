package com.jrpetty.mobtrumps;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Tells a player something without using chat: a small card slides into the
 * corner of the screen, over whatever they have open, and leaves by itself.
 */
public final class Notice {

    public static final int GOLD = 0xFFD54A;
    public static final int GREEN = 0x55E06A;
    public static final int RED = 0xF0857D;
    public static final int VIOLET = 0xD9A5FF;
    public static final int GREY = 0xC9C3B4;

    private Notice() {
    }

    /** A moment of its own; several stack up under each other. */
    static void send(ServerPlayer player, ItemLike icon, int color, String title, String text) {
        send(player, "", icon, color, title, text);
    }

    /** One that takes the place of the last with this key, for things done many times in a row. */
    static void send(ServerPlayer player, String key, ItemLike icon, int color, String title, String text) {
        PacketDistributor.sendToPlayer(player, new NoticePayload(key,
                BuiltInRegistries.ITEM.getKey(new ItemStack(icon).getItem()).toString(), title, text, color));
    }
}

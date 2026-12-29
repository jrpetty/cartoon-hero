package com.jrpetty.aztecabyss.network;

import com.jrpetty.aztecabyss.AztecAbyssConstants;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/**
 * Server -> client: everything this player hit this tick, in one message.
 *
 * <p>Two numbers a hit: the entity, and its damage in quarters with the flags
 * underneath. A blade through a crowd or a chain of lightning is a dozen hits
 * in a tick, and a dozen packets for that would be silly.
 */
public record CombatFeedPayload(List<Integer> hits) implements CustomPacketPayload {

    public static final int CRIT = 1;
    public static final int KILL = 2;
    /** Not the player's own swing: a chain, a burst, a bolt. */
    public static final int ECHO = 4;
    public static final int HEAD = 8;
    public static final int BOSS = 16;
    private static final int FLAG_BITS = 5;

    public static int pack(float damage, int flags) {
        int quarters = Math.max(0, Math.min(0x3FFFFF, Math.round(damage * 4.0f)));
        return (quarters << FLAG_BITS) | (flags & ((1 << FLAG_BITS) - 1));
    }

    public static float damage(int packed) {
        return (packed >>> FLAG_BITS) / 4.0f;
    }

    public static int flags(int packed) {
        return packed & ((1 << FLAG_BITS) - 1);
    }

    public static final Type<CombatFeedPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(AztecAbyssConstants.MOD_ID, "combat_feed"));

    public static final StreamCodec<RegistryFriendlyByteBuf, CombatFeedPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()), CombatFeedPayload::hits,
                    CombatFeedPayload::new);

    @Override
    public Type<CombatFeedPayload> type() {
        return TYPE;
    }
}

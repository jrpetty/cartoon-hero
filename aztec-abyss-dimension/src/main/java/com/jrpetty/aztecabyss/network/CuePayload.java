package com.jrpetty.aztecabyss.network;

import com.jrpetty.aztecabyss.AztecAbyssConstants;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server -> client: something worth feeling just happened.
 *
 * <p>One small message for every beat the client dresses up on its own - a boss
 * winding up, the slam landing, a nova going off. The server says what and
 * where and how hard; the client answers with the animation, the shake of the
 * camera and the flash in the sky. Nothing in the game's rules reads it.
 *
 * @param cue      one of the constants below
 * @param entityId whose moment it is, or -1 for nobody's
 * @param packed   how hard it hits, in hundredths, under how many ticks it lasts; see {@link #strength} and {@link #ticks}
 */
public record CuePayload(int cue, int entityId, float x, float y, float z, int packed)
        implements CustomPacketPayload {

    public static final int BOSS_ARRIVES = 1;
    public static final int BOSS_WINDUP = 2;
    public static final int BOSS_SLAM = 3;
    public static final int BOSS_ROAR = 4;
    public static final int BOSS_ENRAGE = 5;
    public static final int BOSS_FALLS = 6;
    public static final int NOVA = 7;
    public static final int BURST = 8;
    public static final int LIGHTNING = 9;
    public static final int BOSS_LEAP = 10;
    public static final int BOSS_CAST = 11;

    public CuePayload(int cue, int entityId, double x, double y, double z, float strength, int ticks) {
        this(cue, entityId, (float) x, (float) y, (float) z,
                (Math.max(0, Math.min(0xFFFF, ticks)) << 8) | Math.max(0, Math.min(255, Math.round(strength * 100))));
    }

    public float strength() {
        return (packed & 0xFF) / 100.0f;
    }

    public int ticks() {
        return (packed >> 8) & 0xFFFF;
    }

    public static final Type<CuePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(AztecAbyssConstants.MOD_ID, "cue"));

    public static final StreamCodec<RegistryFriendlyByteBuf, CuePayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, CuePayload::cue,
                    ByteBufCodecs.VAR_INT, CuePayload::entityId,
                    ByteBufCodecs.FLOAT, CuePayload::x,
                    ByteBufCodecs.FLOAT, CuePayload::y,
                    ByteBufCodecs.FLOAT, CuePayload::z,
                    ByteBufCodecs.VAR_INT, CuePayload::packed,
                    CuePayload::new);

    @Override
    public Type<CuePayload> type() {
        return TYPE;
    }
}

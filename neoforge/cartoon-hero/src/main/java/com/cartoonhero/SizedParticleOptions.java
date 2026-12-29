package com.cartoonhero;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Particle options carrying a single size, shared by the POW word (its scale)
 * and the shockwave ring (its radius in blocks). Modelled on vanilla's
 * {@code ColorParticleOption}: one record type, codecs bound per particle type.
 */
public record SizedParticleOptions(ParticleType<SizedParticleOptions> type, float size) implements ParticleOptions {
    public static MapCodec<SizedParticleOptions> codec(ParticleType<SizedParticleOptions> type) {
        return Codec.FLOAT.fieldOf("size").xmap(size -> new SizedParticleOptions(type, size), SizedParticleOptions::size);
    }

    public static StreamCodec<RegistryFriendlyByteBuf, SizedParticleOptions> streamCodec(ParticleType<SizedParticleOptions> type) {
        return ByteBufCodecs.FLOAT.<RegistryFriendlyByteBuf>cast()
                .map(size -> new SizedParticleOptions(type, size), SizedParticleOptions::size);
    }

    @Override
    public ParticleType<SizedParticleOptions> getType() {
        return type;
    }
}

package com.cartoonhero;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModParticles {
    public static final DeferredRegister<ParticleType<?>> PARTICLES = DeferredRegister.create(Registries.PARTICLE_TYPE, CartoonHero.MODID);

    /** Ambient Hero Mode glitter, emitted by the effect itself (it ignores the velocity vanilla passes). */
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> HERO_AURA =
            PARTICLES.register("hero_aura", () -> new SimpleParticleType(false));
    /** The same glitter, but flung along its spawn velocity: transform bursts, dash trails. */
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> HERO_SPARKLE =
            PARTICLES.register("hero_sparkle", () -> new SimpleParticleType(false));
    /** Comic "POW!"-style impact word; size is the on-screen scale. Always shown, even on minimal particles. */
    public static final DeferredHolder<ParticleType<?>, ParticleType<SizedParticleOptions>> POW = sized("pow");
    /** Flat ring that expands to the shockwave's real radius, so players can read the hit area. */
    public static final DeferredHolder<ParticleType<?>, ParticleType<SizedParticleOptions>> SHOCKWAVE = sized("shockwave");

    private ModParticles() {
    }

    private static DeferredHolder<ParticleType<?>, ParticleType<SizedParticleOptions>> sized(String name) {
        return PARTICLES.register(name, () -> new ParticleType<SizedParticleOptions>(true) {
            private final MapCodec<SizedParticleOptions> codec = SizedParticleOptions.codec(this);
            private final StreamCodec<RegistryFriendlyByteBuf, SizedParticleOptions> streamCodec = SizedParticleOptions.streamCodec(this);

            @Override
            public MapCodec<SizedParticleOptions> codec() {
                return codec;
            }

            @Override
            public StreamCodec<? super RegistryFriendlyByteBuf, SizedParticleOptions> streamCodec() {
                return streamCodec;
            }
        });
    }
}

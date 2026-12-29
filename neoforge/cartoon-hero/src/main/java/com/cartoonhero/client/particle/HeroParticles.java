package com.cartoonhero.client.particle;

import com.cartoonhero.ModParticles;

import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;

/** Binds each Cartoon Hero particle type to its renderer and sprite set. */
public final class HeroParticles {
    private HeroParticles() {
    }

    public static void registerProviders(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(ModParticles.POW.get(), PowParticle.Provider::new);
        event.registerSpriteSet(ModParticles.SHOCKWAVE.get(), ShockwaveParticle.Provider::new);
        event.registerSpriteSet(ModParticles.HERO_AURA.get(), sprites -> new SparkleParticle.Provider(sprites, true));
        event.registerSpriteSet(ModParticles.HERO_SPARKLE.get(), sprites -> new SparkleParticle.Provider(sprites, false));
    }
}

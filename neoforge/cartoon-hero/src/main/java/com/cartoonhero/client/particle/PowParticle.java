package com.cartoonhero.client.particle;

import com.cartoonhero.SizedParticleOptions;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.client.renderer.LightTexture;

/**
 * A comic impact word (POW!, BAM!, WHAM!, BOOM!) that pops in with an elastic
 * overshoot, hangs tilted for a beat, then shrinks away. Always full-bright,
 * because a cartoon sound effect doesn't care about the lighting.
 */
public class PowParticle extends TextureSheetParticle {
    private static final float POP_END = 0.22F;
    private static final float SHRINK_START = 0.8F;
    private final float baseSize;

    PowParticle(ClientLevel level, double x, double y, double z, SpriteSet sprites, float size) {
        super(level, x, y, z);
        pickSprite(sprites);
        baseSize = size;
        lifetime = 20;
        gravity = 0.0F;
        friction = 0.9F;
        hasPhysics = false;
        xd = 0.0;
        yd = 0.03;
        zd = 0.0;
        roll = (random.nextFloat() - 0.5F) * 0.6F;
        oRoll = roll;
    }

    @Override
    public float getQuadSize(float partialTick) {
        float t = (age + partialTick) / lifetime;
        if (t < POP_END) {
            return baseSize * easeOutBack(t / POP_END);
        }
        if (t > SHRINK_START) {
            return baseSize * Math.max(0.0F, 1.0F - (t - SHRINK_START) / (1.0F - SHRINK_START));
        }
        return baseSize;
    }

    /** Overshoots past 1 before settling: the "boing" of the pop. */
    private static float easeOutBack(float p) {
        float c1 = 2.2F;
        float c3 = c1 + 1.0F;
        float q = p - 1.0F;
        return 1.0F + c3 * q * q * q + c1 * q * q;
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    @Override
    protected int getLightColor(float partialTick) {
        return LightTexture.FULL_BRIGHT;
    }

    public record Provider(SpriteSet sprites) implements ParticleProvider<SizedParticleOptions> {
        @Override
        public Particle createParticle(SizedParticleOptions options, ClientLevel level, double x, double y, double z,
                                       double xd, double yd, double zd) {
            return new PowParticle(level, x, y, z, sprites, options.size());
        }
    }
}

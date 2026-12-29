package com.cartoonhero.client.particle;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.particles.SimpleParticleType;

/**
 * A twinkling four-point star in one of the hero palette's colours. The sprite
 * is white so it can be tinted; over its life it grows from a pinpoint into a
 * long star and fades back.
 */
public class SparkleParticle extends TextureSheetParticle {
    private static final float[][] TINTS = {
            {1.0F, 0.85F, 0.3F},   // gold
            {1.0F, 1.0F, 1.0F},    // white
            {0.55F, 0.95F, 1.0F},  // cyan
            {1.0F, 0.62F, 0.85F},  // pink
    };
    private final SpriteSet sprites;

    SparkleParticle(ClientLevel level, double x, double y, double z, double xd, double yd, double zd,
                    SpriteSet sprites, boolean ambient) {
        super(level, x, y, z);
        this.sprites = sprites;
        if (ambient) {
            // Vanilla hands effect particles a fixed (1, 1, 1) velocity; an aura just drifts up instead.
            this.xd = (random.nextDouble() - 0.5) * 0.02;
            this.yd = 0.03 + random.nextDouble() * 0.03;
            this.zd = (random.nextDouble() - 0.5) * 0.02;
        } else {
            this.xd = xd;
            this.yd = yd;
            this.zd = zd;
        }
        friction = 0.88F;
        gravity = ambient ? 0.0F : 0.03F;
        hasPhysics = false;
        lifetime = 10 + random.nextInt(10);
        quadSize = 0.1F + random.nextFloat() * 0.07F;
        float[] tint = TINTS[random.nextInt(TINTS.length)];
        setColor(tint[0], tint[1], tint[2]);
        setSpriteFromAge(sprites);
    }

    @Override
    public void tick() {
        super.tick();
        if (!removed) {
            setSpriteFromAge(sprites);
        }
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    @Override
    protected int getLightColor(float partialTick) {
        return LightTexture.FULL_BRIGHT;
    }

    public record Provider(SpriteSet sprites, boolean ambient) implements ParticleProvider<SimpleParticleType> {
        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z,
                                       double xd, double yd, double zd) {
            return new SparkleParticle(level, x, y, z, xd, yd, zd, sprites, ambient);
        }
    }
}

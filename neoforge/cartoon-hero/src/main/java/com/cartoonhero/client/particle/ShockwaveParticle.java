package com.cartoonhero.client.particle;

import org.joml.Quaternionf;

import com.cartoonhero.SizedParticleOptions;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.util.Mth;

/**
 * A ring lying flat on the ground that races out to exactly the shockwave's
 * radius and fades, so everyone can see what the slam reached.
 */
public class ShockwaveParticle extends TextureSheetParticle {
    // Drawn twice, facing up and down, because particle quads may be back-face culled.
    private static final Quaternionf FACE_UP = new Quaternionf().rotationX(-Mth.HALF_PI);
    private static final Quaternionf FACE_DOWN = new Quaternionf().rotationX(Mth.HALF_PI);
    /** The ring's outer edge in the texture, as a fraction of the sprite's half-width. */
    private static final float RING_EDGE = 14.6F / 16.0F;
    private final float finalSize;

    ShockwaveParticle(ClientLevel level, double x, double y, double z, SpriteSet sprites, float radius) {
        super(level, x, y, z);
        pickSprite(sprites);
        finalSize = radius / RING_EDGE;
        lifetime = 12;
        gravity = 0.0F;
        hasPhysics = false;
        xd = 0.0;
        yd = 0.0;
        zd = 0.0;
    }

    @Override
    public void tick() {
        super.tick();
        float t = (float) age / lifetime;
        alpha = t < 0.5F ? 1.0F : Math.max(0.0F, 1.0F - (t - 0.5F) / 0.5F);
    }

    @Override
    public float getQuadSize(float partialTick) {
        float t = Math.min(1.0F, (age + partialTick) / lifetime);
        float eased = 1.0F - (1.0F - t) * (1.0F - t) * (1.0F - t);
        return Math.max(0.2F, finalSize * eased);
    }

    @Override
    public void render(VertexConsumer buffer, Camera camera, float partialTick) {
        renderRotatedQuad(buffer, camera, FACE_UP, partialTick);
        renderRotatedQuad(buffer, camera, FACE_DOWN, partialTick);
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
            return new ShockwaveParticle(level, x, y, z, sprites, options.size());
        }
    }
}

package com.jrpetty.aztecabyss.client;

import com.jrpetty.aztecabyss.AztecAbyssConstants;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.Random;

/**
 * The sky over the Abyss.
 *
 * <p>It was a void: vanilla's End backdrop washed red, which through the arena's
 * fog came out as flat black. Every screenshot of either arena had an empty top
 * half. This draws a sky with something in it - a sun in permanent eclipse, its
 * disc carved like the Sun Stone, over the ruins of whatever was here before.
 *
 * <p>Back to front: a gradient dome, a band of nebula, stars, the eclipse's
 * turning rays, its corona, the disc itself, and two ranges of silhouette with
 * fires still burning in the nearer one. The colours are {@link AbyssMood}'s,
 * so the whole sky turns with the round: it reddens as you go deeper, bleeds
 * for a boss and wears each omen's colour while it lasts.
 *
 * <p>The textures are painted by {@code tools/art/sky.py}. Everything is drawn
 * before the world with depth writes off, so the arena stands in front of it;
 * and none of it goes through the fog, which is what lets the pyramid read as a
 * black shape against the light when the fog has eaten its detail.
 */
public class AbyssSkyEffects extends DimensionSpecialEffects {

    private static final ResourceLocation ECLIPSE = tex("eclipse");
    private static final ResourceLocation DISC = tex("eclipse_disc");
    private static final ResourceLocation RAYS = tex("rays");
    private static final ResourceLocation NEBULA = tex("nebula");
    private static final ResourceLocation FAR = tex("skyline_far");
    private static final ResourceLocation NEAR = tex("skyline_near");
    private static final ResourceLocation FIRES = tex("skyline_fires");

    /** How far out everything is drawn. Inside any far plane, past nothing: depth is not written. */
    private static final float R = 100.0f;
    /** The eclipse hangs due north - where both arenas face you on arrival. */
    private static final float SUN_ELEVATION = 37.0f;

    private static final int STARS = 850;
    private final float[] star = new float[STARS * 5];

    public AbyssSkyEffects() {
        // cloudLevel=NaN (no clouds), hasGround=false; the sky type is only a
        // fallback, since renderSky below draws everything itself.
        super(Float.NaN, false, DimensionSpecialEffects.SkyType.END, false, false);
        Random r = new Random(20480L);
        for (int i = 0; i < STARS; i++) {
            double az = r.nextDouble() * Math.PI * 2;
            double el = Math.asin(r.nextDouble() * 0.98 + 0.02);
            star[i * 5] = (float) az;
            star[i * 5 + 1] = (float) el;
            star[i * 5 + 2] = 0.10f + (float) Math.pow(r.nextDouble(), 4) * 0.34f;
            star[i * 5 + 3] = r.nextFloat() * 6.283f;
            star[i * 5 + 4] = r.nextFloat();
        }
    }

    private static ResourceLocation tex(String name) {
        return ResourceLocation.fromNamespaceAndPath(AztecAbyssConstants.MOD_ID,
                "textures/environment/" + name + ".png");
    }

    @Override
    public Vec3 getBrightnessDependentFogColor(Vec3 fogColor, float brightness) {
        float[] f = AbyssMood.fog();
        return new Vec3(f[0], f[1], f[2]);
    }

    @Override
    public boolean isFoggyAt(int x, int z) {
        // The fog is this mod's own (AbyssClientEffects.onRenderFog). Saying yes
        // here brings the Nether's as well, which starts five blocks from your
        // face and is solid by half the view distance.
        return false;
    }

    @Override
    public boolean renderSky(ClientLevel level, int ticks, float partialTick, Matrix4f modelViewMatrix,
                             Camera camera, Matrix4f projectionMatrix, boolean isFoggy, Runnable setupFog) {
        float time = ticks + partialTick;
        float flash = AbyssMood.flash();

        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);

        dome(modelViewMatrix, flash);

        additive();
        float clear = 1.0f - AbyssMood.murk();
        ribbon(modelViewMatrix, NEBULA, time * 0.0000035f, 8.0f, 78.0f, 1.0f,
                0.80f * clear * Math.min(1.0f, AbyssMood.stars()), 0.80f * clear, 0.90f * clear, 1.0f);
        stars(modelViewMatrix, time);

        Matrix4f sun = new Matrix4f(modelViewMatrix).rotateX(Mth.DEG_TO_RAD * SUN_ELEVATION);
        float[] c = AbyssMood.corona();
        float s = AbyssMood.sun();
        // The corona breathes; a boss in the arena makes it a heartbeat.
        float beat = AbyssMood.dread() * 0.10f * (float) Math.pow(Math.max(0.0, Math.sin(time * 0.115)), 6);
        float breath = 1.0f + 0.025f * Mth.sin(time * 0.021f) + beat;
        float glow = s * (0.92f + flash * 0.8f + beat * 2.0f);
        billboard(sun, RAYS, 236.0f * breath, time * 0.00055f,
                c[0] * glow * 0.60f, c[1] * glow * 0.60f, c[2] * glow * 0.60f, 1.0f);
        billboard(sun, RAYS, 186.0f * breath, -time * 0.00080f + 1.3f,
                c[0] * glow * 0.42f, c[1] * glow * 0.42f, c[2] * glow * 0.42f, 1.0f);
        billboard(sun, ECLIPSE, 98.0f * breath, 0.0f, c[0] * glow, c[1] * glow, c[2] * glow, 1.0f);

        RenderSystem.defaultBlendFunc();
        // The disc covers its own corona and never breathes: the stone is still, the light is not.
        billboard(sun, DISC, 98.0f, time * 0.00012f, 1.0f, 1.0f, 1.0f, 1.0f);

        float[] h = AbyssMood.horizon();
        float lift = flash * 0.10f;
        ribbon(modelViewMatrix, FAR, 0.02f, -7.0f, 27.0f, 1.0f,
                h[0] * 0.46f + lift, h[1] * 0.52f + lift * 0.4f, h[2] * 0.80f + lift * 0.4f, 1.0f);
        ribbon(modelViewMatrix, NEAR, 0.05f, -7.0f, 25.0f, 1.0f,
                h[0] * 0.13f, h[1] * 0.15f, h[2] * 0.40f, 1.0f);
        additive();
        float flicker = 0.70f + 0.18f * Mth.sin(time * 0.31f) + 0.12f * Mth.sin(time * 0.73f + 2.0f);
        ribbon(modelViewMatrix, FIRES, 0.05f, -7.0f, 25.0f, 1.0f,
                c[0] * flicker, c[1] * flicker * 0.62f, c[2] * flicker * 0.30f, 1.0f);

        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        return true;
    }

    static void additive() {
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
    }

    static void upload(BufferBuilder b) {
        MeshData mesh = b.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }
    }

    /** Elevations, in degrees, the dome's rings are cut at. Close together where the colour moves fastest. */
    static final float[] RINGS = {-90, -40, -18, -7, 0, 4, 9, 15, 23, 33, 46, 62, 90};

    /**
     * The gradient everything else is laid on: the glow at the horizon, falling
     * away to near-black overhead - and to the colour of the nearest ruins below
     * it, so the void under the Bridge is the same dark the skyline stands on.
     */
    private static void dome(Matrix4f m, float flash) {
        float[] h = AbyssMood.horizon();
        float[] z = AbyssMood.zenith();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        int seg = 24;
        for (int i = 0; i + 1 < RINGS.length; i++) {
            float e0 = RINGS[i] * Mth.DEG_TO_RAD;
            float e1 = RINGS[i + 1] * Mth.DEG_TO_RAD;
            int c0 = domeColour(RINGS[i], h, z, flash);
            int c1 = domeColour(RINGS[i + 1], h, z, flash);
            for (int s = 0; s < seg; s++) {
                float a0 = s * Mth.TWO_PI / seg;
                float a1 = (s + 1) * Mth.TWO_PI / seg;
                domeVertex(b, m, a0, e0, c0);
                domeVertex(b, m, a1, e0, c0);
                domeVertex(b, m, a1, e1, c1);
                domeVertex(b, m, a0, e1, c1);
            }
        }
        upload(b);
    }

    static void domeVertex(BufferBuilder b, Matrix4f m, float az, float el, int argb) {
        float c = Mth.cos(el);
        b.addVertex(m, Mth.sin(az) * c * R, Mth.sin(el) * R, -Mth.cos(az) * c * R).setColor(argb);
    }

    private static int domeColour(float deg, float[] h, float[] z, float flash) {
        float r;
        float g;
        float b;
        if (deg <= -7.0f) {
            float k = Mth.clamp((-7.0f - deg) / 33.0f, 0.0f, 1.0f);
            r = h[0] * 0.13f * (1 - k);
            g = h[1] * 0.15f * (1 - k);
            b = h[2] * 0.40f * (1 - k);
        } else {
            float k = (float) Math.pow(Mth.clamp((deg + 2.0f) / 76.0f, 0.0f, 1.0f), 0.46);
            r = Mth.lerp(k, h[0], z[0]) + flash * 0.30f;
            g = Mth.lerp(k, h[1], z[1]) + flash * 0.07f;
            b = Mth.lerp(k, h[2], z[2]) + flash * 0.09f;
        }
        return argb(r, g, b, 1.0f);
    }

    static int argb(float r, float g, float b, float a) {
        return ((int) (Mth.clamp(a, 0, 1) * 255) << 24) | ((int) (Mth.clamp(r, 0, 1) * 255) << 16)
                | ((int) (Mth.clamp(g, 0, 1) * 255) << 8) | (int) (Mth.clamp(b, 0, 1) * 255);
    }

    /** A texture wrapped once round the horizon, between two elevations. */
    private static void ribbon(Matrix4f m, ResourceLocation texture, float turn, float low, float high,
                               float repeat, float r, float g, float b, float a) {
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, texture);
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,
                DefaultVertexFormat.POSITION_TEX_COLOR);
        int colour = argb(r, g, b, a);
        int seg = 48;
        int rows = 6;
        for (int j = 0; j < rows; j++) {
            float e0 = Mth.lerp((float) j / rows, low, high) * Mth.DEG_TO_RAD;
            float e1 = Mth.lerp((float) (j + 1) / rows, low, high) * Mth.DEG_TO_RAD;
            float v0 = 1.0f - (float) j / rows;
            float v1 = 1.0f - (float) (j + 1) / rows;
            for (int s = 0; s < seg; s++) {
                float a0 = s * Mth.TWO_PI / seg;
                float a1 = (s + 1) * Mth.TWO_PI / seg;
                float u0 = ((float) s / seg + 0.25f + turn) * repeat;
                float u1 = ((float) (s + 1) / seg + 0.25f + turn) * repeat;
                ribbonVertex(buf, m, a0, e0, u0, v0, colour);
                ribbonVertex(buf, m, a1, e0, u1, v0, colour);
                ribbonVertex(buf, m, a1, e1, u1, v1, colour);
                ribbonVertex(buf, m, a0, e1, u0, v1, colour);
            }
        }
        upload(buf);
    }

    private static void ribbonVertex(BufferBuilder b, Matrix4f m, float az, float el, float u, float v, int argb) {
        float c = Mth.cos(el);
        b.addVertex(m, Mth.sin(az) * c * R, Mth.sin(el) * R, -Mth.cos(az) * c * R).setUv(u, v).setColor(argb);
    }

    /** A square facing the camera at the centre of {@code m}'s sky, {@code size} across, turned by {@code spin}. */
    static void billboard(Matrix4f m, ResourceLocation texture, float size, float spin,
                                  float r, float g, float b, float a) {
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, texture);
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,
                DefaultVertexFormat.POSITION_TEX_COLOR);
        int colour = argb(r, g, b, a);
        float half = size / 2.0f;
        float cos = Mth.cos(spin) * half;
        float sin = Mth.sin(spin) * half;
        buf.addVertex(m, -cos + sin, -sin - cos, -R).setUv(0, 1).setColor(colour);
        buf.addVertex(m, cos + sin, sin - cos, -R).setUv(1, 1).setColor(colour);
        buf.addVertex(m, cos - sin, sin + cos, -R).setUv(1, 0).setColor(colour);
        buf.addVertex(m, -cos - sin, -sin + cos, -R).setUv(0, 0).setColor(colour);
        upload(buf);
    }

    private void stars(Matrix4f m, float time) {
        float bright = AbyssMood.stars();
        if (bright <= 0.02f) {
            return;
        }
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i < STARS; i++) {
            float az = star[i * 5];
            float el = star[i * 5 + 1];
            float size = star[i * 5 + 2];
            float hue = star[i * 5 + 4];
            float twinkle = 0.62f + 0.38f * Mth.sin(time * 0.045f + star[i * 5 + 3]);
            // Thin out into the horizon's glow, where they would be washed away.
            float alpha = bright * twinkle * Mth.clamp((el - 0.10f) * 3.0f, 0.0f, 1.0f);
            if (alpha <= 0.02f) {
                continue;
            }
            starVertices(b, m, az, el, size, argb(1.0f, 0.82f + 0.16f * hue, 0.70f + 0.30f * hue, alpha));
        }
        upload(b);
    }

    /** One star: a small square on the inside of the dome. */
    static void starVertices(BufferBuilder b, Matrix4f m, float az, float el, float size, int colour) {
        float ce = Mth.cos(el);
        float se = Mth.sin(el);
        float sa = Mth.sin(az);
        float ca = Mth.cos(az);
        float x = sa * ce * R;
        float y = se * R;
        float z = -ca * ce * R;
        // The square's own right and up, so it faces the middle from anywhere on the dome.
        float rx = ca * size;
        float rz = sa * size;
        float ux = -sa * se * size;
        float uy = ce * size;
        float uz = ca * se * size;
        b.addVertex(m, x - rx - ux, y - uy, z - rz - uz).setColor(colour);
        b.addVertex(m, x + rx - ux, y - uy, z + rz - uz).setColor(colour);
        b.addVertex(m, x + rx + ux, y + uy, z + rz + uz).setColor(colour);
        b.addVertex(m, x - rx + ux, y + uy, z - rz + uz).setColor(colour);
    }
}

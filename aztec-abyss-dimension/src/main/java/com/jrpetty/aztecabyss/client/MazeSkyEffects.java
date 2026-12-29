package com.jrpetty.aztecabyss.client;

import com.jrpetty.aztecabyss.AztecAbyssConstants;
import com.jrpetty.aztecabyss.maze.MazePlan;
import com.jrpetty.aztecabyss.network.MazeStatePayload;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.Random;

/**
 * The sky over the Maze.
 *
 * <p>Most of the time all anybody sees of it is a strip four blocks wide,
 * forty blocks up. So it is made to be looked at from the bottom of a well: the
 * cloud and the night lights lie flat overhead and run off towards the walls,
 * the moon is large enough to fill a corridor, and it all moves, slowly, so that
 * standing still at the bottom of one does not feel like standing in a box.
 *
 * <p>It is also the one thing in this place that tells you something and never
 * lies: the light goes amber before the doors shut, the lights go red while the
 * walls are moving, and when somebody has found the way out there is a column of
 * light standing over it for as long as it is open.
 */
public class MazeSkyEffects extends DimensionSpecialEffects {

    private static final ResourceLocation CLOUD = tex("maze_cloud");
    private static final ResourceLocation LIGHTS = tex("maze_lights");
    private static final ResourceLocation MOON = tex("maze_moon");
    private static final ResourceLocation SUN = tex("maze_sun");

    private static final int STARS = 900;
    private final float[] star = new float[STARS * 5];

    public MazeSkyEffects() {
        super(Float.NaN, true, DimensionSpecialEffects.SkyType.NORMAL, false, false);
        Random r = new Random(8L);
        for (int i = 0; i < STARS; i++) {
            star[i * 5] = (float) (r.nextDouble() * Math.PI * 2);
            star[i * 5 + 1] = (float) Math.asin(r.nextDouble() * 0.96 + 0.04);
            star[i * 5 + 2] = 0.10f + (float) Math.pow(r.nextDouble(), 5) * 0.40f;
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
        float[] f = MazeMood.fog();
        return new Vec3(f[0], f[1], f[2]);
    }

    @Override
    public float[] getSunriseColor(float timeOfDay, float partialTicks) {
        // The dome below does its own sunrise.
        return null;
    }

    @Override
    public boolean isFoggyAt(int x, int z) {
        return false;
    }

    @Override
    public boolean renderSky(ClientLevel level, int ticks, float partialTick, Matrix4f modelViewMatrix,
                             Camera camera, Matrix4f projectionMatrix, boolean isFoggy, Runnable setupFog) {
        float time = ticks + partialTick;
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);

        dome(modelViewMatrix);
        if (!blind()) {
            float clear = 1.0f - MazeMood.murk();
            float day = MazeMood.day();
            float night = 1.0f - day;
            float turn = level.getTimeOfDay(partialTick);
            Matrix4f sun = new Matrix4f(modelViewMatrix).rotateY(-90.0f * Mth.DEG_TO_RAD)
                    .rotateX(turn * Mth.TWO_PI).rotateX(90.0f * Mth.DEG_TO_RAD);
            Matrix4f moon = new Matrix4f(modelViewMatrix).rotateY(-90.0f * Mth.DEG_TO_RAD)
                    .rotateX(turn * Mth.TWO_PI).rotateX(-90.0f * Mth.DEG_TO_RAD);

            AbyssSkyEffects.additive();
            stars(modelViewMatrix, time, night * clear);
            lights(modelViewMatrix, time, night * (0.35f + 0.65f * clear));
            float low = MazeMood.glow();
            AbyssSkyEffects.billboard(sun, SUN, 96.0f + low * 46.0f, 0.0f,
                    clear, clear * (1.0f - low * 0.30f), clear * (1.0f - low * 0.55f), 1.0f);

            RenderSystem.defaultBlendFunc();
            float pale = clear * Mth.clamp(night * 1.4f, 0.0f, 1.0f);
            float red = MazeMood.shift();
            AbyssSkyEffects.billboard(moon, MOON, 62.0f, 0.4f, 1.0f, 1.0f - red * 0.55f, 1.0f - red * 0.65f, pale);
            clouds(modelViewMatrix, time);
            wayOut(modelViewMatrix, camera, time);
        }

        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        return true;
    }

    static boolean blind() {
        var p = Minecraft.getInstance().player;
        return p != null && (p.hasEffect(MobEffects.BLINDNESS) || p.hasEffect(MobEffects.DARKNESS));
    }

    private static void dome(Matrix4f m) {
        float[] low = MazeMood.low();
        float[] high = MazeMood.high();
        float[] fog = MazeMood.fog();
        // What is behind the end of a corridor is the haze in it, not the sky.
        // Blind, there is nothing behind it at all.
        boolean blind = blind();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        float[] rings = AbyssSkyEffects.RINGS;
        for (int i = 0; i + 1 < rings.length; i++) {
            int c0 = shade(rings[i], low, high, fog, blind);
            int c1 = shade(rings[i + 1], low, high, fog, blind);
            for (int s = 0; s < 24; s++) {
                float a0 = s * Mth.TWO_PI / 24;
                float a1 = (s + 1) * Mth.TWO_PI / 24;
                AbyssSkyEffects.domeVertex(b, m, a0, rings[i] * Mth.DEG_TO_RAD, c0);
                AbyssSkyEffects.domeVertex(b, m, a1, rings[i] * Mth.DEG_TO_RAD, c0);
                AbyssSkyEffects.domeVertex(b, m, a1, rings[i + 1] * Mth.DEG_TO_RAD, c1);
                AbyssSkyEffects.domeVertex(b, m, a0, rings[i + 1] * Mth.DEG_TO_RAD, c1);
            }
        }
        AbyssSkyEffects.upload(b);
    }

    private static int shade(float deg, float[] low, float[] high, float[] fog, boolean blind) {
        float haze = blind ? 1.0f : Mth.clamp(1.0f - (deg - 4.0f) / 30.0f, 0.0f, 1.0f);
        float k = (float) Math.pow(Mth.clamp(deg / 82.0f, 0.0f, 1.0f), 0.62);
        float murk = MazeMood.murk() * 0.55f;
        float[] c = new float[3];
        for (int i = 0; i < 3; i++) {
            c[i] = Mth.lerp(k, low[i], high[i]);
            c[i] = Mth.lerp(Math.max(haze, murk), c[i], fog[i]);
        }
        return AbyssSkyEffects.argb(c[0], c[1], c[2], 1.0f);
    }

    private static final int PATCH = 14;

    /**
     * A sheet of texture lying flat overhead, drifting, and fading away before it
     * reaches the horizon.
     *
     * @param up    how high over the eye it lies; lower is bigger
     * @param tiles how many times the texture repeats across it
     */
    private static void sheet(Matrix4f m, ResourceLocation texture, float up, float tiles, float du, float dv,
                              float r, float g, float b, float a) {
        if (a <= 0.01f) {
            return;
        }
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, texture);
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,
                DefaultVertexFormat.POSITION_TEX_COLOR);
        float half = 170.0f;
        for (int i = 0; i < PATCH; i++) {
            for (int j = 0; j < PATCH; j++) {
                for (int c = 0; c < 4; c++) {
                    float fx = (float) (i + (c == 1 || c == 2 ? 1 : 0)) / PATCH;
                    float fz = (float) (j + (c >= 2 ? 1 : 0)) / PATCH;
                    float x = (fx * 2 - 1) * half;
                    float z = (fz * 2 - 1) * half;
                    float out = Mth.sqrt(x * x + z * z) / half;
                    float fade = Mth.clamp((1.0f - out) * 1.7f, 0.0f, 1.0f);
                    buf.addVertex(m, x, up, z).setUv(fx * tiles + du, fz * tiles + dv)
                            .setColor(AbyssSkyEffects.argb(r, g, b, a * fade));
                }
            }
        }
        AbyssSkyEffects.upload(buf);
    }

    private static void clouds(Matrix4f m, float time) {
        float[] low = MazeMood.low();
        float day = MazeMood.day();
        float glow = MazeMood.glow();
        float thick = MazeMood.murk();
        float r = Mth.lerp(glow, Mth.lerp(day, 0.10f, 1.0f), Math.min(1.0f, low[0] * 1.10f));
        float g = Mth.lerp(glow, Mth.lerp(day, 0.13f, 1.0f), low[1] * 1.15f);
        float b = Mth.lerp(glow, Mth.lerp(day, 0.19f, 1.0f), low[2] * 1.40f);
        float a = Mth.lerp(day, 0.46f, 0.72f) + thick * 0.4f;
        sheet(m, CLOUD, 62.0f, 1.7f, time * 0.000021f, time * 0.000009f, r * 0.94f, g * 0.94f, b * 0.96f, a * 0.55f);
        sheet(m, CLOUD, 44.0f, 1.0f, time * 0.000042f + 0.3f, time * 0.000016f, r, g, b, a);
    }

    /** What moves over the maze at night. Red, and a great deal faster, while the walls do. */
    private static void lights(Matrix4f m, float time, float strength) {
        float red = MazeMood.shift();
        float pulse = 0.78f + 0.22f * Mth.sin(time * 0.017f) + red * 0.4f * Mth.sin(time * 0.35f);
        float a = strength * pulse;
        float hurry = 1.0f + red * 0.02f;
        sheet(m, LIGHTS, 52.0f, 1.0f, time * 0.00006f * hurry, time * 0.00002f,
                Mth.lerp(red, 0.10f, 0.95f), Mth.lerp(red, 0.80f, 0.12f), Mth.lerp(red, 0.52f, 0.08f), a * 0.85f);
        sheet(m, LIGHTS, 66.0f, 1.6f, -time * 0.00004f + 0.4f, time * 0.00003f,
                Mth.lerp(red, 0.28f, 0.80f), Mth.lerp(red, 0.30f, 0.06f), Mth.lerp(red, 0.85f, 0.10f), a * 0.55f);
    }

    /** The column of light over the gate, while it is open. */
    private static void wayOut(Matrix4f m, Camera camera, float time) {
        float open = MazeMood.open();
        MazeStatePayload s = ClientMazeState.state();
        if (open <= 0.02f || s == null || s.wayOut() == 0L) {
            return;
        }
        BlockPos at = BlockPos.of(s.wayOut());
        double dx = at.getX() + 0.5 - camera.getPosition().x;
        double dz = at.getZ() + 0.5 - camera.getPosition().z;
        float az = (float) Mth.atan2(dx, -dz);
        float wide = (float) Mth.clamp(Math.atan2(7.0, Math.sqrt(dx * dx + dz * dz)), 0.050, 0.24);
        int hue = MazePlan.hue(MazePlan.sectionAt(at));
        float r = 0.70f + (hue >> 16 & 0xFF) / 640.0f;
        float g = 0.5f + (hue >> 8 & 0xFF) / 640.0f;
        float b = 0.3f + (hue & 0xFF) / 640.0f;
        float beat = open * (0.85f + 0.15f * Mth.sin(time * 0.13f));
        AbyssSkyEffects.additive();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int layer = 0; layer < 3; layer++) {
            float w = wide * (layer == 0 ? 0.30f : layer == 1 ? 1.0f : 3.2f);
            float a = beat * (layer == 0 ? 0.98f : layer == 1 ? 0.62f : 0.30f);
            for (int i = 0; i < 12; i++) {
                float e0 = (-4 + i * 7.6f) * Mth.DEG_TO_RAD;
                float e1 = (-4 + (i + 1) * 7.6f) * Mth.DEG_TO_RAD;
                int mid0 = AbyssSkyEffects.argb(r, g, b, a * (1 - i / 13.0f));
                int mid1 = AbyssSkyEffects.argb(r, g, b, a * (1 - (i + 1) / 13.0f));
                for (int side = -1; side <= 1; side += 2) {
                    AbyssSkyEffects.domeVertex(buf, m, az, e0, mid0);
                    AbyssSkyEffects.domeVertex(buf, m, az + side * w, e0, mid0 & 0xFFFFFF);
                    AbyssSkyEffects.domeVertex(buf, m, az + side * w, e1, mid1 & 0xFFFFFF);
                    AbyssSkyEffects.domeVertex(buf, m, az, e1, mid1);
                }
            }
        }
        AbyssSkyEffects.upload(buf);
    }

    private void stars(Matrix4f m, float time, float bright) {
        if (bright <= 0.02f) {
            return;
        }
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i < STARS; i++) {
            float twinkle = 0.62f + 0.38f * Mth.sin(time * 0.05f + star[i * 5 + 3]);
            float hue = star[i * 5 + 4];
            AbyssSkyEffects.starVertices(b, m, star[i * 5], star[i * 5 + 1], star[i * 5 + 2],
                    AbyssSkyEffects.argb(0.78f + 0.22f * hue, 0.88f + 0.10f * hue, 1.0f,
                            bright * twinkle * Mth.clamp((star[i * 5 + 1] - 0.08f) * 3.0f, 0.0f, 1.0f)));
        }
        AbyssSkyEffects.upload(b);
    }
}

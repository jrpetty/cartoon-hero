package com.cartoonhero.client;

import org.joml.Matrix4f;

import com.cartoonhero.CartoonHero;
import com.cartoonhero.HeroAbilities;
import com.cartoonhero.HeroConfig;
import com.cartoonhero.HeroData;
import com.cartoonhero.ModEffects;
import com.cartoonhero.ModItems;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

/**
 * The hero HUD: two slim arcs hugging the crosshair, where the eyes already
 * are mid-fight, plus comic speed lines at the screen edges.
 * <ul>
 *   <li>Right arc: hero energy, filling bottom to top, with quarter notches. A spent
 *       chunk lingers in white before draining; it flashes red when a move is refused.</li>
 *   <li>Left arc: Hero Mode time left (blinking in the last five seconds), or, out of
 *       Hero Mode, the emblem recharging, turning gold when it is ready.</li>
 * </ul>
 * Only shown while the emblem is in hand or Hero Mode is active, fading in and out.
 */
public final class HeroHud {
    static final int DASH_LINES = 0xFFFFFF;
    static final int TRANSFORM_LINES = 0xFFD84A;

    private static final float INNER = 12.0F;
    private static final float OUTER = 15.0F;
    private static final float SPAN_DEGREES = 100.0F;
    private static final float GHOST_HOLD_TICKS = 8.0F;
    private static final float FLASH_TICKS = 10.0F;
    private static final float READY_PULSE_TICKS = 16.0F;
    private static final float LINE_TICKS = 10.0F;
    private static final int LINE_COUNT = 30;
    private static final int LOW_TIME_TICKS = 100;

    private static final int INK = 0x221628;
    private static final int TRACK = 0x3A3046;
    private static final int WHITE = 0xFFFFFF;
    private static final int GOLD = 0xFFC21E;
    private static final int GOLD_LIGHT = 0xFFEB8A;
    private static final int RED = 0xE62E2A;
    private static final int CYAN = 0x34CCD0;
    private static final int CYAN_LIGHT = 0xB4FFF8;
    private static final int STEEL = 0x8E95A3;
    private static final int STEEL_LIGHT = 0xD0D5DE;

    private static float visibility;
    private static float shownEnergy = 1.0F;
    private static float ghostEnergy = 1.0F;
    private static float ghostHold;
    private static float emptyFlash;
    private static float readyPulse;
    private static int heroTotalTicks = 1;
    private static float lines;
    private static int lineColor = DASH_LINES;
    private static int lineSeed;

    private HeroHud() {
    }

    static void registerLayers(RegisterGuiLayersEvent event) {
        // Speed lines sit under every other HUD element; the meter just above the crosshair.
        event.registerBelowAll(CartoonHero.id("speed_lines"), HeroHud::renderSpeedLines);
        event.registerAbove(VanillaGuiLayers.CROSSHAIR, CartoonHero.id("hero_meter"), HeroHud::renderMeter);
    }

    static void flashEmpty() {
        emptyFlash = FLASH_TICKS;
    }

    static void pulseReady() {
        readyPulse = READY_PULSE_TICKS;
    }

    static void burst(int color) {
        lines = 1.0F;
        lineColor = color;
        lineSeed++;
    }

    // ---- meter -------------------------------------------------------------------

    private static void renderMeter(GuiGraphics graphics, DeltaTracker delta) {
        float dt = delta.getRealtimeDeltaTicks();
        emptyFlash = Math.max(0.0F, emptyFlash - dt);
        readyPulse = Math.max(0.0F, readyPulse - dt);

        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || minecraft.options.hideGui || player.isSpectator() || !HeroConfig.SPEC.isLoaded()) {
            visibility = 0.0F;
            return;
        }
        boolean hero = HeroAbilities.isHero(player);
        visibility = approach(visibility, hero || player.isHolding(ModItems.HERO_EMBLEM.get()) ? 1.0F : 0.0F, 0.15F * dt);
        if (visibility <= 0.01F) {
            return;
        }

        float energy = HeroAbilities.data(player).energy() / HeroData.MAX_ENERGY;
        shownEnergy += (energy - shownEnergy) * (1.0F - (float) Math.pow(0.55, dt));
        if (energy >= ghostEnergy) {
            ghostEnergy = energy;
            ghostHold = GHOST_HOLD_TICKS;
        } else if (ghostHold > 0.0F) {
            ghostHold -= dt;
        } else {
            ghostEnergy = approach(ghostEnergy, energy, 0.05F * dt);
        }

        float partial = delta.getGameTimeDeltaPartialTick(false);
        float flash = emptyFlash / FLASH_TICKS;
        int energyColor = FastColor.ARGB32.lerp(flash * (0.6F + 0.4F * Mth.sin(emptyFlash * 1.6F)), GOLD, RED);

        float time;
        float timeAlpha = 1.0F;
        int timeColor;
        int timeLight;
        if (hero) {
            MobEffectInstance effect = player.getEffect(ModEffects.HERO_MODE);
            int left = effect.isInfiniteDuration() ? Integer.MAX_VALUE : effect.getDuration();
            // The longest duration seen this transformation, so /effect-given time also reads right.
            heroTotalTicks = Math.max(heroTotalTicks, left);
            time = (float) left / heroTotalTicks;
            timeColor = CYAN;
            timeLight = CYAN_LIGHT;
            if (left < LOW_TIME_TICKS) {
                timeAlpha = 0.55F + 0.45F * Mth.cos((player.tickCount + partial) * 0.8F);
            }
        } else {
            heroTotalTicks = 1;
            time = 1.0F - player.getCooldowns().getCooldownPercent(ModItems.HERO_EMBLEM.get(), partial);
            boolean ready = time >= 1.0F;
            int readyColor = FastColor.ARGB32.lerp(readyPulse / READY_PULSE_TICKS, GOLD, WHITE);
            timeColor = ready ? readyColor : STEEL;
            timeLight = ready ? GOLD_LIGHT : STEEL_LIGHT;
        }

        float cx = graphics.guiWidth() / 2.0F;
        float cy = graphics.guiHeight() / 2.0F;
        // 0 degrees points right and angles grow clockwise (screen y points down).
        gauge(graphics, cx, cy, 50.0F, -1.0F, shownEnergy, ghostEnergy, energyColor, GOLD_LIGHT, visibility, true);
        gauge(graphics, cx, cy, 130.0F, 1.0F, time, time, timeColor, timeLight, visibility * timeAlpha, false);
        graphics.flush();
    }

    /** One arc gauge, filling from {@code startDeg} in direction {@code dir}. */
    private static void gauge(GuiGraphics graphics, float cx, float cy, float startDeg, float dir,
                              float fill, float ghost, int color, int light, float alpha, boolean notches) {
        float end = startDeg + dir * SPAN_DEGREES;
        float filled = startDeg + dir * SPAN_DEGREES * Mth.clamp(fill, 0.0F, 1.0F);
        arc(graphics, cx, cy, INNER - 1.0F, OUTER + 1.0F, startDeg - dir * 1.5F, end + dir * 1.5F, argb(INK, 0.8F * alpha));
        arc(graphics, cx, cy, INNER, OUTER, startDeg, end, argb(TRACK, 0.75F * alpha));
        if (ghost > fill) {
            arc(graphics, cx, cy, INNER, OUTER, filled, startDeg + dir * SPAN_DEGREES * Math.min(ghost, 1.0F), argb(WHITE, 0.85F * alpha));
        }
        arc(graphics, cx, cy, INNER, OUTER, startDeg, filled, argb(color, alpha));
        arc(graphics, cx, cy, OUTER - 1.0F, OUTER, startDeg, filled, argb(light, alpha));
        if (notches) {
            for (int quarter = 1; quarter < 4; quarter++) {
                float at = startDeg + dir * SPAN_DEGREES * quarter / 4.0F;
                arc(graphics, cx, cy, INNER, OUTER, at - 0.9F, at + 0.9F, argb(INK, 0.9F * alpha));
            }
        }
    }

    private static void arc(GuiGraphics graphics, float cx, float cy, float inner, float outer, float fromDeg, float toDeg, int argb) {
        float from = Math.min(fromDeg, toDeg);
        float to = Math.max(fromDeg, toDeg);
        if (to - from < 0.01F || (argb >>> 24) == 0) {
            return;
        }
        VertexConsumer buffer = graphics.bufferSource().getBuffer(RenderType.gui());
        Matrix4f pose = graphics.pose().last().pose();
        int segments = Math.max(1, Mth.ceil((to - from) / 5.0F));
        for (int i = 0; i < segments; i++) {
            float a0 = (from + (to - from) * i / segments) * Mth.DEG_TO_RAD;
            float a1 = (from + (to - from) * (i + 1) / segments) * Mth.DEG_TO_RAD;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0), c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            quad(buffer, pose,
                    cx + c0 * inner, cy + s0 * inner,
                    cx + c0 * outer, cy + s0 * outer,
                    cx + c1 * outer, cy + s1 * outer,
                    cx + c1 * inner, cy + s1 * inner, argb);
        }
    }

    // ---- speed lines -------------------------------------------------------------

    private static void renderSpeedLines(GuiGraphics graphics, DeltaTracker delta) {
        if (lines <= 0.0F) {
            return;
        }
        lines = Math.max(0.0F, lines - delta.getRealtimeDeltaTicks() / LINE_TICKS);
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.options.hideGui || !HeroClientConfig.SPEED_LINES.getAsBoolean()) {
            return;
        }
        float cx = graphics.guiWidth() / 2.0F;
        float cy = graphics.guiHeight() / 2.0F;
        float far = Mth.sqrt(cx * cx + cy * cy) * 1.05F;
        // Re-rolling the pattern every other tick is what makes static lines read as motion.
        RandomSource random = RandomSource.create(lineSeed * 7919L + minecraft.player.tickCount / 2);
        VertexConsumer buffer = graphics.bufferSource().getBuffer(RenderType.gui());
        Matrix4f pose = graphics.pose().last().pose();
        for (int i = 0; i < LINE_COUNT; i++) {
            float angle = random.nextFloat() * Mth.TWO_PI;
            // As the burst fades the lines retreat toward the edges instead of just dimming.
            float inner = far * (0.42F + 0.35F * (1.0F - lines) + random.nextFloat() * 0.2F);
            float halfWidth = 0.8F + random.nextFloat() * 2.2F;
            int alpha = (int) (lines * (70 + random.nextInt(90)));
            float dx = Mth.cos(angle), dy = Mth.sin(angle);
            float px = -dy * halfWidth, py = dx * halfWidth;
            // A tapered wedge: a point at the inner end, full width off-screen.
            quad(buffer, pose,
                    cx + dx * inner, cy + dy * inner,
                    cx + dx * inner, cy + dy * inner,
                    cx + dx * far + px, cy + dy * far + py,
                    cx + dx * far - px, cy + dy * far - py, (alpha << 24) | lineColor);
        }
        graphics.flush();
    }

    // ---- helpers -----------------------------------------------------------------

    /**
     * GUI quads are back-face culled. {@link GuiGraphics#fill} emits its corners with a
     * negative signed area in screen space, so match that winding whatever order the
     * corners arrive in.
     */
    private static void quad(VertexConsumer buffer, Matrix4f pose, float x0, float y0, float x1, float y1,
                             float x2, float y2, float x3, float y3, int argb) {
        float area = (x0 * y1 - x1 * y0) + (x1 * y2 - x2 * y1) + (x2 * y3 - x3 * y2) + (x3 * y0 - x0 * y3);
        if (area > 0) {
            buffer.addVertex(pose, x3, y3, 0.0F).setColor(argb);
            buffer.addVertex(pose, x2, y2, 0.0F).setColor(argb);
            buffer.addVertex(pose, x1, y1, 0.0F).setColor(argb);
            buffer.addVertex(pose, x0, y0, 0.0F).setColor(argb);
        } else {
            buffer.addVertex(pose, x0, y0, 0.0F).setColor(argb);
            buffer.addVertex(pose, x1, y1, 0.0F).setColor(argb);
            buffer.addVertex(pose, x2, y2, 0.0F).setColor(argb);
            buffer.addVertex(pose, x3, y3, 0.0F).setColor(argb);
        }
    }

    private static int argb(int rgb, float alpha) {
        return (Mth.clamp((int) (alpha * 255.0F), 0, 255) << 24) | (rgb & 0xFFFFFF);
    }

    private static float approach(float value, float target, float step) {
        return value < target ? Math.min(target, value + step) : Math.max(target, value - step);
    }
}

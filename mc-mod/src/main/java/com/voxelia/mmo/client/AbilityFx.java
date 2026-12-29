package com.voxelia.mmo.client;

import com.voxelia.mmo.VoxeliaMMO;
import com.voxelia.mmo.config.VoxeliaClientConfig;
import com.voxelia.mmo.skill.AbilityInfo;
import com.voxelia.mmo.skill.Skill;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.LayeredDraw;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.Arrays;

/**
 * The feel of using an ability: a brief edge glow in the skill's colour when it
 * fires, an "active" window the HUD counts down for buff abilities, and a soft
 * chime (plus a HUD pulse) the moment your selected ability is ready again.
 */
@EventBusSubscriber(modid = VoxeliaMMO.MOD_ID, value = Dist.CLIENT)
public final class AbilityFx implements LayeredDraw.Layer {
    public static final AbilityFx INSTANCE = new AbilityFx();
    private AbilityFx() {}

    private static final int N = Skill.values().length;
    private static final long GLOW_MS = 700L;

    private static final long[] castMs = new long[N];
    private static final long[] activeUntilTick = new long[N];
    private static final long[] wasCooling = new long[N];
    private static final long[] readyMs = new long[N];
    private static Skill lastCast;

    /** Called when the server confirms a cast (its cooldown packet arrives). */
    public static void onCast(int ordinal) {
        if (ordinal < 0 || ordinal >= N) return;
        long now = Util.getMillis();
        Skill skill = Skill.values()[ordinal];
        castMs[ordinal] = now;
        lastCast = skill;
        int ticks = AbilityInfo.activeTicks(skill);
        // Measured in client ticks like the cooldown, so a singleplayer pause freezes it too.
        activeUntilTick[ordinal] = ticks > 0 ? ClientAbilities.clientTicks() + ticks : 0L;
    }

    /** Forgets every timer (on disconnect). */
    public static void reset() {
        Arrays.fill(castMs, 0L);
        Arrays.fill(activeUntilTick, 0L);
        Arrays.fill(wasCooling, 0L);
        Arrays.fill(readyMs, 0L);
        lastCast = null;
    }

    /** Milliseconds of the ability's effect left (0 when it isn't running). */
    public static long activeRemainingMs(Skill skill) {
        return Math.max(0L, activeUntilTick[skill.ordinal()] - ClientAbilities.clientTicks()) * 50L;
    }

    /** 0..1 of the active window left, for the HUD bar. */
    public static float activeFraction(Skill skill) {
        int ticks = AbilityInfo.activeTicks(skill);
        if (ticks <= 0) return 0f;
        return Math.min(1f, activeRemainingMs(skill) / (ticks * 50f));
    }

    /** When the ability last came off cooldown (for a HUD pulse). */
    public static long readyMs(Skill skill) {
        return readyMs[skill.ordinal()];
    }

    /** Notices cooldowns finishing: chime for the selected ability. */
    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        for (Skill s : Skill.values()) {
            int i = s.ordinal();
            boolean cooling = ClientAbilities.cooldownRemainingTicks(i) > 0;
            if (cooling) {
                wasCooling[i] = 1;
            } else if (wasCooling[i] != 0) {
                wasCooling[i] = 0;
                readyMs[i] = Util.getMillis();
                if (s == ClientAbilities.selectedSkill() && VoxeliaClientConfig.abilityReadyChime()) {
                    mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_CHIME, 1.6f, 0.9f));
                }
            }
        }
    }

    /** The cast glow: four soft edge gradients in the skill's colour, fading out. */
    @Override
    public void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || lastCast == null) return;
        long dt = Util.getMillis() - castMs[lastCast.ordinal()];
        if (dt < 0 || dt > GLOW_MS) return;
        float t = dt / (float) GLOW_MS;
        float a = (1f - t) * (1f - t);
        int edge = ((int) (0x70 * a) << 24) | (lastCast.color() & 0xFFFFFF);
        int clear = lastCast.color() & 0xFFFFFF;
        int w = g.guiWidth(), h = g.guiHeight();
        int depth = Math.max(18, h / 7);
        g.fillGradient(0, 0, w, depth, edge, clear);              // top
        g.fillGradient(0, h - depth, w, h, clear, edge);          // bottom
        sideGradient(g, 0, 0, depth, h, edge, clear);             // left
        sideGradient(g, w - depth, 0, w, h, clear, edge);         // right
    }

    /** A horizontal gradient, built from thin vertical strips (fillGradient is vertical only). */
    private static void sideGradient(GuiGraphics g, int x1, int y1, int x2, int y2, int from, int to) {
        int steps = Math.max(1, (x2 - x1) / 2);
        for (int i = 0; i < steps; i++) {
            float t = steps == 1 ? 0f : i / (float) (steps - 1);
            int a = (int) (((from >>> 24) & 0xFF) + (((to >>> 24) & 0xFF) - ((from >>> 24) & 0xFF)) * t);
            int sx = x1 + (x2 - x1) * i / steps;
            int ex = x1 + (x2 - x1) * (i + 1) / steps;
            g.fill(sx, y1, ex, y2, (a << 24) | (from & 0xFFFFFF));
        }
    }
}

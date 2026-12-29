package com.cartoonhero.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.ViewportEvent;

/** A short, decaying camera wobble when the local hero's ground pound lands. */
public final class HeroCamera {
    private static final float DURATION_TICKS = 8.0F;
    private static final float STRENGTH_DEGREES = 2.5F;
    private static float shakeStart = -DURATION_TICKS;

    private HeroCamera() {
    }

    static void shake() {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null && HeroClientConfig.SCREEN_SHAKE.getAsBoolean()) {
            shakeStart = player.tickCount;
        }
    }

    static void onComputeAngles(ViewportEvent.ComputeCameraAngles event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        float t = player.tickCount + (float) event.getPartialTick() - shakeStart;
        if (t < 0.0F || t >= DURATION_TICKS) {
            return;
        }
        float fade = 1.0F - t / DURATION_TICKS;
        float amplitude = STRENGTH_DEGREES * fade * fade;
        event.setRoll(event.getRoll() + Mth.sin(t * 2.9F) * amplitude);
        event.setPitch(event.getPitch() + Mth.cos(t * 3.7F) * amplitude * 0.5F);
    }
}

package com.jrpetty.aztecabyss.client;

import com.jrpetty.aztecabyss.config.AbyssConfig;
import com.jrpetty.aztecabyss.round.Omen;
import com.jrpetty.aztecabyss.worldgen.ArenaMap;
import net.minecraft.util.Mth;

/**
 * What the Abyss feels like right now, as a handful of numbers that move
 * slowly.
 *
 * <p>The sky, the fog and the light on the horizon all want the same answer to
 * "how bad is it", and they want it without a jump: a boss round that turned
 * the sky red in one frame would read as a glitch. So the target is worked out
 * once a tick from the run state and everything eases towards it, and whoever
 * draws reads the eased value. Nothing here is sent anywhere or saved.
 */
public final class AbyssMood {

    /** Linear RGB triples, eased. */
    private static final float[] HORIZON = {0.36f, 0.085f, 0.045f};
    private static final float[] ZENITH = {0.022f, 0.012f, 0.045f};
    private static final float[] CORONA = {1.0f, 1.0f, 1.0f};
    private static final float[] FOG = {0.105f, 0.024f, 0.030f};
    private static float stars = 1.0f;
    private static float sun = 1.0f;
    private static float dread = 0.0f;
    private static float murk = 0.0f;
    private static float flash = 0.0f;
    private static boolean primed = false;

    private AbyssMood() {
    }

    /** Called once per client tick while in the Abyss. */
    static void tick() {
        boolean bridge = ClientAbyssState.isInRun()
                && ClientAbyssState.getMapOrdinal() == ArenaMap.BRIDGE.ordinal();
        float depth = ClientAbyssState.intensity(Math.max(1, AbyssConfig.MAX_ROUND.get()));
        boolean boss = ClientAbyssState.isBossRound();
        Omen omen = ClientAbyssState.getOmen();

        // Each arena has its own sky: the Temple burns, the Bridge is cold.
        float[] horizon = bridge ? rgb(0.060f, 0.150f, 0.215f) : rgb(0.36f, 0.085f, 0.045f);
        float[] zenith = bridge ? rgb(0.012f, 0.018f, 0.052f) : rgb(0.022f, 0.012f, 0.045f);
        float[] corona = bridge ? rgb(0.62f, 0.90f, 1.0f) : rgb(1.0f, 1.0f, 1.0f);
        float[] fog = bridge ? rgb(0.026f, 0.048f, 0.070f) : rgb(0.105f, 0.024f, 0.030f);
        // Deeper rounds drag both towards the same red.
        mix(horizon, rgb(0.42f, 0.045f, 0.030f), depth * 0.55f);
        mix(corona, rgb(1.0f, 0.62f, 0.48f), depth * 0.5f);
        float starTarget = 1.0f - depth * 0.35f;
        float sunTarget = 1.0f;
        float murkTarget = 0.0f;

        if (boss) {
            horizon = rgb(0.52f, 0.020f, 0.018f);
            zenith = rgb(0.075f, 0.004f, 0.014f);
            corona = rgb(1.0f, 0.30f, 0.22f);
            fog = rgb(0.130f, 0.010f, 0.014f);
        }
        switch (omen) {
            case FOG -> {
                horizon = rgb(0.130f, 0.142f, 0.130f);
                zenith = rgb(0.045f, 0.050f, 0.050f);
                fog = rgb(0.120f, 0.130f, 0.120f);
                starTarget = 0.0f;
                sunTarget = 0.18f;
                murkTarget = 1.0f;
            }
            case SWARM -> {
                horizon = rgb(0.175f, 0.205f, 0.030f);
                corona = rgb(0.86f, 1.0f, 0.46f);
                fog = rgb(0.058f, 0.066f, 0.018f);
            }
            case TITANS -> {
                horizon = rgb(0.46f, 0.235f, 0.050f);
                corona = rgb(1.0f, 0.86f, 0.52f);
            }
            case VOLATILE -> {
                horizon = rgb(0.62f, 0.190f, 0.020f);
                corona = rgb(1.0f, 0.70f, 0.32f);
                fog = rgb(0.150f, 0.046f, 0.014f);
            }
            case BLOOD_MOON -> {
                horizon = rgb(0.48f, 0.015f, 0.030f);
                zenith = rgb(0.095f, 0.004f, 0.020f);
                corona = rgb(1.0f, 0.20f, 0.22f);
                fog = rgb(0.135f, 0.008f, 0.018f);
            }
            case TOTALITY -> {
                horizon = rgb(0.075f, 0.030f, 0.150f);
                zenith = rgb(0.004f, 0.002f, 0.012f);
                corona = rgb(0.62f, 0.46f, 1.0f);
                fog = rgb(0.018f, 0.010f, 0.034f);
                starTarget = 1.6f;
                sunTarget = 0.42f;
            }
            default -> {
            }
        }

        float k = primed ? 0.035f : 1.0f;
        primed = true;
        ease(HORIZON, horizon, k);
        ease(ZENITH, zenith, k);
        ease(CORONA, corona, k);
        ease(FOG, fog, k);
        stars = Mth.lerp(k, stars, starTarget);
        sun = Mth.lerp(k, sun, sunTarget);
        murk = Mth.lerp(k, murk, murkTarget);
        dread = Mth.lerp(k, dread, boss ? 1.0f : depth * 0.7f);
        flash *= 0.80f;
        if (flash < 0.01f) {
            flash = 0.0f;
        }
    }

    /** Forgets everything, so the next visit starts on its own sky and not the last run's. */
    static void reset() {
        primed = false;
        flash = 0.0f;
    }

    /** A flash of light across the whole sky, 0 to 1: lightning, a nova, a boss's fall. */
    public static void flash(float strength) {
        flash = Math.max(flash, strength);
    }

    public static float flash() {
        return flash;
    }

    static float[] horizon() {
        return HORIZON;
    }

    static float[] zenith() {
        return ZENITH;
    }

    static float[] corona() {
        return CORONA;
    }

    static float[] fog() {
        return FOG;
    }

    static float stars() {
        return stars;
    }

    static float sun() {
        return sun;
    }

    /** 0 on a fresh run, 1 with a boss in the arena. */
    static float dread() {
        return dread;
    }

    /** 1 in a fog round. */
    static float murk() {
        return murk;
    }

    private static float[] rgb(float r, float g, float b) {
        return new float[]{r, g, b};
    }

    private static void mix(float[] into, float[] other, float k) {
        for (int i = 0; i < 3; i++) {
            into[i] = Mth.lerp(k, into[i], other[i]);
        }
    }

    private static void ease(float[] from, float[] to, float k) {
        mix(from, to, k);
    }
}

package com.jrpetty.aztecabyss.client;

import com.jrpetty.aztecabyss.maze.DeadGlade;
import com.jrpetty.aztecabyss.maze.MazeBuilder;
import com.jrpetty.aztecabyss.maze.MazeData;
import com.jrpetty.aztecabyss.maze.MazePlan;
import com.jrpetty.aztecabyss.network.MazeStatePayload;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;

/**
 * What the light is like where you are standing, right now.
 *
 * <p>The maze borrowed the overworld's sky, so a corridor full of bones and a
 * corridor full of ice were lit exactly alike and both ended in the same pale
 * blue fog. Every colour the sky and the haze are drawn in comes from here
 * instead: the hour, the weather, and which of the eight sections you are in,
 * eased from one to the next so that nothing ever snaps.
 */
final class MazeMood {

    // Places that are not sections.
    static final int GLADE = -1;
    static final int WAY_OUT = -2;
    static final int DEAD_GLADE = 8;

    private static final float[] DAY_HIGH = {0.17f, 0.37f, 0.60f};
    private static final float[] DAY_LOW = {0.70f, 0.78f, 0.80f};
    private static final float[] DAWN_HIGH = {0.26f, 0.26f, 0.44f};
    private static final float[] DAWN_LOW = {0.98f, 0.66f, 0.44f};
    private static final float[] DUSK_HIGH = {0.30f, 0.10f, 0.20f};
    private static final float[] DUSK_LOW = {0.96f, 0.36f, 0.14f};
    private static final float[] NIGHT_HIGH = {0.008f, 0.014f, 0.040f};
    private static final float[] NIGHT_LOW = {0.035f, 0.085f, 0.120f};

    /** The colour of the air in each section, and in the dead camp. In full daylight. */
    private static final float[][] AIR = {
            {0.52f, 0.20f, 0.17f}, {0.68f, 0.49f, 0.32f}, {0.46f, 0.62f, 0.38f}, {0.80f, 0.73f, 0.56f},
            {0.28f, 0.53f, 0.56f}, {0.80f, 0.89f, 0.97f}, {0.43f, 0.32f, 0.60f}, {0.90f, 0.68f, 0.78f},
            {0.42f, 0.43f, 0.40f}};
    /** How far you can see in each, in blocks, at noon. */
    private static final float[] SIGHT = {74, 98, 104, 122, 88, 78, 82, 112, 70};

    private static final float[] high = NIGHT_HIGH.clone();
    private static final float[] low = NIGHT_LOW.clone();
    private static final float[] fog = NIGHT_LOW.clone();
    private static float far = 160;
    private static float day = 1;
    private static float glow;
    private static float murk;
    private static float rain;
    private static float shift;
    private static float open;
    private static int place = GLADE;
    private static boolean started;

    private MazeMood() {
    }

    /** Which section this is, or one of the places that are not one. */
    static int placeOf(BlockPos at) {
        int cx = Math.floorDiv(at.getX(), MazeData.CELL);
        int cz = Math.floorDiv(at.getZ(), MazeData.CELL);
        if (cx < 0 || cz < 0 || cx >= MazeData.GRID || cz >= MazeData.GRID) {
            return WAY_OUT;
        }
        return MazeData.inGlade(cx, cz) ? GLADE
                : DeadGlade.coversCell(cx, cz) ? DEAD_GLADE : MazeBuilder.sectionOf(cx, cz);
    }

    static String nameOf(int place) {
        return switch (place) {
            case GLADE -> "The Glade";
            case WAY_OUT -> "The Way Out";
            case DEAD_GLADE -> "The Dead Glade";
            default -> MazePlan.name(place);
        };
    }

    static int hueOf(int place) {
        return switch (place) {
            case GLADE -> 0xFF63D488;
            case WAY_OUT -> 0xFFF0C75A;
            case DEAD_GLADE -> 0xFF9A9C92;
            default -> MazePlan.hue(place);
        };
    }

    static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }
        MazeStatePayload s = ClientMazeState.active() ? ClientMazeState.state() : null;
        place = placeOf(mc.player.blockPosition());

        float turn = mc.level.getTimeOfDay(1.0f);
        float height = Mth.cos(turn * Mth.TWO_PI);
        float up = Mth.clamp((height + 0.10f) / 0.34f, 0.0f, 1.0f);
        up = up * up * (3 - 2 * up);
        float edge = (float) Math.pow(Mth.clamp(1.0f - Math.abs(height - 0.03f) / 0.42f, 0.0f, 1.0f), 1.3);
        boolean evening = turn < 0.5f;
        float mist = s != null && s.weather() == 1 ? 1.0f : 0.0f;
        float wet = s != null && s.weather() == 2 ? 1.0f : 0.0f;

        float[] h = new float[3];
        float[] l = new float[3];
        float[] f = new float[3];
        float light = 0.10f + 0.90f * up;
        float[] air = place >= 0 ? AIR[place] : null;
        for (int i = 0; i < 3; i++) {
            h[i] = Mth.lerp(edge * 0.85f, Mth.lerp(up, NIGHT_HIGH[i], DAY_HIGH[i]),
                    (evening ? DUSK_HIGH : DAWN_HIGH)[i]);
            l[i] = Mth.lerp(edge, Mth.lerp(up, NIGHT_LOW[i], DAY_LOW[i]), (evening ? DUSK_LOW : DAWN_LOW)[i]);
            f[i] = air == null ? l[i] : Mth.lerp(0.62f, l[i], air[i] * light);
            // Fog has the colour of whatever light there is, and no other.
            f[i] = Mth.lerp(mist, f[i], 0.10f + 0.10f * light);
            f[i] *= 1.0f - 0.35f * wet;
        }
        float sight = air == null ? 420.0f : SIGHT[place] * Mth.lerp(up, 0.60f, 1.0f);
        sight = Mth.lerp(mist, sight, air == null ? 84.0f : 24.0f) * (1.0f - 0.25f * wet);

        float k = started ? 0.045f : 1.0f;
        started = true;
        for (int i = 0; i < 3; i++) {
            high[i] = Mth.lerp(k, high[i], h[i]);
            low[i] = Mth.lerp(k, low[i], l[i]);
            fog[i] = Mth.lerp(k, fog[i], f[i]);
        }
        far = Mth.lerp(k, far, sight);
        day = Mth.lerp(k, day, up);
        glow = Mth.lerp(k, glow, edge);
        murk = Mth.lerp(k, murk, Math.max(mist, wet * 0.7f));
        rain = Mth.lerp(k, rain, wet);
        open = Mth.lerp(k, open, s != null && s.wayOut() != 0L ? 1.0f : 0.0f);
        // The eight seconds the walls take, at midnight.
        int since = s == null ? -1 : s.phase() + ClientMazeState.ticksSince() - s.dayLen() - s.nightLen() / 2;
        shift = Mth.lerp(0.12f, shift, since >= 0 && since < 180 ? 1.0f : 0.0f);
    }

    static void reset() {
        started = false;
        shift = 0;
        open = 0;
    }

    static int place() {
        return place;
    }

    static float[] high() {
        return high;
    }

    static float[] low() {
        return low;
    }

    static float[] fog() {
        return fog;
    }

    static float far() {
        return far;
    }

    /** 0 at night, 1 by day. */
    static float day() {
        return day;
    }

    /** How close the sun is to the horizon, either way. */
    static float glow() {
        return glow;
    }

    /** How much of the sky the weather has in front of it. */
    static float murk() {
        return murk;
    }

    static float rain() {
        return rain;
    }

    /** 1 while the walls are moving. */
    static float shift() {
        return shift;
    }

    /** 1 while the way out is standing open. */
    static float open() {
        return open;
    }
}

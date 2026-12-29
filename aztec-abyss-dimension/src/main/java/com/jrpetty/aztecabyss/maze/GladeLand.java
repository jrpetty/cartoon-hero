package com.jrpetty.aztecabyss.maze;

import com.jrpetty.aztecabyss.worldgen.Deco;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/**
 * The lie of the land in the Glade: how high the ground is, where the lake and
 * its beach are, and where people have worn a trail.
 *
 * <p>Nothing in here puts a block down. Everything that does asks these few
 * functions first, so the trees know where the trails run without looking, and
 * the tide knows what the beach is meant to be when somebody has dug it up.
 */
public final class GladeLand {

    static final int Y = MazeData.FLOOR_Y;
    static final int CX = MazeData.SPAWN_X;
    static final int CZ = MazeData.SPAWN_Z;

    /** The one tree in here that was here first. */
    public static final int OAK_X = 313;
    public static final int OAK_Z = 264;

    /** The middle of the patch they grow food in. */
    static final int PATCH_X = 265;
    static final int PATCH_Z = 309;

    private static final int MIN = MazeData.gladeMinBlock();
    private static final int WIDE = MazeData.gladeMaxBlock() - MIN + 1;

    private GladeLand() {
    }

    static float noise(int x, int z, int scale, int salt) {
        return MazeStone.noise(x, z, scale, salt);
    }

    /** 0 below nought, 1 above one, and no corners in between. */
    static double ease(double t) {
        double c = Math.max(0.0, Math.min(1.0, t));
        return c * c * (3.0 - 2.0 * c);
    }

    static double fromMiddle(int x, int z) {
        return Math.hypot(x - CX, z - CZ);
    }

    /** How far it is to the nearest of the four walls. */
    static int fromWall(int x, int z) {
        int max = MIN + WIDE - 1;
        return Math.min(Math.min(x - MIN, max - x), Math.min(z - MIN, max - z));
    }

    // ------------------------------------------------------------------
    // Trails
    // ------------------------------------------------------------------

    /** One to each door, north, east, south and west, starting at the gaps between the stones. */
    static final double[][] TRAILS = {
            {287, 276, 287, 270, 284, 262, 287, 253, 290.5, 245, 290.5, 238},
            {298, 287, 306, 286.5, 314, 289.5, 323, 292.5, 330, 290.5, 337, 290.5},
            {287, 298, 287, 304, 290, 312, 288, 322, 284.5, 330, 284.5, 337},
            {276, 287, 268, 288.5, 259, 284, 250, 281.5, 244, 284.5, 238, 284.5},
    };

    /** The lesser ones: to the beds under the oak, down to the beach, and to the crops. */
    private static final double[][] PATHS = {
            {304, 286, 308, 279, 310, 272},
            {288, 304, 294, 306, 300, 308},
            {289, 311, 281, 312, 274, 310},
    };

    private static double off(double[] line, int x, int z) {
        double best = Double.MAX_VALUE;
        for (int i = 0; i + 3 < line.length; i += 2) {
            double dx = line[i + 2] - line[i];
            double dz = line[i + 3] - line[i + 1];
            double t = ((x - line[i]) * dx + (z - line[i + 1]) * dz) / (dx * dx + dz * dz);
            double c = Math.max(0.0, Math.min(1.0, t));
            best = Math.min(best, Math.hypot(x - line[i] - dx * c, z - line[i + 1] - dz * c));
        }
        return best;
    }

    /** How far it is to the middle of the nearest of the four trails. */
    static double trail(int x, int z) {
        double best = Double.MAX_VALUE;
        for (double[] line : TRAILS) {
            best = Math.min(best, off(line, x, z));
        }
        return best;
    }

    /** The same, to the edge of a trail or a path. Below nought is on it. */
    static double worn(int x, int z) {
        double best = trail(x, z) - 1.9;
        for (double[] line : PATHS) {
            best = Math.min(best, off(line, x, z) - 1.0);
        }
        return best;
    }

    // ------------------------------------------------------------------
    // The lake
    // ------------------------------------------------------------------

    private static final double[][] WATER = {{311, 312, 10.0}, {302, 319, 6.8}, {319.5, 304.5, 5.2}, {317, 319, 6.2}};

    /** Below nought in the lake, and further below the further out. */
    public static double shore(int x, int z) {
        double best = Double.MAX_VALUE;
        for (double[] c : WATER) {
            best = Math.min(best, Math.hypot(x - c[0], z - c[1]) - c[2]);
        }
        return best + (noise(x, z, 6, 0x1A) - 0.5) * 3.4;
    }

    /** How wide the beach is on this bearing: widest on the side that faces the Box, and nothing behind. */
    private static double beach(int x, int z) {
        double dx = x - 311.0;
        double dz = z - 312.0;
        double facing = (-dx * 0.78 - dz * 0.63) / Math.max(1.0, Math.hypot(dx, dz));
        return 7.5 * ease((facing - 0.25) / 0.6) - 0.4 + (noise(x, z, 4, 0x42) - 0.5) * 1.6;
    }

    /** How deep the water is: a long way out before it is over your head off the beach, and not elsewhere. */
    static int depth(int x, int z) {
        double out = -shore(x, z);
        if (out <= 0.0) {
            return 0;
        }
        double shelf = beach(x, z) > 2.5 ? 2.3 : 1.25;
        return Math.min(5, 1 + (int) (out / shelf));
    }

    /** Whether this column is beach. */
    static boolean sandy(int x, int z) {
        double from = shore(x, z);
        return from > 0.0 && from <= beach(x, z);
    }

    /**
     * What there is to dig at the water's edge at this height: sand, clay or
     * gravel. Null anywhere that is not the beach or the bed of the lake.
     */
    public static Block loose(int x, int y, int z) {
        int deep = depth(x, z);
        if (deep > 0) {
            if (y != Y - deep) {
                return null;
            }
            float n = noise(x, z, 5, 0x43);
            return beach(x, z) > 1.5 || n > 0.46f ? Blocks.SAND : n > 0.30f ? Blocks.GRAVEL : Blocks.CLAY;
        }
        return sandy(x, z) && y >= Y - 1 && y <= top(x, z) ? Blocks.SAND : null;
    }

    /** Whether a hole can be dug here: the beach, the bed of the lake, and anything somebody has sunk in the water. */
    static boolean gives(int x, int y, int z) {
        int deep = depth(x, z);
        return deep > 0 ? y >= Y - deep && y <= Y : loose(x, y, z) != null;
    }

    // ------------------------------------------------------------------
    // The crops
    // ------------------------------------------------------------------

    /** Below nought in the patch. */
    static double patch(int x, int z) {
        double a = Math.hypot((x - PATCH_X) / 9.6, (z - PATCH_Z) / 4.9);
        return (a - 1.0) * 6.0 + (noise(x, z, 4, 0x44) - 0.5) * 1.8;
    }

    private static int rillAt(int x) {
        return PATCH_Z + (int) Math.round(1.3 * Math.sin((x - PATCH_X) / 2.7));
    }

    /** The trickle down the middle of it. */
    static boolean rill(int x, int z) {
        if (Math.abs(x - PATCH_X) > 9) {
            return false;
        }
        int a = rillAt(x);
        int b = rillAt(x + 1);
        return z >= Math.min(a, b) && z <= Math.max(a, b);
    }

    /** Turned earth, and near enough to the water to stay wet. */
    static boolean tilled(int x, int z) {
        if (patch(x, z) > 0.0 || rill(x, z)) {
            return false;
        }
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                if (rill(x + dx, z + dz)) {
                    return true;
                }
            }
        }
        return false;
    }

    // ------------------------------------------------------------------
    // Hills
    // ------------------------------------------------------------------

    /** Worked out once. It is asked for a great many times. */
    private static byte[] rises;

    /**
     * How many blocks the ground stands above the floor of the maze.
     *
     * <p>Flat round the Box, along the trails and at the water, and flat for the
     * first few blocks in from the walls, because on the wrong night the walls
     * come open and what comes through them needs somewhere to stand.
     */
    static int rise(int x, int z) {
        if (rises == null) {
            byte[] all = new byte[WIDE * WIDE];
            for (int i = 0; i < all.length; i++) {
                all[i] = (byte) roll(MIN + i % WIDE, MIN + i / WIDE);
            }
            rises = all;
        }
        int a = x - MIN;
        int b = z - MIN;
        return a < 0 || b < 0 || a >= WIDE || b >= WIDE ? 0 : rises[b * WIDE + a];
    }

    private static int roll(int x, int z) {
        double wet = shore(x, z);
        if (wet <= 0.0) {
            return 0;
        }
        if (sandy(x, z)) {
            return wet > 2.6 && noise(x, z, 4, 0x45) > 0.56f ? 1 : 0;
        }
        double knoll = 2.3 * (1.0 - ease((Math.hypot(x - OAK_X, z - OAK_Z) - 8.0) / 8.0));
        double hills = Math.max(0.0, (noise(x, z, 17, 0x40) * 0.72 + noise(x, z, 8, 0x41) * 0.28 - 0.36) * 9.5);
        double hold = ease((fromMiddle(x, z) - 19.0) / 10.0);
        hold = Math.min(hold, ease((fromWall(x, z) - 4.0) / 7.0));
        hold = Math.min(hold, ease((trail(x, z) - 3.0) / 8.0));
        hold = Math.min(hold, ease((wet - Math.max(0.0, beach(x, z)) - 1.0) / 6.0));
        hold = Math.min(hold, ease((patch(x, z) - 0.5) / 6.0));
        return (int) Math.floor(Math.max(knoll, hills * hold) + 0.15);
    }

    /** The top block of the ground. */
    public static int top(int x, int z) {
        return Y + rise(x, z);
    }

    /** How deep in the trees this is, 0 to 1: open in the middle and round the oak, close by the walls. */
    static double wooded(int x, int z) {
        double close = ease((fromMiddle(x, z) - 21.0) / 16.0);
        double meadow = 1.0 - ease((Math.hypot(x - OAK_X + 2, z - OAK_Z - 3) - 14.0) / 9.0);
        return close * (1.0 - meadow * 0.92);
    }

    /** A number from 0 to 1 that is always the same here, and has nothing to do with the next one along. */
    static float chance(int x, int z, int salt) {
        return Deco.hashUnit(x, 21, z, salt);
    }
}

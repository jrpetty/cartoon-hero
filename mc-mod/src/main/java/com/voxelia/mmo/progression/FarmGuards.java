package com.voxelia.mmo.progression;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Per-player memory for the two anti-AFK rules that need history: overfishing
 * (an AFK fish farm casts into the same water forever) and repeat landings (a
 * tower-jump farm lands on the same blocks forever). Plain data, no game types, so
 * the rules are unit-tested directly.
 */
public final class FarmGuards {
    private FarmGuards() {}

    private static final Map<UUID, FishingSpot> FISHING = new HashMap<>();
    private static final Map<UUID, Landings> LANDINGS = new HashMap<>();

    public static FishingSpot fishing(UUID player) {
        return FISHING.computeIfAbsent(player, k -> new FishingSpot());
    }

    public static Landings landings(UUID player) {
        return LANDINGS.computeIfAbsent(player, k -> new Landings());
    }

    /** Drops a player's history (on logout). */
    public static void forget(UUID player) {
        FISHING.remove(player);
        LANDINGS.remove(player);
    }

    /** Counts consecutive catches whose bobber landed near the same spot. */
    public static final class FishingSpot {
        /** A catch within this many blocks of the spot counts as the same spot. */
        public static final double RADIUS = 3.0;

        private double x, y, z;
        private int count;

        /** Records a catch at the bobber's position; returns how many in a row were in this spot. */
        public int record(double bx, double by, double bz) {
            double dx = bx - x, dy = by - y, dz = bz - z;
            if (count > 0 && dx * dx + dy * dy + dz * dz <= RADIUS * RADIUS) {
                count++;
            } else {
                x = bx;
                y = by;
                z = bz;
                count = 1;
            }
            return count;
        }
    }

    /** The player's recent fall landings, newest last. */
    public static final class Landings {
        /** A landing within this many blocks of a recent one counts as a repeat. */
        public static final double RADIUS = 3.0;
        /** How long a landing is remembered, in game ticks (one minute). */
        public static final long WINDOW_TICKS = 1200;
        private static final int KEEP = 8;

        private final Deque<double[]> recent = new ArrayDeque<>();

        /**
         * Records a landing at game time {@code now}; returns true if it repeats one
         * from the last minute (so it pays no XP). Repeats are still remembered.
         */
        public boolean landAndCheckRepeat(double lx, double ly, double lz, long now) {
            recent.removeIf(l -> now - (long) l[3] > WINDOW_TICKS);
            boolean repeat = false;
            for (double[] l : recent) {
                double dx = lx - l[0], dy = ly - l[1], dz = lz - l[2];
                if (dx * dx + dy * dy + dz * dz <= RADIUS * RADIUS) {
                    repeat = true;
                    break;
                }
            }
            recent.addLast(new double[]{lx, ly, lz, now});
            while (recent.size() > KEEP) recent.removeFirst();
            return repeat;
        }
    }
}

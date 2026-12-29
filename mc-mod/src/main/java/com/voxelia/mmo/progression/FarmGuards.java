package com.voxelia.mmo.progression;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Per-player memory for the anti-AFK rules that need history: overfishing (an AFK
 * fish farm casts into the same water forever), repeat landings (a tower-jump farm
 * lands on the same pads forever) and brewing pace (a wall of hopper-fed stands).
 * Plain data, no game types, so the rules are unit-tested directly.
 *
 * <p>History survives logging out — relogging must not reset a guard — and is only
 * dropped when the server stops. Every entry ages out, so memory stays small.
 */
public final class FarmGuards {
    private FarmGuards() {}

    private static final Map<UUID, FishingSpot> FISHING = new HashMap<>();
    private static final Map<UUID, Landings> LANDINGS = new HashMap<>();
    private static final Map<UUID, Brews> BREWS = new HashMap<>();

    public static FishingSpot fishing(UUID player) {
        return FISHING.computeIfAbsent(player, k -> new FishingSpot());
    }

    public static Landings landings(UUID player) {
        return LANDINGS.computeIfAbsent(player, k -> new Landings());
    }

    public static Brews brews(UUID player) {
        return BREWS.computeIfAbsent(player, k -> new Brews());
    }

    /** Drops everyone's history (when the server stops; singleplayer reuses it per world). */
    public static void clearAll() {
        FISHING.clear();
        LANDINGS.clear();
        BREWS.clear();
    }

    /**
     * Counts recent catches near where the bobber landed. Every catch is remembered for
     * {@link #WINDOW_TICKS}, so switching between two spots, or relogging, doesn't reset
     * the count the way remembering only the last spot did.
     */
    public static final class FishingSpot {
        /** A catch within this many blocks counts as the same spot. */
        public static final double RADIUS = 3.0;
        /** How long a catch is remembered, in game ticks (twenty minutes). */
        public static final long WINDOW_TICKS = 24_000;
        private static final int KEEP = 64;

        private final Deque<double[]> recent = new ArrayDeque<>();

        /** Records a catch at the bobber's position and game time; returns how many recent catches were in this spot, this one included. */
        public int record(double bx, double by, double bz, long now) {
            recent.removeIf(c -> now - (long) c[3] > WINDOW_TICKS);
            int count = 1;
            for (double[] c : recent) {
                double dx = bx - c[0], dy = by - c[1], dz = bz - c[2];
                if (dx * dx + dy * dy + dz * dz <= RADIUS * RADIUS) count++;
            }
            recent.addLast(new double[]{bx, by, bz, now});
            while (recent.size() > KEEP) recent.removeFirst();
            return count;
        }
    }

    /** The player's recent fall landings, newest last. */
    public static final class Landings {
        /** A landing within this many blocks of a recent one counts as a repeat. */
        public static final double RADIUS = 3.0;
        /** How long a landing is remembered, in game ticks (one minute). */
        public static final long WINDOW_TICKS = 1200;
        /**
         * At most this many landings a minute pay, wherever they are — so rotating
         * between a ring of landing pads (each far enough from the last) stops paying too.
         */
        public static final int MAX_PER_WINDOW = 6;
        private static final int KEEP = 32;

        private final Deque<double[]> recent = new ArrayDeque<>();

        /**
         * Records a landing at game time {@code now}; returns true if it pays no XP —
         * it repeats a spot from the last minute, or the minute's quota is used up.
         * Every landing is remembered, paid or not.
         */
        public boolean landAndCheckRepeat(double lx, double ly, double lz, long now) {
            recent.removeIf(l -> now - (long) l[3] > WINDOW_TICKS);
            boolean repeat = recent.size() >= MAX_PER_WINDOW;
            for (double[] l : recent) {
                if (repeat) break;
                double dx = lx - l[0], dy = ly - l[1], dz = lz - l[2];
                if (dx * dx + dy * dy + dz * dz <= RADIUS * RADIUS) repeat = true;
            }
            recent.addLast(new double[]{lx, ly, lz, now});
            while (recent.size() > KEEP) recent.removeFirst();
            return repeat;
        }
    }

    /** Brewing pace: how many brewed potions paid in the last minute. */
    public static final class Brews {
        /** How long a paid brew is remembered, in game ticks (one minute). */
        public static final long WINDOW_TICKS = 1200;

        private final Deque<Long> paid = new ArrayDeque<>();

        /** True (and counted) if another brewed potion may pay now under {@code limitPerMinute}; 0 means no limit. */
        public boolean tryPay(long now, int limitPerMinute) {
            while (!paid.isEmpty() && now - paid.peekFirst() > WINDOW_TICKS) paid.removeFirst();
            if (limitPerMinute > 0 && paid.size() >= limitPerMinute) return false;
            paid.addLast(now);
            return true;
        }
    }
}

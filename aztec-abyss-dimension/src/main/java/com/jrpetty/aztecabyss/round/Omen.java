package com.jrpetty.aztecabyss.round;

import net.minecraft.util.RandomSource;

/**
 * An omen: one round in a few plays by a different rule.
 *
 * <p>Rounds used to differ by one number - how many - and, now and then, by
 * fog. An omen changes what the round <em>is</em>: a hundred small fast things
 * instead of thirty, a handful of giants, a horde that blows up when you kill
 * it. Each is announced as it falls, colours the sky for as long as it lasts,
 * and is worth something to have lived through: the blessings offered after an
 * omen are drawn from better odds.
 *
 * <p>The ordinal travels to the client packed into the run-state payload, so
 * new omens go on the end.
 */
public enum Omen {

    NONE("", "", 0xFFFFFFFF, 0, 0),
    FOG("CREEPING FOG", "They'll be on you before you see them.", 0xFF9AA59A, 4, 10),
    SWARM("THE SWARM", "Twice as many. Half as tough. All of them fast.", 0xFF9BD34A, 3, 10),
    TITANS("WALK OF THE TITANS", "Few of them. None of them small.", 0xFFE0A040, 5, 8),
    VOLATILE("VOLATILE BLOOD", "They burst when they die. Mind where you kill them.", 0xFFFF7A3C, 4, 9),
    BLOOD_MOON("BLOOD MOON", "They hit harder - and every kill heals you.", 0xFFE5534B, 6, 8),
    TOTALITY("TOTALITY", "The sun goes out. You strike harder in the dark, and so do they.", 0xFF9C7BFF, 7, 7);

    private final String title;
    private final String line;
    private final int colour;
    private final int minRound;
    private final int weight;

    Omen(String title, String line, int colour, int minRound, int weight) {
        this.title = title;
        this.line = line;
        this.colour = colour;
        this.minRound = minRound;
        this.weight = weight;
    }

    public String title() {
        return title;
    }

    public String line() {
        return line;
    }

    /** ARGB, for the HUD line and the title card. */
    public int colour() {
        return colour;
    }

    public static Omen byId(int id) {
        Omen[] all = values();
        return id >= 0 && id < all.length ? all[id] : NONE;
    }

    /** A weighted draw among the omens this round is deep enough for, never the same one twice running. */
    public static Omen roll(RandomSource rng, int round, Omen last) {
        int total = 0;
        for (Omen o : values()) {
            if (o != NONE && o != last && round >= o.minRound) {
                total += o.weight;
            }
        }
        if (total <= 0) {
            return NONE;
        }
        int pick = rng.nextInt(total);
        for (Omen o : values()) {
            if (o != NONE && o != last && round >= o.minRound) {
                pick -= o.weight;
                if (pick < 0) {
                    return o;
                }
            }
        }
        return NONE;
    }

    /** How much bigger or smaller the wave is under this omen. */
    public double countFactor() {
        return switch (this) {
            case SWARM -> 1.9;
            case TITANS -> 0.42;
            default -> 1.0;
        };
    }
}

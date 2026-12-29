package com.jrpetty.aztecabyss.maze;

import com.jrpetty.aztecabyss.config.AbyssConfig;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;


/**
 * The maze's own clock, and the shape of a single game.
 *
 * <h2>Why the maze needed a clock of its own</h2>
 *
 * <p>Every schedule in here was read straight off {@code level.getDayTime()},
 * which for any dimension that is not the overworld is the <em>overworld's</em>
 * time. The maze was therefore not running on a clock at all - it was running on
 * whatever hour it happened to be somewhere else. Someone sleeping in a bed on
 * the surface skipped the maze's night. An operator typing {@code /time set day}
 * threw the doors open. The day counter counted the overworld's days, so a maze
 * built on Tuesday started on "day 400".
 *
 * <p>Worse, none of it could be tuned. A night is 11500 vanilla ticks and that
 * is that; asking for a ten-minute night was asking for something the code had
 * no way to express, because the length of a night was not a number anywhere.
 * Now it is two numbers in the config and everything else is derived.
 *
 * <h2>How the sky follows</h2>
 *
 * <p>{@code setDayTime} on a non-overworld level is a no-op - the level data is
 * a read-only view of the overworld's - so the sky cannot be moved server-side.
 * Instead each player standing in the maze is sent a time packet every tick with
 * the phase mapped onto a vanilla day, and the daylight-cycle flag turned off so
 * their client holds exactly what it is given rather than drifting on. Step out
 * of the maze and the server's own broadcast puts the real sky back within a
 * second.
 *
 * <h2>What a game is</h2>
 *
 * <p>A game runs from the first person walking in to the last person leaving,
 * however they leave - out through the portal or out in a box. When the maze
 * empties the session is over, and the next one re-rolls which of the seven
 * layouts is day one. They still run in order after that, so a game that opens
 * on Saturday's maze goes Sunday, Monday, Tuesday; the next game might open on
 * Wednesday's. The order is the constant and the entry point is the variable,
 * which is the thing worth remembering about a maze you are meant to learn.
 */
public final class MazeClock extends SavedData {

    public static final String NAME = "aztecabyss_maze_clock";

    /** The last minute of daylight is the warning. */
    private static final int DUSK_WARNING_SECONDS = 60;

    /** Late afternoon, on vanilla's clock: where the dusk warning starts. */
    private static final long SKY_LATE = 11300L;
    /** The sun just under the horizon, the west still red: the doors meet. */
    private static final long SKY_SEALED = 13000L;
    /** The first grey in the east. */
    private static final long SKY_FIRST_LIGHT = 22300L;

    /** Ticks into the current maze day. */
    private int phase;
    /** Which day of this game it is, from zero. */
    private int day;
    /** Bumped every time a game ends, so anything cached per game can notice. */
    private int session;
    /** True once somebody has actually been inside during this game. */
    private boolean played;

    /**
     * Everybody who is in the maze, including anybody who logged out standing
     * in it.
     *
     * <p>A game used to be over the moment the last player disappeared from the
     * dimension, and logging out looks exactly like that. So does restarting the
     * server. Four days of work ended because somebody's connection dropped, and
     * they came back to a different maze on day one.
     */
    private final java.util.Set<java.util.UUID> inside = new java.util.LinkedHashSet<>();
    /** When the way out closes, as a game-time tick. Zero until somebody has found it. */
    private long escapeUntil;
    /** The day whose walls are held still while it is open. */
    private int escapeDay;
    /** Who got through, in the order they did, for the summary. */
    private final java.util.List<String> escapees = new java.util.ArrayList<>();
    /** The layout whose last stand has already been raised, so it happens once. */
    private String horde = "";
    /** The last day whose night has been filled. */
    private int fellOn = -1;

    // ------------------------------------------------------------------
    // Lengths, all derived from two config numbers
    // ------------------------------------------------------------------

    public static int dayTicks() {
        return AbyssConfig.MAZE_DAY_SECONDS.get() * 20;
    }

    public static int nightTicks() {
        return AbyssConfig.MAZE_NIGHT_SECONDS.get() * 20;
    }

    public static int cycleTicks() {
        return dayTicks() + nightTicks();
    }

    // ------------------------------------------------------------------
    // Reading the clock
    // ------------------------------------------------------------------

    public int phase() {
        return phase;
    }

    public int day() {
        return day;
    }

    public int session() {
        return session;
    }

    public boolean isNight() {
        return phase >= dayTicks();
    }

    /**
     * Sleeps the night away: jumps the phase to the last tick before dawn, so
     * the very next advance rolls the day over through the same code every
     * dawn goes through - the reshape, the Box, the day counter, all of it.
     */
    public void skipToDawn() {
        if (!isNight()) {
            return;
        }
        phase = cycleTicks() - 1;
        setDirty();
    }

    /** Seconds left in whichever phase is running. */
    public int secondsLeftInPhase() {
        int end = isNight() ? cycleTicks() : dayTicks();
        return Math.max(0, (end - phase) / 20);
    }

    public boolean inDuskWarning() {
        int d = dayTicks();
        return phase < d && phase >= d - DUSK_WARNING_SECONDS * 20;
    }

    /**
     * Midnight: halfway through the night, and the moment the walls move.
     *
     * <p>Reported as "did we just cross it" rather than "is it now", because the
     * reshape has to fire exactly once and the clock is the only thing that
     * knows how far it moved.
     */
    public boolean crossedMidnight(int advancedBy) {
        int mid = dayTicks() + nightTicks() / 2;
        return phase >= mid && phase - advancedBy < mid;
    }

    /** How far through the whole day we are, for the bar. */
    public float progress() {
        int c = Math.max(1, cycleTicks());
        return Math.max(0.0F, Math.min(1.0F, (float) phase / (float) c));
    }

    // ------------------------------------------------------------------
    // Running it
    // ------------------------------------------------------------------

    /**
     * Moves the clock on. Returns true if the day rolled over.
     *
     * <p>Rollover subtracts a cycle rather than taking a modulus so that
     * changing the config mid-world moves the next day rather than
     * retroactively rewriting which day it is.
     */
    public boolean advance(int by) {
        phase += by;
        setDirty();
        int c = cycleTicks();
        if (phase < c) {
            return false;
        }
        phase -= c;
        if (phase >= c) {
            phase = 0; // config shrank under us; do not spiral
        }
        day++;
        return true;
    }

    /**
     * Notes that somebody is actually here.
     *
     * @return true only on the transition - the moment a game begins. The first
     *         day never had a beginning anybody could hook: the day rollover is
     *         what fired the morning delivery, and day zero has no rollover
     *         before it, so the opening crate was silently never delivered.
     */
    public boolean markPlayed() {
        if (played) {
            return false;
        }
        played = true;
        setDirty();
        return true;
    }

    public boolean played() {
        return played;
    }

    /**
     * Ends the game and sets up the next one.
     *
     * <p>Everything about the new game's maze - which doors stand open, which
     * portal is live each day - follows deterministically from the new session
     * number, over in {@link MazeDoors}.
     */
    public void newGame(MinecraftServer server) {
        session++;
        day = 0;
        phase = 0;
        played = false;
        inside.clear();
        endEscape();
        horde = "";
        fellOn = -1;
        setDirty();
    }

    // ------------------------------------------------------------------
    // Who is in it
    // ------------------------------------------------------------------

    /** Once a second: who is in here, who has gone, and who is only offline. */
    void rollCall(ServerLevel level) {
        boolean changed = inside.removeIf(id -> {
            ServerPlayer p = level.getServer().getPlayerList().getPlayer(id);
            return p != null && (p.serverLevel() != level || !p.isAlive());
        });
        for (ServerPlayer p : level.players()) {
            if (p.isAlive()) {
                changed |= inside.add(p.getUUID());
            }
        }
        if (changed) {
            setDirty();
        }
    }

    /** Whether somebody who is not here right now will be here when they log back in. */
    boolean expecting() {
        return !inside.isEmpty();
    }

    /** Whether this player's game is the one still running. */
    boolean holdsPlaceFor(java.util.UUID id) {
        return inside.contains(id);
    }

    /** They are not coming back: dead, or out. */
    void gone(java.util.UUID id) {
        if (inside.remove(id)) {
            setDirty();
        }
    }

    /** The game is over for everybody, here or not. */
    void everybodyGone() {
        inside.clear();
        setDirty();
    }

    // ------------------------------------------------------------------
    // The way out
    // ------------------------------------------------------------------

    public long escapeUntil() {
        return escapeUntil;
    }

    int escapeDay() {
        return escapeDay;
    }

    java.util.List<String> escapees() {
        return escapees;
    }

    void openEscape(long until, int standing) {
        escapeUntil = until;
        escapeDay = standing;
        setDirty();
    }

    void escaped(String name) {
        escapees.add(name);
        setDirty();
    }

    void endEscape() {
        escapeUntil = 0L;
        escapees.clear();
        setDirty();
    }

    /** True once for each night, however the clock got there and however often the server has been restarted since. */
    boolean nightfall() {
        if (!isNight() || fellOn == day) {
            return false;
        }
        fellOn = day;
        setDirty();
        return true;
    }

    /** True the first time it is asked about a given day's exit. */
    boolean raiseHorde(String layout) {
        if (horde.equals(layout)) {
            return false;
        }
        horde = layout;
        setDirty();
        return true;
    }

    // ------------------------------------------------------------------
    // The sky
    // ------------------------------------------------------------------

    /**
     * The phase, expressed as a vanilla day time.
     *
     * <p>Four stretches rather than two halves. Vanilla's sun is still well up
     * at 12000, so mapping the seal onto that hour left the first minute or two
     * of every night in broad daylight, doors shut and Grievers out under a blue
     * sky. The sun goes down over the same minute as the dusk warning, it is
     * dark when the doors meet, it stays dark, and the last minute before they
     * open is the sky getting light. Whatever the real lengths are, none of it
     * is skipped.
     */
    public long skyTime() {
        int d = Math.max(4, dayTicks());
        int n = Math.max(4, nightTicks());
        int dusk = Math.min(DUSK_WARNING_SECONDS * 20, d / 4);
        int dawn = Math.min(DUSK_WARNING_SECONDS * 20, n / 4);
        if (phase < d - dusk) {
            return stretch(phase, d - dusk, 0L, SKY_LATE);
        }
        if (phase < d) {
            return stretch(phase - (d - dusk), dusk, SKY_LATE, SKY_SEALED);
        }
        int into = phase - d;
        if (into < n - dawn) {
            return stretch(into, n - dawn, SKY_SEALED, SKY_FIRST_LIGHT);
        }
        return stretch(into - (n - dawn), dawn, SKY_FIRST_LIGHT, 24000L);
    }

    private static long stretch(int at, int of, long from, long to) {
        return from + (long) ((to - from) * Math.min(1.0, at / (double) of));
    }

    /**
     * Puts the maze's sky on the screen of everyone standing in it.
     *
     * <p>Every tick, and with the cycle flag off. Sending less often would let
     * the client tick its own day time on between packets at vanilla speed,
     * which is precisely the speed we are overriding, and the sky would stutter
     * once a second.
     */
    public void pushSky(ServerLevel level) {
        if (level.players().isEmpty()) {
            return;
        }
        ClientboundSetTimePacket packet =
                new ClientboundSetTimePacket(level.getGameTime(), skyTime(), false);
        for (ServerPlayer p : level.players()) {
            p.connection.send(packet);
        }
    }

    // ------------------------------------------------------------------
    // Persistence
    // ------------------------------------------------------------------

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("Phase", phase);
        tag.putInt("Day", day);
        tag.putInt("Session", session);
        tag.putBoolean("Played", played);
        net.minecraft.nbt.ListTag here = new net.minecraft.nbt.ListTag();
        for (java.util.UUID id : inside) {
            here.add(net.minecraft.nbt.StringTag.valueOf(id.toString()));
        }
        tag.put("Inside", here);
        tag.putLong("EscapeUntil", escapeUntil);
        tag.putInt("EscapeDay", escapeDay);
        net.minecraft.nbt.ListTag out = new net.minecraft.nbt.ListTag();
        for (String name : escapees) {
            out.add(net.minecraft.nbt.StringTag.valueOf(name));
        }
        tag.put("Escapees", out);
        tag.putString("Horde", horde);
        tag.putInt("FellOn", fellOn);
        return tag;
    }

    public static MazeClock load(CompoundTag tag, HolderLookup.Provider registries) {
        MazeClock c = new MazeClock();
        c.phase = tag.getInt("Phase");
        c.day = tag.getInt("Day");
        c.session = tag.getInt("Session");
        c.played = tag.getBoolean("Played");
        for (net.minecraft.nbt.Tag id : tag.getList("Inside", net.minecraft.nbt.Tag.TAG_STRING)) {
            try {
                c.inside.add(java.util.UUID.fromString(id.getAsString()));
            } catch (IllegalArgumentException ignored) {
                // One unreadable name is one player who starts again, not a
                // world that will not load.
            }
        }
        c.escapeUntil = tag.getLong("EscapeUntil");
        c.escapeDay = tag.getInt("EscapeDay");
        for (net.minecraft.nbt.Tag name : tag.getList("Escapees", net.minecraft.nbt.Tag.TAG_STRING)) {
            c.escapees.add(name.getAsString());
        }
        c.horde = tag.getString("Horde");
        c.fellOn = tag.contains("FellOn") ? tag.getInt("FellOn") : -1;
        return c;
    }

    public static SavedData.Factory<MazeClock> factory() {
        return new SavedData.Factory<>(MazeClock::new, MazeClock::load, null);
    }

    public static MazeClock get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(factory(), NAME);
    }

    public static MazeClock get(ServerLevel level) {
        return get(level.getServer());
    }
}

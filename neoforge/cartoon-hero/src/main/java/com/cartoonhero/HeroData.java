package com.cartoonhero;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * A player's hero state, stored as a data attachment.
 * <p>
 * The server's copy is authoritative. The client keeps its own copy on the
 * local player to predict moves instantly; {@link HeroAbilities#sync} pushes
 * the server's energy back down so the two never drift for long.
 * <p>
 * Only energy and the hint counter are saved: everything else describes a move
 * in progress and should not survive a relog.
 */
public final class HeroData {
    public static final float MAX_ENERGY = 100.0F;
    /** Energy waits this long after a move before refilling, so spamming moves drains the meter. */
    public static final int REGEN_DELAY_TICKS = 20;
    /** How long fall damage stays absorbed after a ground pound lands (see {@link HeroAbilities#absorbsFall}). */
    static final int SAFE_LANDING_TICKS = 10;

    public static final Codec<HeroData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.FLOAT.fieldOf("energy").forGetter(HeroData::energy),
            Codec.INT.optionalFieldOf("hints_shown", 0).forGetter(HeroData::hintsShown)
    ).apply(instance, HeroData::new));

    private float energy;
    private int hintsShown;

    private int regenDelay;
    private boolean airJumpUsed;
    private boolean pounding;
    private double poundStartY;
    private int poundTicks;
    private int safeLandingTicks;
    private int dashTicks;
    private int dashCooldown;
    private Vec3 dashLastPos = Vec3.ZERO;
    private final IntSet dashHits = new IntOpenHashSet();
    private boolean wasHeroMode;
    private int lastSeq;
    private float lastSyncedEnergy = -1;

    public HeroData() {
        this(MAX_ENERGY, 0);
    }

    private HeroData(float energy, int hintsShown) {
        this.energy = Mth.clamp(energy, 0, MAX_ENERGY);
        this.hintsShown = hintsShown;
    }

    // ---- energy -----------------------------------------------------------

    public float energy() {
        return energy;
    }

    public void setEnergy(float energy) {
        this.energy = Mth.clamp(energy, 0, MAX_ENERGY);
    }

    public int regenDelay() {
        return regenDelay;
    }

    void setRegenDelay(int ticks) {
        regenDelay = Math.max(0, ticks);
    }

    /** Spends energy if there is enough; a refused move costs nothing. */
    public boolean trySpend(float cost) {
        if (energy < cost) {
            return false;
        }
        energy -= cost;
        regenDelay = REGEN_DELAY_TICKS;
        return true;
    }

    /** Advances timers by one tick. Runs on both sides so the client's prediction matches the server. */
    void tick(float regenPerTick) {
        if (regenDelay > 0) {
            regenDelay--;
        } else {
            energy = Math.min(MAX_ENERGY, energy + regenPerTick);
        }
        if (dashTicks > 0) {
            dashTicks--;
        }
        if (dashCooldown > 0) {
            dashCooldown--;
        }
        if (pounding) {
            poundTicks++;
        }
        if (safeLandingTicks > 0) {
            safeLandingTicks--;
        }
    }

    // ---- moves in progress -------------------------------------------------

    public boolean airJumpUsed() {
        return airJumpUsed;
    }

    void useAirJump() {
        airJumpUsed = true;
    }

    /** Touching the ground recharges the double jump. */
    void land() {
        airJumpUsed = false;
    }

    public boolean isPounding() {
        return pounding;
    }

    double poundStartY() {
        return poundStartY;
    }

    public int poundTicks() {
        return poundTicks;
    }

    void startPound(double fromY) {
        pounding = true;
        poundStartY = fromY;
        poundTicks = 0;
    }

    /** @param landed whether the pound ended on the ground, which starts the safe-landing window */
    void stopPound(boolean landed) {
        pounding = false;
        poundTicks = 0;
        if (landed) {
            safeLandingTicks = SAFE_LANDING_TICKS;
        }
    }

    boolean landingIsSafe() {
        return pounding || safeLandingTicks > 0;
    }

    public boolean isDashing() {
        return dashTicks > 0;
    }

    public int dashTicks() {
        return dashTicks;
    }

    int dashCooldown() {
        return dashCooldown;
    }

    void startDash(Vec3 from) {
        dashTicks = HeroAbilities.DASH_TICKS;
        dashCooldown = HeroAbilities.DASH_COOLDOWN_TICKS;
        dashLastPos = from;
        dashHits.clear();
    }

    Vec3 dashLastPos() {
        return dashLastPos;
    }

    void setDashLastPos(Vec3 pos) {
        dashLastPos = pos;
    }

    /** Each target can be bowled over once per dash. Returns false if it was already hit. */
    boolean markDashHit(int entityId) {
        return dashHits.add(entityId);
    }

    /** Hero Mode ended: drop any half-finished move (a pound in progress is allowed to land). */
    void endMoves() {
        dashTicks = 0;
        airJumpUsed = false;
    }

    // ---- bookkeeping -------------------------------------------------------

    int hintsShown() {
        return hintsShown;
    }

    void countHint() {
        hintsShown++;
    }

    boolean wasHeroMode() {
        return wasHeroMode;
    }

    void setWasHeroMode(boolean heroMode) {
        wasHeroMode = heroMode;
    }

    /** Server: the latest move sequence received. Client: the latest move sequence sent. */
    public int lastSeq() {
        return lastSeq;
    }

    /**
     * Server side. Packets arrive in order, so the latest is the highest; assigning
     * (rather than keeping a maximum) also follows the client's counter when it
     * restarts with a fresh local player after a dimension change.
     */
    void acknowledge(int seq) {
        lastSeq = seq;
    }

    int nextSeq() {
        return ++lastSeq;
    }

    boolean needsSync() {
        return Math.abs(energy - lastSyncedEnergy) > 0.01F;
    }

    void markSynced() {
        lastSyncedEnergy = energy;
    }
}

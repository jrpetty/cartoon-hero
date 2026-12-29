package com.jrpetty.aztecabyss.round;

import net.minecraft.core.BlockPos;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * The single, server-wide shared state for an active Abyss run. Because there
 * is one physical arena, all players inside it share one round counter, one
 * zombie pool, and one ritual - this is what turns the mode from parallel solo
 * runs into true co-op.
 *
 * Lifecycle is owned by {@link RoundManager}: created when the first player
 * enters an idle Abyss, torn down when the last participant leaves or the run
 * ends.
 */
public final class AbyssGame {

    public enum Phase { IDLE, BETWEEN_ROUNDS, IN_ROUND, ENDED }

    private Phase phase = Phase.IDLE;
    private int round = 0;
    private int killsThisRound = 0;
    private int killsNeededThisRound = 0;
    private int spawnedThisRound = 0;
    private int aliveZombies = 0;
    private long phaseChangedAt = 0L;
    private long lastAmbientAt = 0L;

    /** Players currently taking part in this run (still alive / downed, not yet sent home). */
    private final Set<UUID> participants = new LinkedHashSet<>();

    /** True once this run has ever had more than one participant - classifies the run as co-op. */
    private boolean everMultiplayer = false;

    /** Which arena this run is being fought in. Fixed when the first player enters. */
    private com.jrpetty.aztecabyss.worldgen.ArenaMap map = com.jrpetty.aztecabyss.worldgen.ArenaMap.TEMPLE;

    // --- Defence objective (maps that have something to protect) ---
    /**
     * Max health of the objective: 300 hearts.
     *
     * <p>Stored in health points, which is what everything that damages or heals
     * it deals in - so 300 hearts is 600 here, the same two-points-per-heart the
     * player bar uses. Repair and regeneration are both expressed as fractions of
     * this pool, so retuning the number does not quietly change how long a
     * diamond or a between-round tick is worth.
     */
    public static final float OBJECTIVE_MAX_HEALTH = 600.0f;
    private float objectiveHealth = OBJECTIVE_MAX_HEALTH;

    // --- Boss-round state (rounds 10 and the final round summon the Warden) ---
    /** True while the current round is a boss round. */
    private boolean bossRound = false;
    /** True while the boss is alive; flips false when it dies or vanishes. */
    private boolean bossActive = false;
    /** The living boss's UUID (null until spawned this round). */
    private UUID bossId = null;
    /** Cached boss HP fraction (0..1) for driving the boss bar. */
    private float bossHealthFraction = 0f;
    /** Game-time of the boss's last special ability, for cooldown pacing. */
    private long lastBossAbilityAt = 0L;
    /** True once the boss has crossed its enrage threshold this round. */
    private boolean bossEnraged = false;
    /** Game-time the pending ground slam lands (0 = none charging), for the dodge window. */
    private long bossSlamAt = 0L;

    // --- Special "fog" rounds (randomised, every 5-8 waves) ---
    /** The next round number that will fall under an omen. */
    private int nextFogRound = 0;
    /** True while the current round is a fog round. */
    private boolean fogRound = false;
    /** The rule this round plays by, and the last one that did. */
    private Omen omen = Omen.NONE;
    private Omen lastOmen = Omen.NONE;

    // --- Easter-egg ritual state ---
    /** Braziers lit so far, in the order the player lit them. */
    private final List<Integer> ritualSequence = new ArrayList<>();
    private boolean altarFed = false;
    private boolean ritualComplete = false;
    private BlockPos vaultDoorPos = null;

    public Phase getPhase() {
        return phase;
    }

    public void setPhase(Phase phase) {
        this.phase = phase;
    }

    public int getRound() {
        return round;
    }

    public void setRound(int round) {
        this.round = round;
    }

    public int getKillsThisRound() {
        return killsThisRound;
    }

    public void setKillsThisRound(int v) {
        this.killsThisRound = v;
    }

    public int getKillsNeededThisRound() {
        return killsNeededThisRound;
    }

    public void setKillsNeededThisRound(int v) {
        this.killsNeededThisRound = v;
    }

    public int getSpawnedThisRound() {
        return spawnedThisRound;
    }

    public void setSpawnedThisRound(int v) {
        this.spawnedThisRound = v;
    }

    public int getAliveZombies() {
        return aliveZombies;
    }

    public void setAliveZombies(int v) {
        this.aliveZombies = Math.max(0, v);
    }

    public long getPhaseChangedAt() {
        return phaseChangedAt;
    }

    public void setPhaseChangedAt(long v) {
        this.phaseChangedAt = v;
    }

    public long getLastAmbientAt() {
        return lastAmbientAt;
    }

    public void setLastAmbientAt(long v) {
        this.lastAmbientAt = v;
    }

    public Set<UUID> getParticipants() {
        return participants;
    }

    public void addParticipant(UUID id) {
        participants.add(id);
        if (participants.size() > 1) {
            everMultiplayer = true;
        }
    }

    public boolean isMultiplayerRun() {
        return everMultiplayer;
    }

    public float getObjectiveHealth() {
        return objectiveHealth;
    }

    public void setObjectiveHealth(float v) {
        this.objectiveHealth = Math.max(0.0f, Math.min(OBJECTIVE_MAX_HEALTH, v));
    }

    public float objectiveFraction() {
        return objectiveHealth / OBJECTIVE_MAX_HEALTH;
    }

    /** True when this run has something to defend and it's still standing. */
    public boolean hasLiveObjective() {
        return map.objective() != null && objectiveHealth > 0.0f;
    }

    public com.jrpetty.aztecabyss.worldgen.ArenaMap getMap() {
        return map;
    }

    public void setMap(com.jrpetty.aztecabyss.worldgen.ArenaMap map) {
        this.map = map;
    }

    // --- Boss round ---

    public boolean isBossRound() {
        return bossRound;
    }

    public void setBossRound(boolean v) {
        this.bossRound = v;
    }

    public boolean isBossActive() {
        return bossActive;
    }

    public void setBossActive(boolean v) {
        this.bossActive = v;
    }

    public UUID getBossId() {
        return bossId;
    }

    public void setBossId(UUID id) {
        this.bossId = id;
    }

    /** True once the boss has been spawned this round (even if since slain). */
    public boolean isBossSpawned() {
        return bossId != null;
    }

    public float getBossHealthFraction() {
        return bossHealthFraction;
    }

    public void setBossHealthFraction(float v) {
        this.bossHealthFraction = v;
    }

    public long getLastBossAbilityAt() {
        return lastBossAbilityAt;
    }

    public void setLastBossAbilityAt(long v) {
        this.lastBossAbilityAt = v;
    }

    public boolean isBossEnraged() {
        return bossEnraged;
    }

    public void setBossEnraged(boolean v) {
        this.bossEnraged = v;
    }

    public long getBossSlamAt() {
        return bossSlamAt;
    }

    public void setBossSlamAt(long v) {
        this.bossSlamAt = v;
    }

    public int getNextFogRound() {
        return nextFogRound;
    }

    public void setNextFogRound(int v) {
        this.nextFogRound = v;
    }

    public Omen getOmen() {
        return omen;
    }

    public void setOmen(Omen v) {
        if (v != Omen.NONE) {
            this.lastOmen = v;
        }
        this.omen = v;
        this.fogRound = v == Omen.FOG;
    }

    /** The last omen that fell, whether or not it is still up. */
    public Omen getLastOmen() {
        return lastOmen;
    }

    public boolean isFogRound() {
        return fogRound;
    }

    public void setFogRound(boolean v) {
        this.fogRound = v;
    }

    public void removeParticipant(UUID id) {
        participants.remove(id);
    }

    public boolean isParticipant(UUID id) {
        return participants.contains(id);
    }

    // --- Ritual ---

    public List<Integer> getRitualSequence() {
        return ritualSequence;
    }

    public boolean isBrazierLit(int index) {
        return ritualSequence.contains(index);
    }

    public void lightBrazier(int index) {
        if (!ritualSequence.contains(index)) {
            ritualSequence.add(index);
        }
    }

    public void resetRitualSequence() {
        ritualSequence.clear();
    }

    public boolean isAltarFed() {
        return altarFed;
    }

    public void setAltarFed(boolean v) {
        this.altarFed = v;
    }

    public boolean isRitualComplete() {
        return ritualComplete;
    }

    public void setRitualComplete(boolean v) {
        this.ritualComplete = v;
    }

    public BlockPos getVaultDoorPos() {
        return vaultDoorPos;
    }

    public void setVaultDoorPos(BlockPos pos) {
        this.vaultDoorPos = pos;
    }
}

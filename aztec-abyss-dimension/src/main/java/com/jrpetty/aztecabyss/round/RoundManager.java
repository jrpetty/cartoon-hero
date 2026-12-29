package com.jrpetty.aztecabyss.round;

import com.jrpetty.aztecabyss.AztecAbyssConstants;
import com.jrpetty.aztecabyss.blessing.Blessings;
import com.jrpetty.aztecabyss.config.AbyssConfig;
import com.jrpetty.aztecabyss.dimension.AbyssTeleporter;
import com.jrpetty.aztecabyss.network.CuePayload;
import com.jrpetty.aztecabyss.network.ModNetworking;
import com.jrpetty.aztecabyss.registry.ModAttachments;
import com.jrpetty.aztecabyss.registry.ModSounds;
import com.jrpetty.aztecabyss.worldgen.ArenaChunks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.Mob;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Drives the shared, co-op Abyss run: one {@link AbyssGame} for the whole
 * arena, plus per-player {@link RunState}. Handles round pacing, wave spawning
 * and scaling, the boss-bar/title UI, the downed-and-revive loop, and sending
 * players home with round-scaled rewards on death or victory.
 */
public final class RoundManager {

    private static final RandomSource RNG = RandomSource.create();
    private static final int MAX_CONCURRENT_BASE = 8;

    private static final Map<UUID, ServerBossEvent> BOSS_BARS = new HashMap<>();
    private static AbyssGame game = new AbyssGame();

    private RoundManager() {
    }

    public static AbyssGame game() {
        return game;
    }

    /**
     * True while a run is under way with players still inside. The Abyss is
     * sealed in this state: nobody can join late and nobody can walk out - the
     * only way home is to die, extract, or win.
     */
    public static boolean isRunLocked() {
        return !game.getParticipants().isEmpty()
                && (game.getPhase() == AbyssGame.Phase.BETWEEN_ROUNDS || game.getPhase() == AbyssGame.Phase.IN_ROUND);
    }

    /**
     * Seals or reopens the arrival portal inside the Abyss. While a run is live
     * the portal surface is removed entirely, so players can't slip back through
     * it (and can't get bounced straight home by standing in it on arrival).
     */
    public static void setArrivalPortalOpen(ServerLevel level, boolean open) {
        BlockPos arrival = game.getMap().arrival();
        int floorY = arrival.getY() - 1;
        for (int dx = 0; dx <= 1; dx++) {
            for (int dy = 1; dy <= 3; dy++) {
                BlockPos p = new BlockPos(arrival.getX() + dx, floorY + dy, arrival.getZ());
                if (open) {
                    level.setBlock(p, com.jrpetty.aztecabyss.registry.ModBlocks.ABYSS_PORTAL.get().defaultBlockState()
                            .setValue(com.jrpetty.aztecabyss.block.AbyssPortalBlock.AXIS,
                                    net.minecraft.core.Direction.Axis.X), 3);
                } else {
                    level.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
                }
            }
        }
    }

    private static void resetSession() {
        for (ServerBossEvent bar : BOSS_BARS.values()) {
            bar.removeAllPlayers();
        }
        BOSS_BARS.clear();
        for (ServerBossEvent bar : HEART_BARS.values()) {
            bar.removeAllPlayers();
        }
        HEART_BARS.clear();
        LAST_HUD_STAMP.clear();
        LAST_BAR_TITLE.clear();
        BURSTS.clear();
        HAZARDS.clear();
        leapLandsBy = 0L;
        com.jrpetty.aztecabyss.worldgen.WallMurals.sleep();
        game = new AbyssGame();
    }

    // ------------------------------------------------------------------
    // Entry
    // ------------------------------------------------------------------

    public static void onPlayerEnter(ServerPlayer player) {
        RunState rs = player.getData(ModAttachments.RUN_STATE);
        rs.clearRun();
        rs.setInRun(true);
        rs.beginRunTracking(System.currentTimeMillis());
        player.setData(ModAttachments.RUN_STATE, rs);

        if (game.getPhase() == AbyssGame.Phase.IDLE || game.getPhase() == AbyssGame.Phase.ENDED) {
            resetSession();
            // The first player through fixes the arena for the whole run.
            game.setMap(com.jrpetty.aztecabyss.worldgen.ArenaMap.byId(
                    player.getPersistentData().getInt("aztecabyss_chosen_map")));
            if (player.level() instanceof ServerLevel abyssLevel) {
                ArenaChunks.hold(abyssLevel, game.getMap().bounds());
                clearSupplyCaches(abyssLevel); // sweep away last run's caches
                com.jrpetty.aztecabyss.worldgen.ArenaMap m = game.getMap();
                abyssLevel.getWorldBorder().setCenter(m.borderCenterX(), m.borderCenterZ());
                abyssLevel.getWorldBorder().setSize(m.borderSize());
                // A world built while gates were boarded can still have planks
                // nailed across its arches; nothing else would ever take them down.
                com.jrpetty.aztecabyss.worldgen.HordeGates.clearLeftoverBoards(abyssLevel, m);
            }
            game.setPhase(AbyssGame.Phase.BETWEEN_ROUNDS);
            game.setRound(0);
            game.setNextFogRound(3); // the first omen falls once the opening rounds have taught the arena
            game.setPhaseChangedAt(player.level().getGameTime());
        }
        game.addParticipant(player.getUUID());

        if (AbyssConfig.GIVE_STARTING_LOADOUT.get()) {
            giveLoadout(player);
        }
        AbyssAbility.give(player); // one-charge Abyssal Nova, dimension-locked
        setupBossBar(player);
        setupHeartBar(player);
        // Seal the way out the moment the run begins: no late joins, no walking away.
        if (player.level() instanceof ServerLevel abyss) {
            setArrivalPortalOpen(abyss, false);
        }

        ModNetworking.sendState(player, true, game.getRound()); // triggers the arrival cinematic
        if (player.level() instanceof ServerLevel abyssLevel) {
            broadcastHud(abyssLevel);
        }
        boolean coop = game.getParticipants().size() > 1;
        title(player, "§0§lTHE AZTEC ABYSS",
                coop ? "§8You join the hunt. Round " + Math.max(1, game.getRound()) + "."
                     : "§8Survive the horde. Round 20 is nearly impossible.");
        player.level().playSound(null, player.blockPosition(), ModSounds.AMBIENT_DREAD.get(), SoundSource.HOSTILE, 0.7F, 0.8F);
        if (AbyssConfig.ENABLE_BLESSINGS.get()) {
            Blessings.begin(player);
        }
    }

    private static void giveLoadout(ServerPlayer player) {
        addOrDrop(player, new ItemStack(Items.STONE_SWORD));
        addOrDrop(player, new ItemStack(Items.BOW));
        addOrDrop(player, new ItemStack(Items.ARROW, 32));
        addOrDrop(player, new ItemStack(Items.COOKED_BEEF, 8));
        addOrDrop(player, new ItemStack(Items.TORCH, 8));
        if (player.getItemBySlot(EquipmentSlot.CHEST).isEmpty()) {
            player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.LEATHER_CHESTPLATE));
        }
    }

    private static void addOrDrop(ServerPlayer player, ItemStack stack) {
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false);
        }
    }

    // ------------------------------------------------------------------
    // Main shared tick (called once per level tick from AbyssEventHandler)
    // ------------------------------------------------------------------

    public static void tickSession(ServerLevel level) {
        List<ServerPlayer> present = participantPlayers(level);
        if (present.isEmpty()) {
            if (game.getPhase() != AbyssGame.Phase.IDLE) {
                clearWaveMobs(level); // don't orphan a boss/adds when the arena empties
                resetSession();
                setArrivalPortalOpen(level, true); // arena is free again - the way in reopens
            }
            return;
        }

        tickDownedAndRevive(level, present);

        // Everyone still in the run is downed -> total wipe. A plain loop rather
        // than a stream: this is every tick of every run, and a stream here is a
        // pipeline object and a lambda capture twenty times a second to answer a
        // question that usually resolves on the first player.
        boolean anyUp = false;
        for (ServerPlayer p : present) {
            if (!p.getData(ModAttachments.RUN_STATE).isDowned()) {
                anyUp = true;
                break;
            }
        }
        if (!anyUp) {
            endGame(level, false);
            return;
        }

        long now = level.getGameTime();
        if (now % 10L == 0L) {
            broadcastHud(level); // refresh the live HUD ~twice a second
        }
        for (ServerPlayer p : present) {
            Blessings.tick(level, p, !p.getData(ModAttachments.RUN_STATE).isDowned());
        }
        if (now % 100L == 0L) {
            ArenaChunks.hold(level, game.getMap().bounds());
        }
        tickBursts(level, present);
        // One arena-wide entity sweep drives both retargeting and the stuck check,
        // instead of two overlapping queries on different cadences.
        if (now % 40L == 0L) {
            List<Mob> waveMobs = level.getEntitiesOfClass(Mob.class, game.getMap().bounds(),
                    m -> m.getPersistentData().getBoolean("aztecabyss_wave_mob"));
            retargetWaveMobs(level, present, waveMobs);
            if (now % 200L == 0L) {
                repatriateStuckMobs(level, present, waveMobs);
            }
            reconcileHeadcount(waveMobs);
        }
        if (game.getMap().objective() != null) {
            tickObjective(level, present);
            updateHeartBars();
        }
        switch (game.getPhase()) {
            case BETWEEN_ROUNDS -> {
                // Extraction is offered after any cleared round; while someone is
                // channelling on the glyph we hold the next round from starting.
                boolean holding = tickExtraction(level, present);
                long delay = game.getRound() == 0
                        ? AbyssConfig.FIRST_ROUND_DELAY_TICKS.get()
                        : breatherTicks(game.getRound());
                // The gods are given time to be answered, and once they have been
                // there is always a breath left before the drums.
                boolean waiting = false;
                for (ServerPlayer p : present) {
                    if (Blessings.choosing(p)) {
                        waiting = true;
                        game.setPhaseChangedAt(Math.max(game.getPhaseChangedAt(), now - delay + 60));
                    }
                }
                if (now % 10L == 0L) {
                    updateBreatherBars(delay, delay - (now - game.getPhaseChangedAt()), waiting, holding);
                }
                holding |= waiting;
                if (!holding && now - game.getPhaseChangedAt() >= delay) {
                    startRound(level, game.getRound() + 1);
                }
            }
            case IN_ROUND -> {
                spawnQueued(level, present);
                hordeAmbience(level, present);
                if (game.isBossRound()) {
                    tickBoss(level, present);
                    // The round ends only when the Warden is slain, not when the adds run out.
                    if (game.isBossSpawned() && !game.isBossActive()) {
                        clearWaveMobs(level);
                        onRoundCleared(level);
                    }
                } else if (game.getSpawnedThisRound() >= game.getKillsNeededThisRound() && game.getAliveZombies() <= 0) {
                    onRoundCleared(level);
                }
                updateBossBars(level);
            }
            default -> {
            }
        }
    }

    /** Consecutive checks on which fewer wave mobs existed than the count said. */
    private static int headcountMisses = 0;

    /**
     * Keeps the round's alive-count honest.
     *
     * <p>A round ends when everything spawned is dead, and "dead" is counted
     * off death events. A mob that leaves the world any other way - removed by
     * another mod, refused on join, lost with an unloaded chunk - never sends
     * one, and the round then waits for ever on a mob that does not exist.
     * Every two seconds the count is checked against the mobs actually there;
     * three misses in a row and the count is corrected, the missing ones
     * written off as gone. Boss rounds are left alone: they end on the boss.
     */
    private static void reconcileHeadcount(List<Mob> waveMobs) {
        if (game.getPhase() != AbyssGame.Phase.IN_ROUND || game.isBossRound()) {
            headcountMisses = 0;
            return;
        }
        int actual = 0;
        for (Mob m : waveMobs) {
            if (m.isAlive() && !m.getPersistentData().getBoolean("aztecabyss_boss")) {
                actual++;
            }
        }
        int counted = game.getAliveZombies();
        if (actual >= counted) {
            headcountMisses = 0;
            return;
        }
        if (++headcountMisses < 3) {
            return;
        }
        headcountMisses = 0;
        game.setKillsThisRound(game.getKillsThisRound() + (counted - actual));
        game.setAliveZombies(actual);
    }

    /**
     * The round bar, between rounds: what everybody is waiting for, and how
     * long it will be. It used to go on showing the last round's title, so a
     * Warlord a minute dead was still named across the top of the screen.
     */
    private static void updateBreatherBars(long delay, long left, boolean waiting, boolean leaving) {
        Component name;
        if (leaving) {
            name = Component.literal("§bSomebody is on the glyph");
        } else if (waiting) {
            name = Component.literal("§6The gods are waiting for an answer");
        } else {
            name = Component.literal("§7Round " + (game.getRound() + 1) + " in §f" + Math.max(1L, (left + 19) / 20) + "s");
        }
        float progress = leaving || waiting ? 1.0F : 1.0F - Math.max(0L, left) / (float) Math.max(1L, delay);
        for (ServerBossEvent bar : BOSS_BARS.values()) {
            bar.setName(name);
            bar.setColor(waiting && !leaving ? BossEvent.BossBarColor.YELLOW : BossEvent.BossBarColor.GREEN);
            bar.setProgress(Math.max(0.0F, Math.min(1.0F, progress)));
            bar.setDarkenScreen(false);
            bar.setCreateWorldFog(false);
            bar.setPlayBossMusic(false);
        }
    }

    private static void startRound(ServerLevel level, int round) {
        bossMissing = 0;
        bossRecalls = 0;
        // Nothing walks from one round into the next: not something that was
        // written off as lost and has turned up, and not the horde of a run that
        // was cut short last week and saved with its chunk.
        clearWaveMobs(level);
        setExtractionGlyph(level, false); // no bailing once the wave is live
        game.setRound(round);
        game.setPhase(AbyssGame.Phase.IN_ROUND);
        game.setKillsThisRound(0);
        game.setSpawnedThisRound(0);
        game.setPhaseChangedAt(level.getGameTime());

        boolean bossRound = isBossRound(round);
        game.setBossRound(bossRound);
        game.setBossActive(false);
        game.setBossId(null);
        game.setBossHealthFraction(0f);

        // An omen every two to four rounds, never on a boss's: one rule at a time.
        Omen omen = !bossRound && round >= game.getNextFogRound() ? Omen.roll(RNG, round, game.getLastOmen()) : Omen.NONE;
        startRoundUnder(level, round, bossRound, omen);
    }

    /** The rest of a round's beginning, once it is settled what kind of round it is. */
    private static void startRoundUnder(ServerLevel level, int round, boolean bossRound, Omen omen) {
        game.setOmen(omen);
        boolean fogRound = game.isFogRound();
        if (omen != Omen.NONE) {
            game.setNextFogRound(round + 2 + RNG.nextInt(3));
        }

        int fullWave = Math.max(3, (int) Math.round(omen.countFactor()
                * waveSize(round, Math.max(1, game.getParticipants().size()))));
        // On a boss round the Warden is the objective; the wave is trimmed to a
        // pressure of adds (the boss summons more as the fight drags on).
        game.setKillsNeededThisRound(bossRound ? Math.max(4, fullWave / 3) : fullWave);
        if (game.getMap() == com.jrpetty.aztecabyss.worldgen.ArenaMap.TEMPLE) {
            com.jrpetty.aztecabyss.worldgen.ArenaGenerator.escalateTemple(level, round);
        }

        int max = AbyssConfig.MAX_ROUND.get();
        for (ServerPlayer p : participantPlayers(level)) {
            p.getData(ModAttachments.RUN_STATE).recordRound(round);
            if (omen != Omen.NONE) {
                titleCard(p, Component.literal(omen.title()).withStyle(st -> st.withColor(omen.colour() & 0xFFFFFF).withBold(true)),
                        Component.literal("§7Round " + round + " §8- §f" + omen.line()));
                p.playNotifySound(ModSounds.OMEN.get(), SoundSource.HOSTILE, 1.0F, 1.0F);
                if (omen == Omen.BLOOD_MOON || omen == Omen.TITANS) {
                    p.playNotifySound(ModSounds.DEATH_WHISTLE.get(), SoundSource.HOSTILE, 0.5F, 0.85F);
                }
            } else {
                title(p, "§4§lROUND " + round, round == max
                        ? "§c§lFINAL ROUND - GOOD LUCK"
                        : "§7" + game.getKillsNeededThisRound() + " incoming");
            }
            p.playNotifySound(ModSounds.ROUND_START.get(), SoundSource.HOSTILE, 1.0F, 1.0F);
        }
        broadcastHud(level);
        for (ServerBossEvent bar : BOSS_BARS.values()) {
            bar.setName(omen == Omen.NONE
                    ? Component.literal("§6✦ §fRound " + round + " §7— " + game.getMap().title())
                    : Component.literal("Round " + round + " — " + omen.title())
                            .withStyle(st -> st.withColor(omen.colour() & 0xFFFFFF)));
            bar.setColor(round >= 15 ? BossEvent.BossBarColor.RED : round >= 8 ? BossEvent.BossBarColor.YELLOW : BossEvent.BossBarColor.WHITE);
            bar.setProgress(0.0F);
            bar.setDarkenScreen(false);
            bar.setCreateWorldFog(false);
            bar.setPlayBossMusic(false);
        }

        if (bossRound) {
            spawnBoss(level, round, participantPlayers(level));
        }
    }

    /** The gap between waves. */
    private static long breatherTicks(int round) {
        return AbyssConfig.BETWEEN_ROUND_TICKS.get();
    }

    /** Boss rounds: the Warlord at round ten, the Warden on the last. */
    private static boolean isBossRound(int round) {
        return round == 10 || round == AbyssConfig.MAX_ROUND.get();
    }

    /**
     * Starts a given round at once, under a given omen, sweeping away whatever
     * was being fought. For the client tour, which has to be able to stand in
     * front of a boss without playing ten rounds first.
     */
    public static void jumpTo(ServerLevel level, int round, Omen omen) {
        clearWaveMobs(level);
        game.setAliveZombies(0);
        startRound(level, round);
        if (omen != Omen.NONE && !game.isBossRound()) {
            startRoundUnder(level, round, false, omen);
        }
    }

    private static void spawnQueued(ServerLevel level, List<ServerPlayer> present) {
        // Nobody is sent through a gate that is still being loaded.
        if (!ArenaChunks.awake(level, game.getMap().gates())
                && level.getGameTime() - game.getPhaseChangedAt() < 400L) {
            ArenaChunks.hold(level, game.getMap().bounds());
            return;
        }
        // Steeper growth than before so the higher ceiling is actually reachable at
        // late rounds / with a full party, instead of the old ~30-alive plateau.
        int maxConcurrent = Math.min(
                MAX_CONCURRENT_BASE + game.getRound() * 3 + present.size() * 4,
                AbyssConfig.MAX_CONCURRENT_ALIVE.get());
        int remaining = game.getKillsNeededThisRound() - game.getSpawnedThisRound();
        int canSpawn = Math.max(0, maxConcurrent - game.getAliveZombies());
        int spawnThisTick = Math.min(4 + present.size() * 2, Math.min(canSpawn, remaining));

        for (int i = 0; i < spawnThisTick; i++) {
            boolean brute = game.getRound() % 5 == 0 && (game.getSpawnedThisRound() % 8 == 7);
            game.setSpawnedThisRound(game.getSpawnedThisRound() + 1);
            if (spawnWaveMob(level, present, game.getRound(), brute)) {
                game.setAliveZombies(game.getAliveZombies() + 1);
            } else {
                // A mob that never made it into the world is one nobody can
                // kill. It used to be counted alive anyway, which held the round
                // open for ever; it is written off as gone instead.
                game.setKillsThisRound(game.getKillsThisRound() + 1);
            }
        }
    }

    /** @return whether the mob actually joined the world */
    private static boolean spawnWaveMob(ServerLevel level, List<ServerPlayer> present, int round, boolean brute) {
        // Every wave mob pours out of one of the active map's horde gates.
        BlockPos[] gates = game.getMap().gates();
        BlockPos gate = gates[pickGate(gates, present)];
        boolean spreadAlongX = gate.getZ() != 0 || gates.length == 1;
        int jitter = RNG.nextInt(5) - 2;
        BlockPos pos = spreadAlongX ? gate.offset(jitter, 0, 0) : gate.offset(0, 0, jitter);
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.PORTAL,
                pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, 12, 0.4, 0.8, 0.4, 0.05);

        WaveMobs.Spawn choice = WaveMobs.pick(RNG, round);
        Mob mob = choice.type().create(level);
        if (mob == null) {
            return false;
        }
        mob.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, RNG.nextFloat() * 360.0F, 0.0F);
        mob.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), MobSpawnType.EVENT, null);
        equipWeapon(mob, choice.weapon());
        applyRoundScaling(mob, round, brute);
        mob.setPersistenceRequired();
        mob.getPersistentData().putBoolean("aztecabyss_wave_mob", true);
        mob.getPersistentData().putLong("aztecabyss_gate_tick", level.getGameTime());

        // On maps with something to defend, some of the horde comes specifically
        // for it - these are the ones that punish you for not watching the Heart.
        int role = rollRole(round);
        applyRole(level, mob, role, present);
        applyOmen(mob);

        if (role != ROLE_BREAKER) {
            // Breakers never look at players; everything else opens on the nearest.
            ServerPlayer target = nearestTarget(present, pos);
            if (target != null) {
                mob.setTarget(target);
            }
        }
        return level.addFreshEntity(mob);
    }

    /** What the round's omen makes of one of its mobs. Last, so it bends everything before it. */
    private static void applyOmen(Mob mob) {
        double health = 1.0;
        double damage = 1.0;
        double speed = 1.0;
        double size = 1.0;
        switch (game.getOmen()) {
            case SWARM -> {
                health = 0.5;
                damage = 0.8;
                speed = 1.18;
                size = 0.70;
            }
            case TITANS -> {
                health = 2.6;
                damage = 1.35;
                speed = 0.92;
                size = 1.62;
                setAttribute(mob, Attributes.KNOCKBACK_RESISTANCE, 0.75);
            }
            case VOLATILE -> {
                mob.getPersistentData().putBoolean("aztecabyss_volatile", true);
                // Only here for its colour: a slow orange swirl on everything that will go off.
                mob.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, Integer.MAX_VALUE, 0, false, true));
            }
            case BLOOD_MOON -> {
                damage = 1.25;
                speed = 1.08;
            }
            case TOTALITY -> damage = 1.25;
            default -> {
                return;
            }
        }
        scaleAttribute(mob, Attributes.MAX_HEALTH, health);
        scaleAttribute(mob, Attributes.ATTACK_DAMAGE, damage);
        scaleAttribute(mob, Attributes.MOVEMENT_SPEED, speed);
        scaleAttribute(mob, Attributes.SCALE, size);
        mob.setHealth(mob.getMaxHealth());
    }

    /**
     * What a hunter's blow is multiplied by, against this mob, right now.
     *
     * <p>Two things. Under Totality both sides hit harder. And a boss is as
     * tough as the squad in front of it: a mob's health stops at 1024 whatever
     * it is asked for, so past that the only honest way to make four hunters
     * work for a kill is for each of their blows to count for less. The health
     * bar and the numbers both show what was really done.
     */
    public static float hunterDamageFactor(Mob mob) {
        float f = game.getOmen() == Omen.TOTALITY ? 1.25F : 1.0F;
        if (mob.getPersistentData().getBoolean("aztecabyss_boss") && !Blessings.exact()) {
            int squad = Math.max(1, game.getParticipants().size());
            f /= (isFinaleBoss() ? 1.30F : 1.0F) * (1.0F + 0.55F * (squad - 1));
        }
        return f;
    }

    /** A body about to go off: where, when, and on whose account. */
    private record Burst(double x, double y, double z, long at, UUID killer) {
    }

    private static final List<Burst> BURSTS = new ArrayList<>();

    /** Something of the horde died, and the omen may have an opinion about that. */
    public static void onHordeDeath(ServerLevel level, Mob mob, ServerPlayer killer) {
        if (game.getOmen() == Omen.BLOOD_MOON && killer != null) {
            killer.heal(1.0F);
        }
        if (mob.getPersistentData().getBoolean("aztecabyss_volatile")) {
            // A beat late, and never nested: a packed gate goes off as a ripple
            // and not as one call inside another a hundred deep.
            BURSTS.add(new Burst(mob.getX(), mob.getY(), mob.getZ(), level.getGameTime() + 7,
                    killer == null ? null : killer.getUUID()));
        }
    }

    private static void tickBursts(ServerLevel level, List<ServerPlayer> present) {
        if (BURSTS.isEmpty()) {
            return;
        }
        long now = level.getGameTime();
        List<Burst> due = new ArrayList<>();
        BURSTS.removeIf(b -> {
            if (now >= b.at) {
                due.add(b);
                return true;
            }
            level.sendParticles(ParticleTypes.SMALL_FLAME, b.x, b.y + 0.5, b.z, 4, 0.25, 0.3, 0.25, 0.02);
            return false;
        });
        for (Burst b : due) {
            level.sendParticles(ParticleTypes.EXPLOSION, b.x, b.y + 0.6, b.z, 1, 0, 0, 0, 0);
            level.sendParticles(ParticleTypes.LAVA, b.x, b.y + 0.5, b.z, 8, 0.4, 0.3, 0.4, 0);
            level.playSound(null, b.x, b.y, b.z, ModSounds.SLAM.get(), SoundSource.HOSTILE, 0.55F, 1.55F);
            ServerPlayer killer = b.killer == null ? null : level.getServer().getPlayerList().getPlayer(b.killer);
            for (ServerPlayer p : present) {
                if (p.distanceToSqr(b.x, b.y, b.z) <= 2.8 * 2.8 && !p.getData(ModAttachments.RUN_STATE).isDowned()) {
                    p.hurt(level.damageSources().explosion(null, null), 4.0F + game.getRound() * 0.25F);
                }
            }
            for (Mob m : level.getEntitiesOfClass(Mob.class,
                    new net.minecraft.world.phys.AABB(b.x - 3.4, b.y - 2, b.z - 3.4, b.x + 3.4, b.y + 3, b.z + 3.4),
                    m -> m.isAlive() && Blessings.isHorde(m))) {
                float dmg = 10.0F + game.getRound() * 2.0F;
                if (killer != null) {
                    Blessings.echo(killer, m, dmg);
                } else {
                    m.hurt(level.damageSources().magic(), dmg);
                }
            }
        }
    }

    /** How far a gate has to be from everybody before it may open on them. */
    private static final double GATE_CLEARANCE = 24.0;

    /**
     * Which gate the next mob comes out of: any gate nobody is standing near.
     *
     * <p>It used to be any gate at all. On the Temple the arrival point is nine
     * blocks from the south gate, so a fresh squad met round one face to face
     * with the first mobs out of it - before anyone had turned round. A gate
     * with a player inside its clearance is skipped while another will do;
     * with every gate crowded (one gate, or a squad spread all over) the
     * farthest one is used, so a wave is never held back by where people stand.
     */
    private static int pickGate(BlockPos[] gates, List<ServerPlayer> present) {
        if (gates.length <= 1 || present.isEmpty()) {
            return gates.length <= 1 ? 0 : RNG.nextInt(gates.length);
        }
        int[] clear = new int[gates.length];
        int count = 0;
        int farthest = 0;
        double farthestSq = -1.0;
        for (int i = 0; i < gates.length; i++) {
            double nearestSq = Double.MAX_VALUE;
            for (ServerPlayer p : present) {
                nearestSq = Math.min(nearestSq, p.distanceToSqr(
                        gates[i].getX() + 0.5, gates[i].getY(), gates[i].getZ() + 0.5));
            }
            if (nearestSq >= GATE_CLEARANCE * GATE_CLEARANCE) {
                clear[count++] = i;
            }
            if (nearestSq > farthestSq) {
                farthestSq = nearestSq;
                farthest = i;
            }
        }
        return count > 0 ? clear[RNG.nextInt(count)] : farthest;
    }

    // ------------------------------------------------------------------
    // Objective specialists - only meaningful on maps with something to defend
    // ------------------------------------------------------------------

    static final int ROLE_NORMAL = 0;
    /** Sprints for the objective and will not be distracted by players at all. */
    static final int ROLE_BREAKER = 1;
    /** Slow and armoured, but tears chunks out of the objective. */
    static final int ROLE_SAPPER = 2;

    private static float roleHeartDamage(int role) {
        return switch (role) {
            case ROLE_BREAKER -> 2.0f;
            case ROLE_SAPPER -> 5.0f;
            default -> 1.0f;
        };
    }

    /**
     * Rolls a specialist role. Breakers start showing up early to teach the
     * mechanic; sappers arrive later and get steadily more common, so late
     * rounds live or die on how fast you can pick them out of the crowd.
     */
    private static int rollRole(int round) {
        // Specialists need something to specialise against: a Heart to break.
        if (game.getMap().objective() == null) {
            return ROLE_NORMAL;
        }
        int sapperCap = 20;
        int breakerCap = 30;
        if (round >= 6 && RNG.nextInt(100) < Math.min(6 + round, sapperCap)) {
            return ROLE_SAPPER;
        }
        if (round >= 3 && RNG.nextInt(100) < Math.min(10 + round * 2, breakerCap)) {
            return ROLE_BREAKER;
        }
        return ROLE_NORMAL;
    }

    /** What Speed I does to whoever has it. */
    private static final double BREAKER_HASTE = 1.2;
    /** How hard a breaker pushes for the Heart, over an ordinary walk. */
    private static final double BREAKER_STRIDE = 1.35;
    /** Nothing of the rank and file runs faster than this, in blocks a second. A hunter sprints at 5.6. */
    private static final double HORDE_PACE = 7.0;

    /**
     * The speed attribute that makes a mob cover {@code pace} blocks a second.
     *
     * <p>Not a straight line. A mob's speed is used twice in the sum that moves
     * it, so what it covers goes up with the <em>square</em> of the number.
     * Multipliers on that number multiply twice as well: a breaker had four of
     * them, each reasonable, and crossed the whole bridge in three seconds.
     */
    private static double speedFor(double pace) {
        return Math.sqrt(pace / 44.0);
    }

    /**
     * How fast a breaker runs. Faster than you can sprint, so it has to be met
     * and not chased; slow enough that from the gate to the Heart is nineteen
     * seconds when they first appear, and still fourteen on the last round.
     */
    private static double breakerPace(int round) {
        return Math.min(9.0, 6.5 + Math.max(0, round - 3) * 0.15);
    }

    /**
     * Stamps a specialist's stats and - just as importantly - its look. Each role
     * gets a distinct silhouette, a full themed armour set, a coloured outline
     * glow (via a scoreboard team) and a permanent particle aura, so you can pick
     * one out of a churning 100-mob horde at a glance and across a 100-block bridge.
     */
    private static void applyRole(ServerLevel level, Mob mob, int role, List<ServerPlayer> present) {
        if (role == ROLE_NORMAL) {
            return;
        }
        mob.getPersistentData().putInt("aztecabyss_role", role);
        mob.setCustomNameVisible(true);

        if (role == ROLE_BREAKER) {
            // Lean, fast, fragile - a red streak sprinting down the bridge.
            setAttribute(mob, Attributes.MOVEMENT_SPEED, speedFor(breakerPace(game.getRound())) / (BREAKER_HASTE * BREAKER_STRIDE));
            scaleAttribute(mob, Attributes.MAX_HEALTH, 0.6);
            setAttribute(mob, Attributes.KNOCKBACK_RESISTANCE, 0.0);
            AttributeInstance scale = mob.getAttribute(Attributes.SCALE);
            if (scale != null) {
                scale.setBaseValue(0.85); // small and wiry
            }
            mob.setHealth(mob.getMaxHealth());
            mob.setCustomName(Component.literal("§c§l⇥ BREAKER"));
            // Empty-handed - it isn't here to fight you, it's here to run past you.
            equipNoDrop(mob, EquipmentSlot.MAINHAND, ItemStack.EMPTY);

            // Blood-red leather - light armour for something built to run.
            dyeAndEquip(mob, EquipmentSlot.HEAD, Items.LEATHER_HELMET, 0xB01818);
            dyeAndEquip(mob, EquipmentSlot.CHEST, Items.LEATHER_CHESTPLATE, 0xB01818);
            dyeAndEquip(mob, EquipmentSlot.LEGS, Items.LEATHER_LEGGINGS, 0x701010);
            dyeAndEquip(mob, EquipmentSlot.FEET, Items.LEATHER_BOOTS, 0x701010);

            // Speed particles trail it for free (client-side, no server cost).
            mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, Integer.MAX_VALUE, 0, false, true));
            mob.addEffect(new MobEffectInstance(MobEffects.GLOWING, Integer.MAX_VALUE, 0, false, false));
            tintOutline(level, mob, "aztecabyss_breaker", net.minecraft.ChatFormatting.RED);
        } else {
            // A hulking armoured siege-engine of a thing.
            scaleAttribute(mob, Attributes.MOVEMENT_SPEED, 0.6);
            scaleAttribute(mob, Attributes.MAX_HEALTH, 2.2);
            setAttribute(mob, Attributes.KNOCKBACK_RESISTANCE, 0.8);
            AttributeInstance armor = mob.getAttribute(Attributes.ARMOR);
            if (armor != null) {
                armor.setBaseValue(Math.min(20.0, armor.getBaseValue() + 10.0));
            }
            AttributeInstance scale = mob.getAttribute(Attributes.SCALE);
            if (scale != null) {
                scale.setBaseValue(1.45); // towers over the rank and file
            }
            mob.setHealth(mob.getMaxHealth());
            mob.setCustomName(Component.literal("§4§l⛏ SAPPER"));

            // Full netherite plate and a breaching axe.
            equipNoDrop(mob, EquipmentSlot.HEAD, new ItemStack(Items.NETHERITE_HELMET));
            equipNoDrop(mob, EquipmentSlot.CHEST, new ItemStack(Items.NETHERITE_CHESTPLATE));
            equipNoDrop(mob, EquipmentSlot.LEGS, new ItemStack(Items.NETHERITE_LEGGINGS));
            equipNoDrop(mob, EquipmentSlot.FEET, new ItemStack(Items.NETHERITE_BOOTS));
            equipNoDrop(mob, EquipmentSlot.MAINHAND, new ItemStack(Items.NETHERITE_AXE));

            // Angry red aura, again rendered client-side off the effect itself.
            mob.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, Integer.MAX_VALUE, 0, false, true));
            mob.addEffect(new MobEffectInstance(MobEffects.GLOWING, Integer.MAX_VALUE, 0, false, false));
            tintOutline(level, mob, "aztecabyss_sapper", net.minecraft.ChatFormatting.DARK_RED);
        }

        // A burst as it comes through the gate, so specialists arrive with weight.
        // The two are pitched deliberately apart - a thin high cry versus a deep
        // toll - so you can tell them apart by ear alone from down the bridge.
        double mx = mob.getX();
        double my = mob.getY();
        double mz = mob.getZ();
        if (role == ROLE_BREAKER) {
            level.sendParticles(ParticleTypes.FLAME, mx, my + 0.8, mz, 20, 0.4, 0.5, 0.4, 0.06);
            level.sendParticles(ParticleTypes.CRIT, mx, my + 0.8, mz, 14, 0.4, 0.5, 0.4, 0.1);
            level.playSound(null, mob.blockPosition(), net.minecraft.sounds.SoundEvents.RAVAGER_ROAR,
                    SoundSource.HOSTILE, 1.1F, 1.7F);
        } else {
            level.sendParticles(ParticleTypes.LARGE_SMOKE, mx, my + 1.0, mz, 24, 0.6, 0.7, 0.6, 0.02);
            level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, mx, my + 0.5, mz, 18, 0.5, 0.5, 0.5, 0.03);
            level.playSound(null, mob.blockPosition(), net.minecraft.sounds.SoundEvents.RAVAGER_ROAR,
                    SoundSource.HOSTILE, 1.2F, 0.4F);
            level.playSound(null, mob.blockPosition(), net.minecraft.sounds.SoundEvents.ANVIL_LAND,
                    SoundSource.HOSTILE, 0.7F, 0.5F);
        }

        // Call it out so players can react rather than be blindsided.
        for (ServerPlayer p : present) {
            actionBar(p, role == ROLE_BREAKER
                    ? "§c§l⇥ BREAKER §7— running for the Heart!"
                    : "§4§l⛏ SAPPER §7— kill it before it lands a blow!");
        }
    }

    /** Puts a mob on a coloured scoreboard team so its Glowing outline is tinted. */
    private static void tintOutline(ServerLevel level, Mob mob, String teamName, net.minecraft.ChatFormatting colour) {
        net.minecraft.world.scores.Scoreboard sb = level.getScoreboard();
        net.minecraft.world.scores.PlayerTeam team = sb.getPlayerTeam(teamName);
        if (team == null) {
            team = sb.addPlayerTeam(teamName);
            team.setColor(colour);
            team.setSeeFriendlyInvisibles(false);
        }
        sb.addPlayerToTeam(mob.getStringUUID(), team);
    }

    private static void equipNoDrop(Mob mob, EquipmentSlot slot, ItemStack stack) {
        mob.setItemSlot(slot, stack);
        mob.setDropChance(slot, 0.0F);
    }

    /** Dyed leather piece, equipped with no drop chance. */
    private static void dyeAndEquip(Mob mob, EquipmentSlot slot, net.minecraft.world.item.Item item, int rgb) {
        ItemStack stack = new ItemStack(item);
        stack.set(net.minecraft.core.component.DataComponents.DYED_COLOR,
                new net.minecraft.world.item.component.DyedItemColor(rgb, false));
        equipNoDrop(mob, slot, stack);
    }

    private static void equipWeapon(Mob mob, WaveMobs.Weapon weapon) {
        ItemStack stack = switch (weapon) {
            case BOW -> new ItemStack(Items.BOW);
            case CROSSBOW -> new ItemStack(Items.CROSSBOW);
            case SWORD -> new ItemStack(Items.STONE_SWORD);
            case NONE -> ItemStack.EMPTY;
        };
        if (!stack.isEmpty()) {
            mob.setItemSlot(EquipmentSlot.MAINHAND, stack);
            mob.setDropChance(EquipmentSlot.MAINHAND, 0.0F); // no loot spam
        }
    }

    /**
     * Health past the soften point compounds instead of creeping, because a
     * linear curve is outrun by player gear and endless rounds would stop
     * mattering. 4.5% a round doubles roughly every fifteen: a round-40 zombie
     * runs about eleven times base, round 50 about seventeen, round 60 about
     * twenty-seven. Round 40 is meant to be a wall and round 60 heroic.
     */
    private static double healthCurve(int round) {
        double linear = 1.0 + Math.min(round, SOFTEN_AFTER) * AbyssConfig.HEALTH_SCALE_PER_ROUND.get();
        return round <= SOFTEN_AFTER ? linear : linear * Math.pow(1.045, round - SOFTEN_AFTER);
    }

    private static void applyRoundScaling(Mob mob, int round, boolean brute) {
        double healthMult = healthCurve(round);
        // Damage is capped where health is not. Solo death is final here, so a
        // horde that one-shots you is a different (and worse) game than a horde
        // that takes an age to put down.
        double dmgMult = Math.min(1.0 + round * AbyssConfig.DAMAGE_SCALE_PER_ROUND.get(), 8.0);
        double speedMult = Math.min(1.0 + round * 0.02, 1.6);

        // Fog rounds: the horde looms a touch faster out of the murk.
        if (game.isFogRound()) {
            speedMult *= 1.12;
        }

        if (brute) {
            healthMult *= 2.5;
            dmgMult *= 1.4;
            speedMult *= 0.85;
        }

        scaleAttribute(mob, Attributes.MAX_HEALTH, healthMult);
        scaleAttribute(mob, Attributes.ATTACK_DAMAGE, dmgMult);
        scaleAttribute(mob, Attributes.MOVEMENT_SPEED, speedMult);
        AttributeInstance pace = mob.getAttribute(Attributes.MOVEMENT_SPEED);
        if (pace != null) {
            pace.setBaseValue(Math.min(pace.getBaseValue(), speedFor(HORDE_PACE)));
        }
        // Arena mobs see the whole arena: they march from their gate straight at
        // the hunters instead of loitering until someone wanders close. Only wave
        // mobs pass through here, so nothing outside the arena is affected.
        setAttribute(mob, Attributes.FOLLOW_RANGE, AztecAbyssConstants.ARENA_RADIUS * 2.5);
        // A wave mob never calls for help. On Hard, a damaged zombie summons
        // another one beside itself - so a fight inside the pyramid bred more
        // zombies inside the pyramid, arriving in the middle of a room the squad
        // had already cleared rather than through a gate they were watching.
        // Worse, a reinforcement is not one of ours: untagged, so it counted
        // toward no round, survived the end-of-round sweep, and was still there
        // the next round. Everything that comes at you comes through a gate.
        setAttribute(mob, Attributes.SPAWN_REINFORCEMENTS_CHANCE, 0.0);
        AttributeInstance armor = mob.getAttribute(Attributes.ARMOR);
        if (armor != null) {
            armor.setBaseValue(Math.min(20.0, round * 0.6));
        }
        // Late endless rounds get a standing knockback floor, so you can no
        // longer simply bat the horde back off a window forever.
        if (round > 25) {
            setAttribute(mob, Attributes.KNOCKBACK_RESISTANCE, Math.min(0.6, (round - 25) * 0.02));
        }
        applyHordeLook(mob, round, brute);
        mob.setHealth(mob.getMaxHealth());
    }

    /**
     * Dresses the rank-and-file so the horde reads as an army of the Abyss rather
     * than a vanilla night spawn, and so a glance tells you roughly how deep you
     * are: ragged and bare-headed early, blackened mail by the midgame, scorched
     * plate and burning eyes by the end. Cosmetic only - nothing drops.
     */
    private static void applyHordeLook(Mob mob, int round, boolean brute) {
        if (brute) {
            // A towering champion: oversized, crowned, wreathed in its own fire.
            AttributeInstance scale = mob.getAttribute(Attributes.SCALE);
            if (scale != null) {
                scale.setBaseValue(1.8);
            }
            equipNoDrop(mob, EquipmentSlot.HEAD, new ItemStack(Items.GOLDEN_HELMET));
            dyeAndEquip(mob, EquipmentSlot.CHEST, Items.LEATHER_CHESTPLATE, 0x2A0D0D);
            dyeAndEquip(mob, EquipmentSlot.LEGS, Items.LEATHER_LEGGINGS, 0x2A0D0D);
            equipNoDrop(mob, EquipmentSlot.FEET, new ItemStack(Items.GOLDEN_BOOTS));
            mob.setCustomName(Component.literal("§6§lBRUTE"));
            mob.setCustomNameVisible(false); // only readable up close, via the nameplate
            mob.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, Integer.MAX_VALUE, 0, false, false));
            mob.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, Integer.MAX_VALUE, 0, false, true));
            return;
        }

        // Slight size jitter so a crowd doesn't look like clones.
        AttributeInstance scale = mob.getAttribute(Attributes.SCALE);
        if (scale != null) {
            scale.setBaseValue(0.94 + RNG.nextDouble() * 0.16);
        }

        if (round <= 5) {
            // Early: mostly bare and ragged, the odd scrap of dark cloth.
            if (RNG.nextInt(3) == 0) {
                dyeAndEquip(mob, EquipmentSlot.HEAD, Items.LEATHER_HELMET, 0x241C1C);
            }
            if (RNG.nextInt(4) == 0) {
                dyeAndEquip(mob, EquipmentSlot.CHEST, Items.LEATHER_CHESTPLATE, 0x2E2323);
            }
        } else if (round <= 11) {
            // Midgame: blackened mail and soot-stained leather.
            if (RNG.nextBoolean()) {
                equipNoDrop(mob, EquipmentSlot.HEAD, new ItemStack(Items.CHAINMAIL_HELMET));
            } else {
                dyeAndEquip(mob, EquipmentSlot.HEAD, Items.LEATHER_HELMET, 0x1C1616);
            }
            if (RNG.nextInt(3) != 0) {
                dyeAndEquip(mob, EquipmentSlot.CHEST, Items.LEATHER_CHESTPLATE, 0x1C1616);
            }
            if (RNG.nextInt(3) == 0) {
                equipNoDrop(mob, EquipmentSlot.LEGS, new ItemStack(Items.CHAINMAIL_LEGGINGS));
            }
        } else {
            // Late: scorched plate and glowing eyes coming out of the dark.
            equipNoDrop(mob, EquipmentSlot.HEAD, new ItemStack(
                    RNG.nextBoolean() ? Items.IRON_HELMET : Items.CHAINMAIL_HELMET));
            equipNoDrop(mob, EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
            if (RNG.nextBoolean()) {
                equipNoDrop(mob, EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
            }
            if (RNG.nextInt(4) == 0) {
                equipNoDrop(mob, EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
            }
            // A faint ember aura on the deepest rounds.
            if (round >= 16 && RNG.nextInt(3) == 0) {
                mob.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, Integer.MAX_VALUE, 0, false, true));
            }
        }

        // Worn armour contributes real armour points, so pull the scaling
        // attribute back down - this pass is meant to change how the horde looks,
        // not quietly make it tankier than the tuning intends.
        AttributeInstance armor = mob.getAttribute(Attributes.ARMOR);
        if (armor != null && round > 5) {
            armor.setBaseValue(armor.getBaseValue() * (round > 11 ? 0.25 : 0.6));
        }
    }

    private static void scaleAttribute(Mob mob, net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attr, double mult) {
        AttributeInstance inst = mob.getAttribute(attr);
        if (inst != null) {
            inst.setBaseValue(inst.getBaseValue() * mult);
        }
    }

    private static void setAttribute(Mob mob, net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attr, double value) {
        AttributeInstance inst = mob.getAttribute(attr);
        if (inst != null) {
            inst.setBaseValue(value);
        }
    }

    /**
     * Plays a boss sound through a single-target-typed parameter. The Warden and
     * Ravager {@code SoundEvents} constants are plain {@link net.minecraft.sounds.SoundEvent}s,
     * so a {@code finale ? A : B} conditional resolves cleanly here; passing that
     * conditional straight into the heavily overloaded {@code level.playSound}
     * leaves the poly conditional unresolvable.
     */
    private static void bossSound(ServerLevel level, BlockPos pos,
            net.minecraft.sounds.SoundEvent sound, float volume, float pitch) {
        level.playSound(null, pos, sound, SoundSource.HOSTILE, volume, pitch);
    }

    // ------------------------------------------------------------------
    // Boss rounds - the Obsidian Warlord (round 10) and the Warden finale
    // ------------------------------------------------------------------

    /**
     * Where a boss makes its entrance: on the temple map, at the foot of the
     * south stair; on the bridge, striding out of the far gate.
     *
     * <p>Measured from the pyramid rather than written down. It was written
     * down, as sixteen blocks south of the middle, and the pyramid is
     * twenty-four from the middle to its edge: every boss the Temple ever had
     * arrived inside solid stone, and spent the fight there.
     */
    private static BlockPos bossSpawn(ServerLevel level) {
        return standingRoom(level, switch (game.getMap()) {
            case BRIDGE -> game.getMap().gates()[0].offset(0, 0, 4);
            default -> new BlockPos(0, AztecAbyssConstants.ARENA_FLOOR_Y + 1,
                    AztecAbyssConstants.TEMPLE_BASE_HALF_WIDTH + 6);
        });
    }

    /** The nearest place to {@code want}, on its own level, that a boss fits in; {@code want} if there is none. */
    private static BlockPos standingRoom(ServerLevel level, BlockPos want) {
        BlockPos best = want;
        int bestD = Integer.MAX_VALUE;
        for (int dx = -10; dx <= 10; dx++) {
            for (int dz = -10; dz <= 10; dz++) {
                int d = dx * dx + dz * dz;
                if (d < bestD && bossFits(level, want.offset(dx, 0, dz))) {
                    best = want.offset(dx, 0, dz);
                    bestD = d;
                }
            }
        }
        return best;
    }

    /** Five wide and five tall and clear, over a floor. */
    private static boolean bossFits(ServerLevel level, BlockPos at) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                for (int dy = -1; dy <= 4; dy++) {
                    p.set(at.getX() + dx, at.getY() + dy, at.getZ() + dz);
                    boolean open = level.getBlockState(p).getCollisionShape(level, p).isEmpty();
                    if (open == (dy < 0)) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    /** Looks at a boss that is not in the world, in a row. */
    private static int bossMissing = 0;
    /** How often this round's boss has had to be called back. */
    private static int bossRecalls = 0;

    /**
     * The boss is not there. That is not the same as dead: dying is announced.
     *
     * <p>It used to be taken for a kill, which made anything that could remove
     * a mob - an unloaded chunk, another mod, a stray command - a way to win
     * the last round. It is given five seconds to turn up and is then sent for
     * again, as hurt as it was. Three times, and after that something on this
     * server does not want a boss and the round is let go.
     */
    private static void bossGone(ServerLevel level, List<ServerPlayer> present) {
        if (++bossMissing < 100) {
            return;
        }
        bossMissing = 0;
        if (++bossRecalls > 3) {
            game.setBossActive(false);
            return;
        }
        float left = Math.max(0.05F, game.getBossHealthFraction());
        spawnBoss(level, game.getRound(), present);
        if (game.getBossId() != null && level.getEntity(game.getBossId()) instanceof LivingEntity back) {
            back.setHealth(back.getMaxHealth() * left);
        }
    }

    /** The bigger grade of boss: the Warden, on the last round. */
    private static boolean isFinaleBoss() {
        return game.getRound() >= AbyssConfig.MAX_ROUND.get();
    }

    private static void spawnBoss(ServerLevel level, int round, List<ServerPlayer> present) {
        boolean finale = round >= AbyssConfig.MAX_ROUND.get();
        // Round 10 fields a hulking Ravager brute; only the final round summons the Warden,
        // so the Warden stays the signature finale.
        Mob boss = (finale ? EntityType.WARDEN : EntityType.RAVAGER).create(level);
        if (boss == null) {
            return;
        }
        BlockPos spawnAt = bossSpawn(level);
        boss.moveTo(spawnAt.getX() + 0.5, spawnAt.getY(), spawnAt.getZ() + 0.5, 180.0F, 0.0F);
        boss.finalizeSpawn(level, level.getCurrentDifficultyAt(spawnAt), MobSpawnType.EVENT, null);

        // Explicit, hand-tuned stat line rather than the generic wave scaling: a
        // huge but not interminable health pool, brutal hits, unshakable footing.
        // Set against hunters who have been given a blessing a round to get here.
        double hp = Math.min(1024.0, finale ? 424.0 + round * 30.0   // 1024, the most a mob can have, at round 20
                                            : 440.0 + round * 26.0); // ~700 at round 10
        setAttribute(boss, Attributes.MAX_HEALTH, hp);
        scaleAttribute(boss, Attributes.ATTACK_DAMAGE, 1.0 + round * AbyssConfig.DAMAGE_SCALE_PER_ROUND.get());
        setAttribute(boss, Attributes.KNOCKBACK_RESISTANCE, 1.0);
        setAttribute(boss, Attributes.FOLLOW_RANGE, AztecAbyssConstants.ARENA_RADIUS * 2.5);
        AttributeInstance scale = boss.getAttribute(Attributes.SCALE);
        if (scale != null) {
            scale.setBaseValue(finale ? 1.35 : 1.5); // the Warlord is a squat, wide bruiser
        }
        boss.setHealth(boss.getMaxHealth());

        boss.setPersistenceRequired();
        boss.getPersistentData().putBoolean("aztecabyss_wave_mob", true); // for arena cleanup
        boss.getPersistentData().putBoolean("aztecabyss_boss", true);
        // The boss is a wave mob for cleanup purposes, so it passes through every
        // sweep that filters on that flag. An unwritten gate index reads back as 0
        // - the north gate - which would quietly hand the Warden to the barricade
        // logic. Say "loose in the arena" out loud.
        boss.getPersistentData().putInt("aztecabyss_gate_index", -1);
        // The team is how a client knows this is not somebody's ravager: it is
        // the mark the renderer draws the boss's own body by.
        tintOutline(level, boss, "aztecabyss_boss", finale ? net.minecraft.ChatFormatting.AQUA : net.minecraft.ChatFormatting.GOLD);
        boss.setSilent(false);
        level.addFreshEntity(boss);

        // Emergence spectacle: a pillar of light, a ground-crack burst, and an ember plume.
        double bx = spawnAt.getX() + 0.5;
        double by = spawnAt.getY();
        double bz = spawnAt.getZ() + 0.5;
        for (int dy = 0; dy < 14; dy++) {
            level.sendParticles(ParticleTypes.END_ROD, bx, by + dy, bz, 3, 0.18, 0.25, 0.18, 0.0);
        }
        level.sendParticles(ParticleTypes.EXPLOSION, bx, by + 0.2, bz, 4, 1.6, 0.1, 1.6, 0.0);
        level.sendParticles(finale ? ParticleTypes.SCULK_SOUL : ParticleTypes.FLAME,
                bx, by + 0.2, bz, 50, 2.6, 0.2, 2.6, 0.05);
        level.sendParticles(ParticleTypes.LAVA, bx, by + 1.0, bz, 30, 1.0, 0.6, 1.0, 0.1);

        game.setBossId(boss.getUUID());
        game.setBossActive(true);
        game.setBossEnraged(false);
        game.setBossSlamAt(0L);
        game.setBossHealthFraction(1.0f);
        game.setLastBossAbilityAt(level.getGameTime());
        HAZARDS.clear();
        nextBossMove = level.getGameTime() + 140;
        leapLandsBy = 0L;
        CombatFeed.cue(level, CuePayload.BOSS_ARRIVES, boss.getId(), bx, by, bz, 1.0F, 70);

        String name = finale ? "THE DEVOURER" : "THE OBSIDIAN WARLORD";
        String flavor = finale ? "§bMictlantecuhtli has come to collect."
                : game.getMap() == com.jrpetty.aztecabyss.worldgen.ArenaMap.BRIDGE
                        ? "§cSomething huge comes thundering down the bridge..."
                        : "§cA jaguar knight comes down from the temple steps...";
        for (ServerPlayer p : present) {
            title(p, "§4§l⚔ " + name, flavor);
            bossSound(level, p.blockPosition(),
                    finale ? SoundEvents.WARDEN_EMERGE : SoundEvents.RAVAGER_ROAR, 1.0F, finale ? 1.0F : 0.8F);
            p.playNotifySound(ModSounds.DEATH_WHISTLE.get(), SoundSource.HOSTILE, 1.0F, finale ? 0.80F : 1.0F);
            if (finale) {
                p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 60, 0, false, false));
            }
        }
        for (ServerBossEvent bar : BOSS_BARS.values()) {
            bar.setName(Component.literal("§4⚔ " + name));
            bar.setColor(BossEvent.BossBarColor.RED);
            bar.setProgress(1.0F);
            // No darkened screen, no boss fog, no End music: the arena has a sky
            // and a score of its own for this now, and those would cover both.
            bar.setDarkenScreen(false);
            bar.setCreateWorldFog(false);
            bar.setPlayBossMusic(false);
        }
    }

    /** Per-tick boss behaviour: keep it hunting, pulse its signature abilities, summon adds. */
    private static void tickBoss(ServerLevel level, List<ServerPlayer> present) {
        if (!game.isBossActive() || game.getBossId() == null) {
            return;
        }
        Entity e = level.getEntity(game.getBossId());
        if (e == null) {
            bossGone(level, present);
            return;
        }
        bossMissing = 0;
        if (!(e instanceof LivingEntity boss) || !boss.isAlive()) {
            game.setBossActive(false);
            return;
        }
        if (level.getGameTime() % 40L == 0L && bossRecalls > 0) {
            // It was sent for twice, so there may be two of it. The later one stands.
            for (Mob twin : level.getEntitiesOfClass(Mob.class, game.getMap().bounds(),
                    m -> m != boss && m.getPersistentData().getBoolean("aztecabyss_boss"))) {
                level.getScoreboard().removePlayerFromTeam(twin.getStringUUID());
                twin.discard();
            }
        }
        if (level.getGameTime() % 40L == 0L && boss.isInWall()) {
            // A leap that ended in the masonry. It is let out, not left to choke.
            BlockPos out = standingRoom(level, boss.blockPosition());
            if (!bossFits(level, out)) {
                out = bossSpawn(level);
            }
            boss.teleportTo(out.getX() + 0.5, out.getY(), out.getZ() + 0.5);
        }
        game.setBossHealthFraction((float) (boss.getHealth() / boss.getMaxHealth()));

        // Second wind: below a third HP the Warden enrages - faster, stronger, relentless.
        if (!game.isBossEnraged() && game.getBossHealthFraction() <= 0.33f) {
            enrageBoss(level, boss, present);
        }
        boolean enraged = game.isBossEnraged();
        if (level.getGameTime() % 20L == 0L) {
            // Outlined only when it is a long way from everybody. Up close it is
            // four blocks tall and on fire, and an outline just draws over it.
            double nearest = Double.MAX_VALUE;
            for (ServerPlayer p : present) {
                nearest = Math.min(nearest, p.distanceToSqr(boss));
            }
            if (nearest > 38.0 * 38.0) {
                boss.addEffect(new MobEffectInstance(MobEffects.GLOWING, 30, 0, false, false));
            }
        }
        tickHazards(level, present, boss);
        tickBossMoves(level, boss, present, enraged);

        // Keep the Warden locked onto a standing hunter so it never idles.
        if (boss instanceof Mob m && level.getGameTime() % 20L == 0L) {
            ServerPlayer target = pickTarget(present);
            if (target != null && (m.getTarget() == null || !m.getTarget().isAlive())) {
                m.setTarget(target);
            }
        }

        boolean finale = isFinaleBoss();
        long now = level.getGameTime();
        // The Warden leaves a creeping sculk-soul trail beneath it.
        if (finale && now % 5L == 0L) {
            level.sendParticles(ParticleTypes.SCULK_SOUL, boss.getX(), boss.getY() + 0.1, boss.getZ(),
                    2, 0.4, 0.05, 0.4, 0.0);
        }
        int abilityCd = enraged ? 70 : 120; // roughly every 3.5s / 6s
        if (now - game.getLastBossAbilityAt() >= abilityCd) {
            game.setLastBossAbilityAt(now);
            if (game.getBossSlamAt() == 0L && leapLandsBy == 0L) {
                CombatFeed.cue(level, CuePayload.BOSS_ROAR, boss.getId(), boss.getX(), boss.getY(), boss.getZ(), 0.35F, 34);
            }
            for (ServerPlayer p : present) {
                bossSound(level, p.blockPosition(),
                        finale ? SoundEvents.WARDEN_ROAR : SoundEvents.RAVAGER_ROAR, 0.9F, finale ? 1.0F : 0.85F);
            }
            int cap = AbyssConfig.MAX_CONCURRENT_ALIVE.get();
            int summon = Math.min((enraged ? 5 : 3) + present.size(), Math.max(0, cap - game.getAliveZombies()));
            for (int i = 0; i < summon; i++) {
                if (spawnWaveMob(level, present, game.getRound(), false)) {
                    game.setAliveZombies(game.getAliveZombies() + 1);
                }
            }
        }

        // Ground slam: charge up (telegraph) first, then land - so it can be dodged.
        long slamAt = game.getBossSlamAt();
        if (slamAt == 0L) {
            int slamInterval = enraged ? 90 : 130;
            if (leapLandsBy == 0L && now % slamInterval == 0L) {
                beginGroundSlam(level, boss, present, now + SLAM_WINDUP_TICKS);
            }
        } else {
            telegraphSlam(level, boss);
            if (now >= slamAt) {
                game.setBossSlamAt(0L);
                groundSlam(level, boss, present);
            }
        }
    }

    private static final double SLAM_RADIUS = 6.0;
    private static final int SLAM_WINDUP_TICKS = 34; // ~1.7s to sprint clear of the ring

    /** Starts the slam wind-up: a loud charge and a warning to anyone in the blast ring. */
    private static void beginGroundSlam(ServerLevel level, LivingEntity boss, List<ServerPlayer> present, long landAt) {
        game.setBossSlamAt(landAt);
        CombatFeed.cue(level, CuePayload.BOSS_WINDUP, boss.getId(), boss.getX(), boss.getY(), boss.getZ(), 0.0F,
                SLAM_WINDUP_TICKS);
        boolean finale = isFinaleBoss();
        bossSound(level, boss.blockPosition(),
                finale ? SoundEvents.WARDEN_SONIC_CHARGE : SoundEvents.RAVAGER_ROAR, 1.2F, finale ? 0.9F : 0.7F);
        String who = finale ? "The Devourer reaches up" : "The Warlord raises its blade";
        for (ServerPlayer p : present) {
            if (p.distanceToSqr(boss) <= SLAM_RADIUS * SLAM_RADIUS
                    && !p.getData(ModAttachments.RUN_STATE).isDowned()) {
                actionBar(p, "§c§l⚠ " + who + " — get out of the ring!");
            }
        }
    }

    /** Draws the glowing danger ring each tick during the wind-up so the AoE is readable. */
    private static void telegraphSlam(ServerLevel level, LivingEntity boss) {
        if (level.getGameTime() % 3L != 0L) {
            return;
        }
        boolean finale = isFinaleBoss();
        float k = 1.0F - Math.max(0L, game.getBossSlamAt() - level.getGameTime()) / (float) SLAM_WINDUP_TICKS;
        ring(level, boss.getX(), boss.getY(), boss.getZ(), SLAM_RADIUS, k,
                finale ? ParticleTypes.SOUL_FIRE_FLAME : ParticleTypes.FLAME);
    }

    /**
     * A danger ring on the ground, and a second one closing on it from the
     * middle: where, and how long you have. The two meet as it lands.
     */
    private static void ring(ServerLevel level, double x, double y, double z, double radius, float k,
                             net.minecraft.core.particles.ParticleOptions what) {
        int points = (int) (radius * 6);
        for (int i = 0; i < points; i++) {
            double a = Math.PI * 2.0 * i / points;
            level.sendParticles(what, x + Math.cos(a) * radius, y + 0.12, z + Math.sin(a) * radius, 0, 0, 0.02, 0, 1);
            if (i % 2 == 0) {
                double r = radius * k;
                level.sendParticles(what, x + Math.cos(a) * r, y + 0.10, z + Math.sin(a) * r, 0, 0, 0.0, 0, 1);
            }
        }
    }

    // ------------------------------------------------------------------
    // The bosses' own moves
    // ------------------------------------------------------------------

    /** A patch of ground that is about to be a bad place to stand. */
    private record Hazard(double x, double y, double z, double radius, long from, long at, float damage) {
    }

    private static final List<Hazard> HAZARDS = new ArrayList<>();
    private static long nextBossMove = 0L;
    /** Game time by which the Warlord's leap must have come down; 0 when it is on its feet. */
    private static long leapLandsBy = 0L;
    private static long leapStarted = 0L;

    /**
     * The move that makes each boss itself, on its own clock between slams.
     *
     * <p>The Warlord will not be kited: stand off from it and it leaves the
     * ground and lands on where you were. The Devourer does not need to reach
     * you at all: it calls the dead up through the floor under every hunter at
     * once. Both show exactly where and give a second and a half to not be there.
     */
    private static void tickBossMoves(ServerLevel level, LivingEntity boss, List<ServerPlayer> present, boolean enraged) {
        long now = level.getGameTime();
        if (leapLandsBy > 0L) {
            boolean down = boss.onGround() && now - leapStarted > 8;
            if (down || now >= leapLandsBy) {
                leapLandsBy = 0L;
                nextBossMove = now + (enraged ? 110 : 180);
                groundSlam(level, boss, present);
            }
            return;
        }
        if (now < nextBossMove || game.getBossSlamAt() != 0L) {
            return;
        }
        if (isFinaleBoss()) {
            nextBossMove = now + (enraged ? 95 : 150);
            CombatFeed.cue(level, CuePayload.BOSS_CAST, boss.getId(), boss.getX(), boss.getY(), boss.getZ(), 0.2F, 40);
            level.playSound(null, boss.blockPosition(), ModSounds.AMBIENT_DREAD.get(), SoundSource.HOSTILE, 1.4F, 1.25F);
            float dmg = 6.0F + game.getRound() * 0.35F;
            for (ServerPlayer p : present) {
                if (p.getData(ModAttachments.RUN_STATE).isDowned()) {
                    continue;
                }
                HAZARDS.add(new Hazard(p.getX(), p.getY(), p.getZ(), 2.8, now, now + 30, dmg));
                int more = enraged ? 5 : 3;
                for (int i = 0; i < more; i++) {
                    // The rest go down around them, late enough that a panicked
                    // step out of the first can be a step into another.
                    double a = RNG.nextDouble() * Math.PI * 2;
                    double r = 3.5 + RNG.nextDouble() * 4.0;
                    HAZARDS.add(new Hazard(p.getX() + Math.cos(a) * r, p.getY(), p.getZ() + Math.sin(a) * r,
                            2.4, now, now + 38 + i * 7, dmg));
                }
                actionBar(p, "§b§l⚠ §bThe dead are under you — move!");
            }
            return;
        }
        ServerPlayer target = null;
        double best = Double.MAX_VALUE;
        for (ServerPlayer p : present) {
            double d = p.distanceToSqr(boss);
            if (!p.getData(ModAttachments.RUN_STATE).isDowned() && d > 8.0 * 8.0 && d < 34.0 * 34.0 && d < best) {
                best = d;
                target = p;
            }
        }
        if (target == null || !boss.onGround()) {
            return;
        }
        double dx = target.getX() - boss.getX();
        double dz = target.getZ() - boss.getZ();
        // Air drag eats a mob's sideways speed at nine per cent a tick, so over
        // the two dozen ticks this arc lasts it covers just under ten times the
        // speed it left with.
        boss.setDeltaMovement(dx / 9.7, 1.02, dz / 9.7);
        boss.hasImpulse = true;
        boss.hurtMarked = true;
        leapStarted = now;
        leapLandsBy = now + 50;
        HAZARDS.add(new Hazard(target.getX(), target.getY(), target.getZ(), SLAM_RADIUS, now, now + 26, 0.0F));
        CombatFeed.cue(level, CuePayload.BOSS_LEAP, boss.getId(), boss.getX(), boss.getY(), boss.getZ(), 0.45F, 26);
        CombatFeed.cue(level, CuePayload.BOSS_WINDUP, boss.getId(), boss.getX(), boss.getY(), boss.getZ(), 0.0F, 28);
        bossSound(level, boss.blockPosition(), SoundEvents.RAVAGER_ROAR, 1.4F, 0.65F);
        level.sendParticles(ParticleTypes.EXPLOSION, boss.getX(), boss.getY() + 0.2, boss.getZ(), 4, 1.2, 0.1, 1.2, 0.0);
        actionBar(target, "§c§l⚠ §cThe Warlord is in the air — get out from under it!");
    }

    private static void tickHazards(ServerLevel level, List<ServerPlayer> present, LivingEntity boss) {
        if (HAZARDS.isEmpty()) {
            return;
        }
        long now = level.getGameTime();
        boolean finale = isFinaleBoss();
        HAZARDS.removeIf(h -> {
            if (now < h.at) {
                if (now % 3L == 0L) {
                    ring(level, h.x, h.y, h.z, h.radius, (now - h.from) / (float) (h.at - h.from),
                            finale ? ParticleTypes.SOUL_FIRE_FLAME : ParticleTypes.FLAME);
                }
                return false;
            }
            if (h.damage > 0) {
                for (int dy = 0; dy < 9; dy++) {
                    double r = h.radius * (0.55 - dy * 0.045);
                    level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, h.x, h.y + dy * 0.65, h.z, 9, r, 0.2, r, 0.03);
                }
                level.sendParticles(ParticleTypes.SCULK_SOUL, h.x, h.y + 0.6, h.z, 14, h.radius * 0.4, 0.8, h.radius * 0.4, 0.06);
                level.playSound(null, h.x, h.y, h.z, ModSounds.SLAM.get(), SoundSource.HOSTILE, 0.7F, 1.3F);
                CombatFeed.cue(level, CuePayload.BURST, boss.getId(), h.x, h.y, h.z, 0.30F, 8);
                for (ServerPlayer p : present) {
                    if (!p.getData(ModAttachments.RUN_STATE).isDowned() && Math.abs(p.getY() - h.y) < 4.0
                            && (p.getX() - h.x) * (p.getX() - h.x) + (p.getZ() - h.z) * (p.getZ() - h.z) <= h.radius * h.radius) {
                        p.hurt(boss.damageSources().mobAttack(boss), h.damage);
                        p.setDeltaMovement(p.getDeltaMovement().x, 0.62, p.getDeltaMovement().z);
                        p.hurtMarked = true;
                    }
                }
            }
            return true;
        });
    }

    private static void enrageBoss(ServerLevel level, LivingEntity boss, List<ServerPlayer> present) {
        game.setBossEnraged(true);
        boolean finale = isFinaleBoss();
        CombatFeed.cue(level, CuePayload.BOSS_ENRAGE, boss.getId(), boss.getX(), boss.getY(), boss.getZ(), 0.9F, 50);
        level.playSound(null, boss.blockPosition(), ModSounds.DEATH_WHISTLE.get(), SoundSource.HOSTILE, 1.6F, 0.9F);
        boss.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, Integer.MAX_VALUE, 1, false, false));
        boss.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, Integer.MAX_VALUE, 1, false, false));
        String who = finale ? "THE DEVOURER ENRAGES" : "THE WARLORD ENRAGES";
        for (ServerPlayer p : present) {
            title(p, "§4§l" + who, "§cIt will not stop now.");
            bossSound(level, p.blockPosition(),
                    finale ? SoundEvents.WARDEN_ANGRY : SoundEvents.RAVAGER_ROAR, 1.2F, finale ? 0.8F : 0.6F);
        }
        for (ServerBossEvent bar : BOSS_BARS.values()) {
            bar.setName(Component.literal(finale ? "§4§l⚔ THE DEVOURER §c- ENRAGED" : "§4§l⚔ THE OBSIDIAN WARLORD §c- ENRAGED"));
        }
    }

    /** Lands the slam: only players who failed to leave the telegraphed ring are hit. */
    private static void groundSlam(ServerLevel level, LivingEntity boss, List<ServerPlayer> present) {
        float damage = (float) (4.0 + game.getRound() * 0.3); // r10 ~7, r20 ~10 - survivable, and dodgeable
        for (ServerPlayer p : present) {
            if (p.getData(ModAttachments.RUN_STATE).isDowned()) {
                continue; // downed players are already invulnerable
            }
            if (p.distanceToSqr(boss) > SLAM_RADIUS * SLAM_RADIUS) {
                continue; // stepped clear of the ring in time - no hit
            }
            p.hurt(boss.damageSources().mobAttack(boss), damage);
            double dx = p.getX() - boss.getX();
            double dz = p.getZ() - boss.getZ();
            double len = Math.sqrt(dx * dx + dz * dz);
            if (len < 0.1) {
                dx = RNG.nextDouble() - 0.5;
                dz = RNG.nextDouble() - 0.5;
                len = Math.sqrt(dx * dx + dz * dz) + 0.001;
            }
            p.push(dx / len * 1.0, 0.55, dz / len * 1.0);
            p.hurtMarked = true;
            p.connection.send(new ClientboundSetEntityMotionPacket(p));
        }
        boolean finale = isFinaleBoss();
        CombatFeed.cue(level, CuePayload.BOSS_SLAM, boss.getId(), boss.getX(), boss.getY(), boss.getZ(), 1.0F, 26);
        level.sendParticles(ParticleTypes.EXPLOSION, boss.getX(), boss.getY() + 0.2, boss.getZ(), 8, 2.5, 0.2, 2.5, 0.0);
        // A wave of dust running outward along the floor, past the ring that was drawn.
        net.minecraft.core.BlockPos under = boss.blockPosition().below();
        var ground = new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, level.getBlockState(under));
        for (int i = 0; i < 48; i++) {
            double a = Math.PI * 2 * i / 48;
            double r = 1.5 + (i % 3) * 1.8;
            level.sendParticles(ground, boss.getX() + Math.cos(a) * r, boss.getY() + 0.2, boss.getZ() + Math.sin(a) * r,
                    4, 0.3, 0.15, 0.3, 0.25);
            level.sendParticles(finale ? ParticleTypes.SOUL_FIRE_FLAME : ParticleTypes.FLAME, boss.getX(), boss.getY() + 0.3,
                    boss.getZ(), 0, Math.cos(a), 0.06, Math.sin(a), 0.42);
        }
        level.playSound(null, boss.blockPosition(), ModSounds.SLAM.get(), SoundSource.HOSTILE, 2.0F, finale ? 0.80F : 0.92F);
    }

    /** The boss died: end the spectacle, reward the arena, let the round clear. */
    public static void onBossKilled(ServerLevel level, ServerPlayer killer, BlockPos pos) {
        if (!game.isBossActive()) {
            return;
        }
        game.setBossActive(false);
        game.setBossHealthFraction(0f);
        HAZARDS.clear();
        leapLandsBy = 0L;
        CombatFeed.cue(level, CuePayload.BOSS_FALLS, -1, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 1.0F, 40);
        if (killer != null) {
            RunState rs = killer.getData(ModAttachments.RUN_STATE);
            rs.addKill();
            killer.setData(ModAttachments.RUN_STATE, rs);
        }

        boolean finale = game.getRound() >= AbyssConfig.MAX_ROUND.get();
        for (ServerPlayer p : participantPlayers(level)) {
            title(p, finale ? "§6§l⚔ THE DEVOURER FALLS" : "§6§l⚔ THE WARLORD FALLS",
                    finale ? "§eThe Abyss is conquered." : "§eThe knight crumbles. Press on.");
            bossSound(level, p.blockPosition(),
                    finale ? SoundEvents.WARDEN_DEATH : SoundEvents.RAVAGER_DEATH, 1.0F, 1.0F);
            p.playNotifySound(ModSounds.BLESSING_LEGEND.get(), SoundSource.PLAYERS, 1.0F, 0.75F);
            p.removeEffect(MobEffects.DARKNESS);
        }
        for (ServerBossEvent bar : BOSS_BARS.values()) {
            bar.setProgress(0.0F);
            bar.setDarkenScreen(false);
            bar.setCreateWorldFog(false);
            bar.setPlayBossMusic(false);
        }

        // An immediate in-arena payoff for felling the boss (the run-end chest is separate).
        for (ItemStack drop : bossBonusDrop(game.getRound())) {
            level.addFreshEntity(new ItemEntity(level,
                    pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, drop));
        }
    }

    private static ItemStack[] bossBonusDrop(int round) {
        boolean finale = round >= AbyssConfig.MAX_ROUND.get();
        if (finale) {
            return new ItemStack[]{
                    new ItemStack(Items.NETHERITE_INGOT, 2),
                    new ItemStack(Items.ENCHANTED_GOLDEN_APPLE, 2),
                    new ItemStack(Items.EXPERIENCE_BOTTLE, 24),
            };
        }
        return new ItemStack[]{
                new ItemStack(Items.NETHERITE_SCRAP, 2),
                new ItemStack(Items.ENCHANTED_GOLDEN_APPLE, 1),
                new ItemStack(Items.EXPERIENCE_BOTTLE, 12),
        };
    }

    /** Called from the wave-mob death handler with the killer (if a participant). */
    public static void onWaveZombieKilled(ServerLevel level, ServerPlayer killer) {
        game.setKillsThisRound(game.getKillsThisRound() + 1);
        game.setAliveZombies(Math.max(0, game.getAliveZombies() - 1));
        if (killer == null) {
            return;
        }
        RunState rs = killer.getData(ModAttachments.RUN_STATE);
        rs.addKill();
        killer.setData(ModAttachments.RUN_STATE, rs);
    }

    private static void onRoundCleared(ServerLevel level) {
        if (game.getRound() >= AbyssConfig.MAX_ROUND.get()) {
            endGame(level, true);
            return;
        }
        boolean underOmen = game.getOmen() != Omen.NONE;
        boolean overBoss = game.isBossRound();
        game.setPhase(AbyssGame.Phase.BETWEEN_ROUNDS);
        game.setPhaseChangedAt(level.getGameTime());
        game.setOmen(Omen.NONE); // whatever it was, it lifts in the breather
        broadcastHud(level);
        for (ServerPlayer p : participantPlayers(level)) {
            if (!p.getData(ModAttachments.RUN_STATE).isDowned()) {
                Blessings.onRoundCleared(p);
            }
            Blessings.offer(p, underOmen, overBoss);
        }

        // Every fifth cleared round drops a randomised supply cache to keep long runs going.
        if (game.getRound() % 5 == 0) {
            spawnSupplyCache(level, game.getRound());
        }

        boolean canExtract = AbyssConfig.ENABLE_EXTRACTION.get();
        if (canExtract) {
            setExtractionGlyph(level, true);
        }
        for (ServerPlayer p : participantPlayers(level)) {
            if (!Blessings.choosing(p)) {
                // Otherwise the cards are up, and say so themselves.
                title(p, "§a§lROUND " + game.getRound() + " CLEARED", "§7Next wave incoming...");
            }
            p.playNotifySound(ModSounds.ROUND_CLEAR.get(), SoundSource.PLAYERS, 1.0F, 1.0F);
            if (canExtract) {
                // Measured from where each player actually stands. It used to
                // say "to the south" to everybody, which was true for nobody on
                // the far side of the arena and false on the Bridge.
                BlockPos glyph = game.getMap().extraction();
                int dist = (int) Math.sqrt(p.blockPosition().distSqr(glyph));
                String where = dist <= 6 ? "right beside you"
                        : dist + " blocks " + compass(p.blockPosition(), glyph) + " of you";
                p.displayClientMessage(Component.literal(
                        "§b⟡ An extraction glyph flares §f" + where
                                + "§b. §7Stand on it to leave with your spoils — or brave the next wave."), false);
            }
        }
    }

    // ------------------------------------------------------------------
    // Extraction gambit
    // ------------------------------------------------------------------

    private static final Map<UUID, Integer> EXTRACT_CHANNEL = new HashMap<>();

    /** Places or clears the glowing extraction glyph on the south approach. */
    private static void setExtractionGlyph(ServerLevel level, boolean show) {
        BlockPos c = game.getMap().extraction();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                BlockPos p = c.offset(dx, 0, dz);
                boolean centre = dx == 0 && dz == 0;
                if (show) {
                    level.setBlock(p, (centre ? Blocks.SEA_LANTERN : Blocks.GILDED_BLACKSTONE).defaultBlockState(), 3);
                } else {
                    level.setBlock(p, Blocks.BLACKSTONE.defaultBlockState(), 3);
                }
            }
        }
        // A glowing beacon-beam of end rods marks it from across the arena.
        for (int dy = 1; dy <= 5; dy++) {
            level.setBlock(c.above(dy), show ? Blocks.END_ROD.defaultBlockState() : Blocks.AIR.defaultBlockState(), 3);
        }
        if (!show) {
            EXTRACT_CHANNEL.clear();
        }
    }

    /**
     * Handles players standing on the glyph between rounds. Returns true while
     * anyone is actively channelling, so the caller holds off the next round.
     */
    private static boolean tickExtraction(ServerLevel level, List<ServerPlayer> present) {
        if (!AbyssConfig.ENABLE_EXTRACTION.get() || game.getRound() < 1) {
            return false;
        }
        BlockPos glyph = game.getMap().extraction();
        int needed = AbyssConfig.EXTRACTION_CHANNEL_TICKS.get();
        boolean anyChannelling = false;

        for (ServerPlayer p : present) {
            if (p.getData(ModAttachments.RUN_STATE).isDowned()) {
                continue;
            }
            double dx = p.getX() - (glyph.getX() + 0.5);
            double dz = p.getZ() - (glyph.getZ() + 0.5);
            boolean onGlyph = (dx * dx + dz * dz) <= 2.25 && Math.abs(p.getY() - (glyph.getY() + 1)) <= 2.0;
            if (onGlyph) {
                int progress = EXTRACT_CHANNEL.merge(p.getUUID(), 1, Integer::sum);
                anyChannelling = true;
                if (progress >= needed) {
                    extractPlayer(level, p);
                } else {
                    int pct = (int) (100.0 * progress / needed);
                    actionBar(p, "§bExtracting... " + pct + "%  §7(stay on the glyph)");
                    if (progress % 6 == 0) {
                        level.playSound(null, p.blockPosition(), ModSounds.RITUAL_PROGRESS.get(), SoundSource.PLAYERS, 0.6F, 1.4F);
                    }
                }
            } else {
                EXTRACT_CHANNEL.remove(p.getUUID());
            }
        }
        return anyChannelling;
    }

    /** A player successfully bails: banked reward, no cooldown, run over for them. */
    private static void extractPlayer(ServerLevel abyssLevel, ServerPlayer player) {
        int round = game.getRound();
        RunState rs = player.getData(ModAttachments.RUN_STATE);
        boolean ritual = game.isRitualComplete();
        boolean multiplayer = game.isMultiplayerRun();
        EXTRACT_CHANNEL.remove(player.getUUID());

        MinecraftServer server = abyssLevel.getServer();
        ServerLevel homeLevel = resolveHome(server, rs);
        BlockPos returnPos = rs.getHomePortalPos() != null ? rs.getHomePortalPos() : homeLevel.getSharedSpawnPos();

        long now = System.currentTimeMillis();
        int survivalSeconds = rs.survivalSeconds(now);
        int killsThisRun = rs.getKillsThisRun();
        int revivesThisRun = rs.getRevivesThisRun();
        int prevBest = rs.getBestRound();
        rs.recordRound(round);

        player.removeAllEffects();
        player.setHealth(player.getMaxHealth());
        player.getFoodData().setFoodLevel(20);
        player.changeDimension(AbyssTeleporter.toFixedHome(homeLevel, returnPos));

        // Full reward for the round cleared, safely banked - and NO cooldown.
        spawnRewardChest(homeLevel, returnPos, RewardTable.rewardsFor(round, false, ritual));
        com.jrpetty.aztecabyss.data.AbyssStats.get(server).record(
                player.getUUID(), player.getGameProfile().getName(),
                round, survivalSeconds, rs.getTotalKills(), rs.getTotalRevives(), false, multiplayer, game.getMap().ordinal());
        // Same result, filed on the board that every map shares - the three
        // arenas, the maze and anything published all read from one place, so the
        // Records screen does not have to know which kind of map it is looking at.
        com.jrpetty.aztecabyss.data.Leaderboards.get(server).submit(
                game.getMap().name().toLowerCase(java.util.Locale.ROOT),
                com.jrpetty.aztecabyss.data.Leaderboards.Mode.ROUNDS,
                player.getUUID(), player.getGameProfile().getName(),
                round, survivalSeconds, Math.max(1, game.getParticipants().size()));
        com.jrpetty.aztecabyss.data.RunHistory.get(server).record(player.getUUID(),
                new com.jrpetty.aztecabyss.data.RunHistory.Run(
                        System.currentTimeMillis(),
                        game.getMap().name().toLowerCase(java.util.Locale.ROOT),
                        com.jrpetty.aztecabyss.data.RunHistory.EXTRACTED,
                        round, survivalSeconds, killsThisRun, revivesThisRun,
                        rs.getHeadshotsThisRun(),
                        Math.max(1, game.getParticipants().size())));
        com.jrpetty.aztecabyss.worldgen.MonumentBuilder.build(abyssLevel);
        ModNetworking.sendRecap(player, round, killsThisRun, revivesThisRun, survivalSeconds, prevBest,
                false, multiplayer, true, rs.getHeadshotsThisRun(), rs.getTotalDeaths(), ritual, game.getMap());

        rs.clearRun();
        player.setData(ModAttachments.RUN_STATE, rs);
        game.removeParticipant(player.getUUID());
        cleanupBar(player);
        ModNetworking.sendState(player, false, 0);
        player.displayClientMessage(Component.literal(
                "§bYou extracted from the Abyss after round " + round + " with your spoils. No cooldown — the portal stays open to you."), false);

        if (game.getParticipants().isEmpty()) {
            setExtractionGlyph(abyssLevel, false);
            resetSession();
        }
    }

    // ------------------------------------------------------------------
    // Downed / revive
    // ------------------------------------------------------------------

    /** Puts a participant into the downed state instead of killing them. */
    public static void downPlayer(ServerLevel level, ServerPlayer player) {
        RunState rs = player.getData(ModAttachments.RUN_STATE);
        if (rs.isDowned()) {
            return;
        }

        // Solo (or last one standing): no teammate can revive you, so the downed
        // grace period is pointless - a lethal hit just ends the run here.
        if (game.getParticipants().size() <= 1) {
            sendPlayerHome(level, player, game.getRound(), false, false);
            return;
        }
        rs.setDowned(true);
        rs.setBleedoutTicksLeft(AbyssConfig.BLEEDOUT_TICKS.get());
        rs.setReviveProgress(0);
        player.setData(ModAttachments.RUN_STATE, rs);

        player.setHealth(player.getMaxHealth());
        player.removeAllEffects();
        applyDownedEffects(player);
        level.playSound(null, player.blockPosition(), ModSounds.PLAYER_DOWNED.get(), SoundSource.PLAYERS, 1.0F, 1.0F);
        for (ServerPlayer p : participantPlayers(level)) {
            p.displayClientMessage(Component.literal("§c" + player.getGameProfile().getName() + " is down!"), false);
        }
    }

    private static void applyDownedEffects(ServerPlayer player) {
        int t = AbyssConfig.BLEEDOUT_TICKS.get() + 40;
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, t, 4, false, false));
        player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, t, 4, false, false));
        player.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, t, 4, false, false));
        player.addEffect(new MobEffectInstance(MobEffects.GLOWING, t, 0, false, false));
    }

    private static void tickDownedAndRevive(ServerLevel level, List<ServerPlayer> present) {
        double radius = AbyssConfig.REVIVE_RADIUS.get();
        int reviveTicks = AbyssConfig.REVIVE_TICKS.get();

        for (ServerPlayer downed : present) {
            RunState rs = downed.getData(ModAttachments.RUN_STATE);
            if (!rs.isDowned()) {
                continue;
            }

            ServerPlayer reviver = null;
            for (ServerPlayer other : present) {
                if (other == downed) {
                    continue;
                }
                if (!other.getData(ModAttachments.RUN_STATE).isDowned()
                        && other.distanceToSqr(downed) <= radius * radius) {
                    reviver = other;
                    break;
                }
            }

            if (reviver != null) {
                rs.setReviveProgress(rs.getReviveProgress() + 1);
                if (rs.getReviveProgress() >= reviveTicks) {
                    revivePlayer(level, downed, reviver);
                } else {
                    float pct = (float) rs.getReviveProgress() / reviveTicks * 100f;
                    actionBar(downed, "§eBeing revived... " + (int) pct + "%");
                    actionBar(reviver, "§eReviving " + downed.getGameProfile().getName() + "... " + (int) pct + "%");
                    downed.setData(ModAttachments.RUN_STATE, rs);
                }
            } else {
                rs.setReviveProgress(Math.max(0, rs.getReviveProgress() - 1));
                rs.setBleedoutTicksLeft(rs.getBleedoutTicksLeft() - 1);
                int secs = rs.getBleedoutTicksLeft() / 20;
                actionBar(downed, "§4DOWNED §7— bleeding out: " + secs + "s");
                downed.setData(ModAttachments.RUN_STATE, rs);
                if (rs.getBleedoutTicksLeft() <= 0) {
                    sendPlayerHome(level, downed, game.getRound(), false, false);
                }
            }
        }
    }

    private static void revivePlayer(ServerLevel level, ServerPlayer player, ServerPlayer reviver) {
        RunState rs = player.getData(ModAttachments.RUN_STATE);
        rs.setDowned(false);
        rs.setReviveProgress(0);
        rs.setBleedoutTicksLeft(0);
        player.setData(ModAttachments.RUN_STATE, rs);
        player.removeAllEffects();
        player.setHealth(player.getMaxHealth() * 0.5F);
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 60, 4, false, false));
        level.playSound(null, player.blockPosition(), ModSounds.PLAYER_REVIVED.get(), SoundSource.PLAYERS, 1.0F, 1.0F);
        actionBar(player, "§aRevived!");

        RunState reviverState = reviver.getData(ModAttachments.RUN_STATE);
        reviverState.addRevive();
        reviver.setData(ModAttachments.RUN_STATE, reviverState);
        actionBar(reviver, "§aRevived " + player.getGameProfile().getName() + "!");
    }

    // ------------------------------------------------------------------
    // Ending the run
    // ------------------------------------------------------------------

    private static void endGame(ServerLevel level, boolean victory) {
        game.setPhase(AbyssGame.Phase.ENDED);
        int round = game.getRound();
        List<ServerPlayer> present = participantPlayers(level);
        clearWaveMobs(level);
        for (ServerPlayer p : present) {
            sendPlayerHome(level, p, round, victory, true);
        }
        resetSession();
    }

    private static void sendPlayerHome(ServerLevel abyssLevel, ServerPlayer player, int round, boolean victory, boolean batched) {
        RunState rs = player.getData(ModAttachments.RUN_STATE);
        boolean ritual = game.isRitualComplete();

        MinecraftServer server = abyssLevel.getServer();
        ServerLevel homeLevel = resolveHome(server, rs);
        BlockPos returnPos = rs.getHomePortalPos() != null ? rs.getHomePortalPos() : homeLevel.getSharedSpawnPos();

        player.removeAllEffects();
        player.setHealth(player.getMaxHealth());
        player.getFoodData().setFoodLevel(20);
        player.changeDimension(AbyssTeleporter.toFixedHome(homeLevel, returnPos));

        ItemStack[] loot = RewardTable.rewardsFor(round, victory, ritual);
        // The Temple's own reward, and only the Temple's: the weapon its
        // builders fought with. Beating the horde hands you the answer to
        // armour, which is the fight that map is actually about.
        if (victory && game != null) {
            // Each map pays in its own stuff, and only for finishing it: the
            // Temple in altar stone, the Bridge in pieces of the Heart the
            // whole map exists to keep alive.
            if (game.getMap() == com.jrpetty.aztecabyss.worldgen.ArenaMap.TEMPLE) {
                // The blade itself, to everybody who stood the last round, and
                // the only way it exists. There is no recipe for it: clearing
                // the Temple is the recipe, and losing one means clearing the
                // Temple again.
                ItemStack[] withPrize = java.util.Arrays.copyOf(loot, loot.length + 1);
                withPrize[loot.length] = new ItemStack(
                        com.jrpetty.aztecabyss.registry.ModItems.OBSIDIAN_EDGE.get());
                loot = withPrize;
                player.displayClientMessage(net.minecraft.network.chat.Component.literal(
                        "§5✦ The Obsidian Edge. §7There is no other way to get one"
                                + " — §8look after it."), false);
            } else if (game.getMap() == com.jrpetty.aztecabyss.worldgen.ArenaMap.BRIDGE) {
                // Not an item. The Bridge's reward is a fact about the player,
                // so nothing can drop it, burn it, or take it back on death.
                com.jrpetty.aztecabyss.item.HeartCore.grant(player);
            }
        }
        spawnRewardChest(homeLevel, returnPos, loot);

        if (!victory) {
            rs.setCooldownUntil(System.currentTimeMillis() + AbyssConfig.cooldownMillis());
            rs.addDeath();
        }
        ModNetworking.sendCooldown(player, rs.getCooldownUntil()); // drive the on-screen countdown
        rs.recordRound(round);

        long now = System.currentTimeMillis();
        int survivalSeconds = rs.survivalSeconds(now);
        int killsThisRun = rs.getKillsThisRun();
        int revivesThisRun = rs.getRevivesThisRun();
        boolean multiplayer = game.isMultiplayerRun();
        int prevBest = rs.getBestRound();

        com.jrpetty.aztecabyss.data.AbyssStats.get(server).record(
                player.getUUID(), player.getGameProfile().getName(),
                round, survivalSeconds, rs.getTotalKills(), rs.getTotalRevives(), victory, multiplayer, game.getMap().ordinal());
        // Dying still counts. The board is how far you got, not whether you walked
        // away with it - a run that ended at round twenty-eight was a round
        // twenty-eight run.
        com.jrpetty.aztecabyss.data.Leaderboards.get(server).submit(
                game.getMap().name().toLowerCase(java.util.Locale.ROOT),
                com.jrpetty.aztecabyss.data.Leaderboards.Mode.ROUNDS,
                player.getUUID(), player.getGameProfile().getName(),
                round, survivalSeconds, Math.max(1, game.getParticipants().size()));
        com.jrpetty.aztecabyss.data.RunHistory.get(server).record(player.getUUID(),
                new com.jrpetty.aztecabyss.data.RunHistory.Run(
                        System.currentTimeMillis(),
                        game.getMap().name().toLowerCase(java.util.Locale.ROOT),
                        victory ? com.jrpetty.aztecabyss.data.RunHistory.EXTRACTED
                                : com.jrpetty.aztecabyss.data.RunHistory.FELL,
                        round, survivalSeconds, killsThisRun, revivesThisRun,
                        rs.getHeadshotsThisRun(),
                        Math.max(1, game.getParticipants().size())));
        com.jrpetty.aztecabyss.worldgen.MonumentBuilder.build(abyssLevel);

        // Death/victory recap screen data.
        ModNetworking.sendRecap(player, round, killsThisRun, revivesThisRun, survivalSeconds, prevBest,
                victory, multiplayer, false, rs.getHeadshotsThisRun(), rs.getTotalDeaths(), ritual, game.getMap());

        rs.clearRun();
        player.setData(ModAttachments.RUN_STATE, rs);

        game.removeParticipant(player.getUUID());
        cleanupBar(player);
        ModNetworking.sendState(player, false, 0);

        if (victory) {
            title(player, "§6§lTHE ABYSS IS SILENT", "§eRound " + round + " conquered. Claim your reward at home.");
        } else {
            player.displayClientMessage(Component.literal("§cYou fell on Round " + round
                    + ". Your reward is in the chest by your portal. The Abyss is sealed to you for "
                    + AbyssConfig.REENTRY_COOLDOWN_HOURS.get() + "h."), false);
        }

        if (!batched && game.getParticipants().isEmpty()) {
            resetSession();
        }
    }

    /** Voluntary retreat back through the arrival portal: home, no reward, no cooldown. */
    public static void abandonRun(ServerLevel abyssLevel, ServerPlayer player) {
        RunState rs = player.getData(ModAttachments.RUN_STATE);
        MinecraftServer server = abyssLevel.getServer();
        ServerLevel homeLevel = resolveHome(server, rs);
        BlockPos returnPos = rs.getHomePortalPos() != null ? rs.getHomePortalPos() : homeLevel.getSharedSpawnPos();

        player.removeAllEffects();
        player.changeDimension(AbyssTeleporter.toFixedHome(homeLevel, returnPos));
        rs.clearRun();
        player.setData(ModAttachments.RUN_STATE, rs);
        game.removeParticipant(player.getUUID());
        cleanupBar(player);
        ModNetworking.sendState(player, false, 0);
        player.displayClientMessage(Component.literal("§7You retreated from the Abyss empty-handed. No cooldown — try again whenever."), false);

        if (game.getParticipants().isEmpty()) {
            resetSession();
        }
    }

    /**
     * A participant logged out mid-run. We can't teleport an offline player, so
     * we bank what they're owed (reward round + cooldown) and settle it the next
     * time they log in via {@link #resolveOwedRewardOnLogin(ServerPlayer)}.
     */
    public static void onParticipantLoggedOut(ServerPlayer player) {
        if (!game.isParticipant(player.getUUID())) {
            return;
        }
        RunState rs = player.getData(ModAttachments.RUN_STATE);
        rs.setOwedRewardRound(Math.max(1, game.getRound()));
        rs.setCooldownUntil(System.currentTimeMillis() + AbyssConfig.cooldownMillis());
        rs.clearRun();
        player.setData(ModAttachments.RUN_STATE, rs);
        game.removeParticipant(player.getUUID());
        cleanupBar(player);
        if (game.getParticipants().isEmpty()) {
            resetSession();
        }
    }

    /** Settles a reward owed to a player who left mid-run, on their next login. */
    public static void resolveOwedRewardOnLogin(ServerPlayer player) {
        RunState rs = player.getData(ModAttachments.RUN_STATE);
        int round = rs.getOwedRewardRound();
        if (round <= 0) {
            return;
        }
        rs.setOwedRewardRound(0);
        rs.clearRun();
        player.setData(ModAttachments.RUN_STATE, rs);

        MinecraftServer server = player.getServer();
        if (server == null) {
            return;
        }
        ServerLevel homeLevel = resolveHome(server, rs);
        BlockPos returnPos = rs.getHomePortalPos() != null ? rs.getHomePortalPos() : homeLevel.getSharedSpawnPos();
        if (player.level().dimension().equals(AztecAbyssConstants.ABYSS_LEVEL_KEY)) {
            player.changeDimension(AbyssTeleporter.toFixedHome(homeLevel, returnPos));
        }

        spawnRewardChest(homeLevel, returnPos, RewardTable.rewardsFor(round, false, false));
        player.displayClientMessage(Component.literal("§cYou left the Abyss mid-run on Round " + round
                + ". Your reward is waiting by your portal."), false);
    }

    /** Marks the shared ritual complete and rewards everyone present with a hint. */
    public static void onRitualComplete(ServerLevel level) {
        if (game.isRitualComplete()) {
            return;
        }
        game.setRitualComplete(true);
        for (ServerPlayer p : participantPlayers(level)) {
            level.playSound(null, p.blockPosition(), ModSounds.RITUAL_COMPLETE.get(), SoundSource.HOSTILE, 1.0F, 1.0F);
            title(p, "§5§lTHE OFFERING IS ACCEPTED", "§dThe vault grinds open. What waits inside, none can say...");
        }
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    /**
     * Sends a player back to wherever their last trip in began - the portal
     * they came through, or the world spawn when nothing was recorded. The same
     * return every arena run already makes, for anything else that takes a
     * player into the Abyss and has to bring them out.
     */
    public static void returnHome(ServerPlayer player) {
        MinecraftServer server = player.getServer();
        if (server == null) {
            return;
        }
        RunState rs = player.getData(ModAttachments.RUN_STATE);
        ServerLevel homeLevel = resolveHome(server, rs);
        BlockPos returnPos = rs.getHomePortalPos() != null ? rs.getHomePortalPos() : homeLevel.getSharedSpawnPos();
        player.changeDimension(AbyssTeleporter.toFixedHome(homeLevel, returnPos));
    }

    private static ServerLevel resolveHome(MinecraftServer server, RunState rs) {
        if (rs.getHomeDimension() != null) {
            ServerLevel l = server.getLevel(net.minecraft.resources.ResourceKey.create(
                    net.minecraft.core.registries.Registries.DIMENSION, rs.getHomeDimension()));
            if (l != null) {
                return l;
            }
        }
        return server.overworld();
    }

    private static void clearWaveMobs(ServerLevel level) {
        net.minecraft.world.scores.Scoreboard sb = level.getScoreboard();
        level.getEntitiesOfClass(Mob.class,
                        game.getMap().bounds(),
                        m -> m.getPersistentData().getBoolean("aztecabyss_wave_mob"))
                .forEach(m -> {
                    // Drop specialists off their colour team so the scoreboard
                    // doesn't accumulate dead UUIDs run after run.
                    sb.removePlayerFromTeam(m.getStringUUID());
                    m.remove(Entity.RemovalReason.DISCARDED);
                });
        game.setAliveZombies(0);
    }

    /** Positions of active supply-cache chests, cleared out when a new session starts. */
    private static final List<BlockPos> CACHE_MARKERS = new ArrayList<>();

    /** Drops a randomised supply cache somewhere on the open arena floor, flare and all. */
    private static void spawnSupplyCache(ServerLevel level, int round) {
        BlockPos pos;
        if (game.getMap() == com.jrpetty.aztecabyss.worldgen.ArenaMap.BRIDGE) {
            // Lands on the island, near the fort, so it's grabbable between waves.
            double a = RNG.nextDouble() * Math.PI * 2.0;
            int rr = 6 + RNG.nextInt(8);
            pos = new BlockPos(
                    com.jrpetty.aztecabyss.worldgen.BridgeBuilder.CENTER_X + (int) Math.round(Math.cos(a) * rr),
                    com.jrpetty.aztecabyss.worldgen.BridgeBuilder.DECK_Y + 1,
                    com.jrpetty.aztecabyss.worldgen.BridgeBuilder.ISLAND_CENTER_Z + 10 + (int) Math.round(Math.sin(a) * rr));
        } else {
            double angle = RNG.nextDouble() * Math.PI * 2.0;
            int r = 28 + RNG.nextInt(18); // 28-45: clear of the temple base, well inside the arena
            pos = new BlockPos((int) Math.round(Math.cos(angle) * r),
                    AztecAbyssConstants.ARENA_FLOOR_Y + 1,
                    (int) Math.round(Math.sin(angle) * r));
        }
        SupplyCache.Result cache = SupplyCache.roll(round);
        level.setBlock(pos, Blocks.CHEST.defaultBlockState(), 3);
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof ChestBlockEntity chest) {
            int slot = 0;
            for (ItemStack stack : cache.loot()) {
                if (!stack.isEmpty() && slot < chest.getContainerSize()) {
                    chest.setItem(slot++, stack);
                }
            }
        }
        // A slim end-rod flare above the chest so it's findable, even through fog.
        for (int dy = 2; dy <= 4; dy++) {
            level.setBlock(pos.above(dy), Blocks.END_ROD.defaultBlockState(), 3);
        }
        CACHE_MARKERS.add(pos);

        // Measured from the map's own landmark. It was measured from the world
        // origin and always named the temple - so on the Bridge, two thousand
        // blocks east of the origin, every cache landed "to the east of the
        // temple", on a map with no temple in it.
        String dir = compass(game.getMap().landmark(), pos);
        String where = game.getMap().landmarkName();
        for (ServerPlayer p : participantPlayers(level)) {
            if (!Blessings.choosing(p)) {
                title(p, "§6§l✦ SUPPLY CACHE", cache.flavor()); // not behind the cards
            }
            p.displayClientMessage(Component.literal(
                    "§6✦ A supply cache thuds down to the §e" + dir + "§6 of " + where
                            + ". §7Grab it before the next wave."), false);
            level.playSound(null, p.blockPosition(), net.minecraft.sounds.SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.8F, 1.4F);
        }
    }

    /** Which way {@code to} lies from {@code from}, as one compass word. */
    private static String compass(BlockPos from, BlockPos to) {
        int dx = to.getX() - from.getX();
        int dz = to.getZ() - from.getZ();
        return Math.abs(dx) > Math.abs(dz) ? (dx > 0 ? "east" : "west") : (dz > 0 ? "south" : "north");
    }

    /** Removes leftover cache chests + flares from a prior run when a new session begins. */
    private static void clearSupplyCaches(ServerLevel level) {
        for (BlockPos p : CACHE_MARKERS) {
            if (level.getBlockState(p).is(Blocks.CHEST)) {
                level.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
            }
            for (int dy = 2; dy <= 4; dy++) {
                BlockPos m = p.above(dy);
                if (level.getBlockState(m).is(Blocks.END_ROD)) {
                    level.setBlock(m, Blocks.AIR.defaultBlockState(), 3);
                }
            }
        }
        CACHE_MARKERS.clear();
    }

    private static void spawnRewardChest(ServerLevel level, BlockPos near, ItemStack[] loot) {
        BlockPos chestPos = findChestSpot(level, near);
        level.setBlock(chestPos, Blocks.CHEST.defaultBlockState(), 3);
        BlockEntity be = level.getBlockEntity(chestPos);
        if (be instanceof ChestBlockEntity chest) {
            int slot = 0;
            for (ItemStack stack : loot) {
                if (!stack.isEmpty() && slot < chest.getContainerSize()) {
                    chest.setItem(slot++, stack);
                }
            }
        } else {
            for (ItemStack stack : loot) {
                if (!stack.isEmpty()) {
                    level.addFreshEntity(new ItemEntity(level, chestPos.getX() + 0.5, chestPos.getY() + 0.5, chestPos.getZ() + 0.5, stack));
                }
            }
        }
    }

    private static BlockPos findChestSpot(ServerLevel level, BlockPos near) {
        for (int r = 1; r <= 6; r++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    BlockPos ground = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, near.offset(dx, 0, dz));
                    if (level.getBlockState(ground).isAir() && level.getBlockState(ground.below()).isSolid()) {
                        return ground;
                    }
                }
            }
        }
        return near.above();
    }

    /** Pushes the live HUD figures (round, enemies left, squad headcount, kills) to each player. */
    private static void broadcastHud(ServerLevel level) {
        List<ServerPlayer> present = participantPlayers(level);
        if (present.isEmpty()) {
            return;
        }
        int total = present.size();
        int up = 0;
        for (ServerPlayer p : present) {
            if (!p.getData(ModAttachments.RUN_STATE).isDowned()) {
                up++;
            }
        }
        // On a boss round the counter shows the summoned adds still alive; otherwise
        // it's the wave remaining to clear.
        int enemies = game.isBossRound()
                ? game.getAliveZombies()
                : Math.max(0, game.getKillsNeededThisRound() - game.getKillsThisRound());
        for (ServerPlayer p : present) {
            int myKills = p.getData(ModAttachments.RUN_STATE).getKillsThisRun();

            // Only push the HUD when something a player can actually see changed;
            // this used to fire twice a second per player regardless. Rolled as a
            // multiplicative hash rather than hand-placed decimal offsets, which
            // overlap as soon as a field outgrows its slot.
            long stamp = game.getRound();
            stamp = stamp * 8191L + enemies;
            stamp = stamp * 8191L + up;
            stamp = stamp * 8191L + total;
            stamp = stamp * 8191L + myKills;
            stamp = stamp * 32L + game.getOmen().ordinal() * 2L + (game.isBossActive() ? 1L : 0L);
            Long last = LAST_HUD_STAMP.get(p.getUUID());
            if (last == null || last != stamp) {
                LAST_HUD_STAMP.put(p.getUUID(), stamp);
                ModNetworking.sendHud(p, game.getRound(), game.isFogRound(), enemies, up, total, myKills,
                        game.getMap(), game.isBossRound() && game.isBossActive(), game.getOmen());
            }

            // Squad panel only matters in co-op - skip the whole build solo.
            if (total <= 1) {
                continue;
            }
            List<com.jrpetty.aztecabyss.network.TeammateInfo> mates = new ArrayList<>();
            for (ServerPlayer o : present) {
                if (o == p) {
                    continue;
                }
                int hp = (int) Math.ceil(o.getHealth() / Math.max(1.0F, o.getMaxHealth()) * 100.0);
                hp = Math.max(0, Math.min(100, hp));
                mates.add(new com.jrpetty.aztecabyss.network.TeammateInfo(
                        o.getGameProfile().getName(), hp, o.getData(ModAttachments.RUN_STATE).isDowned(),
                        o.getBlockX(), o.getBlockY(), o.getBlockZ()));
            }
            ModNetworking.sendSquad(p, mates);
        }
    }

    /** Last HUD payload fingerprint per player, so unchanged frames aren't resent. */
    private static final Map<UUID, Long> LAST_HUD_STAMP = new HashMap<>();

    /** Last boss-bar title per player, for the same reason. */
    private static final Map<UUID, String> LAST_BAR_TITLE = new HashMap<>();

    /** A player pinged a spot: flash a marker there and call it out to the squad. */
    public static void onPing(ServerPlayer player, BlockPos target) {
        if (!game.isParticipant(player.getUUID()) || !(player.level() instanceof ServerLevel level)) {
            return;
        }
        double tx = target.getX() + 0.5;
        double ty = target.getY();
        double tz = target.getZ() + 0.5;
        for (int dy = 0; dy < 8; dy++) {
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER, tx, ty + dy, tz, 2, 0.15, 0.2, 0.15, 0.0);
        }
        level.sendParticles(ParticleTypes.END_ROD, tx, ty + 0.5, tz, 8, 0.3, 0.3, 0.3, 0.0);
        String who = player.getGameProfile().getName();
        for (ServerPlayer p : participantPlayers(level)) {
            p.displayClientMessage(Component.literal("§b⚑ " + who + " pinged a location."), true);
            level.playSound(null, p.blockPosition(), ModSounds.RITUAL_PROGRESS.get(), SoundSource.PLAYERS, 0.7F, 1.6F);
        }
    }

    private static List<ServerPlayer> participantPlayers(ServerLevel level) {
        List<ServerPlayer> out = new ArrayList<>();
        for (UUID id : game.getParticipants()) {
            ServerPlayer p = level.getServer().getPlayerList().getPlayer(id);
            if (p != null && p.level() == level) {
                out.add(p);
            }
        }
        return out;
    }

    /** The closest standing hunter to a point - wave mobs always hunt the nearest. */
    private static ServerPlayer nearestTarget(List<ServerPlayer> present, BlockPos from) {
        ServerPlayer best = null;
        double bestDist = Double.MAX_VALUE;
        for (ServerPlayer p : present) {
            if (p.getData(ModAttachments.RUN_STATE).isDowned()) {
                continue;
            }
            double d = p.distanceToSqr(from.getX() + 0.5, from.getY(), from.getZ() + 0.5);
            if (d < bestDist) {
                bestDist = d;
                best = p;
            }
        }
        return best != null ? best : pickTarget(present);
    }

    /** Ticks in the arena before a wave mob is assumed stuck and pulled back to a gate. */
    private static final long STUCK_TICKS = 3600L; // 3 minutes

    /**
     * Sweeps the arena for wave mobs that have been alive too long - usually
     * stuck on geometry or pathing nowhere - and teleports them back to a gate
     * with a fresh target, so a wave can never stall on a glitched straggler.
     */
    private static void repatriateStuckMobs(ServerLevel level, List<ServerPlayer> present, List<Mob> mobs) {
        long now = level.getGameTime();
        BlockPos[] gates = game.getMap().gates();
        for (Mob mob : mobs) {
            if (mob.getPersistentData().getBoolean("aztecabyss_boss")) {
                continue;
            }
            long since = now - mob.getPersistentData().getLong("aztecabyss_gate_tick");
            if (since < STUCK_TICKS) {
                continue;
            }
            BlockPos gate = gates[RNG.nextInt(gates.length)];
            mob.teleportTo(gate.getX() + 0.5, gate.getY(), gate.getZ() + 0.5);
            mob.getPersistentData().putLong("aztecabyss_gate_tick", now);
            ServerPlayer target = nearestTarget(present, gate);
            if (target != null) {
                mob.setTarget(target);
            }
            level.sendParticles(ParticleTypes.PORTAL,
                    gate.getX() + 0.5, gate.getY() + 1.0, gate.getZ() + 0.5, 10, 0.4, 0.7, 0.4, 0.05);
        }
    }

    /** How close a hunter has to be to pull the horde's attention off the objective. */
    private static final double AGGRO_RADIUS = 7.0;
    /** How long a mob stays fixated on whoever hurt it. */
    private static final long PROVOKE_TICKS = 200L;

    /**
     * Drives horde intent. On maps with something to defend the mobs march on the
     * objective by default; a hunter who stands in the way (or who has recently
     * hit them) pulls them off it. On maps with no objective they simply hunt the
     * nearest hunter as before.
     */
    private static void retargetWaveMobs(ServerLevel level, List<ServerPlayer> present, List<Mob> mobs) {
        BlockPos objective = game.hasLiveObjective() ? game.getMap().objective() : null;
        long now = level.getGameTime();

        for (Mob mob : mobs) {
            // Quieter groaning. Vanilla has every zombie moan on its own
            // eight-second clock, and thirty of them is a wall of noise that
            // never stops. Caught just after each mob's ambient timer resets
            // (it climbs from -80, and this sweep runs every 40 ticks, so the
            // window cannot be missed) and pushed far lower, each mob calls
            // out roughly a quarter as often - the horde still sounds like a
            // horde, without being a car alarm. Hurt, death and attack sounds
            // are untouched; only the idle chorus is thinned.
            if (mob.ambientSoundTime >= -80 && mob.ambientSoundTime < -40) {
                mob.ambientSoundTime = -400 - mob.getRandom().nextInt(400);
            }

            // Envenomed and blind: it has lost whoever stung it and this sweep
            // is not going to hand them back.
            if (com.jrpetty.aztecabyss.maze.MazeVenom.blinded(mob)) {
                mob.setTarget(null);
                continue;
            }

            specialistApproachCue(level, mob, present);

            // Breakers are single-minded: no aggro, no provoking, no distractions.
            // The only way to stop one is to put it down.
            if (objective != null
                    && mob.getPersistentData().getInt("aztecabyss_role") == ROLE_BREAKER) {
                mob.setTarget(null);
                mob.getNavigation().moveTo(objective.getX() + 0.5, objective.getY(), objective.getZ() + 0.5, BREAKER_STRIDE);
                continue;
            }

            // Still fixated on whoever last hurt it?
            long provokedUntil = mob.getPersistentData().getLong("aztecabyss_provoked_until");
            net.minecraft.world.entity.LivingEntity current = mob.getTarget();
            if (now < provokedUntil && current instanceof ServerPlayer p && p.isAlive()
                    && !p.getData(ModAttachments.RUN_STATE).isDowned()) {
                continue;
            }

            // A hunter standing in its path takes priority over the objective.
            ServerPlayer blocking = nearestTargetWithin(present, mob.blockPosition(), AGGRO_RADIUS);
            if (blocking != null) {
                mob.setTarget(blocking);
                continue;
            }

            if (objective == null) {
                if (current == null || !current.isAlive()) {
                    ServerPlayer target = nearestTarget(present, mob.blockPosition());
                    if (target != null) {
                        mob.setTarget(target);
                    }
                }
                continue;
            }

            // Otherwise: march on the thing they came here to break.
            mob.setTarget(null);
            if (mob.getNavigation().isDone() || now % 40L == 0L) {
                mob.getNavigation().moveTo(objective.getX() + 0.5, objective.getY(), objective.getZ() + 0.5, 1.0);
            }
        }
    }

    /**
     * A sparse "something is coming" cue for the two specialists, ridden off the
     * existing 2-second retarget sweep so it costs nothing extra.
     *
     * Deliberately restrained: it only fires while the thing is still at range
     * (so it's a warning, not a nag once it's on top of you), it's randomised so
     * it never turns metronomic, and it's carried at a volume that reaches down
     * the bridge without being shrill. Breakers keen; Sappers toll.
     */
    private static void specialistApproachCue(ServerLevel level, Mob mob, List<ServerPlayer> present) {
        int role = mob.getPersistentData().getInt("aztecabyss_role");
        if (role == ROLE_NORMAL || present.isEmpty()) {
            return;
        }
        // Roughly every other sweep, so ~4s apart rather than a constant drone.
        if (RNG.nextInt(2) != 0) {
            return;
        }
        // Only while it's still approaching - once it's among you, you can see it.
        ServerPlayer nearest = nearestTarget(present, mob.blockPosition());
        if (nearest == null || nearest.distanceToSqr(mob) < 14.0 * 14.0) {
            return;
        }
        if (role == ROLE_BREAKER) {
            // Thin, high keen - urgent without being harsh.
            level.playSound(null, mob.blockPosition(), net.minecraft.sounds.SoundEvents.RAVAGER_ROAR,
                    SoundSource.HOSTILE, 1.4F, 1.9F);
        } else {
            // Deep, slow toll of something heavy and armoured.
            level.playSound(null, mob.blockPosition(), net.minecraft.sounds.SoundEvents.ANVIL_LAND,
                    SoundSource.HOSTILE, 1.6F, 0.45F);
        }
    }

    /** Nearest standing hunter within a radius, or null. */
    private static ServerPlayer nearestTargetWithin(List<ServerPlayer> present, BlockPos from, double radius) {
        ServerPlayer best = null;
        double bestDist = radius * radius;
        for (ServerPlayer p : present) {
            if (p.getData(ModAttachments.RUN_STATE).isDowned()) {
                continue;
            }
            double d = p.distanceToSqr(from.getX() + 0.5, from.getY(), from.getZ() + 0.5);
            if (d <= bestDist) {
                bestDist = d;
                best = p;
            }
        }
        return best;
    }

    /** A player hit a wave mob: it turns on them for a while. Breakers never care. */
    public static void provokeMob(Mob mob, ServerPlayer by, long gameTime) {
        if (mob.getPersistentData().getInt("aztecabyss_role") == ROLE_BREAKER) {
            return;
        }
        mob.getPersistentData().putLong("aztecabyss_provoked_until", gameTime + PROVOKE_TICKS);
        mob.setTarget(by);
    }

    /** How often the objective is sampled, in ticks. */
    private static final int OBJECTIVE_INTERVAL = 10;

    /** Fraction of the Heart's total health restored per diamond. */
    private static final float REPAIR_FRACTION_PER_DIAMOND = 0.08f;

    /** Fraction of the Heart's total health knitted back each between-round tick. */
    private static final float REGEN_FRACTION_PER_TICK = 0.01f;

    /**
     * Feeds a diamond to the Heart to mend it. Deliberately costs the one thing
     * players actually want to walk away with, so patching the Heart is a real
     * decision: spend your diamonds now, or keep them and hope the wall holds.
     *
     * @return true if a diamond was consumed
     */
    public static boolean repairObjective(ServerLevel level, ServerPlayer player) {
        if (!game.hasLiveObjective() || !game.isParticipant(player.getUUID())) {
            return false;
        }
        if (game.getObjectiveHealth() >= AbyssGame.OBJECTIVE_MAX_HEALTH) {
            actionBar(player, "§7The Heart is already whole.");
            return false;
        }
        game.setObjectiveHealth(game.getObjectiveHealth()
                + AbyssGame.OBJECTIVE_MAX_HEALTH * REPAIR_FRACTION_PER_DIAMOND);

        BlockPos heart = game.getMap().objective();
        level.sendParticles(ParticleTypes.HAPPY_VILLAGER,
                heart.getX() + 0.5, heart.getY() + 0.8, heart.getZ() + 0.5, 14, 0.5, 0.5, 0.5, 0.05);
        level.playSound(null, heart, net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_CHIME,
                SoundSource.PLAYERS, 0.9F, 1.2F);

        int pct = (int) (game.objectiveFraction() * 100);
        for (ServerPlayer p : participantPlayers(level)) {
            p.displayClientMessage(Component.literal(
                    "§b❤ " + player.getGameProfile().getName() + " mends the Heart §7— now " + pct + "%"), true);
        }
        updateHeartBars();
        return true;
    }

    /**
     * Tells everyone the Heart is being hit, and - crucially on a map 135 blocks
     * long - which way to run. Players already standing on it just get the alert.
     */
    private static void warnHeartUnderAttack(List<ServerPlayer> present, BlockPos heart) {
        for (ServerPlayer p : present) {
            double dx = (heart.getX() + 0.5) - p.getX();
            double dz = (heart.getZ() + 0.5) - p.getZ();
            int dist = (int) Math.sqrt(dx * dx + dz * dz);
            if (dist <= 6) {
                actionBar(p, "§4⚠ THE HEART IS UNDER ATTACK!");
                continue;
            }
            String dir = Math.abs(dx) > Math.abs(dz)
                    ? (dx > 0 ? "EAST" : "WEST")
                    : (dz > 0 ? "SOUTH" : "NORTH");
            actionBar(p, "§4⚠ THE HEART IS UNDER ATTACK §7— §c" + dist + "m " + dir);
        }
    }

    /**
     * Mobs crowding the objective chew through it. Damage scales with how many
     * are on it, so letting the horde reach the Heart is visibly punishing.
     */
    private static void tickObjective(ServerLevel level, List<ServerPlayer> present) {
        BlockPos heart = game.getMap().objective();
        if (heart == null) {
            return;
        }
        if (game.getObjectiveHealth() <= 0.0f) {
            return;
        }

        // Sampled every 10 ticks rather than every tick - a full entity sweep per
        // tick was the single most expensive thing the mode did. Damage is scaled
        // by the interval so the felt rate is unchanged.
        long now = level.getGameTime();
        if (now % OBJECTIVE_INTERVAL == 0L) {
            double reach = 3.0;
            net.minecraft.world.phys.AABB near = new net.minecraft.world.phys.AABB(heart).inflate(reach);
            List<Mob> onIt = level.getEntitiesOfClass(Mob.class, near,
                    m -> m.getPersistentData().getBoolean("aztecabyss_wave_mob"));

            if (!onIt.isEmpty()) {
                // Sappers hit five times as hard as rank-and-file, breakers twice.
                float dmg = 0.0f;
                for (Mob m : onIt) {
                    dmg += roleHeartDamage(m.getPersistentData().getInt("aztecabyss_role"));
                }
                game.setObjectiveHealth(game.getObjectiveHealth() - dmg * OBJECTIVE_INTERVAL);
                level.sendParticles(ParticleTypes.CRIT,
                        heart.getX() + 0.5, heart.getY() + 0.5, heart.getZ() + 0.5, 6, 0.4, 0.4, 0.4, 0.1);
                if (now % 20L == 0L) {
                    level.playSound(null, heart, net.minecraft.sounds.SoundEvents.ANVIL_LAND,
                            SoundSource.HOSTILE, 0.6F, 0.6F);
                    warnHeartUnderAttack(present, heart);
                }
            } else if (now % 60L == 0L && game.getPhase() == AbyssGame.Phase.BETWEEN_ROUNDS) {
                // Slowly knits itself back together during the breather. Kept as a
                // fraction of the pool so retuning the Heart's health never silently
                // changes how much of it the breather hands back.
                game.setObjectiveHealth(game.getObjectiveHealth()
                        + AbyssGame.OBJECTIVE_MAX_HEALTH * REGEN_FRACTION_PER_TICK);
            }
        }

        // Ambient glow so it always reads as the thing to protect.
        if (now % 10L == 0L) {
            level.sendParticles(ParticleTypes.END_ROD,
                    heart.getX() + 0.5, heart.getY() + 0.9, heart.getZ() + 0.5, 2, 0.25, 0.25, 0.25, 0.01);
        }

        if (game.getObjectiveHealth() <= 0.0f) {
            for (ServerPlayer p : present) {
                title(p, "§4§lTHE HEART HAS FALLEN", "§cThe hold is broken.");
                level.playSound(null, heart, net.minecraft.sounds.SoundEvents.GENERIC_EXPLODE.value(),
                        SoundSource.HOSTILE, 1.4F, 0.5F);
            }
            level.sendParticles(ParticleTypes.EXPLOSION_EMITTER,
                    heart.getX() + 0.5, heart.getY() + 0.5, heart.getZ() + 0.5, 1, 0, 0, 0, 0);
            endGame(level, false);
        }
    }

    /** Per-player health bar for the objective, shown under the round bar. */
    private static final Map<UUID, ServerBossEvent> HEART_BARS = new HashMap<>();

    private static void setupHeartBar(ServerPlayer player) {
        if (game.getMap().objective() == null) {
            return;
        }
        ServerBossEvent bar = new ServerBossEvent(Component.literal("§b❤ The Heart"),
                BossEvent.BossBarColor.BLUE, BossEvent.BossBarOverlay.PROGRESS);
        bar.setProgress(game.objectiveFraction());
        bar.addPlayer(player);
        HEART_BARS.put(player.getUUID(), bar);
    }

    private static void updateHeartBars() {
        if (HEART_BARS.isEmpty()) {
            return;
        }
        float frac = game.objectiveFraction();
        for (ServerBossEvent bar : HEART_BARS.values()) {
            bar.setProgress(Math.max(0.0f, Math.min(1.0f, frac)));
            bar.setColor(frac > 0.5f ? BossEvent.BossBarColor.BLUE
                    : frac > 0.25f ? BossEvent.BossBarColor.YELLOW : BossEvent.BossBarColor.RED);
        }
    }

    private static ServerPlayer pickTarget(List<ServerPlayer> present) {
        List<ServerPlayer> up = new ArrayList<>();
        for (ServerPlayer p : present) {
            if (!p.getData(ModAttachments.RUN_STATE).isDowned()) {
                up.add(p);
            }
        }
        if (up.isEmpty()) {
            return present.isEmpty() ? null : present.get(0);
        }
        return up.get(RNG.nextInt(up.size()));
    }

    private static void setupBossBar(ServerPlayer player) {
        ServerBossEvent bar = new ServerBossEvent(Component.literal("The Aztec Abyss"),
                BossEvent.BossBarColor.WHITE, BossEvent.BossBarOverlay.PROGRESS);
        bar.setProgress(0.0F);
        bar.addPlayer(player);
        BOSS_BARS.put(player.getUUID(), bar);
    }

    /** Refreshes every round bar's fill: the wave's progress, or the boss's health. */
    private static void updateBossBars(ServerLevel level) {
        float progress;
        if (game.isBossRound() && game.isBossActive()) {
            // During a boss round the bar tracks the Warden's remaining health.
            progress = Math.max(0.0F, Math.min(1.0F, game.getBossHealthFraction()));
        } else {
            if (game.getKillsNeededThisRound() <= 0) {
                return;
            }
            progress = Math.max(0.0F, Math.min(1.0F, (float) game.getKillsThisRound() / game.getKillsNeededThisRound()));
        }
        for (ServerBossEvent bar : BOSS_BARS.values()) {
            bar.setProgress(progress);
        }
    }

    /**
     * Somebody left the dimension by a route the run did not arrange.
     *
     * <p>Every planned exit - extraction, death, victory, being sent home -
     * tears the round bar down and tells the client the run is over. A player
     * who leaves any other way (a portal, a teleport, an operator) kept both:
     * a boss bar reading "Round 7 | 340 pts" pinned to the top of the
     * overworld, driven by a run they were no longer in. This is the catch-all
     * off the dimension-change event; it clears the screen and nothing else,
     * so a participant who walks back in is re-barred by the entry path.
     */
    public static void onLeftDimension(ServerPlayer player) {
        cleanupBar(player);
        LAST_BAR_TITLE.remove(player.getUUID());
        ModNetworking.sendState(player, false, 0);
    }

    private static void cleanupBar(ServerPlayer player) {
        // Every way out of a run comes through here, planned or not, so it is
        // also where the gods take back what they lent.
        Blessings.clear(player);
        ServerBossEvent bar = BOSS_BARS.remove(player.getUUID());
        if (bar != null) {
            bar.removeAllPlayers();
        }
        ServerBossEvent heart = HEART_BARS.remove(player.getUUID());
        if (heart != null) {
            heart.removeAllPlayers();
        }
    }

    /** Where head-count growth gives way to the horde simply getting worse. */
    private static final int SOFTEN_AFTER = 20;

    /**
     * Wave size. Grows flat-out to round 20, then deliberately slows.
     *
     * <p>Past that point the difficulty has to come from what each mob is, not
     * how many there are: a linearly-growing count turns round 50 into ten
     * minutes of mopping up, and pins the concurrency ceiling for all of it.
     */
    private static int totalZombies(int round) {
        int per = AbyssConfig.ZOMBIES_PER_ROUND.get();
        int base = AbyssConfig.BASE_ZOMBIES.get() + Math.min(round, SOFTEN_AFTER) * per;
        if (round > SOFTEN_AFTER) {
            base += (int) Math.round((round - SOFTEN_AFTER) * per * 0.35);
        }
        return (int) Math.round(base * AbyssConfig.ROUND_SIZE_MULTIPLIER.get());
    }

    /**
     * Total wave for a round given the lobby size. Party scaling compounds:
     * each additional player multiplies the wave by {@code perPlayerScaling}
     * (default 1.6 = +60% per head), so a full lobby faces a genuinely
     * overwhelming horde. Solo is unaffected (exponent 0).
     */
    private static int waveSize(int round, int players) {
        double partyMult = Math.pow(AbyssConfig.PER_PLAYER_SCALING.get(), players - 1);
        return (int) Math.round(totalZombies(round) * partyMult);
    }

    /**
     * The horde presses in audibly: the more zombies are alive relative to the
     * concurrency ceiling, the more often and louder the growls swell - so a
     * near-max wave sounds genuinely overwhelming.
     */
    private static void hordeAmbience(ServerLevel level, List<ServerPlayer> present) {
        int alive = game.getAliveZombies();
        if (alive <= 0) {
            return;
        }
        int cap = Math.max(1, AbyssConfig.MAX_CONCURRENT_ALIVE.get());
        float density = Math.min(1.0f, (float) alive / cap);
        int interval = Math.max(8, (int) (40 - density * 28));
        if (level.getGameTime() % interval != 0) {
            return;
        }
        float volume = 0.4f + density * 0.9f;
        for (ServerPlayer p : present) {
            level.playSound(null, p.blockPosition(), net.minecraft.sounds.SoundEvents.ZOMBIE_AMBIENT,
                    SoundSource.HOSTILE, volume, 0.5F + RNG.nextFloat() * 0.3F);
            if (density > 0.6f && RNG.nextInt(3) == 0) {
                level.playSound(null, p.blockPosition(), ModSounds.AMBIENT_DREAD.get(),
                        SoundSource.HOSTILE, density * 0.6f, 0.5F);
            }
        }
    }

    private static void title(ServerPlayer player, String title, String subtitle) {
        titleCard(player, Component.literal(title), Component.literal(subtitle));
    }

    private static void titleCard(ServerPlayer player, Component title, Component subtitle) {
        player.connection.send(new ClientboundSetTitleTextPacket(title));
        player.connection.send(new ClientboundSetSubtitleTextPacket(subtitle));
    }

    private static void actionBar(ServerPlayer player, String text) {
        player.connection.send(new ClientboundSetActionBarTextPacket(Component.literal(text)));
    }
}

package com.cartoonhero;

import com.cartoonhero.network.HeroEnergyPayload;
import com.cartoonhero.network.HeroStatusPayload;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The rules of being a hero: transforming, the three moves, and what they do
 * to the world.
 * <p>
 * Minecraft movement is client-authoritative, so each move runs twice. The
 * client predicts it ({@link #predictMove}) and applies the velocity at once;
 * it then asks the server ({@link #handleRequest}), which re-validates against
 * the same {@link #canActivate} rules, spends the energy for real, applies
 * damage and plays the effects everyone else sees.
 */
public final class HeroAbilities {
    /** Translation key of the dash key binding; the tooltip and hint show whatever key it is bound to. */
    public static final String DASH_KEY_NAME = "key.cartoonhero.dash";
    public static final int DASH_TICKS = 5;
    static final int DASH_COOLDOWN_TICKS = 12;
    /** A ground pound needs this much air below the hero; any lower and sneaking is just sneaking. */
    public static final double POUND_MIN_HEIGHT = 2.0;
    /** The client hangs in the air this long before slamming down: the cartoon wind-up. */
    public static final int POUND_HANG_TICKS = 4;
    private static final int POUND_TIMEOUT_TICKS = 100;
    /** A pound started this far up hits twice as hard; it scales linearly up to there. */
    private static final double POUND_FULL_POWER_DROP = 20.0;
    private static final double DASH_REACH = 0.6;
    private static final int REGEN_SECONDS = 5;
    /**
     * One move is taught per transformation, for the first three: a single short
     * line fits the action bar at any GUI scale, where all three at once would not.
     * Each pairs a hint with the key binding it names.
     */
    private static final String[][] HINTS = {
            {"double_jump", "key.jump"},
            {"dash", DASH_KEY_NAME},
            {"ground_pound", "key.sneak"},
    };
    private static final int SYNC_INTERVAL_TICKS = 20;

    public enum Attempt { STARTED, NOT_ENOUGH_ENERGY, NOT_ALLOWED }

    private HeroAbilities() {
    }

    public static HeroData data(Player player) {
        return player.getData(ModAttachments.HERO);
    }

    public static boolean isHero(Player player) {
        return player.hasEffect(ModEffects.HERO_MODE);
    }

    public static float regenPerTick() {
        return (float) (HeroConfig.ENERGY_REGEN_PER_SECOND.getAsDouble() / 20.0);
    }

    // ---- rules shared by client prediction and server validation ------------

    /** Situations where cartoon physics would fight vanilla movement: swimming, climbing, gliding, riding, flying. */
    public static boolean isFreeToMove(Player player) {
        return player.isAlive() && !player.isSpectator() && !player.isPassenger() && !player.isFallFlying()
                && !player.getAbilities().flying && !player.isInWater() && !player.isInLava()
                && !player.onClimbable() && !player.isSleeping();
    }

    public static boolean canActivate(Player player, HeroAbility ability) {
        HeroData data = data(player);
        if (!isHero(player) || !isFreeToMove(player) || data.isPounding()) {
            return false;
        }
        return switch (ability) {
            case DOUBLE_JUMP -> !player.onGround() && !data.airJumpUsed();
            case DASH -> data.dashCooldown() == 0;
            case GROUND_POUND -> !player.onGround();
        };
    }

    /** The bookkeeping half of a move, identical on both sides. Callers have validated and paid. */
    private static void beginMove(Player player, HeroData data, HeroAbility ability) {
        switch (ability) {
            case DOUBLE_JUMP -> data.useAirJump();
            case DASH -> data.startDash(player.position());
            case GROUND_POUND -> data.startPound(player.getY());
        }
    }

    // ---- client-side prediction ------------------------------------------------

    /** Client: validate and pay for a move locally so it fires with zero latency. */
    public static Attempt predictMove(Player player, HeroAbility ability) {
        if (!canActivate(player, ability)) {
            return Attempt.NOT_ALLOWED;
        }
        HeroData data = data(player);
        if (!data.trySpend(ability.cost())) {
            return Attempt.NOT_ENOUGH_ENERGY;
        }
        beginMove(player, data, ability);
        return Attempt.STARTED;
    }

    /** Client: the sequence number to tag the next move request with. */
    public static int nextSequence(Player player) {
        return data(player).nextSeq();
    }

    /** Client: advance the local prediction one tick. Returns true on the tick a ground pound lands. */
    public static boolean clientTick(Player player) {
        HeroData data = data(player);
        data.tick(regenPerTick());
        if (player.onGround()) {
            data.land();
        }
        if (data.isPounding() && (player.onGround() || !isFreeToMove(player))) {
            data.stopPound(player.onGround());
            return player.onGround();
        }
        return false;
    }

    /**
     * Client: adopt the server's energy reading, unless it predates a move the
     * client has already predicted (it would briefly refund that move's cost).
     */
    public static void acceptSync(Player player, float energy, int regenDelay, int ackSeq) {
        HeroData data = data(player);
        if (ackSeq >= data.lastSeq()) {
            data.setEnergy(energy);
            data.setRegenDelay(regenDelay);
        }
    }

    // ---- server ----------------------------------------------------------------

    /** Server: a client asked to perform a move. */
    public static void handleRequest(Player player, HeroAbility ability, int seq) {
        data(player).acknowledge(seq);
        activate(player, ability);
        // Always answer: it acknowledges the sequence number and corrects any misprediction.
        sync(player);
    }

    /** Server: validate, pay for and perform a move. Returns whether it happened. */
    public static boolean activate(Player player, HeroAbility ability) {
        if (!(player.level() instanceof ServerLevel level)) {
            return false;
        }
        HeroData data = data(player);
        if (!canActivate(player, ability) || !data.trySpend(ability.cost())) {
            return false;
        }
        beginMove(player, data, ability);
        switch (ability) {
            case DOUBLE_JUMP -> {
                // Upward motion never reduces fall distance in vanilla, so without this the
                // height fallen before the jump would still count against the landing.
                player.resetFallDistance();
                HeroFx.doubleJump(level, player);
            }
            case DASH -> {
                player.resetFallDistance();
                HeroFx.dash(level, player);
            }
            case GROUND_POUND -> HeroFx.poundStart(level, player);
        }
        // A pound is awarded when it lands, together with how many enemies it flattened.
        if (ability != HeroAbility.GROUND_POUND) {
            award(player, HeroMoveTrigger.Move.of(ability), 0);
        }
        return true;
    }

    /** Server: the Hero Emblem was used. */
    public static void transform(Player player, Item emblem) {
        if (!(player.level() instanceof ServerLevel level)) {
            return;
        }
        player.addEffect(new MobEffectInstance(ModEffects.HERO_MODE, HeroConfig.HERO_MODE_SECONDS.getAsInt() * 20, 0, false, true, true));
        player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, REGEN_SECONDS * 20, 0));
        player.getCooldowns().addCooldown(emblem, HeroConfig.COOLDOWN_SECONDS.getAsInt() * 20);

        HeroData data = data(player);
        data.setEnergy(HeroData.MAX_ENERGY);
        data.setRegenDelay(0);
        HeroFx.transform(level, player);
        if (data.hintsShown() < HINTS.length) {
            player.displayClientMessage(hint(data.hintsShown()), true);
            data.countHint();
        }
        award(player, HeroMoveTrigger.Move.TRANSFORM, 0);
        sync(player);
    }

    /** Server: once per player tick. */
    public static void serverTick(Player player) {
        if (!(player.level() instanceof ServerLevel level)) {
            return;
        }
        HeroData data = data(player);
        boolean hero = isHero(player);
        if (hero != data.wasHeroMode()) {
            data.setWasHeroMode(hero);
            if (!hero) {
                data.endMoves();
                if (player.isAlive()) {
                    HeroFx.powerDown(level, player);
                }
            }
            broadcastStatus(player, hero);
        }
        if (player.onGround()) {
            data.land();
        }
        if (data.isPounding()) {
            tickPound(level, player, data);
        }
        if (data.isDashing()) {
            tickDash(level, player, data);
        }
        data.tick(regenPerTick());
        // The client predicts regen itself; a periodic reading just corrects drift.
        if (data.needsSync() && (player.tickCount % SYNC_INTERVAL_TICKS == 0 || data.energy() >= HeroData.MAX_ENERGY)) {
            sync(player);
        }
    }

    /**
     * Server: a ground pound never causes fall damage; the landing becomes the shockwave
     * instead. The protection briefly outlives the pound because the server simulates
     * player physics in its own tick and can notice the landing (ending the pound) a tick
     * before the client's landing packet, which is what carries the fall-damage check.
     */
    public static boolean absorbsFall(Player player) {
        return data(player).landingIsSafe();
    }

    private static void tickPound(ServerLevel level, Player player, HeroData data) {
        if (player.onGround()) {
            double drop = Math.max(0.0, data.poundStartY() - player.getY());
            data.stopPound(true);
            int hits = shockwave(player, player.position(), drop, hitPlayersAllowed(player));
            award(player, HeroMoveTrigger.Move.GROUND_POUND, hits);
        } else if (!isFreeToMove(player) || data.poundTicks() > POUND_TIMEOUT_TICKS) {
            // Splashed into water, grabbed a ladder, or the client never reported landing.
            data.stopPound(false);
        } else {
            HeroFx.poundTrail(level, player);
        }
    }

    private static void tickDash(ServerLevel level, Player player, HeroData data) {
        Vec3 now = player.position();
        Vec3 travelled = now.subtract(data.dashLastPos());
        Vec3 direction = horizontal(travelled).normalize();
        if (direction.lengthSqr() < 1.0E-4) {
            // The request can arrive before the first dash movement does.
            direction = horizontal(player.getLookAngle()).normalize();
        }
        // Sweep the whole path since last tick so a fast dash can't skip over a mob.
        AABB swept = player.getBoundingBox().expandTowards(travelled.scale(-1.0)).inflate(DASH_REACH);
        boolean hitPlayers = hitPlayersAllowed(player);
        DamageSource source = player.damageSources().source(ModDamageTypes.HERO_DASH, player);
        float damage = (float) HeroConfig.DASH_DAMAGE.getAsDouble();
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, swept, t -> HeroTargets.canHit(player, t, hitPlayers))) {
            if (data.markDashHit(target.getId())) {
                target.hurt(source, damage);
                knock(target, direction, 1.1, 0.4);
                HeroFx.dashHit(level, target);
            }
        }
        data.setDashLastPos(now);
        HeroFx.dashTrail(level, player);
    }

    /**
     * Server: the ground pound landing. Damages and flings every valid target
     * within the configured radius, harder the closer they stand and the
     * further the hero fell. Returns how many were hit.
     */
    public static int shockwave(Player hero, Vec3 center, double drop, boolean hitPlayers) {
        if (!(hero.level() instanceof ServerLevel level)) {
            return 0;
        }
        double radius = HeroConfig.SHOCKWAVE_RADIUS.getAsDouble();
        float power = 1.0F + (float) (Math.min(drop, POUND_FULL_POWER_DROP) / POUND_FULL_POWER_DROP);
        float damage = (float) HeroConfig.SHOCKWAVE_DAMAGE.getAsDouble() * power;
        DamageSource source = hero.damageSources().source(ModDamageTypes.GROUND_POUND, hero);
        AABB area = new AABB(center, center).inflate(radius, 2.0, radius);
        int hits = 0;
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, area, t -> HeroTargets.canHit(hero, t, hitPlayers))) {
            Vec3 offset = horizontal(target.position().subtract(center));
            double distance = offset.length();
            if (distance > radius) {
                continue;
            }
            float closeness = 1.0F - (float) (distance / radius);
            target.hurt(source, damage * (0.5F + 0.5F * closeness));
            Vec3 away = distance > 1.0E-3 ? offset.scale(1.0 / distance) : horizontal(hero.getLookAngle()).normalize();
            knock(target, away, (0.5 + 0.7 * closeness) * power, 0.3 + 0.15 * power);
            hits++;
        }
        HeroFx.shockwave(level, center, (float) radius, power);
        return hits;
    }

    private static void knock(LivingEntity target, Vec3 direction, double strength, double lift) {
        double resistance = Mth.clamp(1.0 - target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE), 0.0, 1.0);
        if (resistance <= 0.0) {
            return;
        }
        target.push(direction.x * strength * resistance, lift * resistance, direction.z * strength * resistance);
        // Server-side velocity changes only reach clients (players especially) when flagged.
        target.hurtMarked = true;
    }

    private static Vec3 horizontal(Vec3 v) {
        return new Vec3(v.x, 0.0, v.z);
    }

    static boolean hitPlayersAllowed(Player hero) {
        MinecraftServer server = hero.getServer();
        return HeroConfig.HIT_PLAYERS.getAsBoolean() && server != null && server.isPvpAllowed();
    }

    private static void award(Player player, HeroMoveTrigger.Move move, int hits) {
        if (player instanceof ServerPlayer serverPlayer) {
            ModTriggers.HERO_MOVE.get().trigger(serverPlayer, move, hits);
        }
    }

    private static Component hint(int index) {
        String[] hint = HINTS[index];
        return Component.translatable("message.cartoonhero.hint." + hint[0],
                Component.keybind(hint[1]).withStyle(ChatFormatting.YELLOW)).withStyle(ChatFormatting.GOLD);
    }

    // ---- syncing ---------------------------------------------------------------

    /**
     * Server: send the player their authoritative energy reading. Mock players in
     * tests are plain {@link Player}s and are skipped; fake players (machines using
     * items) have a connection whose sends are no-ops.
     */
    public static void sync(Player player) {
        if (player instanceof ServerPlayer serverPlayer && serverPlayer.connection != null) {
            HeroData data = data(serverPlayer);
            PacketDistributor.sendToPlayer(serverPlayer, new HeroEnergyPayload(data.energy(), data.regenDelay(), data.lastSeq()));
            data.markSynced();
        }
    }

    /** Server: tell the player and everyone who can see them whether they are in Hero Mode (for the cape). */
    static void broadcastStatus(Player player, boolean hero) {
        if (player instanceof ServerPlayer serverPlayer && serverPlayer.connection != null) {
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(serverPlayer, new HeroStatusPayload(serverPlayer.getId(), hero));
        }
    }
}

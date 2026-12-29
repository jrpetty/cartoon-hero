package com.jrpetty.aztecabyss.blessing;

import com.jrpetty.aztecabyss.AztecAbyssConstants;
import com.jrpetty.aztecabyss.network.BlessingChoicePayload;
import com.jrpetty.aztecabyss.network.BlessingOfferPayload;
import com.jrpetty.aztecabyss.network.BlessingStatePayload;
import com.jrpetty.aztecabyss.network.CombatFeedPayload;
import com.jrpetty.aztecabyss.network.CuePayload;
import com.jrpetty.aztecabyss.registry.ModSounds;
import com.jrpetty.aztecabyss.round.CombatFeed;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Who has been given what, and everything it does.
 *
 * <h2>Why</h2>
 *
 * <p>A run was the same run every time. The horde changed; the player in round
 * twelve was the player from round one with a better sword. Now every cleared
 * round ends with three cards and one choice, each a different idea of how to
 * fight, and by round ten no two people are playing the same game.
 *
 * <h2>How it is kept honest</h2>
 *
 * <p>Nothing here belongs to an arena. A blessing works on any of the mod's own
 * horde - a wave mob, a boss, a mob on a player's map - and on nothing else, so
 * it cannot leak into the overworld; and everything it changes about a player is
 * a transient modifier or lives in this class, so there is nothing for a crash
 * or a disconnect to leave behind.
 *
 * <p>Damage a blessing deals is an <em>echo</em>: it is credited to the player,
 * but it does not itself trigger blessings. Without that, lightning that chains
 * would chain from its own chains until the arena was empty.
 */
@EventBusSubscriber(modid = AztecAbyssConstants.MOD_ID, bus = EventBusSubscriber.Bus.GAME)
public final class Blessings {

    /** How long the gods wait for an answer before giving one. */
    public static final int PATIENCE_TICKS = 700;
    private static final RandomSource RNG = RandomSource.create();

    /** One player's run. */
    private static final class Held {
        /** In the order taken, which is the order they are shown in. */
        private final Map<Blessing, Integer> ranks = new LinkedHashMap<>();
        private final Map<God, Integer> devotion = new EnumMap<>(God.class);
        private List<Blessing> offer = List.of();
        private boolean opening;
        private boolean better;
        private boolean crowned;
        private long deadline;
        private int rerolls = 1;
        /** Offers still to come after this one: what somebody arriving late has missed. */
        private int owed;
        private int kills;
        private int flareKills;
        private int swings;
        private boolean rose;
        private long lastHurt;
        private long lastRegen;
        private long lastWrath;

        int rank(Blessing b) {
            return ranks.getOrDefault(b, 0);
        }

        boolean devoted(God g) {
            return devotion.getOrDefault(g, 0) >= God.DEVOTION;
        }
    }

    private static final Map<UUID, Held> HELD = new HashMap<>();

    /** Set while a blessing is doing damage of its own. See the class note. */
    private static boolean echoing = false;
    /** Set while the damage is a share of the target's health, which no toughness should bend. */
    private static boolean exact = false;
    /**
     * Carries "that one was a critical" from the hit being worked out to the
     * hit having landed: the mob it was on, or -1. A hit can be worked out and
     * then not land - a mob shrugs off a second blow inside half a second - so
     * it is only believed for the same mob in the same tick.
     */
    private static int critOn = -1;
    private static int headshotOn = -1;
    private static long markedAt = -1L;

    private Blessings() {
    }

    // ------------------------------------------------------------------
    // A run's beginning and end
    // ------------------------------------------------------------------

    /** Starts a player's run with nothing, and asks them to choose a patron. */
    public static void begin(ServerPlayer player) {
        begin(player, 0);
    }

    /**
     * As above, for somebody joining a run that is already some rounds old.
     *
     * <p>They are owed half of what they missed, up to six choices, one after
     * another: enough to be of use to the squad on round ten, and not so much
     * that arriving late is the clever way to play.
     */
    public static void begin(ServerPlayer player, int roundsMissed) {
        clear(player);
        Held h = new Held();
        long now = player.level().getGameTime();
        h.lastHurt = now;
        h.lastWrath = now;
        HELD.put(player.getUUID(), h);
        h.owed = Math.min(6, Math.max(0, roundsMissed) / 2);
        h.opening = true;
        deal(player, h);
    }

    /** Takes everything back. Safe to call for somebody who has nothing. */
    public static void clear(ServerPlayer player) {
        if (HELD.remove(player.getUUID()) == null) {
            return;
        }
        for (Holder<Attribute> a : List.of(Attributes.MOVEMENT_SPEED, Attributes.ATTACK_SPEED, Attributes.MAX_HEALTH,
                Attributes.ARMOR, Attributes.ARMOR_TOUGHNESS, Attributes.ENTITY_INTERACTION_RANGE,
                Attributes.MAX_ABSORPTION)) {
            AttributeInstance in = player.getAttribute(a);
            if (in != null) {
                in.removeModifier(ID);
                in.removeModifier(ID_SHARE);
            }
        }
        player.setHealth(Math.min(player.getHealth(), player.getMaxHealth()));
        PacketDistributor.sendToPlayer(player, new BlessingStatePayload(List.of(), false));
    }

    public static boolean has(ServerPlayer player) {
        return HELD.containsKey(player.getUUID());
    }

    /** How many ranks a player is carrying, for the tour and the tests. */
    public static int count(ServerPlayer player) {
        Held h = HELD.get(player.getUUID());
        int n = 0;
        if (h != null) {
            for (int r : h.ranks.values()) {
                n += r;
            }
        }
        return n;
    }

    // ------------------------------------------------------------------
    // Offering and choosing
    // ------------------------------------------------------------------

    /**
     * Offers three blessings for a round survived.
     *
     * @param better  the round was an omen: rarer cards are likelier
     * @param crowned a boss fell: one of the three is legendary if any is left to give
     */
    public static void offer(ServerPlayer player, boolean better, boolean crowned) {
        Held h = HELD.get(player.getUUID());
        if (h == null) {
            return;
        }
        if (crowned) {
            h.rerolls++;
        }
        h.opening = false;
        h.better = better;
        h.crowned = crowned;
        deal(player, h);
    }

    private static void deal(ServerPlayer player, Held h) {
        h.offer = draw(h);
        h.deadline = player.level().getGameTime() + PATIENCE_TICKS;
        if (h.offer.isEmpty()) {
            return;
        }
        player.playNotifySound(ModSounds.BLESSING_OFFER.get(), SoundSource.PLAYERS, 0.8F, h.opening ? 0.9F : 1.0F);
        sendOffer(player, h);
        sendState(player, h);
    }

    private static List<Blessing> draw(Held h) {
        List<Blessing> pool = new ArrayList<>();
        for (Blessing b : Blessing.values()) {
            if (h.rank(b) < b.maxRank() && !(h.opening && b.rarity() == Blessing.Rarity.LEGENDARY)) {
                pool.add(b);
            }
        }
        List<Blessing> out = new ArrayList<>();
        if (h.crowned) {
            Blessing legend = pick(pool, h, Blessing.Rarity.LEGENDARY, out);
            if (legend != null) {
                out.add(legend);
            }
        }
        while (out.size() < 3) {
            Blessing next = pick(pool, h, null, out);
            if (next == null) {
                break;
            }
            out.add(next);
        }
        // Shown shuffled, so a guaranteed legendary is not always the first card.
        for (int i = out.size() - 1; i > 0; i--) {
            java.util.Collections.swap(out, i, RNG.nextInt(i + 1));
        }
        return out;
    }

    /**
     * One weighted draw. Never two cards from one god in a hand while another
     * god will do: a hand of three is meant to be three different answers.
     */
    private static Blessing pick(List<Blessing> pool, Held h, Blessing.Rarity only, List<Blessing> hand) {
        for (int strict = 1; strict >= 0; strict--) {
            double total = 0;
            double[] w = new double[pool.size()];
            for (int i = 0; i < w.length; i++) {
                Blessing b = pool.get(i);
                boolean sameGod = false;
                for (Blessing o : hand) {
                    sameGod |= o.god() == b.god();
                }
                if (hand.contains(b) || only != null && b.rarity() != only || strict == 1 && sameGod) {
                    continue;
                }
                w[i] = b.rarity().weight();
                if (h.better && b.rarity() != Blessing.Rarity.COMMON) {
                    w[i] *= 2.4;
                }
                // A god you have listened to is likelier to speak again, or
                // devotion would be luck rather than something you can build.
                w[i] *= 1.0 + 0.22 * Math.min(4, h.devotion.getOrDefault(b.god(), 0));
                total += w[i];
            }
            if (total <= 0) {
                continue;
            }
            double roll = RNG.nextDouble() * total;
            for (int i = 0; i < w.length; i++) {
                roll -= w[i];
                if (w[i] > 0 && roll < 0) {
                    return pool.get(i);
                }
            }
        }
        return null;
    }

    private static int pack(Blessing b, int rank) {
        return b.ordinal() * 8 + rank;
    }

    private static void sendOffer(ServerPlayer player, Held h) {
        List<Integer> cards = new ArrayList<>();
        for (Blessing b : h.offer) {
            cards.add(pack(b, h.rank(b) + 1));
        }
        int left = (int) Math.max(20, h.deadline - player.level().getGameTime());
        PacketDistributor.sendToPlayer(player, new BlessingOfferPayload(cards, h.rerolls, left, h.opening));
    }

    private static void sendState(ServerPlayer player, Held h) {
        List<Integer> held = new ArrayList<>();
        h.ranks.forEach((b, r) -> held.add(pack(b, r)));
        PacketDistributor.sendToPlayer(player, new BlessingStatePayload(held, !h.offer.isEmpty()));
    }

    /** Whether this player still owes the gods an answer. The next round waits for it. */
    public static boolean choosing(ServerPlayer player) {
        Held h = HELD.get(player.getUUID());
        return h != null && !h.offer.isEmpty();
    }

    /** A message from the client's card screen. Everything in it is checked against the offer kept here. */
    public static void onChoice(ServerPlayer player, int choice) {
        Held h = HELD.get(player.getUUID());
        if (h == null || h.offer.isEmpty()) {
            return;
        }
        if (choice == BlessingChoicePayload.REOPEN) {
            sendOffer(player, h);
        } else if (choice == BlessingChoicePayload.REROLL) {
            if (h.rerolls > 0) {
                h.rerolls--;
                List<Blessing> before = h.offer;
                for (int tries = 0; tries < 6; tries++) {
                    h.offer = draw(h);
                    if (!h.offer.equals(before)) {
                        break;
                    }
                }
                h.deadline = Math.max(h.deadline, player.level().getGameTime() + PATIENCE_TICKS / 2);
                player.playNotifySound(ModSounds.BLESSING_OFFER.get(), SoundSource.PLAYERS, 0.5F, 1.25F);
                sendOffer(player, h);
            }
        } else if (choice >= 0 && choice < h.offer.size()) {
            take(player, h, h.offer.get(choice), true);
        }
    }

    private static void take(ServerPlayer player, Held h, Blessing b, boolean chosen) {
        h.offer = List.of();
        h.opening = false;
        h.crowned = false;
        grant(player, h, b);
        boolean legend = b.rarity() == Blessing.Rarity.LEGENDARY;
        player.playNotifySound(legend ? ModSounds.BLESSING_LEGEND.get() : ModSounds.BLESSING_TAKE.get(),
                SoundSource.PLAYERS, 1.0F, 1.0F);
        ServerLevel level = player.serverLevel();
        burst(level, player.getX(), player.getY() + 1.0, player.getZ(), dust(b.god()), 34, 0.5, 0.12);
        if (!chosen) {
            player.displayClientMessage(Component.literal("§7The gods chose for you: §f" + b.title() + "§7."), false);
        }
        if (legend) {
            for (ServerPlayer p : level.players()) {
                if (p != player) {
                    p.displayClientMessage(Component.literal("§6✦ " + player.getGameProfile().getName()
                            + " §7has been given §6" + b.title() + "§7."), false);
                }
            }
        }
        boolean nowDevoted = h.devotion.getOrDefault(b.god(), 0) == God.DEVOTION;
        if (nowDevoted) {
            player.displayClientMessage(Component.literal("§6§lDEVOTION §r§f" + b.god().title()
                    + "§7: " + b.god().devotion()), false);
            player.playNotifySound(ModSounds.OMEN.get(), SoundSource.PLAYERS, 0.7F, 1.5F);
        }
        if (h.owed > 0) {
            h.owed--;
            deal(player, h);
        }
    }

    /** Gives a rank outright, past the offer. What the card does, and what the tests use. */
    public static void grant(ServerPlayer player, Blessing b) {
        Held h = HELD.computeIfAbsent(player.getUUID(), k -> new Held());
        grant(player, h, b);
    }

    private static void grant(ServerPlayer player, Held h, Blessing b) {
        if (h.rank(b) >= b.maxRank()) {
            return;
        }
        float before = player.getMaxHealth();
        h.ranks.merge(b, 1, Integer::sum);
        h.devotion.merge(b.god(), 1, Integer::sum);
        applyAttributes(player, h);
        // More heart comes full; less heart cannot leave you over the line.
        float gained = player.getMaxHealth() - before;
        if (gained > 0) {
            player.heal(gained);
        }
        player.setHealth(Math.min(player.getHealth(), player.getMaxHealth()));
        sendState(player, h);
    }

    private static final ResourceLocation ID =
            ResourceLocation.fromNamespaceAndPath(AztecAbyssConstants.MOD_ID, "blessing");
    private static final ResourceLocation ID_SHARE =
            ResourceLocation.fromNamespaceAndPath(AztecAbyssConstants.MOD_ID, "blessing_share");

    private static void applyAttributes(ServerPlayer p, Held h) {
        var plus = AttributeModifier.Operation.ADD_VALUE;
        var times = AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL;
        modify(p, Attributes.MOVEMENT_SPEED, ID, h.rank(Blessing.SANDALS) * 0.08, times);
        modify(p, Attributes.ATTACK_SPEED, ID, h.rank(Blessing.QUETZAL) * 0.12, times);
        modify(p, Attributes.MAX_HEALTH, ID, h.rank(Blessing.RESERVE) * 4.0, plus);
        modify(p, Attributes.MAX_HEALTH, ID_SHARE, h.rank(Blessing.BARGAIN) * -0.25, times);
        modify(p, Attributes.ARMOR, ID, h.rank(Blessing.SECOND_SKIN) * 3.0, plus);
        modify(p, Attributes.ARMOR_TOUGHNESS, ID, h.rank(Blessing.SECOND_SKIN), plus);
        modify(p, Attributes.ENTITY_INTERACTION_RANGE, ID, h.devoted(God.WIND) ? 1.0 : 0.0, plus);
        modify(p, Attributes.MAX_ABSORPTION, ID, h.devoted(God.DEATH) ? OVERHEAL_MOST : 0.0, plus);
    }

    private static final float OVERHEAL_MOST = 8.0F;

    private static void modify(ServerPlayer p, Holder<Attribute> attribute, ResourceLocation id, double amount,
                               AttributeModifier.Operation op) {
        AttributeInstance in = p.getAttribute(attribute);
        if (in == null) {
            return;
        }
        in.removeModifier(id);
        if (amount != 0.0) {
            in.addTransientModifier(new AttributeModifier(id, amount, op));
        }
    }

    // ------------------------------------------------------------------
    // Time
    // ------------------------------------------------------------------

    /**
     * Once a tick for each player in a run: patience, healing, and Tlaloc's temper.
     *
     * @param up whether they are on their feet. The clock on an offer runs
     *           either way - the round waits on it, and somebody face-down in
     *           the dirt must not be able to hold the round up for ever.
     */
    public static void tick(ServerLevel level, ServerPlayer p, boolean up) {
        Held h = HELD.get(p.getUUID());
        if (h == null) {
            return;
        }
        long now = level.getGameTime();
        if (!h.offer.isEmpty() && now >= h.deadline) {
            take(p, h, h.offer.get(RNG.nextInt(h.offer.size())), false);
        }
        if (!up) {
            return;
        }
        int flesh = h.rank(Blessing.GOLDEN_FLESH);
        if (flesh > 0 && now - h.lastHurt >= 80 && now - h.lastRegen >= 50 - flesh * 10
                && p.getHealth() < p.getMaxHealth() && p.isAlive()) {
            h.lastRegen = now;
            p.heal(1.0F);
        }
        if (h.rank(Blessing.WRATH) > 0 && now - h.lastWrath >= 160 && p.isAlive()) {
            Mob strongest = null;
            for (Mob m : near(level, p, 18.0)) {
                if (strongest == null || m.getHealth() > strongest.getHealth()) {
                    strongest = m;
                }
            }
            if (strongest != null) {
                h.lastWrath = now;
                boolean boss = isBoss(strongest);
                bolt(level, strongest.getX(), strongest.getY() + 22, strongest.getZ(),
                        strongest.getX(), strongest.getY() + strongest.getBbHeight() * 0.5, strongest.getZ(), 26);
                CombatFeed.cue(level, CuePayload.LIGHTNING, strongest.getId(), strongest.getX(), strongest.getY(),
                        strongest.getZ(), 0.45F, 8);
                level.playSound(null, strongest.blockPosition(), SoundEvents.LIGHTNING_BOLT_IMPACT,
                        SoundSource.PLAYERS, 0.8F, 0.9F);
                exact = true;
                try {
                    echo(p, strongest, strongest.getMaxHealth() * (boss ? 0.04F : 0.25F), false);
                } finally {
                    exact = false;
                }
            }
        }
    }

    /** A round was cleared. */
    public static void onRoundCleared(ServerPlayer p) {
        Held h = HELD.get(p.getUUID());
        int fruit = h == null ? 0 : h.rank(Blessing.FIRST_FRUITS);
        if (fruit > 0) {
            p.heal(p.getMaxHealth() * 0.5F);
            p.getFoodData().eat(20, 1.0F);
            p.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 20 * 120, fruit - 1, false, false));
        }
    }

    // ------------------------------------------------------------------
    // Hitting and being hit
    // ------------------------------------------------------------------

    /** Whether this is one of the mod's own horde: the only thing a blessing works on. */
    public static boolean isHorde(LivingEntity e) {
        if (!(e instanceof Mob m)) {
            return false;
        }
        var d = m.getPersistentData();
        return d.getBoolean("aztecabyss_wave_mob") || d.getBoolean("aztecabyss_boss")
                || d.getBoolean("aztecabyss_engine_mob");
    }

    /** Whether the blow being worked out has to land as written. */
    public static boolean exact() {
        return exact;
    }

    private static boolean isBoss(LivingEntity e) {
        return e.getPersistentData().getBoolean("aztecabyss_boss");
    }

    /** The arena's own check decided the hit being worked out was to the head. */
    public static void markHeadshot(Mob mob) {
        mark(mob);
        headshotOn = mob.getId();
    }

    private static void mark(LivingEntity mob) {
        long now = mob.level().getGameTime();
        if (now != markedAt) {
            markedAt = now;
            critOn = -1;
            headshotOn = -1;
        }
    }

    @SubscribeEvent
    public static void onIncoming(LivingIncomingDamageEvent event) {
        LivingEntity hurt = event.getEntity();
        if (hurt.level().isClientSide) {
            return;
        }
        if (hurt instanceof ServerPlayer p) {
            incomingToPlayer(event, p);
            return;
        }
        if (echoing || !(event.getSource().getEntity() instanceof ServerPlayer p) || !isHorde(hurt)) {
            return;
        }
        Held h = HELD.get(p.getUUID());
        if (h == null) {
            return;
        }
        boolean arrow = event.getSource().getDirectEntity() instanceof AbstractArrow;
        double more = 1.0 + h.rank(Blessing.SUNFORGED) * 0.12;
        if (h.rank(Blessing.DAWNFIRE) > 0 && hurt.isOnFire()) {
            more += h.rank(Blessing.DAWNFIRE) * 0.10;
        }
        if (arrow) {
            more += h.rank(Blessing.GALE) * 0.25;
        }
        if (h.rank(Blessing.JAGUAR) > 0 && hurt.getHealth() >= hurt.getMaxHealth()) {
            more += h.rank(Blessing.JAGUAR) * 0.25;
        }
        if (h.rank(Blessing.OSSUARY) > 0) {
            more += Math.min(1.0, h.kills * 0.004);
        }
        if (h.rank(Blessing.BARGAIN) > 0) {
            more += 0.50;
        }
        if (h.rank(Blessing.EXECUTIONER) > 0 && isBoss(hurt)
                && hurt.getHealth() < hurt.getMaxHealth() * 0.25F) {
            more += 0.40;
        }
        int mirror = h.rank(Blessing.MIRROR);
        if (mirror > 0 && RNG.nextInt(100) < 2 + mirror * 8) {
            more *= h.devoted(God.NIGHT) ? 3.0 : 2.0;
            mark(hurt);
            critOn = hurt.getId();
        }
        event.setAmount((float) (event.getAmount() * more));
    }

    private static void incomingToPlayer(LivingIncomingDamageEvent event, ServerPlayer p) {
        Held h = HELD.get(p.getUUID());
        if (h == null) {
            return;
        }
        DamageSource src = event.getSource();
        if (h.rank(Blessing.SANDALS) > 0 && src.is(DamageTypeTags.IS_FALL)) {
            event.setCanceled(true);
            return;
        }
        int smoke = h.rank(Blessing.SMOKE);
        if (smoke > 0 && src.getEntity() != null && RNG.nextInt(100) < 2 + smoke * 6) {
            event.setCanceled(true);
            ServerLevel level = p.serverLevel();
            level.sendParticles(ParticleTypes.LARGE_SMOKE, p.getX(), p.getY() + 1.0, p.getZ(), 14, 0.3, 0.6, 0.3, 0.01);
            level.playSound(null, p.blockPosition(), SoundEvents.PHANTOM_FLAP, SoundSource.PLAYERS, 0.7F, 1.7F);
            return;
        }
        float less = 1.0F;
        if (h.devoted(God.RENEWAL)) {
            less *= 0.85F;
        }
        if (h.rank(Blessing.CHILL) > 0 && src.getEntity() instanceof LivingEntity by
                && by.hasEffect(MobEffects.MOVEMENT_SLOWDOWN)) {
            less *= 1.0F - 0.10F * h.rank(Blessing.CHILL);
        }
        if (less < 1.0F) {
            event.setAmount(event.getAmount() * less);
        }
    }

    @SubscribeEvent
    public static void onDamaged(LivingDamageEvent.Post event) {
        LivingEntity hurt = event.getEntity();
        if (!(hurt.level() instanceof ServerLevel level)) {
            return;
        }
        if (hurt instanceof ServerPlayer p) {
            playerWasHurt(level, p, event.getSource());
            return;
        }
        if (!(event.getSource().getEntity() instanceof ServerPlayer p) || !(hurt instanceof Mob mob)) {
            return;
        }
        boolean horde = isHorde(mob);
        if (!horde && !com.jrpetty.aztecabyss.maze.Griever.isGriever(mob)) {
            return;
        }
        float dealt = event.getNewDamage();
        boolean killed = mob.isDeadOrDying();
        boolean fresh = markedAt == level.getGameTime() && !echoing;
        boolean wasCrit = fresh && critOn == mob.getId();
        boolean wasHead = fresh && headshotOn == mob.getId();
        if (!echoing) {
            critOn = -1;
            headshotOn = -1;
        }
        CombatFeed.hit(p, mob, dealt, (wasCrit ? CombatFeedPayload.CRIT : 0)
                | (killed ? CombatFeedPayload.KILL : 0) | (echoing ? CombatFeedPayload.ECHO : 0)
                | (wasHead ? CombatFeedPayload.HEAD : 0));
        if (echoing || !horde) {
            return;
        }
        Held h = HELD.get(p.getUUID());
        if (h == null) {
            return;
        }
        boolean melee = event.getSource().getDirectEntity() == p;
        if (event.getSource().getDirectEntity() instanceof AbstractArrow
                && RNG.nextInt(100) < h.rank(Blessing.GALE) * 25) {
            p.getInventory().add(new ItemStack(Items.ARROW));
        }
        if (!killed) {
            if (h.rank(Blessing.DAWNFIRE) > 0) {
                mob.igniteForSeconds(4.0F);
            }
            int chill = h.rank(Blessing.CHILL);
            if (chill > 0) {
                mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30 + chill * 20, chill - 1, false, true), p);
            }
        }
        if (wasCrit) {
            level.sendParticles(ParticleTypes.ENCHANTED_HIT, mob.getX(), mob.getY() + mob.getBbHeight() * 0.6, mob.getZ(),
                    16, 0.3, 0.3, 0.3, 0.4);
        }
        int thunder = h.rank(Blessing.THUNDERHEAD);
        if (thunder > 0 && RNG.nextInt(100) < 8 + thunder * 8) {
            chain(level, p, mob, Math.max(3.0F, dealt * 0.5F), h.devoted(God.STORM) ? 6 : 3);
        }
        if (melee && h.rank(Blessing.COIL) > 0 && ++h.swings >= 3) {
            h.swings = 0;
            coil(level, p, mob, dealt);
        }
        if (h.rank(Blessing.EXECUTIONER) > 0 && !killed && !isBoss(mob) && !mob.isDeadOrDying()
                && mob.getHealth() < mob.getMaxHealth() * 0.25F) {
            level.sendParticles(ParticleTypes.SWEEP_ATTACK, mob.getX(), mob.getY() + mob.getBbHeight() * 0.7, mob.getZ(),
                    2, 0.2, 0.1, 0.2, 0.0);
            echo(p, mob, mob.getHealth() + 1000.0F, false);
        }
    }

    private static void playerWasHurt(ServerLevel level, ServerPlayer p, DamageSource src) {
        Held h = HELD.get(p.getUUID());
        if (h == null) {
            return;
        }
        h.lastHurt = level.getGameTime();
        int skin = h.rank(Blessing.STATIC_SKIN);
        if (skin > 0 && src.getEntity() instanceof Mob by && isHorde(by) && by.isAlive()) {
            bolt(level, p.getX(), p.getY() + 1.0, p.getZ(), by.getX(), by.getY() + by.getBbHeight() * 0.5, by.getZ(), 8);
            by.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1, false, true), p);
            echo(p, by, skin * 4.0F, false);
        }
    }

    /**
     * The blow that would end them does not.
     *
     * <p>Ahead of every other death handler, because every other one - the
     * arena's, the engine's - is about what happens once a player is dead.
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return;
        }
        Held h = HELD.get(p.getUUID());
        if (h == null || h.rose || h.rank(Blessing.FIFTH_SUN) <= 0) {
            return;
        }
        h.rose = true;
        event.setCanceled(true);
        ServerLevel level = p.serverLevel();
        p.setHealth(p.getMaxHealth() * 0.5F);
        p.clearFire();
        p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 60, 4, false, false));
        p.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 200, 0, false, false));
        blaze(level, p, p.getX(), p.getY(), p.getZ(), 9.0, 60.0F);
        CombatFeed.cue(level, CuePayload.NOVA, p.getId(), p.getX(), p.getY(), p.getZ(), 1.0F, 20);
        level.playSound(null, p.blockPosition(), ModSounds.BLESSING_LEGEND.get(), SoundSource.PLAYERS, 1.2F, 0.85F);
        p.displayClientMessage(Component.literal("§6§lTHE FIFTH SUN §r§7- not yet."), true);
        for (ServerPlayer o : level.players()) {
            if (o != p) {
                o.displayClientMessage(Component.literal("§6✦ " + p.getGameProfile().getName() + " §7refused to die."), false);
            }
        }
    }

    /** Kills: after the arena has counted them, and only if they really happened. */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onKill(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof Mob mob) || !(mob.level() instanceof ServerLevel level) || !isHorde(mob)
                || !(event.getSource().getEntity() instanceof ServerPlayer p)) {
            return;
        }
        Held h = HELD.get(p.getUUID());
        if (h == null) {
            return;
        }
        h.kills++;
        int harvest = h.rank(Blessing.HARVEST);
        if (harvest > 0) {
            float heal = harvest * 0.5F;
            float over = p.getHealth() + heal - p.getMaxHealth();
            p.heal(heal);
            if (over > 0 && h.devoted(God.DEATH)) {
                p.setAbsorptionAmount(Math.min(OVERHEAL_MOST, p.getAbsorptionAmount() + over));
            }
        }
        int rain = h.rank(Blessing.RAINSTEP);
        if (rain > 0) {
            p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 60, rain - 1, false, false));
        }
        double x = mob.getX();
        double y = mob.getY();
        double z = mob.getZ();
        boolean burning = mob.isOnFire();
        int flare = h.rank(Blessing.FLARE);
        if (flare > 0 && ++h.flareKills >= 25 - flare * 5) {
            h.flareKills = 0;
            blaze(level, p, x, y, z, 6.0, 14.0F + h.kills * 0.12F);
            CombatFeed.cue(level, CuePayload.BURST, mob.getId(), x, y, z, 0.55F, 10);
            level.playSound(null, mob.blockPosition(), ModSounds.NOVA.get(), SoundSource.PLAYERS, 0.8F, 1.35F);
        } else if (burning && h.devoted(God.SUN)) {
            blaze(level, p, x, y, z, 3.0, 6.0F + h.kills * 0.05F);
            level.playSound(null, mob.blockPosition(), SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 0.6F, 0.8F);
        }
    }

    /** Somebody leaves the server: nothing is kept, because the run is not either. */
    @SubscribeEvent
    public static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        HELD.remove(event.getEntity().getUUID());
    }

    // ------------------------------------------------------------------
    // Echoes
    // ------------------------------------------------------------------

    /** Damage credited to a player that no blessing should answer: a nova, a mob bursting next to another. */
    public static void echo(ServerPlayer p, Mob target, float amount) {
        echo(p, target, amount, false);
    }

    /** Damage of a blessing's own: the player's to be credited with, and the end of the matter. */
    private static void echo(ServerPlayer p, Mob target, float amount, boolean fire) {
        if (target.isDeadOrDying()) {
            return;
        }
        boolean before = echoing;
        echoing = true;
        try {
            // Mobs shrug off a second hit inside half a second, which would eat
            // every echo: it always lands right behind the blow that caused it.
            target.invulnerableTime = 0;
            target.hurt(p.damageSources().indirectMagic(p, p), amount);
            target.invulnerableTime = 0;
            if (fire && target.isAlive()) {
                target.igniteForSeconds(3.0F);
            }
        } finally {
            echoing = before;
        }
    }

    private static List<Mob> near(ServerLevel level, LivingEntity from, double range) {
        return level.getEntitiesOfClass(Mob.class, from.getBoundingBox().inflate(range),
                m -> m != from && m.isAlive() && isHorde(m) && m.distanceToSqr(from) <= range * range);
    }

    private static void chain(ServerLevel level, ServerPlayer p, Mob from, float damage, int jumps) {
        List<Mob> targets = near(level, from, 7.0);
        targets.sort(Comparator.comparingDouble(m -> m.distanceToSqr(from)));
        Mob last = from;
        int n = 0;
        for (Mob m : targets) {
            if (n++ >= jumps) {
                break;
            }
            bolt(level, last.getX(), last.getY() + last.getBbHeight() * 0.6, last.getZ(),
                    m.getX(), m.getY() + m.getBbHeight() * 0.6, m.getZ(), 9);
            echo(p, m, damage, false);
            last = m;
        }
        if (n > 0) {
            level.playSound(null, from.blockPosition(), SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.PLAYERS, 0.35F, 1.9F);
        }
    }

    private static void coil(ServerLevel level, ServerPlayer p, Mob struck, float dealt) {
        for (int i = 0; i < 26; i++) {
            double a = Math.PI * 2 * i / 26;
            if (i % 4 == 0) {
                level.sendParticles(ParticleTypes.SWEEP_ATTACK, p.getX() + Math.cos(a) * 2.6, p.getY() + 1.0,
                        p.getZ() + Math.sin(a) * 2.6, 0, 0, 0, 0, 0);
            }
            level.sendParticles(ParticleTypes.CLOUD, p.getX() + Math.cos(a) * 3.6, p.getY() + 0.7,
                    p.getZ() + Math.sin(a) * 3.6, 1, 0.05, 0.05, 0.05, 0.02);
        }
        level.playSound(null, p.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.0F, 0.7F);
        for (Mob m : near(level, p, 4.5)) {
            if (m != struck) {
                echo(p, m, dealt, false);
            }
        }
    }

    /** A ring of fire: a flare, a fifth sun, or something burning that died devoutly. */
    private static void blaze(ServerLevel level, ServerPlayer p, double x, double y, double z, double range, float damage) {
        level.sendParticles(ParticleTypes.EXPLOSION, x, y + 0.6, z, range > 5 ? 3 : 1, range * 0.2, 0.2, range * 0.2, 0);
        int points = (int) (range * 7);
        for (int i = 0; i < points; i++) {
            double a = Math.PI * 2 * i / points;
            level.sendParticles(ParticleTypes.FLAME, x, y + 0.4, z, 0, Math.cos(a), 0.12, Math.sin(a), range * 0.075);
        }
        level.sendParticles(ParticleTypes.LAVA, x, y + 0.6, z, (int) range * 2, 0.4, 0.3, 0.4, 0);
        for (Mob m : level.getEntitiesOfClass(Mob.class,
                new net.minecraft.world.phys.AABB(x - range, y - 3, z - range, x + range, y + 5, z + range),
                m -> m.isAlive() && isHorde(m) && m.distanceToSqr(x, y, z) <= range * range)) {
            echo(p, m, damage, true);
        }
    }

    /** A jagged line of sparks from one point to another. */
    private static void bolt(ServerLevel level, double x0, double y0, double z0, double x1, double y1, double z1, int steps) {
        double ox = 0;
        double oy = 0;
        double oz = 0;
        for (int i = 0; i <= steps; i++) {
            double t = (double) i / steps;
            double slack = Math.sin(t * Math.PI);
            ox = ox * 0.5 + (RNG.nextDouble() - 0.5) * 0.9;
            oy = oy * 0.5 + (RNG.nextDouble() - 0.5) * 0.5;
            oz = oz * 0.5 + (RNG.nextDouble() - 0.5) * 0.9;
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, x0 + (x1 - x0) * t + ox * slack,
                    y0 + (y1 - y0) * t + oy * slack, z0 + (z1 - z0) * t + oz * slack, 3, 0.04, 0.04, 0.04, 0.0);
        }
    }

    private static ParticleOptions dust(God g) {
        return switch (g) {
            case SUN -> ParticleTypes.FLAME;
            case STORM -> ParticleTypes.ELECTRIC_SPARK;
            case WIND -> ParticleTypes.CLOUD;
            case NIGHT -> ParticleTypes.WITCH;
            case DEATH -> ParticleTypes.SOUL_FIRE_FLAME;
            case RENEWAL -> ParticleTypes.CHERRY_LEAVES;
        };
    }

    private static void burst(ServerLevel level, double x, double y, double z, ParticleOptions what, int n,
                              double spread, double speed) {
        level.sendParticles(what, x, y, z, n, spread, spread * 1.6, spread, speed);
    }
}

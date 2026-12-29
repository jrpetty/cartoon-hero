package com.voxelia.mmo.event;

import com.voxelia.mmo.VoxeliaMMO;
import com.voxelia.mmo.config.VoxeliaConfig;
import com.voxelia.mmo.progression.Abilities;
import com.voxelia.mmo.progression.FarmGuards;
import com.voxelia.mmo.progression.MobOrigin;
import com.voxelia.mmo.progression.Progression;
import com.voxelia.mmo.progression.TalentLogic;
import com.voxelia.mmo.registry.VoxeliaAttachments;
import com.voxelia.mmo.skill.PlayerSkills;
import com.voxelia.mmo.skill.Skill;
import com.voxelia.mmo.skill.SkillCurve;
import com.voxelia.mmo.skill.XpRates;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.item.PickaxeItem;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.ItemFishedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * The "active" skills + perks, handled live on the server game bus:
 *   Acrobatics — trains from real falls (not pearls, not repeat landings); softer landings.
 *   Defense    — trains from creatures' hits that land; Bulwark deflect; Last Stand at low HP.
 *   Fishing    — trains from catches (not from an overfished spot); luck and treasure.
 *   Mining     — Haste while holding a pickaxe past a milestone.
 */
@EventBusSubscriber(modid = VoxeliaMMO.MOD_ID)
public final class AbilityEvents {
    private AbilityEvents() {}

    private static final ResourceLocation FISHING_LUCK_ID =
        ResourceLocation.fromNamespaceAndPath(VoxeliaMMO.MOD_ID, "fishing_luck");

    @SubscribeEvent
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var source = event.getSource();
        int acro = player.getData(VoxeliaAttachments.PLAYER_SKILLS.get()).getLevel(Skill.ACROBATICS);

        // Fall damage trains Acrobatics (on the full amount) and is softened by Featherfall.
        // Falls are slow, risky XP, so each one pays well — but not a repeat landing on the
        // same spot within a minute, or more than a few a minute, which is what a
        // tower-jump farm does forever. An ender pearl's landing hurts as a fall too, but
        // it isn't one (the pearl clears the fall distance first), and pearls are cheap.
        if (source.is(DamageTypes.FALL)) {
            if (player.fallDistance > 3.0f) {
                boolean repeat = VoxeliaConfig.acrobaticsRepeatGuard()
                    && FarmGuards.landings(player.getUUID()).landAndCheckRepeat(
                        player.getX(), player.getY(), player.getZ(), player.level().getGameTime());
                if (!repeat) Progression.grant(player, Skill.ACROBATICS, XpRates.acrobatics(event.getAmount()));
            }
            double reduction = Math.min(0.95, acro * VoxeliaConfig.acrobaticsFallReductionPerLevel()
                * TalentLogic.fallBonus(player, Skill.ACROBATICS));
            if (reduction > 0) event.setAmount((float) (event.getAmount() * (1.0 - reduction)));
            return;
        }
        // Unavoidable damage (void, /kill, etc.) doesn't train Defense.
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;

        // Defense "Bulwark" ultimate: for its window, reflect the blow and shrug off most of it.
        // Skip THORNS so a reflected hit can't bounce back and forth.
        if (Abilities.isBulwarkActive(player) && !source.is(DamageTypes.THORNS)) {
            float amt = event.getAmount();
            if (source.getEntity() instanceof LivingEntity attacker && attacker != player) {
                attacker.hurt(player.damageSources().thorns(player), amt);
            }
            event.setAmount(amt * 0.1f);
        }
    }

    /**
     * Defense trains from taking a creature's hit — not from cactus, berry bushes, magma
     * or drowning, which an AFK player could stand in forever. Only hits that land
     * count: this runs after the damage is dealt, so a blow stopped by a raised shield,
     * or swung during the moment of immunity after the last one (a whole mob farm
     * hitting at once), pays nothing. The hit is measured before armor, so better armor
     * doesn't slow the skill down.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDamageTaken(LivingDamageEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        DamageSource source = event.getSource();
        if (source.is(DamageTypes.FALL) || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        Entity attacker = source.getEntity();
        if (!(attacker instanceof LivingEntity) || attacker == player) return;
        float lost = event.getNewDamage() + event.getReduction(DamageContainer.Reduction.ABSORPTION);
        if (lost <= 0) return;
        float hit = lost + event.getReduction(DamageContainer.Reduction.ARMOR)
            + event.getReduction(DamageContainer.Reduction.ENCHANTMENTS)
            + event.getReduction(DamageContainer.Reduction.MOB_EFFECTS);
        int xp = (int) Math.round(XpRates.defense(hit) * MobOrigin.xpMultiplier(attacker));
        if (xp > 0) Progression.grant(player, Skill.DEFENSE, xp);
    }

    /** Cooldowns and Bulwark windows run on game time, which the next singleplayer world doesn't share. */
    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        Abilities.clearAll();
    }

    @SubscribeEvent
    public static void onFished(ItemFishedEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        // AFK fish farms cast into the same water forever: after a run of catches in one
        // spot within twenty minutes, Fishing XP stops there until the spot recovers.
        int limit = VoxeliaConfig.overfishingLimit();
        FishingHook hook = event.getHookEntity();
        int inSpot = FarmGuards.fishing(player.getUUID())
            .record(hook.getX(), hook.getY(), hook.getZ(), player.level().getGameTime());
        boolean overfished = limit > 0 && inSpot > limit;
        if (overfished) {
            if ((inSpot - limit) % 10 == 1) {
                player.displayClientMessage(Component.literal("This spot is fished out — cast somewhere new for Fishing XP")
                    .withStyle(ChatFormatting.GRAY), true);
            }
        } else {
            Progression.grant(player, Skill.FISHING, XpRates.FISH_CATCH);
        }

        int level = player.getData(VoxeliaAttachments.PLAYER_SKILLS.get()).getLevel(Skill.FISHING);
        double chance = Math.min(VoxeliaConfig.fishingTreasureChanceMax(),
            level / (2.0 * SkillCurve.MAX_LEVEL) * TalentLogic.treasureBonus(player, Skill.FISHING));
        if (chance > 0 && player.getRandom().nextDouble() < chance) {
            if (!overfished) Progression.grant(player, Skill.FISHING, XpRates.FISH_TREASURE); // treasure: bonus XP
            player.giveExperiencePoints(8);
            player.displayClientMessage(
                Component.literal("Treasure catch!").withStyle(ChatFormatting.GOLD), true);
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        PlayerSkills skills = player.getData(VoxeliaAttachments.PLAYER_SKILLS.get());

        // --- Fishing perks while a line is out ---
        int fishing = skills.getLevel(Skill.FISHING);
        boolean isFishing = player.fishing != null;
        double t = (SkillCurve.MAX_LEVEL > 1) ? (fishing - 1) / (double) (SkillCurve.MAX_LEVEL - 1) : 0.0;

        AttributeInstance luck = player.getAttribute(Attributes.LUCK);
        if (luck != null) {
            if (isFishing && fishing > 1) {
                double value = VoxeliaConfig.fishingLuckMax() * t
                    * TalentLogic.signatureBonus(player, Skill.FISHING);
                AttributeModifier existing = luck.getModifier(FISHING_LUCK_ID);
                if (existing == null || existing.amount() != value) {
                    luck.removeModifier(FISHING_LUCK_ID);
                    luck.addTransientModifier(new AttributeModifier(
                        FISHING_LUCK_ID, value, AttributeModifier.Operation.ADD_VALUE));
                }
            } else if (luck.getModifier(FISHING_LUCK_ID) != null) {
                luck.removeModifier(FISHING_LUCK_ID);
            }
        }

        // --- Mining Haste while holding a pickaxe past the milestone ---
        int hasteLevel = VoxeliaConfig.miningHasteLevel();
        if (hasteLevel > 0 && player.getMainHandItem().getItem() instanceof PickaxeItem) {
            int mining = skills.getLevel(Skill.MINING);
            if (mining >= hasteLevel) {
                keepEffect(player, MobEffects.DIG_SPEED, Math.min(2, (mining - hasteLevel) / 25));
            }
        }

        // --- Defense "Last Stand": Resistance while badly hurt ---
        int lastStand = VoxeliaConfig.lastStandLevel();
        if (lastStand > 0) {
            int defense = skills.getLevel(Skill.DEFENSE);
            if (defense >= lastStand && player.getHealth() <= player.getMaxHealth() * 0.35f) {
                keepEffect(player, MobEffects.DAMAGE_RESISTANCE, Math.min(2, (defense - lastStand) / 30));
            }
        }
    }

    /**
     * Keeps a perk effect running without re-adding it every tick. Re-adding each tick
     * sent the client an effect-update packet 20 times a second per player; now it is
     * topped up only when it's about to run out (or a weaker copy is active).
     */
    private static void keepEffect(ServerPlayer player, Holder<MobEffect> effect, int amplifier) {
        MobEffectInstance current = player.getEffect(effect);
        if (current != null && current.getAmplifier() >= amplifier && current.getDuration() > 20) return;
        player.addEffect(new MobEffectInstance(effect, 60, amplifier, true, false, false));
    }
}

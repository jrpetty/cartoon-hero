package com.voxelia.mmo.event;

import com.voxelia.mmo.VoxeliaMMO;
import com.voxelia.mmo.config.VoxeliaConfig;
import com.voxelia.mmo.progression.Progression;
import com.voxelia.mmo.progression.TalentLogic;
import com.voxelia.mmo.registry.VoxeliaAttachments;
import com.voxelia.mmo.skill.Skill;
import com.voxelia.mmo.skill.XpRates;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.brewing.PlayerBrewedPotionEvent;
import net.neoforged.neoforge.event.brewing.PotionBrewEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Cooking: trains from eating (per hunger point actually restored) and from cooking
 * food in a furnace or smoker; "Well Fed" grants a short regeneration.
 * Alchemy: trains from brewing potions and drinking them; "Lingering" stretches the
 * effects of the potion you just drank.
 *
 * <p>Each source is shaped against its farm: chorus fruit and golden apples eaten on
 * a full stomach pay nothing, water bottles pay nothing, and a potion pays its brewing
 * XP once — the stand marks what it brewed, so cycling any old potion through the
 * stand's slots no longer pays every time.
 */
@EventBusSubscriber(modid = VoxeliaMMO.MOD_ID)
public final class ConsumeBrewEvents {
    private ConsumeBrewEvents() {}

    /** Marks a potion the brewing stand made, until a player takes it out. */
    private static final String BREWED = "voxelia_brewed";
    private static final int FULL_HUNGER = 20;

    // Hunger when each player started eating, to see how much the food actually restored.
    private static final Map<UUID, Integer> HUNGER_AT_START = new HashMap<>();

    @SubscribeEvent
    public static void onUseStart(LivingEntityUseItemEvent.Start event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getItem().has(DataComponents.FOOD)) {
            HUNGER_AT_START.put(player.getUUID(), player.getFoodData().getFoodLevel());
        }
    }

    @SubscribeEvent
    public static void onUseFinish(LivingEntityUseItemEvent.Finish event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        ItemStack stack = event.getItem();

        // Cooking — eating food
        FoodProperties food = stack.get(DataComponents.FOOD);
        if (food != null) {
            Integer before = HUNGER_AT_START.remove(player.getUUID());
            int restored = before != null
                ? Math.min(food.nutrition(), FULL_HUNGER - before)
                : (player.getFoodData().getFoodLevel() < FULL_HUNGER ? food.nutrition() : 0);
            int xp = XpRates.eating(restored);
            if (xp > 0) Progression.grant(player, Skill.COOKING, xp);

            int cooking = player.getData(VoxeliaAttachments.PLAYER_SKILLS.get()).getLevel(Skill.COOKING);
            int wellFed = VoxeliaConfig.cookingWellFedLevel();
            if (wellFed > 0 && cooking >= wellFed) {
                int amp = Math.min(3, (cooking - wellFed) / 25);
                int regenTicks = (int) (80 * TalentLogic.signatureBonus(player, Skill.COOKING));
                player.addEffect(new MobEffectInstance(MobEffects.SATURATION, 1, amp, false, false, false));
                player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, regenTicks, 0, false, false, true));
            }
        }

        // Alchemy — drinking a potion that actually does something (not water or awkward)
        if (stack.getItem() instanceof PotionItem) {
            PotionContents contents = stack.get(DataComponents.POTION_CONTENTS);
            if (contents == null || !contents.hasEffects()) return;
            Progression.grant(player, Skill.ALCHEMY, XpRates.DRINK);

            // Lingering: stretch the beneficial effects THIS potion gave — not every effect
            // you happen to have, which any potion used to extend again and again.
            int alchemy = player.getData(VoxeliaAttachments.PLAYER_SKILLS.get()).getLevel(Skill.ALCHEMY);
            double factor = 1.0 + alchemy * VoxeliaConfig.alchemyDurationPerLevel()
                * TalentLogic.signatureBonus(player, Skill.ALCHEMY);
            if (factor <= 1.0) return;
            for (MobEffectInstance drunk : contents.getAllEffects()) {
                if (drunk.getEffect().value().getCategory() != MobEffectCategory.BENEFICIAL) continue;
                MobEffectInstance active = player.getEffect(drunk.getEffect());
                if (active == null || active.isInfiniteDuration()) continue;
                int newDuration = (int) Math.min(Integer.MAX_VALUE, active.getDuration() * factor);
                player.addEffect(new MobEffectInstance(active.getEffect(), newDuration, active.getAmplifier(),
                    active.isAmbient(), active.isVisible(), active.showIcon()));
            }
        }
    }

    /** The stand finished a brew: mark each potion it made. */
    @SubscribeEvent
    public static void onBrewFinished(PotionBrewEvent.Post event) {
        for (int i = 0; i < Math.min(3, event.getLength()); i++) {
            ItemStack stack = event.getItem(i);
            if (!stack.isEmpty()) CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putBoolean(BREWED, true));
        }
    }

    /** A player took a potion out: pay once if the stand brewed it, and clear the mark. */
    @SubscribeEvent
    public static void onBrew(PlayerBrewedPotionEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        ItemStack stack = event.getStack();
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null || !data.contains(BREWED)) return;
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.remove(BREWED));
        Progression.grant(player, Skill.ALCHEMY, XpRates.BREW);
    }

    /**
     * Cooking also trains at the furnace and smoker — taking cooked food out pays per
     * item. Eating alone is capped by your hunger bar; this is the pace you control.
     */
    @SubscribeEvent
    public static void onSmelted(PlayerEvent.ItemSmeltedEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        ItemStack cooked = event.getSmelting();
        if (cooked.isEmpty() || !cooked.has(DataComponents.FOOD)) return;
        Progression.grant(player, Skill.COOKING, XpRates.COOKED_PER_ITEM * Math.min(64, cooked.getCount()));
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        HUNGER_AT_START.remove(event.getEntity().getUUID());
    }
}

package com.voxelia.mmo.event;

import com.voxelia.mmo.VoxeliaMMO;
import com.voxelia.mmo.config.VoxeliaConfig;
import com.voxelia.mmo.network.VoxeliaNetwork;
import com.voxelia.mmo.progression.MobOrigin;
import com.voxelia.mmo.progression.PlacedBlockTracker;
import com.voxelia.mmo.progression.Progression;
import com.voxelia.mmo.progression.SkillEffects;
import com.voxelia.mmo.progression.VoxeliaAdvancements;
import com.voxelia.mmo.registry.VoxeliaAttachments;
import com.voxelia.mmo.skill.PlayerSkills;
import com.voxelia.mmo.skill.Skill;
import com.voxelia.mmo.skill.XpRates;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.CaveVines;
import net.minecraft.world.level.block.KelpBlock;
import net.minecraft.world.level.block.KelpPlantBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Hooks vanilla gameplay events to skill XP (server side, game event bus):
 * breaking blocks -> Mining/Foraging/Farming/Excavation (rates in {@link XpRates}),
 * killing mobs -> Combat. Also re-applies stat effects + syncs on login and respawn,
 * and applies the death penalty.
 */
@EventBusSubscriber(modid = VoxeliaMMO.MOD_ID)
public final class ProgressionEvents {
    private ProgressionEvents() {}

    // XP lost on the last death, surfaced to the player once they respawn.
    private static final Map<UUID, Integer> PENDING_DEATH_LOSS = new HashMap<>();

    /** One XP sync per player per tick, after everything that tick has awarded. */
    @SubscribeEvent
    public static void onServerTickEnd(ServerTickEvent.Post event) {
        Progression.flushSyncs(event.getServer());
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        PENDING_DEATH_LOSS.clear();
        Progression.clearAll();
    }

    /**
     * LOWEST priority, so claim and protection mods decide first: a break they refuse
     * is cancelled before it reaches us and pays nothing. (Before, hitting a protected
     * block over and over paid XP every time without the block ever breaking.)
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onBlockBreak(BlockEvent.BreakEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer player)) return;
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        BlockPos pos = event.getPos();
        BlockState state = event.getState();
        boolean placed = PlacedBlockTracker.consumeOnBreak(level, pos);

        XpRates.Grant grant = XpRates.forBreak(state);
        if (grant == null) return;
        int blocks = placed ? 0 : 1;

        // Sugar cane, cactus, bamboo and kelp: everything above pops too, so the grown
        // column pays as well — except pieces a player placed.
        if (XpRates.growsUpward(state)) {
            BlockPos above = pos.above();
            for (int i = 0; i < 32; i++, above = above.above()) {
                BlockState up = level.getBlockState(above);
                if (!sameColumn(state, up)) break;
                if (!PlacedBlockTracker.consumeOnBreak(level, above)) blocks++;
            }
        }
        if (blocks > 0) Progression.grant(player, grant.skill(), grant.xp() * blocks);
    }

    /**
     * Picking sweet berries or glow berries by hand — the usual way to harvest them, so
     * it trains Farming like breaking a ripe crop does.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.getHand() != InteractionHand.MAIN_HAND) return;
        if (event.getUseBlock() == TriState.FALSE) return;
        // Sneaking with anything in hand uses the item, not the bush.
        if (player.isSecondaryUseActive()
            && (!player.getMainHandItem().isEmpty() || !player.getOffhandItem().isEmpty())) return;
        BlockState state = event.getLevel().getBlockState(event.getPos());
        boolean ripe;
        if (state.getBlock() instanceof SweetBerryBushBlock) {
            int age = state.getValue(SweetBerryBushBlock.AGE);
            // Bone meal on a not-quite-full bush grows it instead of picking it.
            ripe = age >= 2 && !(age < SweetBerryBushBlock.MAX_AGE && player.getMainHandItem().is(Items.BONE_MEAL));
        } else {
            ripe = state.getBlock() instanceof CaveVines && CaveVines.hasGlowBerries(state);
        }
        if (ripe) Progression.grant(player, Skill.FARMING, XpRates.BERRY_HARVEST);
    }

    private static boolean sameColumn(BlockState base, BlockState other) {
        if (other.is(base.getBlock())) return true;
        boolean baseKelp = base.getBlock() instanceof KelpBlock || base.getBlock() instanceof KelpPlantBlock;
        boolean otherKelp = other.getBlock() instanceof KelpBlock || other.getBlock() instanceof KelpPlantBlock;
        return baseKelp && otherKelp;
    }

    @SubscribeEvent
    public static void onKill(LivingDeathEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) return;
        LivingEntity victim = event.getEntity();
        if (victim instanceof ArmorStand) return;
        // Spawner and bred mobs pay a fraction; spawn eggs and /summon pay nothing.
        int xp = (int) Math.round(XpRates.combat(victim.getMaxHealth(), victim instanceof Enemy)
            * MobOrigin.xpMultiplier(victim));
        if (xp > 0) Progression.grant(player, Skill.COMBAT, xp);

        // Life steal perk: heal on kill, scaled by Combat level and the Bloodthirst talent.
        int combatLevel = player.getData(VoxeliaAttachments.PLAYER_SKILLS.get()).getLevel(Skill.COMBAT);
        float heal = (float) (combatLevel * com.voxelia.mmo.config.VoxeliaConfig.combatLifeStealPerLevel()
            * com.voxelia.mmo.progression.TalentLogic.lifestealBonus(player, Skill.COMBAT));
        if (heal > 0) player.heal(heal);
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            SkillEffects.apply(player);
            VoxeliaNetwork.syncTo(player);
            VoxeliaNetwork.syncTalents(player);
            VoxeliaNetwork.syncPerks(player);
            VoxeliaAdvancements.checkLevels(player); // milestones reached before they existed

            // First steps: one welcome line until the player has earned any XP.
            if (player.getData(VoxeliaAttachments.PLAYER_SKILLS.get()).totalXp() == 0) {
                player.sendSystemMessage(Component.literal("")
                    .append(Component.literal("[Voxelia] ").withStyle(ChatFormatting.GOLD))
                    .append(Component.literal("Everything you do trains a skill. Press ")
                        .withStyle(ChatFormatting.GRAY))
                    .append(Component.literal("K").withStyle(ChatFormatting.AQUA))
                    .append(Component.literal(" for your skills — talents, profile and display "
                        + "settings are all under the Menu button in there.")
                        .withStyle(ChatFormatting.GRAY)));
            }
        }
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            SkillEffects.apply(player);
            VoxeliaNetwork.syncTo(player);
            VoxeliaNetwork.syncTalents(player);
            VoxeliaNetwork.syncPerks(player);
            Integer lost = PENDING_DEATH_LOSS.remove(player.getUUID());
            if (lost != null && lost > 0) {
                player.sendSystemMessage(Component.literal("")
                    .append(Component.literal("[Voxelia] ").withStyle(ChatFormatting.GOLD))
                    .append(Component.literal("You lost " + lost + " skill XP on death.")
                        .withStyle(ChatFormatting.RED)));
            }
        }
    }

    /** Apply the configured skill-XP death penalty when a player respawns after dying. */
    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone event) {
        if (!event.isWasDeath()) return;
        double pct = VoxeliaConfig.deathXpLossPercent();
        VoxeliaConfig.DeathPenalty mode = VoxeliaConfig.deathPenaltyMode();
        if (pct <= 0 || mode == VoxeliaConfig.DeathPenalty.NONE) return;
        if (!(event.getEntity() instanceof ServerPlayer newPlayer)) return;

        PlayerSkills original = event.getOriginal().getData(VoxeliaAttachments.PLAYER_SKILLS.get());
        PlayerSkills reduced = PlayerSkills.fromMap(original.toMap());
        if (mode == VoxeliaConfig.DeathPenalty.TOTAL) reduced.loseFraction(pct);
        else reduced.loseProgressFraction(pct); // PROGRESS: never costs a level
        newPlayer.setData(VoxeliaAttachments.PLAYER_SKILLS.get(), reduced);

        int lost = original.totalXp() - reduced.totalXp();
        if (lost > 0) PENDING_DEATH_LOSS.put(newPlayer.getUUID(), lost);
        // SkillEffects + sync + the message happen in onRespawn, which fires after Clone.
    }
}


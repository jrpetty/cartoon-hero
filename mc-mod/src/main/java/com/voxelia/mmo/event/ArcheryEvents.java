package com.voxelia.mmo.event;

import com.voxelia.mmo.VoxeliaMMO;
import com.voxelia.mmo.config.VoxeliaConfig;
import com.voxelia.mmo.progression.MobOrigin;
import com.voxelia.mmo.progression.Progression;
import com.voxelia.mmo.progression.TalentLogic;
import com.voxelia.mmo.registry.VoxeliaAttachments;
import com.voxelia.mmo.skill.Skill;
import com.voxelia.mmo.skill.XpRates;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * Archery: trains from landing ranged hits (rates in XpRates). "Power Shot" — fully
 * drawn (critical) arrows deal bonus damage scaling with the Archery level.
 */
@EventBusSubscriber(modid = VoxeliaMMO.MOD_ID)
public final class ArcheryEvents {
    private ArcheryEvents() {}

    @SubscribeEvent
    public static void onArrowHit(LivingIncomingDamageEvent event) {
        DamageSource source = event.getSource();
        if (!(source.getDirectEntity() instanceof AbstractArrow arrow)) return;
        if (!(source.getEntity() instanceof ServerPlayer shooter)) return;

        int level = shooter.getData(VoxeliaAttachments.PLAYER_SKILLS.get()).getLevel(Skill.ARCHERY);

        // Power Shot: extra damage on a fully-drawn shot.
        if (arrow.isCritArrow()) {
            double bonus = level * VoxeliaConfig.archeryPowerShotPerLevel()
                * TalentLogic.signatureBonus(shooter, Skill.ARCHERY);
            if (bonus > 0) event.setAmount((float) (event.getAmount() + bonus));
        }
    }

    /**
     * Train from landing the hit: half the damage actually dealt, less for spawner and
     * bred mobs. This runs as the damage is applied — past shields and the moment of
     * immunity after a hit, so arrows into a target that can't be hurt pay nothing — and
     * overkill on a nearly dead target doesn't count.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onArrowDamage(LivingDamageEvent.Pre event) {
        DamageSource source = event.getSource();
        if (!(source.getDirectEntity() instanceof AbstractArrow)) return;
        if (!(source.getEntity() instanceof ServerPlayer shooter)) return;
        LivingEntity target = event.getEntity();
        if (target == shooter || target instanceof ArmorStand) return;
        float dealt = Math.min(event.getNewDamage(), target.getHealth() + target.getAbsorptionAmount());
        if (dealt <= 0) return;
        int xp = (int) Math.round(XpRates.archery(dealt) * MobOrigin.xpMultiplier(target));
        if (xp > 0) Progression.grant(shooter, Skill.ARCHERY, xp);
    }
}

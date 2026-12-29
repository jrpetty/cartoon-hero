package com.jrpetty.aztecabyss.maze;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LeapAtTargetGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.player.Player;

/**
 * What a Griever wants.
 *
 * <p>Underneath, it is a spider, and it used to think like one. A spider goes by
 * the light: it leaves you alone in daylight, and gives up on you one time in a
 * hundred for every tick it is standing in some. The light it goes by is the
 * overworld's, which has nothing to do with what time it is in here - so whether
 * the night was dangerous depended on whether it happened to be noon outside.
 *
 * <p>Its other habit is climbing. Pressed against a wall it goes straight up it,
 * and with forty blocks of wall to go up, a Griever that had cornered somebody
 * would sail off over their head and sit at the top.
 */
final class GrieverMind {

    /** As far up a wall as one will go: high enough to come over a rubble heap, not to leave. */
    private static final int CEILING = MazeData.FLOOR_Y + 5;

    private GrieverMind() {
    }

    /** Swaps a spider's habits for its own. Done each time one enters the world, because goals are not saved. */
    static void give(PathfinderMob mob) {
        mob.goalSelector.removeAllGoals(goal -> true);
        mob.targetSelector.removeAllGoals(goal -> true);
        mob.goalSelector.addGoal(0, new StayDown(mob));
        mob.goalSelector.addGoal(1, new FloatGoal(mob));
        mob.goalSelector.addGoal(3, new LeapAtTargetGoal(mob, 0.35F));
        mob.goalSelector.addGoal(4, new MeleeAttackGoal(mob, 1.0, true));
        mob.goalSelector.addGoal(6, new RandomStrollGoal(mob, 0.6));
        mob.goalSelector.addGoal(7, new RandomLookAroundGoal(mob));
        mob.targetSelector.addGoal(1, new HurtByTargetGoal(mob));
        // The one that walks by day is blind, and everything about it depends on
        // that being true.
        if (!mob.getPersistentData().getBoolean(Griever.STALKER)) {
            mob.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(
                    mob, Player.class, 10, true, false, prey -> hunts(mob, prey)));
        }
    }

    /** Nobody in the Glade, unless it has broken in or was somebody who belonged there. */
    private static boolean hunts(PathfinderMob mob, LivingEntity prey) {
        BlockPos at = prey.blockPosition();
        return !MazeData.inGlade(Math.floorDiv(at.getX(), MazeData.CELL), Math.floorDiv(at.getZ(), MazeData.CELL))
                || Griever.belongsInGlade(mob);
    }

    /** Down off the wall. */
    private static final class StayDown extends Goal {

        private final PathfinderMob mob;

        StayDown(PathfinderMob mob) {
            this.mob = mob;
        }

        @Override
        public boolean canUse() {
            return mob.getY() > CEILING;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            mob.setDeltaMovement(mob.getDeltaMovement().multiply(0.4, 0.0, 0.4).add(0.0, -0.45, 0.0));
        }
    }
}

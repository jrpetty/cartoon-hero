package com.cartoonhero;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;

/** Who a hero's shockwave and dash are allowed to hit. Heroes protect the innocent. */
public final class HeroTargets {
    private HeroTargets() {
    }

    /**
     * @param hitPlayers whether player-vs-player hits are allowed right now (config and server PvP)
     */
    public static boolean canHit(Player hero, LivingEntity target, boolean hitPlayers) {
        if (target == hero || !target.isAlive() || target.isSpectator() || target.isInvulnerable()) {
            return false;
        }
        if (target instanceof Player victim) {
            return hitPlayers && !victim.isCreative() && hero.canHarmPlayer(victim);
        }
        // Anyone's pet is off limits, even a hostile-classed one.
        if (target instanceof OwnableEntity pet && pet.getOwnerUUID() != null) {
            return false;
        }
        if (target.isAlliedTo(hero)) {
            return false;
        }
        // Calm neutral mobs (endermen, zombified piglins) are left alone; one stray slam
        // would otherwise turn a whole piglin horde against the player.
        if (target instanceof NeutralMob neutral && !neutral.isAngry()) {
            return false;
        }
        return target instanceof Enemy;
    }
}

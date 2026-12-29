package com.cartoonhero;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * The sights and sounds of every hero move, broadcast from the server so all
 * nearby players see the same show. Only vanilla sounds are used; each move
 * pairs two of them, re-pitched, into its own signature.
 */
final class HeroFx {
    private HeroFx() {
    }

    static void transform(ServerLevel level, Player hero) {
        double x = hero.getX(), y = hero.getY(), z = hero.getZ();
        // The flash is for onlookers: centred on the hero, it would fill their own
        // first-person view with a grey blob (they get speed lines on the HUD instead).
        for (ServerPlayer viewer : level.players()) {
            if (viewer != hero) {
                level.sendParticles(viewer, ParticleTypes.FLASH, false, x, y + 1.0, z, 1, 0.0, 0.0, 0.0, 0.0);
            }
        }
        // Bursts fly outward at waist height, so they never cross the hero's eyes either.
        ring(level, ModParticles.HERO_SPARKLE.get(), x, y + 0.9, z, 24, 0.35, 0.12);
        ring(level, ParticleTypes.FIREWORK, x, y + 0.5, z, 16, 0.25, 0.08);
        level.sendParticles(new SizedParticleOptions(ModParticles.SHOCKWAVE.get(), 2.5F), x, y + 0.05, z, 1, 0.0, 0.0, 0.0, 0.0);
        play(level, hero, SoundEvents.BEACON_ACTIVATE, 1.0F, 1.7F);
        play(level, hero, SoundEvents.PLAYER_LEVELUP, 0.8F, 1.3F);
    }

    static void powerDown(ServerLevel level, Player hero) {
        level.sendParticles(ParticleTypes.POOF, hero.getX(), hero.getY() + 1.0, hero.getZ(), 20, 0.3, 0.5, 0.3, 0.04);
        play(level, hero, SoundEvents.BEACON_DEACTIVATE, 0.8F, 1.6F);
    }

    static void doubleJump(ServerLevel level, Player hero) {
        // A puff ring pushed out under the feet, as if the hero kicked off the air itself.
        ring(level, ParticleTypes.CLOUD, hero.getX(), hero.getY(), hero.getZ(), 12, 0.18, -0.03);
        play(level, hero, SoundEvents.BREEZE_JUMP, 0.8F, 1.25F);
        play(level, hero, SoundEvents.PHANTOM_FLAP, 0.5F, 1.6F);
    }

    static void dash(ServerLevel level, Player hero) {
        level.sendParticles(ParticleTypes.SMALL_GUST, hero.getX(), hero.getY() + 0.9, hero.getZ(), 1, 0.0, 0.0, 0.0, 0.0);
        play(level, hero, SoundEvents.PLAYER_ATTACK_SWEEP, 0.8F, 1.4F);
        play(level, hero, SoundEvents.WIND_CHARGE_THROW, 0.7F, 1.2F);
    }

    static void dashTrail(ServerLevel level, Player hero) {
        level.sendParticles(ParticleTypes.CLOUD, hero.getX(), hero.getY() + 0.6, hero.getZ(), 2, 0.2, 0.3, 0.2, 0.01);
        level.sendParticles(ModParticles.HERO_SPARKLE.get(), hero.getX(), hero.getY() + 1.0, hero.getZ(), 2, 0.25, 0.4, 0.25, 0.02);
    }

    static void dashHit(ServerLevel level, Entity target) {
        // The word floats above the target's head, where its body can't hide it.
        double top = target.getY() + target.getBbHeight();
        level.sendParticles(new SizedParticleOptions(ModParticles.POW.get(), 0.55F), target.getX(), top + 0.6, target.getZ(), 1, 0.0, 0.0, 0.0, 0.0);
        level.sendParticles(ParticleTypes.CRIT, target.getX(), top - 0.4, target.getZ(), 10, 0.3, 0.3, 0.3, 0.3);
        play(level, target, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.0F, 1.1F);
    }

    static void poundStart(ServerLevel level, Player hero) {
        ring(level, ModParticles.HERO_SPARKLE.get(), hero.getX(), hero.getY() + 0.5, hero.getZ(), 12, 0.2, 0.05);
        play(level, hero, SoundEvents.MACE_SMASH_AIR, 0.9F, 0.7F);
    }

    static void poundTrail(ServerLevel level, Player hero) {
        // Above the head: the hero is falling away from the trail, never into it.
        level.sendParticles(ParticleTypes.CLOUD, hero.getX(), hero.getY() + 2.0, hero.getZ(), 1, 0.15, 0.1, 0.15, 0.0);
        level.sendParticles(ModParticles.HERO_SPARKLE.get(), hero.getX(), hero.getY() + 1.2, hero.getZ(), 1, 0.2, 0.2, 0.2, 0.0);
    }

    static void shockwave(ServerLevel level, Vec3 center, float radius, float power) {
        double x = center.x, y = center.y, z = center.z;
        // Above the hero's head: the slam is centred on them, so lower down their own body would cover it.
        level.sendParticles(new SizedParticleOptions(ModParticles.POW.get(), 0.8F + 0.3F * (power - 1.0F)), x, y + 2.6, z, 1, 0.0, 0.0, 0.0, 0.0);
        level.sendParticles(new SizedParticleOptions(ModParticles.SHOCKWAVE.get(), radius), x, y + 0.05, z, 1, 0.0, 0.0, 0.0, 0.0);
        level.sendParticles(ParticleTypes.EXPLOSION, x, y + 0.3, z, 1, 0.0, 0.0, 0.0, 0.0);
        BlockState ground = level.getBlockState(BlockPos.containing(x, y - 0.2, z));
        if (!ground.isAir() && ground.getRenderShape() != RenderShape.INVISIBLE) {
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground), x, y + 0.1, z,
                    (int) (radius * 12), radius * 0.4, 0.05, radius * 0.4, 0.15);
        }
        play(level, x, y, z, SoundEvents.MACE_SMASH_GROUND_HEAVY, 1.0F, 1.0F);
        play(level, x, y, z, SoundEvents.WIND_CHARGE_BURST.value(), 0.7F, 0.9F);
        // A quiet, high anvil clank is the comic "BONK" that makes it read as a cartoon.
        play(level, x, y, z, SoundEvents.ANVIL_LAND, 0.3F, 1.8F);
    }

    /**
     * {@code count} particles launched outward in a horizontal ring around a point.
     * With a count of 0, {@code sendParticles} treats the offset as a velocity
     * direction, scaled by {@code speed}.
     */
    private static void ring(ServerLevel level, ParticleOptions particle, double x, double y, double z,
                             int count, double speed, double lift) {
        for (int i = 0; i < count; i++) {
            float angle = i * Mth.TWO_PI / count;
            double dx = Mth.cos(angle), dz = Mth.sin(angle);
            level.sendParticles(particle, x + dx * 0.4, y, z + dz * 0.4, 0, dx, lift / speed, dz, speed);
        }
    }

    private static void play(ServerLevel level, Entity at, SoundEvent sound, float volume, float pitch) {
        play(level, at.getX(), at.getY(), at.getZ(), sound, volume, pitch);
    }

    private static void play(ServerLevel level, double x, double y, double z, SoundEvent sound, float volume, float pitch) {
        level.playSound(null, x, y, z, sound, SoundSource.PLAYERS, volume, pitch);
    }
}

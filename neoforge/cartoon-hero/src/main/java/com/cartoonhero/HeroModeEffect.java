package com.cartoonhero;

import java.util.Set;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.neoforge.common.EffectCure;

/**
 * Hero Mode: the transformation granted by the Hero Emblem.
 * <p>
 * Modelling it as a status effect means vanilla handles the timer, the HUD
 * icon, syncing to the owner and saving across relogs, while the attribute
 * modifiers below come and go with it. The abilities themselves check for
 * this effect before they fire.
 */
public class HeroModeEffect extends MobEffect {
    public HeroModeEffect() {
        super(MobEffectCategory.BENEFICIAL, 0xFFC21E);
        // Same top speed the old emblem gave (Speed II), so the upgrade never feels slower.
        addAttributeModifier(Attributes.MOVEMENT_SPEED, CartoonHero.id("effect.hero_mode.speed"),
                0.4, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        // A modest jump boost: the double jump carries the real height now.
        addAttributeModifier(Attributes.JUMP_STRENGTH, CartoonHero.id("effect.hero_mode.jump"),
                0.1, AttributeModifier.Operation.ADD_VALUE);
        // Covers the fall from the top of a double jump, but not from a cliff.
        addAttributeModifier(Attributes.SAFE_FALL_DISTANCE, CartoonHero.id("effect.hero_mode.safe_fall"),
                4.0, AttributeModifier.Operation.ADD_VALUE);
        // Heroes run straight up one-block ledges instead of hopping.
        addAttributeModifier(Attributes.STEP_HEIGHT, CartoonHero.id("effect.hero_mode.step"),
                0.5, AttributeModifier.Operation.ADD_VALUE);
    }

    /** Hero Mode sheds gold sparkles instead of the generic potion swirl, visible to everyone nearby. */
    @Override
    public ParticleOptions createParticleOptions(MobEffectInstance instance) {
        return ModParticles.HERO_AURA.get();
    }

    /** A transformation is not a potion: milk and totems must not cancel it. */
    @Override
    public void fillEffectCures(Set<EffectCure> cures, MobEffectInstance instance) {
    }
}

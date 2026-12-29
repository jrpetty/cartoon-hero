package com.cartoonhero;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.damagesource.DamageType;

/**
 * Damage types for hero moves, defined as data under {@code data/cartoonhero/damage_type}.
 * Both are tagged {@code minecraft:no_knockback} because the moves apply their own,
 * more cartoonish knockback.
 */
public final class ModDamageTypes {
    public static final ResourceKey<DamageType> GROUND_POUND = ResourceKey.create(Registries.DAMAGE_TYPE, CartoonHero.id("ground_pound"));
    public static final ResourceKey<DamageType> HERO_DASH = ResourceKey.create(Registries.DAMAGE_TYPE, CartoonHero.id("hero_dash"));

    private ModDamageTypes() {
    }
}

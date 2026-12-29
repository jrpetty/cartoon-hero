package com.cartoonhero;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.effect.MobEffect;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModEffects {
    public static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, CartoonHero.MODID);

    public static final DeferredHolder<MobEffect, HeroModeEffect> HERO_MODE = EFFECTS.register("hero_mode", HeroModeEffect::new);

    private ModEffects() {
    }
}

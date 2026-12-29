package com.cartoonhero;

import net.minecraft.advancements.CriterionTrigger;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModTriggers {
    public static final DeferredRegister<CriterionTrigger<?>> TRIGGERS = DeferredRegister.create(Registries.TRIGGER_TYPE, CartoonHero.MODID);

    public static final DeferredHolder<CriterionTrigger<?>, HeroMoveTrigger> HERO_MOVE = TRIGGERS.register("hero_move", HeroMoveTrigger::new);

    private ModTriggers() {
    }
}

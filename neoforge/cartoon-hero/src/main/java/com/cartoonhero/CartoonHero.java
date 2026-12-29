package com.cartoonhero;

import com.cartoonhero.network.ModNetwork;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTabs;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;

/**
 * NeoForge entrypoint for Cartoon Hero (Minecraft 1.21.1): a cartoon superhero
 * kit built around the Hero Emblem and the Hero Mode it grants.
 * <p>
 * Everything here is common to both sides; client-only wiring lives in
 * {@code com.cartoonhero.client.CartoonHeroClient} so a dedicated server never
 * loads a rendering class.
 */
@Mod(CartoonHero.MODID)
public class CartoonHero {
    public static final String MODID = "cartoonhero";

    public CartoonHero(IEventBus modBus, ModContainer container) {
        ModItems.ITEMS.register(modBus);
        ModBlocks.BLOCKS.register(modBus);
        ModCreativeTabs.TABS.register(modBus);
        ModEffects.EFFECTS.register(modBus);
        ModParticles.PARTICLES.register(modBus);
        ModAttachments.ATTACHMENTS.register(modBus);
        ModTriggers.TRIGGERS.register(modBus);

        modBus.addListener(ModNetwork::register);
        modBus.addListener(CartoonHero::addToVanillaTabs);
        container.registerConfig(ModConfig.Type.SERVER, HeroConfig.SPEC);

        HeroEvents.register(NeoForge.EVENT_BUS);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }

    // Players browse the vanilla tabs far more than mod tabs; list the kit there too.
    private static void addToVanillaTabs(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.COMBAT) {
            event.accept(ModItems.HERO_EMBLEM.get());
        } else if (event.getTabKey() == CreativeModeTabs.BUILDING_BLOCKS) {
            event.accept(ModBlocks.CARTOON_BRICKS_ITEM.get());
        }
    }
}

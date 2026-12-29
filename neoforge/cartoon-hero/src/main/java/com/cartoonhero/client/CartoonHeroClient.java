package com.cartoonhero.client;

import com.cartoonhero.CartoonHero;
import com.cartoonhero.client.particle.HeroParticles;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Client-only entrypoint. FML constructs it only on a physical client, which is
 * what keeps every rendering and input class off a dedicated server.
 */
@Mod(value = CartoonHero.MODID, dist = Dist.CLIENT)
public final class CartoonHeroClient {
    public CartoonHeroClient(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, HeroClientConfig.SPEC);
        // Both configs become editable from the Mods screen.
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);

        modBus.addListener(HeroParticles::registerProviders);
        modBus.addListener(HeroHud::registerLayers);
        modBus.addListener(HeroControls::registerKeys);
        modBus.addListener(HeroCapeLayer::addToPlayers);

        NeoForge.EVENT_BUS.addListener(HeroControls::onClientTick);
        NeoForge.EVENT_BUS.addListener(HeroCamera::onComputeAngles);
        NeoForge.EVENT_BUS.addListener(ClientHeroState::onLoggingOut);
        NeoForge.EVENT_BUS.addListener(HeroControls::onLoggingOut);
    }
}

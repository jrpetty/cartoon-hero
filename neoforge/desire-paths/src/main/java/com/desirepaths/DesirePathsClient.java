package com.desirepaths;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

/**
 * Client-only entrypoint: gives the mod a settings screen behind the Config
 * button in the Mods list, so a singleplayer world's settings can be tuned in
 * game without hunting for its TOML file.
 */
@Mod(value = DesirePaths.MODID, dist = Dist.CLIENT)
public final class DesirePathsClient {

    public DesirePathsClient(ModContainer container) {
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
    }
}

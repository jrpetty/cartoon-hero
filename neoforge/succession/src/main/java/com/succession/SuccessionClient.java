package com.succession;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

/**
 * Client-only entrypoint: adds a Config button to the mod list, so singleplayer worlds
 * can tune Succession without editing TOML. The mod itself needs nothing client-side.
 */
@Mod(value = SuccessionMod.MODID, dist = Dist.CLIENT)
public class SuccessionClient {

    public SuccessionClient(ModContainer container) {
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
    }
}

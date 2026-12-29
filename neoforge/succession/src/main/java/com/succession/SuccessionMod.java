package com.succession;

import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * NeoForge entrypoint for Succession — the wild slowly reclaims cleared land.
 * All of its work happens on the server.
 */
@Mod(SuccessionMod.MODID)
public class SuccessionMod {
    public static final String MODID = "succession";

    public SuccessionMod(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.SERVER, SuccessionConfig.SPEC);

        NeoForge.EVENT_BUS.addListener(this::onLevelTick);
        // Lowest priority, and cancelled events aren't delivered: we only see breaks that
        // actually happen, after claim/protection mods have had their say.
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, this::onBlockBreak);
        NeoForge.EVENT_BUS.addListener(this::onTagsUpdated);
        NeoForge.EVENT_BUS.addListener(this::onServerStopped);
    }

    private void onLevelTick(LevelTickEvent.Post event) {
        if (event.getLevel() instanceof ServerLevel level) {
            SuccessionEngine.onLevelTick(level);
            TreeReplanter.onLevelTick(level);
        }
    }

    private void onBlockBreak(BlockEvent.BreakEvent event) {
        // Fires before the block is removed, so the trunk above is still there to inspect.
        if (event.getLevel() instanceof ServerLevel level) {
            TreeReplanter.onLogBroken(level, event.getPos().immutable(), event.getState());
        }
    }

    private void onTagsUpdated(TagsUpdatedEvent event) {
        // Biome surveys depend on block tags; only the server's own reload may touch them
        // (a client receiving tags runs on another thread in singleplayer).
        if (event.getUpdateCause() == TagsUpdatedEvent.UpdateCause.SERVER_DATA_LOAD) {
            BiomeFlora.clearCache();
        }
    }

    private void onServerStopped(ServerStoppedEvent event) {
        BiomeFlora.clearCache(); // surveys hold that server's biome instances
    }
}

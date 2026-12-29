package com.desirepaths;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * NeoForge entrypoint for Desire Paths — the ground remembers where you walk.
 *
 * <p>Everything the mod does happens on the logical server; this class only
 * wires game events to {@link PathWear}.
 */
@Mod(DesirePaths.MODID)
public final class DesirePaths {
    public static final String MODID = "desirepaths";

    public DesirePaths(IEventBus modBus, ModContainer container) {
        TrailMarks.ATTACHMENTS.register(modBus);
        container.registerConfig(ModConfig.Type.SERVER, PathConfig.SPEC);
        modBus.addListener(ModConfigEvent.Loading.class, PathConfig::onConfigChanged);
        modBus.addListener(ModConfigEvent.Reloading.class, PathConfig::onConfigChanged);

        PathWear wear = new PathWear(PathConfig::rules);
        IEventBus game = NeoForge.EVENT_BUS;
        game.addListener(LevelTickEvent.Post.class, event -> {
            if (event.getLevel() instanceof ServerLevel level) {
                wear.onLevelTick(level);
            }
        });
        game.addListener(EntityTickEvent.Post.class, event -> wear.onEntityTick(event.getEntity()));
        game.addListener(ChunkEvent.Load.class, event -> {
            if (event.getLevel() instanceof ServerLevel level && event.getChunk() instanceof LevelChunk chunk) {
                wear.onChunkLoad(level, chunk);
            }
        });
        game.addListener(ChunkEvent.Unload.class, event -> {
            if (event.getLevel() instanceof ServerLevel level) {
                wear.onChunkUnload(level, event.getChunk().getPos());
            }
        });
        // Lowest priority, and never when cancelled: only a placement that really happened lets go of a spot.
        game.addListener(EventPriority.LOWEST, BlockEvent.EntityPlaceEvent.class, event -> {
            if (event.getLevel() instanceof ServerLevel level) {
                wear.onBlockPlaced(level, event.getPos());
            }
        });
        game.addListener(PlayerEvent.PlayerLoggedOutEvent.class, event -> wear.onPlayerLogout(event.getEntity()));
        game.addListener(LevelEvent.Unload.class, event -> {
            if (event.getLevel() instanceof ServerLevel level) {
                wear.onLevelUnload(level);
            }
        });
        game.addListener(ServerStoppedEvent.class, event -> wear.onServerStopped());
    }
}

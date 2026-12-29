package com.gadgets;

import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * Awards the Gadgeteer advancements that no vanilla trigger can see.
 *
 * <p>"Placed a hub" is a vanilla criterion; "linked sixteen gadgets to it" or
 * "read your base from a thousand blocks away" are moments only this mod's
 * code witnesses. Those advancements carry a single {@code minecraft:impossible}
 * criterion named {@code done}, and this grants it at the moment it happens.
 */
public final class GadgetAdvancements {
    public static final String PATCHED_IN = "patched_in";
    public static final String FULL_BOARD = "full_board";
    public static final String POCKET_BASE = "pocket_base";
    public static final String TRUST_ISSUES = "trust_issues";
    public static final String REMOTE_VIEWING = "remote_viewing";
    public static final String SPOOKY_ACTION = "spooky_action";
    public static final String OVERCLOCKED = "overclocked";

    /** Gadgets on one hub for {@link #FULL_BOARD}. */
    public static final int FULL_BOARD_LINKS = 16;
    /** Distance from the hub, in blocks, for {@link #REMOTE_VIEWING}. */
    public static final double REMOTE_VIEWING_DISTANCE = 1000.0;

    private GadgetAdvancements() {
    }

    public static void award(ServerPlayer player, String id) {
        MinecraftServer server = player.getServer();
        if (server == null) {
            return;
        }
        AdvancementHolder holder = server.getAdvancements()
                .get(ResourceLocation.fromNamespaceAndPath(Gadgets.MODID, "gadgeteer/" + id));
        if (holder != null) {
            player.getAdvancements().award(holder, "done");
        }
    }
}

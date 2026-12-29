package com.jrpetty.aztecabyss.round;

import com.jrpetty.aztecabyss.AztecAbyssConstants;
import com.jrpetty.aztecabyss.network.CombatFeedPayload;
import com.jrpetty.aztecabyss.network.CuePayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Tells each player's client what their hits did, so that it can say so.
 *
 * <p>Damage is worked out on the server and the client was never told: a hit
 * that did four and a hit that did forty looked and sounded the same. This
 * gathers what each player landed in a tick and sends it once at the end of it.
 */
@EventBusSubscriber(modid = AztecAbyssConstants.MOD_ID, bus = EventBusSubscriber.Bus.GAME)
public final class CombatFeed {

    /** More than this in one tick is a blur whatever is drawn; kills are never dropped. */
    private static final int MOST = 24;

    private static final Map<UUID, List<Integer>> PENDING = new HashMap<>();

    private CombatFeed() {
    }

    public static void hit(ServerPlayer player, Mob mob, float damage, int flags) {
        List<Integer> out = PENDING.computeIfAbsent(player.getUUID(), k -> new ArrayList<>());
        if (out.size() / 2 >= MOST && (flags & CombatFeedPayload.KILL) == 0) {
            return;
        }
        int all = flags | (mob.getPersistentData().getBoolean("aztecabyss_boss") ? CombatFeedPayload.BOSS : 0);
        out.add(mob.getId());
        out.add(CombatFeedPayload.pack(damage, all));
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (PENDING.isEmpty()) {
            return;
        }
        for (Map.Entry<UUID, List<Integer>> e : PENDING.entrySet()) {
            ServerPlayer p = event.getServer().getPlayerList().getPlayer(e.getKey());
            if (p != null) {
                PacketDistributor.sendToPlayer(p, new CombatFeedPayload(List.copyOf(e.getValue())));
            }
        }
        PENDING.clear();
    }

    /** Sends one of {@link CuePayload}'s beats to everybody in the dimension. */
    public static void cue(ServerLevel level, int cue, int entityId, double x, double y, double z,
                           float strength, int ticks) {
        PacketDistributor.sendToPlayersInDimension(level,
                new CuePayload(cue, entityId, x, y, z, strength, ticks));
    }
}

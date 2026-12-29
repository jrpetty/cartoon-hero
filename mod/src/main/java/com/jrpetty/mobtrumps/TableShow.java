package com.jrpetty.mobtrumps;

import com.jrpetty.mobtrumps.game.Battle;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerPlayer;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Puts a running game above the table it is being played at, so the people
 * around it have something to watch. Called with every state the players'
 * own screens are sent.
 */
public final class TableShow {

    /** Further than this from the table and the game is not being played at it. */
    private static final double NEAR_SQ = 64.0;
    private static final int IDLE_TICKS = 20 * 60 * 3;
    private static final int OVER_TICKS = 20 * 12;

    /** The table each player last sat down to. */
    private static final Map<UUID, GlobalPos> TABLES = new ConcurrentHashMap<>();

    private TableShow() {
    }

    static void satAt(ServerPlayer player, BlockPos pos) {
        TABLES.put(player.getUUID(), GlobalPos.of(player.level().dimension(), pos.immutable()));
    }

    /** Whether this player is at a table their game can be shown on. */
    static boolean atTable(ServerPlayer player) {
        return table(player) != null;
    }

    /** They have gone: take their game off the table with them. */
    static void leave(ServerPlayer player) {
        hide(player);
        TABLES.remove(player.getUUID());
    }

    private static DuelingTableBlockEntity table(ServerPlayer player) {
        GlobalPos at = player == null ? null : TABLES.get(player.getUUID());
        if (at == null || at.dimension() != player.level().dimension() || !player.level().isLoaded(at.pos())
                || at.pos().distToCenterSqr(player.position()) > NEAR_SQ) {
            return null;
        }
        return player.level().getBlockEntity(at.pos()) instanceof DuelingTableBlockEntity be
                && be.freeFor(player.getUUID()) ? be : null;
    }

    /**
     * Show a battle. {@code round} is the one just revealed, or null while a
     * stat is still being picked — in which case nothing about either card is
     * sent, because a bystander could simply read it out.
     */
    static void show(ServerPlayer player, Battle battle, Battle.RoundResult round, String left, String right,
                     Battle.Side matchWinner) {
        DuelingTableBlockEntity be = table(player);
        if (be == null) {
            return;
        }
        Battle.Side side = matchWinner != null ? matchWinner : round == null ? null : round.winner();
        int winner = side == null ? DuelingTableBlockEntity.WAITING
                : side == Battle.Side.PLAYER ? 0 : side == Battle.Side.CPU ? 1 : 2;
        boolean over = matchWinner != null;
        be.show(player.getUUID(), left, battle.playerCardCount(), round == null ? "" : round.playerCard().id(),
                right, battle.cpuCardCount(), round == null ? "" : round.cpuCard().id(),
                winner, over, over ? OVER_TICKS : IDLE_TICKS);
    }

    /** The game was left. One that reached its end keeps its last moment up for its few seconds. */
    static void hide(ServerPlayer player) {
        DuelingTableBlockEntity be = table(player);
        if (be != null && !be.over()) {
            be.hide();
        }
    }
}

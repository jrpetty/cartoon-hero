package com.jrpetty.mobtrumps;

import com.jrpetty.mobtrumps.game.Battle;
import com.jrpetty.mobtrumps.game.BattleItem;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

import java.util.Set;

/**
 * What the server's config makes of a battle, and how an item sounds when it is
 * used — the parts of the rules the CPU table, the campaign and the duel all
 * share, so none of them can drift into playing a different game.
 */
final class BattleRules {

    private BattleRules() {
    }

    /** Apply the server's settings to a freshly dealt battle. */
    static Battle apply(Battle battle) {
        battle.setAbilities(Config.CARD_ABILITIES.get());
        if (!Config.BATTLE_ITEMS.get()) {
            battle.setItems(Battle.Side.PLAYER, Set.of());
            battle.setItems(Battle.Side.CPU, Set.of());
        }
        return battle;
    }

    /**
     * Use the item in an ITEM action, if it is still aimed at the coming round.
     * Returns the item used, or null when nothing changed.
     */
    static BattleItem use(Battle battle, Battle.Side side, int code) {
        BattleItem[] all = BattleItem.values();
        int item = code & 7;
        if (code < 0 || item >= all.length || code / 8 != battle.getRound()) {
            return null;
        }
        return battle.useItem(side, all[item]) ? all[item] : null;
    }

    /** Vanilla's own sound for the item, turned well down. */
    static void sound(ServerPlayer player, BattleItem item) {
        if (item == null) {
            return;
        }
        SoundEvent event = switch (item) {
            case SPYGLASS -> SoundEvents.SPYGLASS_USE;
            case PEARL -> SoundEvents.ENDER_PEARL_THROW;
            case TOTEM -> SoundEvents.ENCHANTMENT_TABLE_USE;
            case TNT -> SoundEvents.FLINTANDSTEEL_USE;
        };
        player.playNotifySound(event, SoundSource.PLAYERS, 0.45F, 1.0F);
    }
}

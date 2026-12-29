package com.jrpetty.mobtrumps.game;

/**
 * The four items each side brings to a battle. Each can be used once a game,
 * and a side uses at most one a round, before the stat is played.
 *
 * <p>They are Minecraft's own items doing what they are known for, so the icon
 * is the explanation.
 */
public enum BattleItem {
    SPYGLASS("Spyglass", "See their card before you pick"),
    PEARL("Ender Pearl", "Send your card to the bottom and fight with your next one"),
    TOTEM("Totem", "Lose this round and you still keep your card"),
    TNT("TNT", "Double stakes: whoever loses this round gives up their next card too");

    public final String label;
    public final String text;

    BattleItem(String label, String text) {
        this.label = label;
        this.text = text;
    }
}

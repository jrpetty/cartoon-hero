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
    PEARL("Ender Pearl", "Swap your card for the next one in your hand"),
    TOTEM("Totem", "Keep your card even if you lose this round"),
    TNT("TNT", "Whoever loses this round loses their next card too");

    public final String label;
    public final String text;

    BattleItem(String label, String text) {
        this.label = label;
        this.text = text;
    }
}

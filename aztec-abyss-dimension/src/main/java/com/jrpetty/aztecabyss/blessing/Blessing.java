package com.jrpetty.aztecabyss.blessing;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import java.util.function.IntFunction;

/**
 * Every power a god can offer between rounds.
 *
 * <p>This is only the list: what each is called, who gives it, how rare it is,
 * how far it goes and how it reads at each rank. What they <em>do</em> is in
 * {@link Blessings}, and the figures in the two have to agree - the text here
 * is a promise.
 *
 * <p>The ordinal is what crosses the network and nothing is saved between runs,
 * so the order is free to change with the mod's version.
 */
public enum Blessing {

    // ---- Huitzilopochtli: more, and on fire
    SUNFORGED(God.SUN, Rarity.COMMON, 3, "Sun-Forged Edge", Items.GOLDEN_SWORD,
            r -> "Everything you strike takes " + r * 12 + "% more."),
    DAWNFIRE(God.SUN, Rarity.COMMON, 3, "Dawnfire", Items.BLAZE_POWDER,
            r -> "Your hits set them alight, and what burns takes " + r * 10 + "% more from you."),
    FLARE(God.SUN, Rarity.RARE, 3, "Solar Flare", Items.FIRE_CHARGE,
            r -> "Every " + (25 - r * 5) + "th kill goes off like a small sun."),
    FIFTH_SUN(God.SUN, Rarity.LEGENDARY, 1, "The Fifth Sun", Items.TOTEM_OF_UNDYING,
            r -> "The first blow that would end you does not. You rise at half health in a ring of fire."),

    // ---- Tlaloc: one hit becomes several
    THUNDERHEAD(God.STORM, Rarity.RARE, 3, "Thunderhead", Items.LIGHTNING_ROD,
            r -> (8 + r * 8) + "% of your hits leap to three more enemies nearby."),
    STATIC_SKIN(God.STORM, Rarity.COMMON, 3, "Static Skin", Items.PRISMARINE_CRYSTALS,
            r -> "Whatever hits you takes " + r * 4 + " back and is left slow."),
    RAINSTEP(God.STORM, Rarity.COMMON, 2, "Rainstep", Items.NAUTILUS_SHELL,
            r -> "Every kill sends you running: Speed " + (r == 1 ? "I" : "II") + " for three seconds."),
    WRATH(God.STORM, Rarity.LEGENDARY, 1, "Wrath of Tlaloc", Items.TRIDENT,
            r -> "Every eight seconds, lightning takes a quarter of the strongest thing near you. Bosses lose 4%."),

    // ---- Quetzalcoatl: faster
    SANDALS(God.WIND, Rarity.COMMON, 3, "Feathered Sandals", Items.RABBIT_FOOT,
            r -> "You move " + r * 8 + "% faster and never hurt yourself falling."),
    QUETZAL(God.WIND, Rarity.COMMON, 3, "Quetzal Strike", Items.FEATHER,
            r -> "You swing " + r * 12 + "% faster."),
    GALE(God.WIND, Rarity.RARE, 3, "Gale Shot", Items.SPECTRAL_ARROW,
            r -> "Arrows hit " + r * 25 + "% harder, and " + r * 25 + "% of them come back to you."),
    COIL(God.WIND, Rarity.LEGENDARY, 1, "Serpent's Coil", Items.BREEZE_ROD,
            r -> "Every third blow lands on everything within four blocks."),

    // ---- Tezcatlipoca: luck, and the dark
    MIRROR(God.NIGHT, Rarity.RARE, 3, "Obsidian Mirror", Items.ENDER_EYE,
            r -> (2 + r * 8) + "% chance to strike for double."),
    JAGUAR(God.NIGHT, Rarity.COMMON, 3, "The Jaguar Waits", Items.FLINT,
            r -> "Your first blow against anything unhurt lands " + r * 25 + "% harder."),
    SMOKE(God.NIGHT, Rarity.RARE, 3, "Veil of Smoke", Items.PHANTOM_MEMBRANE,
            r -> (2 + r * 6) + "% of the hits that should land on you do not."),
    EXECUTIONER(God.NIGHT, Rarity.LEGENDARY, 1, "The Flint Knife", Items.NETHERITE_AXE,
            r -> "Anything you leave under a quarter of its health dies there. Bosses take 40% more instead."),

    // ---- Mictlantecuhtli: the dead pay
    HARVEST(God.DEATH, Rarity.COMMON, 3, "Soul Harvest", Items.GHAST_TEAR,
            r -> "Every kill gives you back " + (r == 1 ? "a quarter of a heart." : r == 2 ? "half a heart." : "three quarters of a heart.")),
    RESERVE(God.DEATH, Rarity.COMMON, 3, "Bone Reserve", Items.BONE,
            r -> "+" + r * 2 + " hearts, for as long as the run lasts."),
    CHILL(God.DEATH, Rarity.COMMON, 3, "Grave Chill", Items.BLUE_ICE,
            r -> "Your hits slow them, and what is slowed hits you " + r * 10 + "% softer."),
    OSSUARY(God.DEATH, Rarity.LEGENDARY, 1, "The Ossuary", Items.SKELETON_SKULL,
            r -> "Every kill makes you 0.4% stronger for the rest of the run, up to double."),

    // ---- Xipe Totec: outlast it
    SECOND_SKIN(God.RENEWAL, Rarity.COMMON, 3, "Second Skin", Items.TURTLE_SCUTE,
            r -> "+" + r * 3 + " armour and +" + r + " toughness."),
    GOLDEN_FLESH(God.RENEWAL, Rarity.RARE, 3, "Golden Flesh", Items.GLISTERING_MELON_SLICE,
            r -> "Four seconds unhurt and you begin to heal: half a heart every "
                    + (r == 1 ? "two seconds." : r == 2 ? "second and a half." : "second.")),
    FIRST_FRUITS(God.RENEWAL, Rarity.COMMON, 3, "First Fruits", Items.GOLDEN_CARROT,
            r -> "Clearing a round feeds you, heals half your health and leaves " + r * 2 + " golden hearts."),
    BARGAIN(God.RENEWAL, Rarity.LEGENDARY, 1, "The Flayed Bargain", Items.NETHER_WART,
            r -> "Give up a quarter of your health. Strike for half as much again.");

    /** How often a blessing is offered, and what its card is framed in. */
    public enum Rarity {
        COMMON("COMMON", 0xFF9C97B4, 100),
        RARE("RARE", 0xFF5FC2FF, 46),
        LEGENDARY("LEGENDARY", 0xFFFFC94A, 9);

        private final String label;
        private final int colour;
        private final int weight;

        Rarity(String label, int colour, int weight) {
            this.label = label;
            this.colour = colour;
            this.weight = weight;
        }

        public String label() {
            return label;
        }

        public int colour() {
            return colour;
        }

        public int weight() {
            return weight;
        }
    }

    private final God god;
    private final Rarity rarity;
    private final int maxRank;
    private final String title;
    private final Item icon;
    private final IntFunction<String> text;

    Blessing(God god, Rarity rarity, int maxRank, String title, Item icon, IntFunction<String> text) {
        this.god = god;
        this.rarity = rarity;
        this.maxRank = maxRank;
        this.title = title;
        this.icon = icon;
        this.text = text;
    }

    public God god() {
        return god;
    }

    public Rarity rarity() {
        return rarity;
    }

    public int maxRank() {
        return maxRank;
    }

    public String title() {
        return title;
    }

    public Item icon() {
        return icon;
    }

    /** What it does at a rank, in the words on the card. */
    public String text(int rank) {
        return text.apply(Math.max(1, Math.min(maxRank, rank)));
    }

    public static Blessing byId(int id) {
        Blessing[] all = values();
        return id >= 0 && id < all.length ? all[id] : null;
    }
}

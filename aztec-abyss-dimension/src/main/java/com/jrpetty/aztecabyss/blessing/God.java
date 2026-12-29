package com.jrpetty.aztecabyss.blessing;

/**
 * The six who are listening.
 *
 * <p>Each has one idea and every blessing it gives is a version of it, so that
 * choosing between them is choosing how to fight and not which number to raise.
 * Four ranks with the same god is devotion, and devotion is answered.
 */
public enum God {

    SUN("HUITZILOPOCHTLI", "The Sun at War", 0xFFFFA63A,
            "Whatever dies burning bursts into flame."),
    STORM("TLALOC", "He Who Makes Things Grow", 0xFF56B8FF,
            "Your lightning leaps to three more."),
    WIND("QUETZALCOATL", "The Feathered Serpent", 0xFF63DB8A,
            "You reach a full block further."),
    NIGHT("TEZCATLIPOCA", "The Smoking Mirror", 0xFFB98AFF,
            "Critical blows strike for triple."),
    DEATH("MICTLANTECUHTLI", "Lord of the Dead", 0xFF8FE8DC,
            "Healing past full becomes a shield."),
    RENEWAL("XIPE TOTEC", "The Flayed One", 0xFFFF6A5A,
            "You take 15% less from everything.");

    /** Ranks with one god before it answers. */
    public static final int DEVOTION = 4;

    private final String title;
    private final String epithet;
    private final int colour;
    private final String devotion;

    God(String title, String epithet, int colour, String devotion) {
        this.title = title;
        this.epithet = epithet;
        this.colour = colour;
        this.devotion = devotion;
    }

    public String title() {
        return title;
    }

    public String epithet() {
        return epithet;
    }

    /** ARGB. */
    public int colour() {
        return colour;
    }

    /** What devotion to this god gives, in a sentence. */
    public String devotion() {
        return devotion;
    }

    /** The texture and file name. */
    public String key() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }
}

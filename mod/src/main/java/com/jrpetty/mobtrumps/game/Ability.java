package com.jrpetty.mobtrumps.game;

/**
 * What a card does in a battle besides carry six numbers. Every card has the
 * ability of its set, so a hand is worth more than the sum of its stats: a farm
 * is stronger as a herd, a zombie can be thrown into a bad round and walk back
 * out of it, an illager wants a round it is sure to win.
 *
 * <p>Ten, one per {@link Category}, each short enough to read on a card and
 * each doing one thing. They are deliberately weighted against the strength of
 * the set that carries them — farm animals have the weakest numbers in the
 * game and the best bonus, the bosses have the strongest and only take other
 * cards' abilities away.
 */
public enum Ability {
    HERD(Category.FARM, "Herd", "+1 for each other farm animal in your hand, up to +2",
            "Stronger with its herd",
            "..#...#../.##...##./.#######./.#.###.#./.#######./..#####../..#.#.#../..#####../...###..."),
    INSTINCT(Category.CREATURE, "Instinct", "+3 when the other side picked the stat",
            "+3 on their pick",
            "....#..../.#.###.#./.#.###.#./....#..../#..###..#/#.#####.#/..#####../..#####../...#.#..."),
    SUPPLY(Category.VILLAGE, "Supply", "When it wins, your next card fights at +3",
            "+3 for the next card",
            "....#..../...###.../..#####../.#######./...###.../...###.../...###.../...###.../.#######."),
    SLIPPERY(Category.AQUATIC, "Slippery", "The first time it loses, the next pick is still yours",
            "Keeps the next pick",
            "....#..../....#..../...###.../..#####../.##.####./.#.#####./.#######./..#####../...###..."),
    UNDYING(Category.UNDEAD, "Undying", "The first time it loses, it comes back to your hand",
            "Back to the hand",
            "..#####../.#######./.#..#..#./.#..#..#./.###.###./..#####../..#.#.#../..#####../........."),
    AMBUSH(Category.MONSTER, "Ambush", "+2 when you picked the stat",
            "+2 on its own pick",
            "#.......#/.#.....#./..#...#../...#.#.../....#..../...#.#.../.##...##./.##...##./#.......#"),
    BLINK(Category.END, "Blink", "Fights at +1 and wins every tie",
            "+1, and wins ties",
            "...###.../.##...##./#..###..#/#.#...#.#/#.#.#.#.#/#.#...#.#/#..###..#/.##...##./...###..."),
    SCORCH(Category.NETHER, "Scorch", "The card it faces fights at -1",
            "Theirs fought at -1",
            "....#..../...##..../...###.#./.#.####../.#######./.###.###./.##...##./..##.##../...###..."),
    RAID(Category.ILLAGER, "Raid", "When it wins, it takes their next card too",
            "Took another card",
            "..##.##../.#######./#########/###.#.###/##..#..##/#...#...#/....#..../....#..../....#...."),
    DREAD(Category.BOSS, "Dread", "The card it faces has no ability",
            "Silenced the other",
            "#...#...#/##.###.##/#########/#########/.#######./.#.###.#./.#######./..#.#.#../..#.#.#..");

    public final Category category;
    public final String label;
    /** The whole rule, for a tooltip. */
    public final String text;
    /** What it just did, for the moment it does it. */
    public final String did;
    /** Its emblem, {@link #EMBLEM} pixels square, row by row. */
    private final String emblem;

    public static final int EMBLEM = 9;

    Ability(Category category, String label, String text, String did, String emblem) {
        this.category = category;
        this.label = label;
        this.text = text;
        this.did = did;
        this.emblem = emblem;
    }

    /** Whether the emblem is inked at a pixel. */
    public boolean inked(int x, int y) {
        return emblem.charAt(y * (EMBLEM + 1) + x) == '#';
    }

    /** The most a herd can add, however many animals stand behind it. */
    public static final int HERD_MAX = 2;
    public static final int INSTINCT_BONUS = 3;
    public static final int AMBUSH_BONUS = 2;
    public static final int SUPPLY_BONUS = 3;
    public static final int SCORCH_PENALTY = 1;
    public static final int BLINK_BONUS = 1;

    private static final Ability[] BY_CATEGORY = new Ability[Category.values().length];

    static {
        for (Ability a : values()) {
            BY_CATEGORY[a.category.ordinal()] = a;
        }
    }

    public static Ability of(Category category) {
        return BY_CATEGORY[category.ordinal()];
    }

    public static Ability of(MobCard card) {
        return card == null ? null : of(card.category());
    }
}

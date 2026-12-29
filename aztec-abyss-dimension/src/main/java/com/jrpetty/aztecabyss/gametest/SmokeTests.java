package com.jrpetty.aztecabyss.gametest;

import com.jrpetty.aztecabyss.AztecAbyssConstants;
import com.jrpetty.aztecabyss.blessing.Blessing;
import com.jrpetty.aztecabyss.blessing.God;
import com.jrpetty.aztecabyss.engine.MapScan;
import com.jrpetty.aztecabyss.engine.Ruleset;
import com.jrpetty.aztecabyss.engine.RulesetLoader;
import com.jrpetty.aztecabyss.engine.Script;
import com.jrpetty.aztecabyss.maze.GrieverHoles;
import com.jrpetty.aztecabyss.maze.MazeBuilder;
import com.jrpetty.aztecabyss.maze.MazeData;
import com.jrpetty.aztecabyss.network.AbyssStatePayload;
import com.jrpetty.aztecabyss.network.BlessingOfferPayload;
import com.jrpetty.aztecabyss.network.BlessingStatePayload;
import com.jrpetty.aztecabyss.network.CombatFeedPayload;
import com.jrpetty.aztecabyss.network.CuePayload;
import com.jrpetty.aztecabyss.network.LeaderboardPayload;
import com.jrpetty.aztecabyss.network.MazeHubPayload;
import com.jrpetty.aztecabyss.network.MazeInductionPayload;
import com.jrpetty.aztecabyss.network.OpenMapPickerPayload;
import com.jrpetty.aztecabyss.network.TradeBoardPayload;
import com.jrpetty.aztecabyss.round.Omen;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The smoke tests: a real dedicated server boots this mod and asks it questions.
 *
 * <p>Until these existed nothing in this project had ever <em>run</em> before it
 * reached the live server. CI compiled the jar and a human read the bytecode;
 * the first process to actually load the mod, register its payloads, parse its
 * dimensions and read its rulesets was the production server, in front of the
 * players. Every category of error that reached them - a ruleset that silently
 * ran as the wrong mode, a payload whose two ends disagreed, a hold that zoomed
 * the camera - is a category a running server could have caught.
 *
 * <p>So the build now boots one. NeoForge's game-test server starts a headless
 * dedicated server with the mod installed, runs every method here, and exits
 * non-zero if any fails or if the boot itself throws. The jar is only published
 * if it comes back clean. The tests are deliberately about <em>facts</em> rather
 * than gameplay: does the data load, do the codecs round-trip, does the
 * geometry hold. Gameplay is what players are for; this is for never again
 * handing them something that could not have worked.
 *
 * <p>Compiled into the ordinary jar. NeoForge only discovers game tests when a
 * game-test server is running, so on a production server this class is inert.
 */
@GameTestHolder(AztecAbyssConstants.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SmokeTests {

    /**
     * A one-block structure of air: the tests need a template and want no world.
     *
     * <p>Bare name, not namespaced: the framework prefixes the holder's
     * namespace itself, and a namespaced value here became
     * {@code aztecabyss:aztecabyss:empty} and crashed the first run.
     */
    private static final String EMPTY = "empty";

    private SmokeTests() {
    }

    /**
     * The dimensions are defined and their types registered.
     *
     * <p>The game-test server cannot host them: vanilla builds its test world
     * from the flat preset with an empty level-stem registry on purpose, so a
     * datapack dimension never becomes a level there and asking
     * {@code getLevel} would fail on every mod ever written. What the boot
     * <em>does</em> do is load every dimension and dimension-type JSON into the
     * registries, fatally if one is malformed - so a broken file already fails
     * the run. This checks the rest: that each dimension file the mod ships is
     * present and names a dimension type that actually registered.
     */
    @GameTest(template = EMPTY)
    public static void dimensionsAreDefined(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var types = server.registryAccess().registryOrThrow(
                net.minecraft.core.registries.Registries.DIMENSION_TYPE);
        List<String> problems = new ArrayList<>();
        for (String name : new String[]{"abyss", "maze", "workshop"}) {
            var id = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(
                    AztecAbyssConstants.MOD_ID, name);
            if (!types.containsKey(id)) {
                problems.add("dimension type " + id + " did not register - check data/aztecabyss/dimension_type/" + name + ".json");
            }
            var file = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(
                    AztecAbyssConstants.MOD_ID, "dimension/" + name + ".json");
            if (server.getResourceManager().getResource(file).isEmpty()) {
                problems.add("dimension file " + file + " is missing from the jar");
            }
        }
        finish(helper, problems);
    }

    /**
     * Every shipped ruleset loads, with no unrecognised keys and no script
     * problems, and plays the mode it was written for.
     *
     * <p>This is the test that would have caught the Key Hunt running as a
     * default round-survival for weeks because its {@code mode} sat one level
     * too high in the file, and the linter that flagged seven valid keys as
     * unknown. A warning nobody reads is a warning that needs a machine.
     */
    @GameTest(template = EMPTY)
    public static void rulesetsLoadClean(GameTestHelper helper) {
        Map<String, Ruleset> all = RulesetLoader.all();
        List<String> problems = new ArrayList<>();
        if (all.size() < 8) {
            problems.add("expected the eight shipped rulesets, found " + all.size() + ": " + all.keySet());
        }
        for (Map.Entry<String, Ruleset> e : all.entrySet()) {
            for (String w : e.getValue().warnings) {
                problems.add(e.getKey() + ": unrecognised key " + w);
            }
            for (String w : Script.warnings(e.getKey())) {
                problems.add(e.getKey() + ": script: " + w);
            }
            if (e.getValue().title.isEmpty() || e.getValue().blurb.isEmpty()) {
                problems.add(e.getKey() + ": no title or blurb - the picker shows a file id");
            }
        }
        for (String freeMode : new String[]{"heist", "vault", "capture", "hunger", "keyhunt"}) {
            Ruleset r = all.get(AztecAbyssConstants.MOD_ID + ":" + freeMode);
            if (r != null && !r.free) {
                problems.add(freeMode + " is written as a free-mode game but did not parse as one");
            }
        }
        finish(helper, problems);
    }

    /** The maze's fixed geometry agrees with itself. */
    @GameTest(template = EMPTY)
    public static void mazeGeometryHolds(GameTestHelper helper) {
        List<String> problems = new ArrayList<>();
        for (int i = 0; i < GrieverHoles.COUNT; i++) {
            BlockPos h = GrieverHoles.hole(i);
            int cx = h.getX() / MazeData.CELL;
            int cz = h.getZ() / MazeData.CELL;
            if (MazeData.inGlade(cx, cz)) {
                problems.add("Griever hole " + i + " is inside the Glade at cell " + cx + "," + cz);
            }
            if (h.getX() < 0 || h.getZ() < 0 || h.getX() >= MazeData.SPAN || h.getZ() >= MazeData.SPAN) {
                problems.add("Griever hole " + i + " is off the map at " + h);
            }
        }
        for (int d = 0; d < MazeBuilder.DOOR_CELLS.length; d++) {
            int[] door = MazeBuilder.DOOR_CELLS[d];
            boolean onRim = door[0] == MazeData.GLADE_MIN_CELL - 1 || door[0] == MazeData.GLADE_MAX_CELL + 1
                    || door[1] == MazeData.GLADE_MIN_CELL - 1 || door[1] == MazeData.GLADE_MAX_CELL + 1;
            if (!onRim) {
                problems.add("door " + d + " at cell " + door[0] + "," + door[1] + " is not on the Glade rim");
            }
        }
        for (MazeData.Layout layout : MazeData.layouts()) {
            if (MazeData.exit(layout.exit()) == null) {
                problems.add("layout " + layout + " names exit \"" + layout.exit() + "\" which does not exist");
            }
        }
        // Nothing that is put in the maze stands on anything else that is.
        for (int i = 0; i < GrieverHoles.COUNT; i++) {
            BlockPos h = GrieverHoles.hole(i);
            int cx = h.getX() / MazeData.CELL;
            int cz = h.getZ() / MazeData.CELL;
            if (com.jrpetty.aztecabyss.maze.MazePlan.courtAt(cx, cz) >= 0
                    || com.jrpetty.aztecabyss.maze.MazePlan.roadAt(cx, cz) == 1
                    || com.jrpetty.aztecabyss.maze.DeadGlade.coversCell(cx, cz)) {
                problems.add("Griever hole " + i + " is in a court, a road or the Dead Glade at " + cx + "," + cz);
            }
        }
        finish(helper, problems);
    }

    /**
     * Every cell can be got to on any day, and every day has a way out from all
     * four doors. A hundred and twenty days is more than any game can open on
     * and still have left to run.
     */
    @GameTest(template = EMPTY)
    public static void everyMazeDayCanBeSolved(GameTestHelper helper) {
        List<String> problems = new ArrayList<>();
        MazeData.load();
        java.util.BitSet seen = new java.util.BitSet();
        java.util.ArrayDeque<int[]> queue = new java.util.ArrayDeque<>();
        int[] start = MazeBuilder.DOOR_CELLS[0];
        queue.add(start);
        seen.set(start[1] * MazeData.GRID + start[0]);
        while (!queue.isEmpty()) {
            int[] c = queue.poll();
            for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                int x = c[0] + d[0];
                int z = c[1] + d[1];
                if (MazeData.isOpen(c[0], c[1], x, z, null) && !MazeData.inGlade(x, z)
                        && !com.jrpetty.aztecabyss.maze.DeadGlade.coversCell(x, z)
                        && !seen.get(z * MazeData.GRID + x)) {
                    seen.set(z * MazeData.GRID + x);
                    queue.add(new int[]{x, z});
                }
            }
        }
        for (int x = 0; x < MazeData.GRID; x++) {
            for (int z = 0; z < MazeData.GRID; z++) {
                if (!seen.get(z * MazeData.GRID + x) && !MazeData.inGlade(x, z)
                        && !com.jrpetty.aztecabyss.maze.DeadGlade.coversCell(x, z) && problems.size() < 20) {
                    problems.add("cell " + x + "," + z + " cannot be got to with every moving wall shut");
                }
            }
        }
        for (int day = 0; day < 120; day++) {
            String exit = com.jrpetty.aztecabyss.maze.MazeDoors.exitOn(day);
            MazeData.Layout layout = new MazeData.Layout("day " + day, exit, 0,
                    List.copyOf(com.jrpetty.aztecabyss.maze.MazeDoors.dayState(day)));
            for (int[] door : MazeBuilder.DOOR_CELLS) {
                if (!MazeData.exitReachable(layout, door[0], door[1])) {
                    problems.add("day " + day + ": " + exit + " cannot be reached from " + door[0] + "," + door[1]);
                }
            }
        }
        finish(helper, problems);
    }

    /**
     * Every hand-written payload codec decodes what it encodes.
     *
     * <p>A payload's two ends are written by the same person on the same day
     * and can still disagree - a field added to the record and not the codec,
     * a list where a byte array was meant. The client finds out with a
     * disconnect. This finds out first.
     */
    @GameTest(template = EMPTY)
    public static void payloadsRoundTrip(GameTestHelper helper) {
        List<String> problems = new ArrayList<>();
        var access = helper.getLevel().registryAccess();

        MazeHubPayload hub = new MazeHubPayload(new byte[]{1, 2, 3}, new byte[]{4}, new byte[0],
                List.of("IV|§bRunner|2|41"), List.of(123456789L, -5L));
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), access);
        MazeHubPayload.STREAM_CODEC.encode(buf, hub);
        MazeHubPayload hub2 = MazeHubPayload.STREAM_CODEC.decode(buf);
        if (!hub2.roster().equals(hub.roster()) || !hub2.waypoints().equals(hub.waypoints())
                || hub2.glade().length != 3 || hub2.mine().length != 1 || hub2.marks().length != 0) {
            problems.add("MazeHubPayload did not round-trip");
        }

        MazeInductionPayload ind = new MazeInductionPayload(List.of("runner|§bRunner|b|d|t|p", "x|y|z|w|v|u"));
        buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), access);
        MazeInductionPayload.STREAM_CODEC.encode(buf, ind);
        if (!MazeInductionPayload.STREAM_CODEC.decode(buf).cards().equals(ind.cards())) {
            problems.add("MazeInductionPayload did not round-trip");
        }

        var maze = new com.jrpetty.aztecabyss.network.MazeStatePayload(3, 1200, 12000, 6000, true, 21, "Runner", 4,
                1, 3, -1, 12, 95, 40, 6, 14, 31, 22, 600, true, 8, 2, new BlockPos(-3, 61, 412).asLong());
        buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), access);
        com.jrpetty.aztecabyss.network.MazeStatePayload.STREAM_CODEC.encode(buf, maze);
        if (!com.jrpetty.aztecabyss.network.MazeStatePayload.STREAM_CODEC.decode(buf).equals(maze)) {
            problems.add("MazeStatePayload did not round-trip");
        }

        OpenMapPickerPayload pick = new OpenMapPickerPayload(1, List.of(3, 0, 7),
                List.of("m|Map|HARD|blurb|author|The Heist|three idols"));
        buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), access);
        OpenMapPickerPayload.STREAM_CODEC.encode(buf, pick);
        OpenMapPickerPayload pick2 = OpenMapPickerPayload.STREAM_CODEC.decode(buf);
        if (pick2.currentChoice() != 1 || !pick2.bestRounds().equals(pick.bestRounds())
                || !pick2.customMaps().equals(pick.customMaps())
                || !OpenMapPickerPayload.field(pick2.customMaps().get(0), 5).equals("The Heist")) {
            problems.add("OpenMapPickerPayload did not round-trip");
        }

        LeaderboardPayload lb = new LeaderboardPayload(List.of("r1", "r2"), List.of("l"), List.of("run|x"));
        buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), access);
        LeaderboardPayload.STREAM_CODEC.encode(buf, lb);
        LeaderboardPayload lb2 = LeaderboardPayload.STREAM_CODEC.decode(buf);
        if (!lb2.rows().equals(lb.rows()) || !lb2.labels().equals(lb.labels()) || !lb2.runs().equals(lb.runs())) {
            problems.add("LeaderboardPayload did not round-trip");
        }

        TradeBoardPayload tb = new TradeBoardPayload("runner", "§bRunner", "body\n\nmore", "IV", "");
        buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), access);
        TradeBoardPayload.STREAM_CODEC.encode(buf, tb);
        if (!TradeBoardPayload.STREAM_CODEC.decode(buf).equals(tb)) {
            problems.add("TradeBoardPayload did not round-trip");
        }
        finish(helper, problems);
    }

    /** The map validator runs against real chunks and notices an empty map. */
    @GameTest(template = EMPTY)
    public static void mapScanNoticesMissingSpawn(GameTestHelper helper) {
        BoundingBox box = new BoundingBox(helper.absolutePos(BlockPos.ZERO)).inflatedBy(3);
        List<String> problems = MapScan.validate(MapScan.scan(helper.getLevel(), box));
        boolean saidSo = problems.stream().anyMatch(p -> p.contains("[Spawn]"));
        if (!saidSo) {
            helper.fail("MapScan.validate on an empty box did not report the missing [Spawn]: " + problems);
            return;
        }
        helper.succeed();
    }

    /** The round's messages: the packed ones above all, where a wrong shift is silent. */
    @GameTest(template = EMPTY)
    public static void runPayloadsRoundTrip(GameTestHelper helper) {
        List<String> problems = new ArrayList<>();
        var access = helper.getLevel().registryAccess();
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), access);

        BlessingOfferPayload offer = new BlessingOfferPayload(List.of(1, 90, 191), 2, 700, true);
        BlessingOfferPayload.STREAM_CODEC.encode(buf, offer);
        if (!BlessingOfferPayload.STREAM_CODEC.decode(buf).equals(offer)) {
            problems.add("BlessingOfferPayload did not round-trip");
        }
        BlessingStatePayload state = new BlessingStatePayload(List.of(9, 18), true);
        BlessingStatePayload.STREAM_CODEC.encode(buf, state);
        if (!BlessingStatePayload.STREAM_CODEC.decode(buf).equals(state)) {
            problems.add("BlessingStatePayload did not round-trip");
        }

        for (float strength : new float[]{0.0F, 0.35F, 1.0F}) {
            CuePayload cue = new CuePayload(CuePayload.BOSS_WINDUP, -1, 2000.5, 71.0, -49.5, strength, 34);
            CuePayload.STREAM_CODEC.encode(buf, cue);
            CuePayload back = CuePayload.STREAM_CODEC.decode(buf);
            if (!back.equals(cue) || back.ticks() != 34 || Math.abs(back.strength() - strength) > 0.01F) {
                problems.add("CuePayload lost something at strength " + strength + ": " + back.strength() + ", " + back.ticks());
            }
        }

        for (float damage : new float[]{0.25F, 7.5F, 1024.0F, 50_000.0F}) {
            int packed = CombatFeedPayload.pack(damage, CombatFeedPayload.CRIT | CombatFeedPayload.BOSS);
            if (CombatFeedPayload.damage(packed) != damage
                    || CombatFeedPayload.flags(packed) != (CombatFeedPayload.CRIT | CombatFeedPayload.BOSS)) {
                problems.add("a hit of " + damage + " reads back as " + CombatFeedPayload.damage(packed));
            }
        }
        // A one-shot from the tour, or a mod with silly numbers, must clamp and not wrap.
        if (CombatFeedPayload.damage(CombatFeedPayload.pack(Float.MAX_VALUE, 0)) < 900.0F) {
            problems.add("an enormous hit wrapped round to a small one");
        }

        for (Omen omen : Omen.values()) {
            for (boolean boss : new boolean[]{false, true}) {
                AbyssStatePayload p = new AbyssStatePayload(true, 7, false, 12,
                        AbyssStatePayload.pack(3, 4, 1, boss, omen.ordinal()), 3);
                AbyssStatePayload.STREAM_CODEC.encode(buf, p);
                p = AbyssStatePayload.STREAM_CODEC.decode(buf);
                if (p.boss() != boss || Omen.byId(p.omen()) != omen || p.playersUp() != 3
                        || p.playersTotal() != 4 || p.mapOrdinal() != 1) {
                    problems.add("the HUD's packed word confuses " + omen + " / boss " + boss);
                }
            }
        }
        finish(helper, problems);
    }

    /** Every card can be printed at every rank, and every omen can be rolled and drawn. */
    @GameTest(template = EMPTY)
    public static void blessingsAndOmensAreWhole(GameTestHelper helper) {
        List<String> problems = new ArrayList<>();
        for (Blessing b : Blessing.values()) {
            if (b.maxRank() < 1 || b.maxRank() > 7) {
                problems.add(b + " has " + b.maxRank() + " ranks; a card travels with three bits for it");
            }
            for (int r = 1; r <= b.maxRank(); r++) {
                String text = b.text(r);
                if (text == null || text.isBlank()) {
                    problems.add(b + " says nothing at rank " + r);
                } else if (text.length() > 150) {
                    problems.add(b + " runs off its card at rank " + r + ": " + text.length() + " letters");
                }
            }
            if (Blessing.byId(b.ordinal()) != b) {
                problems.add(b + " does not come back from its own number");
            }
        }
        for (God g : God.values()) {
            int ranks = 0;
            for (Blessing b : Blessing.values()) {
                ranks += b.god() == g ? b.maxRank() : 0;
            }
            if (ranks < God.DEVOTION) {
                problems.add(g + " has " + ranks + " ranks to give and asks " + God.DEVOTION + " for devotion");
            }
        }
        var rng = net.minecraft.util.RandomSource.create(5L);
        java.util.Set<Omen> seen = java.util.EnumSet.noneOf(Omen.class);
        Omen last = Omen.NONE;
        for (int i = 0; i < 400; i++) {
            Omen o = Omen.roll(rng, 12, last);
            if (o == last) {
                problems.add(o + " fell twice running");
                break;
            }
            seen.add(o);
            last = o;
        }
        if (seen.size() != Omen.values().length - 1 || seen.contains(Omen.NONE)) {
            problems.add("four hundred omens only ever came up " + seen);
        }
        finish(helper, problems);
    }

    /** The Maze's sun only ever goes forward, is down when the doors meet and stays down until near dawn. */
    @GameTest(template = EMPTY)
    public static void theMazeIsDarkWhenItSeals(GameTestHelper helper) {
        List<String> problems = new ArrayList<>();
        var clock = new com.jrpetty.aztecabyss.maze.MazeClock();
        int day = com.jrpetty.aztecabyss.maze.MazeClock.dayTicks();
        int all = com.jrpetty.aztecabyss.maze.MazeClock.cycleTicks();
        long before = -1L;
        for (int t = 0; t < all; t++) {
            long sky = clock.skyTime();
            if (sky < before || sky > 24000L) {
                problems.add("the sky went from " + before + " to " + sky + " at tick " + t);
                break;
            }
            if (before >= 0L && sky - before > 40L) {
                problems.add("the sky jumped from " + before + " to " + sky + " at tick " + t);
                break;
            }
            if (t == day && sky < 13000L) {
                problems.add("the doors seal at " + sky + ", with the sun still up");
            }
            before = sky;
            clock.advance(1);
        }
        finish(helper, problems);
    }

    private static void finish(GameTestHelper helper, List<String> problems) {
        if (problems.isEmpty()) {
            helper.succeed();
        } else {
            helper.fail(String.join("\n", problems));
        }
    }
}

package com.jrpetty.aztecabyss.client.tour;

import com.jrpetty.aztecabyss.client.ClientMazeState;
import com.jrpetty.aztecabyss.maze.DeadGlade;
import com.jrpetty.aztecabyss.maze.GladeLand;
import com.jrpetty.aztecabyss.maze.GrieverHoles;
import com.jrpetty.aztecabyss.maze.MazeBuilder;
import com.jrpetty.aztecabyss.maze.MazeCharts;
import com.jrpetty.aztecabyss.maze.MazeClock;
import com.jrpetty.aztecabyss.maze.MazeData;
import com.jrpetty.aztecabyss.maze.MazeDoors;
import com.jrpetty.aztecabyss.maze.MazeInspector;
import com.jrpetty.aztecabyss.maze.MazeLight;
import com.jrpetty.aztecabyss.maze.MazePlan;
import com.jrpetty.aztecabyss.maze.MazeRaid;
import com.jrpetty.aztecabyss.maze.MazeRuntime;
import com.jrpetty.aztecabyss.maze.PortalAnnex;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

/**
 * The Maze's part of the tour: every block of it looked at, every way out of it
 * walked to, every section photographed, and three nights lived through.
 *
 * <p>The maze is built by arithmetic, so a mistake in it is made hundreds of
 * times at once and usually somewhere nobody was looking. This looks. It fails
 * the tour on a lantern with nothing over it as readily as on a gate that cannot
 * be reached, and it says where.
 */
final class MazeTour {

    private MazeTour() {
    }

    // ------------------------------------------------------------------
    // The inspector
    // ------------------------------------------------------------------

    /** One inspection, spread over as many ticks as it takes. */
    private static final class Inspection {
        final String name;
        final boolean everyExit;
        final Deque<MazeData.Layout> left = new ArrayDeque<>();
        MazeData.Layout real;
        MazeData.Layout standing;
        MazeInspector.Survey survey;
        int faults;
        int mazes;
        volatile boolean done;

        Inspection(String name, boolean everyExit) {
            this.name = name;
            this.everyExit = everyExit;
        }

        void begin(ServerPlayer sp) {
            ServerLevel level = sp.serverLevel();
            real = MazeRuntime.todaysLayout(level);
            if (real == null) {
                throw new IllegalStateException("the maze has no layout today");
            }
            left.add(real);
            if (everyExit) {
                // Days off the calendar until every gate has had its turn, and never
                // fewer than ten, because what is being tested is the walls moving.
                Set<String> exits = new HashSet<>();
                exits.add(real.exit());
                for (int page = 0; page < 60 && (exits.size() < PortalAnnex.EXIT_IDS.length || left.size() < 10); page++) {
                    if (exits.add(MazeDoors.exitOn(page)) || left.size() < 10 - (PortalAnnex.EXIT_IDS.length - exits.size())) {
                        left.add(new MazeData.Layout("doors_day_" + page, MazeDoors.exitOn(page), 0,
                                List.copyOf(MazeDoors.dayState(page))));
                    }
                }
                if (exits.size() < PortalAnnex.EXIT_IDS.length) {
                    say(level, List.of("only " + exits.size() + " of the exits come up in sixty days"), 0);
                }
            }
            standing = left.poll();
            survey = new MazeInspector.Survey(level);
        }

        void work(ServerPlayer sp) {
            if (done || survey == null || !survey.step(72)) {
                return;
            }
            ServerLevel level = sp.serverLevel();
            List<String> found = new ArrayList<>(survey.faults());
            int extra = survey.faultCount() - found.size();
            found.addAll(MazeInspector.walk(level, standing));
            say(level, found, extra);
            mazes++;
            standing = left.poll();
            if (standing != null) {
                MazeRuntime.applyLayout(level, standing);
                survey = new MazeInspector.Survey(level);
                return;
            }
            if (mazes > 1) {
                MazeRuntime.applyLayout(level, real);
            }
            if (faults > 0) {
                ClientTour.fail(name, faults + " things wrong with the maze over " + mazes + " days of it");
            }
            done = true;
        }

        private void say(ServerLevel level, List<String> found, int extra) {
            faults += found.size() + extra;
            ClientTour.note("LOOKED  " + name + "  " + (standing == null ? "" : standing.name() + " by " + standing.exit())
                    + ": " + (survey == null ? 0 : survey.looked()) + " blocks, " + (found.size() + extra) + " wrong");
            for (String f : found.subList(0, Math.min(found.size(), 70))) {
                ClientTour.note("  FAULT " + f);
            }
        }
    }

    /**
     * Looks at every block and walks to every cell.
     *
     * @param everyExit also stands up other days of the calendar, one for each way
     *                  out, and does it again for every one of them
     */
    static void inspect(String name, boolean everyExit) {
        Inspection job = new Inspection(name, everyExit);
        ClientTour.step(name + " [tour looks at every block]")
                .act(mc -> ClientTour.server(name, job::begin))
                .every(2, mc -> ClientTour.server(name, job::work))
                .until(() -> job.done, everyExit ? 24000 : 5000).hold(10);
    }

    /** Gives the light time to follow the walls, and fails if it has not. */
    static void lit(String name) {
        int[] looks = {0};
        long[] rest = {0L};
        boolean[] over = {false};
        MazeLight.Sweep[] sweep = {null};
        ClientTour.step(name + " [tour looks for dark places]").every(2, mc -> ClientTour.server(name, sp -> {
            long now = sp.serverLevel().getGameTime();
            if (over[0] || now < rest[0]) {
                return;
            }
            if (sweep[0] == null) {
                sweep[0] = new MazeLight.Sweep(sp.serverLevel());
            }
            if (!sweep[0].step(24)) {
                return;
            }
            List<String> found = sweep[0].found();
            long each = sweep[0].microsEach();
            sweep[0] = null;
            looks[0]++;
            if (!found.isEmpty() && looks[0] < 4) {
                // Not always a fault: something may have only just moved.
                ClientTour.note("LOOKED  " + name + ": " + found.size() + " chunks lit wrongly at look " + looks[0]
                        + ", " + found.get(0));
                rest[0] = now + 60L;
                return;
            }
            ClientTour.note("LOOKED  " + name + ": " + found.size() + " chunks lit wrongly after "
                    + looks[0] + " looks, " + each + " microseconds each");
            for (String f : found.subList(0, Math.min(found.size(), 40))) {
                ClientTour.note("  FAULT " + f);
            }
            if (!found.isEmpty()) {
                ClientTour.fail(name, "the light is wrong in " + found.size() + " chunks");
            }
            over[0] = true;
        })).until(() -> over[0], 6000);
    }

    /** The same question of what this client is drawing, near enough to be in a picture. */
    private static BooleanSupplier litHere(String name) {
        int[] ticks = {0};
        boolean[] good = {false};
        return () -> {
            Minecraft mc = Minecraft.getInstance();
            if (good[0] || ++ticks[0] < 60 || ticks[0] % 10 != 0) {
                return good[0];
            }
            BlockPos at = mc.player.blockPosition();
            List<String> found = MazeLight.near(mc.level, at, 40);
            // And everything drawn that is going to be.
            if (!mc.levelRenderer.hasRenderedAllSections()) {
                if (ticks[0] < 500) {
                    return false;
                }
                ClientTour.note("LOOKED  " + name + ": still drawing after 500 ticks");
            }
            good[0] = found.isEmpty();
            if (!good[0] && ticks[0] == 590) {
                for (String f : found) {
                    ClientTour.note("  FAULT " + name + " as drawn, " + f);
                }
            } else if (good[0] && ticks[0] > 60) {
                ClientTour.note("LOOKED  " + name + ": lit after " + ticks[0] + " ticks");
            }
            if (good[0]) {
                for (var e : mc.level.entitiesForRendering()) {
                    if (e != mc.player && e.distanceToSqr(mc.player) < 24 * 24) {
                        ClientTour.note("NEAR  " + name + ": " + e.getType().toShortString() + " at "
                                + e.blockPosition().toShortString());
                    }
                }
            }
            return good[0];
        };
    }

    /** How far the picture goes, and how far the server sends it. One without the other is half a picture. */
    static void see(Minecraft mc, int chunks) {
        mc.options.renderDistance().set(chunks);
        mc.options.broadcastOptions();
    }

    // ------------------------------------------------------------------
    // Asking the server something
    // ------------------------------------------------------------------

    private static volatile boolean answer;

    /** Fails unless the server says yes within the time given. */
    private static ClientTour.Step check(String name, int ticks, Predicate<ServerPlayer> ask) {
        return ClientTour.step(name).act(mc -> answer = false)
                .every(10, mc -> ClientTour.server(name, sp -> answer |= ask.test(sp)))
                .until(() -> answer, ticks);
    }

    private static void toPhase(ServerPlayer sp, int phase) {
        MazeClock clock = MazeClock.get(sp.serverLevel());
        if (phase > clock.phase()) {
            clock.advance(phase - clock.phase());
        }
    }

    private static boolean dayIs(int day) {
        return ClientMazeState.active() && ClientMazeState.state().day() == day
                && ClientMazeState.state().doorsOpen();
    }

    // ------------------------------------------------------------------
    // Photographs
    // ------------------------------------------------------------------

    /** Hangs the camera somewhere. */
    private static ClientTour.Step picture(String name, String shot, java.util.function.Consumer<ServerPlayer> where) {
        return picture(name, shot, 70, where);
    }

    /** @param wide how much of it to get in, top to bottom, in degrees */
    private static ClientTour.Step picture(String name, String shot, int wide,
                                           java.util.function.Consumer<ServerPlayer> where) {
        return ClientTour.step(name + " [tour flies]").act(mc -> {
            mc.options.hideGui = true;
            mc.options.fov().set(wide);
            ClientTour.server(name, sp -> {
                sp.setGameMode(GameType.SPECTATOR);
                where.accept(sp);
            });
        }).until(litHere(name), 600).hold(130).shot(shot);
    }

    /** Points the camera at something. */
    private static void aim(ServerPlayer sp, double x, double y, double z, double tx, double ty, double tz) {
        double dx = tx - x;
        double dz = tz - z;
        // The camera is at head height, not at the feet it is put down by.
        double eye = sp.getEyeHeight();
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(ty - y, Math.hypot(dx, dz)));
        ClientTour.look(sp, x, y - eye, z, yaw, pitch);
    }

    /**
     * Where to stand to get each landmark in: along, up and across from the corner
     * of its court, and how far up it to look. Most are taken from inside the stone
     * of a corner, which a spectator can see out of, because these are up to thirty
     * blocks tall and the courts are sixteen across. Where that shows the insides
     * of walls, it is left out here and worked out by {@link #stand}.
     */
    private static final double[][] STAND = {
            {17.2, 7.0, 17.2, 10.0}, {13.6, 7.5, 17.2, 11.5}, null, {0.9, 3.0, 10.6, 7.5},
            {17.2, 9.0, 17.2, 7.5}, null, {17.2, 8.5, 17.2, 9.5}, {17.2, 6.0, 17.2, 10.0}};

    /** Somewhere on the floor side of the walls with a clear view of whatever is in the middle. */
    private static double[] stand(ServerPlayer sp, double x, double z) {
        ServerLevel level = sp.serverLevel();
        double[] best = null;
        double most = -1;
        Vec3 middle = new Vec3(x + 9.0, MazeData.FLOOR_Y, z + 9.0);
        for (int lx = 1; lx <= 16; lx++) {
            for (int lz = 1; lz <= 16; lz++) {
                for (int h = 3; h <= 9; h += 3) {
                    Vec3 eye = new Vec3(x + lx + 0.5, MazeData.FLOOR_Y + h + 0.5, z + lz + 0.5);
                    double far = Math.hypot(lx - 8.5, lz - 8.5);
                    BlockPos at = BlockPos.containing(eye);
                    if (far < 6.5 || !level.getBlockState(at).isAir()
                            || Direction.stream().anyMatch(d -> !level.getBlockState(at.relative(d)).isAir())) {
                        continue;
                    }
                    Vec3 across = new Vec3(-(lz - 8.5) / far, 0, (lx - 8.5) / far);
                    double score = far * 0.5;
                    for (int side = -4; side <= 4; side += 2) {
                        for (int up = 2; up <= 14; up += 3) {
                            Vec3 to = middle.add(across.scale(side)).add(0, up, 0);
                            score += clear(sp, eye, to) >= to.distanceTo(eye) - 5.0 ? 0.4 : 0.0;
                        }
                    }
                    if (score > most) {
                        most = score;
                        best = new double[]{lx + 0.5, h + 0.5, lz + 0.5, 8.5};
                    }
                }
            }
        }
        if (best == null) {
            throw new IllegalStateException("nowhere to see the middle of the court from");
        }
        return best;
    }

    /** Eight places, twice each: the court in the middle of it, and a corridor of it. */
    static void sections() {
        ClientTour.step("maze-far").act(mc -> see(mc, 8)).hold(5);
        for (int s = 0; s < MazePlan.SECTIONS; s++) {
            int section = s;
            picture("court-" + s, "m" + s + "_court", 92, sp -> {
                int[] c = MazePlan.court(section);
                double x = (c[0] - 1) * MazeData.CELL;
                double z = (c[1] - 1) * MazeData.CELL;
                double[] at = STAND[section] == null ? stand(sp, x, z) : STAND[section];
                aim(sp, x + at[0], MazeData.FLOOR_Y + at[1], z + at[2],
                        x + (section == MazePlan.BONEYARD ? 15.0 : 9.0), MazeData.FLOOR_Y + at[3], z + 9.0);
            });
            picture("hall-" + s, "m" + s + "_hall", sp -> hall(sp, section));
        }
        // The same two from across the court, where the walls behind the camera can be seen.
        picture("court-2-back", "m2_court_back", 92, sp -> across(sp, MazePlan.OVERGROWTH));
        picture("court-5-back", "m5_court_back", 92, sp -> across(sp, MazePlan.FROST));
        picture("dead-glade", "m8_dead_glade", sp -> ClientTour.look(sp, DeadGlade.centreX() + 20.5,
                MazeData.FLOOR_Y + 9.0, DeadGlade.centreZ() + 20.5, 135.0F, 14.0F));
        picture("griever-hole", "m9_griever_hole", sp -> {
            BlockPos h = GrieverHoles.hole(0);
            aim(sp, h.getX() + 0.5, MazeData.FLOOR_Y + 8.0, h.getZ() + 5.0,
                    h.getX() + 0.5, MazeData.FLOOR_Y - 1.0, h.getZ() - 0.5);
        });
    }

    /** Across a court from its west side, at the wall and the opening opposite. */
    private static void across(ServerPlayer sp, int section) {
        int[] c = MazePlan.court(section);
        double x = (c[0] - 1) * MazeData.CELL;
        double z = (c[1] - 1) * MazeData.CELL;
        aim(sp, x + 3.0, MazeData.FLOOR_Y + 5.5, z + 14.5, x + 16.5, MazeData.FLOOR_Y + 4.0, z + 4.0);
    }

    /** The longest straight corridor the section has, from one end of it. */
    private static void hall(ServerPlayer sp, int section) {
        MazeData.Layout today = MazeRuntime.todaysLayout(sp.serverLevel());
        int best = -1;
        int[] from = null;
        Direction along = Direction.NORTH;
        for (int cx = 0; cx < MazeData.GRID; cx++) {
            for (int cz = 0; cz < MazeData.GRID; cz++) {
                if (!plain(cx, cz, section)) {
                    continue;
                }
                for (Direction d : Direction.Plane.HORIZONTAL) {
                    int run = 0;
                    int x = cx;
                    int z = cz;
                    while (run < 9 && plain(x + d.getStepX(), z + d.getStepZ(), section)
                            && MazeData.isOpen(x, z, x + d.getStepX(), z + d.getStepZ(), today)) {
                        x += d.getStepX();
                        z += d.getStepZ();
                        run++;
                    }
                    if (run > best) {
                        best = run;
                        from = new int[]{cx, cz};
                        along = d;
                    }
                }
            }
        }
        if (from == null) {
            throw new IllegalStateException("no corridor in " + MazePlan.name(section));
        }
        BlockPos at = MazePlan.middle(from[0], from[1]);
        ClientTour.look(sp, at.getX(), at.getY() + 0.4, at.getZ(), along.toYRot(), -9.0F);
    }

    private static boolean plain(int cx, int cz, int section) {
        return cx >= 0 && cz >= 0 && cx < MazeData.GRID && cz < MazeData.GRID && !MazeData.inGlade(cx, cz)
                && !DeadGlade.coversCell(cx, cz) && MazePlan.courtAt(cx, cz) < 0
                && MazeBuilder.sectionOf(cx, cz) == section;
    }

    /** The Glade from its four corners, and from the ground. */
    static void glade() {
        ClientTour.step("glade-far").act(mc -> see(mc, 12)).hold(5);
        int lo = MazeData.GLADE_MIN_CELL * MazeData.CELL + 9;
        int hi = (MazeData.GLADE_MAX_CELL + 1) * MazeData.CELL - 10;
        int x = MazeData.SPAWN_X;
        int z = MazeData.SPAWN_Z;
        int[][] from = {{lo, lo}, {hi, lo}, {hi, hi}, {lo, hi}};
        String[] corner = {"nw", "ne", "se", "sw"};
        for (int i = 0; i < 4; i++) {
            int[] f = from[i];
            picture("glade-" + corner[i], "g" + i + "_glade_from_" + corner[i],
                    sp -> overlook(sp, f[0], f[1], 22.0, x, 2, z)).hold(220);
        }
        picture("glade-box", "g4_the_box", sp -> overlook(sp, x + 9, z - 8, 6.0, x, 3, z));
        picture("glade-beach", "g5_beach", sp -> overlook(sp, 297, 303, 2.0, 316, 0, 317));
        picture("glade-lake", "g6_lake", sp -> overlook(sp, 324, 322, 2.5, 303, 2, 304));
        picture("glade-oak", "g7_old_oak", sp -> overlook(sp, 302, 280, 2.0, GladeLand.OAK_X, 10, GladeLand.OAK_Z));
        picture("glade-trades", "g8_trade_stones", sp -> overlook(sp, x, z + 5, 1.7, x, 3, z + 13));
        picture("glade-desks", "g9_desk_stones", sp -> overlook(sp, x, z - 5, 1.7, x, 3, z - 13));
        picture("glade-woods", "ga_woods", sp -> overlook(sp, 262, 262, 1.7, 250, 4, 254));
        picture("glade-crops", "gb_crops", sp -> overlook(sp, 280, 312, 3.5, 262, 1, 308));
        ClientTour.step("glade-ground").act(mc -> {
            mc.options.hideGui = false;
            mc.options.fov().set(70);
            see(mc, 6);
            ClientTour.server("glade-ground", sp -> {
                sp.setGameMode(GameType.SURVIVAL);
                home(sp, 180.0F, 0.0F);
            });
        }).hold(40);
        ClientTour.step("glade-raid-ways-in").act(mc -> ClientTour.server("ways-in", MazeTour::waysIn)).hold(5);
        ClientTour.step("glade-dig-sand").act(mc -> ClientTour.server("dig", MazeTour::dig)).hold(40);
    }

    /** Looks at something in the Glade from as near to a spot as there is a clear view of it. */
    private static void overlook(ServerPlayer sp, int x, int z, double up, int tx, int high, int tz) {
        ServerLevel level = sp.serverLevel();
        Vec3 to = new Vec3(tx + 0.5, MazeData.FLOOR_Y + 1.0 + high, tz + 0.5);
        Vec3 best = null;
        double most = Double.NEGATIVE_INFINITY;
        for (int dx = -6; dx <= 6; dx++) {
            for (int dz = -6; dz <= 6; dz++) {
                for (int dy = 0; dy <= (up > 10.0 ? 8 : 0); dy += 2) {
                    Vec3 eye = new Vec3(x + dx + 0.5, GladeLand.top(x + dx, z + dz) + 1.0 + up + dy, z + dz + 0.5);
                    BlockPos at = BlockPos.containing(eye);
                    if (!BlockPos.betweenClosedStream(at.offset(-1, 0, -1), at.offset(1, 1, 1))
                            .allMatch(p -> level.getBlockState(p).isAir())) {
                        continue;
                    }
                    Vec3 ahead = to.subtract(eye).normalize();
                    Vec3 side = ahead.cross(new Vec3(0.0, 1.0, 0.0)).normalize();
                    double far = Math.min(40.0, to.distanceTo(eye));
                    double score = -0.12 * Math.hypot(dx, dz) - 0.05 * dy;
                    for (int across = -2; across <= 2; across++) {
                        for (int rise = -1; rise <= 1; rise++) {
                            Vec3 way = ahead.add(side.scale(across * 0.28)).add(0.0, rise * 0.18, 0.0).normalize();
                            double seen = level.clip(new ClipContext(eye, eye.add(way.scale(far)),
                                    ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, sp)).getLocation().distanceTo(eye);
                            score += (across == 0 ? 2.0 : 1.0) * seen / far;
                        }
                    }
                    if (score > most) {
                        most = score;
                        best = eye;
                    }
                }
            }
        }
        if (best == null) {
            throw new IllegalStateException("nowhere to see " + tx + " " + tz + " from");
        }
        aim(sp, best.x, best.y, best.z, to.x, to.y, to.z);
    }

    private static final List<BlockPos> DUG = new ArrayList<>();

    /** Digs the beach the way a player does: two blocks of it come up, and nothing under it or beside it. */
    private static void dig(ServerPlayer sp) {
        ServerLevel level = sp.serverLevel();
        DUG.clear();
        int half = 34;
        for (int x = MazeData.SPAWN_X; x <= MazeData.SPAWN_X + half && DUG.isEmpty(); x++) {
            for (int z = MazeData.SPAWN_Z; z <= MazeData.SPAWN_Z + half && DUG.isEmpty(); z++) {
                BlockPos at = new BlockPos(x, MazeData.FLOOR_Y, z);
                if (GladeLand.top(x, z) == MazeData.FLOOR_Y && level.getBlockState(at).is(Blocks.SAND)
                        && level.getBlockState(at.below()).is(Blocks.SAND) && level.getBlockState(at.above()).isAir()) {
                    DUG.add(at);
                    DUG.add(at.below());
                }
            }
        }
        if (DUG.isEmpty()) {
            throw new IllegalStateException("there is no beach");
        }
        BlockPos top = DUG.get(0);
        ClientTour.look(sp, top.getX() + 0.5, top.getY() + 1.0, top.getZ() - 1.5, 0.0F, 45.0F);
        for (BlockPos at : DUG) {
            if (!sp.gameMode.destroyBlock(at) || level.getBlockState(at).is(Blocks.SAND)) {
                throw new IllegalStateException("the sand at " + at.toShortString() + " would not come up");
            }
        }
        if (level.getEntitiesOfClass(ItemEntity.class, new AABB(top).inflate(2.0),
                e -> e.getItem().is(Items.SAND)).isEmpty()) {
            throw new IllegalStateException("digging the beach did not give any sand");
        }
        BlockPos under = top.below(2);
        BlockPos lawn = new BlockPos(MazeData.SPAWN_X, MazeData.FLOOR_Y, MazeData.SPAWN_Z + 9);
        for (BlockPos at : List.of(under, lawn)) {
            sp.gameMode.destroyBlock(at);
            if (level.getBlockState(at).isAir()) {
                throw new IllegalStateException("there is a hole in the Glade at " + at.toShortString());
            }
        }
    }

    /**
     * Something four blocks wide has to be able to get to the Box from every
     * stretch of wall a raid can come through, whatever is growing in between.
     */
    private static void waysIn(ServerPlayer sp) {
        ServerLevel level = sp.serverLevel();
        int lo = MazeData.GLADE_MIN_CELL * MazeData.CELL;
        int wide = (MazeData.GLADE_MAX_CELL - MazeData.GLADE_MIN_CELL + 1) * MazeData.CELL;
        int[][] ground = new int[wide][wide];
        for (int x = 0; x < wide; x++) {
            for (int z = 0; z < wide; z++) {
                int y = GladeLand.top(lo + x, lo + z);
                while (y < MazeData.FLOOR_Y + 12 && solid(level, lo + x, y + 1, lo + z)) {
                    y++;
                }
                ground[x][z] = y;
            }
        }
        int body = 4;
        int span = wide - body + 1;
        int[][] stands = new int[span][span];
        for (int x = 0; x < span; x++) {
            for (int z = 0; z < span; z++) {
                int y = 0;
                for (int i = 0; i < body * body; i++) {
                    y = Math.max(y, ground[x + i % body][z + i / body]);
                }
                boolean fits = y < MazeData.FLOOR_Y + 10;
                for (int i = 0; i < body * body * 3 && fits; i++) {
                    fits = !solid(level, lo + x + i % body, y + 1 + i / (body * body), lo + z + i / body % body);
                }
                stands[x][z] = fits ? y : -1;
            }
        }
        boolean[][] been = new boolean[span][span];
        Deque<int[]> queue = new ArrayDeque<>();
        int[] middle = {MazeData.SPAWN_X + 8 - lo, MazeData.SPAWN_Z + 7 - lo};
        been[middle[0]][middle[1]] = true;
        queue.add(middle);
        while (!queue.isEmpty()) {
            int[] c = queue.poll();
            for (Direction d : Direction.Plane.HORIZONTAL) {
                int x = c[0] + d.getStepX();
                int z = c[1] + d.getStepZ();
                if (x >= 0 && z >= 0 && x < span && z < span && !been[x][z] && stands[x][z] >= 0
                        && Math.abs(stands[x][z] - stands[c[0]][c[1]]) <= 1) {
                    been[x][z] = true;
                    queue.add(new int[]{x, z});
                }
            }
        }
        StringBuilder shut = new StringBuilder();
        for (int c = 1; c < MazeData.GLADE_MAX_CELL - MazeData.GLADE_MIN_CELL; c++) {
            int along = c * MazeData.CELL + 1;
            boolean[] in = new boolean[4];
            for (int o = 1; o <= 5; o++) {
                in[0] |= been[along][o];
                in[1] |= been[span - 1 - o][along];
                in[2] |= been[along][span - 1 - o];
                in[3] |= been[o][along];
            }
            for (int f = 0; f < 4; f++) {
                if (!in[f]) {
                    shut.append(" wall ").append(f).append(" cell ").append(MazeData.GLADE_MIN_CELL + c);
                }
            }
        }
        if (!shut.isEmpty()) {
            throw new IllegalStateException("nothing big can get to the Box from" + shut);
        }
    }

    private static boolean solid(ServerLevel level, int x, int y, int z) {
        BlockPos at = new BlockPos(x, y, z);
        var shape = level.getBlockState(at).getCollisionShape(level, at);
        return !shape.isEmpty() && shape.max(Direction.Axis.Y) > 0.5;
    }

    /** Whether somebody could be standing here. */
    private static boolean footing(ServerLevel level, BlockPos at) {
        return level.getBlockState(at).getCollisionShape(level, at).isEmpty()
                && level.getBlockState(at.above()).getCollisionShape(level, at.above()).isEmpty()
                && !level.getBlockState(at.below()).getCollisionShape(level, at.below()).isEmpty();
    }

    private static double clear(ServerPlayer sp, Vec3 eye, Vec3 to) {
        return sp.serverLevel().clip(new ClipContext(eye, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, sp))
                .getLocation().distanceTo(eye);
    }

    /** Stands wherever in the Glade has the most open view that way, rather than behind a shed. */
    private static void vista(ServerPlayer sp, float yaw, float pitch) {
        ServerLevel level = sp.serverLevel();
        int lo = MazeData.GLADE_MIN_CELL * MazeData.CELL + 6;
        int hi = (MazeData.GLADE_MAX_CELL + 1) * MazeData.CELL - 6;
        BlockPos best = null;
        double most = 0;
        for (int x = lo; x <= hi; x += 3) {
            for (int z = lo; z <= hi; z += 3) {
                BlockPos at = new BlockPos(x, MazeData.FLOOR_Y + 1, z);
                if (!footing(level, at)) {
                    continue;
                }
                Vec3 eye = Vec3.atBottomCenterOf(at).add(0.0, 1.62, 0.0);
                double open = 0;
                for (int across = -40; across <= 40; across += 20) {
                    for (int up = -12; up <= 12; up += 12) {
                        open += clear(sp, eye, eye.add(Vec3.directionFromRotation(pitch + up, yaw + across).scale(44.0)));
                    }
                }
                if (open > most) {
                    most = open;
                    best = at;
                }
            }
        }
        if (best == null) {
            throw new IllegalStateException("nowhere in the Glade to stand");
        }
        ClientTour.look(sp, best.getX() + 0.5, best.getY(), best.getZ() + 0.5, yaw, pitch);
    }

    private static void home(ServerPlayer sp, float yaw, float pitch) {
        ClientTour.look(sp, MazeData.SPAWN_X + 0.5, MazeData.FLOOR_Y + 1.0, MazeData.SPAWN_Z + 9.5, yaw, pitch);
    }

    /** Walking into a section for the first time, with the card and everything on the screen. */
    static void arrival() {
        ClientTour.step("section-card").act(mc -> ClientTour.server("section-card", sp -> hall(sp, 2)))
                .hold(48).shot("4c_section_card");
        ClientTour.step("section-card-home").act(mc -> ClientTour.server("section-card", sp -> home(sp, 180.0F, 0.0F)))
                .hold(30);
    }

    /** Enough of the maze walked to have a chart worth looking at. */
    static void walkedChart() {
        ClientTour.step("maze-charted [tour is given a week of walking]").act(mc -> ClientTour.server("charted", sp -> {
            MazeCharts charts = MazeCharts.get(sp.server);
            UUID other = new UUID(7L, 7L);
            MazeData.Layout today = MazeRuntime.todaysLayout(sp.serverLevel());
            for (int d = 0; d < 4; d++) {
                int[] door = MazeBuilder.DOOR_CELLS[d];
                BitSet seen = new BitSet();
                Deque<int[]> queue = new ArrayDeque<>();
                queue.add(door);
                seen.set(door[1] * MazeData.GRID + door[0]);
                for (int n = 0; n < 200 + d * 330 && !queue.isEmpty(); n++) {
                    int[] c = queue.poll();
                    charts.chart(d == 0 || d == 3 ? sp.getUUID() : other, c[0], c[1]);
                    for (Direction dir : Direction.Plane.HORIZONTAL) {
                        int x = c[0] + dir.getStepX();
                        int z = c[1] + dir.getStepZ();
                        if (MazeData.isOpen(c[0], c[1], x, z, today) && !MazeData.inGlade(x, z)
                                && !seen.get(z * MazeData.GRID + x)) {
                            seen.set(z * MazeData.GRID + x);
                            queue.add(new int[]{x, z});
                        }
                    }
                }
            }
        })).hold(10);
    }

    // ------------------------------------------------------------------
    // Three nights
    // ------------------------------------------------------------------

    static void dusk() {
        ClientTour.step("maze-dusk [tour fast-forwards to the warning]").act(mc -> ClientTour.server("dusk", sp -> {
            toPhase(sp, MazeClock.dayTicks() - 1000);
            vista(sp, 90.0F, -16.0F);
        })).hold(150).shot("45_glade_dusk");
    }

    static void night() {
        ClientTour.step("maze-night-sky").act(mc -> ClientTour.server("night-sky", sp -> vista(sp, 200.0F, -20.0F)))
                .hold(150).shot("46_glade_night");
        ClientTour.step("maze-night-stones").act(mc -> ClientTour.server("night-stones", sp -> {
            sp.setGameMode(GameType.SPECTATOR);
            overlook(sp, 297, 309, 2.6, 295, 3, 280);
        })).hold(110).shot("gc_night_from_the_beach");
        ClientTour.step("maze-night-stones-down").act(mc -> ClientTour.server("night-stones-down", sp ->
                sp.setGameMode(GameType.SURVIVAL))).hold(5);
        ClientTour.step("maze-midnight [tour fast-forwards to midnight]").act(mc -> ClientTour.server("midnight", sp -> {
            toPhase(sp, MazeClock.dayTicks() + MazeClock.nightTicks() / 2 - 50);
            vista(sp, 200.0F, -20.0F);
        })).hold(150).shot("47_midnight");
        check("maze-walls-moved", 400, sp -> {
            ServerLevel level = sp.serverLevel();
            MazeClock clock = MazeClock.get(level);
            return MazeRuntime.todaysLayout(level).name().equals(
                    "doors_day_" + MazeDoors.page(clock.session(), clock.day() + 1));
        }).hold(60);
        inspect("inspect-after-midnight", false);
        lit("light-after-midnight");
    }

    /** Goes to bed the way a player does: by using one. */
    static void sleep(int nextDay) {
        ClientTour.step("maze-sleep").act(mc -> ClientTour.server("sleep", sp -> {
            ServerLevel level = sp.serverLevel();
            BlockPos bed = findBed(level);
            sp.setGameMode(GameType.SURVIVAL);
            ClientTour.look(sp, bed.getX() + 0.5, bed.getY() + 1.0, bed.getZ() + 0.5, 0.0F, 60.0F);
            sp.gameMode.useItemOn(sp, level, ItemStack.EMPTY, InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(bed), Direction.UP, bed, false));
            if (!sp.isSleeping()) {
                throw new IllegalStateException("the bed at " + bed.toShortString() + " would not take anybody");
            }
        })).until(() -> dayIs(nextDay), 900).hold(60);
        check("box-came-up", 300, sp -> supplies(sp.serverLevel()) > 0);
        check("beach-filled-in", 200, sp -> !DUG.isEmpty()
                && DUG.stream().allMatch(at -> sp.serverLevel().getBlockState(at).is(Blocks.SAND)));
        ClientTour.step("maze-morning").act(mc -> ClientTour.server("morning", sp -> home(sp, 180.0F, 4.0F)))
                .hold(130).shot("48_second_morning");
    }

    private static BlockPos findBed(ServerLevel level) {
        for (BlockPos p : BlockPos.betweenClosed(
                MazeData.GLADE_MIN_CELL * MazeData.CELL, MazeData.FLOOR_Y + 1, MazeData.GLADE_MIN_CELL * MazeData.CELL,
                (MazeData.GLADE_MAX_CELL + 1) * MazeData.CELL, MazeData.FLOOR_Y + 8,
                (MazeData.GLADE_MAX_CELL + 1) * MazeData.CELL)) {
            if (level.getBlockState(p).getBlock() instanceof BedBlock) {
                return p.immutable();
            }
        }
        throw new IllegalStateException("there is no bed anywhere in the Glade");
    }

    /** How much is in the barrels round the Box. */
    private static int supplies(ServerLevel level) {
        int n = 0;
        for (BlockPos p : BlockPos.betweenClosed(MazeData.SPAWN_X - 8, MazeData.FLOOR_Y, MazeData.SPAWN_Z - 8,
                MazeData.SPAWN_X + 8, MazeData.FLOOR_Y + 3, MazeData.SPAWN_Z + 8)) {
            if (level.getBlockEntity(p) instanceof Container c) {
                for (int i = 0; i < c.getContainerSize(); i++) {
                    n += c.getItem(i).getCount();
                }
            }
        }
        return n;
    }

    /** A night nobody photographs. */
    static void quietNight(int nextDay) {
        ClientTour.step("maze-quiet-dusk-" + nextDay + " [tour fast-forwards]").act(mc -> ClientTour.server("dusk", sp ->
                toPhase(sp, MazeClock.dayTicks() - 30)))
                .until(() -> ClientMazeState.active() && !ClientMazeState.state().doorsOpen(), 600).hold(60);
        ClientTour.step("maze-quiet-dawn-" + nextDay + " [tour fast-forwards]").act(mc -> ClientTour.server("dawn", sp ->
                MazeClock.get(sp.serverLevel()).skipToDawn()))
                .until(() -> dayIs(nextDay), 600).hold(60);
    }

    /** The night something comes through the wall, and the morning after. */
    static void raid(int nextDay) {
        ClientTour.step("maze-raid-dusk [tour fast-forwards]").act(mc -> ClientTour.server("dusk", sp ->
                toPhase(sp, MazeClock.dayTicks() - 30)))
                .until(() -> ClientMazeState.active() && !ClientMazeState.state().doorsOpen(), 600).hold(60);
        check("maze-raid-starts", 1200, sp -> {
            toPhase(sp, MazeClock.dayTicks() + 74 * 20);
            return MazeRaid.active();
        }).hold(20);
        ClientTour.step("maze-raid-wall").act(mc -> ClientTour.server("raid-wall", sp -> atWall(sp, 13)))
                .hold(80).shot("49_raid_wall");
        check("maze-raid-breach", 3600, sp -> MazeRaid.breached()).hold(45).shot("4a_raid_breach");
        ClientTour.step("maze-raid-dawn [tour fast-forwards]").act(mc -> ClientTour.server("dawn", sp ->
                MazeClock.get(sp.serverLevel()).skipToDawn()))
                .until(() -> dayIs(nextDay), 600).hold(80);
        check("maze-raid-mended", 200, sp -> !MazeRaid.active());
        inspect("inspect-after-raid", false);
        lit("light-after-raid");
    }

    private static void atWall(ServerPlayer sp, int back) {
        BlockPos at = MazeRaid.where();
        double mid = MazeData.SPAN / 2.0;
        double dx = at.getX() - mid;
        double dz = at.getZ() - mid;
        Direction out = Math.abs(dx) > Math.abs(dz) ? dx > 0 ? Direction.EAST : Direction.WEST
                : dz > 0 ? Direction.SOUTH : Direction.NORTH;
        // Somewhere with nothing in between, near enough to head on.
        ServerLevel level = sp.serverLevel();
        Direction along = out.getClockWise();
        Vec3 hole = Vec3.atCenterOf(at).relative(out, -1.0);
        BlockPos best = null;
        double most = -1;
        for (int b = back - 4; b <= back + 5; b++) {
            for (int side = -9; side <= 9; side++) {
                BlockPos spot = new BlockPos(at.getX(), MazeData.FLOOR_Y + 1, at.getZ())
                        .relative(out, -b).relative(along, side);
                if (!footing(level, spot)) {
                    continue;
                }
                Vec3 eye = Vec3.atBottomCenterOf(spot).add(0.0, 1.62, 0.0);
                double score = -0.15 * Math.abs(side) - 0.1 * Math.abs(b - back);
                for (int k = -4; k <= 4; k += 2) {
                    for (int up = 0; up <= 6; up += 3) {
                        Vec3 to = hole.relative(along, k).add(0.0, up, 0.0);
                        score += clear(sp, eye, to) >= to.distanceTo(eye) - 0.6 ? 1.0 : 0.0;
                    }
                }
                if (score > most) {
                    most = score;
                    best = spot;
                }
            }
        }
        if (best == null) {
            throw new IllegalStateException("nowhere to watch the " + out + " wall from");
        }
        aim(sp, best.getX() + 0.5, best.getY() + 1.62, best.getZ() + 0.5, hole.x, hole.y + 2.0, hole.z);
    }

    /** The way out, open, from a long way off; and the lane in front of it. */
    static void wayOut() {
        ClientTour.step("maze-way-out [tour opens it from outside]").act(mc -> {
            mc.options.hideGui = false;
            ClientTour.server("way-out", sp -> {
                ServerLevel level = sp.serverLevel();
                MazeData.Exit ex = MazeData.exit(MazeRuntime.todaysLayout(level).exit());
                BlockPos gate = PortalAnnex.gatePos(ex);
                MazeRuntime.openTheWayOut(level, sp);
                // From inside the Glade, looking the way everybody has to run.
                double mid = MazeData.SPAN / 2.0;
                float yaw = (float) Math.toDegrees(Math.atan2(-(gate.getX() - mid), gate.getZ() - mid));
                vista(sp, yaw, -22.0F);
            });
        }).hold(130).shot("4b_way_out_open");
        ClientTour.step("maze-last-stand").act(mc -> ClientTour.server("last-stand", sp -> {
            MazeData.Exit ex = MazeData.exit(MazeRuntime.todaysLayout(sp.serverLevel()).exit());
            BlockPos gate = PortalAnnex.gatePos(ex);
            BlockPos ring = PortalAnnex.portalPos(ex);
            float yaw = (float) Math.toDegrees(Math.atan2(-(ring.getX() - gate.getX()), ring.getZ() - gate.getZ()));
            BlockPos in = PortalAnnex.laneSpot(ex, 0, 60);
            double mx = ring.getX() == gate.getX() ? gate.getX() + 0.5 : in.getX() + 0.5;
            double mz = ring.getZ() == gate.getZ() ? gate.getZ() + 0.5 : in.getZ() + 0.5;
            ClientTour.look(sp, mx, MazeData.FLOOR_Y + 1.0, mz, yaw, -4.0F);
        })).hold(5);
        // Then from over their heads, once the words are off the screen.
        ClientTour.step("maze-last-stand-seen").act(mc -> ClientTour.server("last-stand-seen", sp -> {
            sp.setGameMode(GameType.SPECTATOR);
            ClientTour.look(sp, sp.getX(), MazeData.FLOOR_Y + 5.0, sp.getZ(), sp.getYRot(), 16.0F);
        })).hold(115).shot("4d_last_stand");
        ClientTour.step("maze-last-stand-down").act(mc -> ClientTour.server("last-stand-down", sp ->
                sp.setGameMode(GameType.SURVIVAL))).hold(5);
    }
}

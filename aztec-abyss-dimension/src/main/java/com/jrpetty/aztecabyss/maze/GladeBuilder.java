package com.jrpetty.aztecabyss.maze;

import com.jrpetty.aztecabyss.worldgen.Bulk;
import com.jrpetty.aztecabyss.worldgen.Deco;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;

/**
 * The Glade: the ninety-six-block clearing the maze is wrapped around, and the
 * only ground in this world that is not trying to kill you.
 *
 * <p>It is where every run starts and ends, where you wait out the night, and the
 * one place you ever stand still long enough to look at anything. So there is as
 * little built in it as there can be:
 *
 * <ul>
 *   <li><b>The middle</b> is the Box you came up in, with the {@link GladeStones
 *       standing stones} in a ring round it. Everything that does something is on
 *       one of those.</li>
 *   <li><b>South-east</b> is the lake, and the beach on the side of it that faces
 *       you.</li>
 *   <li><b>North-east</b> is a meadow, and the one very old tree. You sleep under
 *       it.</li>
 *   <li><b>The rest</b> is {@link GladeWoods trees}, thicker towards the walls,
 *       with a trail through them to each door and a patch cleared for crops.</li>
 * </ul>
 *
 * <p>Built in {@link #STAGES stages}, ground first. Where anything goes is asked
 * of {@link GladeLand}, never found out by looking at what an earlier stage
 * happened to leave there.
 */
public final class GladeBuilder {

    private static final int Y = MazeData.FLOOR_Y;
    private static final int CX = MazeData.SPAWN_X;
    private static final int CZ = MazeData.SPAWN_Z;

    private static final int SLICES = 12;
    private static final int GROWTH = 6;
    private static final int PIECES = 8 + GladeWoods.BATCHES;
    public static final int STAGES = SLICES + PIECES + GROWTH;

    private GladeBuilder() {
    }

    /** Does one piece of the build. */
    static void stage(ServerLevel level, int stage) {
        Bulk.Writer w = Bulk.writer(level);
        int wide = max() - min() + 1;
        if (stage < SLICES) {
            int each = wide / SLICES;
            ground(w, min() + stage * each, min() + stage * each + each - 1);
            return;
        }
        int piece = stage - SLICES;
        if (piece >= PIECES) {
            int each = wide / GROWTH;
            int from = min() + (piece - PIECES) * each;
            GladeWoods.undergrowth(w, from, from + each - 1);
            return;
        }
        if (piece < GladeWoods.BATCHES) {
            GladeWoods.plant(w, piece);
            return;
        }
        switch (piece - GladeWoods.BATCHES) {
            case 0 -> GladeWoods.oldOak(w);
            case 1 -> GladeWoods.settle(w);
            case 2 -> theBox(level, w);
            case 3 -> GladeStones.trades(level, w);
            case 4 -> MazeStations.build(level, w);
            case 5 -> MazeBell.build(level, w);
            case 6 -> camp(w);
            default -> field(level, w);
        }
    }

    private static int min() {
        return MazeData.gladeMinBlock();
    }

    private static int max() {
        return MazeData.gladeMaxBlock();
    }

    private static BlockState s(Block b) {
        return b.defaultBlockState();
    }

    // ------------------------------------------------------------------
    // The ground
    // ------------------------------------------------------------------

    /** Turf over soil over stone, the bed of the lake, and the trails. */
    private static void ground(Bulk.Writer w, int fromX, int toX) {
        for (int x = fromX; x <= toX; x++) {
            for (int z = min(); z <= max(); z++) {
                int up = GladeLand.top(x, z);
                w.column(x, z, Y - 6, Y - 5, s(Blocks.STONE));
                w.column(x, z, Y - 4, up - 1, s(Blocks.DIRT));
                int deep = GladeLand.depth(x, z);
                if (deep > 0) {
                    w.set(x, Y - deep, z, s(GladeLand.loose(x, Y - deep, z)));
                    w.column(x, z, Y - deep + 1, Y, s(Blocks.WATER));
                } else if (GladeLand.sandy(x, z)) {
                    w.column(x, z, Y - 1, up, s(Blocks.SAND));
                } else {
                    w.set(x, up, z, s(turf(x, z)));
                }
            }
        }
    }

    private static Block turf(int x, int z) {
        float roll = Deco.hashUnit(x, 1, z, 0x1C);
        float pick = Deco.hashUnit(x, 3, z, 0x1E);
        if (GladeLand.shore(x, z) < 1.2 && roll < 0.5f) {
            return roll < 0.2f ? Blocks.COARSE_DIRT : roll < 0.38f ? Blocks.MOSS_BLOCK : Blocks.GRAVEL;
        }
        double worn = GladeLand.worn(x, z) + (Deco.hashUnit(x, 5, z, 0x1B) - 0.5) * 0.9;
        double d = GladeLand.fromMiddle(x, z);
        float feet = GladeLand.noise(x, z, 4, 0x1D) * 0.8f + pick * 0.2f;
        // Trodden bare, worst round the Box where everybody stands.
        if (worn <= 0.0 || d < 15.0 && feet > 0.12 + Math.max(0.0, d - 5.5) * 0.075) {
            return feet > 0.42f ? Blocks.DIRT_PATH : feet > 0.27f ? Blocks.COARSE_DIRT
                    : roll < 0.5f ? Blocks.GRAVEL : Blocks.COARSE_DIRT;
        }
        if (worn <= 1.0 && roll < 0.35f) {
            return Blocks.COARSE_DIRT;
        }
        double wooded = GladeLand.wooded(x, z);
        float patch = GladeLand.noise(x, z, 8, 0x1F);
        if (wooded > 0.55 && patch > 0.60f && roll < 0.8f) {
            return roll < 0.65f ? Blocks.PODZOL : Blocks.COARSE_DIRT;
        }
        if (wooded > 0.3 && patch < 0.30f && roll < 0.75f) {
            return Blocks.MOSS_BLOCK;
        }
        return Blocks.GRASS_BLOCK;
    }

    /**
     * The beach comes back overnight.
     *
     * <p>It is the only sand there is, and it is also a hole in the ground if
     * enough of it goes. So whatever was dug is filled in again with the light,
     * except where somebody has built something in the hole or is lying in it.
     */
    static void tide(ServerLevel level) {
        for (int x = min(); x <= max(); x++) {
            for (int z = min(); z <= max(); z++) {
                for (int y = Y - 5; y <= Y + 1; y++) {
                    Block bed = GladeLand.loose(x, y, z);
                    if (bed == null) {
                        continue;
                    }
                    BlockPos at = new BlockPos(x, y, z);
                    BlockState now = level.getBlockState(at);
                    if ((now.isAir() || now.is(Blocks.WATER))
                            && level.getEntitiesOfClass(LivingEntity.class, new AABB(at)).isEmpty()) {
                        level.setBlock(at, s(bed), 3);
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // The middle
    // ------------------------------------------------------------------

    /**
     * The Box: the lift they all arrived in, with its cage still standing open.
     *
     * <p>Lit from underneath, through the grating, because that is the direction
     * everything in here came from.
     */
    private static void theBox(ServerLevel level, Bulk.Writer w) {
        BlockState post = s(Blocks.POLISHED_DEEPSLATE);
        BlockState beam = MazeStone.lying(Blocks.POLISHED_BASALT, Direction.Axis.X);
        BlockState beamZ = MazeStone.lying(Blocks.POLISHED_BASALT, Direction.Axis.Z);
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                int far = Math.max(Math.abs(dx), Math.abs(dz));
                int x = CX + dx;
                int z = CZ + dz;
                if (far == 4) {
                    w.set(x, Y, z, s((dx + dz) % 2 == 0 ? Blocks.CRACKED_DEEPSLATE_BRICKS : Blocks.DEEPSLATE_BRICKS));
                    continue;
                }
                boolean corner = Math.abs(dx) == 3 && Math.abs(dz) == 3;
                if (far < 3) {
                    boolean solid = dx == 0 || dz == 0;
                    w.set(x, Y - 1, z, s(Blocks.OCHRE_FROGLIGHT));
                    w.set(x, Y, z, s(solid && far > 0 ? Blocks.POLISHED_DEEPSLATE
                            : Blocks.WAXED_WEATHERED_COPPER_GRATE));
                } else {
                    w.set(x, Y, z, s(Blocks.DEEPSLATE_TILES));
                    if (corner) {
                        w.column(x, z, Y + 1, Y + 6, post);
                        lantern(w, x, Y + 7, z, false);
                    } else if (!(dz == 3 && Math.abs(dx) <= 1)) {
                        w.column(x, z, Y + 1, Y + 4, s(Blocks.IRON_BARS));
                    }
                    if (!corner) {
                        w.set(x, Y + 5, z, s(Blocks.DEEPSLATE_TILES));
                        w.set(x, Y + 6, z, Math.abs(dz) == 3 ? beam : beamZ);
                    }
                }
                if (far < 3 && (dx == 0 || dz == 0)) {
                    w.set(x, Y + 6, z, far == 0 ? s(Blocks.CHISELED_DEEPSLATE) : dz == 0 ? beam : beamZ);
                }
            }
        }
        w.set(CX, Y + 5, CZ, Deco.chain(Direction.Axis.Y));
        lantern(w, CX, Y + 4, CZ, true);
        w.column(CX, CZ - 3, Y + 1, Y + 4, post);
        // Over the staples, not in among them.
        MazeSigns.wall(level, new BlockPos(CX, Y + 4, CZ - 2), Direction.SOUTH,
                "§8— THE BOX —", "§0You came up", "§0in this.");
    }

    /** Which trade's stone this is, or null. */
    static String tradeAt(BlockPos at) {
        int i = GladeStones.tradeAt(at);
        return i < 0 ? null : MazeJobs.ALL.get(i);
    }

    /** What each roster sign currently says, so unchanged boards are left alone. */
    private static final String[] ROSTER_DRAWN = new String[MazeJobs.ALL.size()];

    /**
     * Who has taken what, written on the stones rather than kept in a command.
     *
     * <p>The stones told you the four jobs existed and nothing whatsoever
     * about which of them anybody was doing. Working out whether the Glade
     * already had a Med-jack meant asking out loud and hoping somebody was
     * listening - for a decision the whole supply system now hangs on, since a
     * trade with nobody in it is a quota nobody fills and a crate that does not
     * come up.
     *
     * <p>Redrawn only when it changes. A sign block entity rewritten every second
     * is a packet to every client every second, for something that changes about
     * four times a game.
     */
    public static void refreshRoster(ServerLevel level) {
        if (level.getServer() == null) {
            return;
        }
        MazeJobs jobs = MazeJobs.get(level.getServer());
        for (int i = 0; i < MazeJobs.ALL.size(); i++) {
            String job = MazeJobs.ALL.get(i);
            java.util.List<String> names = new java.util.ArrayList<>();
            for (ServerPlayer p : level.players()) {
                if (jobs.is(p.getUUID(), job)) {
                    String line = p.getGameProfile().getName()
                            + " §8" + jobs.levelOf(p.getUUID(), job);
                    // A Runner's number is their chart: how much of the maze
                    // they personally hold. The stones are where you look to see
                    // who to ask about the north-east.
                    if (MazeJobs.RUNNER.equals(job)) {
                        line += " §b" + MazeCharts.get(level.getServer())
                                .myPercent(p.getUUID()) + "%";
                    }
                    names.add(line);
                }
            }
            String[] lines = new String[]{"§8nobody", "", "", ""};
            if (!names.isEmpty()) {
                for (int n = 0; n < 4; n++) {
                    // Four names fit. A fifth becomes "+N more" on the last line,
                    // because a truncated list that does not say it is truncated
                    // is worse than no list.
                    if (n == 3 && names.size() > 4) {
                        lines[n] = "§8+" + (names.size() - 3) + " more";
                    } else if (n < names.size()) {
                        lines[n] = "§f" + names.get(n);
                    } else {
                        lines[n] = "";
                    }
                }
            }
            // A separator no player name or level can contain.
            String joined = String.join("\n", lines);
            if (joined.equals(ROSTER_DRAWN[i])) {
                continue;
            }
            ROSTER_DRAWN[i] = joined;
            MazeSigns.write(level, GladeStones.roster(i), false, lines);
        }
    }

    /** Forces the stones to be rewritten, whatever they currently say. */
    public static void forgetRoster() {
        java.util.Arrays.fill(ROSTER_DRAWN, null);
    }

    private static void lantern(Bulk.Writer w, int x, int y, int z, boolean hanging) {
        w.set(x, y, z, hanging ? Deco.hangingLantern(false) : s(Blocks.LANTERN));
    }

    // ------------------------------------------------------------------
    // The fire, and the beds
    // ------------------------------------------------------------------

    private static final int FIRE_X = CX + 8;
    private static final int FIRE_Z = CZ - 7;

    private static final Block[] BEDS = {Blocks.GREEN_BED, Blocks.BROWN_BED, Blocks.CYAN_BED, Blocks.GRAY_BED,
            Blocks.RED_BED, Blocks.YELLOW_BED};

    /** A fire with logs round it by the larder, and somewhere to lie down under the old oak. */
    private static void camp(Bulk.Writer w) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                w.set(FIRE_X + dx, Y, FIRE_Z + dz, s(dx == 0 && dz == 0 ? Blocks.HAY_BLOCK : Blocks.COBBLESTONE));
                if (dx != 0 && dz != 0) {
                    w.set(FIRE_X + dx, Y + 1, FIRE_Z + dz, Deco.slab(Blocks.COBBLESTONE_SLAB, false));
                }
            }
        }
        // On a bale, so the smoke goes up over the wall.
        w.set(FIRE_X, Y + 1, FIRE_Z, s(Blocks.CAMPFIRE).setValue(BlockStateProperties.SIGNAL_FIRE, true));
        for (int i = -1; i <= 1; i++) {
            w.set(FIRE_X + i, Y, FIRE_Z + 3, s(Blocks.COARSE_DIRT));
            w.set(FIRE_X - 3, Y, FIRE_Z + i, s(Blocks.COARSE_DIRT));
            w.set(FIRE_X + i, Y + 1, FIRE_Z + 3, MazeStone.lying(Blocks.OAK_LOG, Direction.Axis.X));
            w.set(FIRE_X - 3, Y + 1, FIRE_Z + i, MazeStone.lying(Blocks.SPRUCE_LOG, Direction.Axis.Z));
        }

        int x = GladeLand.OAK_X;
        int z = GladeLand.OAK_Z;
        bed(w, x - 7, z + 2, Direction.EAST, BEDS[0]);
        bed(w, x - 3, z + 7, Direction.NORTH, BEDS[1]);
        bed(w, x + 1, z + 7, Direction.NORTH, BEDS[2]);
        bed(w, x + 7, z + 2, Direction.WEST, BEDS[3]);
        bed(w, x - 7, z - 3, Direction.EAST, BEDS[4]);
        bed(w, x + 7, z - 3, Direction.WEST, BEDS[5]);
        for (int i = 0; i < 4; i++) {
            w.set(stores().get(i), storeBarrel());
        }
    }

    private static void bed(Bulk.Writer w, int x, int z, Direction head, Block kind) {
        BlockState bed = s(kind).setValue(BedBlock.FACING, head);
        int hx = x + head.getStepX();
        int hz = z + head.getStepZ();
        int up = GladeLand.top(x, z);
        for (int y = up + 1; y <= up + 2; y++) {
            w.set(x, y, z, s(Blocks.AIR));
            w.set(hx, y, hz, s(Blocks.AIR));
        }
        w.set(x, up, z, s(Blocks.MOSS_BLOCK));
        w.set(hx, up, hz, s(Blocks.MOSS_BLOCK));
        w.set(x, up + 1, z, bed.setValue(BedBlock.PART, BedPart.FOOT));
        w.set(hx, up + 1, hz, bed.setValue(BedBlock.PART, BedPart.HEAD));
    }

    /** Where things are kept, in the order they are filled: behind the old oak, out of the way. */
    static List<BlockPos> stores() {
        List<BlockPos> out = new ArrayList<>();
        int z = GladeLand.OAK_Z - 6;
        for (int h = 1; h <= 3; h++) {
            for (int i = 0; i < 10; i++) {
                // From the middle outwards.
                int x = GladeLand.OAK_X + (i % 2 == 0 ? i / 2 : -1 - i / 2);
                out.add(new BlockPos(x, GladeLand.top(x, z) + h, z));
            }
        }
        return out;
    }

    static BlockState storeBarrel() {
        return s(Blocks.BARREL).setValue(BlockStateProperties.FACING, Direction.NORTH);
    }

    // ------------------------------------------------------------------
    // The field
    // ------------------------------------------------------------------

    /** How far out from the middle of the patch there might be anything planted. */
    private static final int FIELD_REACH = 12;

    /** The patch they feed themselves from: a clearing somebody dug over, with a trickle of water through it. */
    private static void field(ServerLevel level, Bulk.Writer w) {
        RandomSource rng = RandomSource.create(0xF1E1D);
        for (int x = GladeLand.PATCH_X - FIELD_REACH; x <= GladeLand.PATCH_X + FIELD_REACH; x++) {
            for (int z = GladeLand.PATCH_Z - FIELD_REACH; z <= GladeLand.PATCH_Z + FIELD_REACH; z++) {
                if (GladeLand.rill(x, z)) {
                    w.set(x, Y, z, s(Blocks.WATER));
                    continue;
                }
                if (!GladeLand.tilled(x, z)) {
                    if (GladeLand.patch(x, z) < 1.2 && GladeLand.chance(x, z, 0x76) < 0.6f) {
                        w.set(x, Y, z, s(Blocks.COARSE_DIRT));
                    }
                    continue;
                }
                w.set(x, Y, z, s(Blocks.FARMLAND).setValue(BlockStateProperties.MOISTURE, 7));
                // In drifts, the way things are planted by somebody with no ruler,
                // and at all ages: a field that starts at nothing is one nobody can
                // work on day one.
                float what = GladeLand.noise(x, z, 6, 0x77);
                Block crop = what < 0.36f ? Blocks.WHEAT : what < 0.52f ? Blocks.CARROTS
                        : what < 0.68f ? Blocks.POTATOES : Blocks.BEETROOTS;
                if (rng.nextInt(10) > 0) {
                    CropBlock kind = (CropBlock) crop;
                    w.set(x, Y + 1, z, kind.getStateForAge(rng.nextInt(kind.getMaxAge() + 1)));
                }
            }
        }
        BlockPos sign = new BlockPos(GladeLand.PATCH_X + 11, Y + 1, GladeLand.PATCH_Z + 2);
        w.set(sign.below(), s(Blocks.GRASS_BLOCK));
        w.set(sign.above(), s(Blocks.AIR));
        MazeSigns.standing(level, sign, 12, "§2THE FIELD", "§0Everything", "§0we eat.");
        BlockPos heap = new BlockPos(GladeLand.PATCH_X + 10, Y + 1, GladeLand.PATCH_Z + 4);
        w.set(heap.below(), s(Blocks.DIRT));
        w.set(heap, s(Blocks.COMPOSTER));
        w.set(heap.above(), s(Blocks.AIR));
    }

    /**
     * The field comes on overnight.
     *
     * <p>Not decoration and not a convenience. Vanilla crop growth needs light
     * and a random tick, and this is a bespoke dimension with a barrier lid over
     * most of it - relying on the vanilla rules here would mean the Track-hoe's
     * job quietly did not exist on some worlds and did on others, which is the
     * worst kind of bug because it looks like bad luck. Growing the field
     * explicitly at dawn makes the job work the same way everywhere.
     *
     * <p>It also gives the day counter something to be. A day in the Glade is
     * now a day the field moved, whether or not anybody ran the maze.
     */
    public static void growField(ServerLevel level, RandomSource rng, int greenThumb) {
                for (int x = GladeLand.PATCH_X - FIELD_REACH; x <= GladeLand.PATCH_X + FIELD_REACH; x++) {
            for (int z = GladeLand.PATCH_Z - FIELD_REACH; z <= GladeLand.PATCH_Z + FIELD_REACH; z++) {
                BlockPos at = new BlockPos(x, Y + 1, z);
                BlockState state = level.getBlockState(at);
                if (!(state.getBlock() instanceof CropBlock crop)) {
                    // Harvested ground reseeds itself. Somebody planted this field
                    // long before you arrived and it is not going to stop because
                    // the last Glader forgot to put a seed back.
                    if (state.isAir() && rng.nextInt(Math.max(1, 4 - greenThumb)) == 0
                            && level.getBlockState(at.below()).is(Blocks.FARMLAND)) {
                        int roll = rng.nextInt(3);
                        level.setBlock(at, roll == 0 ? Blocks.WHEAT.defaultBlockState()
                                : roll == 1 ? Blocks.CARROTS.defaultBlockState()
                                : Blocks.POTATOES.defaultBlockState(), 2);
                    }
                    continue;
                }
                if (crop.isMaxAge(state)) {
                    continue;
                }
                // growCrops rather than setting the age property directly: beetroot
                // and wheat do not share an age range, and the block already knows
                // its own. Twice, so a day is a visible step rather than a nudge.
                crop.growCrops(level, at, state);
                crop.growCrops(level, at, level.getBlockState(at));
                // Green Thumb: the field comes on further under a good farmer.
                for (int extra = 0; extra < greenThumb; extra++) {
                    BlockState now = level.getBlockState(at);
                    if (!(now.getBlock() instanceof CropBlock c2)
                            || c2.isMaxAge(now)) {
                        break;
                    }
                    c2.growCrops(level, at, now);
                }
            }
        }
    }
}

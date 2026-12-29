package com.jrpetty.aztecabyss.maze;

import com.jrpetty.aztecabyss.worldgen.Bulk;
import com.jrpetty.aztecabyss.worldgen.Deco;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayDeque;

/**
 * The eight courts: one open square in the middle of each section, with the one
 * thing in it that you would use to describe where you were.
 *
 * <p>There were no landmarks. Every cell of the maze was four blocks of corridor,
 * so the only honest answer to "where are you" was a pair of coordinates. Now a
 * road out of the Glade ends at the ribs, or the gear, or the tree, and "I'm two
 * turns past the tree" is a sentence.
 *
 * <p>Three cells by three, sixteen blocks of clear floor, open to the full height
 * of the walls. Every centrepiece leaves a way round it four blocks wide and
 * three high, which is what a Griever takes up: a landmark it could not get past
 * would be somewhere to stand and wait for morning.
 */
public final class MazeCourts {

    /** Clear floor runs 1 to 16 on both axes of a court eighteen across. */
    static final int SIZE = MazeData.CELL * 3;
    private static final int Y = MazeData.FLOOR_Y;
    /** How far in from the walls a court is kept clear, and how high. */
    static final int WAY = 4;
    static final int HEADROOM = 3;

    private static final Direction[] FLAT = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};

    private MazeCourts() {
    }

    static int originX(int section) {
        return (MazePlan.court(section)[0] - 1) * MazeData.CELL;
    }

    static int originZ(int section) {
        return (MazePlan.court(section)[1] - 1) * MazeData.CELL;
    }

    /** The stone that says where you are. Its signs do not come off. */
    public static BlockPos waystone(int section) {
        return new BlockPos(originX(section) + WAY + 1, Y + 1, originZ(section) + WAY + 1);
    }

    /** Where the section's cache is put out each morning. */
    public static BlockPos cache(int section) {
        return new BlockPos(originX(section) + 16 - WAY, Y + 1, originZ(section) + 16 - WAY);
    }

    /** Part of a waystone, and not to be taken down. */
    static boolean isFixture(BlockPos at) {
        for (int s = 0; s < MazePlan.SECTIONS; s++) {
            BlockPos w = waystone(s);
            if (Math.abs(at.getX() - w.getX()) <= 1 && Math.abs(at.getZ() - w.getZ()) <= 1
                    && at.getY() >= w.getY() && at.getY() <= w.getY() + 3) {
                return true;
            }
        }
        return false;
    }

    /** Whether a column inside a court is wall. */
    static boolean solid(int section, int x, int z, boolean openW, boolean openE, boolean openN, boolean openS) {
        int lx = x - originX(section);
        int lz = z - originZ(section);
        int ax = Math.floorMod(x, MazeData.CELL);
        int az = Math.floorMod(z, MazeData.CELL);
        boolean gapX = ax >= MazeData.CORRIDOR_MIN && ax <= MazeData.CORRIDOR_MAX;
        boolean gapZ = az >= MazeData.CORRIDOR_MIN && az <= MazeData.CORRIDOR_MAX;
        boolean rimX = lx == 0 || lx == SIZE - 1;
        boolean rimZ = lz == 0 || lz == SIZE - 1;
        if (!rimX && !rimZ) {
            return false;
        }
        if (rimX && rimZ) {
            return true;
        }
        if (rimX) {
            return !(gapZ && (lx == 0 ? openW : openE));
        }
        return !(gapX && (lz == 0 ? openN : openS));
    }

    // ------------------------------------------------------------------
    // Building
    // ------------------------------------------------------------------

    /** Where one court is being drawn, so the drawing can be in court coordinates. */
    private record Pen(Bulk.Writer w, int ox, int oz, int salt) {

        /** @param h 0 for the floor, 1 for the block standing on it */
        void set(int lx, int h, int lz, BlockState state) {
            if (lx < 1 || lz < 1 || lx > 16 || lz > 16 || Y + h > MazeData.WALL_TOP_Y) {
                return;
            }
            w.set(ox + lx, Y + h, oz + lz, state);
        }

        void soft(int lx, int h, int lz, BlockState state) {
            if (get(lx, h, lz).isAir()) {
                set(lx, h, lz, state);
            }
        }

        BlockState get(int lx, int h, int lz) {
            return w.state(ox + lx, Y + h, oz + lz);
        }

        BlockPos at(int lx, int h, int lz) {
            return new BlockPos(ox + lx, Y + h, oz + lz);
        }

        float dice(int lx, int h, int lz, int more) {
            return Deco.hashUnit(ox + lx, h, oz + lz, salt + more);
        }
    }

    private static BlockState s(Block b) {
        return b.defaultBlockState();
    }

    private static BlockState leaf(Block b) {
        return b.defaultBlockState().setValue(BlockStateProperties.PERSISTENT, true);
    }

    static void build(ServerLevel level, int section) {
        Pen p = new Pen(Bulk.writer(level), originX(section), originZ(section), 0xC0 + section * 16);
        mosaic(p, section);
        switch (section) {
            case MazePlan.HIVE -> nest(p);
            case MazePlan.RUSTWORKS -> gear(p);
            case MazePlan.OVERGROWTH -> oldTree(p);
            case MazePlan.BONEYARD -> ribs(p);
            case MazePlan.CISTERN -> well(p);
            case MazePlan.FROST -> fountain(p);
            case MazePlan.HOLLOW -> geode(p);
            default -> cherry(p);
        }
        clearWay(level, p);
        knit(level, p);
        BlockPos cache = cache(section);
        for (int h = 0; h < 2; h++) {
            level.setBlock(cache.above(h), Blocks.AIR.defaultBlockState(), 2);
        }
        stone(level, section);
    }

    /** Whether this is part of the way round the outside, which nothing may stand in. */
    private static boolean onTheWay(int lx, int h, int lz) {
        return h >= 1 && h <= HEADROOM && (lx <= WAY || lz <= WAY || lx > 16 - WAY || lz > 16 - WAY);
    }

    private static boolean inTheWay(ServerLevel level, BlockPos at, BlockState state) {
        VoxelShape shape = state.getCollisionShape(level, at);
        return !shape.isEmpty() && shape.max(Direction.Axis.Y) > 0.6;
    }

    /** Takes out whatever the landmark put in the way round it. */
    private static void clearWay(ServerLevel level, Pen p) {
        for (int lx = 1; lx <= 16; lx++) {
            for (int lz = 1; lz <= 16; lz++) {
                for (int h = HEADROOM; h >= 1; h--) {
                    if (onTheWay(lx, h, lz) && inTheWay(level, p.at(lx, h, lz), p.get(lx, h, lz))) {
                        p.set(lx, h, lz, Blocks.AIR.defaultBlockState());
                    }
                }
            }
        }
    }

    /**
     * Joins up whatever only meets the rest of the landmark at a corner.
     *
     * <p>Everything in here is a curve worked out in fractions and then rounded to
     * blocks, and rounding leaves a rib or an icicle as a line of blocks with
     * daylight between them. So: everything that can be got to from the floor or
     * the walls through a face is standing up. Whatever is left is joined to that
     * with one more block of itself, until there is nothing left.
     */
    private static void knit(ServerLevel level, Pen p) {
        int tall = MazeData.WALL_TOP_Y - Y + 1;
        boolean[][][] held = new boolean[SIZE][tall][SIZE];
        ArrayDeque<int[]> queue = new ArrayDeque<>();
        for (int lx = 0; lx < SIZE; lx++) {
            for (int lz = 0; lz < SIZE; lz++) {
                boolean rim = lx == 0 || lz == 0 || lx == SIZE - 1 || lz == SIZE - 1;
                for (int h = 0; h < (rim ? tall : 1); h++) {
                    if (!p.get(lx, h, lz).isAir()) {
                        held[lx][h][lz] = true;
                        queue.add(new int[]{lx, h, lz});
                    }
                }
            }
        }
        int[] join;
        do {
            while (!queue.isEmpty()) {
                int[] c = queue.poll();
                for (Direction d : Direction.values()) {
                    int lx = c[0] + d.getStepX();
                    int h = c[1] + d.getStepY();
                    int lz = c[2] + d.getStepZ();
                    if (lx >= 0 && h >= 0 && lz >= 0 && lx < SIZE && h < tall && lz < SIZE
                            && !held[lx][h][lz] && !p.get(lx, h, lz).isAir()) {
                        held[lx][h][lz] = true;
                        queue.add(new int[]{lx, h, lz});
                    }
                }
            }
            join = join(level, p, held, tall, 2);
            if (join == null) {
                join = join(level, p, held, tall, 3);
            }
            if (join != null) {
                held[join[0]][join[1]][join[2]] = true;
                queue.add(join);
            }
        } while (join != null);
    }

    /**
     * Puts in one block between something loose and something that is not.
     *
     * @param apart 2 to look along the edges of blocks, 3 to look across their corners
     * @return where it went, or null if there is nothing loose left that close
     */
    private static int[] join(ServerLevel level, Pen p, boolean[][][] held, int tall, int apart) {
        for (int h = 1; h < tall; h++) {
            for (int lx = 1; lx <= 16; lx++) {
                for (int lz = 1; lz <= 16; lz++) {
                    if (held[lx][h][lz]) {
                        continue;
                    }
                    BlockState loose = p.get(lx, h, lz);
                    // Leaves are allowed to be ragged, and only whole blocks can hold anything up.
                    if (loose.isAir() || loose.is(BlockTags.LEAVES)
                            || !loose.isCollisionShapeFullBlock(level, p.at(lx, h, lz))) {
                        continue;
                    }
                    for (int dx = -1; dx <= 1; dx++) {
                        for (int dh = -1; dh <= 1; dh++) {
                            for (int dz = -1; dz <= 1; dz++) {
                                if (Math.abs(dx) + Math.abs(dh) + Math.abs(dz) != apart
                                        || lx + dx < 0 || lz + dz < 0 || lx + dx >= SIZE || lz + dz >= SIZE
                                        || h + dh < 0 || h + dh >= tall || !held[lx + dx][h + dh][lz + dz]) {
                                    continue;
                                }
                                // Next to the one that is held, one step back towards the loose one.
                                int[][] ways = {{lx + dx, h, lz + dz}, {lx, h + dh, lz + dz}, {lx + dx, h + dh, lz}};
                                for (int[] at : ways) {
                                    boolean same = at[0] == lx + dx && at[1] == h + dh && at[2] == lz + dz;
                                    if (!same && at[0] >= 1 && at[2] >= 1 && at[0] <= 16 && at[2] <= 16 && at[1] >= 1
                                            && !onTheWay(at[0], at[1], at[2]) && p.get(at[0], at[1], at[2]).isAir()) {
                                        p.set(at[0], at[1], at[2], loose);
                                        return at;
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        return null;
    }

    /** A ring let into the floor, so the court reads as one from the road. */
    private static void mosaic(Pen p, int section) {
        MazeStone.Palette pal = MazeStone.palette(section);
        for (int lx = 1; lx <= 16; lx++) {
            for (int lz = 1; lz <= 16; lz++) {
                double d = Math.hypot(lx - 8.5, lz - 8.5);
                if (d > 6.7 && d < 7.8) {
                    p.set(lx, 0, lz, pal.band());
                } else if (d > 5.6 && d <= 6.7 && (lx + lz) % 2 == 0) {
                    p.set(lx, 0, lz, pal.accent());
                }
            }
        }
    }

    /** What the Hive is built round. It goes most of the way up, and it has grown into the walls. */
    private static void nest(Pen p) {
        for (int h = 0; h <= 27; h++) {
            double r = h < 7 ? 4.4 - h * 0.34 : 2.05 - (h - 7) * 0.055;
            double sway = Math.sin(h * 0.32) * 0.9;
            double swayZ = Math.cos(h * 0.27) * 0.8 - 0.8;
            for (int lx = 2; lx <= 15; lx++) {
                for (int lz = 2; lz <= 15; lz++) {
                    double d = Math.hypot(lx - 8.5 - sway, lz - 8.5 - swayZ);
                    double edge = r + (p.dice(lx, h / 2, lz, 1) - 0.5) * 1.1;
                    if (d > edge) {
                        continue;
                    }
                    float roll = p.dice(lx, h, lz, 2);
                    p.set(lx, h, lz, s(roll < 0.07f ? Blocks.SHROOMLIGHT
                            : roll < 0.30f ? Blocks.BLACKSTONE : Blocks.NETHER_WART_BLOCK));
                }
            }
        }
        // Strands out to the four corners, where there is always something to hold on to.
        int[][] corners = {{1, 1}, {16, 1}, {1, 16}, {16, 16}};
        for (int c = 0; c < 4; c++) {
            int base = 17 + c * 3;
            for (int i = 0; i <= 30; i++) {
                double t = i / 30.0;
                int lx = (int) Math.round(8.5 + (corners[c][0] - 8.5) * t);
                int lz = (int) Math.round(8.5 + (corners[c][1] - 8.5) * t);
                int h = base + (int) Math.round(6 * t - 5 * Math.sin(Math.PI * t));
                p.soft(lx, h, lz, s(Blocks.NETHER_WART_BLOCK));
                p.soft(lx, h + 1, lz, s(Blocks.NETHER_WART_BLOCK));
                if (i % 4 == 2 && t > 0.25 && p.get(lx, h - 1, lz).isAir()) {
                    int drop = Math.min(h - 10, 2 + (int) (p.dice(lx, h, lz, 3) * 6));
                    for (int k = 1; k <= drop; k++) {
                        if (!p.get(lx, h - k, lz).isAir()) {
                            break;
                        }
                        boolean last = k == drop || !p.get(lx, h - k - 1, lz).isAir();
                        p.set(lx, h - k, lz, last
                                ? s(Blocks.WEEPING_VINES).setValue(BlockStateProperties.AGE_25, 25)
                                : s(Blocks.WEEPING_VINES_PLANT));
                        if (last) {
                            break;
                        }
                    }
                }
            }
        }
    }

    /** A gear the height of a house, on an axle between two piers. */
    private static void gear(Pen p) {
        double cy = 13.0;
        for (int lz : new int[]{6, 11}) {
            for (int h = 0; h <= 13; h++) {
                int half = h < 5 ? 2 : 1;
                for (int lx = 9 - half; lx <= 8 + half; lx++) {
                    p.set(lx, h, lz, s(h % 5 == 4 ? Blocks.CHISELED_TUFF_BRICKS : Blocks.TUFF_BRICKS));
                }
            }
            for (int lx = 7; lx <= 10; lx++) {
                p.set(lx, 14, lz, s(Blocks.POLISHED_TUFF));
            }
        }
        for (int lz = 5; lz <= 12; lz++) {
            for (int lx = 8; lx <= 9; lx++) {
                for (int h = 12; h <= 13; h++) {
                    p.set(lx, h, lz, s(Blocks.WAXED_COPPER_BLOCK));
                }
            }
        }
        for (int lx = 1; lx <= 16; lx++) {
            for (int h = 4; h <= 22; h++) {
                double dx = lx - 8.5;
                double dy = h - (cy - 0.5);
                double d = Math.hypot(dx, dy);
                double a = Math.atan2(dy, dx);
                boolean tooth = Math.floorMod((int) Math.floor(a / (Math.PI / 12.0)), 2) == 0;
                boolean spoke = d < 6.2 && (Math.abs(dx) < 1.1 || Math.abs(dy) < 1.1);
                boolean rim = d >= 5.2 && d < 6.7;
                boolean cog = d >= 6.7 && d < 7.7 && tooth;
                if (!rim && !cog && !spoke && d >= 2.3) {
                    continue;
                }
                for (int lz = 8; lz <= 9; lz++) {
                    float roll = p.dice(lx, h, lz, 1);
                    p.set(lx, h, lz, s(cog ? Blocks.WAXED_EXPOSED_CUT_COPPER
                            : roll < 0.45f ? Blocks.WAXED_OXIDIZED_CUT_COPPER
                            : roll < 0.85f ? Blocks.WAXED_WEATHERED_CUT_COPPER : Blocks.WAXED_WEATHERED_COPPER));
                }
            }
        }
        // A gantry across the court, and the chains that ran the thing.
        for (int lx = 1; lx <= 16; lx++) {
            for (int lz : new int[]{4, 13}) {
                p.set(lx, 29, lz, s(Blocks.WAXED_OXIDIZED_COPPER));
                p.set(lx, 30, lz, s(Blocks.POLISHED_TUFF));
            }
        }
        for (int lx : new int[]{3, 6, 11, 14}) {
            for (int lz : new int[]{4, 13}) {
                int drop = 6 + (int) (p.dice(lx, 0, lz, 2) * 12);
                for (int k = 1; k <= drop; k++) {
                    p.soft(lx, 29 - k, lz, s(Blocks.CHAIN));
                }
                p.soft(lx, 28 - drop, lz, s(Blocks.WAXED_COPPER_BULB).setValue(BlockStateProperties.LIT, true));
            }
        }
        for (int lx : new int[]{8, 9}) {
            for (int lz : new int[]{4, 13}) {
                for (int h = 21; h <= 28; h++) {
                    p.soft(lx, h, lz, s(Blocks.CHAIN));
                }
            }
        }
    }

    /** The tree the Overgrowth came from. */
    private static void oldTree(Pen p) {
        for (int h = 0; h <= 31; h++) {
            double r = h == 0 ? 3.4 : h < 6 ? 3.1 - h * 0.22 : 1.9 - (h - 6) * 0.03;
            for (int lx = 4; lx <= 13; lx++) {
                for (int lz = 4; lz <= 13; lz++) {
                    double dx = lx - 8.5;
                    double dz = lz - 8.5;
                    double a = Math.atan2(dz, dx);
                    // Flutes at the foot, so it stands on roots rather than on a cylinder.
                    double flare = h < 6 ? (6 - h) * 0.22 * Math.max(0.0, Math.cos(a * 5.0 + 0.6)) : 0.0;
                    if (Math.hypot(dx, dz) <= r + flare) {
                        p.set(lx, h, lz, h == 0 ? s(Blocks.ROOTED_DIRT)
                                : p.dice(lx, h, lz, 1) < 0.12f ? s(Blocks.MOSS_BLOCK)
                                : MazeStone.upright(Blocks.OAK_WOOD));
                    }
                }
            }
        }
        // Six limbs, each running up into a mass of leaves.
        for (int i = 0; i < 6; i++) {
            double a = i * Math.PI / 3.0 + 0.35;
            int from = 18 + (i * 5) % 9;
            double reach = 5.6 + (i % 3) * 0.7;
            double endX = 8.5;
            double endZ = 8.5;
            int endH = from;
            for (int k = 0; k <= 24; k++) {
                double t = k / 24.0;
                endX = 8.5 + Math.cos(a) * reach * t;
                endZ = 8.5 + Math.sin(a) * reach * t;
                endH = from + (int) Math.round(6.0 * t * t + 2.0 * t);
                int lx = (int) Math.round(endX);
                int lz = (int) Math.round(endZ);
                p.set(lx, endH, lz, MazeStone.upright(Blocks.OAK_WOOD));
                p.set(lx, endH - 1, lz, MazeStone.upright(Blocks.OAK_WOOD));
                if (k == 14) {
                    // A lamp somebody hung out here, and nobody has let go out.
                    int links = 3 + i % 3;
                    for (int c = 0; c < links; c++) {
                        p.soft(lx, endH - 2 - c, lz, s(Blocks.CHAIN));
                    }
                    if (p.get(lx, endH - 1 - links, lz).is(Blocks.CHAIN)) {
                        p.soft(lx, endH - 2 - links, lz, s(Blocks.LANTERN)
                                .setValue(BlockStateProperties.HANGING, true));
                    }
                }
            }
            crown(p, endX, endH + 1, endZ, 4.2, 2.9, i % 2 == 0 ? Blocks.OAK_LEAVES : Blocks.JUNGLE_LEAVES,
                    Blocks.AZALEA_LEAVES);
        }
        crown(p, 8.5, 34, 8.5, 6.4, 4.0, Blocks.OAK_LEAVES, Blocks.FLOWERING_AZALEA_LEAVES);
        for (int lx = 1; lx <= 16; lx++) {
            for (int lz = 1; lz <= 16; lz++) {
                double d = Math.hypot(lx - 8.5, lz - 8.5);
                if (d > 5.6 || !p.get(lx, 1, lz).isAir()) {
                    continue;
                }
                p.set(lx, 0, lz, s(Blocks.MOSS_BLOCK));
                float roll = p.dice(lx, 1, lz, 4);
                if (roll < 0.45f) {
                    p.set(lx, 1, lz, s(roll < 0.2f ? Blocks.FERN : roll < 0.34f ? Blocks.SHORT_GRASS : Blocks.MOSS_CARPET));
                }
            }
        }
    }

    private static void crown(Pen p, double cx, double ch, double cz, double wide, double high, Block a, Block b) {
        for (int lx = 1; lx <= 16; lx++) {
            for (int lz = 1; lz <= 16; lz++) {
                for (int h = (int) (ch - high - 1); h <= ch + high + 1; h++) {
                    double dx = (lx - cx) / wide;
                    double dz = (lz - cz) / wide;
                    double dy = (h - ch) / high;
                    if (dx * dx + dy * dy + dz * dz + p.dice(lx, h, lz, 5) * 0.4 <= 1.05) {
                        p.soft(lx, h, lz, leaf(p.dice(lx, h, lz, 6) < 0.28f ? b : a));
                    }
                }
            }
        }
    }

    /**
     * What is left of whatever died here, and it was here first: the walls were
     * put up round it, and through it. Two pairs of ribs run into the stone and
     * hold the rest up. You walk in underneath.
     */
    private static void ribs(Pen p) {
        for (int lx = 1; lx <= 13; lx++) {
            int sag = lx < 3 ? 2 : lx < 5 ? 1 : 0;
            for (int lz = 8; lz <= 9; lz++) {
                p.set(lx, 13 - sag, lz, MazeStone.lying(Blocks.BONE_BLOCK, Direction.Axis.X));
                if (lx % 2 == 0) {
                    p.set(lx, 14 - sag, lz, MazeStone.upright(Blocks.BONE_BLOCK));
                }
            }
        }
        // Six and twelve are where the corner posts are, so there is always wall there.
        for (int lx : new int[]{3, 6, 9, 12}) {
            boolean whole = lx % 6 == 0;
            for (int side = -1; side <= 1; side += 2) {
                // The odd ones are broken off, and not both at the same height.
                double stop = whole ? 1.0 : side < 0 ? 0.80 : 0.68;
                for (int k = 0; k <= 90 * stop; k++) {
                    double t = k / 90.0 * Math.PI / 2.0;
                    int h = 4 + (int) Math.round(Math.cos(t) * (lx == 3 ? 8 : 9));
                    int lz = (int) Math.round(8.5 + side * (0.5 + Math.sin(t) * 6.9));
                    p.set(lx, h, lz, k < 40 ? MazeStone.lying(Blocks.BONE_BLOCK, Direction.Axis.Z)
                            : MazeStone.upright(Blocks.BONE_BLOCK));
                }
            }
        }
        // The skull, still on the end of the spine and still looking down the court.
        for (int lx = 13; lx <= 16; lx++) {
            for (int lz = 6; lz <= 11; lz++) {
                for (int h = 7; h <= 12; h++) {
                    boolean corner = (lz == 6 || lz == 11) && (h == 12 || h == 7);
                    boolean socket = lx >= 15 && h >= 9 && h <= 10 && (lz == 7 || lz == 10);
                    boolean nose = lx == 16 && h == 8 && (lz == 8 || lz == 9);
                    boolean jaw = h == 7 && lx < 14;
                    if (corner || socket || nose || jaw) {
                        continue;
                    }
                    p.set(lx, h, lz, s(h == 7 && lz % 2 == 0 ? Blocks.CALCITE : Blocks.BONE_BLOCK));
                }
            }
        }
        for (int[] at : new int[][]{{6, 12}, {9, 5}, {10, 12}, {7, 7}, {11, 10}, {5, 9}}) {
            if (p.get(at[0], 1, at[1]).isAir()) {
                p.set(at[0], 1, at[1], p.dice(at[0], 1, at[1], 7) < 0.5f
                        ? s(Blocks.CANDLE).setValue(BlockStateProperties.CANDLES, 3).setValue(BlockStateProperties.LIT, true)
                        : s(Blocks.SKELETON_SKULL).setValue(BlockStateProperties.ROTATION_16, at[0] % 16));
            }
        }
    }

    /** Where the water goes. Deep enough to drop into, and lit from the bottom. */
    private static void well(Pen p) {
        for (int lx = 2; lx <= 15; lx++) {
            for (int lz = 2; lz <= 15; lz++) {
                double d = Math.hypot(lx - 8.5, lz - 8.5);
                if (d > 5.9) {
                    continue;
                }
                boolean lining = d > 4.9;
                for (int h = 0; h >= -4; h--) {
                    boolean bed = h == -4;
                    p.set(lx, h, lz, lining || bed
                            ? s(bed && !lining && (lx + lz) % 4 == 0 ? Blocks.SEA_LANTERN
                                    : h == 0 ? Blocks.DARK_PRISMARINE : Blocks.PRISMARINE_BRICKS)
                            : s(Blocks.WATER));
                }
            }
        }
        for (int h = -3; h <= 17; h++) {
            int half = h < 3 ? 2 : h < 12 ? 1 : h < 15 ? 2 : 1;
            for (int lx = 9 - half; lx <= 8 + half; lx++) {
                for (int lz = 9 - half; lz <= 8 + half; lz++) {
                    p.set(lx, h, lz, s(h == 16 ? Blocks.SEA_LANTERN
                            : h == 2 || h >= 12 && h <= 14 ? Blocks.DARK_PRISMARINE
                            : p.dice(lx, h, lz, 1) < 0.35f ? Blocks.PRISMARINE : Blocks.PRISMARINE_BRICKS));
                }
            }
        }
        // Four spouts in the lip, each falling clear into the pool. The spring is
        // a block back inside the stone with only the one way out of it, or it
        // would run off round the outside of the pillar as well.
        for (int[] at : new int[][]{{8, 7, 0, -1}, {9, 10, 0, 1}, {7, 9, -1, 0}, {10, 8, 1, 0}}) {
            int lx = at[0] + at[2];
            int lz = at[1] + at[3];
            p.set(at[0], 13, at[1], s(Blocks.WATER));
            p.set(lx, 13, lz, s(Blocks.WATER).setValue(BlockStateProperties.LEVEL, 1));
            for (int h = 1; h <= 12; h++) {
                p.set(lx, h, lz, s(Blocks.WATER).setValue(BlockStateProperties.LEVEL, 8));
            }
        }
        for (int[] at : new int[][]{{5, 7}, {12, 10}, {7, 12}, {10, 5}}) {
            if (p.get(at[0], 0, at[1]).is(Blocks.WATER) && p.get(at[0], 1, at[1]).isAir()) {
                p.set(at[0], 1, at[1], s(Blocks.LILY_PAD));
            }
        }
    }

    /** A fountain that froze while it was running. */
    private static void fountain(Pen p) {
        for (int lx = 2; lx <= 15; lx++) {
            for (int lz = 2; lz <= 15; lz++) {
                double d = Math.hypot(lx - 8.5, lz - 8.5);
                if (d <= 4.5) {
                    p.set(lx, 0, lz, s(Blocks.POLISHED_DIORITE));
                    p.set(lx, 1, lz, s(d > 3.6 ? Blocks.POLISHED_DIORITE : Blocks.PACKED_ICE));
                }
            }
        }
        for (int h = 2; h <= 17; h++) {
            double r = h < 5 ? 1.9 : h < 13 ? 1.2 : 0.8;
            for (int lx = 6; lx <= 11; lx++) {
                for (int lz = 6; lz <= 11; lz++) {
                    if (Math.hypot(lx - 8.5, lz - 8.5) <= r) {
                        p.set(lx, h, lz, s(h < 5 ? Blocks.POLISHED_DIORITE
                                : p.dice(lx, h, lz, 1) < 0.5f ? Blocks.BLUE_ICE : Blocks.PACKED_ICE));
                    }
                }
            }
        }
        // Eight jets, caught on their way down.
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4.0 + 0.2;
            double reach = i % 2 == 0 ? 3.2 : 2.3;
            int top = i % 2 == 0 ? 17 : 11;
            int last = top;
            for (int k = 0; k <= 40; k++) {
                double t = k / 40.0;
                int lx = (int) Math.round(8.5 + Math.cos(a) * (0.6 + reach * t));
                int lz = (int) Math.round(8.5 + Math.sin(a) * (0.6 + reach * t));
                int h = (int) Math.round(top + 3.0 * t * 2.0 * (1.0 - t) - (top - 2) * t * t);
                // Down as well as across, so a steep stretch is a line and not a row of dots.
                for (int y = Math.min(h, last); y <= Math.max(h, last); y++) {
                    if (y >= 2) {
                        p.soft(lx, y, lz, s(k % 5 == 0 ? Blocks.BLUE_ICE : Blocks.PACKED_ICE));
                    }
                }
                last = h;
            }
        }
        for (int lx = 1; lx <= 16; lx++) {
            for (int lz = 1; lz <= 16; lz++) {
                double d = Math.hypot(lx - 8.5, lz - 8.5);
                int h = d <= 4.5 && d > 3.6 ? 2 : d > 4.5 ? 1 : -1;
                if (h > 0 && p.get(lx, h, lz).isAir() && p.dice(lx, h, lz, 3) < 0.6f
                        && !p.get(lx, h - 1, lz).is(Blocks.BLUE_ICE)) {
                    p.set(lx, h, lz, s(Blocks.SNOW));
                }
            }
        }
    }

    /** A geode the size of a room, split so you can walk through it. */
    private static void geode(Pen p) {
        double ch = 6.0;
        for (int lx = 2; lx <= 15; lx++) {
            for (int lz = 2; lz <= 15; lz++) {
                for (int h = 0; h <= 12; h++) {
                    double dx = lx - 8.5;
                    double dz = lz - 8.5;
                    double d = Math.sqrt(dx * dx + dz * dz + (h - ch) * (h - ch));
                    boolean split = Math.abs(dz - dx * 0.35) < 2.1 && h > 0 && h < 8
                            || dx * 0.8 + dz * 0.4 + (h - ch) > 6.0;
                    if (split || d > 5.7 || d < 3.3 && h > 0) {
                        continue;
                    }
                    p.set(lx, h, lz, s(d > 4.9 ? Blocks.SMOOTH_BASALT : d > 4.1 ? Blocks.CALCITE : Blocks.AMETHYST_BLOCK));
                }
            }
        }
        // Spikes of it: two pushed up out of the floor either side, leaning away
        // from it as they go, and three out of the top.
        double[][] spikes = {{5.4, 11.8, 1, 15}, {11.8, 5.2, 1, 19}, {7.0, 7.2, 9, 22}, {10.0, 9.8, 9, 17},
                {6.6, 10.6, 9, 14}};
        for (double[] k : spikes) {
            for (int h = (int) k[2]; h <= k[3]; h++) {
                double t = (h - k[2]) / (k[3] - k[2]);
                double r = 1.35 * (1.0 - t) + 0.25;
                double mx = k[0] + (k[0] - 8.5) * 0.55 * t;
                double mz = k[1] + (k[1] - 8.5) * 0.55 * t;
                for (int lx = 1; lx <= 16; lx++) {
                    for (int lz = 1; lz <= 16; lz++) {
                        if (Math.hypot(lx - mx, lz - mz) <= Math.max(0.72, r)) {
                            p.soft(lx, h, lz, s(p.dice(lx, h, lz, 2) < 0.8f ? Blocks.AMETHYST_BLOCK : Blocks.CALCITE));
                        }
                    }
                }
            }
        }
        // Crystal on every face of the inside, pointing in.
        for (int lx = 3; lx <= 14; lx++) {
            for (int lz = 3; lz <= 14; lz++) {
                for (int h = 1; h <= 11; h++) {
                    if (!p.get(lx, h, lz).isAir() || Math.hypot(Math.hypot(lx - 8.5, lz - 8.5), h - ch) > 4.6
                            || p.dice(lx, h, lz, 3) > 0.34f) {
                        continue;
                    }
                    for (Direction d : Direction.values()) {
                        if (p.get(lx + d.getStepX(), h + d.getStepY(), lz + d.getStepZ()).is(Blocks.AMETHYST_BLOCK)) {
                            p.set(lx, h, lz, s(p.dice(lx, h, lz, 4) < 0.6f
                                    ? Blocks.AMETHYST_CLUSTER : Blocks.LARGE_AMETHYST_BUD)
                                    .setValue(BlockStateProperties.FACING, d.getOpposite()));
                            break;
                        }
                    }
                }
            }
        }
    }

    /** A weeping cherry over a ring of moss. */
    private static void cherry(Pen p) {
        for (int lx = 1; lx <= 16; lx++) {
            for (int lz = 1; lz <= 16; lz++) {
                if (Math.hypot(lx - 8.5, lz - 8.5) <= 5.6) {
                    p.set(lx, 0, lz, s(Blocks.MOSS_BLOCK));
                }
            }
        }
        double tx = 8.5;
        double tz = 8.5;
        for (int h = 1; h <= 17; h++) {
            tx = 8.5 + Math.sin(h * 0.24) * 1.3;
            tz = 8.5 + Math.cos(h * 0.19) * 0.9 - 0.9;
            double r = h < 4 ? 1.75 : 1.1;
            for (int lx = 5; lx <= 12; lx++) {
                for (int lz = 5; lz <= 12; lz++) {
                    if (Math.hypot(lx - tx, lz - tz) <= r) {
                        p.set(lx, h, lz, MazeStone.upright(Blocks.CHERRY_WOOD));
                    }
                }
            }
        }
        for (int i = 0; i < 7; i++) {
            double a = i * Math.PI * 2.0 / 7.0;
            double reach = 5.4;
            for (int k = 0; k <= 20; k++) {
                double t = k / 20.0;
                int lx = (int) Math.round(tx + Math.cos(a) * reach * t);
                int lz = (int) Math.round(tz + Math.sin(a) * reach * t);
                int h = 15 + (int) Math.round(Math.sin(t * Math.PI * 0.75) * 4.0);
                p.set(lx, h, lz, MazeStone.upright(Blocks.CHERRY_WOOD));
            }
        }
        // The umbrella, then the strands down from it.
        for (int lx = 1; lx <= 16; lx++) {
            for (int lz = 1; lz <= 16; lz++) {
                double d = Math.hypot(lx - tx, lz - tz);
                if (d > 7.6) {
                    continue;
                }
                double top = 22.5 - d * d * 0.10;
                int under = (int) Math.round(top - 3.2);
                for (int h = under; h <= top; h++) {
                    if (p.dice(lx, h, lz, 1) < 0.94f) {
                        p.soft(lx, h, lz, leaf(Blocks.CHERRY_LEAVES));
                    }
                }
                p.soft(lx, under, lz, leaf(Blocks.CHERRY_LEAVES));
                if (d > 4.2 && p.dice(lx, 0, lz, 2) < 0.42f) {
                    int drop = 2 + (int) (p.dice(lx, 0, lz, 3) * 8.0);
                    for (int k = 1; k <= drop && under - k >= 5; k++) {
                        p.soft(lx, under - k, lz, leaf(Blocks.CHERRY_LEAVES));
                    }
                }
            }
        }
        for (int lx = 1; lx <= 16; lx++) {
            for (int lz = 1; lz <= 16; lz++) {
                if (!p.get(lx, 1, lz).isAir() || !MazeStone.soil(p.get(lx, 0, lz))) {
                    continue;
                }
                float roll = p.dice(lx, 1, lz, 4);
                if (roll < 0.62f) {
                    p.set(lx, 1, lz, s(Blocks.PINK_PETALS)
                            .setValue(BlockStateProperties.FLOWER_AMOUNT, 1 + (int) (roll * 6.4f))
                            .setValue(BlockStateProperties.HORIZONTAL_FACING, FLAT[(int) (roll * 97) % 4]));
                } else if (roll < 0.72f) {
                    p.set(lx, 1, lz, s(roll < 0.67f ? Blocks.PINK_TULIP : Blocks.ALLIUM));
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // The waystone
    // ------------------------------------------------------------------

    private static final String[] DOORS = {"NORTH", "EAST", "SOUTH", "WEST"};

    private static void stone(ServerLevel level, int section) {
        MazeStone.Palette pal = MazeStone.palette(section);
        BlockPos at = waystone(section);
        level.setBlock(at.below(), pal.plinth(), 2);
        level.setBlock(at, pal.plinth(), 2);
        level.setBlock(at.above(), s(Blocks.CHISELED_STONE_BRICKS), 2);
        level.setBlock(at.above(2), s(Blocks.LODESTONE), 2);
        String name = MazePlan.name(section).toUpperCase(java.util.Locale.ROOT);
        for (Direction d : FLAT) {
            BlockPos face = at.above().relative(d);
            level.setBlock(face, s(Blocks.DARK_OAK_WALL_SIGN)
                    .setValue(BlockStateProperties.HORIZONTAL_FACING, d), 2);
            if (level.getBlockEntity(face) instanceof SignBlockEntity be) {
                String back = "§7" + DOORS[MazePlan.doorFor(section)] + " door";
                String last = section == MazePlan.HIVE ? "§8no way out" : "§8one way out";
                be.updateText(t -> t.setMessage(0, Component.literal("§f" + name))
                        .setMessage(1, Component.literal(""))
                        .setMessage(2, Component.literal(back))
                        .setMessage(3, Component.literal(last)), true);
                be.setWaxed(true);
            }
        }
    }
}

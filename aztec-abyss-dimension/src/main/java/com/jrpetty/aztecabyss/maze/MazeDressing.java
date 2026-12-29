package com.jrpetty.aztecabyss.maze;

import com.jrpetty.aztecabyss.worldgen.Bulk;
import com.jrpetty.aztecabyss.worldgen.Deco;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;

/**
 * Everything in the corridors that is not wall or floor.
 *
 * <p>A second pass, after every cell has been stamped, because an arch stands on
 * two cells and a vine hangs off a wall that belongs to somebody else. Working
 * cell by cell in one pass, half of each arch was wiped by the next cell along.
 *
 * <h2>Two rules</h2>
 *
 * <p><b>Nothing solid stands in a corridor.</b> A Griever fills one wall to wall,
 * and a bush in the corner is a wall as far as it is concerned. Solid things
 * stand in the niches the walls are cut back to make, or are overhead; what is
 * in the way is only ever something you can walk through.
 *
 * <p><b>Nothing is attached to a wall that moves.</b> Ivy used to be grown on all
 * of them, and at midnight the wall went and the ivy stayed, hanging in the
 * middle of the new gap. Everything here asks for a wall that is there for good.
 *
 * <p>Deterministic from position, so the arch somebody described to you is where
 * they said it was, on every server.
 */
final class MazeDressing {

    private static final int BASE = MazeData.WALL_BASE_Y;
    private static final int CELL = MazeData.CELL;

    /** Chance in a hundred that a gap between two cells has something across the top of it. */
    private static final int[] SPANS = {18, 24, 16, 20, 14, 16, 18, 16};
    /** How much of the wall ivy covers, 0 to 1. */
    private static final float[] IVY = {0.0f, 0.10f, 0.62f, 0.0f, 0.30f, 0.0f, 0.0f, 0.40f};
    /** Chance in a hundred that a cell has leaves over it. */
    private static final int[] CANOPY = {0, 0, 40, 0, 6, 0, 0, 46};

    /**
     * The lowest course anything climbable may reach. Ivy and hanging plants can
     * be climbed, and a runner thirty blocks up a vine is not being hunted.
     */
    private static final int CLIMB_FLOOR = 8;
    private static final int GLADE_IVY_FLOOR = 16;

    private MazeDressing() {
    }

    /** Dresses one cell, and the arches on its east and south sides. */
    static void dress(Bulk.Writer w, int cx, int cz) {
        if (!MazePlan.walkable(cx, cz) || MazePlan.courtAt(cx, cz) >= 0 || isDoor(cx, cz)) {
            return;
        }
        int s = MazeStone.sectionAt(cx * CELL + 2, cz * CELL + 2);
        for (Direction side : Direction.Plane.HORIZONTAL) {
            if (stands(cx, cz, side)) {
                if (MazeStone.cutBack(cx, cz, side)) {
                    niche(w, cx, cz, side, s);
                }
                ivy(w, cx, cz, side, s);
            }
        }
        for (Direction side : new Direction[]{Direction.EAST, Direction.SOUTH}) {
            span(w, cx, cz, side, s);
        }
        canopy(w, cx, cz, s);
        if (!MazeBuilder.isRuin(cx, cz) && !GrieverHoles.isHole(cx, cz)) {
            ground(w, cx, cz, s);
        }
    }

    private static boolean isDoor(int cx, int cz) {
        for (int[] d : MazeBuilder.DOOR_CELLS) {
            if (d[0] == cx && d[1] == cz) {
                return true;
            }
        }
        return false;
    }

    /** Whether there is a wall on this side, and always will be. */
    private static boolean stands(int cx, int cz, Direction side) {
        int nx = cx + side.getStepX();
        int nz = cz + side.getStepZ();
        if (MazeData.inGlade(nx, nz)) {
            return false; // the Glade's own wall, which is dressed from inside
        }
        if (nx < 0 || nz < 0 || nx >= MazeData.GRID || nz >= MazeData.GRID) {
            return !isExit(cx, cz);
        }
        if (DeadGlade.coversCell(nx, nz)) {
            return false; // falls open somewhere new every night
        }
        return !MazeData.isOpen(cx, cz, nx, nz, null) && MazeData.toggleBetween(cx, cz, nx, nz) == null;
    }

    private static boolean isExit(int cx, int cz) {
        for (String id : PortalAnnex.EXIT_IDS) {
            MazeData.Exit e = MazeData.exit(id);
            if (e != null && e.cellX() == cx && e.cellZ() == cz) {
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------
    // Placement
    // ------------------------------------------------------------------

    private static BlockState s(Block b) {
        return b.defaultBlockState();
    }

    private static boolean soft(Bulk.Writer w, int x, int y, int z, BlockState state) {
        if (!w.state(x, y, z).isAir()) {
            return false;
        }
        w.set(x, y, z, state);
        return true;
    }

    private static int roll(int x, int y, int z, int salt, int of) {
        return Math.floorMod(Deco.hash(x, y, z, salt), of);
    }

    static BooleanProperty face(Direction d) {
        return switch (d) {
            case NORTH -> BlockStateProperties.NORTH;
            case SOUTH -> BlockStateProperties.SOUTH;
            case WEST -> BlockStateProperties.WEST;
            case EAST -> BlockStateProperties.EAST;
            case UP -> BlockStateProperties.UP;
            default -> BlockStateProperties.DOWN;
        };
    }

    private static BlockState leaves(Block b) {
        return b.defaultBlockState().setValue(BlockStateProperties.PERSISTENT, true);
    }

    /** x of a column {@code across} along and {@code in} out from a wall: 0 is the wall itself, 1 the corridor. */
    private static int colX(int cx, Direction side, int across, int in) {
        return cx * CELL + switch (side) {
            case WEST -> in;
            case EAST -> CELL - 1 - in;
            default -> across;
        };
    }

    private static int colZ(int cz, Direction side, int across, int in) {
        return cz * CELL + switch (side) {
            case NORTH -> in;
            case SOUTH -> CELL - 1 - in;
            default -> across;
        };
    }

    // ------------------------------------------------------------------
    // Ivy
    // ------------------------------------------------------------------

    /**
     * Ivy down one wall, in curtains.
     *
     * <p>Hung from the top a strand at a time, each held up by the one above it.
     * The noise runs along the wall rather than from block to block, so a curtain
     * is a curtain: long in the middle, short at its edges, and then bare stone.
     */
    private static void ivy(Bulk.Writer w, int cx, int cz, Direction side, int s) {
        float cover = IVY[s];
        if (cover <= 0.0f) {
            return;
        }
        BlockState vine = s(Blocks.VINE).setValue(face(side), true);
        for (int a = MazeData.CORRIDOR_MIN; a <= MazeData.CORRIDOR_MAX; a++) {
            int x = colX(cx, side, a, 1);
            int z = colZ(cz, side, a, 1);
            float n = MazeStone.noise(x + side.ordinal() * 577, z - side.ordinal() * 311, 6, 0x1F)
                    + (Deco.hashUnit(x, side.ordinal(), z, 0x20) - 0.5f) * 0.16f;
            float over = n - (1.0f - cover) * 0.82f;
            if (over <= 0.0f) {
                continue;
            }
            int from = MazeStone.HEIGHT - 1
                    - MazeStone.brokenTop(colX(cx, side, a, 0), colZ(cz, side, a, 0));
            int length = 4 + (int) (over * 95.0f) + (roll(x, 1, z, 0x21, 14) == 0 ? 3 : 0);
            for (int h = from; h > from - length && h >= CLIMB_FLOOR; h--) {
                if (!soft(w, x, BASE + h, z, vine)) {
                    break;
                }
            }
        }
    }

    /**
     * Ivy down the inside of the Glade's wall.
     *
     * <p>Stops well above the highest thing anybody is allowed to build. Vines can
     * be climbed, and from the top of these you could walk across the roof of the
     * whole maze.
     */
    static void gladeIvy(Bulk.Writer w, int face, int along, Direction outward) {
        float n = MazeStone.noise(along + face * 700, face * 131, 9, 0x22)
                + (Deco.hashUnit(along, face, 0, 0x23) - 0.5f) * 0.18f;
        float over = n - 0.40f;
        if (over <= 0.0f) {
            return;
        }
        BlockState vine = s(Blocks.VINE).setValue(face(outward), true);
        int from = MazeStone.HEIGHT - 2;
        int to = Math.max(GLADE_IVY_FLOOR, from - 3 - (int) (over * 60.0f));
        for (int h = from; h >= to; h--) {
            var at = MazeBuilder.onFace(face, along, BASE + h, -1);
            if (!soft(w, at.getX(), at.getY(), at.getZ(), vine)) {
                break;
            }
        }
    }

    // ------------------------------------------------------------------
    // Niches
    // ------------------------------------------------------------------

    private static void niche(Bulk.Writer w, int cx, int cz, Direction side, int s) {
        int what = roll(cx, side.ordinal(), cz, 0x30, 100);
        for (int a = MazeData.CORRIDOR_MIN; a <= MazeData.CORRIDOR_MAX; a++) {
            int x = colX(cx, side, a, 0);
            int z = colZ(cz, side, a, 0);
            int r = roll(x, 2, z, 0x31, 100);
            switch (s) {
                case MazePlan.HIVE -> {
                    if (what < 45) {
                        int up = 1 + r % 4;
                        for (int h = 1; h <= up; h++) {
                            soft(w, x, BASE + h, z, s(h == up && r % 7 == 0
                                    ? Blocks.SHROOMLIGHT : Blocks.NETHER_WART_BLOCK));
                        }
                    } else if (what < 75) {
                        hang(w, x, BASE + MazeStone.LINTEL - 1, z, 4 + r % 14,
                                s(Blocks.WEEPING_VINES_PLANT),
                                s(Blocks.WEEPING_VINES).setValue(BlockStateProperties.AGE_25, 25));
                    }
                }
                case MazePlan.RUSTWORKS -> {
                    if (what < 35 && (a == 2 || a == 3)) {
                        for (int h = 1; h < MazeStone.LINTEL; h++) {
                            soft(w, x, BASE + h, z, s(Blocks.CHAIN));
                        }
                    } else if (what < 60) {
                        int up = 1 + r % 3;
                        for (int h = 1; h <= up; h++) {
                            soft(w, x, BASE + h, z, s(r % 2 == 0 ? Blocks.WAXED_WEATHERED_COPPER
                                    : Blocks.WAXED_OXIDIZED_CUT_COPPER));
                        }
                        if (r < 30) {
                            soft(w, x, BASE + up + 1, z, s(Blocks.LIGHTNING_ROD)
                                    .setValue(BlockStateProperties.FACING, Direction.UP));
                        }
                    } else if (what < 72 && a == 2) {
                        soft(w, x, BASE + 1, z, s(Blocks.WAXED_COPPER_BLOCK));
                        soft(w, x, BASE + 2, z, s(Blocks.WAXED_COPPER_BULB)
                                .setValue(BlockStateProperties.LIT, true));
                    }
                }
                case MazePlan.OVERGROWTH -> {
                    if (what < 60) {
                        w.set(x, BASE, z, s(Blocks.MOSS_BLOCK));
                        if (r < 35) {
                            soft(w, x, BASE + 1, z, leaves(r % 2 == 0
                                    ? Blocks.AZALEA_LEAVES : Blocks.FLOWERING_AZALEA_LEAVES));
                            if (r < 14) {
                                soft(w, x, BASE + 2, z, leaves(Blocks.AZALEA_LEAVES));
                            }
                        } else if (r < 70) {
                            soft(w, x, BASE + 1, z, s(Blocks.FERN));
                        } else if (r < 82) {
                            tall(w, x, BASE + 1, z, Blocks.LARGE_FERN);
                        }
                    }
                }
                case MazePlan.BONEYARD -> {
                    if (what < 40) {
                        if (r < 45) {
                            soft(w, x, BASE + 1, z, MazeStone.lying(Blocks.BONE_BLOCK,
                                    r % 2 == 0 ? Direction.Axis.X : Direction.Axis.Z));
                            if (r < 16) {
                                soft(w, x, BASE + 2, z, skull(x, z));
                            }
                        } else if (r < 65) {
                            soft(w, x, BASE + 1, z, skull(x, z));
                        }
                    } else if (what < 62) {
                        if (r < 40) {
                            soft(w, x, BASE + 1, z, s(Blocks.CANDLE)
                                    .setValue(BlockStateProperties.CANDLES, 1 + r % 4)
                                    .setValue(BlockStateProperties.LIT, true));
                        } else if (r < 70) {
                            w.set(x, BASE, z, s(Blocks.COARSE_DIRT));
                            soft(w, x, BASE + 1, z, s(Blocks.DEAD_BUSH));
                        }
                    }
                }
                case MazePlan.CISTERN -> {
                    if (what < 30 && (a == 2 || a == 3)) {
                        soft(w, x, BASE + 1, z, s(Blocks.DARK_PRISMARINE));
                        soft(w, x, BASE + 2, z, s(a == 2 ? Blocks.SEA_LANTERN : Blocks.PRISMARINE_BRICKS));
                    } else if (what < 70 && r < 55) {
                        // The green that grows where water has run down a wall for years.
                        int from = 3 + r % 20;
                        BlockState lichen = s(Blocks.GLOW_LICHEN).setValue(face(side), true);
                        for (int h = from; h < from + 3 + r % 5 && h < MazeStone.LINTEL; h++) {
                            soft(w, x, BASE + h, z, lichen);
                        }
                    }
                }
                case MazePlan.FROST -> {
                    if (what < 45) {
                        int up = r % 6;
                        for (int h = 1; h <= up; h++) {
                            soft(w, x, BASE + h, z, s(h * 2 > up + 1 ? Blocks.BLUE_ICE : Blocks.PACKED_ICE));
                        }
                    }
                    if (w.state(x, BASE + 1, z).isAir() && !w.state(x, BASE, z).is(Blocks.PACKED_ICE)) {
                        soft(w, x, BASE + 1, z, s(Blocks.SNOW).setValue(BlockStateProperties.LAYERS, 1 + r % 5));
                    }
                }
                case MazePlan.HOLLOW -> {
                    if (what < 50) {
                        int up = r % 4;
                        for (int h = 1; h <= up; h++) {
                            soft(w, x, BASE + h, z, s(h == up ? Blocks.AMETHYST_BLOCK : Blocks.SMOOTH_BASALT));
                        }
                        if (r < 60) {
                            soft(w, x, BASE + up + 1, z, crystal(r, Direction.UP));
                        }
                    }
                }
                default -> {
                    if (what < 65) {
                        w.set(x, BASE, z, s(Blocks.MOSS_BLOCK));
                        if (r < 22) {
                            soft(w, x, BASE + 1, z, s(Blocks.FLOWERING_AZALEA));
                        } else if (r < 40) {
                            tall(w, x, BASE + 1, z, r % 2 == 0 ? Blocks.PEONY : Blocks.LILAC);
                        } else if (r < 80) {
                            soft(w, x, BASE + 1, z, petals(x, z));
                        }
                    }
                }
            }
        }
    }

    private static void tall(Bulk.Writer w, int x, int y, int z, Block plant) {
        if (w.state(x, y, z).isAir() && w.state(x, y + 1, z).isAir()) {
            w.set(x, y, z, s(plant).setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER));
            w.set(x, y + 1, z, s(plant).setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER));
        }
    }

    private static BlockState skull(int x, int z) {
        return s(Blocks.SKELETON_SKULL).setValue(BlockStateProperties.ROTATION_16, roll(x, 5, z, 0x41, 16));
    }

    private static BlockState petals(int x, int z) {
        return s(Blocks.PINK_PETALS)
                .setValue(BlockStateProperties.FLOWER_AMOUNT, 1 + roll(x, 6, z, 0x42, 4))
                .setValue(BlockStateProperties.HORIZONTAL_FACING,
                        Direction.from2DDataValue(roll(x, 7, z, 0x43, 4)));
    }

    private static BlockState crystal(int r, Direction facing) {
        Block b = switch (r % 3) {
            case 0 -> Blocks.AMETHYST_CLUSTER;
            case 1 -> Blocks.LARGE_AMETHYST_BUD;
            default -> Blocks.MEDIUM_AMETHYST_BUD;
        };
        return s(b).setValue(BlockStateProperties.FACING, facing);
    }

    /** A plant that hangs: {@code length} blocks of body and a tip that has finished growing. */
    private static void hang(Bulk.Writer w, int x, int y, int z, int length, BlockState body, BlockState tip) {
        int n = 0;
        while (n < length && w.state(x, y - n, z).isAir()) {
            n++;
        }
        // Never within reach, and never into something standing below.
        n = Math.min(n, y - (BASE + CLIMB_FLOOR) + 1);
        for (int i = 0; i < n; i++) {
            w.set(x, y - i, z, i == n - 1 ? tip : body);
        }
    }

    // ------------------------------------------------------------------
    // Arches
    // ------------------------------------------------------------------

    /**
     * Something across the gap between this cell and the next.
     *
     * <p>Between the corner posts, which are always there. On a road it is a
     * proper arch every third gap with a lamp still burning in it, all at one
     * height, so that looking down a road you look down a row of them.
     */
    private static void span(Bulk.Writer w, int cx, int cz, Direction side, int s) {
        int nx = cx + side.getStepX();
        int nz = cz + side.getStepZ();
        if (!MazePlan.walkable(nx, nz) || isDoor(nx, nz) || MazePlan.courtAt(nx, nz) >= 0
                || !MazeData.isOpen(cx, cz, nx, nz, null)
                || MazeData.toggleBetween(cx, cz, nx, nz) != null) {
            return;
        }
        boolean road = MazePlan.roadBetween(cx, cz, nx, nz);
        if (road) {
            if (Math.floorMod(cx + cz, 3) != 0) {
                return;
            }
        } else if (roll(cx, side.ordinal(), cz, 0x50, 100) >= SPANS[s]) {
            return;
        }
        int h = road ? 11 : 12 + roll(cx, side.ordinal(), cz, 0x51, 18);
        MazeStone.Palette p = MazeStone.palette(s);
        Direction.Axis over = side.getAxis() == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X;
        for (int half = 0; half < 2; half++) {
            for (int a = MazeData.CORRIDOR_MIN; a <= MazeData.CORRIDOR_MAX; a++) {
                int x = side == Direction.EAST ? cx * CELL + CELL - 1 + half : cx * CELL + a;
                int z = side == Direction.SOUTH ? cz * CELL + CELL - 1 + half : cz * CELL + a;
                boolean foot = a == MazeData.CORRIDOR_MIN || a == MazeData.CORRIDOR_MAX;
                Direction out = a <= 2
                        ? (over == Direction.Axis.X ? Direction.WEST : Direction.NORTH)
                        : (over == Direction.Axis.X ? Direction.EAST : Direction.SOUTH);
                int y = BASE + h;
                switch (road ? -1 : s) {
                    case MazePlan.HIVE -> {
                        soft(w, x, y, z, s(Blocks.NETHER_WART_BLOCK));
                        if (foot || roll(x, h, z, 0x52, 2) == 0) {
                            soft(w, x, y + 1, z, s(Blocks.NETHER_WART_BLOCK));
                        }
                        if (roll(x, h, z, 0x53, 5) == 0) {
                            soft(w, x, y - 1, z, s(Blocks.SHROOMLIGHT));
                        } else if (roll(x, h, z, 0x54, 2) == 0) {
                            hang(w, x, y - 1, z, 2 + roll(x, h, z, 0x55, 7),
                                    s(Blocks.WEEPING_VINES_PLANT),
                                    s(Blocks.WEEPING_VINES).setValue(BlockStateProperties.AGE_25, 25));
                        }
                    }
                    case MazePlan.RUSTWORKS -> {
                        soft(w, x, y, z, s(half == 0 ? Blocks.WAXED_WEATHERED_CUT_COPPER
                                : Blocks.WAXED_OXIDIZED_CUT_COPPER));
                        if (!foot && roll(x, h, z, 0x53, 3) == 0) {
                            int drop = 2 + roll(x, h, z, 0x55, 5);
                            for (int i = 1; i <= drop; i++) {
                                soft(w, x, y - i, z, s(Blocks.CHAIN));
                            }
                        }
                    }
                    case MazePlan.OVERGROWTH -> {
                        soft(w, x, y, z, half == 0 ? MazeStone.lying(Blocks.OAK_LOG, over) : s(Blocks.MOSS_BLOCK));
                        if (roll(x, h, z, 0x53, 9) == 0) {
                            soft(w, x, y - 1, z, s(Blocks.SPORE_BLOSSOM));
                        } else if (roll(x, h, z, 0x54, 2) == 0) {
                            hang(w, x, y - 1, z, 2 + roll(x, h, z, 0x55, 6),
                                    s(Blocks.CAVE_VINES_PLANT).setValue(BlockStateProperties.BERRIES,
                                            roll(x, h, z, 0x56, 3) == 0),
                                    s(Blocks.CAVE_VINES).setValue(BlockStateProperties.AGE_25, 25)
                                            .setValue(BlockStateProperties.BERRIES, true));
                        }
                    }
                    case MazePlan.BONEYARD -> {
                        // A rib: one block thick, standing up off its feet.
                        if (half == 0) {
                            soft(w, x, foot ? y : y + 1, z, foot ? MazeStone.upright(Blocks.BONE_BLOCK)
                                    : MazeStone.lying(Blocks.BONE_BLOCK, over));
                            if (foot) {
                                soft(w, x, y - 1, z, MazeStone.upright(Blocks.BONE_BLOCK));
                                soft(w, x, y + 1, z, MazeStone.lying(Blocks.BONE_BLOCK, over));
                            }
                        }
                    }
                    case MazePlan.FROST -> {
                        soft(w, x, y, z, s(Blocks.PACKED_ICE));
                        if (foot) {
                            soft(w, x, y - 1, z, s(Blocks.PACKED_ICE));
                        }
                        if (half == 0) {
                            soft(w, x, y + 1, z, s(Blocks.BLUE_ICE));
                        }
                    }
                    case MazePlan.HOLLOW -> {
                        soft(w, x, y, z, s(roll(x, h, z, 0x52, 4) == 0 ? Blocks.AMETHYST_BLOCK : Blocks.SMOOTH_BASALT));
                        if (roll(x, h, z, 0x53, 2) == 0) {
                            soft(w, x, y - 1, z, crystal(roll(x, h, z, 0x54, 9), Direction.DOWN));
                        }
                    }
                    case MazePlan.BLOOM -> {
                        soft(w, x, y, z, MazeStone.lying(Blocks.CHERRY_LOG, over));
                        soft(w, x, y + 1, z, leaves(Blocks.CHERRY_LEAVES));
                        if (roll(x, h, z, 0x53, 2) == 0) {
                            soft(w, x, y - 1, z, leaves(Blocks.CHERRY_LEAVES));
                        }
                    }
                    default -> {
                        // Cut stone, which is also what a road gets in every section.
                        BlockState stone = road ? s(Blocks.POLISHED_ANDESITE) : p.post();
                        soft(w, x, y + 1, z, stone);
                        soft(w, x, y + 2, z, road ? s(Blocks.SMOOTH_STONE) : p.band());
                        if (foot) {
                            soft(w, x, y, z, s(Blocks.POLISHED_ANDESITE_STAIRS)
                                    .setValue(BlockStateProperties.HALF, Half.TOP)
                                    .setValue(BlockStateProperties.HORIZONTAL_FACING, out));
                        } else if (road && half == 0 && a == 2 && MazePlan.roadAt(cx, cz) == 1) {
                            soft(w, x, y, z, s(Blocks.CHAIN));
                            soft(w, x, y - 1, z, s(Blocks.LANTERN).setValue(BlockStateProperties.HANGING, true));
                        }
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // Leaves over the top
    // ------------------------------------------------------------------

    /**
     * A mass of leaves wedged between the tops of the walls.
     *
     * <p>The shade under it is the point as much as the leaves are. An open
     * corridor is one flat level of daylight from end to end; a few of these and
     * it goes light, dark, light.
     */
    private static void canopy(Bulk.Writer w, int cx, int cz, int s) {
        if (roll(cx, 9, cz, 0x70, 100) >= CANOPY[s]) {
            return;
        }
        double mx = cx * CELL + 1.5 + Deco.hashUnit(cx, 1, cz, 0x71) * 2.0;
        double mz = cz * CELL + 1.5 + Deco.hashUnit(cx, 2, cz, 0x72) * 2.0;
        double my = BASE + 33 + Deco.hashUnit(cx, 3, cz, 0x73) * 4.0;
        double wide = 2.8 + Deco.hashUnit(cx, 4, cz, 0x74) * 1.4;
        for (int lx = 0; lx < CELL; lx++) {
            for (int lz = 0; lz < CELL; lz++) {
                int x = cx * CELL + lx;
                int z = cz * CELL + lz;
                if (inMovingGap(cx, cz, lx, lz)) {
                    continue;
                }
                for (int y = BASE + 29; y <= MazeData.WALL_TOP_Y; y++) {
                    double dx = (x - mx) / wide;
                    double dy = (y - my) / 2.6;
                    double dz = (z - mz) / wide;
                    if (dx * dx + dy * dy + dz * dz + Deco.hashUnit(x, y, z, 0x75) * 0.35 > 1.0) {
                        continue;
                    }
                    Block leaf = s == MazePlan.BLOOM ? Blocks.CHERRY_LEAVES
                            : roll(x, y, z, 0x76, 5) == 0 ? Blocks.FLOWERING_AZALEA_LEAVES
                            : roll(x, y, z, 0x77, 2) == 0 ? Blocks.AZALEA_LEAVES : Blocks.JUNGLE_LEAVES;
                    soft(w, x, y, z, leaves(leaf));
                }
            }
        }
    }

    /** Whether this column is where a moving wall stands when it is shut. */
    private static boolean inMovingGap(int cx, int cz, int lx, int lz) {
        return lx == 0 && MazeData.toggleBetween(cx, cz, cx - 1, cz) != null
                || lx == CELL - 1 && MazeData.toggleBetween(cx, cz, cx + 1, cz) != null
                || lz == 0 && MazeData.toggleBetween(cx, cz, cx, cz - 1) != null
                || lz == CELL - 1 && MazeData.toggleBetween(cx, cz, cx, cz + 1) != null;
    }

    // ------------------------------------------------------------------
    // Underfoot
    // ------------------------------------------------------------------

    /**
     * What grows and gathers on the floor. Nothing here has a side to bump into,
     * and the two lanes down the middle are left clear for whatever else looks
     * for a place to stand in them.
     */
    private static void ground(Bulk.Writer w, int cx, int cz, int s) {
        for (int lx = MazeData.CORRIDOR_MIN; lx <= MazeData.CORRIDOR_MAX; lx++) {
            for (int lz = MazeData.CORRIDOR_MIN; lz <= MazeData.CORRIDOR_MAX; lz++) {
                boolean middle = lx > 1 && lx < 4 && lz > 1 && lz < 4;
                int x = cx * CELL + lx;
                int z = cz * CELL + lz;
                int y = MazeData.FLOOR_Y + 1;
                BlockState floor = w.state(x, y - 1, z);
                if (middle || floor.isAir() || !w.state(x, y, z).isAir()) {
                    continue;
                }
                int r = roll(x, 11, z, 0x80, 100);
                switch (s) {
                    case MazePlan.OVERGROWTH -> {
                        if (MazeStone.soil(floor)) {
                            if (r < 24) {
                                soft(w, x, y, z, s(r < 12 ? Blocks.SHORT_GRASS : Blocks.FERN));
                            } else if (r < 34) {
                                soft(w, x, y, z, s(Blocks.MOSS_CARPET));
                            }
                        }
                    }
                    case MazePlan.BLOOM -> {
                        if (MazeStone.soil(floor)) {
                            if (r < 40) {
                                soft(w, x, y, z, petals(x, z));
                            } else if (r < 47) {
                                soft(w, x, y, z, s(r < 44 ? Blocks.PINK_TULIP : Blocks.ALLIUM));
                            }
                        }
                    }
                    case MazePlan.FROST -> {
                        if (r < 45) {
                            soft(w, x, y, z, s(Blocks.SNOW));
                        }
                    }
                    case MazePlan.BONEYARD -> {
                        if (floor.is(Blocks.COARSE_DIRT) && r < 30) {
                            soft(w, x, y, z, s(Blocks.DEAD_BUSH));
                        }
                    }
                    case MazePlan.HIVE -> {
                        if (floor.is(Blocks.SOUL_SOIL) && r < 45) {
                            soft(w, x, y, z, s(Blocks.CRIMSON_ROOTS));
                        }
                    }
                    case MazePlan.CISTERN -> {
                        if (r < 7) {
                            soft(w, x, y, z, s(Blocks.MOSS_CARPET));
                        }
                    }
                    default -> {
                    }
                }
            }
        }
        if (s == MazePlan.CISTERN && roll(cx, 12, cz, 0x81, 100) < 34) {
            puddle(w, cx, cz);
        }
    }

    /** Standing water in the corner of a corridor: one deep, floored and walled in. */
    private static void puddle(Bulk.Writer w, int cx, int cz) {
        int lx = roll(cx, 13, cz, 0x82, 2) == 0 ? 1 : 4;
        int lz = roll(cx, 14, cz, 0x83, 2) == 0 ? 1 : 4;
        int step = lx == 1 ? 1 : -1;
        for (int i = 0; i < 2; i++) {
            int x = cx * CELL + lx + i * step;
            int z = cz * CELL + lz;
            if (w.state(x, MazeData.FLOOR_Y, z).isAir()) {
                return;
            }
            w.set(x, MazeData.FLOOR_Y - 1, z, s(Blocks.PRISMARINE_BRICKS));
            w.set(x, MazeData.FLOOR_Y + 1, z, MazeStone.AIR);
            w.set(x, MazeData.FLOOR_Y, z, s(Blocks.WATER));
        }
    }
}

package com.jrpetty.aztecabyss.maze;

import com.jrpetty.aztecabyss.worldgen.Bulk;
import com.jrpetty.aztecabyss.worldgen.Deco;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BellAttachType;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * The ring of standing stones round the Box, which is all that anybody ever
 * built in here.
 *
 * <p>Everything you need in the Glade is on the inside face of one of them, so
 * it can all be seen from the cage door and none of it is out in the trees:
 *
 * <ul>
 *   <li><b>South</b>, straight ahead as you walk out: the four trades.</li>
 *   <li><b>North</b>: what you have learned, the Slate, the chart table and the
 *       map.</li>
 *   <li><b>East</b>: the larder and the bandages, by the fire.</li>
 *   <li><b>West</b>: two uprights and a lintel, with the bell hung in it.</li>
 * </ul>
 */
final class GladeStones {

    private static final int Y = MazeData.FLOOR_Y;
    private static final int CX = MazeData.SPAWN_X;
    private static final int CZ = MazeData.SPAWN_Z;

    /** The middle of the inside face of each stone, by trade, in the order the trades are listed. */
    private static final int[][] TRADES = {{CX - 11, CZ + 11}, {CX - 6, CZ + 13}, {CX + 6, CZ + 13}, {CX + 11, CZ + 11}};
    private static final Block[] GLASS = {Blocks.LIGHT_BLUE_STAINED_GLASS, Blocks.ORANGE_STAINED_GLASS,
            Blocks.WHITE_STAINED_GLASS, Blocks.LIME_STAINED_GLASS};
    private static final Block[] BANNER = {Blocks.LIGHT_BLUE_WALL_BANNER, Blocks.ORANGE_WALL_BANNER,
            Blocks.WHITE_WALL_BANNER, Blocks.GREEN_WALL_BANNER};
    private static final int TRADE_TALL = 7;

    /** Where the desks stand, a step in front of the stone each belongs to. */
    static final BlockPos SKILLS = new BlockPos(CX - 11, Y + 1, CZ - 10);
    static final BlockPos SLATE = new BlockPos(CX - 6, Y + 1, CZ - 12);
    static final BlockPos CHARTS = new BlockPos(CX + 6, Y + 1, CZ - 12);
    static final BlockPos MAP = new BlockPos(CX + 11, Y + 1, CZ - 10);
    static final BlockPos LARDER = new BlockPos(CX + 12, Y + 1, CZ - 6);
    static final BlockPos BENCH = new BlockPos(CX + 12, Y + 1, CZ + 6);

    static final int BELL_X = CX - 13;
    static final int BELL_Z = CZ;

    private GladeStones() {
    }

    private static BlockState s(Block b) {
        return b.defaultBlockState();
    }

    /** What the stones are cut from: the same grey all through, and green at the foot. */
    private static BlockState cut(int x, int y, int z) {
        float n = Deco.patch(x, y, z, 3, 0x70);
        if (y <= Y + 2 && n > 0.52f) {
            return s(Blocks.MOSSY_COBBLESTONE);
        }
        return s(n < 0.34f ? Blocks.TUFF : n < 0.62f ? Blocks.ANDESITE : n < 0.80f ? Blocks.STONE
                : Blocks.MOSSY_COBBLESTONE);
    }

    /**
     * One stone: three wide, tallest in the middle, and not quite level across
     * the top. Built in columns up from the ground.
     *
     * @param x    the middle of the inside face
     * @param in   the way it faces, which is towards the Box
     * @param deep how thick it is
     */
    private static void menhir(Bulk.Writer w, int x, int z, Direction in, int tall, int deep) {
        Direction out = in.getOpposite();
        Direction along = in.getClockWise();
        for (int a = -1; a <= 1; a++) {
            for (int b = 0; b < deep; b++) {
                int px = x + along.getStepX() * a + out.getStepX() * b;
                int pz = z + along.getStepZ() * a + out.getStepZ() * b;
                int less = (a == 0 ? 0 : 1 + (GladeLand.chance(x + a, z, 0x71) < 0.5f ? 1 : 0)) + (b > 1 ? 1 : 0);
                w.set(px, Y, pz, s(Blocks.COBBLESTONE));
                for (int h = 1; h <= tall - less; h++) {
                    w.set(px, Y + h, pz, cut(px, Y + h, pz));
                }
                if (GladeLand.chance(px, pz, 0x72) < 0.55f) {
                    w.set(px, Y + tall - less + 1, pz, s(Blocks.MOSS_CARPET));
                }
            }
        }
        // Whatever has come up round the foot of it.
        for (int a = -2; a <= 2; a++) {
            for (int b = -1; b <= deep; b++) {
                int px = x + along.getStepX() * a + out.getStepX() * b;
                int pz = z + along.getStepZ() * a + out.getStepZ() * b;
                if ((Math.abs(a) == 2 || b == deep) && GladeLand.chance(px, pz, 0x73) < 0.7f) {
                    boolean moss = GladeLand.chance(px, pz, 0x74) < 0.5f;
                    w.set(px, Y, pz, s(moss ? Blocks.MOSS_BLOCK : Blocks.GRASS_BLOCK));
                    if (GladeLand.chance(px, pz, 0x75) < 0.6f) {
                        w.set(px, Y + 1, pz, s(moss ? Blocks.FERN : Blocks.SHORT_GRASS));
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // The trades
    // ------------------------------------------------------------------

    /** Four stones, each with its trade's colour hung on it and lit from inside. */
    static void trades(ServerLevel level, Bulk.Writer w) {
        String[][] says = {
                {"§1§lRUNNER", "§0the corridors", "", "§8right-click"},
                {"§6§lBUILDER", "§0the forge", "", "§8right-click"},
                {"§4§lMED-JACK", "§0the stung", "", "§8right-click"},
                {"§2§lTRACK-HOE", "§0the field", "", "§8right-click"},
        };
        for (int i = 0; i < TRADES.length; i++) {
            int x = TRADES[i][0];
            int z = TRADES[i][1];
            menhir(w, x, z, Direction.NORTH, TRADE_TALL, 3);
            // The light goes right through, so the colour shows from the trees as well.
            w.set(x, Y + 5, z, s(GLASS[i]));
            w.set(x, Y + 5, z + 1, s(Blocks.SEA_LANTERN));
            w.set(x, Y + 5, z + 2, s(GLASS[i]));
            for (int a = -1; a <= 1; a += 2) {
                w.set(x + a, Y + 4, z - 1, s(BANNER[i])
                        .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
            }
            MazeSigns.wall(level, new BlockPos(x, Y + 3, z - 1), Direction.NORTH, says[i]);
            MazeSigns.wall(level, roster(i), Direction.NORTH, "§8nobody");
        }
    }

    /** Which trade's stone this is part of, or -1. All of it answers, not just the sign. */
    static int tradeAt(BlockPos at) {
        int h = at.getY() - Y;
        for (int i = 0; i < TRADES.length; i++) {
            int dz = at.getZ() - TRADES[i][1];
            if (h >= 0 && h <= TRADE_TALL + 1 && Math.abs(at.getX() - TRADES[i][0]) <= 1 && dz >= -1 && dz <= 2) {
                // The ground in front of it is only ground.
                return dz < 0 && h < 2 ? -1 : i;
            }
        }
        return -1;
    }

    /** Where it says who has taken a trade. */
    static BlockPos roster(int i) {
        return new BlockPos(TRADES[i][0], Y + 2, TRADES[i][1] - 1);
    }

    // ------------------------------------------------------------------
    // The desks
    // ------------------------------------------------------------------

    static void desks(ServerLevel level, Bulk.Writer w) {
        desk(level, w, SKILLS, Direction.SOUTH, 5, s(Blocks.LECTERN)
                        .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH),
                "§6§lYOUR TRADE", "§0What you have", "§0learned.");
        desk(level, w, SLATE, Direction.SOUTH, 6, s(Blocks.SMITHING_TABLE),
                "§6§lTHE SLATE", "§0What the Box", "§0brings up.");
        desk(level, w, CHARTS, Direction.SOUTH, 6, s(Blocks.CARTOGRAPHY_TABLE),
                "§1§lCHART TABLE", "§0Pin what you", "§0have walked.");
        desk(level, w, MAP, Direction.SOUTH, 5, s(Blocks.LECTERN)
                        .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH),
                "§0§lTHE MAP", "§0All of it that", "§0anybody knows.");
        desk(level, w, LARDER, Direction.WEST, 5, s(Blocks.BARREL)
                        .setValue(BlockStateProperties.FACING, Direction.WEST),
                "§2§lTHE LARDER", "§0Bread, while", "§0it lasts.");
        desk(level, w, BENCH, Direction.WEST, 5, s(Blocks.LOOM)
                        .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.WEST),
                "§4§lBANDAGES", "§0" + MazeBandage.STRING_COST + " string and",
                "§0" + MazeBandage.PAPER_COST + " paper.");
        // Somewhere to make things, either side of the larder.
        w.set(LARDER.north(), s(Blocks.CRAFTING_TABLE));
        w.set(LARDER.south(), s(Blocks.FURNACE)
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.WEST));
    }

    private static void desk(ServerLevel level, Bulk.Writer w, BlockPos at, Direction in, int tall, BlockState block,
                             String... says) {
        Direction out = in.getOpposite();
        menhir(w, at.getX() + out.getStepX(), at.getZ() + out.getStepZ(), in, tall, 2);
        w.set(at.below(), s(Blocks.COBBLESTONE));
        w.set(at, block);
        MazeSigns.wall(level, at.above(2), in, says[0], says[1], says[2], "§8right-click");
        // A lamp on the shoulder, on whichever side is nearer the way out.
        Direction side = in.getAxis() == Direction.Axis.Z ? at.getX() < CX ? Direction.EAST : Direction.WEST
                : at.getZ() < CZ ? Direction.SOUTH : Direction.NORTH;
        BlockPos on = at.relative(out).relative(side);
        int up = on.getY();
        while (!w.state(on.getX(), up, on.getZ()).isAir() && !w.state(on.getX(), up, on.getZ()).is(Blocks.MOSS_CARPET)) {
            up++;
        }
        w.set(on.getX(), up, on.getZ(), s(Blocks.LANTERN));
    }

    /** The desk this block is part of, whether it is the desk, its sign or the stone behind it. Null for none. */
    static BlockPos deskAt(BlockPos at) {
        int h = at.getY() - Y;
        if (h < 0 || h > 7) {
            return null;
        }
        for (BlockPos desk : new BlockPos[]{SKILLS, SLATE, CHARTS, MAP, LARDER, BENCH}) {
            boolean east = desk == LARDER || desk == BENCH;
            int across = east ? at.getZ() - desk.getZ() : at.getX() - desk.getX();
            int back = east ? at.getX() - desk.getX() : desk.getZ() - at.getZ();
            if (Math.abs(across) <= 1 && back >= 0 && back <= 2
                    && (back > 0 || across == 0 && h <= 3 || desk == LARDER && h <= 1)) {
                return desk;
            }
        }
        return null;
    }

    // ------------------------------------------------------------------
    // The bell
    // ------------------------------------------------------------------

    /** Two uprights and a lintel over the way west, high enough to run under. */
    static void bell(ServerLevel level, Bulk.Writer w) {
        for (int x = BELL_X - 1; x <= BELL_X; x++) {
            for (int dz = -5; dz <= 5; dz++) {
                int z = BELL_Z + dz;
                boolean post = Math.abs(dz) >= 4;
                if (post) {
                    w.set(x, Y, z, s(Blocks.COBBLESTONE));
                }
                for (int h = post ? 1 : 6; h <= 6; h++) {
                    w.set(x, Y + h, z, cut(x, Y + h, z));
                }
                if (Math.abs(dz) < 3 && x == BELL_X || GladeLand.chance(x, z, 0x72) < 0.5f) {
                    w.set(x, Y + 7, z, Math.abs(dz) < 3 && x == BELL_X ? cut(x, Y + 7, z) : s(Blocks.MOSS_CARPET));
                }
            }
        }
        w.set(BELL_X, Y + 5, BELL_Z, s(Blocks.BELL)
                .setValue(BlockStateProperties.BELL_ATTACHMENT, BellAttachType.CEILING)
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST));
        w.set(BELL_X, Y + 5, BELL_Z - 3, Deco.hangingLantern(false));
        w.set(BELL_X, Y + 5, BELL_Z + 3, Deco.hangingLantern(false));
        MazeSigns.wall(level, new BlockPos(BELL_X + 1, Y + 2, BELL_Z + 4), Direction.EAST,
                "§6§lTHE BELL", "§0Sneak and ring it", "§0to call a race", "§0to the way out.");
    }

    /** Any of the arch, and the bell in it. */
    static boolean isBell(BlockPos at) {
        int h = at.getY() - Y;
        int dz = Math.abs(at.getZ() - BELL_Z);
        int dx = at.getX() - BELL_X;
        return h >= 0 && h <= 8 && dz <= 5 && dx >= -1 && dx <= 1
                && (dx <= 0 ? dz >= 4 || h >= 5 : dz == 4 && h == 2);
    }
}

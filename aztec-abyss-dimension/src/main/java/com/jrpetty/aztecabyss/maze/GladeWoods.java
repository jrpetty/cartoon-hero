package com.jrpetty.aztecabyss.maze;

import com.jrpetty.aztecabyss.worldgen.Bulk;
import com.jrpetty.aztecabyss.worldgen.Deco;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

import java.util.ArrayList;
import java.util.List;

/**
 * Everything that grows in the Glade, and the rocks it grows round.
 *
 * <p>These are trees rather than ornaments. Every leaf is worked out as the game
 * would have it, so cutting one down brings the rest of it down after, with the
 * saplings and the apples it ought to have in it.
 *
 * <p>Nothing solid stands closer than four blocks to anything else solid. A
 * Griever is nearly four across, and a wood it cannot get through is a wall round
 * whoever is standing in it.
 */
final class GladeWoods {

    private static final int OAK = 0;
    private static final int BIRCH = 1;
    private static final int DARK_OAK = 2;
    private static final int SPRUCE = 3;
    private static final int PINE = 4;
    private static final int GREAT_OAK = 5;
    private static final int WILLOW = 6;
    private static final int LANTERN_OAK = 7;
    private static final int BUSH = 8;
    private static final int BOULDER = 9;
    private static final int FALLEN = 10;
    private static final int STUMP = 11;

    /** How much room each of those wants round the middle of it. */
    private static final double[] ROOM = {2.5, 2.5, 3.3, 2.5, 2.5, 2.9, 2.7, 2.7, 3.2, 4.1, 5.0, 2.5};

    /** Leaves stop this far above the ground, so that there is a wood to walk about in. */
    private static final int HEADROOM = 4;

    private record Plant(int x, int z, int kind, Direction turn) {
    }

    private static List<Plant> planted;

    private GladeWoods() {
    }

    private static BlockState s(Block b) {
        return b.defaultBlockState();
    }

    private static int top(int x, int z) {
        return GladeLand.top(x, z);
    }

    // ------------------------------------------------------------------
    // Where
    // ------------------------------------------------------------------

    private static List<Plant> plants() {
        if (planted == null) {
            List<Plant> out = new ArrayList<>();
            for (int i = 0; i < GladeLand.TRAILS.length; i++) {
                lanternTrees(out, GladeLand.TRAILS[i], i);
            }
            // The rock you can jump in off.
            out.add(new Plant(324, 300, BOULDER, Direction.NORTH));
            int lo = MazeData.gladeMinBlock() + 6;
            int wide = MazeData.gladeMaxBlock() - 6 - lo;
            for (int i = 0; i < 16000; i++) {
                int x = lo + (int) (Deco.hashUnit(i, 1, 0, 0x50) * (wide + 1));
                int z = lo + (int) (Deco.hashUnit(i, 2, 0, 0x50) * (wide + 1));
                double thick = GladeLand.wooded(x, z);
                if (Deco.hashUnit(i, 3, 0, 0x50) > thick) {
                    continue;
                }
                int kind = kind(x, z, Deco.hashUnit(i, 4, 0, 0x50), Deco.hashUnit(i, 5, 0, 0x50));
                if (GladeLand.fromWall(x, z) < (kind >= BUSH ? 9 : kind == GREAT_OAK || kind == DARK_OAK ? 7 : 6)) {
                    // Nothing wide in the way of what comes through a wall.
                    continue;
                }
                if (clear(out, x, z, kind, (1.0 - thick) * 2.5)) {
                    out.add(new Plant(x, z, kind, Direction.from2DDataValue(i & 3)));
                }
            }
            planted = out;
        }
        return planted;
    }

    private static boolean clear(List<Plant> others, int x, int z, int kind, double extra) {
        double room = ROOM[kind];
        if (GladeLand.worn(x, z) < room - 0.4 || GladeLand.trail(x, z) < room + 1.8
                || GladeLand.sandy(x, z) || GladeLand.shore(x, z) < 1.8
                || GladeLand.patch(x, z) < room + 1.0
                || Math.hypot(x - GladeLand.OAK_X, z - GladeLand.OAK_Z) < 14.0
                || GladeLand.fromMiddle(x, z) < 21.0) {
            return false;
        }
        if (kind == FALLEN || kind == BOULDER) {
            int here = top(x, z);
            for (int d = -3; d <= 3; d++) {
                if (Math.abs(top(x + d, z) - here) > 1 || Math.abs(top(x, z + d) - here) > 1
                        || GladeLand.shore(x + d, z) < 1.0 || GladeLand.shore(x, z + d) < 1.0) {
                    return false;
                }
            }
        }
        for (Plant p : others) {
            if (Math.hypot(p.x - x, p.z - z) < ROOM[p.kind] + room + extra) {
                return false;
            }
        }
        return true;
    }

    /** What grows here. Dark and tall to the north-west, birch to the north, pines behind the water. */
    private static int kind(int x, int z, float what, float pick) {
        if (what < 0.09f) {
            return BUSH;
        }
        if (what < 0.15f) {
            return BOULDER;
        }
        if (what < 0.20f) {
            return FALLEN;
        }
        if (what < 0.23f) {
            return STUMP;
        }
        double wet = GladeLand.shore(x, z);
        if (wet < 5.0 && pick < 0.75f) {
            return WILLOW;
        }
        boolean west = x < GladeLand.CX;
        boolean north = z < GladeLand.CZ;
        // Tall ones at the back, so that the wood goes up towards the walls.
        if (GladeLand.fromWall(x, z) < 14 && pick < 0.60f) {
            return pick < 0.38f ? SPRUCE : PINE;
        }
        if (west && north) {
            return pick < 0.50f ? DARK_OAK : pick < 0.68f ? SPRUCE : pick < 0.88f ? GREAT_OAK : OAK;
        }
        if (north) {
            return pick < 0.62f ? BIRCH : pick < 0.90f ? OAK : GREAT_OAK;
        }
        if (west) {
            return pick < 0.38f ? OAK : pick < 0.66f ? BIRCH : pick < 0.88f ? GREAT_OAK : DARK_OAK;
        }
        return pick < 0.40f ? SPRUCE : pick < 0.62f ? PINE : pick < 0.84f ? OAK : BIRCH;
    }

    /** Three to a trail, first one side and then the other, each with a lamp hung out over the way home. */
    private static void lanternTrees(List<Plant> out, double[] line, int salt) {
        double walked = 0.0;
        double next = 12.0;
        int side = salt % 2 == 0 ? 1 : -1;
        for (int i = 0; i + 3 < line.length; i += 2) {
            double dx = line[i + 2] - line[i];
            double dz = line[i + 3] - line[i + 1];
            double len = Math.hypot(dx, dz);
            while (next <= walked + len && next < 38.0) {
                double t = (next - walked) / len;
                boolean alongX = Math.abs(dx) > Math.abs(dz);
                int x = (int) Math.round(line[i] + dx * t) + (alongX ? 0 : side * 5);
                int z = (int) Math.round(line[i + 1] + dz * t) + (alongX ? side * 5 : 0);
                Direction over = alongX ? side > 0 ? Direction.NORTH : Direction.SOUTH
                        : side > 0 ? Direction.WEST : Direction.EAST;
                if (GladeLand.fromWall(x, z) >= 6 && GladeLand.shore(x, z) > 2.0 && !GladeLand.sandy(x, z)) {
                    out.add(new Plant(x, z, LANTERN_OAK, over));
                }
                side = -side;
                next += 12.0;
            }
            walked += len;
        }
    }

    // ------------------------------------------------------------------
    // What
    // ------------------------------------------------------------------

    /** How many goes it takes to plant the lot. */
    static final int BATCHES = 4;

    static void plant(Bulk.Writer w, int batch) {
        List<Plant> all = plants();
        for (int i = batch; i < all.size(); i += BATCHES) {
            Plant p = all.get(i);
            int grow = (int) (GladeLand.chance(p.x, p.z, 0x51) * 4);
            switch (p.kind) {
                case BIRCH -> birch(w, p.x, p.z, 9 + grow);
                case DARK_OAK -> darkOak(w, p.x, p.z, 9 + grow);
                case SPRUCE -> spruce(w, p.x, p.z, 16 + grow * 3);
                case PINE -> pine(w, p.x, p.z, 17 + grow * 3);
                case GREAT_OAK -> greatOak(w, p.x, p.z, 11 + grow);
                case WILLOW -> willow(w, p.x, p.z, 7 + grow / 2);
                case LANTERN_OAK -> lanternOak(w, p.x, p.z, p.turn);
                case BUSH -> bush(w, p.x, p.z);
                case BOULDER -> boulder(w, p.x, p.z);
                case FALLEN -> fallen(w, p.x, p.z, p.turn);
                case STUMP -> stump(w, p.x, p.z);
                default -> oak(w, p.x, p.z, 7 + grow);
            }
        }
    }

    private static void trunk(Bulk.Writer w, Block log, int x, int z, int tall) {
        int up = top(x, z);
        w.set(x, up, z, s(Blocks.DIRT));
        w.column(x, z, up + 1, up + tall, MazeStone.upright(log));
    }

    private static void oak(Bulk.Writer w, int x, int z, int tall) {
        int up = top(x, z);
        trunk(w, Blocks.OAK_LOG, x, z, tall);
        blob(w, x, up + tall, z, 2.9, 2.3, Blocks.OAK_LEAVES);
        double turn = GladeLand.chance(x, z, 0x52) * Math.PI * 2.0;
        for (int i = 0; i < 3; i++) {
            double a = turn + i * 2.2;
            blob(w, x + (int) Math.round(Math.cos(a) * 1.8), up + tall - 1 - (i & 1),
                    z + (int) Math.round(Math.sin(a) * 1.8), 2.2, 1.7, Blocks.OAK_LEAVES);
        }
    }

    private static void birch(Bulk.Writer w, int x, int z, int tall) {
        int up = top(x, z);
        trunk(w, Blocks.BIRCH_LOG, x, z, tall);
        blob(w, x, up + tall - 4, z, 2.1, 1.6, Blocks.BIRCH_LEAVES);
        blob(w, x, up + tall - 2, z, 2.6, 2.2, Blocks.BIRCH_LEAVES);
        blob(w, x, up + tall + 1, z, 1.7, 1.9, Blocks.BIRCH_LEAVES);
    }

    /** Two blocks thick, and wider than it is tall. */
    private static void darkOak(Bulk.Writer w, int x, int z, int tall) {
        int up = top(x, z);
        for (int dx = 0; dx <= 1; dx++) {
            for (int dz = 0; dz <= 1; dz++) {
                int foot = top(x + dx, z + dz);
                w.set(x + dx, foot, z + dz, s(Blocks.DIRT));
                w.column(x + dx, z + dz, foot + 1, up + tall, MazeStone.upright(Blocks.DARK_OAK_LOG));
            }
        }
        blob(w, x, up + tall + 1, z, 3.8, 1.8, Blocks.DARK_OAK_LEAVES);
        crown(w, Blocks.DARK_OAK_WOOD, Blocks.DARK_OAK_LEAVES, x, up + tall - 1, z, 5, 3, 0.25, 3.0, 1.7);
    }

    private static void greatOak(Bulk.Writer w, int x, int z, int tall) {
        int up = top(x, z);
        trunk(w, Blocks.OAK_LOG, x, z, tall);
        for (Direction d : Direction.Plane.HORIZONTAL) {
            int rx = x + d.getStepX();
            int rz = z + d.getStepZ();
            int high = (int) (GladeLand.chance(rx, rz, 0x53) * 3);
            if (high > 0) {
                w.set(rx, top(rx, rz), rz, s(Blocks.DIRT));
                w.column(rx, rz, top(rx, rz) + 1, Math.max(top(rx, rz) + 1, up + high), s(Blocks.OAK_WOOD));
            }
        }
        blob(w, x, up + tall + 1, z, 3.2, 2.3, Blocks.OAK_LEAVES);
        crown(w, Blocks.OAK_WOOD, Blocks.OAK_LEAVES, x, up + tall - 2, z, 5, 4, 0.5, 2.8, 1.9);
    }

    /** Boughs all the way round, with a head of leaves on the end of each. */
    private static void crown(Bulk.Writer w, Block wood, Block leaf, int x, int y, int z, int boughs, int reach,
                              double rise, double r, double ry) {
        double turn = GladeLand.chance(x, z, 0x54) * Math.PI * 2.0;
        for (int i = 0; i < boughs; i++) {
            double a = turn + i * Math.PI * 2.0 / boughs + (GladeLand.chance(x + i, z, 0x55) - 0.5) * 0.7;
            BlockPos tip = DeadWood.limb(w, wood, x, y - i % 3, z, Math.cos(a), rise, Math.sin(a), reach);
            blob(w, tip.getX(), tip.getY() + 1, tip.getZ(), r - (i % 2) * 0.4, ry, leaf);
        }
    }

    private static void spruce(Bulk.Writer w, int x, int z, int tall) {
        int up = top(x, z);
        trunk(w, Blocks.SPRUCE_LOG, x, z, tall);
        for (int h = HEADROOM; h <= tall + 2; h++) {
            double t = (h - HEADROOM) / (double) (tall + 2 - HEADROOM);
            // In skirts, each one drawn in under the last.
            double r = (1.0 - t) * (2.6 + tall * 0.055) + 0.5 - ((h - HEADROOM) % 3) * 0.75 * (1.0 - t * 0.6);
            disc(w, x, up + h, z, h > tall ? 0.6 : Math.max(1.4, r), Blocks.SPRUCE_LEAVES);
        }
    }

    /** All trunk, with what light it can get at the very top. */
    private static void pine(Bulk.Writer w, int x, int z, int tall) {
        int up = top(x, z);
        trunk(w, Blocks.SPRUCE_LOG, x, z, tall);
        int from = tall - 7;
        for (int h = from; h <= tall + 2; h++) {
            double t = (h - from) / 9.0;
            double r = 0.9 + Math.sin(Math.PI * Math.min(1.0, t * 1.15)) * 2.0 - (h % 2) * 0.6;
            disc(w, x, up + h, z, h > tall ? 0.6 : Math.max(1.4, r), Blocks.SPRUCE_LEAVES);
        }
    }

    /** Wide, and trailing down to the water. */
    private static void willow(Bulk.Writer w, int x, int z, int tall) {
        int up = top(x, z);
        trunk(w, Blocks.OAK_LOG, x, z, tall);
        blob(w, x, up + tall, z, 3.9, 1.8, Blocks.OAK_LEAVES);
        crown(w, Blocks.OAK_WOOD, Blocks.OAK_LEAVES, x, up + tall - 2, z, 4, 2, 0.4, 2.6, 1.6);
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                double d = Math.hypot(dx, dz);
                if (d < 2.8 || d > 4.6 || GladeLand.chance(x + dx, z + dz, 0x56) > 0.5f) {
                    continue;
                }
                int y = up + tall + 1;
                while (y > up + 2 && !w.state(x + dx, y, z + dz).is(Blocks.OAK_LEAVES)) {
                    y--;
                }
                int floor = GladeLand.depth(x + dx, z + dz) > 0 ? GladeLand.Y + 2 : top(x + dx, z + dz) + HEADROOM;
                int down = 2 + (int) (GladeLand.chance(x + dx, z + dz, 0x57) * 3);
                for (int i = 0; i <= down && y - i >= floor; i++) {
                    leaf(w, x + dx, y - i, z + dz, Blocks.OAK_LEAVES);
                }
            }
        }
    }

    /** One of the ones beside a trail: a bough out over it, and somebody's lamp on the end. */
    private static void lanternOak(Bulk.Writer w, int x, int z, Direction over) {
        int up = top(x, z);
        trunk(w, Blocks.OAK_LOG, x, z, 8);
        for (int i = 1; i <= 3; i++) {
            w.set(x + over.getStepX() * i, up + 5, z + over.getStepZ() * i,
                    MazeStone.lying(Blocks.OAK_LOG, over.getAxis()));
        }
        w.set(x + over.getStepX() * 3, up + 4, z + over.getStepZ() * 3, Deco.hangingLantern(false));
        blob(w, x, up + 9, z, 3.0, 2.0, Blocks.OAK_LEAVES);
        blob(w, x + over.getStepX() * 2, up + 8, z + over.getStepZ() * 2, 2.4, 1.6, Blocks.OAK_LEAVES);
        blob(w, x - over.getStepX(), up + 8, z - over.getStepZ() + (over.getAxis() == Direction.Axis.X ? 2 : 0),
                2.3, 1.6, Blocks.OAK_LEAVES);
    }

    private static void bush(Bulk.Writer w, int x, int z) {
        int up = top(x, z);
        Block leaf = GladeLand.chance(x, z, 0x58) < 0.5f ? Blocks.OAK_LEAVES : Blocks.SPRUCE_LEAVES;
        double r = 1.5 + GladeLand.chance(x, z, 0x59) * 0.6;
        w.set(x, up, z, s(Blocks.DIRT));
        w.set(x, up + 1, z, s(leaf == Blocks.OAK_LEAVES ? Blocks.OAK_WOOD : Blocks.SPRUCE_WOOD));
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                double d = Math.hypot(dx, dz) / r + GladeLand.chance(x + dx, z + dz, 0x5A) * 0.25;
                int foot = top(x + dx, z + dz);
                if (d < 1.0 && Math.abs(foot - up) <= 1) {
                    for (int y = foot + 1; y <= up + (d < 0.6 ? 2 : 1); y++) {
                        leaf(w, x + dx, y, z + dz, leaf);
                    }
                }
            }
        }
    }

    private static final Block[] ROCK = {Blocks.STONE, Blocks.ANDESITE, Blocks.STONE, Blocks.COBBLESTONE,
            Blocks.MOSSY_COBBLESTONE, Blocks.ANDESITE};

    /** A stone with some moss on it. */
    static BlockState rock(int x, int y, int z) {
        return s(ROCK[(int) (Deco.patch(x, y, z, 3, 0x5B) * ROCK.length)]);
    }

    /** A boulder, in columns up from the ground, so that no part of one can be left in the air. */
    private static void boulder(Bulk.Writer w, int x, int z) {
        int up = top(x, z);
        double rx = 1.7 + GladeLand.chance(x, z, 0x5C) * 1.2;
        double rz = 1.7 + GladeLand.chance(z, x, 0x5C) * 1.2;
        double high = 1.8 + GladeLand.chance(x, z, 0x5D) * 2.2;
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                double d = Math.hypot(dx / rx, dz / rz);
                if (d >= 1.0) {
                    continue;
                }
                int to = up + (int) Math.round(high * Math.sqrt(1.0 - d * d)
                        + (GladeLand.chance(x + dx, z + dz, 0x5E) - 0.5) * 0.8);
                int foot = top(x + dx, z + dz);
                for (int y = foot; y <= to; y++) {
                    w.set(x + dx, y, z + dz, rock(x + dx, y, z + dz));
                }
                if (to > foot && GladeLand.chance(x + dx, z + dz, 0x5F) < 0.4f
                        && w.state(x + dx, to + 1, z + dz).isAir()) {
                    w.set(x + dx, to + 1, z + dz, s(Blocks.MOSS_CARPET));
                }
            }
        }
    }

    /** A tree that came down on its own, a long time ago. */
    private static void fallen(Bulk.Writer w, int x, int z, Direction turn) {
        Block log = GladeLand.fromWall(x, z) < 18 ? Blocks.SPRUCE_LOG : Blocks.OAK_LOG;
        int ax = turn.getAxis() == Direction.Axis.X ? 1 : 0;
        int az = 1 - ax;
        int y = 0;
        for (int i = -3; i <= 3; i++) {
            y = Math.max(y, top(x + ax * i, z + az * i) + 1);
        }
        for (int i = -3; i <= 3; i++) {
            int lx = x + ax * i;
            int lz = z + az * i;
            for (int fill = top(lx, lz) + 1; fill < y; fill++) {
                w.set(lx, fill, lz, s(Blocks.MOSS_BLOCK));
            }
            w.set(lx, y, lz, MazeStone.lying(log, turn.getAxis()));
            if (GladeLand.chance(lx, lz, 0x60) < 0.55f && w.state(lx, y + 1, lz).isAir()) {
                w.set(lx, y + 1, lz, s(Blocks.MOSS_CARPET));
            }
        }
    }

    private static void stump(Bulk.Writer w, int x, int z) {
        int up = top(x, z);
        w.set(x, up, z, s(Blocks.DIRT));
        w.column(x, z, up + 1, up + 1 + (int) (GladeLand.chance(x, z, 0x61) * 2), MazeStone.upright(Blocks.OAK_LOG));
    }

    // ------------------------------------------------------------------
    // The old oak
    // ------------------------------------------------------------------

    /** Three blocks thick and taller than anything near it, with room for everybody underneath. */
    static void oldOak(Bulk.Writer w) {
        int x = GladeLand.OAK_X;
        int z = GladeLand.OAK_Z;
        int up = top(x, z);
        BlockState bark = s(Blocks.OAK_WOOD);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                w.column(x + dx, z + dz, up, up + (dx != 0 && dz != 0 ? 9 : 16), bark);
            }
        }
        // Roots, down off the trunk and into the ground.
        for (int i = 0; i < 7; i++) {
            double a = 0.35 + i * Math.PI * 2.0 / 7.0;
            BlockPos at = new BlockPos(x, up, z);
            for (double d = 1.5; d <= 4.2; d += 0.45) {
                int rx = x + (int) Math.round(Math.cos(a) * d);
                int rz = z + (int) Math.round(Math.sin(a) * d);
                if (rx == at.getX() && rz == at.getZ() || Math.abs(rx - x) <= 1 && Math.abs(rz - z) <= 1) {
                    continue;
                }
                int high = d < 2.4 ? 3 : d < 3.3 ? 2 : 1;
                w.column(rx, rz, top(rx, rz), Math.max(top(rx, rz) + 1, up + high), bark);
                at = new BlockPos(rx, up, rz);
            }
        }
        blob(w, x, up + 18, z, 5.0, 2.8, Blocks.OAK_LEAVES);
        // Seven long boughs low down, and five more over them.
        for (int i = 0; i < 12; i++) {
            boolean low = i < 7;
            double a = low ? 0.2 + i * Math.PI * 2.0 / 7.0 : 0.6 + i * Math.PI * 2.0 / 5.0;
            a += (GladeLand.chance(i, 0, 0x62) - 0.5) * 0.3;
            int reach = low ? 8 + i % 2 : 5 + i % 2;
            int from = up + (low ? 9 + i % 2 : 13 + i % 3);
            int sx = x + (int) Math.round(Math.cos(a));
            int sz = z + (int) Math.round(Math.sin(a));
            BlockPos tip = DeadWood.limb(w, Blocks.OAK_WOOD, sx, from, sz, Math.cos(a), low ? 0.15 + i % 3 * 0.12 : 0.45,
                    Math.sin(a), reach);
            blob(w, tip.getX(), tip.getY() + 1, tip.getZ(), 3.7, 2.2, Blocks.OAK_LEAVES);
            blob(w, (sx + tip.getX()) / 2, (from + tip.getY()) / 2 + 2, (sz + tip.getZ()) / 2, 3.4, 2.0,
                    Blocks.OAK_LEAVES);
            if (low && i % 2 == 0) {
                // A light over the beds.
                int y = tip.getY();
                while (y - 1 > up + 5) {
                    y--;
                    w.set(tip.getX(), y, tip.getZ(), Deco.chain(Direction.Axis.Y));
                }
                w.set(tip.getX(), y - 1, tip.getZ(), Deco.hangingLantern(false));
            }
        }
    }

    // ------------------------------------------------------------------
    // Leaves
    // ------------------------------------------------------------------

    private static void leaf(Bulk.Writer w, int x, int y, int z, Block kind) {
        if (w.state(x, y, z).isAir()) {
            w.set(x, y, z, s(kind));
        }
    }

    private static void disc(Bulk.Writer w, int x, int y, int z, double r, Block kind) {
        int reach = (int) Math.ceil(r);
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dz = -reach; dz <= reach; dz++) {
                if (Math.hypot(dx, dz) + Deco.hashUnit(x + dx, y, z + dz, 0x63) * 0.7 - 0.3 <= r
                        && y >= top(x + dx, z + dz) + HEADROOM) {
                    leaf(w, x + dx, y, z + dz, kind);
                }
            }
        }
    }

    private static void blob(Bulk.Writer w, int x, int y, int z, double r, double ry, Block kind) {
        int reach = (int) Math.ceil(r);
        int tall = (int) Math.ceil(ry);
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dz = -reach; dz <= reach; dz++) {
                for (int dy = -tall; dy <= tall; dy++) {
                    double v = (dx * dx + dz * dz) / (r * r) + dy * dy / (ry * ry);
                    if (v + Deco.hashUnit(x + dx, y + dy, z + dz, 0x29) * 0.30 < 1.0
                            && y + dy >= top(x + dx, z + dz) + HEADROOM) {
                        leaf(w, x + dx, y + dy, z + dz, kind);
                    }
                }
            }
        }
    }

    private static boolean isLeaf(BlockState state) {
        return state.is(Blocks.OAK_LEAVES) || state.is(Blocks.BIRCH_LEAVES) || state.is(Blocks.DARK_OAK_LEAVES)
                || state.is(Blocks.SPRUCE_LEAVES);
    }

    private static boolean isWood(BlockState state) {
        return state.is(Blocks.OAK_LOG) || state.is(Blocks.OAK_WOOD) || state.is(Blocks.BIRCH_LOG)
                || state.is(Blocks.DARK_OAK_LOG) || state.is(Blocks.DARK_OAK_WOOD)
                || state.is(Blocks.SPRUCE_LOG) || state.is(Blocks.SPRUCE_WOOD);
    }

    /**
     * Tells every leaf how far it is from a branch, the way the game counts it,
     * and takes off any that are too far to be alive.
     *
     * <p>Left to find out for themselves they would be dead by the first evening,
     * and pinned in place they would still be hanging there when the tree was gone.
     */
    static void settle(Bulk.Writer w) {
        int lo = MazeData.gladeMinBlock();
        int wide = MazeData.gladeMaxBlock() - lo + 1;
        int tall = MazeData.WALL_TOP_Y - GladeLand.Y;
        byte[] far = new byte[wide * wide * tall];
        int[] queue = new int[wide * wide * tall];
        int head = 0;
        int size = 0;
        for (int i = 0; i < far.length; i++) {
            BlockState state = w.state(lo + i / tall % wide, GladeLand.Y + 1 + i % tall, lo + i / tall / wide);
            if (isWood(state)) {
                queue[size++] = i;
            } else {
                far[i] = (byte) (isLeaf(state) ? 7 : -1);
            }
        }
        while (head < size) {
            int i = queue[head++];
            int y = i % tall;
            int x = i / tall % wide;
            int z = i / tall / wide;
            for (Direction d : Direction.values()) {
                int nx = x + d.getStepX();
                int ny = y + d.getStepY();
                int nz = z + d.getStepZ();
                if (nx < 0 || ny < 0 || nz < 0 || nx >= wide || ny >= tall || nz >= wide) {
                    continue;
                }
                int n = (nz * wide + nx) * tall + ny;
                if (far[n] == 7 && far[i] < 6) {
                    far[n] = (byte) (far[i] + 1);
                    queue[size++] = n;
                }
            }
        }
        for (int i = 0; i < far.length; i++) {
            if (far[i] > 0) {
                int x = lo + i / tall % wide;
                int y = GladeLand.Y + 1 + i % tall;
                int z = lo + i / tall / wide;
                w.set(x, y, z, far[i] == 7 ? Blocks.AIR.defaultBlockState()
                        : w.state(x, y, z).setValue(BlockStateProperties.DISTANCE, (int) far[i]));
            }
        }
    }

    // ------------------------------------------------------------------
    // Underfoot
    // ------------------------------------------------------------------

    private static final Block[] WILD = {Blocks.POPPY, Blocks.OXEYE_DAISY, Blocks.CORNFLOWER, Blocks.DANDELION,
            Blocks.AZURE_BLUET, Blocks.ALLIUM};

    /** Whether there are branches over this. */
    private static boolean shaded(Bulk.Writer w, int x, int up, int z) {
        for (int y = up + 3; y < up + 20; y++) {
            if (isLeaf(w.state(x, y, z))) {
                return true;
            }
        }
        return false;
    }

    private static void tall(Bulk.Writer w, int x, int y, int z, Block plant) {
        w.set(x, y, z, s(plant).setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER));
        w.set(x, y + 1, z, s(plant).setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER));
    }

    static void undergrowth(Bulk.Writer w, int fromX, int toX) {
        for (int x = fromX; x <= toX; x++) {
            for (int z = MazeData.gladeMinBlock(); z <= MazeData.gladeMaxBlock(); z++) {
                if (GladeLand.depth(x, z) > 0) {
                    water(w, x, z);
                    continue;
                }
                int up = top(x, z);
                if (!w.state(x, up + 1, z).isAir() || GladeLand.worn(x, z) < 0.3) {
                    continue;
                }
                BlockState soil = w.state(x, up, z);
                float roll = Deco.hashUnit(x, 16, z, 0x2B);
                float pick = Deco.hashUnit(x, 17, z, 0x2B);
                boolean dark = soil.is(Blocks.PODZOL);
                if (!dark && !soil.is(Blocks.GRASS_BLOCK) && !soil.is(Blocks.MOSS_BLOCK)) {
                    continue;
                }
                if (reeds(w, x, z, up, roll)) {
                    continue;
                }
                boolean room = w.state(x, up + 2, z).isAir();
                float thick = GladeLand.noise(x, z, 7, 0x2A);
                double d = GladeLand.fromMiddle(x, z);
                if (d < 15.0) {
                    if (roll < 0.10f) {
                        w.set(x, up + 1, z, s(Blocks.SHORT_GRASS));
                    }
                } else if (shaded(w, x, up, z)) {
                    if (roll > 0.16f + thick * 0.46f) {
                        continue;
                    }
                    if (dark && pick < 0.10f) {
                        w.set(x, up + 1, z, s(pick < 0.06f ? Blocks.BROWN_MUSHROOM : Blocks.RED_MUSHROOM));
                    } else if (pick < 0.24f && room) {
                        tall(w, x, up + 1, z, Blocks.LARGE_FERN);
                    } else if (pick < 0.29f) {
                        w.set(x, up + 1, z, s(Blocks.SWEET_BERRY_BUSH).setValue(BlockStateProperties.AGE_3, 3));
                    } else if (pick < 0.42f) {
                        w.set(x, up + 1, z, s(Blocks.MOSS_CARPET));
                    } else {
                        w.set(x, up + 1, z, s(pick < 0.80f ? Blocks.FERN : Blocks.SHORT_GRASS));
                    }
                } else {
                    // Flowers in drifts of one kind, each running into the next.
                    float drift = GladeLand.noise(x, z, 9, 0x2C);
                    if (drift > 0.56f && roll < (drift - 0.5f) * 1.5f) {
                        float which = GladeLand.noise(x, z, 13, 0x2D) * 0.92f + pick * 0.08f;
                        w.set(x, up + 1, z, s(WILD[Math.min(WILD.length - 1, (int) (which * WILD.length))]));
                    } else if (roll > 0.18f + thick * 0.55f) {
                        continue;
                    } else if (pick < 0.12f && room) {
                        tall(w, x, up + 1, z, Blocks.TALL_GRASS);
                    } else if (pick < 0.135f && room && d > 24.0) {
                        tall(w, x, up + 1, z, thick < 0.4f ? Blocks.ROSE_BUSH : thick < 0.6f ? Blocks.PEONY
                                : Blocks.LILAC);
                    } else {
                        w.set(x, up + 1, z, s(Blocks.SHORT_GRASS));
                    }
                }
            }
        }
    }

    /** Cane, where the bank comes down to the water. Not on the beach. */
    private static boolean reeds(Bulk.Writer w, int x, int z, int up, float roll) {
        if (up != GladeLand.Y || GladeLand.shore(x, z) > 1.6 || GladeLand.noise(x, z, 5, 0x64) < 0.45f || roll > 0.6f) {
            return false;
        }
        for (Direction d : Direction.Plane.HORIZONTAL) {
            if (GladeLand.depth(x + d.getStepX(), z + d.getStepZ()) > 0) {
                w.column(x, z, up + 1, up + 2 + (int) (roll * 3.3f), s(Blocks.SUGAR_CANE));
                return true;
            }
        }
        return false;
    }

    /** Lilies on it, weed in it, and here and there something down there with a light of its own. */
    private static void water(Bulk.Writer w, int x, int z) {
        int deep = GladeLand.depth(x, z);
        float roll = Deco.hashUnit(x, 11, z, 0x26);
        double out = -GladeLand.shore(x, z);
        boolean quiet = GladeLand.noise(x, z, 6, 0x65) > 0.52f;
        if (quiet && deep < 4 && out < 4.5 && roll < 0.30f && w.state(x, GladeLand.Y + 1, z).isAir()
                && GladeLand.loose(x, GladeLand.Y - deep, z) != null && !nearBeach(x, z)) {
            w.set(x, GladeLand.Y + 1, z, s(Blocks.LILY_PAD));
        }
        float weed = Deco.hashUnit(x, 12, z, 0x26);
        if (deep >= 2 && weed < 0.03f) {
            w.set(x, GladeLand.Y - deep + 1, z, s(Blocks.SEA_PICKLE)
                    .setValue(BlockStateProperties.PICKLES, 2 + (int) (roll * 3)));
        } else if (deep >= 2 && weed < 0.05f + (GladeLand.noise(x, z, 5, 0x66) > 0.55f ? 0.35f : 0.0f)) {
            w.set(x, GladeLand.Y - deep + 1, z, s(Blocks.SEAGRASS));
        }
    }

    private static boolean nearBeach(int x, int z) {
        for (int dx = -4; dx <= 4; dx += 2) {
            for (int dz = -4; dz <= 4; dz += 2) {
                if (GladeLand.sandy(x + dx, z + dz)) {
                    return true;
                }
            }
        }
        return false;
    }
}

package com.jrpetty.aztecabyss.maze;

import com.jrpetty.aztecabyss.worldgen.Bulk;
import com.jrpetty.aztecabyss.worldgen.Deco;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;

/**
 * Branches.
 *
 * <p>A bough drawn by rounding a slanted line to blocks is a row of blocks that
 * meet at their corners, and from the ground that is a row of blocks hanging in
 * the air. These are walked instead: every block shares a face with the last one.
 */
final class DeadWood {

    private DeadWood() {
    }

    /**
     * A bough of bark, growing out of a trunk.
     *
     * @param x  the block of trunk it grows from, which is not drawn
     * @param dx how far across it goes for every one of {@code n} lengths
     * @return the last block of it
     */
    static BlockPos limb(Bulk.Writer w, Block wood, int x, int y, int z, double dx, double dy, double dz, int n) {
        int ax = x;
        int ay = y;
        int az = z;
        for (int i = 1; i <= n; i++) {
            int tx = (int) Math.round(x + dx * i);
            int ty = (int) Math.round(y + dy * i);
            int tz = (int) Math.round(z + dz * i);
            while (ax != tx || ay != ty || az != tz) {
                int gx = Math.abs(tx - ax);
                int gy = Math.abs(ty - ay);
                int gz = Math.abs(tz - az);
                // Across before up, so that it leaves the trunk as a branch does.
                if (gx >= gz && gx >= gy) {
                    ax += Integer.signum(tx - ax);
                } else if (gz >= gy) {
                    az += Integer.signum(tz - az);
                } else {
                    ay += Integer.signum(ty - ay);
                }
                w.set(ax, ay, az, wood.defaultBlockState());
            }
        }
        return new BlockPos(ax, ay, az);
    }

    /** The thin end of a bough. Nothing if there is something there already. */
    static void twig(Bulk.Writer w, Block fence, BlockPos tip, int up) {
        for (int i = 1; i <= up; i++) {
            BlockPos at = tip.above(i);
            if (!w.state(at.getX(), at.getY(), at.getZ()).isAir()) {
                return;
            }
            w.set(at, fence.defaultBlockState());
        }
    }

    /**
     * A dead tree on its own: a trunk, three or four boughs going different ways
     * from different heights, and twigs at the ends of them.
     *
     * @param y the first block of trunk
     */
    static void snag(Bulk.Writer w, Block wood, Block fence, int x, int y, int z, int tall, int salt) {
        w.column(x, z, y, y + tall - 1, wood.defaultBlockState());
        double turn = Deco.hashUnit(x, 0, z, salt) * Math.PI * 2.0;
        int limbs = tall >= 7 ? 4 : 3;
        for (int i = 0; i < limbs; i++) {
            // Two and a half radians on each time, which never lines two of them up.
            double a = turn + i * 2.4;
            int from = Math.max(y + 2, y + tall - 1 - i);
            int reach = 2 + (Deco.hash(x, i, z, salt + 1) & 1);
            BlockPos tip = limb(w, wood, x, from, z, Math.cos(a), 0.55, Math.sin(a), reach);
            twig(w, fence, tip, 1 + (Deco.hash(x, i, z, salt + 2) & 1));
        }
        twig(w, fence, new BlockPos(x, y + tall - 1, z), 2);
    }
}

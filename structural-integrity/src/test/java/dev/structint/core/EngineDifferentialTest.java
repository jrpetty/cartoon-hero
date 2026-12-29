package dev.structint.core;

import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Differential test: {@link StructuralEngine} — the fast indexed-graph implementation the game
 * runs — must agree exactly with {@link SupportSolver}, the plain reference definition of the
 * rules, on thousands of random structures: random mixes of anchors, materials and gaps, random
 * origins (structural cells, empty cells, cells next to nothing), and random size budgets.
 */
class EngineDifferentialTest {

    private static final CellRole[] ROLES = CellRole.values();
    private static final int[] SPANS = {0, 1, 2, 4, 7, 12, 20, 30};

    /** Dense random grid; below y=0 is solid ground, outside the box is open air. */
    static final class RandomGrid implements GridAccess {
        final int sx, sy, sz;
        final byte[] role, span;

        RandomGrid(Random r) {
            sx = 3 + r.nextInt(14);
            sy = 2 + r.nextInt(10);
            sz = 3 + r.nextInt(14);
            role = new byte[sx * sy * sz];
            span = new byte[sx * sy * sz];
            double structural = 0.3 + r.nextDouble() * 0.6;
            double anchor = r.nextDouble() * 0.15;
            for (int i = 0; i < role.length; i++) {
                double u = r.nextDouble();
                role[i] = (byte) (u < anchor ? CellRole.ANCHOR.ordinal()
                        : u < anchor + structural ? CellRole.STRUCTURAL.ordinal() : CellRole.EMPTY.ordinal());
                span[i] = (byte) SPANS[r.nextInt(SPANS.length)];
            }
        }

        int i(int x, int y, int z) {
            return (x * sy + y) * sz + z;
        }

        @Override
        public CellRole roleAt(int x, int y, int z) {
            if (y < 0) {
                return CellRole.ANCHOR;
            }
            if (x < 0 || z < 0 || x >= sx || y >= sy || z >= sz) {
                return CellRole.EMPTY;
            }
            return ROLES[role[i(x, y, z)]];
        }

        @Override
        public int maxSpanAt(int x, int y, int z) {
            return span[i(x, y, z)];
        }
    }

    /** Reference flood: the structural component(s) seeded from {@code origin}, by plain BFS. */
    private static Set<Long> component(GridAccess g, long origin) {
        Set<Long> region = new HashSet<>();
        ArrayDeque<Long> queue = new ArrayDeque<>();
        if (g.roleAt(origin) == CellRole.STRUCTURAL) {
            region.add(origin);
            queue.add(origin);
        } else {
            for (int d = 0; d < 6; d++) {
                long n = PackedPos.offset(origin, SupportSolver.DX[d], SupportSolver.DY[d], SupportSolver.DZ[d]);
                if (g.roleAt(n) == CellRole.STRUCTURAL && region.add(n)) {
                    queue.add(n);
                }
            }
        }
        while (!queue.isEmpty()) {
            long p = queue.poll();
            for (int d = 0; d < 6; d++) {
                long n = PackedPos.offset(p, SupportSolver.DX[d], SupportSolver.DY[d], SupportSolver.DZ[d]);
                if (g.roleAt(n) == CellRole.STRUCTURAL && region.add(n)) {
                    queue.add(n);
                }
            }
        }
        return region;
    }

    @Test
    void engineMatchesReferenceOnRandomStructures() {
        int compared = 0, overBudget = 0, withCollapse = 0;
        for (int seed = 1; seed <= 4000; seed++) {
            Random r = new Random(seed);
            RandomGrid g = new RandomGrid(r);
            int cap = 16 + r.nextInt(60);
            int maxNodes = r.nextInt(4) == 0 ? 1 + r.nextInt(60) : 100_000;
            StructuralEngine engine = new StructuralEngine(g, cap, maxNodes);
            for (int q = 0; q < 6; q++) {
                long origin = PackedPos.of(r.nextInt(g.sx + 2) - 1, r.nextInt(g.sy + 1), r.nextInt(g.sz + 2) - 1);
                Set<Long> region = component(g, origin);
                StructuralEngine.Evaluation ev = engine.evaluate(origin);
                String where = "seed " + seed + " query " + q;

                if (region.size() > maxNodes) {
                    overBudget++;
                    assertTrue(ev.overBudget, where + ": oversized cluster must be flagged");
                    assertTrue(ev.unsupported.isEmpty() && ev.stable.isEmpty(), where + ": fail-safe collapses nothing");
                    assertTrue(engine.floodRegion(origin).isEmpty(), where);
                    continue;
                }
                Set<Long> stable = new SupportSolver(g, cap).solve(region);
                Set<Long> unsupported = new HashSet<>(region);
                unsupported.removeAll(stable);

                assertTrue(!ev.overBudget, where);
                assertEquals(region, new HashSet<>(ev.visited), where + ": covered region");
                assertEquals(stable, new HashSet<>(ev.stable), where + ": stable set");
                assertEquals(unsupported, new HashSet<>(ev.unsupported), where + ": unsupported set");
                assertEquals(region, new HashSet<>(engine.floodRegion(origin)), where + ": floodRegion");
                if (g.roleAt(origin) == CellRole.STRUCTURAL) {
                    assertEquals(stable.contains(origin), engine.isSupported(origin), where + ": isSupported");
                }
                compared++;
                if (!unsupported.isEmpty()) {
                    withCollapse++;
                }
            }
        }
        // Make sure the random cases actually exercised every branch.
        assertTrue(compared > 15_000, "compared " + compared);
        assertTrue(overBudget > 500, "over-budget cases " + overBudget);
        assertTrue(withCollapse > 5_000, "cases with collapses " + withCollapse);
    }
}

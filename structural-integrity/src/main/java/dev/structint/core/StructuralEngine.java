package dev.structint.core;

import java.util.Arrays;

/**
 * Ties the two halves of the local check together: bound a region around a change, then solve
 * it. This is the only entry point the Minecraft layer needs for the "what just became
 * unstable?" question.
 *
 * <p>The flood is what keeps the whole system <em>local</em> and free of world scans. From the
 * changed block it walks outward through connected structural blocks only &mdash; anchors and
 * empty space form the wall of the region &mdash; stopping at a hard node budget. Nothing outside
 * the touched structure is ever examined.
 *
 * <p>The flood already looks at every neighbour of every block it reaches, so it records what
 * the solve needs as it goes: each block gets a dense index, its material span, links to the
 * structural blocks above and beside it, and the reach it receives directly from any anchor
 * below or beside it. The solve then runs entirely on those flat arrays &mdash; the same
 * max-reach search as {@link SupportSolver}, with no further hashing or world queries. That
 * {@code SupportSolver} remains the readable reference definition, and the two are checked
 * against each other by differential tests.
 */
public final class StructuralEngine {

    private static final int UP = 4;
    private static final int DOWN = 5;
    /** Per-cell link slots: the four horizontal neighbours, then the one above. */
    private static final int LINKS = 5;
    private static final int NONE = -1;
    /** Index-map markers for classified neighbours that are not part of the region. */
    private static final int ANCHOR_CELL = -2;
    private static final int EMPTY_CELL = -3;
    private static final int UNSEEN = Integer.MIN_VALUE;

    private final GridAccess grid;
    private final int cap;
    private final int maxRegionNodes;
    private boolean lastFloodOverBudget;

    // The indexed region built by the last flood.
    private LongIntHashMap index;
    private long[] cellPos = new long[64];
    private int[] cellSpan = new int[64];
    private int[] cellSeed = new int[64];
    private int[] links = new int[64 * LINKS];
    private int size;

    public StructuralEngine(GridAccess grid, int cap, int maxRegionNodes) {
        this.grid = grid;
        this.cap = cap;
        this.maxRegionNodes = maxRegionNodes;
    }

    /** Whether the most recent flood bailed because the cluster exceeded {@code maxRegionNodes}. */
    public boolean lastFloodOverBudget() {
        return lastFloodOverBudget;
    }

    /** Result of a full local evaluation: the doomed and the safe blocks of one cluster. */
    public static final class Evaluation {
        public final LongHashSet unsupported;
        public final LongHashSet stable;
        public final boolean overBudget;
        /**
         * The structural cells this evaluation covered: the whole cluster normally, or the part
         * of an oversized cluster seen before the budget tripped. Any later origin whose flood
         * would start inside these cells is guaranteed the same answer while the world is
         * unchanged, which lets callers skip re-evaluating it.
         */
        public final LongHashSet visited;

        Evaluation(LongHashSet unsupported, LongHashSet stable, boolean overBudget,
                   LongHashSet visited) {
            this.unsupported = unsupported;
            this.stable = stable;
            this.overBudget = overBudget;
            this.visited = visited;
        }
    }

    /**
     * Floods and solves the cluster around {@code origin} once, returning both the blocks that
     * should collapse and the blocks that are confirmed stable. Callers use the stable set to
     * cancel any previously-queued collapse a player has since propped back up.
     */
    public Evaluation evaluate(long origin) {
        if (!flood(origin)) {
            return new Evaluation(new LongHashSet(0), new LongHashSet(0), true, cells());
        }
        if (size == 0) {
            return new Evaluation(new LongHashSet(0), new LongHashSet(0), false, new LongHashSet(0));
        }
        int[] reach = solve();
        LongHashSet stable = new LongHashSet(size);
        LongHashSet unsupported = new LongHashSet();
        LongHashSet visited = new LongHashSet(size);
        for (int i = 0; i < size; i++) {
            long pos = cellPos[i];
            visited.add(pos);
            if (reach[i] >= 0) {
                stable.add(pos);
            } else {
                unsupported.add(pos);
            }
        }
        return new Evaluation(unsupported, stable, false, visited);
    }

    /**
     * Gathers the connected cluster of structural blocks containing {@code origin}.
     *
     * @param origin a packed position; need not itself be structural (e.g. the spot a block
     *               was just removed from), in which case its structural neighbours seed the
     *               flood.
     * @return packed positions of the structural cluster, capped at {@code maxRegionNodes}.
     *         An empty set means there is nothing structural to worry about here (or the
     *         cluster was over budget — see {@link #lastFloodOverBudget()}).
     */
    public LongHashSet floodRegion(long origin) {
        return flood(origin) ? cells() : new LongHashSet(0);
    }

    /**
     * Evaluates the cluster around {@code origin} and returns the structural blocks that are
     * now unsupported and should collapse. The result is always a subset of a single local
     * cluster &mdash; never a world-wide sweep.
     */
    public LongHashSet findUnsupported(long origin) {
        return evaluate(origin).unsupported;
    }

    /** Whether a single structural block currently has a valid load path. */
    public boolean isSupported(long pos) {
        if (grid.roleAt(pos) != CellRole.STRUCTURAL) {
            return true; // anchors and empty cells are never "unsupported"
        }
        if (!flood(pos)) {
            return true; // over-budget structures are treated as stable
        }
        return solve()[index.get(pos, UNSEEN)] >= 0;
    }

    // ---------------------------------------------------------------------------- the flood

    /**
     * Builds the indexed region around {@code origin}.
     *
     * @return false if the cluster is larger than {@code maxRegionNodes} (fail-safe: the caller
     *         treats it as stable rather than judge an artificially truncated region)
     */
    private boolean flood(long origin) {
        lastFloodOverBudget = false;
        size = 0;
        index = new LongIntHashMap(512);

        // Seed with origin if it is structural, otherwise with its structural neighbours
        // (covers the "block was just broken, check what it was holding up" case).
        if (classify(origin) == CellRole.STRUCTURAL) {
            add(origin);
        } else {
            for (int d = 0; d < 6; d++) {
                long n = PackedPos.offset(origin, SupportSolver.DX[d], SupportSolver.DY[d], SupportSolver.DZ[d]);
                if (index.get(n, UNSEEN) == UNSEEN && classify(n) == CellRole.STRUCTURAL) {
                    add(n);
                }
            }
        }

        // Breadth-first: the cell array doubles as the work queue. Visiting order does not
        // matter to the result, which is the whole connected cluster.
        for (int i = 0; i < size; i++) {
            long pos = cellPos[i];
            for (int d = 0; d < 6; d++) {
                long n = PackedPos.offset(pos, SupportSolver.DX[d], SupportSolver.DY[d], SupportSolver.DZ[d]);
                int j = index.get(n, UNSEEN);
                if (j == UNSEEN) {
                    if (classify(n) == CellRole.STRUCTURAL) {
                        if (size >= maxRegionNodes) {
                            lastFloodOverBudget = true;
                            return false;
                        }
                        j = add(n);
                    } else {
                        j = index.get(n, UNSEEN);
                    }
                }
                if (j >= 0) {
                    if (d < 4) {
                        links[i * LINKS + d] = j;
                    } else if (d == UP) {
                        links[i * LINKS + UP] = j;
                    }
                } else if (j == ANCHOR_CELL) {
                    // An anchor's support flows up and outward, never down: one below hands
                    // this cell its full reach, one beside it a cantilever's first step.
                    if (d == DOWN) {
                        cellSeed[i] = cap;
                    } else if (d < 4) {
                        cellSeed[i] = Math.max(cellSeed[i], Math.min(cap, cellSpan[i]) - 1);
                    }
                }
            }
        }
        return true;
    }

    /** Classifies a position once, recording non-structural answers in the index. */
    private CellRole classify(long pos) {
        CellRole role = grid.roleAt(pos);
        if (role == CellRole.ANCHOR) {
            index.put(pos, ANCHOR_CELL);
        } else if (role == CellRole.EMPTY) {
            index.put(pos, EMPTY_CELL);
        }
        return role;
    }

    private int add(long pos) {
        if (size == cellPos.length) {
            int grown = cellPos.length << 1;
            cellPos = Arrays.copyOf(cellPos, grown);
            cellSpan = Arrays.copyOf(cellSpan, grown);
            cellSeed = Arrays.copyOf(cellSeed, grown);
            links = Arrays.copyOf(links, grown * LINKS);
        }
        int i = size++;
        index.put(pos, i);
        cellPos[i] = pos;
        cellSpan[i] = grid.maxSpanAt(pos);
        cellSeed[i] = SupportSolver.UNREACHED;
        Arrays.fill(links, i * LINKS, i * LINKS + LINKS, NONE);
        return i;
    }

    private LongHashSet cells() {
        LongHashSet out = new LongHashSet(size);
        for (int i = 0; i < size; i++) {
            out.add(cellPos[i]);
        }
        return out;
    }

    // ---------------------------------------------------------------------------- the solve

    /**
     * Max-reach search over the indexed region (see {@link SupportSolver} for the model and
     * why it is correct). Buckets per reach value, highest first; edges never raise reach.
     *
     * @return the best proven reach of each cell, or {@code UNREACHED}
     */
    private int[] solve() {
        int[] reach = new int[size];
        Arrays.fill(reach, SupportSolver.UNREACHED);
        int[][] bucket = new int[cap + 1][];
        int[] bucketSize = new int[cap + 1];

        for (int i = 0; i < size; i++) {
            int seed = cellSeed[i];
            if (seed >= 0) {
                reach[i] = seed;
                push(bucket, bucketSize, seed, i);
            }
        }

        for (int r = cap; r >= 0; r--) {
            while (bucketSize[r] > 0) {
                int i = bucket[r][--bucketSize[r]];
                if (reach[i] != r) {
                    continue; // stale: finalised at a higher reach
                }
                int base = i * LINKS;
                // Vertical edge: the block resting on this one inherits its reach.
                int up = links[base + UP];
                if (up >= 0 && reach[up] < r) {
                    reach[up] = r;
                    push(bucket, bucketSize, r, up);
                }
                // Horizontal edges: cantilever outward, one block of span per step.
                if (r > 0) {
                    for (int d = 0; d < 4; d++) {
                        int h = links[base + d];
                        if (h >= 0) {
                            int candidate = Math.min(r, cellSpan[h]) - 1;
                            if (candidate > reach[h]) {
                                reach[h] = candidate;
                                push(bucket, bucketSize, candidate, h);
                            }
                        }
                    }
                }
            }
        }
        return reach;
    }

    private static void push(int[][] bucket, int[] bucketSize, int r, int cell) {
        int[] b = bucket[r];
        if (b == null) {
            b = bucket[r] = new int[16];
        } else if (bucketSize[r] == b.length) {
            b = bucket[r] = Arrays.copyOf(b, b.length << 1);
        }
        b[bucketSize[r]++] = cell;
    }
}

package com.succession;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.annotation.Nullable;

import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.WeightedPlacedFeature;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.RandomBooleanFeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.RandomFeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.RandomPatchConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.RootSystemConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.SimpleBlockConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.SimpleRandomFeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.TreeConfiguration;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;
import net.minecraft.world.level.levelgen.feature.trunkplacers.DarkOakTrunkPlacer;
import net.minecraft.world.level.levelgen.feature.trunkplacers.GiantTrunkPlacer;
import net.minecraft.world.level.levelgen.placement.CountPlacement;
import net.minecraft.world.level.levelgen.placement.NoiseBasedCountPlacement;
import net.minecraft.world.level.levelgen.placement.NoiseThresholdCountPlacement;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;
import net.minecraft.world.level.levelgen.placement.RarityFilter;

/**
 * What a biome grows, read from the biome's own worldgen features — the same source
 * vanilla bone meal uses for its flowers — so regrowth looks like the land around it,
 * including in modded biomes:
 * <ul>
 *   <li>trees, as the saplings that grow them, weighted the way worldgen weights them;</li>
 *   <li>how wooded the biome is (trees per chunk), which sets sapling odds and spacing;</li>
 *   <li>the grass/fern mix of its ground cover, its shrubs ({@link #SCRUB}) and its flowers.</li>
 * </ul>
 * Each biome is surveyed once and cached until the server stops or tags reload.
 */
public final class BiomeFlora {

    /** Blocks that count as shrubs when a biome's worldgen places them (berry bushes, dead bushes). */
    public static final TagKey<Block> SCRUB =
            TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(SuccessionMod.MODID, "scrub"));

    private static final Logger LOGGER = LogUtils.getLogger();

    /** Trees per chunk at which a biome counts as fully wooded; vanilla forests place about ten. */
    private static final double FULL_WOODLAND_TREES_PER_CHUNK = 8.0;
    /**
     * A new sapling keeps this fraction of the biome's typical gap between trees free of other
     * trunks; filling land at random under that rule settles close to the biome's own density.
     */
    private static final double SPACING_FRACTION = 0.6;
    private static final int MIN_SPACING = 3;
    private static final int MAX_SPACING = SuccessionEngine.REACH;
    private static final int COUNT_SAMPLES = 64;
    private static final int STATE_SAMPLES = 16;
    private static final int MAX_NESTING = 8;
    private static final long SURVEY_SEED = 0x5ECC_E551_0FL;

    private static final Map<Biome, BiomeFlora> CACHE = new IdentityHashMap<>();

    /** A tree species: its sapling, its share of the biome's trees, and how often worldgen grows it as a 2x2 giant. */
    public record Tree(Block sapling, double weight, double pairedShare) {}

    private final List<Tree> trees;
    private final double treesPerChunk;
    private final double fernShare;
    private final Map<Block, Double> scrub;
    private final List<Holder<PlacedFeature>> flowers;

    private BiomeFlora(List<Tree> trees, double treesPerChunk, double fernShare,
                       Map<Block, Double> scrub, List<Holder<PlacedFeature>> flowers) {
        this.trees = trees;
        this.treesPerChunk = treesPerChunk;
        this.fernShare = fernShare;
        this.scrub = scrub;
        this.flowers = flowers;
    }

    public static BiomeFlora at(ServerLevel level, BlockPos pos) {
        return of(level.getBiome(pos));
    }

    public static BiomeFlora of(Holder<Biome> biome) {
        // Biome instances belong to one server's registries, so they're safe identity keys.
        return CACHE.computeIfAbsent(biome.value(), BiomeFlora::survey);
    }

    public static void clearCache() {
        CACHE.clear();
    }

    public List<Tree> trees() {
        return trees;
    }

    public double treesPerChunk() {
        return treesPerChunk;
    }

    /** 0 for treeless biomes up to 1 for forests: scales how readily meadows turn to woodland. */
    public double woodland() {
        return Math.min(1.0, treesPerChunk / FULL_WOODLAND_TREES_PER_CHUNK);
    }

    /** Minimum gap (blocks) between a new sapling and any trunk or sapling: tight in forests, wide in savanna. */
    public int treeSpacing() {
        if (treesPerChunk <= 0) {
            return MAX_SPACING;
        }
        double typicalGap = 16.0 / Math.sqrt(treesPerChunk);
        return (int) Math.max(MIN_SPACING, Math.min(MAX_SPACING, Math.round(typicalGap * SPACING_FRACTION)));
    }

    public double fernShare() {
        return fernShare;
    }

    public boolean grows(Block sapling) {
        return trees.stream().anyMatch(t -> t.sapling() == sapling);
    }

    public double pairedShare(Block sapling) {
        return trees.stream().filter(t -> t.sapling() == sapling).mapToDouble(Tree::pairedShare).findFirst().orElse(0.0);
    }

    /** One of the biome's trees, by worldgen weight; {@code allowFourOnly=false} skips dark oak and its kin. */
    @Nullable
    public Block pickTree(RandomSource random, boolean allowFourOnly) {
        double total = 0;
        for (Tree t : trees) {
            if (allowFourOnly || !Saplings.needsFour(t.sapling())) {
                total += t.weight();
            }
        }
        double roll = random.nextDouble() * total;
        for (Tree t : trees) {
            if (allowFourOnly || !Saplings.needsFour(t.sapling())) {
                roll -= t.weight();
                if (roll < 0) {
                    return t.sapling();
                }
            }
        }
        return null;
    }

    public boolean hasScrub() {
        return !scrub.isEmpty();
    }

    @Nullable
    public Block pickScrub(RandomSource random) {
        double roll = random.nextDouble() * scrub.values().stream().mapToDouble(Double::doubleValue).sum();
        for (Map.Entry<Block, Double> e : scrub.entrySet()) {
            roll -= e.getValue();
            if (roll < 0) {
                return e.getKey();
            }
        }
        return null;
    }

    public boolean hasFlowers() {
        return !flowers.isEmpty();
    }

    /** One of the biome's flower features (what bone meal would place here), or null if it has none. */
    @Nullable
    public Holder<PlacedFeature> pickFlower(RandomSource random) {
        return flowers.isEmpty() ? null : flowers.get(random.nextInt(flowers.size()));
    }

    public Block groundCover(RandomSource random) {
        return random.nextDouble() < fernShare ? Blocks.FERN : Blocks.SHORT_GRASS;
    }

    private static BiomeFlora survey(Biome biome) {
        Survey survey = new Survey(RandomSource.create(SURVEY_SEED));
        for (HolderSet<PlacedFeature> step : biome.getGenerationSettings().features()) {
            for (Holder<PlacedFeature> placed : step) {
                try {
                    double perChunk = survey.expectedCount(placed.value());
                    survey.visit(placed, perChunk, 0);
                } catch (RuntimeException e) {
                    // We probe worldgen with synthetic inputs; a modded feature that can't cope is just skipped.
                    LOGGER.debug("Succession skipped feature {} while surveying a biome", placed, e);
                }
            }
        }

        List<Holder<PlacedFeature>> flowers = new ArrayList<>();
        for (ConfiguredFeature<?, ?> flower : biome.getGenerationSettings().getFlowerFeatures()) {
            if (flower.config() instanceof RandomPatchConfiguration patch) {
                flowers.add(patch.feature());
            }
        }

        double treeTotal = survey.trees.values().stream().mapToDouble(w -> w[0]).sum();
        List<Tree> trees = new ArrayList<>();
        survey.trees.forEach((sapling, w) -> trees.add(new Tree(sapling, w[0] / treeTotal, w[1] / w[0])));
        double cover = survey.grass + survey.fern;
        return new BiomeFlora(List.copyOf(trees), treeTotal, cover > 0 ? survey.fern / cover : 0.0,
                Collections.unmodifiableMap(survey.scrub), List.copyOf(flowers));
    }

    /** Walks a biome's features, accumulating what they place, weighted by how often they place it. */
    private static final class Survey {
        final RandomSource random;
        // Insertion-ordered (feature order) so picks are reproducible for a given random source.
        final Map<Block, double[]> trees = new LinkedHashMap<>(); // sapling -> {weight, weight grown as 2x2}
        final Map<Block, Double> scrub = new LinkedHashMap<>();
        double grass;
        double fern;

        Survey(RandomSource random) {
            this.random = random;
        }

        /** Average placements per chunk, from the feature's count and rarity modifiers. */
        double expectedCount(PlacedFeature placed) {
            long total = 0;
            for (int i = 0; i < COUNT_SAMPLES; i++) {
                // Spread the samples out: noise-based counts vary across a biome.
                BlockPos origin = new BlockPos(i * 211, 0, i * 157);
                long n = 1;
                for (PlacementModifier modifier : placed.placement()) {
                    if (isPureCount(modifier)) {
                        long next = 0;
                        for (long k = 0; k < n; k++) {
                            next += modifier.getPositions(null, random, origin).count();
                        }
                        n = next;
                    }
                }
                total += n;
            }
            return total / (double) COUNT_SAMPLES;
        }

        /** These modifiers draw only on the random source and position, never on the (absent) context. */
        private static boolean isPureCount(PlacementModifier modifier) {
            return modifier instanceof CountPlacement
                    || modifier instanceof RarityFilter
                    || modifier instanceof NoiseThresholdCountPlacement
                    || modifier instanceof NoiseBasedCountPlacement;
        }

        void visit(Holder<PlacedFeature> placed, double weight, int depth) {
            visit(placed.value().feature().value(), weight, depth);
        }

        void visit(ConfiguredFeature<?, ?> feature, double weight, int depth) {
            if (weight <= 0 || depth > MAX_NESTING) {
                return;
            }
            FeatureConfiguration config = feature.config();
            if (config instanceof TreeConfiguration tree) {
                tree(tree, weight);
            } else if (config instanceof RandomFeatureConfiguration choice) {
                // Options are tried in order, each taking its chance of what's left; the default gets the rest.
                double rest = weight;
                for (WeightedPlacedFeature option : choice.features) {
                    double share = rest * option.chance;
                    visit(option.feature, share, depth + 1);
                    rest -= share;
                }
                visit(choice.defaultFeature, rest, depth + 1);
            } else if (config instanceof SimpleRandomFeatureConfiguration choice) {
                for (Holder<PlacedFeature> option : choice.features) {
                    visit(option, weight / choice.features.size(), depth + 1);
                }
            } else if (config instanceof RandomBooleanFeatureConfiguration choice) {
                visit(choice.featureTrue, weight / 2, depth + 1);
                visit(choice.featureFalse, weight / 2, depth + 1);
            } else if (config instanceof RandomPatchConfiguration patch) {
                visit(patch.feature(), weight * patch.tries(), depth + 1);
            } else if (config instanceof RootSystemConfiguration roots) {
                visit(roots.treeFeature, weight, depth + 1);
            } else if (config instanceof SimpleBlockConfiguration block) {
                plant(block.toPlace(), weight);
            } else {
                // Unknown (modded) wrapper: we can't weigh its options, but can still find its trees.
                config.getFeatures()
                        .filter(nested -> nested.config() instanceof TreeConfiguration)
                        .forEach(nested -> tree((TreeConfiguration) nested.config(), weight));
            }
        }

        private void tree(TreeConfiguration tree, double weight) {
            Block log = tree.trunkProvider.getState(random, BlockPos.ZERO).getBlock();
            Block leaves = tree.foliageProvider.getState(random, BlockPos.ZERO).getBlock();
            Block sapling = Saplings.forTree(log, leaves);
            if (sapling == null) {
                // A worldgen tree is a tree for certain, so its canopy may name it when an oddly named trunk can't.
                sapling = Saplings.forLeaves(leaves);
            }
            if (sapling == null) {
                return;
            }
            double[] w = trees.computeIfAbsent(sapling, k -> new double[2]);
            w[0] += weight;
            if (tree.trunkPlacer instanceof GiantTrunkPlacer || tree.trunkPlacer instanceof DarkOakTrunkPlacer) {
                w[1] += weight;
            }
        }

        private void plant(BlockStateProvider provider, double weight) {
            double each = weight / STATE_SAMPLES;
            for (int i = 0; i < STATE_SAMPLES; i++) {
                // Vary the position too: some providers pick by noise rather than by chance.
                BlockState state = provider.getState(random, new BlockPos(i * 37, 64, i * 53));
                if (state.is(Blocks.SHORT_GRASS)) {
                    grass += each;
                } else if (state.is(Blocks.FERN)) {
                    fern += each;
                } else if (state.is(SCRUB)) {
                    scrub.merge(state.getBlock(), each, Double::sum);
                }
            }
        }
    }
}

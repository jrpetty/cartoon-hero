package com.succession.gametest;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

import com.succession.BiomeFlora;
import com.succession.ReplantSchedule;
import com.succession.Saplings;
import com.succession.SuccessionEngine;
import com.succession.SuccessionMod;
import com.succession.TreeReplanter;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.commands.FillBiomeCommand;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Game tests, run in a real server by {@code ./gradlew runGameTestServer}. Each test gets
 * the "plot" template (data/succession/structure/plot.nbt, made by
 * tools/make_plot_structure.py): a 15x15 floor of grass under open sky in a flat
 * plains world. Relative y=1 is the floor, y=2 the layer plants grow in.
 */
@GameTestHolder(SuccessionMod.MODID)
@PrefixGameTestTemplate(false)
public class SuccessionGameTests {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String PLOT = "plot";
    /** Ticks for the light engine to catch up with what a test has just built. */
    private static final int SETTLE = 20;
    private static final int TIMEOUT = 200;
    private static final int NOON = 6000;
    private static final int MIDNIGHT = 18000;
    private static final int SIZE = 15;
    private static final BlockPos SOIL = new BlockPos(7, 1, 7);
    private static final BlockPos SPOT = SOIL.above();

    /** The 10x10 of floor (x, z in 4..13) that the progression tests clear to bare dirt. */
    private static final int CLEARING_MIN = 4;
    private static final int CLEARING_SIZE = 10;
    /**
     * At default settings a column near a player is visited about twelve times an hour, so
     * 3,000 steps over the 100-column clearing is some two and a half hours of play nearby,
     * and 20,000 most of a day.
     */
    private static final int AFTERNOON = 3_000;
    private static final int LONG_DAY = 20_000;

    /** What grew in a clearing; {@code homeFlowers} only counts columns that read as the test's biome. */
    private record Census(int grass, int vegetated, List<Block> saplings, Set<Block> homeFlowers) {}

    // ---- bare dirt -> grass -------------------------------------------------------------

    @GameTest(template = PLOT, timeoutTicks = TIMEOUT)
    public static void dirtBesideGrassInDaylightGreens(GameTestHelper helper) {
        helper.setBlock(SOIL, Blocks.DIRT);
        afterLightSettles(helper, level -> {
            helper.assertTrue(SuccessionEngine.spreadGrass(level, helper.absolutePos(SOIL)), "sunlit dirt beside grass should green over");
            helper.assertBlockPresent(Blocks.GRASS_BLOCK, SOIL);
        });
    }

    @GameTest(template = PLOT, timeoutTicks = TIMEOUT)
    public static void dirtInDarknessStaysDirt(GameTestHelper helper) {
        // Seal the spot above the dirt into a lightless one-block chamber; grass still borders it below.
        helper.setBlock(SOIL, Blocks.DIRT);
        for (BlockPos pos : BlockPos.betweenClosed(SPOT.offset(-1, 0, -1), SPOT.offset(1, 1, 1))) {
            if (!pos.equals(SPOT)) {
                helper.setBlock(pos, Blocks.STONE);
            }
        }
        afterLightSettles(helper, level -> {
            helper.assertTrue(level.getBrightness(LightLayer.SKY, helper.absolutePos(SPOT)) < SuccessionEngine.MIN_DAYLIGHT,
                    "chamber should be dark");
            tendRepeatedly(level, helper.absolutePos(SOIL), 200);
            helper.assertBlockPresent(Blocks.DIRT, SOIL);
        });
    }

    /** In its own batch: it sets the world's clock to night, and the others need noon. */
    @GameTest(template = PLOT, timeoutTicks = TIMEOUT, batch = "night")
    public static void nothingGrowsAtNight(GameTestHelper helper) {
        helper.setBlock(SOIL, Blocks.DIRT);
        BlockPos grass = SOIL.east(2);
        helper.setDayTime(MIDNIGHT);
        helper.runAfterDelay(SETTLE, () -> {
            ServerLevel level = helper.getLevel();
            helper.assertFalse(SuccessionEngine.spreadGrass(level, helper.absolutePos(SOIL)), "dirt waits for morning");
            helper.assertFalse(SuccessionEngine.sprout(level, helper.absolutePos(grass), BiomeFlora.at(level, helper.absolutePos(grass)),
                    RandomSource.create(1)), "grass waits for morning");
            helper.assertBlockPresent(Blocks.DIRT, SOIL);
            helper.setDayTime(NOON);
            helper.runAfterDelay(2, () -> {
                helper.assertTrue(SuccessionEngine.spreadGrass(level, helper.absolutePos(SOIL)), "dirt greens once it's day");
                helper.succeed();
            });
        });
    }

    @GameTest(template = PLOT, timeoutTicks = TIMEOUT)
    public static void dirtUnderASlabStaysDirt(GameTestHelper helper) {
        // Daylight reaches the slab, but its solid underside smothers the dirt, as in vanilla.
        helper.setBlock(SOIL, Blocks.DIRT);
        helper.setBlock(SPOT, Blocks.STONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM));
        afterLightSettles(helper, level -> {
            helper.assertTrue(level.getBrightness(LightLayer.SKY, helper.absolutePos(SPOT)) >= SuccessionEngine.MIN_DAYLIGHT,
                    "slab should be sunlit, so only smothering can stop the grass");
            helper.assertFalse(SuccessionEngine.spreadGrass(level, helper.absolutePos(SOIL)), "dirt under a slab must not green");
            helper.assertBlockPresent(Blocks.DIRT, SOIL);
        });
    }

    @GameTest(template = PLOT, timeoutTicks = TIMEOUT)
    public static void dirtWithNoGrassBesideItStaysDirt(GameTestHelper helper) {
        for (BlockPos pos : BlockPos.betweenClosed(SOIL.offset(-1, 0, -1), SOIL.offset(1, 0, 1))) {
            helper.setBlock(pos, Blocks.DIRT);
        }
        afterLightSettles(helper, level -> {
            helper.assertFalse(SuccessionEngine.spreadGrass(level, helper.absolutePos(SOIL)), "grass only creeps in from a neighbour");
            helper.assertBlockPresent(Blocks.DIRT, SOIL);
        });
    }

    // ---- respecting players ---------------------------------------------------------------

    @GameTest(template = PLOT, timeoutTicks = TIMEOUT)
    public static void pathsFarmlandAndTrailsAreLeftAlone(GameTestHelper helper) {
        BlockPos path = SOIL;
        BlockPos farmland = SOIL.north(4);
        BlockPos trail = SOIL.east(4); // coarse dirt: what Desire Paths wears grass into on the way to a path
        meadow(helper);
        for (BlockPos ground : new BlockPos[] {path, farmland, trail}) {
            helper.setBlock(ground.above(), Blocks.AIR);
        }
        helper.setBlock(path, Blocks.DIRT_PATH);
        helper.setBlock(farmland, Blocks.FARMLAND);
        helper.setBlock(trail, Blocks.COARSE_DIRT);
        afterLightSettles(helper, level -> {
            for (BlockPos ground : new BlockPos[] {path, farmland, trail}) {
                tendRepeatedly(level, helper.absolutePos(ground), 500);
                helper.assertBlockPresent(Blocks.AIR, ground.above());
            }
            helper.assertBlockPresent(Blocks.DIRT_PATH, path);
            helper.assertBlockPresent(Blocks.FARMLAND, farmland);
            helper.assertBlockPresent(Blocks.COARSE_DIRT, trail);

            // Nothing woody may come up within two blocks of either, even in a ripe meadow...
            for (BlockPos rel : BlockPos.betweenClosed(path.offset(-2, 0, -2), path.offset(2, 0, 2))) {
                BlockPos soil = helper.absolutePos(rel);
                helper.assertFalse(SuccessionEngine.plantSapling(level, soil, Blocks.OAK_SAPLING, false, 3), "sapling too close to a path at " + rel);
                helper.assertFalse(SuccessionEngine.plantScrub(level, soil, Blocks.SWEET_BERRY_BUSH), "berry bush too close to a path at " + rel);
            }
            // ...while the same meadow further from them is ready for trees.
            helper.assertTrue(SuccessionEngine.plantSapling(level, helper.absolutePos(SOIL.south(4)), Blocks.OAK_SAPLING, false, 3),
                    "meadow away from the path should take a sapling");
        });
    }

    @GameTest(template = PLOT, timeoutTicks = TIMEOUT)
    public static void litGroundIsLeftAlone(GameTestHelper helper) {
        // A faint light source (level 4) stands in for a torch without lighting up neighbouring tests.
        helper.setBlock(SPOT.south(2), Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 4));
        helper.setBlock(SOIL, Blocks.DIRT);
        BlockPos litGrass = SOIL.offset(1, 0, 1);
        BlockPos darkGrass = SOIL.offset(-4, 0, 4);
        afterLightSettles(helper, level -> {
            helper.assertTrue(level.getBrightness(LightLayer.BLOCK, helper.absolutePos(SPOT)) > 0, "spot should be lit");
            helper.assertFalse(SuccessionEngine.spreadGrass(level, helper.absolutePos(SOIL)), "lit dirt must stay as the player left it");
            BiomeFlora flora = BiomeFlora.at(level, helper.absolutePos(litGrass));
            helper.assertFalse(SuccessionEngine.sprout(level, helper.absolutePos(litGrass), flora, RandomSource.create(1)), "lit grass must not sprout");
            helper.assertTrue(SuccessionEngine.sprout(level, helper.absolutePos(darkGrass), flora, RandomSource.create(1)), "unlit grass should sprout");
        });
    }

    // ---- grass -> meadow -> scrub -> woodland ---------------------------------------------

    @GameTest(template = PLOT, timeoutTicks = TIMEOUT)
    public static void bareGrassSproutsGroundCover(GameTestHelper helper) {
        afterLightSettles(helper, level -> {
            BlockPos soil = helper.absolutePos(SOIL);
            helper.assertTrue(SuccessionEngine.sprout(level, soil, BiomeFlora.at(level, soil), RandomSource.create(7)), "bare grass should sprout");
            helper.assertTrue(level.getBlockState(soil.above()).getBlock() instanceof BushBlock, "expected a plant on the grass");
        });
    }

    @GameTest(template = PLOT, timeoutTicks = TIMEOUT)
    public static void nothingWoodyWithoutAMeadow(GameTestHelper helper) {
        helper.setBlock(SPOT.east(), Blocks.SHORT_GRASS);
        afterLightSettles(helper, level -> {
            BlockPos soil = helper.absolutePos(SOIL);
            helper.assertFalse(SuccessionEngine.isMeadowEstablished(level, soil), "bare plot is not a meadow");
            helper.assertFalse(SuccessionEngine.plantSapling(level, soil, Blocks.OAK_SAPLING, false, 3), "no sapling on bare grass");
            helper.assertFalse(SuccessionEngine.plantScrub(level, soil, Blocks.SWEET_BERRY_BUSH), "no shrub on bare grass");
            helper.assertFalse(SuccessionEngine.thicken(level, helper.absolutePos(SOIL.east()), RandomSource.create(1)),
                    "a lone tuft does not grow tall");
            helper.assertBlockPresent(Blocks.AIR, SPOT);
        });
    }

    @GameTest(template = PLOT, timeoutTicks = TIMEOUT)
    public static void saplingTakesHoldInAnEstablishedMeadow(GameTestHelper helper) {
        meadow(helper);
        helper.setBlock(SPOT, Blocks.AIR);
        afterLightSettles(helper, level -> {
            BlockPos soil = helper.absolutePos(SOIL);
            BiomeFlora flora = BiomeFlora.at(level, soil);
            Block sapling = flora.pickTree(RandomSource.create(3), true);
            helper.assertValueEqual(sapling, Blocks.OAK_SAPLING, "plains tree");
            helper.assertTrue(SuccessionEngine.isMeadowEstablished(level, soil), "plot should read as a meadow");
            helper.assertTrue(SuccessionEngine.plantSapling(level, soil, sapling, false, flora.treeSpacing()), "sapling should take hold");
            helper.assertBlockPresent(Blocks.OAK_SAPLING, SPOT);
        });
    }

    @GameTest(template = PLOT, timeoutTicks = TIMEOUT)
    public static void saplingsKeepTheirDistance(GameTestHelper helper) {
        meadow(helper);
        helper.setBlock(SPOT.south(2), Blocks.OAK_LOG);
        afterLightSettles(helper, level -> {
            BlockPos soil = helper.absolutePos(SOIL);
            helper.assertFalse(SuccessionEngine.plantSapling(level, soil, Blocks.OAK_SAPLING, false, 3), "a trunk two blocks away is too close");
            helper.setBlock(SPOT.south(2), Blocks.SHORT_GRASS);
            helper.setBlock(SPOT.south(4), Blocks.OAK_LOG);
            helper.assertTrue(SuccessionEngine.plantSapling(level, soil, Blocks.OAK_SAPLING, false, 3), "a trunk four blocks away leaves room");
        });
    }

    @GameTest(template = PLOT, timeoutTicks = TIMEOUT)
    public static void shrubsKeepTheirDistance(GameTestHelper helper) {
        meadow(helper);
        afterLightSettles(helper, level -> {
            helper.assertTrue(SuccessionEngine.plantScrub(level, helper.absolutePos(SOIL), Blocks.SWEET_BERRY_BUSH), "shrub should take hold in a meadow");
            helper.assertBlockPresent(Blocks.SWEET_BERRY_BUSH, SPOT);
            helper.assertFalse(SuccessionEngine.plantScrub(level, helper.absolutePos(SOIL.east(3)), Blocks.SWEET_BERRY_BUSH),
                    "shrubs don't crowd into a thicket");
        });
    }

    @GameTest(template = PLOT, timeoutTicks = TIMEOUT)
    public static void darkOakComesUpAsFour(GameTestHelper helper) {
        meadow(helper);
        afterLightSettles(helper, level -> {
            helper.assertTrue(SuccessionEngine.plantSapling(level, helper.absolutePos(SOIL), Blocks.DARK_OAK_SAPLING, true, 3), "dark oak should plant");
            int planted = 0;
            for (BlockPos rel : BlockPos.betweenClosed(SPOT.offset(-1, 0, -1), SPOT.offset(1, 0, 1))) {
                if (helper.getBlockState(rel).is(Blocks.DARK_OAK_SAPLING)) {
                    planted++;
                }
            }
            helper.assertValueEqual(planted, 4, "dark oak saplings around the spot");
            helper.assertBlockPresent(Blocks.DARK_OAK_SAPLING, SPOT);
        });
    }

    @GameTest(template = PLOT, timeoutTicks = TIMEOUT)
    public static void darkOakNeedsRoomForFour(GameTestHelper helper) {
        meadow(helper);
        // Every 2x2 containing the spot includes one of its four sides; make those unplantable.
        for (BlockPos side : new BlockPos[] {SOIL.north(), SOIL.south(), SOIL.east(), SOIL.west()}) {
            helper.setBlock(side.above(), Blocks.AIR);
            helper.setBlock(side, Blocks.COARSE_DIRT);
        }
        afterLightSettles(helper, level -> {
            BlockPos soil = helper.absolutePos(SOIL);
            helper.assertFalse(SuccessionEngine.plantSapling(level, soil, Blocks.DARK_OAK_SAPLING, true, 3), "a lone dark oak sapling never grows");
            helper.assertBlockNotPresent(Blocks.DARK_OAK_SAPLING, SPOT);
            helper.assertTrue(SuccessionEngine.plantSapling(level, soil, Blocks.OAK_SAPLING, false, 3), "a single-trunk tree still fits");
        });
    }

    @GameTest(template = PLOT, timeoutTicks = TIMEOUT)
    public static void cherryGroveRegrowsCherry(GameTestHelper helper) {
        setBiome(helper, Biomes.CHERRY_GROVE);
        meadow(helper);
        afterLightSettles(helper, level -> {
            BlockPos soil = helper.absolutePos(SOIL);
            BiomeFlora flora = BiomeFlora.at(level, soil);
            Block sapling = flora.pickTree(RandomSource.create(5), true);
            helper.assertValueEqual(sapling, Blocks.CHERRY_SAPLING, "cherry grove tree");
            helper.assertTrue(SuccessionEngine.plantSapling(level, soil, sapling, false, flora.treeSpacing()), "cherry should take hold");
            helper.assertBlockPresent(Blocks.CHERRY_SAPLING, SPOT);
        });
    }

    @GameTest(template = PLOT, timeoutTicks = TIMEOUT)
    public static void tallGrassStaysScattered(GameTestHelper helper) {
        meadow(helper);
        afterLightSettles(helper, level -> {
            RandomSource random = RandomSource.create(9);
            helper.assertTrue(SuccessionEngine.thicken(level, helper.absolutePos(SOIL), random), "a tuft in a meadow should grow tall");
            helper.assertTrue(helper.getBlockState(SPOT).getBlock() instanceof DoublePlantBlock, "expected tall grass");
            helper.assertFalse(SuccessionEngine.thicken(level, helper.absolutePos(SOIL.east()), random), "not right beside another tall tuft");
        });
    }

    // ---- the whole progression, through tend() ----------------------------------------------

    @GameTest(template = PLOT, timeoutTicks = TIMEOUT)
    public static void clearedForestRegrowsIntoWoodland(GameTestHelper helper) {
        setBiome(helper, Biomes.FOREST);
        clearing(helper);
        afterLightSettles(helper, level -> {
            Census census = regrow(helper, level, Biomes.FOREST, AFTERNOON);
            helper.assertTrue(census.grass() >= 90, "the clearing should green over, grass on " + census.grass() + "/100");
            helper.assertTrue(census.vegetated() >= 60, "a meadow should form, plants on " + census.vegetated() + "/100");
            helper.assertFalse(census.saplings().isEmpty(), "a cleared forest should begin to regrow trees");
            helper.assertTrue(List.of(Blocks.OAK_SAPLING, Blocks.BIRCH_SAPLING).containsAll(census.saplings()),
                    "forest regrows oak and birch, got " + census.saplings());
            helper.assertTrue(!census.homeFlowers().isEmpty() && List.of(Blocks.POPPY, Blocks.DANDELION).containsAll(census.homeFlowers()),
                    "forest flowers come from the forest, got " + census.homeFlowers());
        });
    }

    @GameTest(template = PLOT, timeoutTicks = TIMEOUT)
    public static void clearedPlainsRegrowIntoMeadow(GameTestHelper helper) {
        clearing(helper);
        afterLightSettles(helper, level -> {
            Census census = regrow(helper, level, Biomes.PLAINS, LONG_DAY);
            helper.assertTrue(census.grass() >= 90, "the clearing should green over, grass on " + census.grass() + "/100");
            helper.assertTrue(census.vegetated() >= 60, "a meadow should form, plants on " + census.vegetated() + "/100");
            helper.assertTrue(census.saplings().isEmpty(), "open plains should stay open, got " + census.saplings());
        });
    }

    /** The production path: random columns around a point, found by heightmap, in ticking chunks. */
    @GameTest(template = PLOT, timeoutTicks = TIMEOUT, skyAccess = true)
    public static void samplingFindsTheSurface(GameTestHelper helper) {
        for (BlockPos rel : BlockPos.betweenClosed(SOIL.offset(-3, 0, -3), SOIL.offset(3, 0, 3))) {
            helper.setBlock(rel, Blocks.DIRT);
        }
        afterLightSettles(helper, level -> {
            SuccessionEngine.sampleAround(level, helper.absolutePos(SPOT), 3_000, 4, RandomSource.create(31));
            int grass = 0;
            int plants = 0;
            for (BlockPos rel : BlockPos.betweenClosed(SOIL.offset(-3, 0, -3), SOIL.offset(3, 0, 3))) {
                grass += helper.getBlockState(rel).is(Blocks.GRASS_BLOCK) ? 1 : 0;
                plants += helper.getBlockState(rel.above()).getBlock() instanceof BushBlock ? 1 : 0;
            }
            helper.assertTrue(grass >= 45, "sampled dirt should green over, grass on " + grass + "/49");
            helper.assertTrue(plants >= 20, "sampled grass should sprout, plants on " + plants + "/49");
        });
    }

    // ---- biome-true flora -----------------------------------------------------------------

    @GameTest(template = PLOT)
    public static void biomesGrowTheirOwnTrees(GameTestHelper helper) {
        onlyTree(helper, Biomes.BIRCH_FOREST, Blocks.BIRCH_SAPLING);
        onlyTree(helper, Biomes.CHERRY_GROVE, Blocks.CHERRY_SAPLING);
        onlyTree(helper, Biomes.MANGROVE_SWAMP, Blocks.MANGROVE_PROPAGULE);
        onlyTree(helper, Biomes.TAIGA, Blocks.SPRUCE_SAPLING);
        mainTree(helper, Biomes.FOREST, Blocks.OAK_SAPLING);
        mainTree(helper, Biomes.JUNGLE, Blocks.JUNGLE_SAPLING);
        mainTree(helper, Biomes.SAVANNA, Blocks.ACACIA_SAPLING);
        mainTree(helper, Biomes.DARK_FOREST, Blocks.DARK_OAK_SAPLING);
        for (ResourceKey<Biome> treeless : List.of(Biomes.DESERT, Biomes.BADLANDS, Biomes.MUSHROOM_FIELDS)) {
            BiomeFlora flora = flora(helper, treeless);
            helper.assertTrue(flora.trees().isEmpty() && flora.woodland() == 0, treeless.location() + " should grow no trees");
        }

        BiomeFlora forest = flora(helper, Biomes.FOREST);
        BiomeFlora plains = flora(helper, Biomes.PLAINS);
        BiomeFlora savanna = flora(helper, Biomes.SAVANNA);
        helper.assertTrue(forest.woodland() == 1.0, "forest is fully wooded, was " + forest.woodland());
        helper.assertTrue(plains.woodland() < 0.05, "plains stay open, woodland was " + plains.woodland());
        helper.assertTrue(flora(helper, Biomes.MEADOW).woodland() < 0.05, "meadows stay meadows");
        helper.assertTrue(savanna.treeSpacing() > forest.treeSpacing(), "savanna trees stand further apart than forest trees");
        helper.assertTrue(flora(helper, Biomes.OLD_GROWTH_SPRUCE_TAIGA).pairedShare(Blocks.SPRUCE_SAPLING) > 0,
                "old-growth taiga regrows some giant (2x2) spruces");
        for (ResourceKey<Biome> key : List.of(Biomes.PLAINS, Biomes.FOREST, Biomes.SAVANNA, Biomes.DARK_FOREST, Biomes.JUNGLE)) {
            BiomeFlora f = flora(helper, key);
            LOGGER.info("Succession flora {}: {} trees/chunk, spacing {}, trees {}",
                    key.location(), String.format("%.2f", f.treesPerChunk()), f.treeSpacing(), f.trees());
        }
        helper.succeed();
    }

    @GameTest(template = PLOT)
    public static void biomesGrowTheirOwnUndergrowth(GameTestHelper helper) {
        RandomSource random = RandomSource.create(11);
        helper.assertTrue(flora(helper, Biomes.PLAINS).hasFlowers(), "plains have flowers");
        helper.assertTrue(flora(helper, Biomes.CHERRY_GROVE).hasFlowers(), "cherry groves have pink petals");
        helper.assertFalse(flora(helper, Biomes.MUSHROOM_FIELDS).hasFlowers(), "mushroom fields have no flowers");
        helper.assertValueEqual(flora(helper, Biomes.TAIGA).pickScrub(random), Blocks.SWEET_BERRY_BUSH, "taiga shrub");
        helper.assertValueEqual(flora(helper, Biomes.DESERT).pickScrub(random), Blocks.DEAD_BUSH, "desert shrub");
        helper.assertFalse(flora(helper, Biomes.PLAINS).hasScrub(), "plains have no shrubs");
        helper.assertTrue(flora(helper, Biomes.TAIGA).fernShare() > 0.5, "taiga ground cover is mostly fern");
        double jungleFerns = flora(helper, Biomes.JUNGLE).fernShare();
        helper.assertTrue(jungleFerns > 0 && jungleFerns < 0.5, "jungle has some ferns, was " + jungleFerns);
        helper.assertValueEqual(flora(helper, Biomes.PLAINS).fernShare(), 0.0, "plains fern share");
        helper.succeed();
    }

    @GameTest(template = PLOT)
    public static void saplingsMatchTheirTrees(GameTestHelper helper) {
        helper.assertValueEqual(Saplings.forTree(Blocks.BIRCH_LOG, Blocks.BIRCH_LEAVES), Blocks.BIRCH_SAPLING, "birch");
        helper.assertValueEqual(Saplings.forTree(Blocks.MANGROVE_LOG, Blocks.MANGROVE_LEAVES), Blocks.MANGROVE_PROPAGULE, "mangrove");
        helper.assertValueEqual(Saplings.forTree(Blocks.JUNGLE_LOG, Blocks.OAK_LEAVES), Blocks.JUNGLE_SAPLING, "jungle bush");
        helper.assertValueEqual(Saplings.forTree(Blocks.OAK_LOG, Blocks.FLOWERING_AZALEA_LEAVES), Blocks.FLOWERING_AZALEA, "azalea tree");
        helper.assertValueEqual(Saplings.forLeaves(Blocks.CHERRY_LEAVES), Blocks.CHERRY_SAPLING, "cherry canopy");
        helper.assertTrue(Saplings.forTree(Blocks.STRIPPED_OAK_LOG, null) == null, "stripped logs are not trees");
        helper.assertTrue(Saplings.forTree(Blocks.CRIMSON_STEM, null) == null, "nether stems have no sapling");
        helper.assertTrue(Saplings.needsFour(Blocks.DARK_OAK_SAPLING) && !Saplings.needsFour(Blocks.SPRUCE_SAPLING), "only dark oak needs four");
        helper.succeed();
    }

    // ---- felled trees grow back -----------------------------------------------------------

    @GameTest(template = PLOT, timeoutTicks = TIMEOUT)
    public static void felledTreeGrowsBack(GameTestHelper helper) {
        BlockPos base = SPOT;
        tree(helper, base, false);
        afterLightSettles(helper, level -> {
            BlockPos abs = helper.absolutePos(base);
            TreeReplanter.onLogBroken(level, abs, Blocks.OAK_LOG.defaultBlockState());
            ReplantSchedule.Pending pending = ReplantSchedule.get(level).at(abs).orElse(null);
            helper.assertTrue(pending != null && pending.sapling() == Blocks.OAK_SAPLING, "felling should schedule an oak");
            helper.setBlock(base, Blocks.AIR); // the break itself
            helper.assertValueEqual(TreeReplanter.replantDue(level, pending.due() - 1), 0, "replants before the delay");
            helper.assertBlockPresent(Blocks.AIR, base);
            helper.assertValueEqual(TreeReplanter.replantDue(level, pending.due()), 1, "replants once due");
            helper.assertBlockPresent(Blocks.OAK_SAPLING, base);
        });
    }

    @GameTest(template = PLOT, timeoutTicks = TIMEOUT)
    public static void treeFelledFromTheTopGrowsBack(GameTestHelper helper) {
        BlockPos base = SPOT;
        tree(helper, base, false);
        for (int y = 1; y < 4; y++) {
            helper.setBlock(base.above(y), Blocks.AIR); // the trunk taken down to a stump; the crown is left to decay
        }
        afterLightSettles(helper, level -> {
            BlockPos abs = helper.absolutePos(base);
            TreeReplanter.onLogBroken(level, abs, Blocks.OAK_LOG.defaultBlockState());
            helper.assertTrue(ReplantSchedule.get(level).at(abs).isPresent(), "the stump under a severed crown is a felled tree");
        });
    }

    @GameTest(template = PLOT, timeoutTicks = TIMEOUT)
    public static void builtLogsAreNotReplanted(GameTestHelper helper) {
        BlockPos tree = SPOT;
        BlockPos wall = SPOT.east(3);     // an oak log wall beside the tree, not touching its leaves
        BlockPos post = SPOT.south(2);    // a stripped-oak porch post reaching into its crown
        BlockPos fake = SPOT.offset(-4, 0, 4);
        tree(helper, tree, false);
        column(helper, wall, Blocks.OAK_LOG);
        column(helper, post, Blocks.STRIPPED_OAK_LOG);
        tree(helper, fake, true); // a tree's shape, but every leaf placed by a player
        afterLightSettles(helper, level -> {
            TreeReplanter.onLogBroken(level, helper.absolutePos(wall), Blocks.OAK_LOG.defaultBlockState());
            TreeReplanter.onLogBroken(level, helper.absolutePos(post), Blocks.STRIPPED_OAK_LOG.defaultBlockState());
            TreeReplanter.onLogBroken(level, helper.absolutePos(fake), Blocks.OAK_LOG.defaultBlockState());
            ReplantSchedule schedule = ReplantSchedule.get(level);
            helper.assertTrue(schedule.at(helper.absolutePos(wall)).isEmpty(), "a log wall beside a tree is not that tree");
            helper.assertTrue(schedule.at(helper.absolutePos(post)).isEmpty(), "a stripped post is not a tree, even in a crown");
            helper.assertTrue(schedule.at(helper.absolutePos(fake)).isEmpty(), "player-placed leaves don't make a tree");
            TreeReplanter.onLogBroken(level, helper.absolutePos(tree), Blocks.OAK_LOG.defaultBlockState());
            helper.assertTrue(schedule.at(helper.absolutePos(tree)).isPresent(), "the real tree beside them still counts");
        });
    }

    @GameTest(template = PLOT, timeoutTicks = TIMEOUT)
    public static void treeFelledWholeGrowsBack(GameTestHelper helper) {
        // Tree-felling mods report only the log the player hit, then take the whole tree.
        BlockPos base = SPOT;
        tree(helper, base, false);
        afterLightSettles(helper, level -> {
            TreeReplanter.onLogBroken(level, helper.absolutePos(base.above()), Blocks.OAK_LOG.defaultBlockState());
            ReplantSchedule.Pending pending = ReplantSchedule.get(level).at(helper.absolutePos(base)).orElse(null);
            helper.assertTrue(pending != null, "felling from a higher log should schedule a sapling at the stump");
            for (int y = 0; y < 4; y++) {
                helper.setBlock(base.above(y), Blocks.AIR);
            }
            helper.setBlock(base, Blocks.SNOW); // and snow settles on the stump before the sapling is due
            helper.assertValueEqual(TreeReplanter.replantDue(level, pending.due()), 1, "replants");
            helper.assertBlockPresent(Blocks.OAK_SAPLING, base);
        });
    }

    @GameTest(template = PLOT, timeoutTicks = TIMEOUT)
    public static void giantSpruceGrowsBackAsAGiant(GameTestHelper helper) {
        List<BlockPos> bases = bigTree(helper, Blocks.SPRUCE_LOG, Blocks.SPRUCE_LEAVES);
        afterLightSettles(helper, level -> {
            TreeReplanter.onLogBroken(level, helper.absolutePos(bases.get(3)), Blocks.SPRUCE_LOG.defaultBlockState());
            long due = ReplantSchedule.get(level).at(helper.absolutePos(bases.get(3))).orElseThrow().due();
            for (BlockPos base : bases) {
                helper.setBlock(base, Blocks.AIR);
            }
            TreeReplanter.replantDue(level, due);
            for (BlockPos base : bases) {
                helper.assertBlockPresent(Blocks.SPRUCE_SAPLING, base);
            }
        });
    }

    @GameTest(template = PLOT, timeoutTicks = TIMEOUT)
    public static void darkOakGrowsBackAsFour(GameTestHelper helper) {
        List<BlockPos> bases = bigTree(helper, Blocks.DARK_OAK_LOG, Blocks.DARK_OAK_LEAVES);
        afterLightSettles(helper, level -> {
            for (BlockPos base : bases) {
                TreeReplanter.onLogBroken(level, helper.absolutePos(base), Blocks.DARK_OAK_LOG.defaultBlockState());
                helper.setBlock(base, Blocks.AIR);
            }
            long due = ReplantSchedule.get(level).at(helper.absolutePos(bases.get(0))).orElseThrow().due();
            TreeReplanter.replantDue(level, due);
            for (BlockPos base : bases) {
                helper.assertBlockPresent(Blocks.DARK_OAK_SAPLING, base);
            }
        });
    }

    @GameTest(template = PLOT, timeoutTicks = TIMEOUT)
    public static void darkOakNeverComesBackAlone(GameTestHelper helper) {
        List<BlockPos> bases = bigTree(helper, Blocks.DARK_OAK_LOG, Blocks.DARK_OAK_LEAVES);
        afterLightSettles(helper, level -> {
            BlockPos felled = bases.get(0);
            TreeReplanter.onLogBroken(level, helper.absolutePos(felled), Blocks.DARK_OAK_LOG.defaultBlockState());
            helper.setBlock(felled, Blocks.AIR); // one of the four trunk logs taken, the other three left standing
            long due = ReplantSchedule.get(level).at(helper.absolutePos(felled)).orElseThrow().due();
            helper.assertValueEqual(TreeReplanter.replantDue(level, due), 0, "replants");
            // Not on the stump, and not as a square squeezed in beside the standing trunk either.
            for (BlockPos rel : BlockPos.betweenClosed(SPOT.offset(-1, 0, -1), SPOT.offset(2, 0, 2))) {
                helper.assertBlockNotPresent(Blocks.DARK_OAK_SAPLING, rel);
            }
        });
    }

    @GameTest(template = PLOT, timeoutTicks = TIMEOUT)
    public static void replantingRespectsWhatWasBuilt(GameTestHelper helper) {
        BlockPos base = SPOT;
        tree(helper, base, false);
        afterLightSettles(helper, level -> {
            BlockPos abs = helper.absolutePos(base);
            TreeReplanter.onLogBroken(level, abs, Blocks.OAK_LOG.defaultBlockState());
            ReplantSchedule schedule = ReplantSchedule.get(level);
            long due = schedule.at(abs).orElseThrow().due();
            helper.setBlock(base, Blocks.COBBLESTONE); // the player builds on the stump
            helper.assertValueEqual(TreeReplanter.replantDue(level, due), 0, "replants onto a built block");
            helper.assertBlockPresent(Blocks.COBBLESTONE, base);
            helper.assertTrue(schedule.at(abs).isEmpty(), "a spent replant is forgotten");
        });
    }

    @GameTest(template = PLOT)
    public static void replantScheduleIsBoundedAndSaved(GameTestHelper helper) {
        HolderLookup.Provider registries = helper.getLevel().registryAccess();
        ReplantSchedule schedule = new ReplantSchedule();
        int extra = 5;
        for (int i = 0; i < ReplantSchedule.CAPACITY + extra; i++) {
            schedule.schedule(new BlockPos(i, 64, 0), Blocks.BIRCH_SAPLING, 1000L + i);
        }
        helper.assertValueEqual(schedule.size(), ReplantSchedule.CAPACITY, "schedule size");
        helper.assertTrue(schedule.at(new BlockPos(extra - 1, 64, 0)).isEmpty(), "oldest entries give way");
        helper.assertTrue(schedule.at(new BlockPos(extra, 64, 0)).isPresent(), "newer entries stay");

        CompoundTag saved = schedule.save(new CompoundTag(), registries);
        CompoundTag unknown = new CompoundTag();
        unknown.putLong("pos", new BlockPos(0, 0, 9).asLong());
        unknown.putString("sapling", "removedmod:ghost_sapling");
        unknown.putLong("due", 5L);
        ((ListTag) saved.get("pending")).add(unknown);

        ReplantSchedule loaded = ReplantSchedule.load(saved, registries);
        helper.assertValueEqual(loaded.size(), ReplantSchedule.CAPACITY, "reloaded size (unknown sapling dropped)");
        BlockPos last = new BlockPos(ReplantSchedule.CAPACITY + extra - 1, 64, 0);
        helper.assertValueEqual(loaded.at(last).orElseThrow(), schedule.at(last).orElseThrow(), "reloaded entry");
        helper.succeed();
    }

    // ---- helpers ----------------------------------------------------------------------------

    private static void clearing(GameTestHelper helper) {
        for (int x = CLEARING_MIN; x < CLEARING_MIN + CLEARING_SIZE; x++) {
            for (int z = CLEARING_MIN; z < CLEARING_MIN + CLEARING_SIZE; z++) {
                helper.setBlock(new BlockPos(x, 1, z), Blocks.DIRT);
            }
        }
    }

    /**
     * Runs tend() on random columns of the clearing, as the sampler would, then counts what grew.
     * Biome lookups blend neighbouring cells, so columns near the plot's edge may still read as
     * the surrounding plains; flowers are only judged where the biome is {@code home}.
     */
    private static Census regrow(GameTestHelper helper, ServerLevel level, ResourceKey<Biome> home, int steps) {
        RandomSource random = RandomSource.create(2024);
        for (int i = 0; i < steps; i++) {
            BlockPos rel = new BlockPos(CLEARING_MIN + random.nextInt(CLEARING_SIZE), 1, CLEARING_MIN + random.nextInt(CLEARING_SIZE));
            SuccessionEngine.tend(level, helper.absolutePos(rel), random);
        }
        int grass = 0;
        int vegetated = 0;
        List<Block> saplings = new ArrayList<>();
        Set<Block> flowers = new HashSet<>();
        for (int x = CLEARING_MIN; x < CLEARING_MIN + CLEARING_SIZE; x++) {
            for (int z = CLEARING_MIN; z < CLEARING_MIN + CLEARING_SIZE; z++) {
                if (helper.getBlockState(new BlockPos(x, 1, z)).is(Blocks.GRASS_BLOCK)) {
                    grass++;
                }
                BlockState plant = helper.getBlockState(new BlockPos(x, 2, z));
                if (plant.getBlock() instanceof BushBlock) {
                    vegetated++;
                }
                if (plant.is(BlockTags.SAPLINGS)) {
                    saplings.add(plant.getBlock());
                } else if (plant.is(BlockTags.SMALL_FLOWERS) && level.getBiome(helper.absolutePos(new BlockPos(x, 1, z))).is(home)) {
                    flowers.add(plant.getBlock());
                }
            }
        }
        LOGGER.info("Succession regrowth in {} after {} steps: grass {}/100, plants {}/100, saplings {}, flowers {}",
                home.location(), steps, grass, vegetated, saplings, flowers);
        return new Census(grass, vegetated, saplings, flowers);
    }

    /** Runs {@code check} at noon, once the light engine has caught up with the test's building. */
    private static void afterLightSettles(GameTestHelper helper, Consumer<ServerLevel> check) {
        helper.setDayTime(NOON);
        helper.runAfterDelay(SETTLE, () -> {
            ServerLevel level = helper.getLevel();
            // The framework marks each running test with a beacon below its north-west corner,
            // and block light means "claimed"; tests work around the centre, out of its reach.
            helper.assertValueEqual(level.getBrightness(LightLayer.BLOCK, helper.absolutePos(SPOT.offset(-2, 0, -2))), 0,
                    "stray block light near the plot centre");
            check.accept(level);
            helper.succeed();
        });
    }

    /** Short grass on every floor block: an established meadow across the plot. */
    private static void meadow(GameTestHelper helper) {
        for (int x = 0; x < SIZE; x++) {
            for (int z = 0; z < SIZE; z++) {
                helper.setBlock(new BlockPos(x, 2, z), Blocks.SHORT_GRASS);
            }
        }
    }

    /** A small oak on dirt with its trunk base at {@code base}, as worldgen or a sapling would grow it. */
    private static void tree(GameTestHelper helper, BlockPos base, boolean playerPlacedLeaves) {
        column(helper, base, Blocks.OAK_LOG);
        for (BlockPos pos : BlockPos.betweenClosed(base.offset(-1, 3, -1), base.offset(1, 4, 1))) {
            if (!helper.getBlockState(pos).is(Blocks.OAK_LOG)) {
                helper.setBlock(pos, Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, playerPlacedLeaves));
            }
        }
    }

    /** A tree with a 2x2 trunk on dirt at the plot centre; returns the four bottom logs, north-west first. */
    private static List<BlockPos> bigTree(GameTestHelper helper, Block log, Block leaves) {
        List<BlockPos> bases = List.of(SPOT, SPOT.east(), SPOT.south(), SPOT.south().east());
        for (BlockPos base : bases) {
            column(helper, base, log);
        }
        for (BlockPos pos : BlockPos.betweenClosed(SPOT.offset(-1, 3, -1), SPOT.offset(2, 4, 2))) {
            if (!helper.getBlockState(pos).is(log)) {
                helper.setBlock(pos, leaves);
            }
        }
        return bases;
    }

    /** Four logs standing on dirt, from {@code base} up. */
    private static void column(GameTestHelper helper, BlockPos base, Block log) {
        helper.setBlock(base.below(), Blocks.DIRT);
        for (int y = 0; y < 4; y++) {
            helper.setBlock(base.above(y), log);
        }
    }

    private static void tendRepeatedly(ServerLevel level, BlockPos soil, int times) {
        RandomSource random = RandomSource.create(soil.asLong());
        for (int i = 0; i < times; i++) {
            SuccessionEngine.tend(level, soil, random);
        }
    }

    private static BiomeFlora flora(GameTestHelper helper, ResourceKey<Biome> key) {
        return BiomeFlora.of(biome(helper, key));
    }

    private static Holder<Biome> biome(GameTestHelper helper, ResourceKey<Biome> key) {
        return helper.getLevel().registryAccess().registryOrThrow(Registries.BIOME).getHolderOrThrow(key);
    }

    /**
     * Like {@link GameTestHelper#setBiome}, but reaching below the floor as well: a block's biome
     * is blended from the 4x4x4 cells around it, including the one beneath the floor.
     */
    private static void setBiome(GameTestHelper helper, ResourceKey<Biome> key) {
        AABB bounds = helper.getBounds();
        BlockPos from = BlockPos.containing(bounds.minX, bounds.minY - 8, bounds.minZ);
        BlockPos to = BlockPos.containing(bounds.maxX, bounds.maxY, bounds.maxZ);
        if (FillBiomeCommand.fill(helper.getLevel(), from, to, biome(helper, key)).right().isPresent()) {
            helper.fail("could not set the test's biome to " + key.location());
        }
    }

    private static void onlyTree(GameTestHelper helper, ResourceKey<Biome> biome, Block sapling) {
        BiomeFlora flora = flora(helper, biome);
        helper.assertTrue(flora.trees().size() == 1 && flora.grows(sapling),
                biome.location() + " should grow only " + sapling + ", grows " + flora.trees());
    }

    private static void mainTree(GameTestHelper helper, ResourceKey<Biome> biome, Block sapling) {
        BiomeFlora.Tree main = flora(helper, biome).trees().stream()
                .max(Comparator.comparingDouble(BiomeFlora.Tree::weight)).orElse(null);
        helper.assertTrue(main != null && main.sapling() == sapling,
                biome.location() + " should mostly grow " + sapling + ", grows " + flora(helper, biome).trees());
    }
}

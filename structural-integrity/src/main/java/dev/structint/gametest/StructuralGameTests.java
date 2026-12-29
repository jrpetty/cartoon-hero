package dev.structint.gametest;

import dev.structint.StructuralIntegrityMod;
import dev.structint.core.StructuralEngine;
import dev.structint.registry.ModBlocks;
import dev.structint.world.LevelGridAccess;
import dev.structint.world.StructuralData;
import dev.structint.world.StructuralManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Arrays;

/**
 * The structural rules exercised in a real server world: every rule in the README and every way
 * a support can disappear, checked against actual block placement, ticking, falling-block
 * entities and drops rather than an in-memory model.
 *
 * <p>Run with {@code gradle runGameTestServer}. Only registered in a development game-test run
 * ({@code neoforge.gameTestServer}); in a normal game this class is never loaded.
 *
 * <p>Coordinates are relative to the test arena. Its floor is open air over stone two blocks
 * down, and barriers ring its edges, so each test lays its own natural ground (plain
 * {@code setBlock}, never marked as a player's — an anchor) and builds well inside the walls.
 * {@link #build} places a block <em>as a player would</em>: set, then reported to the manager,
 * exactly what the place event does in play.
 */
@GameTestHolder(StructuralIntegrityMod.MODID)
@PrefixGameTestTemplate(false)
public final class StructuralGameTests {

    private static final String ARENA = "arena";
    /** One check (next tick) + the creak window (15) + the fall and landing, with margin. */
    private static final int SETTLE = 80;
    private static final int Z = 7;

    // --------------------------------------------------------------------------- span rules

    @GameTest(template = ARENA, timeoutTicks = 200)
    public static void woodCantileversExactlyFour(GameTestHelper h) {
        pillar(h, 2, 4, Blocks.OAK_PLANKS);
        beam(h, 3, 9, 4, Blocks.OAK_PLANKS);
        h.runAtTickTime(SETTLE, () -> {
            for (int x = 3; x <= 6; x++) h.assertBlockPresent(Blocks.OAK_PLANKS, x, 4, Z);
            for (int x = 7; x <= 9; x++) gone(h, x, 4);
            h.succeed();
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 200)
    public static void stoneCantileversExactlySeven(GameTestHelper h) {
        pillar(h, 2, 4, Blocks.COBBLESTONE);
        beam(h, 3, 12, 4, Blocks.COBBLESTONE);
        h.runAtTickTime(SETTLE, () -> {
            for (int x = 3; x <= 9; x++) h.assertBlockPresent(Blocks.COBBLESTONE, x, 4, Z);
            for (int x = 10; x <= 12; x++) gone(h, x, 4);
            h.succeed();
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 200)
    public static void woodenSlabsUseTheWoodSpan(GameTestHelper h) {
        pillar(h, 2, 4, Blocks.OAK_PLANKS);
        beam(h, 3, 8, 4, Blocks.OAK_SLAB);
        h.runAtTickTime(SETTLE, () -> {
            for (int x = 3; x <= 6; x++) h.assertBlockPresent(Blocks.OAK_SLAB, x, 4, Z);
            for (int x = 7; x <= 8; x++) gone(h, x, 4);
            h.succeed();
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 200)
    public static void tallPillarStands(GameTestHelper h) {
        pillar(h, 7, 10, Blocks.COBBLESTONE);
        h.runAtTickTime(SETTLE, () -> {
            for (int y = 2; y <= 10; y++) h.assertBlockPresent(Blocks.COBBLESTONE, 7, y, Z);
            h.succeed();
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 200)
    public static void floatingPlayerBlockFalls(GameTestHelper h) {
        build(h, 7, 7, Z, Blocks.OAK_PLANKS);
        h.runAtTickTime(SETTLE, () -> {
            gone(h, 7, 7);
            h.succeed();
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 200)
    public static void naturalTerrainNeverFalls(GameTestHelper h) {
        h.setBlock(7, 7, Z, Blocks.STONE); // never reported as a player's: natural, always stable
        h.runAtTickTime(SETTLE, () -> {
            h.assertBlockPresent(Blocks.STONE, 7, 7, Z);
            h.succeed();
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 200)
    public static void stepUpDoesNotRefreshTheSpan(GameTestHelper h) {
        pillar(h, 2, 4, Blocks.OAK_PLANKS);
        beam(h, 3, 6, 4, Blocks.OAK_PLANKS);  // x=6 is the tip, reach 0
        build(h, 6, 5, Z, Blocks.OAK_PLANKS); // step up off the tip...
        beam(h, 7, 9, 5, Blocks.OAK_PLANKS);  // ...and try to keep going
        h.runAtTickTime(SETTLE, () -> {
            for (int x = 3; x <= 6; x++) h.assertBlockPresent(Blocks.OAK_PLANKS, x, 4, Z);
            h.assertBlockPresent(Blocks.OAK_PLANKS, 6, 5, Z);
            for (int x = 7; x <= 9; x++) gone(h, x, 5);
            h.succeed();
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 200)
    public static void foundationAnchorHoldsInMidAir(GameTestHelper h) {
        build(h, 3, 7, Z, ModBlocks.FOUNDATION_ANCHOR.get());
        beam(h, 4, 9, 7, Blocks.OAK_PLANKS);
        h.runAtTickTime(SETTLE, () -> {
            h.assertBlockPresent(ModBlocks.FOUNDATION_ANCHOR.get(), 3, 7, Z);
            for (int x = 4; x <= 7; x++) h.assertBlockPresent(Blocks.OAK_PLANKS, x, 7, Z);
            for (int x = 8; x <= 9; x++) gone(h, x, 7);
            h.succeed();
        });
    }

    // ---------------------------------------------------------------- redundancy, locality

    @GameTest(template = ARENA, timeoutTicks = 300)
    public static void roofSurvivesLosingOneWall(GameTestHelper h) {
        pillar(h, 2, 5, Blocks.COBBLESTONE);
        pillar(h, 12, 5, Blocks.COBBLESTONE);
        beam(h, 3, 11, 5, Blocks.COBBLESTONE);
        h.runAtTickTime(SETTLE, () -> {
            for (int x = 2; x <= 12; x++) h.assertBlockPresent(Blocks.COBBLESTONE, x, 5, Z);
            h.setBlock(12, 2, Z, Blocks.AIR); // knock out the foot of the right wall
        });
        h.runAtTickTime(SETTLE * 2, () -> {
            // The left wall still reaches 7: the near part of the roof stands...
            for (int x = 2; x <= 9; x++) h.assertBlockPresent(Blocks.COBBLESTONE, x, 5, Z);
            // ...only the part it cannot reach comes down.
            for (int x = 10; x <= 12; x++) gone(h, x, 5);
            h.succeed();
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 200)
    public static void proppingUpADoomedBlockSavesIt(GameTestHelper h) {
        pillar(h, 2, 4, Blocks.OAK_PLANKS);
        beam(h, 3, 7, 4, Blocks.OAK_PLANKS); // x=7 is one past the span: doomed, creaking
        h.runAtTickTime(5, () -> {
            // Inside the warning window, put a post under it.
            h.setBlock(7, 1, Z, Blocks.STONE);
            build(h, 7, 2, Z, Blocks.OAK_PLANKS);
            build(h, 7, 3, Z, Blocks.OAK_PLANKS);
        });
        h.runAtTickTime(SETTLE, () -> {
            h.assertBlockPresent(Blocks.OAK_PLANKS, 7, 4, Z);
            h.succeed();
        });
    }

    // ------------------------------------------------- supports lost without a player break

    @GameTest(template = ARENA, timeoutTicks = 300)
    public static void waterWashingOutTheGroundBringsItDown(GameTestHelper h) {
        h.setBlock(7, 1, Z, Blocks.STONE);
        h.setBlock(7, 2, Z, Blocks.DIRT); // natural ground the pillar stands on
        for (int y = 3; y <= 5; y++) build(h, 7, y, Z, Blocks.OAK_PLANKS);
        h.runAtTickTime(20, () -> h.setBlock(7, 2, Z, Blocks.WATER));
        h.runAtTickTime(20 + SETTLE, () -> {
            h.assertBlockPresent(Blocks.OAK_PLANKS, 7, 2, Z); // the pillar dropped into the hole
            gone(h, 7, 5);
            h.succeed();
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 300)
    public static void fireBurningASupportBringsItDown(GameTestHelper h) {
        pillar(h, 7, 5, Blocks.OAK_PLANKS);
        h.runAtTickTime(20, () -> h.setBlock(7, 2, Z, Blocks.FIRE)); // the foot catches fire
        h.runAtTickTime(20 + SETTLE, () -> {
            gone(h, 7, 5);
            h.succeed();
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 300)
    public static void pistonCarriesOwnershipBothWays(GameTestHelper h) {
        for (int x = 3; x <= 6; x++) h.setBlock(x, 1, Z, Blocks.STONE);
        h.setBlock(3, 2, Z, Blocks.STICKY_PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.EAST));
        build(h, 4, 2, Z, Blocks.OAK_PLANKS);
        h.runAtTickTime(5, () -> h.setBlock(2, 2, Z, Blocks.REDSTONE_BLOCK)); // push
        h.runAtTickTime(30, () -> {
            h.assertBlockPresent(Blocks.OAK_PLANKS, 5, 2, Z);
            h.assertTrue(managed(h, 5, 2), "pushed block is still the player's at its new spot");
            h.assertFalse(managed(h, 4, 2), "no ownership left behind where it was");
            h.setBlock(2, 2, Z, Blocks.AIR); // retract: the sticky piston pulls it back
        });
        h.runAtTickTime(60, () -> {
            h.assertBlockPresent(Blocks.OAK_PLANKS, 4, 2, Z);
            h.assertTrue(managed(h, 4, 2), "pulled block is the player's again where it landed");
            h.assertFalse(managed(h, 5, 2), "no ownership left behind after the pull");
            h.succeed();
        });
    }

    // ---------------------------------------------------------------------- snow, impacts

    @GameTest(template = ARENA, timeoutTicks = 300)
    public static void snowLoadShedsTheTail(GameTestHelper h) {
        pillar(h, 2, 4, Blocks.OAK_PLANKS);
        beam(h, 3, 6, 4, Blocks.OAK_PLANKS); // exactly the wood span: stands while bare
        BlockState deepSnow = Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, 8);
        h.runAtTickTime(SETTLE, () -> {
            for (int x = 3; x <= 6; x++) h.assertBlockPresent(Blocks.OAK_PLANKS, x, 4, Z);
            for (int x = 3; x <= 6; x++) h.setBlock(x, 5, Z, deepSnow); // a heavy snowfall
        });
        h.runAtTickTime(SETTLE * 2, () -> {
            // Full snow takes wood from span 4 to 2.
            for (int x = 3; x <= 4; x++) h.assertBlockPresent(Blocks.OAK_PLANKS, x, 4, Z);
            for (int x = 5; x <= 6; x++) gone(h, x, 4);
            h.succeed();
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 200)
    public static void collapsingBlocksHurtWhatTheyLandOn(GameTestHelper h) {
        h.setBlock(7, 1, Z, Blocks.STONE);
        Pig pig = h.spawnWithNoFreeWill(EntityType.PIG, 7, 2, Z);
        build(h, 7, 6, Z, Blocks.COBBLESTONE); // unsupported stone, four blocks up
        h.succeedWhen(() -> {
            DamageSource last = pig.getLastDamageSource();
            h.assertTrue(last != null && last.is(DamageTypes.FALLING_BLOCK),
                    "the falling stone hit the pig");
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 200)
    public static void collapsingChestKeepsItsContents(GameTestHelper h) {
        pillar(h, 2, 4, Blocks.OAK_PLANKS);
        beam(h, 3, 6, 4, Blocks.OAK_PLANKS);
        build(h, 7, 4, Z, Blocks.CHEST); // one past the span
        ChestBlockEntity chest = h.getBlockEntity(new BlockPos(7, 4, Z));
        chest.setItem(0, new ItemStack(Items.DIAMOND, 3));
        for (int x = 4; x <= 10; x++) {
            for (int z = Z - 3; z <= Z + 3; z++) h.setBlock(x, 1, z, Blocks.STONE); // catch the drops
        }
        h.runAtTickTime(SETTLE, () -> {
            gone(h, 7, 4);
            h.assertItemEntityPresent(Items.CHEST);
            h.assertItemEntityPresent(Items.DIAMOND); // dropped, never voided
            h.succeed();
        });
    }

    // ------------------------------------------------------------------------ large builds

    /**
     * A 40×10×40 solid building — 16,000 player blocks in one connected structure, all placed in
     * a single tick — must be evaluated (not waved through as too big), stand, and settle within
     * the tick budget. Also logs the real in-game cost of a full check of it.
     */
    @GameTest(template = "arena_large", timeoutTicks = 200)
    public static void largeBuildingIsCheckedAndStands(GameTestHelper h) {
        for (int x = 4; x < 44; x++) {
            for (int z = 4; z < 44; z++) {
                h.setBlock(x, 1, z, Blocks.STONE);
                for (int y = 2; y < 12; y++) {
                    build(h, x, y, z, Blocks.STONE_BRICKS);
                }
            }
        }
        h.runAtTickTime(40, () -> {
            h.assertBlockPresent(Blocks.STONE_BRICKS, 24, 11, 24);
            long origin = h.absolutePos(new BlockPos(24, 11, 24)).asLong();
            // Each check starts from a fresh view of the world (nothing cached), as in play.
            // Warm up first so the timing reflects a running server, not a cold JIT.
            int region = 0;
            for (int i = 0; i < 60; i++) {
                StructuralEngine.Evaluation ev = new StructuralEngine(
                        new LevelGridAccess(h.getLevel()), 64, 1_000_000).evaluate(origin);
                region = ev.visited.size();
                h.assertTrue(ev.unsupported.isEmpty(), "a solid building on the ground is fully supported");
            }
            long[] samples = new long[25];
            for (int i = 0; i < samples.length; i++) {
                StructuralEngine engine = new StructuralEngine(new LevelGridAccess(h.getLevel()), 64, 1_000_000);
                long t0 = System.nanoTime();
                engine.evaluate(origin);
                samples[i] = System.nanoTime() - t0;
            }
            Arrays.sort(samples);
            StructuralIntegrityMod.LOGGER.info("structint gametest: full check of a {}-block building took {} ms (median of {}, after warm-up)",
                    region, String.format("%.2f", samples[samples.length / 2] / 1e6), samples.length);
            h.assertTrue(region == 16_000, "the whole building was one evaluated structure, got " + region);
            h.succeed();
        });
    }

    // ----------------------------------------------------------------------------- helpers

    /** Natural ground at y=1 and a player-built column from y=2 up to {@code top}. */
    private static void pillar(GameTestHelper h, int x, int top, Block block) {
        h.setBlock(x, 1, Z, Blocks.STONE);
        for (int y = 2; y <= top; y++) build(h, x, y, Z, block);
    }

    private static void beam(GameTestHelper h, int fromX, int toX, int y, Block block) {
        for (int x = fromX; x <= toX; x++) build(h, x, y, Z, block);
    }

    private static void build(GameTestHelper h, int x, int y, int z, Block block) {
        BlockState state = block.defaultBlockState();
        h.setBlock(x, y, z, state);
        StructuralManager.onBlockPlaced(h.getLevel(), h.absolutePos(new BlockPos(x, y, z)), state);
    }

    private static void gone(GameTestHelper h, int x, int y) {
        h.assertBlockPresent(Blocks.AIR, x, y, Z);
    }

    private static boolean managed(GameTestHelper h, int x, int y) {
        return StructuralData.isManaged(h.getLevel(), h.absolutePos(new BlockPos(x, y, Z)));
    }

    private StructuralGameTests() {
    }
}

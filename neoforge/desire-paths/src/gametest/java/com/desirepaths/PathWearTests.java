package com.desirepaths;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.desirepaths.TrailMarks.Mark;

/**
 * In-world proof of the mod's behaviour, run by {@code ./gradlew runGameTestServer}.
 *
 * <p>Each test drives its own {@link PathWear} with the default rules, so the
 * verdicts don't depend on the test server's config file. Wear is driven by
 * calling {@link PathWear#footfall} for a walker standing on the ground, which
 * is exactly what the live mod does each time something steps onto a new block
 * (one test instead goes through the live listeners with a real player).
 *
 * <p>Tests that move a chunk's clock forward to make ground regrow get a batch
 * of their own: the clock belongs to the whole chunk, and no other test should
 * be running in it while it jumps a day ahead.
 */
@GameTestHolder(DesirePaths.MODID)
@PrefixGameTestTemplate(false)
public final class PathWearTests {

    private static final String PLATFORM = "platform";
    private static final WearRules RULES = WearRules.defaults();
    private static final int STEPS = RULES.stepsPerStage();
    private static final long DAY = RULES.reclaimDelay();
    private static final int NOON = 6_000;
    private static final int MIDNIGHT = 18_000;

    /** In the platform's stone floor, which each test replaces with the ground it needs. */
    private static final BlockPos GROUND = new BlockPos(2, 1, 2);
    private static final BlockPos OTHER_GROUND = new BlockPos(1, 1, 1);

    // ------------------------------------------------------------------- wear

    @GameTest(template = PLATFORM)
    public static void grassWearsToCoarseDirtThenToPath(GameTestHelper helper) {
        PathWear wear = freshWear(helper);
        place(helper, wear, GROUND, Blocks.GRASS_BLOCK);
        Player player = walker(helper, GROUND, GameType.SURVIVAL);

        steps(helper, wear, player, STEPS - 1);
        helper.assertBlockPresent(Blocks.GRASS_BLOCK, GROUND);
        steps(helper, wear, player, 1);
        helper.assertBlockPresent(Blocks.COARSE_DIRT, GROUND);
        steps(helper, wear, player, STEPS);
        helper.assertBlockPresent(Blocks.DIRT_PATH, GROUND);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void sprintingWearsFaster(GameTestHelper helper) {
        PathWear wear = freshWear(helper);
        place(helper, wear, GROUND, Blocks.GRASS_BLOCK);
        Player player = walker(helper, GROUND, GameType.SURVIVAL);
        player.setSprinting(true);

        int sprints = (int) Math.ceil(STEPS / RULES.sprintMultiplier());
        steps(helper, wear, player, sprints - 1);
        helper.assertBlockPresent(Blocks.GRASS_BLOCK, GROUND);
        steps(helper, wear, player, 1);
        helper.assertBlockPresent(Blocks.COARSE_DIRT, GROUND);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void sneakingCreativeAndSpectatorPlayersLeaveNoTrace(GameTestHelper helper) {
        PathWear wear = freshWear(helper);
        place(helper, wear, GROUND, Blocks.GRASS_BLOCK);
        Player sneaker = walker(helper, GROUND, GameType.SURVIVAL);
        sneaker.setShiftKeyDown(true);

        steps(helper, wear, sneaker, STEPS * 10);
        steps(helper, wear, walker(helper, GROUND, GameType.CREATIVE), STEPS * 10);
        steps(helper, wear, walker(helper, GROUND, GameType.SPECTATOR), STEPS * 10);
        helper.assertBlockPresent(Blocks.GRASS_BLOCK, GROUND);
        helper.assertFalse(hasMark(helper, GROUND), "no wear should even be recorded");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void ridingWearsFasterThanWalking(GameTestHelper helper) {
        PathWear wear = freshWear(helper);
        place(helper, wear, GROUND, Blocks.GRASS_BLOCK);
        Horse horse = helper.spawnWithNoFreeWill(EntityType.HORSE, GROUND.above());
        horse.setOnGround(true);
        Player rider = walker(helper, GROUND, GameType.SURVIVAL);
        helper.assertTrue(rider.startRiding(horse, true), "the rider should mount");

        int hoofSteps = (int) Math.ceil(STEPS / RULES.mountMultiplier());
        steps(helper, wear, rider, hoofSteps - 1);
        helper.assertBlockPresent(Blocks.GRASS_BLOCK, GROUND);
        steps(helper, wear, rider, 1);
        helper.assertBlockPresent(Blocks.COARSE_DIRT, GROUND);

        rider.stopRiding();
        horse.discard();
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void villagersWearTrailsButTheirChildrenDoNot(GameTestHelper helper) {
        PathWear wear = freshWear(helper);
        place(helper, wear, GROUND, Blocks.GRASS_BLOCK);
        place(helper, wear, OTHER_GROUND, Blocks.GRASS_BLOCK);
        Villager adult = helper.spawnWithNoFreeWill(EntityType.VILLAGER, GROUND.above());
        Villager child = helper.spawnWithNoFreeWill(EntityType.VILLAGER, OTHER_GROUND.above());
        child.setAge(-24_000);
        adult.setOnGround(true);
        child.setOnGround(true);
        int villagerSteps = (int) Math.ceil(STEPS / RULES.villagerMultiplier());

        // A villager milling about inside one block never wears it; only stepping into it does.
        for (int tick = 0; tick < villagerSteps * 10; tick++) {
            adult.xo = adult.getX();
            adult.zo = adult.getZ();
            wear.onEntityTick(adult);
        }
        helper.assertBlockPresent(Blocks.GRASS_BLOCK, GROUND);

        strides(wear, adult, villagerSteps - 1);
        helper.assertBlockPresent(Blocks.GRASS_BLOCK, GROUND);
        strides(wear, adult, 1);
        helper.assertBlockPresent(Blocks.COARSE_DIRT, GROUND);

        strides(wear, child, villagerSteps * 10);
        helper.assertBlockPresent(Blocks.GRASS_BLOCK, OTHER_GROUND);

        adult.discard();
        child.discard();
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void animalsOnlyWearTrailsWhenEnabled(GameTestHelper helper) {
        PathWear byDefault = freshWear(helper);
        PathWear withAnimals = new PathWear(() -> withAnimalMultiplier(1.0));
        place(helper, byDefault, GROUND, Blocks.GRASS_BLOCK);
        place(helper, byDefault, OTHER_GROUND, Blocks.GRASS_BLOCK);
        Cow pastureCow = helper.spawnWithNoFreeWill(EntityType.COW, GROUND.above());
        Cow trailCow = helper.spawnWithNoFreeWill(EntityType.COW, OTHER_GROUND.above());
        pastureCow.setOnGround(true);
        trailCow.setOnGround(true);

        steps(helper, byDefault, pastureCow, STEPS * 10);
        helper.assertBlockPresent(Blocks.GRASS_BLOCK, GROUND);
        steps(helper, withAnimals, trailCow, STEPS);
        helper.assertBlockPresent(Blocks.COARSE_DIRT, OTHER_GROUND);

        pastureCow.discard();
        trailCow.discard();
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void pathsTrampleGrassButStopAtTorches(GameTestHelper helper) {
        PathWear wear = freshWear(helper);
        place(helper, wear, GROUND, Blocks.GRASS_BLOCK);
        place(helper, wear, GROUND.above(), Blocks.SHORT_GRASS);
        place(helper, wear, OTHER_GROUND, Blocks.GRASS_BLOCK);
        place(helper, wear, OTHER_GROUND.above(), Blocks.TORCH);
        Player overGrass = walker(helper, GROUND, GameType.SURVIVAL);
        Player overTorch = walker(helper, OTHER_GROUND, GameType.SURVIVAL);

        // Short grass survives on coarse dirt, and is trampled flat, without dropping seeds, when the path forms.
        steps(helper, wear, overGrass, STEPS * 2);
        helper.assertBlockPresent(Blocks.DIRT_PATH, GROUND);
        helper.assertBlockPresent(Blocks.AIR, GROUND.above());
        helper.assertItemEntityNotPresent(Items.WHEAT_SEEDS);

        // A torch would pop off a path, so the ground under it stops at coarse dirt...
        steps(helper, wear, overTorch, STEPS * 3);
        helper.assertBlockPresent(Blocks.COARSE_DIRT, OTHER_GROUND);
        helper.assertBlockPresent(Blocks.TORCH, OTHER_GROUND.above());
        // ...with its wear banked, so it gives way on the first footfall after the torch is gone.
        helper.setBlock(OTHER_GROUND.above(), Blocks.AIR);
        steps(helper, wear, overTorch, 1);
        helper.assertBlockPresent(Blocks.DIRT_PATH, OTHER_GROUND);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void snowIsPackedAwayBeforeTheGroundWears(GameTestHelper helper) {
        PathWear wear = freshWear(helper);
        place(helper, wear, GROUND, Blocks.GRASS_BLOCK);
        place(helper, wear, GROUND.above(), Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, 2));
        Player player = walker(helper, GROUND, GameType.SURVIVAL);
        int perLayer = RULES.snowStepsPerLayer();

        steps(helper, wear, player, perLayer);
        helper.assertBlockProperty(GROUND.above(), SnowLayerBlock.LAYERS, 1);
        steps(helper, wear, player, perLayer);
        helper.assertBlockPresent(Blocks.AIR, GROUND.above());
        helper.assertBlockPresent(Blocks.GRASS_BLOCK, GROUND);
        steps(helper, wear, player, STEPS);
        helper.assertBlockPresent(Blocks.COARSE_DIRT, GROUND);
        helper.succeed();
    }

    // ------------------------------------------------------------- persistence

    @GameTest(template = PLATFORM)
    public static void trailsSurviveTheChunkBeingSavedAndLoaded(GameTestHelper helper) {
        PathWear wear = freshWear(helper);
        place(helper, wear, GROUND, Blocks.PODZOL);
        place(helper, wear, OTHER_GROUND, Blocks.GRASS_BLOCK);
        place(helper, wear, OTHER_GROUND.above(), Blocks.SNOW);
        Player onPodzol = walker(helper, GROUND, GameType.SURVIVAL);
        Player inSnow = walker(helper, OTHER_GROUND, GameType.SURVIVAL);
        steps(helper, wear, onPodzol, STEPS + 5);   // coarse dirt, with wear banked toward a path
        steps(helper, wear, inSnow, 2);             // snow, partly packed

        ServerLevel level = helper.getLevel();
        Map<ChunkPos, LevelChunk> chunks = new LinkedHashMap<>();
        for (BlockPos rel : new BlockPos[] {GROUND, OTHER_GROUND.above()}) {
            LevelChunk chunk = level.getChunkAt(helper.absolutePos(rel));
            chunks.put(chunk.getPos(), chunk);
        }
        for (LevelChunk chunk : chunks.values()) {
            // Exactly the calls the chunk serializer makes on save and on load.
            CompoundTag saved = chunk.writeAttachmentsToNBT(level.registryAccess());
            helper.assertTrue(saved != null, "a chunk with trails should save them");
            ProtoChunk reloaded = new ProtoChunk(chunk.getPos(), UpgradeData.EMPTY, level,
                    level.registryAccess().registryOrThrow(Registries.BIOME), null);
            reloaded.readAttachmentsFromNBT(level.registryAccess(), saved);

            TrailMarks before = chunk.getExistingData(TrailMarks.TYPE).orElseThrow();
            TrailMarks after = reloaded.getExistingData(TrailMarks.TYPE).orElseThrow();
            helper.assertValueEqual(after.marks.size(), before.marks.size(), "mark count");
            for (Int2ObjectMap.Entry<Mark> entry : before.marks.int2ObjectEntrySet()) {
                Mark original = entry.getValue();
                Mark copy = after.marks.get(entry.getIntKey());
                helper.assertTrue(copy != null, "every mark should come back");
                helper.assertValueEqual(copy.origin, original.origin, "origin");
                helper.assertValueEqual(copy.stage, original.stage, "stage");
                helper.assertValueEqual(copy.wear, original.wear, "banked wear");
                helper.assertValueEqual(copy.lastTrod, original.lastTrod, "last trodden");
            }
        }
        helper.assertTrue(hasMark(helper, GROUND) && hasMark(helper, OTHER_GROUND.above()), "both spots are tracked");
        helper.succeed();
    }

    // ----------------------------------------------------------------- reclaim

    @GameTest(template = PLATFORM, batch = "regrowth_podzol")
    public static void abandonedPathsGrowBackAsTheGroundTheyWere(GameTestHelper helper) {
        PathWear wear = freshWear(helper);
        place(helper, wear, GROUND, Blocks.PODZOL);
        steps(helper, wear, walker(helper, GROUND, GameType.SURVIVAL), STEPS * 2);
        helper.assertBlockPresent(Blocks.DIRT_PATH, GROUND);
        long trodden = clock(helper, GROUND);

        reclaim(helper, wear, GROUND, trodden + DAY - 1);
        helper.assertBlockPresent(Blocks.DIRT_PATH, GROUND);
        reclaim(helper, wear, GROUND, trodden + DAY);
        helper.assertBlockPresent(Blocks.COARSE_DIRT, GROUND);
        reclaim(helper, wear, GROUND, trodden + DAY * 2);
        helper.assertBlockPresent(Blocks.PODZOL, GROUND);
        helper.assertFalse(hasMark(helper, GROUND), "fully regrown ground is forgotten");
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = "regrowth_in_use")
    public static void pathsInUseAreKept(GameTestHelper helper) {
        PathWear wear = freshWear(helper);
        place(helper, wear, GROUND, Blocks.PODZOL);
        Player player = walker(helper, GROUND, GameType.SURVIVAL);
        steps(helper, wear, player, STEPS * 2);
        helper.assertBlockPresent(Blocks.DIRT_PATH, GROUND);

        // Most of a day passes with nobody on the path; then someone walks it again...
        LevelChunk chunk = chunk(helper, GROUND);
        chunk.incrementInhabitedTime(DAY - 1);
        steps(helper, wear, player, 1);
        // ...which gives it a whole new day before it starts to fade.
        reclaim(helper, wear, GROUND, chunk.getInhabitedTime() + DAY - 1);
        helper.assertBlockPresent(Blocks.DIRT_PATH, GROUND);
        reclaim(helper, wear, GROUND, chunk.getInhabitedTime() + DAY);
        helper.assertBlockPresent(Blocks.COARSE_DIRT, GROUND);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = "regrowth_foreign")
    public static void pathsTheModDidNotMakeAreNeverTouched(GameTestHelper helper) {
        PathWear wear = freshWear(helper);

        // A naturally generated (or hand-placed) path, walked on and left for ages, stays a path.
        place(helper, wear, GROUND, Blocks.DIRT_PATH);
        steps(helper, wear, walker(helper, GROUND, GameType.SURVIVAL), STEPS * 10);
        helper.assertFalse(hasMark(helper, GROUND), "an untracked path should not be adopted");

        // Ground the mod wore, which a player then shovelled into a path themselves, is theirs now.
        place(helper, wear, OTHER_GROUND, Blocks.GRASS_BLOCK);
        steps(helper, wear, walker(helper, OTHER_GROUND, GameType.SURVIVAL), STEPS);
        helper.assertBlockPresent(Blocks.COARSE_DIRT, OTHER_GROUND);
        helper.setBlock(OTHER_GROUND, Blocks.DIRT_PATH);

        long farFuture = clock(helper, GROUND) + DAY * 100;
        reclaim(helper, wear, GROUND, farFuture);
        reclaim(helper, wear, OTHER_GROUND, farFuture);
        helper.assertBlockPresent(Blocks.DIRT_PATH, GROUND);
        helper.assertBlockPresent(Blocks.DIRT_PATH, OTHER_GROUND);
        helper.assertFalse(hasMark(helper, OTHER_GROUND), "a block someone else changed is let go");
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = "regrowth_replaced")
    public static void blocksAPlayerPutsBackAreTheirs(GameTestHelper helper) {
        PathWear wear = freshWear(helper);
        // Raised onto the platform's stone floor, so there is something solid to place against.
        BlockPos ground = GROUND.above();
        place(helper, wear, ground, Blocks.GRASS_BLOCK);
        Player player = walker(helper, ground, GameType.SURVIVAL);
        steps(helper, wear, player, STEPS);
        helper.assertBlockPresent(Blocks.COARSE_DIRT, ground);

        // The player digs the trail's coarse dirt up and places it right back, through the real
        // placement code, so it is the mod's own block-place listener that has to notice.
        helper.setBlock(ground, Blocks.AIR);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.COARSE_DIRT));
        BlockPos floor = helper.absolutePos(ground.below());
        player.getMainHandItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(floor).relative(Direction.UP, 0.5), Direction.UP, floor, false)));
        helper.assertBlockPresent(Blocks.COARSE_DIRT, ground);

        reclaim(helper, wear, ground, clock(helper, ground) + DAY * 100);
        helper.assertBlockPresent(Blocks.COARSE_DIRT, ground);
        helper.assertFalse(hasMark(helper, ground), "a placed block is never the mod's");
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = "regrowth_daylight")
    public static void grassWaitsForDaylightToGrowBack(GameTestHelper helper) {
        PathWear wear = freshWear(helper);
        place(helper, wear, GROUND, Blocks.GRASS_BLOCK);
        steps(helper, wear, walker(helper, GROUND, GameType.SURVIVAL), STEPS);
        helper.assertBlockPresent(Blocks.COARSE_DIRT, GROUND);
        long due = clock(helper, GROUND) + DAY;

        helper.setDayTime(MIDNIGHT);
        helper.startSequence()
                .thenIdle(1)
                .thenExecute(() -> {
                    reclaim(helper, wear, GROUND, due);
                    helper.assertBlockPresent(Blocks.COARSE_DIRT, GROUND);
                    helper.setDayTime(NOON);
                })
                .thenIdle(1)
                .thenExecute(() -> {
                    reclaim(helper, wear, GROUND, due);
                    helper.assertBlockPresent(Blocks.GRASS_BLOCK, GROUND);
                })
                .thenSucceed();
    }

    @GameTest(template = PLATFORM, batch = "regrowth_snow")
    public static void snowDriftsBackOverAnAbandonedTrail(GameTestHelper helper) {
        PathWear wear = freshWear(helper);
        place(helper, wear, GROUND, Blocks.PODZOL);
        place(helper, wear, GROUND.above(), Blocks.SNOW);
        Player player = walker(helper, GROUND, GameType.SURVIVAL);
        steps(helper, wear, player, RULES.snowStepsPerLayer() + STEPS);
        helper.assertBlockPresent(Blocks.AIR, GROUND.above());
        helper.assertBlockPresent(Blocks.COARSE_DIRT, GROUND);

        reclaim(helper, wear, GROUND, clock(helper, GROUND) + DAY);
        helper.assertBlockPresent(Blocks.PODZOL, GROUND);
        helper.assertBlockPresent(Blocks.SNOW, GROUND.above());
        helper.assertFalse(hasMark(helper, GROUND) || hasMark(helper, GROUND.above()), "all regrown, all forgotten");
        helper.succeed();
    }

    // -------------------------------------------------------------- live wiring

    /**
     * The whole mod as it runs on a server: a real player in the player list,
     * moved between ticks, worn by the live listeners under the live config.
     */
    @GameTest(template = PLATFORM, batch = "live_player", timeoutTicks = 400)
    public static void aPlayerPacingBetweenTwoBlocksWearsThemIntoPath(GameTestHelper helper) {
        PathWear slate = freshWear(helper);
        BlockPos east = GROUND.east();
        place(helper, slate, GROUND, Blocks.GRASS_BLOCK);
        place(helper, slate, east, Blocks.GRASS_BLOCK);
        ServerPlayer player = joinSurvivalPlayer(helper);
        int perStage = PathConfig.rules().stepsPerStage();
        boolean[] onEast = {false};

        stand(helper, player, GROUND);
        helper.startSequence()
                // Standing still, however long, is not walking.
                .thenIdle(perStage * 3)
                .thenExecute(() -> helper.assertBlockPresent(Blocks.GRASS_BLOCK, GROUND))
                // Pacing back and forth, one block per tick, is.
                .thenExecuteFor(perStage * 4 + 4, () -> {
                    onEast[0] = !onEast[0];
                    stand(helper, player, onEast[0] ? east : GROUND);
                })
                .thenExecute(() -> {
                    helper.assertBlockPresent(Blocks.DIRT_PATH, GROUND);
                    helper.assertBlockPresent(Blocks.DIRT_PATH, east);
                    helper.getLevel().getServer().getPlayerList().remove(player);
                })
                .thenSucceed();
    }

    // ----------------------------------------------------------------- helpers

    /**
     * A wear engine for one test, with the test area's slate wiped: the
     * structure was just placed there, and placed blocks are never the mod's.
     */
    private static PathWear freshWear(GameTestHelper helper) {
        PathWear wear = new PathWear(() -> RULES);
        helper.forEveryBlockInStructure(rel -> wear.onBlockPlaced(helper.getLevel(), helper.absolutePos(rel)));
        return wear;
    }

    private static void place(GameTestHelper helper, PathWear wear, BlockPos rel, Block block) {
        place(helper, wear, rel, block.defaultBlockState());
    }

    private static void place(GameTestHelper helper, PathWear wear, BlockPos rel, BlockState state) {
        helper.setBlock(rel, state);
        wear.onBlockPlaced(helper.getLevel(), helper.absolutePos(rel));
    }

    /** A mock player standing on {@code ground} (or wading in the snow on it). */
    private static Player walker(GameTestHelper helper, BlockPos ground, GameType mode) {
        Player player = helper.makeMockPlayer(mode);
        stand(helper, player, ground);
        return player;
    }

    /** A real survival player, joined through the player list like any other, on an in-memory connection. */
    private static ServerPlayer joinSurvivalPlayer(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(
                new GameProfile(UUID.randomUUID(), "desire-paths-walker"), false);
        ServerPlayer player = new ServerPlayer(level.getServer(), level, cookie.gameProfile(), cookie.clientInformation());
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        level.getServer().getPlayerList().placeNewPlayer(connection, player, cookie);
        player.setGameMode(GameType.SURVIVAL);
        return player;
    }

    private static void stand(GameTestHelper helper, Entity entity, BlockPos ground) {
        entity.moveTo(helper.absoluteVec(Vec3.atBottomCenterOf(ground.above())));
        entity.setOnGround(true);
    }

    /**
     * Has a mob step into the block it stands on, as its own AI would during
     * a tick, and shows that tick to the mod's per-entity hook.
     */
    private static void strides(PathWear wear, Entity mob, int count) {
        for (int i = 0; i < count; i++) {
            mob.xo = mob.getX() - 1;
            mob.zo = mob.getZ();
            wear.onEntityTick(mob);
        }
    }

    private static void steps(GameTestHelper helper, PathWear wear, Entity walker, int count) {
        for (int i = 0; i < count; i++) {
            wear.footfall(helper.getLevel(), walker);
        }
    }

    private static LevelChunk chunk(GameTestHelper helper, BlockPos rel) {
        return helper.getLevel().getChunkAt(helper.absolutePos(rel));
    }

    private static long clock(GameTestHelper helper, BlockPos rel) {
        return chunk(helper, rel).getInhabitedTime();
    }

    private static void reclaim(GameTestHelper helper, PathWear wear, BlockPos rel, long clock) {
        wear.reclaim(helper.getLevel(), chunk(helper, rel), clock, Integer.MAX_VALUE);
    }

    private static boolean hasMark(GameTestHelper helper, BlockPos rel) {
        BlockPos pos = helper.absolutePos(rel);
        return chunk(helper, rel).getExistingData(TrailMarks.TYPE)
                .map(trails -> trails.marks.containsKey(TrailMarks.key(pos))).orElse(false);
    }

    private static WearRules withAnimalMultiplier(double multiplier) {
        WearRules d = RULES;
        return new WearRules(d.stepsPerStage(), d.snowStepsPerLayer(), d.reclaimDelay(), d.sprintMultiplier(),
                d.mountMultiplier(), d.villagerMultiplier(), multiplier, d.creativeWears(), d.trampleSnow(),
                d.wearableBlocks(), d.maxChangesPerSweep(), d.feedback());
    }
}

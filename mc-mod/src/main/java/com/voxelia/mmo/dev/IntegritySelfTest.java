package com.voxelia.mmo.dev;

import com.voxelia.mmo.VoxeliaMMO;
import com.voxelia.mmo.progression.PlacedBlockTracker;
import com.voxelia.mmo.progression.VoxeliaAdvancements;
import com.voxelia.mmo.registry.VoxeliaAttachments;
import com.voxelia.mmo.skill.Skill;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Dev-only live check of the fair-play rules inside a running server, run by the
 * showcase after its last screenshot. Unit tests cover the rules in isolation; this
 * proves the wiring: real item placement fires the place event and is remembered in
 * the chunk, a real player break of a placed block pays nothing, unripe crops pay
 * nothing, spawner and spawn-egg mobs pay less or nothing, creative pays nothing,
 * and the level advancements resolve and award. Never ships (dev/** is excluded).
 */
final class IntegritySelfTest {
    private IntegritySelfTest() {}

    private static final List<String> FAILS = new ArrayList<>();

    static void run(ServerPlayer p) {
        FAILS.clear();
        ServerLevel level = p.serverLevel();
        GameType mode = p.gameMode.getGameModeForPlayer();
        p.setGameMode(GameType.SURVIVAL);
        ItemStack held = p.getMainHandItem().copy();
        // A clear patch of sky above the player so terrain can't interfere.
        BlockPos base = p.blockPosition().offset(3, 6, 0);
        try {
            blocks(p, level, base);
            crops(p, level, base);
            mobs(p, level, base);
            creative(p, level, base);
            advancements(p);
        } catch (Throwable t) {
            fail("self-test crashed: " + t);
            VoxeliaMMO.LOGGER.error("[selftest] crash", t);
        } finally {
            p.setItemInHand(InteractionHand.MAIN_HAND, held);
            p.setGameMode(mode);
            for (int dy = 0; dy <= 2; dy++) level.setBlock(base.above(dy), Blocks.AIR.defaultBlockState(), 3);
        }
        log(FAILS.isEmpty() ? "ALL PASSED" : FAILS.size() + " FAILED: " + String.join(" | ", FAILS));
    }

    private static void blocks(ServerPlayer p, ServerLevel level, BlockPos base) {
        BlockPos logPos = base.above();
        level.setBlock(base, Blocks.STONE.defaultBlockState(), 3);

        // A log that grew there (set directly, never placed by a player) pays.
        level.setBlock(logPos, Blocks.OAK_LOG.defaultBlockState(), 3);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_AXE));
        int before = xp(p, Skill.FORAGING);
        boolean broke = p.gameMode.destroyBlock(logPos);
        check(broke && xp(p, Skill.FORAGING) > before,
            "natural log pays Foraging (+" + (xp(p, Skill.FORAGING) - before) + ")");

        // The same log placed the way a player places it: through item use.
        ItemStack log = new ItemStack(Items.OAK_LOG);
        p.setItemInHand(InteractionHand.MAIN_HAND, log);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(base).add(0, 0.5, 0), Direction.UP, base, false);
        p.gameMode.useItemOn(p, level, log, InteractionHand.MAIN_HAND, hit);
        boolean placed = level.getBlockState(logPos).is(Blocks.OAK_LOG);
        check(placed, "item use placed the log");
        check(PlacedBlockTracker.isPlaced(level, logPos), "the place event remembered it in the chunk");

        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_AXE));
        before = xp(p, Skill.FORAGING);
        p.gameMode.destroyBlock(logPos);
        check(xp(p, Skill.FORAGING) == before, "breaking a placed log pays nothing");
        check(!PlacedBlockTracker.isPlaced(level, logPos), "the broken spot is forgotten");

        // A placed stone block doesn't pay Mining either.
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.COBBLESTONE));
        p.gameMode.useItemOn(p, level, p.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_PICKAXE));
        before = xp(p, Skill.MINING);
        p.gameMode.destroyBlock(logPos);
        check(xp(p, Skill.MINING) == before, "breaking placed cobblestone pays nothing");
    }

    private static void crops(ServerPlayer p, ServerLevel level, BlockPos base) {
        BlockPos cropPos = base.above();
        level.setBlock(base, Blocks.FARMLAND.defaultBlockState(), 3);
        CropBlock wheat = (CropBlock) Blocks.WHEAT;
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);

        level.setBlock(cropPos, wheat.getStateForAge(0), 3);
        int before = xp(p, Skill.FARMING);
        p.gameMode.destroyBlock(cropPos);
        check(xp(p, Skill.FARMING) == before, "unripe wheat pays nothing");

        level.setBlock(base, Blocks.FARMLAND.defaultBlockState(), 3);
        level.setBlock(cropPos, wheat.getStateForAge(wheat.getMaxAge()), 3);
        before = xp(p, Skill.FARMING);
        p.gameMode.destroyBlock(cropPos);
        check(xp(p, Skill.FARMING) > before, "ripe wheat pays Farming (+" + (xp(p, Skill.FARMING) - before) + ")");
    }

    private static void mobs(ServerPlayer p, ServerLevel level, BlockPos base) {
        level.setBlock(base, Blocks.STONE.defaultBlockState(), 3);
        int wild = killCow(p, level, base.above(), MobSpawnType.NATURAL);
        int spawner = killCow(p, level, base.above(), MobSpawnType.SPAWNER);
        int egg = killCow(p, level, base.above(), MobSpawnType.SPAWN_EGG);
        check(wild > 0, "a wild cow pays Combat (+" + wild + ")");
        check(spawner > 0 && spawner < wild, "a spawner cow pays less (+" + spawner + " vs +" + wild + ")");
        check(egg == 0, "a spawn-egg cow pays nothing (+" + egg + ")");
    }

    private static int killCow(ServerPlayer p, ServerLevel level, BlockPos at, MobSpawnType reason) {
        Cow cow = EntityType.COW.spawn(level, at, reason);
        if (cow == null) {
            fail("couldn't spawn a cow (" + reason + ")");
            return -1;
        }
        int before = xp(p, Skill.COMBAT);
        cow.hurt(p.damageSources().playerAttack(p), 1000f);
        if (cow.isAlive()) cow.discard();
        return xp(p, Skill.COMBAT) - before;
    }

    private static void creative(ServerPlayer p, ServerLevel level, BlockPos base) {
        level.setBlock(base, Blocks.STONE.defaultBlockState(), 3);
        level.setBlock(base.above(), Blocks.OAK_LOG.defaultBlockState(), 3);
        p.setGameMode(GameType.CREATIVE);
        int before = xp(p, Skill.FORAGING);
        p.gameMode.destroyBlock(base.above());
        p.setGameMode(GameType.SURVIVAL);
        check(xp(p, Skill.FORAGING) == before, "creative mode trains nothing");
    }

    private static void advancements(ServerPlayer p) {
        VoxeliaAdvancements.checkLevels(p);
        // The showcase character has Mining 142 and five skills past 75, none past 250.
        check(done(p, "awakened"), "Awakened awarded (an ability is unlocked)");
        check(done(p, "seasoned"), "Seasoned awarded (a skill past 100)");
        check(!done(p, "veteran"), "Veteran not awarded yet (no skill at 250)");
    }

    private static boolean done(ServerPlayer p, String path) {
        AdvancementHolder holder = p.server.getAdvancements()
            .get(ResourceLocation.fromNamespaceAndPath(VoxeliaMMO.MOD_ID, path));
        if (holder == null) {
            fail("advancement " + path + " isn't loaded");
            return false;
        }
        return p.getAdvancements().getOrStartProgress(holder).isDone();
    }

    private static int xp(ServerPlayer p, Skill skill) {
        return p.getData(VoxeliaAttachments.PLAYER_SKILLS.get()).getXp(skill);
    }

    private static void check(boolean ok, String what) {
        if (ok) log("PASS " + what);
        else fail(what);
    }

    private static void fail(String what) {
        FAILS.add(what);
        log("FAIL " + what);
    }

    private static void log(String msg) {
        VoxeliaMMO.LOGGER.info("[selftest] {}", msg);
    }
}

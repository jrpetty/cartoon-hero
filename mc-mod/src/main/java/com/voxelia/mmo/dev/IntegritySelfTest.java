package com.voxelia.mmo.dev;

import com.voxelia.mmo.VoxeliaMMO;
import com.voxelia.mmo.progression.PlacedBlockTracker;
import com.voxelia.mmo.progression.VoxeliaAdvancements;
import com.voxelia.mmo.registry.VoxeliaAttachments;
import com.voxelia.mmo.skill.Skill;
import com.voxelia.mmo.skill.XpRates;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.inventory.BrewingStandMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.EventHooks;

/**
 * Dev-only live check of the fair-play rules inside a running server, run by the
 * showcase after its last screenshot. Unit tests cover the rules in isolation; this
 * proves the wiring against the real game: item placement, tool use, bone meal,
 * pistons pushing and pulling, explosions that do and don't break blocks, lava meeting
 * water, the brewing stand's shift-click, damage that lands or bounces off, ender
 * pearls, machines posing as players, mob origins, creative mode and the level
 * advancements. Most checks are synchronous; pistons and explosions need real ticks,
 * so those steps run on the server's clock ({@link #tick}). Never ships (dev/** is
 * excluded from the jar).
 */
final class IntegritySelfTest {
    private IntegritySelfTest() {}

    private static final List<String> FAILS = new ArrayList<>();
    private static final String BREWED = "voxelia_brewed"; // ConsumeBrewEvents' mark

    private record Step(long due, Runnable action) {}
    private static final Deque<Step> STEPS = new ArrayDeque<>();
    private static MinecraftServer server;
    private static Runnable wrapUp;
    private static volatile boolean finished;

    /** True once every step, timed ones included, has run and the result is logged. */
    static boolean finished() {
        return finished;
    }

    static void run(ServerPlayer p) {
        FAILS.clear();
        STEPS.clear();
        finished = false;
        server = p.server;
        ServerLevel level = p.serverLevel();
        GameType mode = p.gameMode.getGameModeForPlayer();
        p.setGameMode(GameType.SURVIVAL);
        ItemStack held = p.getMainHandItem().copy();
        // A clear patch of sky above the player so terrain can't interfere.
        BlockPos base = p.blockPosition().offset(3, 6, 0);
        wrapUp = () -> {
            p.setItemInHand(InteractionHand.MAIN_HAND, held);
            p.setGameMode(mode);
            p.setHealth(p.getMaxHealth());
            log(FAILS.isEmpty() ? "ALL PASSED" : FAILS.size() + " FAILED: " + String.join(" | ", FAILS));
            finished = true;
        };
        try {
            blocks(p, level, base);
            tools(p, level, base);
            boneMealBesideABlock(p, level, base);
            crops(p, level, base);
            fluids(p, level, base);
            mobs(p, level, base);
            damage(p, level, base);
            brewing(p);
            machines(level, base);
            creative(p, level, base);
            rules();
            advancements(p);
        } catch (Throwable t) {
            fail("self-test crashed: " + t);
            VoxeliaMMO.LOGGER.error("[selftest] crash", t);
        } finally {
            p.setItemInHand(InteractionHand.MAIN_HAND, held);
            p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            p.setGameMode(GameType.SURVIVAL);
            for (int dy = 0; dy <= 2; dy++) level.setBlock(base.above(dy), Blocks.AIR.defaultBlockState(), 3);
        }
        pistons(p, level, base.offset(-6, 2, 5));
        blasts(level, base.offset(-10, 0, 12), base.offset(10, 0, 12));
        sideBySidePulls(p, level, base.offset(-8, 4, 8));
        fallOntoAnOldMark(p, level, base.offset(8, 4, 8));
        after(1, wrapUp);
    }

    /** Runs the timed steps whose moment has come; called at the start of every server tick. */
    static void tick(MinecraftServer current) {
        if (STEPS.isEmpty()) return;
        long now = current.overworld().getGameTime();
        while (!STEPS.isEmpty() && STEPS.peekFirst().due() <= now) {
            Step step = STEPS.pollFirst();
            try {
                step.action().run();
            } catch (Throwable t) {
                fail("timed step crashed: " + t);
                VoxeliaMMO.LOGGER.error("[selftest] crash", t);
                STEPS.clear();
                if (wrapUp != null) wrapUp.run();
                return;
            }
        }
    }

    /** Queues an action {@code ticks} after the previous one (or after now). */
    private static void after(int ticks, Runnable action) {
        long from = STEPS.isEmpty() ? server.overworld().getGameTime() : STEPS.peekLast().due();
        STEPS.addLast(new Step(from + ticks, action));
    }

    // ── placement ───────────────────────────────────────────────────────────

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

    /** Tools and bone meal fire the same placement event; neither makes a block "placed". */
    private static void tools(ServerPlayer p, ServerLevel level, BlockPos base) {
        BlockPos logPos = base.above();
        level.setBlock(base, Blocks.STONE.defaultBlockState(), 3);
        level.setBlock(logPos, Blocks.OAK_LOG.defaultBlockState(), 3);
        ItemStack axe = new ItemStack(Items.DIAMOND_AXE);
        p.setItemInHand(InteractionHand.MAIN_HAND, axe);
        p.gameMode.useItemOn(p, level, axe, InteractionHand.MAIN_HAND,
            new BlockHitResult(Vec3.atCenterOf(logPos), Direction.NORTH, logPos, false));
        check(level.getBlockState(logPos).is(Blocks.STRIPPED_OAK_LOG), "the axe stripped the log");
        check(!PlacedBlockTracker.isPlaced(level, logPos), "stripping a natural log doesn't mark it as placed");
        int before = xp(p, Skill.FORAGING);
        p.gameMode.destroyBlock(logPos);
        check(xp(p, Skill.FORAGING) > before, "a stripped natural log still pays Foraging");

        // A tree grown with bone meal is still a tree.
        BlockPos soil = base.offset(0, 0, -9), sapling = soil.above();
        level.setBlock(soil, Blocks.DIRT.defaultBlockState(), 3);
        level.setBlock(sapling, Blocks.OAK_SAPLING.defaultBlockState(), 3);
        for (int i = 0; i < 40 && !level.getBlockState(sapling).is(Blocks.OAK_LOG); i++) {
            ItemStack meal = new ItemStack(Items.BONE_MEAL);
            p.setItemInHand(InteractionHand.MAIN_HAND, meal);
            p.gameMode.useItemOn(p, level, meal, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(sapling), Direction.UP, sapling, false));
        }
        BlockPos trunk = sapling.above();
        if (!level.getBlockState(trunk).is(Blocks.OAK_LOG)) {
            fail("bone meal didn't grow an oak (" + level.getBlockState(sapling) + ")");
        } else {
            check(!PlacedBlockTracker.isPlaced(level, trunk), "a bone-mealed tree's logs aren't marked as placed");
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_AXE));
            before = xp(p, Skill.FORAGING);
            p.gameMode.destroyBlock(trunk);
            check(xp(p, Skill.FORAGING) > before, "chopping a bone-mealed tree pays Foraging");
        }
        clearBox(level, soil.offset(-3, 0, -3), soil.offset(3, 12, 3));
    }

    /**
     * Bone meal in one hand, a block in the other. Bone meal does nothing to a block that
     * can't grow, so the one right-click goes on to the off hand and places the block —
     * which was built like any other. (It used to slip through unmarked, so it paid XP
     * and skill Fortune every time it was mined and put back.)
     */
    private static void boneMealBesideABlock(ServerPlayer p, ServerLevel level, BlockPos base) {
        BlockPos top = base.above();
        level.setBlock(base, Blocks.OAK_LOG.defaultBlockState(), 3);
        level.setBlock(top, Blocks.AIR.defaultBlockState(), 3);
        ItemStack meal = new ItemStack(Items.BONE_MEAL), log = new ItemStack(Items.OAK_LOG);
        p.setItemInHand(InteractionHand.MAIN_HAND, meal);
        p.setItemInHand(InteractionHand.OFF_HAND, log);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(base).add(0, 0.5, 0), Direction.UP, base, false);
        // What the client sends for one click: the main hand passes (on the block, then in
        // the air), so the off hand is tried next.
        p.gameMode.useItemOn(p, level, meal, InteractionHand.MAIN_HAND, hit);
        p.gameMode.useItem(p, level, meal, InteractionHand.MAIN_HAND);
        p.gameMode.useItemOn(p, level, log, InteractionHand.OFF_HAND, hit);
        boolean placed = level.getBlockState(top).is(Blocks.OAK_LOG);
        check(placed, "the off hand placed a log after the bone meal did nothing");
        check(placed && PlacedBlockTracker.isPlaced(level, top), "a log placed beside bone meal is remembered");
        p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_AXE));
        int before = xp(p, Skill.FORAGING);
        p.gameMode.destroyBlock(top);
        check(xp(p, Skill.FORAGING) == before, "so chopping it pays nothing");
        level.setBlock(base, Blocks.AIR.defaultBlockState(), 3);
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

    /** Lava meeting water makes generator output, which mines for nothing. */
    private static void fluids(ServerPlayer p, ServerLevel level, BlockPos base) {
        BlockPos lava = base.offset(0, 0, 4), water = lava.east();
        level.setBlock(lava, Blocks.LAVA.defaultBlockState(), 3);
        level.setBlock(water, Blocks.WATER.defaultBlockState(), 3);
        boolean made = level.getBlockState(lava).is(Blocks.OBSIDIAN);
        level.setBlock(water, Blocks.AIR.defaultBlockState(), 3);
        check(made, "lava touching water turned to obsidian");
        check(PlacedBlockTracker.isPlaced(level, lava), "obsidian from lava and water is remembered");
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_PICKAXE));
        int before = xp(p, Skill.MINING);
        p.gameMode.destroyBlock(lava);
        check(xp(p, Skill.MINING) == before, "mining generator obsidian pays nothing");
        level.setBlock(lava, Blocks.AIR.defaultBlockState(), 3);
    }

    // ── creatures and combat ────────────────────────────────────────────────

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

    /** Only hits that land train Defense and Archery; only real falls train Acrobatics. */
    private static void damage(ServerPlayer p, ServerLevel level, BlockPos base) {
        level.setBlock(base, Blocks.STONE.defaultBlockState(), 3);
        Zombie zombie = EntityType.ZOMBIE.spawn(level, base.above(), MobSpawnType.NATURAL);
        Cow target = EntityType.COW.spawn(level, base.above(), MobSpawnType.NATURAL);
        // The showcase world is Peaceful, where a mob's hit does no damage at all. Normal
        // for these few synchronous checks only (no tick runs, so nothing spawns).
        Difficulty difficulty = level.getDifficulty();
        p.server.setDifficulty(Difficulty.NORMAL, true);
        try {
            if (zombie == null || target == null) {
                fail("couldn't spawn the damage-test mobs");
                return;
            }
            p.setHealth(p.getMaxHealth());
            p.invulnerableTime = 0;
            int before = xp(p, Skill.DEFENSE);
            p.hurt(p.damageSources().mobAttack(zombie), 4f);
            int first = xp(p, Skill.DEFENSE);
            check(first > before, "a creature's hit trains Defense (+" + (first - before) + ")");
            p.hurt(p.damageSources().mobAttack(zombie), 4f); // inside the moment of immunity
            check(xp(p, Skill.DEFENSE) == first, "a hit during the moment of immunity pays nothing");

            p.setHealth(p.getMaxHealth());
            p.invulnerableTime = 0;
            p.fallDistance = 0f; // what an ender pearl leaves before it hurts
            before = xp(p, Skill.ACROBATICS);
            p.hurt(p.damageSources().fall(), 5f);
            check(xp(p, Skill.ACROBATICS) == before, "an ender pearl's landing pays no Acrobatics");
            p.setHealth(p.getMaxHealth());
            p.invulnerableTime = 0;
            p.fallDistance = 12f;
            p.hurt(p.damageSources().fall(), 6f);
            p.fallDistance = 0f;
            check(xp(p, Skill.ACROBATICS) > before, "a real fall pays Acrobatics (+" + (xp(p, Skill.ACROBATICS) - before) + ")");
            p.setHealth(p.getMaxHealth());

            Arrow arrow = new Arrow(level, p, new ItemStack(Items.ARROW), null);
            before = xp(p, Skill.ARCHERY);
            target.hurt(p.damageSources().arrow(arrow, p), 4f);
            int shot = xp(p, Skill.ARCHERY);
            check(shot > before, "an arrow that lands trains Archery (+" + (shot - before) + ")");
            target.hurt(p.damageSources().arrow(arrow, p), 4f); // the cow is still immune
            check(xp(p, Skill.ARCHERY) == shot, "an arrow into a target that can't be hurt yet pays nothing");
            arrow.discard();
        } finally {
            p.server.setDifficulty(difficulty, true);
            if (zombie != null) zombie.discard();
            if (target != null) target.discard();
            p.setHealth(p.getMaxHealth());
            p.invulnerableTime = 0;
        }
    }

    // ── brewing ─────────────────────────────────────────────────────────────

    private static void brewing(ServerPlayer p) {
        Inventory inv = p.getInventory();
        if (inv.getFreeSlot() < 0) {
            fail("no free inventory slot for the brewing test");
            return;
        }
        // Shift-clicking a brewed potion out pays once — and only once, however often it
        // goes back in and comes out again.
        SimpleContainer stand = new SimpleContainer(5);
        BrewingStandMenu menu = new BrewingStandMenu(0, inv, stand, new SimpleContainerData(2));
        ItemStack potion = PotionContents.createItemStack(Items.POTION, Potions.SWIFTNESS);
        CustomData.update(DataComponents.CUSTOM_DATA, potion, tag -> tag.putBoolean(BREWED, true));
        stand.setItem(0, potion);
        int before = xp(p, Skill.ALCHEMY);
        menu.quickMoveStack(p, 0);
        int paid = xp(p, Skill.ALCHEMY);
        check(paid > before, "a brewed potion pays when shift-clicked out (+" + (paid - before) + ")");
        int slot = findPotion(inv);
        check(slot >= 0 && !brewed(inv.getItem(slot)), "the potion in the inventory is no longer marked");
        for (int round = 0; round < 3 && slot >= 0; round++) {
            stand.setItem(0, inv.removeItemNoUpdate(slot));
            menu.quickMoveStack(p, 0);
            slot = findPotion(inv);
        }
        check(xp(p, Skill.ALCHEMY) == paid, "shift-clicking the same potion out again pays nothing");
        if (slot >= 0) inv.removeItemNoUpdate(slot);

        // A brew marks only the bottles it changed: not an old potion it left alone.
        NonNullList<ItemStack> slots = NonNullList.withSize(5, ItemStack.EMPTY);
        slots.set(0, PotionContents.createItemStack(Items.POTION, Potions.WATER));
        slots.set(1, PotionContents.createItemStack(Items.POTION, Potions.SWIFTNESS));
        slots.set(3, new ItemStack(Items.NETHER_WART));
        if (!EventHooks.onPotionAttemptBrew(slots)) {
            slots.set(0, PotionContents.createItemStack(Items.POTION, Potions.AWKWARD)); // what the stand does
            EventHooks.onPotionBrewed(slots);
        }
        check(brewed(slots.get(0)), "the potion a brew made is marked");
        check(!brewed(slots.get(1)), "a potion the brew left untouched isn't marked again");

        // Throwing a brewed potion out of the stand (Q) pays and clears its own mark —
        // not the mark of a different brewed potion already in the inventory (one that
        // came out of a hopper's chest, say).
        int keep = inv.getFreeSlot();
        if (keep < 0) {
            fail("no free inventory slot for the throw test");
            return;
        }
        inv.setItem(keep, brewAwkward());
        stand.setItem(0, brewAwkward());
        before = xp(p, Skill.ALCHEMY);
        menu.clicked(0, 0, ClickType.THROW, p);
        check(xp(p, Skill.ALCHEMY) > before, "a brewed potion thrown out of the stand pays");
        check(brewed(inv.getItem(keep)), "throwing one out leaves another brewed potion's mark alone");
        inv.removeItemNoUpdate(keep);
        for (ItemEntity dropped : p.serverLevel().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(4),
                e -> e.getItem().is(Items.POTION))) dropped.discard();
    }

    /** One awkward potion, brewed the way the stand brews it (so the brew events mark it). */
    private static ItemStack brewAwkward() {
        NonNullList<ItemStack> slots = NonNullList.withSize(5, ItemStack.EMPTY);
        slots.set(0, PotionContents.createItemStack(Items.POTION, Potions.WATER));
        slots.set(3, new ItemStack(Items.NETHER_WART));
        if (!EventHooks.onPotionAttemptBrew(slots)) {
            slots.set(0, PotionContents.createItemStack(Items.POTION, Potions.AWKWARD));
            EventHooks.onPotionBrewed(slots);
        }
        return slots.get(0);
    }

    private static int findPotion(Inventory inv) {
        for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i).is(Items.POTION)) return i;
        return -1;
    }

    private static boolean brewed(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data != null && data.contains(BREWED);
    }

    // ── odds and ends ───────────────────────────────────────────────────────

    /** Another mod's block breaker acts through a fake player: it earns nothing. */
    private static void machines(ServerLevel level, BlockPos base) {
        FakePlayer fake = FakePlayerFactory.getMinecraft(level);
        level.setBlock(base, Blocks.STONE.defaultBlockState(), 3);
        level.setBlock(base.above(), Blocks.OAK_LOG.defaultBlockState(), 3);
        fake.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_AXE));
        int before = xp(fake, Skill.FORAGING);
        boolean broke = fake.gameMode.destroyBlock(base.above());
        check(broke && xp(fake, Skill.FORAGING) == before, "a machine posing as a player earns no XP");
        fake.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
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

    /** Rules that read block tags — only bound in a running game, so checked here, not in unit tests. */
    private static void rules() {
        check(XpRates.forBreak(Blocks.ICE.defaultBlockState()) == null, "ice (frozen water) pays nothing");
        check(XpRates.forBreak(Blocks.FROSTED_ICE.defaultBlockState()) == null, "Frost Walker ice pays nothing");
        check(XpRates.forBreak(Blocks.SNOW.defaultBlockState()) == null, "snow layers pay nothing");
        check(XpRates.forBreak(Blocks.PISTON_HEAD.defaultBlockState()) == null, "a piston head pays nothing");
        check(XpRates.forBreak(Blocks.SNOW_BLOCK.defaultBlockState()) != null, "snow blocks still pay Excavation");
        check(XpRates.forBreak(Blocks.PACKED_ICE.defaultBlockState()) != null, "packed ice still pays Mining");
    }

    private static void advancements(ServerPlayer p) {
        VoxeliaAdvancements.checkLevels(p);
        // The showcase character has Mining 142 and five skills past 75, none past 250.
        check(done(p, "awakened"), "Awakened awarded (an ability is unlocked)");
        check(done(p, "seasoned"), "Seasoned awarded (a skill past 100)");
        check(!done(p, "veteran"), "Veteran not awarded yet (no skill at 250)");
    }

    // ── timed: pistons and explosions ───────────────────────────────────────

    /**
     * A sticky piston pushes a placed ore and pulls it back: the mark follows both ways,
     * and the ore pays nothing at the end. Redstone drives it, so the real block events,
     * moving blocks and piston events all run.
     */
    private static void pistons(ServerPlayer p, ServerLevel level, BlockPos at) {
        BlockPos power = at.west(), near = at.east(), far = at.east(2);
        after(0, () -> {
            level.setBlock(at, Blocks.STICKY_PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.EAST), 3);
            BlockState ore = Blocks.DIAMOND_ORE.defaultBlockState();
            level.setBlock(near, ore, 3);
            PlacedBlockTracker.markPlaced(level, near, ore);
            level.setBlock(power, Blocks.REDSTONE_BLOCK.defaultBlockState(), 3); // push
        });
        after(6, () -> {
            check(level.getBlockState(far).is(Blocks.DIAMOND_ORE), "the piston pushed the ore");
            check(PlacedBlockTracker.isPlaced(level, far) && !PlacedBlockTracker.isPlaced(level, near),
                "a pushed placed ore keeps its mark");
            level.setBlock(power, Blocks.AIR.defaultBlockState(), 3); // pull
        });
        after(6, () -> {
            check(level.getBlockState(near).is(Blocks.DIAMOND_ORE), "the sticky piston pulled the ore back");
            check(PlacedBlockTracker.isPlaced(level, near) && !PlacedBlockTracker.isPlaced(level, far),
                "a pulled placed ore keeps its mark");
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_PICKAXE));
            int before = xp(p, Skill.MINING);
            p.gameMode.destroyBlock(near);
            check(xp(p, Skill.MINING) == before, "mining the pulled ore pays nothing");
            clearBox(level, power, far);
        });
    }

    /** A wind-charge-style blast breaks nothing, so a mark survives it; a real blast clears it. */
    private static void blasts(ServerLevel level, BlockPos gust, BlockPos boom) {
        after(1, () -> {
            for (BlockPos pos : List.of(gust, boom)) {
                level.setBlock(pos, Blocks.DIRT.defaultBlockState(), 3);
                PlacedBlockTracker.markPlaced(level, pos, Blocks.DIRT.defaultBlockState());
            }
            level.explode(null, gust.getX() + 0.5, gust.getY() + 0.5, gust.getZ() + 0.5, 1.5f, Level.ExplosionInteraction.TRIGGER);
            level.explode(null, boom.getX() + 0.5, boom.getY() + 0.5, boom.getZ() + 0.5, 2.0f, Level.ExplosionInteraction.BLOCK);
        });
        after(3, () -> {
            check(level.getBlockState(gust).is(Blocks.DIRT) && PlacedBlockTracker.isPlaced(level, gust),
                "a blast that breaks nothing (a wind charge) leaves the mark");
            check(level.getBlockState(boom).isAir() && !PlacedBlockTracker.isPlaced(level, boom),
                "a blast that destroys the block forgets it");
            level.setBlock(gust, Blocks.AIR.defaultBlockState(), 3);
            PlacedBlockTracker.forget(level, gust);
        });
    }

    /**
     * Two sticky pistons side by side, the second pulling one tick after the first. The
     * second pull must leave the first pull's blocks alone: they're still moving, and
     * moving them "again" handed the placed ore's mark to the slime block in front of it
     * (mine the ore for XP and Fortune, rebuild, repeat). Also: a block pushed onto a
     * spot with a leftover mark (its placed block burned, say) doesn't pick it up.
     */
    private static void sideBySidePulls(ServerPlayer p, ServerLevel level, BlockPos a) {
        BlockPos b = a.south();
        BlockState ore = Blocks.DIAMOND_ORE.defaultBlockState();
        after(1, () -> {
            for (BlockPos piston : List.of(a, b)) {
                level.setBlock(piston, Blocks.STICKY_PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.EAST), 3);
            }
            level.setBlock(a.east(), Blocks.SLIME_BLOCK.defaultBlockState(), 3);
            level.setBlock(a.east(2), ore, 3);
            PlacedBlockTracker.markPlaced(level, a.east(2), ore);
            level.setBlock(b.east(), Blocks.HONEY_BLOCK.defaultBlockState(), 3); // honey and slime don't stick
            PlacedBlockTracker.remember(level, b.east(2)); // a leftover mark on an empty spot
            level.setBlock(a.west(), Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
            level.setBlock(b.west(), Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
        });
        after(6, () -> {
            check(level.getBlockState(a.east(3)).is(Blocks.DIAMOND_ORE) && PlacedBlockTracker.isPlaced(level, a.east(3)),
                "side by side: the first piston pushed its slime and placed ore");
            check(level.getBlockState(b.east(2)).is(Blocks.HONEY_BLOCK) && !PlacedBlockTracker.isPlaced(level, b.east(2)),
                "a block pushed onto a leftover mark doesn't pick it up");
            level.setBlock(a.west(), Blocks.AIR.defaultBlockState(), 3); // the first pulls
        });
        after(1, () -> level.setBlock(b.west(), Blocks.AIR.defaultBlockState(), 3)); // the second, a tick later
        after(6, () -> {
            check(level.getBlockState(a.east(2)).is(Blocks.DIAMOND_ORE), "side by side: the first piston pulled its ore back");
            check(PlacedBlockTracker.isPlaced(level, a.east(2)) && !PlacedBlockTracker.isPlaced(level, a.east()),
                "a pull a tick later doesn't move the first pull's marks again");
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_PICKAXE));
            int before = xp(p, Skill.MINING);
            p.gameMode.destroyBlock(a.east(2));
            check(xp(p, Skill.MINING) == before, "so the ore still pays nothing");
            clearBox(level, a.west(), b.east(3));
        });
    }

    /** Natural sand that falls onto a spot with a leftover mark lands natural, and pays. */
    private static void fallOntoAnOldMark(ServerPlayer p, ServerLevel level, BlockPos at) {
        after(1, () -> {
            level.setBlock(at.below(), Blocks.STONE.defaultBlockState(), 3);
            level.setBlock(at, Blocks.AIR.defaultBlockState(), 3);
            PlacedBlockTracker.remember(level, at);
            level.setBlock(at.above(), Blocks.SAND.defaultBlockState(), 3);
        });
        after(20, () -> {
            check(level.getBlockState(at).is(Blocks.SAND), "the sand fell");
            check(!PlacedBlockTracker.isPlaced(level, at), "natural sand landing on a leftover mark doesn't pick it up");
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_SHOVEL));
            int before = xp(p, Skill.EXCAVATION);
            p.gameMode.destroyBlock(at);
            check(xp(p, Skill.EXCAVATION) > before, "so digging it pays Excavation");
            clearBox(level, at.below(), at.above());
        });
    }

    // ── helpers ─────────────────────────────────────────────────────────────

    private static void clearBox(ServerLevel level, BlockPos from, BlockPos to) {
        for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
            if (!level.getBlockState(pos).isAir()) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
            PlacedBlockTracker.forget(level, pos);
        }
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

package com.jrpetty.aztecabyss.maze;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import java.util.ArrayList;
import java.util.List;

/**
 * The Box, doing the job it is named for.
 *
 * <p>It is the centrepiece of the Glade and the thing every Glader arrived in,
 * and it was a decorative cage. Meanwhile the maze gave you nothing you could
 * build with - no seeds, no saplings, no string, no iron, no way to replace a
 * broken tool - so the Glade could never become anything. Everybody's inventory
 * only ever went down.
 *
 * <p>Every dawn the lift comes up loaded. That is what makes the Glade a
 * settlement rather than a shelter: a day in it is a day something arrived, and
 * a week of them compounds into a place with tools, crops and armour in it.
 *
 * <h2>What goes in it, and why</h2>
 *
 * <p>The staples crate carries what the maze structurally cannot: seeds and
 * saplings, because there is no soil out there; string, leather and feathers,
 * because those come off animals and there are none; iron and coal, because the
 * floor does not break. Generous on the things you cannot otherwise have and
 * deliberately thin on the things you can - a Glade that is handed everything is
 * a Glade with nothing to do, which is the problem this is fixing.
 *
 * <h2>Role crates</h2>
 *
 * <p>One per job that somebody is actually doing. A Glade with no Med-jack gets
 * no medical crate, which sounds harsh and is the point: the jobs are supposed to
 * be a decision the group makes together, and a decision with no consequence is
 * not one. It also means the crates read as a delivery <em>to people</em> rather
 * than as loot - somebody down there knows who is up here.
 */
public final class TheBox {

    private TheBox() {
    }

    private static final int CX = MazeData.SPAWN_X;
    private static final int CZ = MazeData.SPAWN_Z;
    private static final int GROUND = MazeData.FLOOR_Y + 1;

    /** Where the staples land, and what the sign over them faces. */
    private static final BlockPos STAPLES = new BlockPos(CX, GROUND, CZ - 2);

    /** Where a trade's crate lands inside the cage. The same place every time, whoever else is here. */
    private static BlockPos slot(String job) {
        int i = Math.max(0, MazeJobs.ALL.indexOf(job));
        return new BlockPos(CX + (i % 2 == 0 ? -2 : 2), GROUND, CZ + (i < 2 ? -1 : 1));
    }

    /**
     * The morning delivery.
     *
     * <p>Seeded off the day so a server restart on the same morning does not
     * hand out a second one, and so a day's delivery is the same delivery for
     * everybody who was there to see it.
     */
    public static void deliver(ServerLevel level, int day) {
        if (level.getServer() == null) {
            return;
        }
        int heads = Math.max(1, level.players().size());
        RandomSource rng = RandomSource.create(0xB0E5 + day * 7919L);
        MazeJobs jobs = MazeJobs.get(level);

        // Struck every morning, including the two before requisitions start.
        // Otherwise the pool is zero all through day one - while people are
        // being told at dusk to file an order against it.
        MazeOrders.get(level).setHeads(level.players().size());

        // From the third morning the Box stops giving and starts filling
        // orders. Two days of handouts is enough to learn the place; after that
        // the supply line is a decision somebody has to make every evening.
        if (day >= MazeOrders.REQUISITION_FROM_DAY) {
            fillOrders(level, day);
            return;
        }
        // Use-it-or-lose-it starts on day zero, not day two: without this,
        // work credits from the handout days piled up and quietly inflated
        // the first real pool, contradicting the one rule the pool has.
        MazeDayWork.get(level).clearAll();

        List<ItemStack> staples = staples(rng, heads, day);
        if (day == 0) {
            // Two cures in the first crate. Day one is the only day nobody has
            // had a chance to earn one, and a Glade whose first Changing is
            // unanswerable teaches the wrong lesson about the whole system.
            staples.add(MazeSerum.create());
            staples.add(MazeSerum.create());
        }
        stock(level, STAPLES, 0, Blocks.YELLOW_CONCRETE.defaultBlockState(), staples,
                "", "§6§lSTAPLES", "§0for everybody");

        StringBuilder manifest = new StringBuilder();
        for (String job : MazeJobs.ALL) {
            int takers = takers(level, jobs, job);
            if (takers == 0) {
                continue; // nobody does this job; nothing comes up for it
            }
            stockTrade(level, job, roleCrate(job, rng, takers, day));
            manifest.append(manifest.isEmpty() ? "" : "§8, ").append(crateName(job));
        }
        String crates = manifest.toString();

        for (ServerPlayer p : level.players()) {
            p.displayClientMessage(Component.literal(
                    "§6▲ The Box came up. §e§lSTAPLES§7 on yellow"
                            + (crates.isEmpty() ? "§8, and nothing else — nobody here has a trade."
                                    : "§7, and " + crates)), false);
            level.playSound(null, p.blockPosition(), SoundEvents.BEACON_ACTIVATE,
                    SoundSource.BLOCKS, 1.0F, 0.7F);
        }
        clang(level);
    }

    /**
     * Somebody has come up and said what they are.
     *
     * <p>The very first of a game brings the opening crates with them. There is no
     * dawn before the first day to bring them, and they cannot come any earlier,
     * because what is in them depends on who is here. Anybody after that gets their
     * own trade's share put in with it, so arriving second is not arriving to a
     * cage somebody else has already emptied.
     */
    static void arrived(ServerLevel level, ServerPlayer who, String job) {
        if (level.getServer() == null) {
            return;
        }
        MazeOrders orders = MazeOrders.get(level);
        int day = MazeClock.get(level).day();
        if (orders.heads() == 0) {
            clearCrates(level);
            if (day < MazeOrders.REQUISITION_FROM_DAY) {
                deliver(level, day);
                return;
            }
        }
        // One more mouth, and one more allowance to feed it on.
        orders.setHeads(orders.heads() + 1);
        if (day < MazeOrders.REQUISITION_FROM_DAY) {
            stockTrade(level, job, roleCrate(job, RandomSource.create(
                    0xB0E5 + day * 7919L + who.getUUID().getLeastSignificantBits()), 1, day));
            who.displayClientMessage(Component.literal(
                    "§6▲ The Box sent something up with you: " + crateName(job) + "§7."), false);
            clang(level);
        }
    }

    private static void stockTrade(ServerLevel level, String job, List<ItemStack> goods) {
        BlockPos at = slot(job);
        stock(level, at, at.getX() < CX ? 12 : 4, crateColour(job), goods,
                "", signName(job), "§0" + (MazeJobs.RUNNER.equals(job) ? "for the corridors"
                        : MazeJobs.BUILDER.equals(job) ? "for the forge"
                        : MazeJobs.MEDJACK.equals(job) ? "for the stung" : "for the field"));
    }

    private static void clang(ServerLevel level) {
        level.playSound(null, new BlockPos(CX, GROUND + 1, CZ),
                SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 1.4F, 0.6F);
    }

    /**
     * Filling the slates.
     *
     * <p>One crate per person, with their name on it, holding exactly what they
     * asked for.
     */
    private static void fillOrders(ServerLevel level, int day) {
        MazeOrders orders = MazeOrders.get(level);
        MazeSkills skills = MazeSkills.get(level);
        // Everyone here this morning, and then everyone with a slate who is
        // not. An order paid for out of the shared pot is owed whether its
        // owner is standing at the cage, asleep in the real world, or waiting
        // in the overworld - it used to be quietly destroyed for all three,
        // because the loop only ever looked at who was in the dimension.
        java.util.LinkedHashSet<java.util.UUID> everyone = new java.util.LinkedHashSet<>();
        for (ServerPlayer p : level.players()) {
            everyone.add(p.getUUID());
        }
        everyone.addAll(orders.everyone());
        for (java.util.UUID who : everyone) {
            ServerPlayer p = level.getServer().getPlayerList().getPlayer(who);
            List<ItemStack> goods = new ArrayList<>();
            int spent = 0;
            for (var line : orders.slate(who).entrySet()) {
                MazeOrders.Entry e = MazeOrders.entry(line.getKey());
                if (e == null) {
                    continue;
                }
                goods.addAll(MazeOrders.build(level, e, line.getValue(),
                        skills.rank(who, "dressing")));
                spent += e.cost() * line.getValue();
            }
            boolean ordered = !goods.isEmpty();
            String name = p != null ? p.getGameProfile().getName()
                    : level.getServer().getProfileCache() == null ? "away"
                    : level.getServer().getProfileCache().get(who)
                            .map(com.mojang.authlib.GameProfile::getName).orElse("away");
            // Nothing ordered, nothing delivered. The crate still arrives and is
            // still yours; it is simply empty, which says what happened far more
            // plainly than no crate at all would. A consolation ration would make
            // the deadline advisory, and an advisory deadline is not one.
            BlockPos at = crate(level, orders, who);
            stock(level, at, outward(at), ordered ? Blocks.LIGHT_GRAY_CONCRETE.defaultBlockState()
                            : Blocks.RED_CONCRETE.defaultBlockState(), goods,
                    "", "§0§l" + name, ordered ? "§0Day " + (day + 1) : "§4nothing ordered");
            if (p != null) {
                final int paid = spent;
                p.displayClientMessage(Component.literal(ordered
                        ? "§6▲ The Box came up. §7Your order is beside it, under your name. §f" + paid + "§7 credits spent."
                        : "§c▲ The Box came up empty for you. §7You filed no order last night."), false);
                level.playSound(null, p.blockPosition(), SoundEvents.BEACON_ACTIVATE,
                        SoundSource.BLOCKS, 1.0F, 0.7F);
            }
        }
        // Yesterday closes: the head allowance and the day's work expire, an
        // unspent bounty rolls. Order matters - settle reads yesterday's work,
        // so the work is only cleared afterwards.
        orders.settle(level);
        MazeDayWork.get(level).clearAll();
        // Today's pool is struck now, for the people who are actually here, and
        // held at that size all day. A pool that tracked the live headcount
        // would shrink when somebody logged off at dusk, underneath orders
        // already filed against it.
        orders.setHeads(level.players().size());

        int pool = MazeOrders.pool(level);
        int rolled = orders.totalBounty();
        for (ServerPlayer p : level.players()) {
            p.displayClientMessage(Component.literal(
                    "§6▣ THE GLADE HAS §f" + pool + "§6 CREDITS §8— "
                            + orders.heads() + " of you"
                            + (rolled > 0 ? ", §6" + rolled + "§8 carried from bounties" : "")), false);
            p.displayClientMessage(Component.literal(
                    "§7Earn more by working your trade today. §fThe Slate is one of the stones round the Box."), false);
        }
        clang(level);
    }

    /**
     * Where the orders land, nearest first: round the outside of the cage, and
     * nowhere in front of its door.
     */
    private static final List<BlockPos> ORDER_SLOTS = orderSlots();

    private static List<BlockPos> orderSlots() {
        List<BlockPos> out = new ArrayList<>();
        for (int ring = 5; ring <= 7; ring += 2) {
            for (int along = ring - 8; along <= 8 - ring; along += 2) {
                out.add(new BlockPos(CX - ring, GROUND, CZ + along));
                out.add(new BlockPos(CX + ring, GROUND, CZ + along));
                out.add(new BlockPos(CX + along, GROUND, CZ - ring));
            }
        }
        for (int ring = 5; ring <= 7; ring += 2) {
            out.add(new BlockPos(CX - 3, GROUND, CZ + ring));
            out.add(new BlockPos(CX + 3, GROUND, CZ + ring));
        }
        return List.copyOf(out);
    }

    /**
     * One person's crate, which stays theirs for the whole game.
     *
     * <p>Kept, because whatever they left in it yesterday is still in it. If
     * somebody has built on the spot since, it moves along to the next one.
     */
    private static BlockPos crate(ServerLevel level, MazeOrders orders, java.util.UUID who) {
        for (int tries = 0; tries < ORDER_SLOTS.size(); tries++) {
            int i = orders.crate(who);
            if (i >= ORDER_SLOTS.size()) {
                break;
            }
            BlockPos at = ORDER_SLOTS.get(i);
            var there = level.getBlockState(at);
            var over = level.getBlockState(at.above());
            if ((there.is(Blocks.BARREL) || there.canBeReplaced())
                    && (over.canBeReplaced() || over.is(net.minecraft.tags.BlockTags.SIGNS))) {
                return at;
            }
            orders.moveCrate(who);
        }
        return STAPLES;
    }

    /** Which way a sign on this crate has to be turned to face somebody walking up to it. */
    private static int outward(BlockPos at) {
        int dx = at.getX() - CX;
        int dz = at.getZ() - CZ;
        return Math.abs(dx) >= Math.abs(dz) ? dx < 0 ? 4 : 12 : dz < 0 ? 8 : 0;
    }

    /** The last lot's crates. Anything still in one stays where it is, without their name on it. */
    private static void clearCrates(ServerLevel level) {
        for (BlockPos at : ORDER_SLOTS) {
            if (!level.getBlockState(at).is(Blocks.BARREL)
                    || !level.getBlockState(at.above()).is(net.minecraft.tags.BlockTags.SIGNS)) {
                continue;
            }
            level.setBlock(at.above(), Blocks.AIR.defaultBlockState(), 2);
            if (level.getBlockEntity(at) instanceof Container box && box.isEmpty()) {
                level.setBlock(at, Blocks.AIR.defaultBlockState(), 2);
                level.setBlock(at.below(), Blocks.COARSE_DIRT.defaultBlockState(), 2);
            }
        }
    }

    /** How many people are currently doing a given job. */
    private static int takers(ServerLevel level, MazeJobs jobs, String job) {
        int n = 0;
        for (ServerPlayer p : level.players()) {
            if (jobs.is(p.getUUID(), job)) {
                n++;
            }
        }
        return n;
    }

    private static String crateName(String job) {
        return switch (job) {
            case MazeJobs.RUNNER -> "§b§lRUNNERS§7 on blue";
            case MazeJobs.BUILDER -> "§6§lBUILDERS§7 on orange";
            case MazeJobs.MEDJACK -> "§a§lMED-JACKS§7 on white";
            case MazeJobs.TRACKHOE -> "§2§lTRACK-HOES§7 on green";
            default -> "§7SUPPLIES";
        };
    }

    private static String signName(String job) {
        return switch (job) {
            case MazeJobs.RUNNER -> "§1§lRUNNERS";
            case MazeJobs.BUILDER -> "§6§lBUILDERS";
            case MazeJobs.MEDJACK -> "§4§lMED-JACKS";
            default -> "§2§lTRACK-HOES";
        };
    }

    private static net.minecraft.world.level.block.state.BlockState crateColour(String job) {
        return switch (job) {
            case MazeJobs.RUNNER -> Blocks.LIGHT_BLUE_CONCRETE.defaultBlockState();
            case MazeJobs.BUILDER -> Blocks.ORANGE_CONCRETE.defaultBlockState();
            case MazeJobs.MEDJACK -> Blocks.WHITE_CONCRETE.defaultBlockState();
            case MazeJobs.TRACKHOE -> Blocks.GREEN_CONCRETE.defaultBlockState();
            default -> Blocks.YELLOW_CONCRETE.defaultBlockState();
        };
    }

    // ------------------------------------------------------------------
    // What comes up
    // ------------------------------------------------------------------

    /**
     * Scaled by heads, gently.
     *
     * <p>Half again per extra person rather than double. A crate that scales
     * one-for-one makes a big Glade richer per head than a small one, because
     * the work does not scale the same way - four people do not eat four times
     * as much wheat, they clear the field four times as fast.
     */
    private static int per(RandomSource rng, int base, int spread, int heads) {
        int scaled = base + rng.nextInt(Math.max(1, spread));
        return Math.max(1, (int) Math.round(scaled * (1.0 + (heads - 1) * 0.5)));
    }

    private static void add(List<ItemStack> out, Item item, int count) {
        if (count > 0) {
            out.add(new ItemStack(item, Math.min(count, item.getDefaultMaxStackSize())));
        }
    }

    private static List<ItemStack> staples(RandomSource rng, int heads, int day) {
        List<ItemStack> out = new ArrayList<>();

        // Soil. There is none out there, so every crop the Glade will ever grow
        // comes up in this crate.
        add(out, Items.WHEAT_SEEDS, per(rng, 6, 5, heads));
        add(out, Items.CARROT, per(rng, 3, 3, heads));
        add(out, Items.POTATO, per(rng, 3, 3, heads));
        add(out, Items.BEETROOT_SEEDS, per(rng, 2, 3, heads));
        if (rng.nextInt(2) == 0) {
            add(out, Items.MELON_SEEDS, per(rng, 2, 2, heads));
        }
        if (rng.nextInt(2) == 0) {
            add(out, Items.PUMPKIN_SEEDS, per(rng, 2, 2, heads));
        }
        add(out, Items.SUGAR_CANE, per(rng, 2, 2, heads));
        add(out, Items.BONE_MEAL, per(rng, 4, 5, heads));

        // Timber. The Glade's wood is finite and the maze has none.
        add(out, Items.OAK_SAPLING, per(rng, 2, 3, heads));
        if (rng.nextInt(3) == 0) {
            add(out, Items.DARK_OAK_SAPLING, per(rng, 1, 2, heads));
        }

        // Metal and stone. The floor does not break, so there is no mining here.
        add(out, Items.IRON_INGOT, per(rng, 3, 4, heads));
        add(out, Items.COAL, per(rng, 6, 6, heads));
        add(out, Items.COBBLESTONE, per(rng, 12, 12, heads));
        if (day >= 2 && rng.nextInt(3) == 0) {
            add(out, Items.DIAMOND, per(rng, 1, 2, heads));
        }
        if (rng.nextInt(4) == 0) {
            add(out, Items.GOLD_INGOT, per(rng, 2, 3, heads));
        }

        // Off animals, of which there are none.
        add(out, Items.STRING, per(rng, 4, 5, heads));
        add(out, Items.LEATHER, per(rng, 2, 3, heads));
        add(out, Items.FEATHER, per(rng, 3, 4, heads));
        add(out, Items.ARROW, per(rng, 8, 9, heads));
        if (rng.nextInt(3) == 0) {
            add(out, Items.WHITE_WOOL, per(rng, 3, 4, heads));
        }

        // The odd tool, because a Glade with no bucket cannot move water and a
        // Glade with no shears cannot take wool off anything.
        if (day == 0 || rng.nextInt(5) == 0) {
            add(out, Items.BUCKET, 1);
        }
        if (day == 0 || rng.nextInt(6) == 0) {
            add(out, Items.SHEARS, 1);
        }
        if (day == 0 || rng.nextInt(6) == 0) {
            add(out, Items.FLINT_AND_STEEL, 1);
        }
        add(out, Items.BREAD, per(rng, 3, 4, heads));
        return out;
    }

    private static List<ItemStack> roleCrate(String job, RandomSource rng, int takers, int day) {
        List<ItemStack> out = new ArrayList<>();
        switch (job) {
            case MazeJobs.RUNNER -> {
                // Everything a Runner burns through: food, light, and something
                // to write with. Leather rather than iron, because a Runner who
                // armours up stops being able to outrun anything.
                add(out, Items.COOKED_BEEF, per(rng, 4, 4, takers));
                add(out, Items.TORCH, per(rng, 8, 8, takers));
                add(out, Items.OAK_SIGN, per(rng, 3, 4, takers));
                add(out, Items.SUGAR, per(rng, 2, 3, takers));
                if (day == 0 || rng.nextInt(4) == 0) {
                    out.add(new ItemStack(Items.LEATHER_BOOTS));
                }
                if (rng.nextInt(5) == 0) {
                    out.add(new ItemStack(Items.GOLDEN_APPLE));
                }
            }
            case MazeJobs.BUILDER -> {
                add(out, Items.IRON_INGOT, per(rng, 4, 4, takers));
                add(out, Items.COAL, per(rng, 6, 6, takers));
                add(out, Items.OAK_PLANKS, per(rng, 12, 12, takers));
                add(out, Items.STICK, per(rng, 8, 8, takers));
                add(out, Items.COBBLESTONE, per(rng, 16, 16, takers));
                // Colour, which is the Builder's other job entirely.
                add(out, Items.WHITE_WOOL, per(rng, 4, 4, takers));
                add(out, Items.RED_DYE, per(rng, 1, 3, takers));
                add(out, Items.BLUE_DYE, per(rng, 1, 3, takers));
                add(out, Items.YELLOW_DYE, per(rng, 1, 3, takers));
                if (day >= 3 && rng.nextInt(3) == 0) {
                    add(out, Items.DIAMOND, per(rng, 1, 2, takers));
                }
            }
            case MazeJobs.MEDJACK -> {
                add(out, Items.GOLDEN_APPLE, per(rng, 1, 2, takers));
                add(out, Items.GLASS_BOTTLE, per(rng, 2, 3, takers));
                add(out, Items.SUGAR, per(rng, 3, 3, takers));
                add(out, Items.STRING, per(rng, 4, 4, takers));
                add(out, Items.PAPER, per(rng, 4, 4, takers));
                add(out, Items.COOKED_BEEF, per(rng, 3, 3, takers));
                // The one crate that can carry a cure, and rarely.
                if (day > 0 && rng.nextInt(3) == 0) {
                    out.add(MazeSerum.create());
                }
            }
            case MazeJobs.TRACKHOE -> {
                add(out, Items.WHEAT_SEEDS, per(rng, 8, 8, takers));
                add(out, Items.CARROT, per(rng, 4, 4, takers));
                add(out, Items.POTATO, per(rng, 4, 4, takers));
                add(out, Items.BEETROOT_SEEDS, per(rng, 4, 4, takers));
                add(out, Items.BONE_MEAL, per(rng, 8, 8, takers));
                add(out, Items.OAK_SAPLING, per(rng, 3, 3, takers));
                if (day == 0) {
                    out.add(new ItemStack(Items.IRON_HOE));
                    out.add(new ItemStack(Items.WATER_BUCKET));
                }
            }
            default -> {
            }
        }
        return out;
    }

    // ------------------------------------------------------------------
    // Putting it in
    // ------------------------------------------------------------------

    /**
     * Puts a crate down, writes on it, and fills it.
     *
     * <p>Tops up rather than replacing. Somebody's spare iron left in yesterday's
     * crate is theirs, and a delivery system that quietly eats what you stored in
     * it is a delivery system nobody stores anything in. What will not go in is
     * left on top of it: it was paid for.
     *
     * @param turn which way the sign on it faces, in sixteenths from south
     */
    private static void stock(ServerLevel level, BlockPos at, int turn,
                              net.minecraft.world.level.block.state.BlockState pad,
                              List<ItemStack> goods, String... says) {
        if (!level.getBlockState(at).is(Blocks.BARREL)) {
            if (level.getBlockEntity(at) instanceof Container old) {
                // An older maze used chests. What is in them comes along.
                goods = new ArrayList<>(goods);
                for (int i = 0; i < old.getContainerSize(); i++) {
                    goods.add(old.getItem(i).copy());
                }
                old.clearContent();
            }
            level.setBlock(at, Blocks.BARREL.defaultBlockState()
                    .setValue(BlockStateProperties.FACING, net.minecraft.core.Direction.UP), 2);
        }
        level.setBlock(at.below(), pad, 2);
        MazeSigns.standing(level, at.above(), turn, says);
        if (!(level.getBlockEntity(at) instanceof Container crate)) {
            return;
        }
        for (ItemStack stack : goods) {
            for (int i = 0; i < crate.getContainerSize() && !stack.isEmpty(); i++) {
                ItemStack there = crate.getItem(i);
                if (there.isEmpty()) {
                    crate.setItem(i, stack.split(stack.getMaxStackSize()));
                } else if (ItemStack.isSameItemSameComponents(there, stack)) {
                    int move = Math.min(stack.getCount(), there.getMaxStackSize() - there.getCount());
                    there.grow(move);
                    stack.shrink(move);
                }
            }
            if (!stack.isEmpty()) {
                net.minecraft.world.level.block.Block.popResource(level, at.above(2), stack);
            }
        }
        crate.setChanged();
    }
}

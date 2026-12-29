package com.gadgets.tests;

import java.util.UUID;

import com.gadgets.BaseTabletItem;
import com.gadgets.CommandHubBlock;
import com.gadgets.CommandHubBlockEntity;
import com.gadgets.Gadgets;
import com.gadgets.HubRegistry;
import com.gadgets.ItemCounterBlockEntity;
import com.gadgets.ItemReceiverBlockEntity;
import com.gadgets.ItemSenderBlockEntity;
import com.gadgets.LinkCode;
import com.gadgets.StockMonitorBlockEntity;
import com.gadgets.TabletAuth;
import com.gadgets.TabletLockPayload;
import com.gadgets.TransferNode;
import com.gadgets.Trend;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Gadgets exercised in a real server: blocks placed, ticked and read back.
 *
 * <p>Each test builds its contraption on a 9×9 deepslate floor (y = 0) and
 * checks behaviour a player depends on — that items actually arrive, that a
 * receiver refuses a second sender, that a low store raises the hub's alarm,
 * that a locked tablet answers nobody who hasn't proven its passcode. Run with
 * {@code ./gradlew runGameTestServer}; it exits non-zero if anything fails.
 */
@GameTestHolder(GadgetsTests.MODID)
@PrefixGameTestTemplate(false)
public final class GadgetsGameTests {
    private static final String FLOOR = "floor";

    private GadgetsGameTests() {
    }

    // ------------------------------------------------------------- transfer

    /** A paired sender drains the chest above it into the chest below its receiver. */
    @GameTest(template = FLOOR, timeoutTicks = 400)
    public static void transferPairsAndDelivers(GameTestHelper h) {
        BlockPos srcChest = new BlockPos(2, 2, 4);
        BlockPos sender = new BlockPos(2, 1, 4);
        BlockPos receiver = new BlockPos(6, 2, 4);
        BlockPos dstChest = new BlockPos(6, 1, 4);
        h.setBlock(srcChest, Blocks.CHEST);
        h.setBlock(sender, Gadgets.ITEM_SENDER.get());
        h.setBlock(receiver, Gadgets.ITEM_RECEIVER.get());
        h.setBlock(dstChest, Blocks.CHEST);
        container(h, srcChest).setItem(0, new ItemStack(Items.COBBLESTONE, 8));

        // The receiver mints its code on its first tick; pair once it has one.
        h.runAfterDelay(10, () -> {
            ItemReceiverBlockEntity rx = h.getBlockEntity(receiver);
            ItemSenderBlockEntity tx = h.getBlockEntity(sender);
            h.assertTrue(LinkCode.isCode(rx.getChannel()), "receiver should mint an eight-digit code");
            tx.setTier(TransferNode.MAX_TIER);
            rx.setTier(TransferNode.MAX_TIER);
            tx.setChannel(rx.getChannel());
        });
        h.succeedWhen(() -> {
            ItemSenderBlockEntity tx = h.getBlockEntity(sender);
            h.assertTrue(tx.linkState() == TransferNode.LINK_PAIRED, "sender should report PAIRED");
            h.assertTrue(count(container(h, dstChest), Items.COBBLESTONE) >= 2, "cobblestone should arrive");
        });
    }

    /** One receiver, one sender: a second sender typing the same code is turned away. */
    @GameTest(template = FLOOR, timeoutTicks = 200)
    public static void receiverTakesOneSender(GameTestHelper h) {
        BlockPos receiver = new BlockPos(4, 1, 4);
        BlockPos first = new BlockPos(1, 1, 1);
        BlockPos second = new BlockPos(7, 1, 7);
        h.setBlock(receiver, Gadgets.ITEM_RECEIVER.get());
        h.setBlock(first, Gadgets.ITEM_SENDER.get());
        h.setBlock(second, Gadgets.ITEM_SENDER.get());
        h.runAfterDelay(10, () -> {
            String code = h.<ItemReceiverBlockEntity>getBlockEntity(receiver).getChannel();
            h.<ItemSenderBlockEntity>getBlockEntity(first).setChannel(code);
        });
        // Let the first claim land before the second arrives.
        h.runAfterDelay(40, () -> {
            String code = h.<ItemReceiverBlockEntity>getBlockEntity(receiver).getChannel();
            h.<ItemSenderBlockEntity>getBlockEntity(second).setChannel(code);
        });
        h.succeedWhen(() -> {
            h.assertTrue(h.<ItemSenderBlockEntity>getBlockEntity(first).linkState() == TransferNode.LINK_PAIRED,
                    "first sender should hold the receiver");
            h.assertTrue(h.<ItemSenderBlockEntity>getBlockEntity(second).linkState() == TransferNode.LINK_TAKEN,
                    "second sender should be told the receiver is taken");
        });
    }

    /** Breaking a sender frees its receiver at once, rather than leaving it claimed by nothing. */
    @GameTest(template = FLOOR, timeoutTicks = 200)
    public static void brokenSenderReleasesReceiver(GameTestHelper h) {
        BlockPos receiver = new BlockPos(5, 1, 4);
        BlockPos sender = new BlockPos(2, 1, 4);
        h.setBlock(receiver, Gadgets.ITEM_RECEIVER.get());
        h.setBlock(sender, Gadgets.ITEM_SENDER.get());
        h.runAfterDelay(10, () -> {
            String code = h.<ItemReceiverBlockEntity>getBlockEntity(receiver).getChannel();
            h.<ItemSenderBlockEntity>getBlockEntity(sender).setChannel(code);
        });
        h.runAfterDelay(50, () -> {
            h.assertTrue(!h.<ItemReceiverBlockEntity>getBlockEntity(receiver).getBoundSender().isEmpty(),
                    "receiver should be claimed before the sender is broken");
            h.destroyBlock(sender);
        });
        h.runAfterDelay(52, () -> {
            h.assertTrue(h.<ItemReceiverBlockEntity>getBlockEntity(receiver).getBoundSender().isEmpty(),
                    "receiver should be free the moment its sender is gone");
            h.succeed();
        });
    }

    // ------------------------------------------------------------- monitoring

    /** Items a hopper pushes into the watched chest are counted, every one. */
    @GameTest(template = FLOOR, timeoutTicks = 400)
    public static void counterCountsArrivals(GameTestHelper h) {
        BlockPos source = new BlockPos(4, 3, 4);
        BlockPos hopper = new BlockPos(4, 2, 4);
        BlockPos target = new BlockPos(4, 1, 4);
        BlockPos counter = new BlockPos(4, 1, 5);
        h.setBlock(source, Blocks.CHEST);
        h.setBlock(hopper, Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.DOWN));
        h.setBlock(target, Blocks.CHEST);
        h.setBlock(counter, facing(Gadgets.ITEM_COUNTER.get().defaultBlockState(), Direction.NORTH));
        container(h, source).setItem(0, new ItemStack(Items.KELP, 10));
        h.succeedWhen(() -> h.assertTrue(h.<ItemCounterBlockEntity>getBlockEntity(counter).getTotal() == 10,
                "all ten items should be counted, got " + h.<ItemCounterBlockEntity>getBlockEntity(counter).getTotal()));
    }

    /** A store below its alert level reads as low, and stops once restocked. */
    @GameTest(template = FLOOR, timeoutTicks = 200)
    public static void stockMonitorAlarmsAndRecovers(GameTestHelper h) {
        BlockPos chest = new BlockPos(4, 1, 4);
        BlockPos monitor = new BlockPos(4, 1, 5);
        h.setBlock(chest, Blocks.CHEST);
        h.setBlock(monitor, facing(Gadgets.STOCK_MONITOR.get().defaultBlockState(), Direction.NORTH));
        container(h, chest).setItem(0, new ItemStack(Items.GRAVEL, 40));
        h.<StockMonitorBlockEntity>getBlockEntity(monitor).setThreshold(64);
        h.runAfterDelay(30, () -> {
            StockMonitorBlockEntity m = h.getBlockEntity(monitor);
            h.assertTrue(m.getCount() == 40 && m.isLow(), "40 gravel against 64 should read low");
            container(h, chest).setItem(1, new ItemStack(Items.GRAVEL, 64));
        });
        h.runAfterDelay(70, () -> {
            StockMonitorBlockEntity m = h.getBlockEntity(monitor);
            h.assertTrue(m.getCount() == 104 && !m.isLow(), "104 gravel should clear the alarm");
            h.succeed();
        });
    }

    /** A linked low store raises the hub's redstone alarm; unlinking it lowers the alarm again. */
    @GameTest(template = FLOOR, timeoutTicks = 300)
    public static void hubAlarmFollowsItsGadgets(GameTestHelper h) {
        BlockPos chest = new BlockPos(2, 1, 4);
        BlockPos monitor = new BlockPos(2, 1, 5);
        BlockPos hub = new BlockPos(6, 1, 4);
        h.setBlock(chest, Blocks.CHEST);
        h.setBlock(monitor, facing(Gadgets.STOCK_MONITOR.get().defaultBlockState(), Direction.NORTH));
        h.setBlock(hub, Gadgets.COMMAND_HUB.get());
        h.<StockMonitorBlockEntity>getBlockEntity(monitor).setThreshold(64);
        String dim = h.getLevel().dimension().location().toString();
        h.<CommandHubBlockEntity>getBlockEntity(hub)
                .addNode(CommandHubBlockEntity.TYPE_MONITOR, dim, h.absolutePos(monitor));
        h.runAfterDelay(60, () -> {
            h.assertTrue(h.getBlockState(hub).getValue(CommandHubBlock.ALARM), "empty store should raise the alarm");
            h.<CommandHubBlockEntity>getBlockEntity(hub).removeNode(dim, h.absolutePos(monitor));
        });
        h.runAfterDelay(120, () -> {
            h.assertTrue(!h.getBlockState(hub).getValue(CommandHubBlock.ALARM),
                    "unlinking the last alarmed gadget must release the alarm");
            h.succeed();
        });
    }

    // ------------------------------------------------------------- tablet

    /** A locked tablet answers nobody until its passcode is proven, then answers everybody who knows it. */
    @GameTest(template = FLOOR)
    public static void tabletLockGatesReports(GameTestHelper h) {
        ServerPlayer player = h.makeMockServerPlayerInLevel();
        try {
            ItemStack tablet = new ItemStack(Gadgets.BASE_TABLET.get());
            player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, tablet);
            h.assertTrue(!TabletLockPayload.lockedOut(player), "a fresh, unlocked tablet is not locked out");

            String hash = BaseTabletItem.hash("2468");
            BaseTabletItem.setLock(tablet, hash);
            BaseTabletItem.setCode(tablet, "12345678");
            h.assertTrue(TabletLockPayload.lockedOut(player), "a locked tablet must refuse an unproven player");
            h.assertTrue(BaseTabletItem.codeOf(tablet).equals("12345678"),
                    "locking must not wipe the hub code (setCode/setLock merge)");
            h.assertTrue(!BaseTabletItem.hash("1357").equals(hash), "a wrong passcode must not match");

            TabletAuth.grant(player.getUUID(), hash);
            h.assertTrue(!TabletLockPayload.lockedOut(player), "a proven passcode opens the tablet");
            h.assertTrue(TabletAuth.proven(player.getUUID(), hash) && !TabletAuth.proven(UUID.randomUUID(), hash),
                    "proof belongs to the player who gave it");
            h.succeed();
        } finally {
            h.getLevel().getServer().getPlayerList().remove(player);
        }
    }

    // ------------------------------------------------------------- pure logic

    /** Hubs are identified by dimension and position: the same coordinates elsewhere are a different hub. */
    @GameTest(template = FLOOR)
    public static void hubRegistryKeepsDimensionsApart(GameTestHelper h) {
        String code = "87654321";
        long pos = new BlockPos(10, 64, 10).asLong();
        try {
            h.assertTrue(HubRegistry.publish(code, "Overworld base", "minecraft:overworld", pos, new CompoundTag(), 0),
                    "first publish should succeed");
            h.assertTrue(!HubRegistry.publish(code, "Nether outpost", "minecraft:the_nether", pos, new CompoundTag(), 0),
                    "same code and coordinates in another dimension is a collision, not the same hub");
            HubRegistry.forget(code, "minecraft:the_nether", pos);
            h.assertTrue(HubRegistry.get(code) != null, "the nether hub must not be able to forget the overworld one");
            HubRegistry.forget(code, "minecraft:overworld", pos);
            h.assertTrue(HubRegistry.get(code) == null, "the owner can forget its own code");
            h.succeed();
        } finally {
            HubRegistry.forget(code, "minecraft:overworld", pos);
        }
    }

    /** Forecasts only speak with evidence: a falling line gets an ETA, flat or short history gets none. */
    @GameTest(template = FLOOR)
    public static void forecastsNeedEvidence(GameTestHelper h) {
        int[] falling = new int[24];
        for (int i = 0; i < falling.length; i++) {
            falling[i] = 1000 - i * 20;
        }
        double seconds = Trend.secondsTo(falling, 400);
        // 540 now, falling 20 per 15 s point: 140 to go = 7 points = 105 s.
        h.assertTrue(Math.abs(seconds - 105) < 1, "expected ~105 s to 400, got " + seconds);
        h.assertTrue(Trend.secondsTo(new int[] {500, 500, 500, 500, 500}, 0) < 0, "a flat line forecasts nothing");
        h.assertTrue(Trend.secondsTo(new int[] {500, 400}, 0) < 0, "two points are not a trend");
        h.assertTrue(Trend.secondsTo(falling, 2000) < 0, "a falling line never reaches a higher target");
        h.succeed();
    }

    // ------------------------------------------------------------- helpers

    private static Container container(GameTestHelper h, BlockPos pos) {
        if (h.getBlockEntity(pos) instanceof Container c) {
            return c;
        }
        throw new IllegalStateException("no container at " + pos);
    }

    private static int count(Container c, net.minecraft.world.item.Item item) {
        int n = 0;
        for (int i = 0; i < c.getContainerSize(); i++) {
            ItemStack s = c.getItem(i);
            if (s.is(item)) {
                n += s.getCount();
            }
        }
        return n;
    }

    private static BlockState facing(BlockState state, Direction dir) {
        return state.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING, dir);
    }
}

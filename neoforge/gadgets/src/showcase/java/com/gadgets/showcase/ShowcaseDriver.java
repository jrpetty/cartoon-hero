package com.gadgets.showcase;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import com.gadgets.BaseTabletItem;
import com.gadgets.CommandHubBlockEntity;
import com.gadgets.CommandHubMonitorBlockEntity;
import com.gadgets.FluidMonitorBlockEntity;
import com.gadgets.Gadgets;
import com.gadgets.ItemCounterBlockEntity;
import com.gadgets.ItemReceiverBlockEntity;
import com.gadgets.ItemSenderBlockEntity;
import com.gadgets.StockMonitorBlockEntity;
import com.gadgets.TabletLockScreen;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.slf4j.Logger;

/**
 * Builds a working base in a fresh superflat world and photographs it.
 *
 * <p>Everything on screen is real: hoppers really feed the counted chest, the
 * sender really teleports iron, the gravel store is really low and the kelp
 * line really runs dry and stalls. Six minutes of game time are fast-forwarded
 * with {@code /tick sprint} so rates, history and forecasts are genuine
 * readings rather than injected numbers. Screens are opened through the same
 * right-click path a player uses, and the tablet is driven through its real
 * passcode flow, so every capture doubles as an end-to-end check.
 *
 * <p>Screenshots land in the run's {@code screenshots/} folder; the client
 * quits when the script ends.
 */
@EventBusSubscriber(modid = ShowcaseMod.MODID, value = Dist.CLIENT)
public final class ShowcaseDriver {
    private static final Logger LOG = LogUtils.getLogger();
    private static final boolean ENABLED = System.getenv("GADGETS_SHOWCASE") != null;
    private static final String WORLD = "showcase";

    private static final int Y = -60; // first air block above superflat grass

    // The working wall, left to right as seen from the camera (south, looking north).
    private static final BlockPos COBBLE_SRC = new BlockPos(-6, Y + 2, 0);
    private static final BlockPos COBBLE_HOPPER = new BlockPos(-6, Y + 1, 0);
    private static final BlockPos COBBLE_DST = new BlockPos(-6, Y, 0);
    private static final BlockPos COBBLE_COUNTER = new BlockPos(-6, Y, 1);
    private static final BlockPos COBBLE_MONITOR = new BlockPos(-6, Y + 2, 1);

    private static final BlockPos KELP_SRC = new BlockPos(-8, Y + 2, 0);
    private static final BlockPos KELP_HOPPER = new BlockPos(-8, Y + 1, 0);
    private static final BlockPos KELP_DST = new BlockPos(-8, Y, 0);
    private static final BlockPos KELP_COUNTER = new BlockPos(-8, Y, 1);

    private static final BlockPos BRICK_CHEST = new BlockPos(-3, Y, 0);
    private static final BlockPos BRICK_MONITOR = new BlockPos(-3, Y, 1);
    private static final BlockPos GRAVEL_CHEST = new BlockPos(-3, Y + 1, 0);
    private static final BlockPos GRAVEL_MONITOR = new BlockPos(-3, Y + 1, 1);

    private static final BlockPos HUB = new BlockPos(0, Y, 0);
    private static final BlockPos HUB_SCREEN_L = new BlockPos(-2, Y + 2, -1);
    private static final BlockPos HUB_SCREEN_R = new BlockPos(2, Y + 2, -1);

    private static final BlockPos CAULDRON = new BlockPos(3, Y, 0);
    private static final BlockPos FLUID_MONITOR = new BlockPos(3, Y, 1);

    private static final BlockPos SENDER_CHEST = new BlockPos(6, Y + 1, 0);
    private static final BlockPos SENDER = new BlockPos(6, Y, 0);
    private static final BlockPos RECEIVER = new BlockPos(8, Y + 1, 0);
    private static final BlockPos RECEIVER_CHEST = new BlockPos(8, Y, 0);

    // The gallery row, its own little stage further south.
    private static final int GZ = 20;
    private static final BlockPos SENSOR = new BlockPos(-7, Y, GZ);
    private static final BlockPos ENHANCER = new BlockPos(7, Y, GZ);

    private static final Deque<Step> STEPS = new ArrayDeque<>();
    private static boolean worldRequested;
    private static boolean scripted;
    private static int wait;
    private static int waited;

    private ShowcaseDriver() {
    }

    /** One scripted beat: optionally wait for a condition, run, then pause. */
    private record Step(String label, BooleanSupplier ready, int timeout, Runnable action, int after) {
    }

    @SubscribeEvent
    static void onScreenInit(ScreenEvent.Init.Post event) {
        if (!ENABLED || worldRequested || !(event.getScreen() instanceof TitleScreen)) {
            return;
        }
        worldRequested = true;
        Minecraft mc = Minecraft.getInstance();
        // Deferred: creating a world from inside a screen's init re-enters setScreen.
        mc.execute(() -> {
            LevelSettings settings = new LevelSettings(WORLD, GameType.CREATIVE, false, Difficulty.PEACEFUL,
                    true, new GameRules(), WorldDataConfiguration.DEFAULT);
            WorldOptions options = new WorldOptions(20261229L, false, false);
            mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, options,
                    access -> access.registryOrThrow(Registries.WORLD_PRESET)
                            .getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                    new TitleScreen());
        });
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        if (!ENABLED) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.getSingleplayerServer() == null) {
            return;
        }
        if (!scripted) {
            scripted = true;
            script(mc, mc.getSingleplayerServer());
            wait = 60;
        }
        if (wait > 0) {
            wait--;
            return;
        }
        Step step = STEPS.peek();
        if (step == null) {
            return;
        }
        if (!step.ready().getAsBoolean() && waited < step.timeout()) {
            waited++;
            return;
        }
        STEPS.poll();
        waited = 0;
        LOG.info("[showcase] {}", step.label());
        try {
            step.action().run();
        } catch (Throwable t) {
            LOG.error("[showcase] step '{}' failed", step.label(), t);
        }
        wait = step.after();
    }

    // ------------------------------------------------------------------ script

    private static void script(Minecraft mc, MinecraftServer server) {
        mc.options.hideGui = true;

        step("world rules", () -> onServer(server, s -> {
            cmd(s, "gamerule doDaylightCycle false");
            cmd(s, "gamerule doWeatherCycle false");
            cmd(s, "gamerule doMobSpawning false");
            cmd(s, "gamerule announceAdvancements false");
            cmd(s, "time set 6000");
            cmd(s, "weather clear");
        }), 5);

        step("build the stage", () -> onServer(server, ShowcaseDriver::buildStage), 40);
        step("configure gadgets", () -> onServer(server, ShowcaseDriver::configure), 20);
        step("pair transfer", () -> onServer(server, ShowcaseDriver::pairTransfer), 20);

        // Six real minutes of running base: rates, history, stalls and forecasts.
        step("fast-forward six minutes", () -> onServer(server, s -> cmd(s, "tick sprint 7200")), 20);
        until("sprint finished", () -> !server.tickRateManager().isSprinting(), 20 * 300, () -> { }, 60);
        step("aim hub screens", () -> onServer(server, ShowcaseDriver::aimHubScreens), 40);

        // World shots.
        shot(mc, server, "01_base_wide", new Vec3(0.5, Y + 5.2, 11.5), 180F, 22F);
        shot(mc, server, "02_hub_closeup", new Vec3(0.5, Y + 1.4, 4.2), 180F, -4F);
        shot(mc, server, "03_line_closeup", new Vec3(-5.0, Y + 1.2, 4.2), 180F, 8F);
        shot(mc, server, "04_transfer_closeup", new Vec3(7.5, Y + 1.0, 4.0), 180F, 8F);
        shot(mc, server, "05_gallery", new Vec3(0.5, Y + 3.0, GZ + 6.5), 180F, 16F);

        // Every screen, opened through the player's own click path.
        open(mc, server, "10_hub_board", HUB);
        capture(mc, "10_hub_board");
        step("switch to the log", () -> press(mc.screen, "Log"), 15);
        capture(mc, "11_hub_log");
        close(mc);
        screen(mc, server, "12_item_counter", COBBLE_COUNTER);
        screen(mc, server, "13_stock_monitor", COBBLE_MONITOR);
        screen(mc, server, "14_fluid_monitor", FLUID_MONITOR);
        screen(mc, server, "15_item_sender", SENDER);
        screen(mc, server, "16_item_receiver", RECEIVER);
        screen(mc, server, "17_hub_monitor", HUB_SCREEN_L);
        screen(mc, server, "18_entity_sensor", SENSOR);
        screen(mc, server, "19_enhancement_bench", ENHANCER);

        tablet(mc, server);
        guide(mc);

        step("night", () -> onServer(server, s -> cmd(s, "time set 18000")), 20);
        shot(mc, server, "30_base_night", new Vec3(0.5, Y + 5.2, 11.5), 180F, 22F);

        step("done", () -> {
            LOG.info("[showcase] all captures written to {}", mc.gameDirectory.toPath().resolve("screenshots"));
            mc.stop();
        }, 0);
    }

    // ------------------------------------------------------------------ stage

    private static void buildStage(MinecraftServer s) {
        // A clean deck and a dark back wall so the gadgets read against it.
        cmd(s, "fill -11 -61 -4 11 -61 " + (GZ + 9) + " minecraft:polished_deepslate");
        cmd(s, "fill -11 -60 -2 11 -55 -2 minecraft:deepslate_tiles");
        cmd(s, "fill -11 -55 -1 11 -55 -1 minecraft:deepslate_tile_slab[type=top]");
        cmd(s, "fill -9 -60 " + (GZ - 2) + " 9 -58 " + (GZ - 2) + " minecraft:deepslate_tiles");

        // Kelp line: a few items, then nothing — it will stall.
        set(s, KELP_SRC, "minecraft:chest");
        set(s, KELP_HOPPER, "minecraft:hopper[facing=down]");
        set(s, KELP_DST, "minecraft:chest");
        set(s, KELP_COUNTER, "gadgets:item_counter[facing=north]");

        // Cobble line: a full chest draining through a hopper, counted at the bottom.
        set(s, COBBLE_SRC, "minecraft:chest");
        set(s, COBBLE_HOPPER, "minecraft:hopper[facing=down]");
        set(s, COBBLE_DST, "minecraft:chest");
        set(s, COBBLE_COUNTER, "gadgets:item_counter[facing=north]");
        set(s, COBBLE_MONITOR, "gadgets:stock_monitor[facing=north]");

        set(s, BRICK_CHEST, "minecraft:chest");
        set(s, BRICK_MONITOR, "gadgets:stock_monitor[facing=north]");
        set(s, GRAVEL_CHEST, "minecraft:chest");
        set(s, GRAVEL_MONITOR, "gadgets:stock_monitor[facing=north]");

        set(s, HUB, "gadgets:command_hub[facing=south]");
        set(s, HUB_SCREEN_L, "gadgets:command_hub_monitor[facing=south]");
        set(s, HUB_SCREEN_R, "gadgets:command_hub_monitor[facing=south]");

        set(s, CAULDRON, "minecraft:water_cauldron[level=3]");
        set(s, FLUID_MONITOR, "gadgets:fluid_monitor[facing=north]");

        set(s, SENDER_CHEST, "minecraft:chest");
        set(s, SENDER, "gadgets:item_sender");
        set(s, RECEIVER, "gadgets:item_receiver");
        set(s, RECEIVER_CHEST, "minecraft:chest");

        // Gallery: one of every other block, spaced on a plinth.
        String[] gallery = {
                "gadgets:player_sensor", "gadgets:redstone_transmitter", "gadgets:redstone_receiver[facing=south]",
                "gadgets:trash_can", "gadgets:display_pedestal", "gadgets:drain", "gadgets:item_magnet",
                "gadgets:enhancement_table"
        };
        for (int i = 0; i < gallery.length; i++) {
            set(s, new BlockPos(-7 + i * 2, Y, GZ), gallery[i]);
        }

        ServerLevel level = s.overworld();
        fill(level, COBBLE_SRC, Items.COBBLESTONE, 27);
        fill(level, KELP_SRC, Items.DRIED_KELP, 0);
        put(level, KELP_SRC, 0, new ItemStack(Items.DRIED_KELP, 20));
        fill(level, BRICK_CHEST, Items.BRICKS, 23);
        put(level, GRAVEL_CHEST, 0, new ItemStack(Items.GRAVEL, 40));
        fill(level, SENDER_CHEST, Items.IRON_INGOT, 12);
    }

    private static void configure(MinecraftServer s) {
        ServerLevel level = s.overworld();
        String dim = level.dimension().location().toString();

        if (level.getBlockEntity(COBBLE_COUNTER) instanceof ItemCounterBlockEntity c) {
            c.setCustomName("Cobble Line");
        }
        if (level.getBlockEntity(KELP_COUNTER) instanceof ItemCounterBlockEntity c) {
            c.setCustomName("Kelp Line");
        }
        if (level.getBlockEntity(COBBLE_MONITOR) instanceof StockMonitorBlockEntity m) {
            m.setCustomName("Cobble Store");
            m.setThreshold(256);
        }
        if (level.getBlockEntity(BRICK_MONITOR) instanceof StockMonitorBlockEntity m) {
            m.setCustomName("Brick Store");
            m.setThreshold(64);
        }
        if (level.getBlockEntity(GRAVEL_MONITOR) instanceof StockMonitorBlockEntity m) {
            m.setCustomName("Gravel Store");
            m.setThreshold(64);
        }
        if (level.getBlockEntity(FLUID_MONITOR) instanceof FluidMonitorBlockEntity f) {
            f.setCustomName("Water Tank");
        }
        if (level.getBlockEntity(HUB) instanceof CommandHubBlockEntity hub) {
            hub.setCustomName("Main Base");
            hub.addNode(CommandHubBlockEntity.TYPE_COUNTER, dim, COBBLE_COUNTER);
            hub.addNode(CommandHubBlockEntity.TYPE_MONITOR, dim, COBBLE_MONITOR);
            hub.addNode(CommandHubBlockEntity.TYPE_MONITOR, dim, BRICK_MONITOR);
            hub.addNode(CommandHubBlockEntity.TYPE_MONITOR, dim, GRAVEL_MONITOR);
            hub.addNode(CommandHubBlockEntity.TYPE_FLUID, dim, FLUID_MONITOR);
            hub.addNode(CommandHubBlockEntity.TYPE_COUNTER, dim, KELP_COUNTER);
        }
        for (BlockPos p : new BlockPos[] {HUB_SCREEN_L, HUB_SCREEN_R}) {
            if (level.getBlockEntity(p) instanceof CommandHubMonitorBlockEntity m) {
                m.linkHub(dim, HUB);
            }
        }
    }

    private static void pairTransfer(MinecraftServer s) {
        ServerLevel level = s.overworld();
        if (level.getBlockEntity(RECEIVER) instanceof ItemReceiverBlockEntity rx
                && level.getBlockEntity(SENDER) instanceof ItemSenderBlockEntity tx) {
            rx.setCustomName("Iron Drop");
            rx.setTier(6);
            tx.setCustomName("Mine Outlet");
            tx.setTier(6);
            tx.setChannel(rx.getChannel());
        }
    }

    private static void aimHubScreens(MinecraftServer s) {
        ServerLevel level = s.overworld();
        String dim = level.dimension().location().toString();
        if (level.getBlockEntity(HUB_SCREEN_L) instanceof CommandHubMonitorBlockEntity m) {
            m.chooseSource(s, dim, COBBLE_COUNTER.asLong());
        }
        if (level.getBlockEntity(HUB_SCREEN_R) instanceof CommandHubMonitorBlockEntity m) {
            m.chooseSource(s, dim, COBBLE_MONITOR.asLong());
        }
    }

    // ------------------------------------------------------------------ tablet

    private static void tablet(Minecraft mc, MinecraftServer server) {
        step("hand over a linked tablet", () -> onServer(server, s -> {
            ServerPlayer p = s.getPlayerList().getPlayers().get(0);
            String code = s.overworld().getBlockEntity(HUB) instanceof CommandHubBlockEntity hub ? hub.getCode() : "";
            ItemStack tablet = new ItemStack(Gadgets.BASE_TABLET.get());
            BaseTabletItem.setCode(tablet, code);
            p.getInventory().selected = 0;
            p.getInventory().setItem(0, tablet);
            teleport(s, new Vec3(0.5, Y, 3.5), 180F, 0F);
        }), 20);
        step("open the new tablet", () -> mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND), 30);
        capture(mc, "20_tablet_set_passcode");
        step("choose a passcode", () -> {
            for (GuiEventListener child : mc.screen.children()) {
                if (child instanceof EditBox box) {
                    box.setValue("2468");
                }
            }
            press(mc.screen, "Set passcode");
        }, 80);
        capture(mc, "21_tablet");
        step("open the remote board", () -> press(mc.screen, "Open board"), 30);
        capture(mc, "22_tablet_remote_board");
        close(mc);
        step("show the locked screen", () -> mc.setScreen(new TabletLockScreen(false)), 25);
        capture(mc, "23_tablet_unlock");
        close(mc);
    }

    // ------------------------------------------------------------------ guide

    /**
     * The Field Guide, if this build has one. Opened by name so the same rig
     * can photograph an older build that predates it.
     */
    private static void guide(Minecraft mc) {
        step("open the field guide", () -> {
            try {
                Class<?> type = Class.forName("com.gadgets.GuideScreen");
                mc.setScreen((Screen) type.getDeclaredConstructor().newInstance());
            } catch (ReflectiveOperationException absent) {
                LOG.info("[showcase] no Field Guide in this build");
            }
        }, 25);
        step("guide: command hub", () -> { }, 5);
        captureIfScreen(mc, "24_guide_hub");
        step("guide: down to the stock monitor", () -> {
            for (int i = 0; i < 3 && mc.screen != null; i++) {
                mc.screen.keyPressed(264, 0, 0);
            }
        }, 15);
        captureIfScreen(mc, "25_guide_stock_monitor");
        step("guide: down to the item sender", () -> {
            for (int i = 0; i < 4 && mc.screen != null; i++) {
                mc.screen.keyPressed(264, 0, 0);
            }
        }, 15);
        captureIfScreen(mc, "26_guide_item_sender");
        close(mc);
    }

    private static void captureIfScreen(Minecraft mc, String name) {
        step("capture " + name, () -> {
            if (mc.screen != null) {
                Screenshot.grab(mc.gameDirectory, name + ".png", mc.getMainRenderTarget(),
                        message -> LOG.info("[showcase] {}", message.getString()));
            }
        }, 10);
    }

    // ------------------------------------------------------------------ helpers

    private static void shot(Minecraft mc, MinecraftServer server, String name, Vec3 at, float yaw, float pitch) {
        step("frame " + name, () -> onServer(server, s -> teleport(s, at, yaw, pitch)), 100);
        capture(mc, name);
    }

    private static void screen(Minecraft mc, MinecraftServer server, String name, BlockPos target) {
        open(mc, server, name, target);
        capture(mc, name);
        close(mc);
    }

    /** Walk up to a block and right-click it with an empty hand, as a player would. */
    private static void open(Minecraft mc, MinecraftServer server, String name, BlockPos target) {
        step("approach " + name, () -> onServer(server, s -> {
            ServerPlayer p = s.getPlayerList().getPlayers().get(0);
            p.getInventory().setItem(p.getInventory().selected, ItemStack.EMPTY);
            Vec3 stand = Vec3.atBottomCenterOf(target.south(2));
            teleport(s, stand, 180F, 10F);
        }), 30);
        step("click " + name, () -> {
            Vec3 face = Vec3.atCenterOf(target).add(0, 0, 0.5);
            mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
                    new BlockHitResult(face, Direction.SOUTH, target, false));
        }, 30);
    }

    private static void capture(Minecraft mc, String name) {
        step("capture " + name, () -> Screenshot.grab(mc.gameDirectory, name + ".png",
                mc.getMainRenderTarget(), message -> LOG.info("[showcase] {}", message.getString())), 10);
    }

    private static void close(Minecraft mc) {
        step("close", () -> mc.setScreen(null), 10);
    }

    private static void press(Screen screen, String label) {
        if (screen == null) {
            LOG.warn("[showcase] no screen open to press '{}'", label);
            return;
        }
        for (GuiEventListener child : screen.children()) {
            if (child instanceof AbstractButton button && button.getMessage().getString().equals(label)) {
                button.onPress();
                return;
            }
        }
        LOG.warn("[showcase] no button '{}' on {}", label, screen.getClass().getSimpleName());
    }

    private static void step(String label, Runnable action, int after) {
        STEPS.add(new Step(label, () -> true, 0, action, after));
    }

    private static void until(String label, BooleanSupplier ready, int timeout, Runnable action, int after) {
        STEPS.add(new Step(label, ready, timeout, action, after));
    }

    private static void onServer(MinecraftServer server, Consumer<MinecraftServer> work) {
        server.submit(() -> work.accept(server)).join();
    }

    private static void cmd(MinecraftServer s, String command) {
        CommandSourceStack source = s.createCommandSourceStack().withSuppressedOutput();
        s.getCommands().performPrefixedCommand(source, command);
    }

    private static void set(MinecraftServer s, BlockPos p, String state) {
        cmd(s, "setblock " + p.getX() + " " + p.getY() + " " + p.getZ() + " " + state + " replace");
    }

    private static void teleport(MinecraftServer s, Vec3 at, float yaw, float pitch) {
        ServerPlayer p = s.getPlayerList().getPlayers().get(0);
        p.getAbilities().flying = true;
        p.onUpdateAbilities();
        p.teleportTo(s.overworld(), at.x, at.y, at.z, yaw, pitch);
    }

    private static void fill(ServerLevel level, BlockPos chest, Item item, int stacks) {
        BlockEntity be = level.getBlockEntity(chest);
        if (be instanceof Container c) {
            for (int i = 0; i < Math.min(stacks, c.getContainerSize()); i++) {
                c.setItem(i, new ItemStack(item, item.getDefaultMaxStackSize()));
            }
        }
    }

    private static void put(ServerLevel level, BlockPos chest, int slot, ItemStack stack) {
        if (level.getBlockEntity(chest) instanceof Container c) {
            c.setItem(slot, stack);
        }
    }
}

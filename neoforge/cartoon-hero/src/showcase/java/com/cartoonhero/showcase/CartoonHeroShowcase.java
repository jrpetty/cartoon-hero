package com.cartoonhero.showcase;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Predicate;

import org.slf4j.Logger;

import com.cartoonhero.CartoonHero;
import com.cartoonhero.HeroAbilities;
import com.cartoonhero.ModItems;
import com.mojang.logging.LogUtils;

import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.AccessibilityOnboardingScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.advancements.AdvancementsScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.tutorial.TutorialSteps;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Dev-only companion mod that plays through Cartoon Hero in a real client and
 * photographs it ({@code ./gradlew runShowcase}).
 * <p>
 * Every move is triggered by pressing the player's actual key bindings, so the
 * run doubles as an end-to-end check of the client half (input, prediction,
 * packets, HUD, particles, cape) that GameTests cannot reach. Each check is
 * logged as {@code [showcase] CHECK ... PASS/FAIL}. Screenshots land in
 * {@code run/showcase/screenshots}; the client quits when the script ends.
 */
@Mod(value = CartoonHeroShowcase.MODID, dist = Dist.CLIENT)
public final class CartoonHeroShowcase {
    public static final String MODID = "cartoonhero_showcase";
    private static final Logger LOG = LogUtils.getLogger();
    private static final String WORLD = "hero_showcase";
    private static final int GROUND = -60; // first air block above superflat grass
    private static final Vec3 POUND_SPOT = new Vec3(14.5, GROUND, 0.5);

    private static final Deque<Step> STEPS = new ArrayDeque<>();
    private static boolean worldRequested;
    private static boolean scripted;
    private static int wait;
    private static int waited;
    private static int failures;

    private record Step(String label, BooleanSupplier ready, int timeout, Runnable action, int after) {
    }

    public CartoonHeroShowcase() {
        NeoForge.EVENT_BUS.addListener(CartoonHeroShowcase::onScreenInit);
        NeoForge.EVENT_BUS.addListener(CartoonHeroShowcase::onClientTick);
    }

    private static void onScreenInit(ScreenEvent.Init.Post event) {
        // A fresh game directory opens on the accessibility onboarding screen instead of the title screen.
        boolean menu = event.getScreen() instanceof TitleScreen || event.getScreen() instanceof AccessibilityOnboardingScreen;
        if (worldRequested || !menu) {
            return;
        }
        worldRequested = true;
        Minecraft mc = Minecraft.getInstance();
        mc.options.onboardAccessibility = false;
        // The movement tutorial toast would sit in the corner of every shot.
        mc.options.tutorialStep = TutorialSteps.NONE;
        // Deferred: creating a world from inside a screen's init re-enters setScreen.
        mc.execute(() -> {
            LevelSettings settings = new LevelSettings(WORLD, GameType.SURVIVAL, false, Difficulty.EASY,
                    true, new GameRules(), WorldDataConfiguration.DEFAULT);
            mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(20261229L, false, false),
                    access -> access.registryOrThrow(Registries.WORLD_PRESET)
                            .getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                    new TitleScreen());
        });
    }

    private static void onClientTick(ClientTickEvent.Post event) {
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
            failures++;
            LOG.error("[showcase] step '{}' failed", step.label(), t);
        }
        wait = step.after();
    }

    // ------------------------------------------------------------------ script

    private static void script(Minecraft mc, MinecraftServer server) {
        // Xvfb windows never have focus; without this the game pauses itself.
        mc.options.pauseOnLostFocus = false;
        KeyMapping dash = keyNamed(mc, HeroAbilities.DASH_KEY_NAME);

        step("world rules", () -> onServer(server, s -> {
            cmd(s, "gamerule doDaylightCycle false");
            cmd(s, "gamerule doWeatherCycle false");
            cmd(s, "gamerule doMobSpawning false");
            cmd(s, "gamerule announceAdvancements false");
            cmd(s, "time set 6000");
            cmd(s, "weather clear");
        }), 5);
        step("build the hideout", () -> onServer(server, CartoonHeroShowcase::buildStage), 20);
        step("hand over the emblem", () -> {
            onServer(server, s -> player(s).getInventory().setItem(0, new ItemStack(ModItems.HERO_EMBLEM.get())));
            mc.player.getInventory().selected = 0;
        }, 10);

        // 1-2: the emblem in hand, then the transformation, in first person.
        pose(server, new Vec3(0.5, GROUND, 4.5), 180F, 4F, 80);
        capture(mc, "01_emblem_ready");
        step("transform (right-click)", () -> mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND), 3);
        capture(mc, "02_transform");
        check("Hero Mode after right-click", () -> HeroAbilities.isHero(mc.player));

        // 3: the cape, sprinting, from behind.
        step("third person", () -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK), 0);
        pose(server, new Vec3(0.5, GROUND, 12.5), 180F, 12F, 20);
        step("sprint forward", () -> {
            hold(mc.options.keySprint, true);
            hold(mc.options.keyUp, true);
        }, 9);
        capture(mc, "03_cape_sprint");
        step("stop", () -> {
            hold(mc.options.keyUp, false);
            hold(mc.options.keySprint, false);
        }, 20);

        // 4: double jump: jump, then jump again in mid-air.
        step("jump", () -> hold(mc.options.keyJump, true), 1);
        step("release", () -> hold(mc.options.keyJump, false), 5);
        step("jump again in mid-air", () -> hold(mc.options.keyJump, true), 1);
        step("release", () -> hold(mc.options.keyJump, false), 1);
        capture(mc, "04_double_jump");
        check("double jump registered", () -> HeroAbilities.data(mc.player).airJumpUsed());
        until("landed", () -> mc.player.onGround(), 100, () -> { }, 20);

        // 5: dash into a husk, from behind so the hero, the speed lines and the BAM! all show.
        pose(server, new Vec3(0.5, GROUND, 3.5), 180F, 10F, 30);
        step("press Hero Dash", () -> KeyMapping.click(dash.getKey()), 6);
        capture(mc, "05_dash");
        checkOnServer(server, "dash bowled over the husk in its path", s -> hurt(s, "dash_target") == 1);
        step("clear the dash target", () -> onServer(server, s -> cmd(s, "kill @e[tag=dash_target]")), 10);

        // 6-7: ground pound into a crowd, from behind and above.
        pose(server, POUND_SPOT.add(0.0, 9.0, 0.0), 180F, 28F, 4);
        step("press sneak high up", () -> hold(mc.options.keyShift, true), 1);
        step("release", () -> hold(mc.options.keyShift, false), 1);
        float[] healthBefore = new float[1];
        step("note health", () -> healthBefore[0] = mc.player.getHealth(), 0);
        until("slammed into the ground", () -> mc.player.onGround(), 80, () -> { }, 3);
        capture(mc, "06_ground_pound");
        step("let it settle", () -> { }, 3);
        capture(mc, "07_ground_pound_after");
        check("no fall damage from a nine-block pound", () -> mc.player.getHealth() >= healthBefore[0]);
        checkOnServer(server, "shockwave flattened all five husks", s -> hurt(s, "pound_target") == 5);
        step("clear the crowd", () -> onServer(server, s -> cmd(s, "kill @e[tag=pound_target]")), 10);

        // 8-9: hero shots against the Cartoon Bricks hideout.
        pose(server, new Vec3(0.5, GROUND, -5.5), 180F, 10F, 40);
        capture(mc, "08_cape_hideout");
        step("front camera", () -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT), 0);
        pose(server, new Vec3(0.5, GROUND, -6.5), 0F, 8F, 40);
        capture(mc, "09_hero_portrait");
        step("first person", () -> mc.options.setCameraType(CameraType.FIRST_PERSON), 0);

        // 10-11: the advancement tree and the emblem tooltip.
        step("open advancements", () -> {
            AdvancementsScreen screen = new AdvancementsScreen(mc.player.connection.getAdvancements());
            mc.setScreen(screen);
            var root = mc.player.connection.getAdvancements().getTree().get(CartoonHero.id("hero/root"));
            if (root != null) {
                mc.player.connection.getAdvancements().setSelectedTab(root.holder(), false);
            }
        }, 20);
        capture(mc, "10_advancements");
        step("close", () -> mc.setScreen(null), 10);
        step("open inventory", () -> mc.setScreen(new InventoryScreen(mc.player)), 5);
        // A window without focus can't be pointed at, so move the emblem under the
        // (centred) cursor instead, which draws its tooltip with the live key bindings.
        step("put the emblem under the cursor", () -> {
            if (mc.screen instanceof InventoryScreen screen && screen.getSlotUnderMouse() != null) {
                int slot = screen.getSlotUnderMouse().getContainerSlot();
                onServer(server, s -> {
                    ServerPlayer p = player(s);
                    p.getInventory().setItem(slot, p.getInventory().getItem(0).copy());
                    p.getInventory().setItem(0, ItemStack.EMPTY);
                });
            }
        }, 10);
        capture(mc, "11_tooltip");
        step("close", () -> mc.setScreen(null), 10);

        step("done", () -> {
            LOG.info("[showcase] finished with {} failure(s); screenshots in {}", failures,
                    mc.gameDirectory.toPath().resolve("screenshots"));
            mc.stop();
        }, 0);
    }

    private static void buildStage(MinecraftServer s) {
        // The hideout: a Cartoon Bricks wall with a smooth floor in front of it.
        cmd(s, "fill -8 " + (GROUND - 1) + " -11 8 " + (GROUND - 1) + " 14 minecraft:smooth_stone");
        cmd(s, "fill -7 " + GROUND + " -10 7 " + (GROUND + 4) + " -10 cartoonhero:cartoon_bricks");
        // Villains by the wall, a lone husk on the dash line, and a ring of five around the pound spot.
        husk(s, -3.5, -7.5, "villain");
        husk(s, 3.5, -7.5, "villain");
        husk(s, 0.5, -2.5, "dash_target");
        for (Vec3 offset : List.of(new Vec3(-2.4, 0, 0), new Vec3(2.4, 0, 0), new Vec3(-1.5, 0, -2.0),
                new Vec3(1.5, 0, -2.0), new Vec3(0, 0, -2.8))) {
            husk(s, POUND_SPOT.x + offset.x, POUND_SPOT.z + offset.z, "pound_target");
        }
    }

    // ------------------------------------------------------------------ helpers

    private static void husk(MinecraftServer s, double x, double z, String tag) {
        cmd(s, String.format(Locale.ROOT,
                "summon minecraft:husk %.2f %d %.2f {NoAI:1b,PersistenceRequired:1b,Tags:[\"%s\"],Rotation:[0f,0f]}",
                x, GROUND, z, tag));
    }

    /** Number of husks with this tag that have taken damage. */
    private static long hurt(MinecraftServer s, String tag) {
        return s.overworld().getEntitiesOfClass(Husk.class, new AABB(-64, GROUND - 8, -64, 64, GROUND + 32, 64),
                h -> h.getTags().contains(tag)).stream().filter(h -> h.getHealth() < h.getMaxHealth() || !h.isAlive()).count();
    }

    private static KeyMapping keyNamed(Minecraft mc, String name) {
        for (KeyMapping key : mc.options.keyMappings) {
            if (key.getName().equals(name)) {
                return key;
            }
        }
        throw new IllegalStateException("No key binding " + name);
    }

    /** Presses or releases whatever physical key the binding is set to, as the keyboard would. */
    private static void hold(KeyMapping key, boolean down) {
        KeyMapping.set(key.getKey(), down);
    }

    private static void pose(MinecraftServer server, Vec3 at, float yaw, float pitch, int after) {
        step(String.format(Locale.ROOT, "stand at %.1f %.1f %.1f", at.x, at.y, at.z), () -> onServer(server, s -> {
            ServerPlayer p = player(s);
            p.teleportTo(s.overworld(), at.x, at.y, at.z, yaw, pitch);
            p.setDeltaMovement(Vec3.ZERO);
        }), after);
    }

    /** Clears pending toasts, lets one clean frame render, then saves it. */
    private static void capture(Minecraft mc, String name) {
        step("tidy for " + name, () -> mc.getToasts().clear(), 1);
        step("capture " + name, () -> Screenshot.grab(mc.gameDirectory, name + ".png",
                mc.getMainRenderTarget(), message -> LOG.info("[showcase] {}", message.getString())), 2);
    }

    private static void check(String what, BooleanSupplier condition) {
        step("check " + what, () -> report(what, condition.getAsBoolean()), 0);
    }

    private static void checkOnServer(MinecraftServer server, String what, Predicate<MinecraftServer> condition) {
        step("check " + what, () -> report(what, server.submit(() -> condition.test(server)).join()), 0);
    }

    private static void report(String what, boolean passed) {
        if (!passed) {
            failures++;
        }
        LOG.info("[showcase] CHECK {}: {}", what, passed ? "PASS" : "FAIL");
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

    private static ServerPlayer player(MinecraftServer s) {
        return s.getPlayerList().getPlayers().get(0);
    }

    private static void cmd(MinecraftServer s, String command) {
        CommandSourceStack source = s.createCommandSourceStack().withSuppressedOutput();
        s.getCommands().performPrefixedCommand(source, command);
    }
}

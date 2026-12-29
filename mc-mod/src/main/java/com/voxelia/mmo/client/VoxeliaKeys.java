package com.voxelia.mmo.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.voxelia.mmo.VoxeliaMMO;
import com.voxelia.mmo.network.AbilityPacket;
import com.voxelia.mmo.skill.Skill;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * Just three keybinds: open the Skills menu (K), use the selected ability (R),
 * and cycle it (G) — tap to step to the next ability, hold for the ability wheel. Everything that isn't an ability — the talent tree, the character
 * profile, the sidebar and HUD toggles — lives behind the Menu button inside the
 * Skills screen, so the mod only claims one screen key.
 */
public final class VoxeliaKeys {
    private VoxeliaKeys() {}

    private static final String CATEGORY = "key.categories.voxelia_mmo";

    public static final KeyMapping OPEN_MENU = new KeyMapping(
        "key.voxelia_mmo.menu", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K, CATEGORY);
    public static final KeyMapping USE_ABILITY = new KeyMapping(
        "key.voxelia_mmo.ability", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, CATEGORY);
    public static final KeyMapping CYCLE_ABILITY = new KeyMapping(
        "key.voxelia_mmo.cycle", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, CATEGORY);

    @EventBusSubscriber(modid = VoxeliaMMO.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ModBus {
        private ModBus() {}

        @SubscribeEvent
        public static void onRegisterKeys(RegisterKeyMappingsEvent event) {
            event.register(OPEN_MENU);
            event.register(USE_ABILITY);
            event.register(CYCLE_ABILITY);
        }
    }

    @EventBusSubscriber(modid = VoxeliaMMO.MOD_ID, value = Dist.CLIENT)
    public static final class GameBus {
        private GameBus() {}

        /** Holding the cycle key this long opens the ability wheel instead of cycling. */
        private static final long HOLD_MS = 220L;
        private static long cyclePressedAt = -1L;
        private static boolean wheelOpened;

        @SubscribeEvent
        public static void onClientTick(ClientTickEvent.Post event) {
            ClientAbilities.clientTick();
            Minecraft mc = Minecraft.getInstance();
            Player player = mc.player;
            if (player == null) return;
            ClientAbilities.ensureUsable();

            if (mc.screen == null) {
                while (OPEN_MENU.consumeClick()) mc.setScreen(new SkillsScreen());
            }

            // Cycle key: a tap steps to the next ability, a hold opens the wheel. (Opening
            // a screen releases every key, so the release after a hold never also cycles.)
            while (CYCLE_ABILITY.consumeClick()) { /* edges are read from isDown() below */ }
            boolean down = CYCLE_ABILITY.isDown();
            long now = Util.getMillis();
            if (down && cyclePressedAt < 0 && mc.screen == null) {
                cyclePressedAt = now;
                wheelOpened = false;
            } else if (down && cyclePressedAt >= 0 && !wheelOpened && mc.screen == null
                && now - cyclePressedAt >= HOLD_MS) {
                mc.setScreen(new RadialAbilityScreen(true));
                wheelOpened = true;
            } else if (!down && cyclePressedAt >= 0) {
                if (!wheelOpened && mc.screen == null) cycleWithFeedback(player);
                cyclePressedAt = -1L;
            }

            while (USE_ABILITY.consumeClick()) {
                PacketDistributor.sendToServer(new AbilityPacket(ClientAbilities.selected()));
            }
        }

        private static void cycleWithFeedback(Player player) {
            ClientAbilities.cycle(1);
            Skill sel = ClientAbilities.selectedSkill();
            player.displayClientMessage(ClientAbilities.unlocked(sel)
                ? Component.literal("Ability: " + sel.abilityName()).withStyle(ChatFormatting.AQUA)
                : Component.literal(sel.abilityName() + " unlocks at " + sel.display() + " "
                    + ClientAbilities.unlockLevel(sel)).withStyle(ChatFormatting.GRAY), true);
        }
    }
}

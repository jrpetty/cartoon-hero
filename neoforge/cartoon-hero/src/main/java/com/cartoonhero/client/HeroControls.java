package com.cartoonhero.client;

import org.lwjgl.glfw.GLFW;

import com.cartoonhero.HeroAbilities;
import com.cartoonhero.HeroAbility;
import com.cartoonhero.HeroConfig;
import com.cartoonhero.HeroData;
import com.cartoonhero.ModItems;
import com.cartoonhero.network.AbilityPayload;
import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Turns input into hero moves on the client.
 * <ul>
 *   <li><b>Double jump</b>: press jump in mid-air.</li>
 *   <li><b>Dash</b>: press the Hero Dash key (R by default); it follows your movement keys.</li>
 *   <li><b>Ground pound</b>: press sneak at least two blocks up.</li>
 * </ul>
 * Jump and sneak do nothing in mid-air in vanilla, so they are free to reuse.
 * Dash gets its own key because every vanilla sprint gesture is already taken.
 * <p>
 * Runs at the start of each client tick, before the player moves, so a move's
 * velocity takes effect the very tick the key is pressed.
 */
public final class HeroControls {
    static final KeyMapping DASH = new KeyMapping(HeroAbilities.DASH_KEY_NAME, KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, "key.categories.cartoonhero");

    private static final double DOUBLE_JUMP_VELOCITY = 0.62;
    private static final double DOUBLE_JUMP_STEER = 0.25;
    private static final double DASH_SPEED = 1.25;
    /** Speed kept on the dash's last tick, so it ends in a skid rather than a long air drift. */
    private static final double DASH_EXIT_SPEED = 0.35;
    private static final double SLAM_SPEED = 1.8;

    private static boolean jumpWasDown;
    private static boolean sneakWasDown;
    private static boolean wasHero;
    private static boolean emblemWasCooling;
    private static Vec3 dashDirection = Vec3.ZERO;

    private HeroControls() {
    }

    static void registerKeys(RegisterKeyMappingsEvent event) {
        event.register(DASH);
    }

    /** Edge tracking must not carry over into the next world (a stray "ready" chime on join). */
    static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        jumpWasDown = false;
        sneakWasDown = false;
        wasHero = false;
        emblemWasCooling = false;
    }

    static void onClientTick(ClientTickEvent.Pre event) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        // Server config values only exist while connected to a world.
        if (player == null || minecraft.isPaused() || !HeroConfig.SPEC.isLoaded()) {
            jumpWasDown = false;
            sneakWasDown = false;
            return;
        }

        if (HeroAbilities.clientTick(player)) {
            HeroCamera.shake();
        }
        noticeChanges(player);

        boolean jumpDown = minecraft.options.keyJump.isDown();
        boolean sneakDown = minecraft.options.keyShift.isDown();
        boolean dashPressed = false;
        while (DASH.consumeClick()) {
            dashPressed = true;
        }
        if (minecraft.screen == null) {
            if (jumpDown && !jumpWasDown) {
                tryDoubleJump(player);
            }
            if (sneakDown && !sneakWasDown) {
                tryGroundPound(player);
            }
            if (dashPressed) {
                tryDash(player);
            }
        }
        jumpWasDown = jumpDown;
        sneakWasDown = sneakDown;
        steerMoves(player);
    }

    /** Transform and emblem-ready moments get a little ceremony on this screen. */
    private static void noticeChanges(LocalPlayer player) {
        boolean hero = HeroAbilities.isHero(player);
        if (hero && !wasHero) {
            HeroHud.burst(HeroHud.TRANSFORM_LINES);
        }
        wasHero = hero;

        boolean cooling = player.getCooldowns().isOnCooldown(ModItems.HERO_EMBLEM.get());
        if (emblemWasCooling && !cooling) {
            HeroHud.pulseReady();
            player.playSound(SoundEvents.NOTE_BLOCK_CHIME.value(), 0.6F, 1.5F);
        }
        emblemWasCooling = cooling;
    }

    private static void tryDoubleJump(LocalPlayer player) {
        // Creative players double-tap jump to fly and elytra wearers press it mid-air
        // to glide; both of those keep the key.
        if (player.mayFly() || player.getItemBySlot(EquipmentSlot.CHEST).canElytraFly(player)) {
            return;
        }
        if (start(player, HeroAbility.DOUBLE_JUMP)) {
            Vec3 velocity = player.getDeltaMovement();
            Vec3 steer = inputDirection(player).scale(DOUBLE_JUMP_STEER);
            player.setDeltaMovement(velocity.x + steer.x, DOUBLE_JUMP_VELOCITY, velocity.z + steer.z);
        }
    }

    private static void tryGroundPound(LocalPlayer player) {
        if (!HeroAbilities.isHero(player) || player.onGround() || !clearBelow(player)) {
            return;
        }
        if (start(player, HeroAbility.GROUND_POUND)) {
            player.setDeltaMovement(Vec3.ZERO);
        }
    }

    private static void tryDash(LocalPlayer player) {
        if (start(player, HeroAbility.DASH)) {
            Vec3 direction = inputDirection(player);
            dashDirection = direction.lengthSqr() > 0 ? direction : Vec3.directionFromRotation(0, player.getYRot());
            HeroHud.burst(HeroHud.DASH_LINES);
        }
    }

    private static boolean start(LocalPlayer player, HeroAbility ability) {
        switch (HeroAbilities.predictMove(player, ability)) {
            case STARTED -> {
                PacketDistributor.sendToServer(new AbilityPayload(ability, HeroAbilities.nextSequence(player)));
                return true;
            }
            case NOT_ENOUGH_ENERGY -> {
                HeroHud.flashEmpty();
                player.playSound(SoundEvents.NOTE_BLOCK_BASS.value(), 0.7F, 0.6F);
                return false;
            }
            default -> {
                return false;
            }
        }
    }

    /** Keeps applying the velocity of moves that last several ticks. */
    private static void steerMoves(LocalPlayer player) {
        HeroData data = HeroAbilities.data(player);
        if (data.isPounding()) {
            if (data.poundTicks() < HeroAbilities.POUND_HANG_TICKS) {
                player.setDeltaMovement(Vec3.ZERO);
            } else {
                player.setDeltaMovement(0.0, Math.min(player.getDeltaMovement().y, -SLAM_SPEED), 0.0);
            }
        } else if (data.isDashing()) {
            // An air dash flies flat instead of sagging under gravity.
            double y = player.onGround() ? player.getDeltaMovement().y : Math.max(player.getDeltaMovement().y, 0.0);
            double speed = data.dashTicks() > 1 ? DASH_SPEED : DASH_EXIT_SPEED;
            player.setDeltaMovement(dashDirection.x * speed, y, dashDirection.z * speed);
        }
    }

    private static boolean clearBelow(LocalPlayer player) {
        Vec3 feet = player.position();
        ClipContext ray = new ClipContext(feet, feet.subtract(0.0, HeroAbilities.POUND_MIN_HEIGHT, 0.0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, player);
        return player.level().clip(ray).getType() == HitResult.Type.MISS;
    }

    /** The horizontal direction the movement keys point, relative to where the player faces. */
    private static Vec3 inputDirection(LocalPlayer player) {
        Options options = Minecraft.getInstance().options;
        float forward = (options.keyUp.isDown() ? 1 : 0) - (options.keyDown.isDown() ? 1 : 0);
        float strafe = (options.keyLeft.isDown() ? 1 : 0) - (options.keyRight.isDown() ? 1 : 0);
        if (forward == 0 && strafe == 0) {
            return Vec3.ZERO;
        }
        float yaw = player.getYRot() * Mth.DEG_TO_RAD;
        float sin = Mth.sin(yaw);
        float cos = Mth.cos(yaw);
        return new Vec3(strafe * cos - forward * sin, 0.0, forward * cos + strafe * sin).normalize();
    }
}

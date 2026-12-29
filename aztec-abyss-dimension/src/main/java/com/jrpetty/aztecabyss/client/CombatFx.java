package com.jrpetty.aztecabyss.client;

import com.jrpetty.aztecabyss.AztecAbyssConstants;
import com.jrpetty.aztecabyss.client.model.BossRig;
import com.jrpetty.aztecabyss.network.CombatFeedPayload;
import com.jrpetty.aztecabyss.network.CuePayload;
import com.jrpetty.aztecabyss.registry.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/**
 * What a hit feels like.
 *
 * <p>The number it did, coming off the thing it was done to; a mark on the
 * crosshair and a sound that says which kind of hit it was; a count that climbs
 * while the killing is quick; and, when something heavy lands, the ground.
 *
 * <p>All of it hangs off two small messages and none of it is needed to play:
 * hiding the HUD hides the numbers, and the game's own Distortion Effects
 * slider scales the shaking, down to none.
 */
@EventBusSubscriber(modid = AztecAbyssConstants.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.GAME)
public final class CombatFx {

    /** One number in the air. */
    private static final class Pop {
        final String text;
        final int colour;
        final float size;
        final float dx;
        final float dy;
        final Vec3 at;
        int age;

        Pop(String text, int colour, float size, Vec3 at, float dx, float dy) {
            this.text = text;
            this.colour = colour;
            this.size = size;
            this.at = at;
            this.dx = dx;
            this.dy = dy;
        }
    }

    private static final int POP_LIFE = 26;
    private static final int MOST_POPS = 60;
    /** How long a streak waits for the next kill, in ticks. */
    private static final int STREAK_WINDOW = 90;

    /** What a streak is called, by how many. Each is something the Mexica had a word for. */
    private static final int[] STREAK_AT = {3, 6, 10, 16, 25, 40, 60};
    private static final String[] STREAK_NAME = {"OFFERING", "TRIBUTE", "SACRIFICE", "SLAUGHTER", "HECATOMB",
            "FLOWER WAR", "THE SUN IS FED"};

    private static final Deque<Pop> POPS = new ArrayDeque<>();
    private static final Random RNG = new Random();
    private static final Matrix4f VIEW = new Matrix4f();
    private static final Matrix4f PROJECTION = new Matrix4f();
    private static Vec3 eye = Vec3.ZERO;

    private static int markTicks;
    private static int markColour;
    private static boolean markKill;
    private static int streak;
    private static int streakTicks;
    private static int calloutTicks;
    private static String callout = "";
    private static float trauma;
    private static int soundTick = -1;
    private static int clock;

    private CombatFx() {
    }

    // ------------------------------------------------------------------
    // From the server
    // ------------------------------------------------------------------

    public static void feed(CombatFeedPayload payload) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        List<Integer> hits = payload.hits();
        boolean anyCrit = false;
        boolean anyKill = false;
        boolean own = false;
        for (int i = 0; i + 1 < hits.size(); i += 2) {
            int flags = CombatFeedPayload.flags(hits.get(i + 1));
            float damage = CombatFeedPayload.damage(hits.get(i + 1));
            boolean crit = (flags & CombatFeedPayload.CRIT) != 0;
            boolean kill = (flags & CombatFeedPayload.KILL) != 0;
            boolean echo = (flags & CombatFeedPayload.ECHO) != 0;
            boolean head = (flags & CombatFeedPayload.HEAD) != 0;
            anyCrit |= crit || head;
            anyKill |= kill;
            own |= !echo;
            if (kill) {
                killed();
            }
            Entity e = mc.level.getEntity(hits.get(i));
            if (e == null) {
                continue;
            }
            Vec3 at = e.position().add(0, e.getBbHeight() * (head ? 0.98 : 0.80), 0);
            String text = damage >= 900 ? "SLAIN" : damage >= 10 ? String.valueOf(Math.round(damage))
                    : String.valueOf(Math.round(damage * 2) / 2.0f).replace(".0", "");
            int colour = crit ? 0xFFFFC94A : head ? 0xFFFF8A5A : echo ? 0xFF8FD8FF : 0xFFF4F0E4;
            float size = (crit ? 1.55f : head ? 1.30f : echo ? 0.85f : 1.0f) * (kill ? 1.18f : 1.0f);
            if (POPS.size() >= MOST_POPS) {
                POPS.pollFirst();
            }
            POPS.addLast(new Pop(crit ? text + "!" : text, colour, size, at,
                    (RNG.nextFloat() - 0.5f) * 30.0f, -10.0f - RNG.nextFloat() * 10.0f));
        }
        if (own || anyKill) {
            markTicks = anyKill ? 9 : 6;
            markKill = anyKill;
            markColour = anyKill ? 0xFFFF4A3C : anyCrit ? 0xFFFFC94A : 0xFFFFFFFF;
        }
        if (soundTick != clock) {
            soundTick = clock;
            if (anyKill) {
                play(ModSounds.KILL.get(), Math.min(1.7f, 0.92f + streak * 0.022f), 0.60f);
            } else if (anyCrit) {
                play(ModSounds.CRIT.get(), 1.0f + RNG.nextFloat() * 0.1f, 0.55f);
            } else if (own) {
                play(ModSounds.HIT.get(), 0.94f + RNG.nextFloat() * 0.14f, 0.40f);
            }
        }
    }

    private static void killed() {
        streak++;
        streakTicks = STREAK_WINDOW;
        for (int i = 0; i < STREAK_AT.length; i++) {
            if (streak == STREAK_AT[i]) {
                callout = STREAK_NAME[i];
                calloutTicks = 46;
                play(ModSounds.STREAK.get(), 0.84f + i * 0.09f, 0.75f);
                shake(0.12f + i * 0.03f);
            }
        }
    }

    public static void cue(CuePayload cue) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        BossRig.cue(cue.entityId(), cue.cue(), cue.ticks());
        double far = mc.player.position().distanceTo(new Vec3(cue.x(), cue.y(), cue.z()));
        // Felt in full up close and gone by sixty blocks; a boss is felt everywhere.
        boolean everywhere = cue.cue() == CuePayload.BOSS_ARRIVES || cue.cue() == CuePayload.BOSS_FALLS
                || cue.cue() == CuePayload.BOSS_ENRAGE;
        float near = everywhere ? 0.8f : (float) Mth.clamp(1.15 - far / 48.0, 0.0, 1.0);
        shake(cue.strength() * near);
        switch (cue.cue()) {
            case CuePayload.BOSS_ARRIVES, CuePayload.BOSS_FALLS, CuePayload.NOVA -> AbyssMood.flash(1.0f);
            case CuePayload.BOSS_ENRAGE -> AbyssMood.flash(0.8f);
            case CuePayload.LIGHTNING -> AbyssMood.flash(0.35f);
            default -> {
            }
        }
    }

    /** Shakes the camera: 0 for nothing, 1 for a slam under your feet. */
    public static void shake(float strength) {
        trauma = Math.min(1.0f, Math.max(trauma, strength) + strength * 0.15f);
    }

    private static void play(SoundEvent sound, float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
    }

    // ------------------------------------------------------------------
    // Time
    // ------------------------------------------------------------------

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        if (Minecraft.getInstance().isPaused()) {
            return;
        }
        clock++;
        for (Iterator<Pop> it = POPS.iterator(); it.hasNext(); ) {
            if (++it.next().age > POP_LIFE) {
                it.remove();
            }
        }
        markTicks = Math.max(0, markTicks - 1);
        calloutTicks = Math.max(0, calloutTicks - 1);
        if (streakTicks > 0 && --streakTicks == 0) {
            streak = 0;
        }
        trauma = Math.max(0.0f, trauma * 0.90f - 0.008f);
    }

    @SubscribeEvent
    public static void onCamera(ViewportEvent.ComputeCameraAngles event) {
        if (trauma <= 0.01f) {
            return;
        }
        float scale = Minecraft.getInstance().options.screenEffectScale().get().floatValue();
        float k = trauma * trauma * scale;
        float t = (float) (clock + event.getPartialTick()) * 1.9f;
        event.setPitch(event.getPitch() + k * 3.6f * wobble(t, 0.0f));
        event.setYaw(event.getYaw() + k * 3.0f * wobble(t, 11.0f));
        event.setRoll(event.getRoll() + k * 4.6f * wobble(t, 23.0f));
    }

    /** Smooth enough to read as weight rather than as a stutter. */
    private static float wobble(float t, float seed) {
        return 0.6f * Mth.sin(t + seed) + 0.4f * Mth.sin(t * 2.31f + seed * 1.7f);
    }

    /** Remembers where the camera was, so a point in the world can be found on the screen. */
    @SubscribeEvent
    public static void onLevelRendered(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            VIEW.set(event.getModelViewMatrix());
            PROJECTION.set(event.getProjectionMatrix());
            eye = event.getCamera().getPosition();
        }
    }

    // ------------------------------------------------------------------
    // Drawing
    // ------------------------------------------------------------------

    @SubscribeEvent
    public static void onGui(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || !ClientAbyssState.isHudVisible()) {
            return;
        }
        GuiGraphics g = event.getGuiGraphics();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Font font = mc.font;
        for (Pop p : POPS) {
            drawPop(g, font, p, partial);
        }
        int cx = g.guiWidth() / 2;
        int cy = g.guiHeight() / 2;
        if (markTicks > 0 && mc.screen == null && mc.options.getCameraType().isFirstPerson()) {
            float t = (markTicks - partial) / (markKill ? 9.0f : 6.0f);
            drawMark(g, cx, cy, Mth.clamp(t, 0.0f, 1.0f));
        }
        if (streak >= STREAK_AT[0] && mc.screen == null) {
            drawStreak(g, font, cx, cy + 34, partial);
        }
    }

    private static void drawPop(GuiGraphics g, Font font, Pop p, float partial) {
        float t = (p.age + partial) / POP_LIFE;
        Vec3 d = p.at.subtract(eye);
        Vector4f v = new Vector4f((float) d.x, (float) d.y, (float) d.z, 1.0f).mul(VIEW).mul(PROJECTION);
        if (v.w <= 0.05f) {
            return;
        }
        float x = (v.x / v.w * 0.5f + 0.5f) * g.guiWidth();
        float y = (0.5f - v.y / v.w * 0.5f) * g.guiHeight();
        // Out fast, then hanging; big on the first frame and settling, like a stamp.
        float out = 1.0f - (1.0f - t) * (1.0f - t) * (1.0f - t);
        float punch = 1.0f + 0.75f * Math.max(0.0f, 1.0f - t * 6.5f);
        float dist = Mth.clamp(9.0f / Math.max(3.0f, v.w), 0.55f, 1.15f);
        float scale = p.size * punch * dist;
        int alpha = Math.round(255 * Mth.clamp((1.0f - t) * 3.0f, 0.0f, 1.0f));
        if (alpha < 8) {
            return;
        }
        g.pose().pushPose();
        g.pose().translate(x + p.dx * out, y + p.dy * out * 1.6f, 10.0f);
        g.pose().scale(scale, scale, 1.0f);
        int w = font.width(p.text);
        int black = alpha << 24;
        // Outlined by hand: a drop shadow alone is lost against a lit wall.
        for (int[] o : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
            g.drawString(font, p.text, -w / 2 + o[0], -4 + o[1], black, false);
        }
        g.drawString(font, p.text, -w / 2, -4, alpha << 24 | (p.colour & 0xFFFFFF), false);
        g.pose().popPose();
    }

    private static void drawMark(GuiGraphics g, int cx, int cy, float t) {
        int colour = Math.round(255 * Math.min(1.0f, t * 1.6f)) << 24 | (markColour & 0xFFFFFF);
        int inner = 4 + Math.round((1.0f - t) * (markKill ? 5 : 2));
        int len = markKill ? 5 : 4;
        for (int i = 0; i < len; i++) {
            int o = inner + i;
            g.fill(cx - o - 1, cy - o - 1, cx - o, cy - o, colour);
            g.fill(cx + o, cy - o - 1, cx + o + 1, cy - o, colour);
            g.fill(cx - o - 1, cy + o, cx - o, cy + o + 1, colour);
            g.fill(cx + o, cy + o, cx + o + 1, cy + o + 1, colour);
        }
    }

    private static void drawStreak(GuiGraphics g, Font font, int cx, int y, float partial) {
        float left = Mth.clamp((streakTicks - partial) / STREAK_WINDOW, 0.0f, 1.0f);
        int heat = UiKit.lerp(0xFFFFE9A8, 0xFFFF4A2A, Math.min(1.0f, streak / 32.0f));
        int alpha = Math.round(255 * Math.min(1.0f, left * 4.0f));
        if (alpha < 10) {
            return;
        }
        String count = "×" + streak;
        float punch = 1.35f + (calloutTicks > 40 ? (calloutTicks - 40) * 0.07f : 0.0f);
        UiKit.big(g, font, Component.literal(count).withStyle(s -> s.withBold(true)), cx, y, punch,
                alpha << 24 | (heat & 0xFFFFFF));
        g.fill(cx - 22, y + 15, cx + 22, y + 17, Math.round(alpha * 0.45f) << 24);
        g.fill(cx - Math.round(22 * left), y + 15, cx + Math.round(22 * left), y + 17, alpha << 24 | (heat & 0xFFFFFF));
        if (calloutTicks > 0) {
            float t = (calloutTicks - partial) / 46.0f;
            int a = Math.round(255 * Mth.clamp(t * 3.0f, 0.0f, 1.0f));
            if (a >= 10) {
                float s = 1.0f + 0.55f * Math.max(0.0f, t * 5.0f - 4.0f);
                UiKit.big(g, font, Component.literal(callout).withStyle(st -> st.withBold(true)), cx, y + 21, s,
                        a << 24 | 0xFFC94A);
            }
        }
    }
}

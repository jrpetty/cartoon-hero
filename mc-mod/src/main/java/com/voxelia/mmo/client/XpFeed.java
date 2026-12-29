package com.voxelia.mmo.client;

import com.voxelia.mmo.VoxeliaMMO;
import com.voxelia.mmo.skill.Skill;
import com.voxelia.mmo.skill.SkillCurve;
import net.minecraft.Util;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/**
 * Watches the synced skill XP and turns changes into feedback: recent gains (the XP
 * popup and the HUD's "+N" flash), level-ups, and eased bar fills so every XP bar in
 * the mod glides instead of jumping. Losses (the death penalty) and the first sync
 * after joining are absorbed silently.
 */
@EventBusSubscriber(modid = VoxeliaMMO.MOD_ID, value = Dist.CLIENT)
public final class XpFeed {
    private XpFeed() {}

    private static final int N = Skill.values().length;

    /** A skill's recent gain: how much, when it last grew, and any level-up in the run. */
    public record Gain(Skill skill, int amount, long lastMs, int fromLevel, int toLevel, long levelUpMs) {}

    private static final int[] lastXp = new int[N];
    private static final int[] runAmount = new int[N];
    private static final int[] runFromLevel = new int[N];
    private static final long[] lastGainMs = new long[N];
    private static final int[] levelTo = new int[N];
    private static final long[] levelUpMs = new long[N];
    private static boolean seeded;
    private static long seededAt;
    private static boolean welcomed;

    /** How long a run of gains stays "recent" after the last gain. */
    public static final long RUN_MS = 3000L;

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        if (!ClientSkillData.hasData()) {
            seeded = false; // a fresh world/character re-seeds without ghost gains
            return;
        }
        long now = Util.getMillis();
        if (!seeded) {
            for (Skill s : Skill.values()) {
                lastXp[s.ordinal()] = ClientSkillData.xp(s);
                runAmount[s.ordinal()] = 0;
                lastGainMs[s.ordinal()] = 0L;
                levelUpMs[s.ordinal()] = 0L;
            }
            seeded = true;
            seededAt = now;
            return;
        }
        for (Skill s : Skill.values()) {
            int i = s.ordinal();
            int xp = ClientSkillData.xp(s);
            if (xp == lastXp[i]) continue;
            if (xp > lastXp[i]) {
                int before = SkillCurve.levelForXp(lastXp[i]);
                int after = SkillCurve.levelForXp(xp);
                if (after - before > 3) { // an admin grant or a proxy switching servers, not play
                    lastXp[i] = xp;
                    continue;
                }
                if (now - lastGainMs[i] > RUN_MS) { // a new run of gains
                    runAmount[i] = 0;
                    runFromLevel[i] = before;
                }
                runAmount[i] += xp - lastXp[i];
                lastGainMs[i] = now;
                if (after > before) {
                    levelTo[i] = after;
                    levelUpMs[i] = now;
                }
            } else {
                lastGainMs[i] = 0L; // a loss ends any running gain display
                runAmount[i] = 0;
            }
            lastXp[i] = xp;
        }
        maybeWelcome(now);
    }

    /** Forgets everything (on disconnect), so the next world starts clean. */
    public static void reset() {
        seeded = false;
        welcomed = false;
        Arrays.fill(lastGainMs, 0L);
        Arrays.fill(runAmount, 0);
        Arrays.fill(levelUpMs, 0L);
        Arrays.fill(shownLevel, 0);
        Arrays.fill(shownFrac, 0f);
    }

    /** First steps: a new character gets one friendly toast pointing at the Skills key. */
    private static void maybeWelcome(long now) {
        if (welcomed || now - seededAt < 4000L) return;
        welcomed = true;
        int total = 0;
        for (Skill s : Skill.values()) total += ClientSkillData.xp(s);
        if (total > 0) return;
        String key = VoxeliaUi.trim(net.minecraft.client.Minecraft.getInstance().font,
            VoxeliaKeys.OPEN_MENU.getTranslatedKeyMessage().getString(), 40);
        MilestoneToasts.tip("Welcome to Voxelia", "Everything trains a skill  ·  press [" + key + "]",
            SkillIcons.character(), 0xFFCE54);
    }

    /** Skills that gained XP within the last {@link #RUN_MS}, most recent last. */
    public static List<Gain> recent() {
        long now = Util.getMillis();
        List<Gain> out = new ArrayList<>();
        for (Skill s : Skill.values()) {
            int i = s.ordinal();
            if (lastGainMs[i] > 0 && now - lastGainMs[i] <= RUN_MS + 600L && runAmount[i] > 0) {
                out.add(new Gain(s, runAmount[i], lastGainMs[i], runFromLevel[i], levelTo[i], levelUpMs[i]));
            }
        }
        out.sort(Comparator.comparingLong(Gain::lastMs));
        return out;
    }

    /** The current run's gain for one skill, or 0 if it hasn't gained recently. */
    public static int recentGain(Skill s, long withinMs) {
        int i = s.ordinal();
        return lastGainMs[i] > 0 && Util.getMillis() - lastGainMs[i] <= withinMs ? runAmount[i] : 0;
    }

    /** When the skill last gained XP (0 if never this session). */
    public static long lastGainMs(Skill s) {
        return lastGainMs[s.ordinal()];
    }

    // ── eased bar fill, shared by every XP bar ──────────────────────────────

    private static final float[] shownFrac = new float[N];
    private static final int[] shownLevel = new int[N];
    private static final long[] lastAnim = new long[N];

    /**
     * The fraction of the current level to draw for a skill's bar, eased toward the
     * real value. On a level-up it fills to the end, then starts again from empty.
     * Safe to call several times a frame; a big jump (an admin grant) just snaps.
     */
    public static float smoothFraction(Skill s) {
        int i = s.ordinal();
        int xp = ClientSkillData.xp(s);
        int level = SkillCurve.levelForXp(xp);
        int span = SkillCurve.xpToNext(xp);
        float target = span > 0 ? (float) SkillCurve.xpIntoLevel(xp) / span : 1f;
        long now = Util.getMillis();
        float dt = Math.min(0.1f, (now - lastAnim[i]) / 1000f);
        lastAnim[i] = now;

        if (shownLevel[i] == 0 || level < shownLevel[i] || level - shownLevel[i] > 2) {
            shownLevel[i] = level; // first frame, a loss, or a huge jump: no animation
            shownFrac[i] = target;
            return target;
        }
        if (level > shownLevel[i]) { // run out to the end of the old level first
            shownFrac[i] = Math.min(1f, shownFrac[i] + dt * 3.5f);
            if (shownFrac[i] >= 1f) {
                shownLevel[i]++;
                shownFrac[i] = 0f;
            }
            return shownLevel[i] < level ? Math.min(1f, shownFrac[i]) : shownFrac[i];
        }
        shownFrac[i] += (target - shownFrac[i]) * Math.min(1f, dt * 9f);
        if (Math.abs(target - shownFrac[i]) < 0.002f) shownFrac[i] = target;
        return shownFrac[i];
    }
}

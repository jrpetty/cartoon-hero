package com.voxelia.mmo.client;

import com.voxelia.mmo.progression.Milestones;
import com.voxelia.mmo.skill.Skill;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Client-side queue of toasts, newest last: perk unlocks from the server, plus the
 * odd client tip (the first-join welcome). Drawn by {@link MilestoneToastOverlay}.
 */
public final class MilestoneToasts {
    private MilestoneToasts() {}

    /** Fade in, hold, fade out. */
    public static final long DURATION_MS = 4600L;
    private static final int MAX_SHOWN = 3;

    /** What a toast shows: a gold title, a muted line under it, an icon and an accent colour. */
    public record Toast(String title, String blurb, ItemStack icon, int accent, long start) {
        Toast withStart(long newStart) { return new Toast(title, blurb, icon, accent, newStart); }
    }

    private static final List<Toast> ACTIVE = new ArrayList<>();

    /** Called from the packet handler on the client thread. */
    public static void trigger(int skillOrdinal, int kindOrdinal, int level) {
        Skill[] skills = Skill.values();
        Milestones.Kind[] kinds = Milestones.Kind.values();
        if (skillOrdinal < 0 || skillOrdinal >= skills.length) return;
        if (kindOrdinal < 0 || kindOrdinal >= kinds.length) return;

        // Stagger arrivals so two unlocks on one level-up don't land on top of each other.
        long start = startBase();
        for (Toast t : ACTIVE) start = Math.max(start, t.start() + 400L);
        Skill skill = skills[skillOrdinal];
        Milestones.Kind kind = kinds[kindOrdinal];
        ACTIVE.add(new Toast(MilestoneToastOverlay.title(skill, kind),
            MilestoneToastOverlay.blurb(Minecraft.getInstance().font, skill, kind, level),
            SkillIcons.of(skill), skill.color(), start));
    }

    private static long heldSince = -1;

    /** Freezes every toast's clock — called while a Voxelia screen covers them. */
    public static void hold() {
        if (heldSince < 0) heldSince = Util.getMillis();
    }

    /** Resumes after {@link #hold()}, so a toast you couldn't see still gets its full run. */
    public static void release() {
        if (heldSince < 0) return;
        long paused = Util.getMillis() - heldSince;
        heldSince = -1;
        ACTIVE.replaceAll(t -> t.withStart(t.start() + paused));
    }

    /**
     * Where a new toast's clock starts. While the queue is held (a Voxelia screen is
     * open) it starts at the moment the hold began, so release() — which shifts every
     * toast by the whole hold — puts it on screen right as the screen closes, not as
     * long after as the screen had been open before it arrived.
     */
    private static long startBase() {
        return heldSince >= 0 ? heldSince : Util.getMillis();
    }

    /** Forgets everything (on disconnect), so old toasts can't replay in the next world. */
    public static void reset() {
        ACTIVE.clear();
        heldSince = -1;
    }

    /** A client-side tip in the same chrome (the first-join welcome). */
    public static void tip(String title, String blurb, ItemStack icon, int accentRgb) {
        long start = startBase();
        for (Toast t : ACTIVE) start = Math.max(start, t.start() + 400L);
        ACTIVE.add(new Toast(title, blurb, icon, accentRgb, start));
    }

    /** Live toasts, oldest first, expired ones dropped. */
    public static List<Toast> active() {
        long now = Util.getMillis();
        ACTIVE.removeIf(t -> now - t.start() > DURATION_MS);
        if (ACTIVE.size() <= MAX_SHOWN) return ACTIVE;
        return ACTIVE.subList(ACTIVE.size() - MAX_SHOWN, ACTIVE.size());
    }

    /** 0..1 fade envelope for one toast, or -1 if it hasn't started or is finished. */
    public static float alpha(Toast toast) {
        long dt = Util.getMillis() - toast.start();
        if (dt < 0 || dt > DURATION_MS) return -1f;
        if (dt < 220L) return dt / 220f;
        if (dt > DURATION_MS - 420L) return (DURATION_MS - dt) / 420f;
        return 1f;
    }
}

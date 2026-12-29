package com.jrpetty.aztecabyss.client.model;

import com.jrpetty.aztecabyss.network.CuePayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

import java.util.HashMap;
import java.util.Map;

/**
 * A boss's body, and its memory of what the server last said it was doing.
 *
 * <p>The vanilla mob inside only ever tells the client "it attacked". The moves
 * that make a boss fight - the wind-up you are meant to read and get clear of,
 * the slam, the roar - are the server's own, so it announces them as cues and
 * they are kept here by entity until they have played out.
 */
public abstract class BossRig extends CreatureRig {

    private record Cue(int what, long start, int ticks) {
    }

    private static final Map<Integer, Cue> CUES = new HashMap<>();
    private static final Map<Integer, Boolean> ENRAGED = new HashMap<>();

    protected BossRig(ModelPart root, String name, float size) {
        super(root, name, size);
    }

    public static void cue(int entityId, int what, int ticks) {
        var level = Minecraft.getInstance().level;
        if (level == null || entityId < 0) {
            return;
        }
        if (what == CuePayload.BOSS_ARRIVES) {
            CUES.clear();
            ENRAGED.clear();
        }
        if (what == CuePayload.BOSS_ENRAGE) {
            ENRAGED.put(entityId, true);
        }
        CUES.put(entityId, new Cue(what, level.getGameTime(), Math.max(1, ticks)));
    }

    protected static boolean enraged(Frame f) {
        return ENRAGED.getOrDefault(f.entity().getId(), false);
    }

    /** How far through a cue this boss is, 0 to 1; -1 when it is not playing. */
    protected static float progress(Frame f, int what) {
        Cue c = CUES.get(f.entity().getId());
        if (c == null || c.what != what) {
            return -1.0f;
        }
        float t = (f.entity().level().getGameTime() - c.start + f.partial()) / c.ticks;
        return t >= 0.0f && t <= 1.0f ? t : -1.0f;
    }

    /** The weight a held pose has while its cue plays: quickly in, slowly out. */
    protected static float hold(float t) {
        return t < 0.0f ? 0.0f : smooth(t / 0.18f) * smooth((1.0f - t) / 0.35f);
    }

    protected static float wave(float age, float speed, float offset) {
        return Mth.sin(age * speed + offset);
    }
}

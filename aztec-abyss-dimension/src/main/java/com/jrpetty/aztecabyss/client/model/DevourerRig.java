package com.jrpetty.aztecabyss.client.model;

import com.jrpetty.aztecabyss.network.CuePayload;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.monster.warden.Warden;

/**
 * The Devourer - Mictlantecuhtli, lord of the dead.
 *
 * <p>It does not walk. It hangs a hand's width off the ground with its robe
 * trailing and drifts, which is a quieter and much worse thing to have come
 * towards you than footsteps.
 */
public final class DevourerRig extends BossRig {

    public DevourerRig(ModelPart root) {
        super(root, "devourer", 0.84f);
    }

    @Override
    protected void animate(Frame f) {
        float age = f.age();
        float amt = f.swingAmount();
        boolean mad = enraged(f);
        float quick = mad ? 1.7f : 1.0f;

        ModelPart torso = part("torso");
        ModelPart head = part("torso/head");
        ModelPart jaw = part("torso/head/jaw");
        ModelPart armR = part("torso/armR");
        ModelPart armL = part("torso/armL");
        ModelPart foreR = part("torso/armR/foreR");
        ModelPart foreL = part("torso/armL/foreL");
        ModelPart handR = part("torso/armR/foreR/handR");
        ModelPart handL = part("torso/armL/foreL/handL");

        float breath = wave(age, 0.055f * quick, 0.0f);
        torso.xRot += 0.06f + amt * 0.26f + breath * 0.02f;
        torso.zRot += wave(age, 0.031f, 0.7f) * 0.03f;
        head.yRot += f.headYaw() * 0.85f;
        head.xRot += f.headPitch() * 0.7f - amt * 0.16f;
        head.zRot += wave(age, 0.043f, 2.0f) * 0.06f;
        jaw.xRot += 0.06f + Math.max(0.0f, wave(age, 0.19f * quick, 0.0f) * wave(age, 0.047f, 1.0f)) * 0.30f;

        // The arms hang wide, fingers never quite still.
        armR.xRot -= 0.16f + breath * 0.05f;
        armL.xRot -= 0.16f - breath * 0.05f;
        armR.zRot += 0.08f + wave(age, 0.05f, 0.0f) * 0.05f;
        armL.zRot -= 0.08f + wave(age, 0.05f, 1.1f) * 0.05f;
        handR.xRot += wave(age, 0.12f * quick, 0.4f) * 0.16f;
        handL.xRot += wave(age, 0.12f * quick, 2.1f) * 0.16f;

        // Cloth in water.
        part("torso/robeF").xRot += amt * 0.36f + wave(age, 0.07f, 0.0f) * 0.05f;
        part("torso/robeB").xRot += amt * 0.40f + 0.05f + wave(age, 0.06f, 0.9f) * 0.05f;
        part("torso/robeSR").zRot += 0.05f + wave(age, 0.065f, 1.8f) * 0.05f;
        part("torso/robeSL").zRot -= 0.05f + wave(age, 0.065f, 2.6f) * 0.05f;
        part("legR").xRot += 0.18f + amt * 0.42f + wave(age, 0.05f, 0.3f) * 0.05f;
        part("legL").xRot += 0.26f + amt * 0.46f + wave(age, 0.05f, 1.6f) * 0.05f;
        for (int i = 0; i < 11; i++) {
            part("torso/head/crest/plume" + i).xRot += wave(age, 0.07f, i * 0.7f) * 0.05f + amt * 0.09f;
        }

        ModelPart heart = part("torso/heart");
        float beat = 1.0f + 0.16f * (float) Math.pow(Math.max(0.0f, wave(age, 0.21f * quick, 0.0f)), 4);
        heart.xScale = heart.yScale = heart.zScale = beat;
        heart.yRot = age * 0.03f;

        // An ordinary hit: one long rake, right then left with the clock.
        if (f.entity() instanceof Warden w) {
            w.attackAnimationState.updateTime(age, 1.0f);
            if (w.attackAnimationState.isStarted()) {
                float t = w.attackAnimationState.getAccumulatedTime() / 650.0f;
                if (t <= 1.0f) {
                    float wind = smooth(t / 0.30f) * (1.0f - strike((t - 0.30f) / 0.30f));
                    float cut = strike((t - 0.30f) / 0.30f) * smooth((1.0f - t) / 0.30f);
                    armR.xRot += -2.20f * wind - 1.35f * cut;
                    armR.yRot += 0.70f * wind - 0.85f * cut;
                    foreR.xRot += 0.25f * wind + 0.40f * cut;
                    torso.yRot += 0.45f * wind - 0.55f * cut;
                    jaw.xRot += 0.55f * (wind + cut);
                }
            }
        }

        float up = progress(f, CuePayload.BOSS_WINDUP);
        if (up >= 0.0f) {
            reach(torso, head, jaw, armR, armL, foreR, foreL, smooth(up / 0.45f), Mth.sin(age * 2.6f) * 0.03f);
        }
        float down = progress(f, CuePayload.BOSS_SLAM);
        if (down >= 0.0f) {
            float fall = strike(down / 0.20f);
            float out = smooth((1.0f - down) / 0.40f);
            reach(torso, head, jaw, armR, armL, foreR, foreL, (1.0f - fall) * out, 0.0f);
            torso.xRot += 0.80f * fall * out;
            armR.xRot -= 1.35f * fall * out;
            armL.xRot -= 1.35f * fall * out;
            foreR.xRot += 0.50f * fall * out;
            foreL.xRot += 0.50f * fall * out;
            head.xRot -= 0.60f * fall * out;
            jaw.xRot += 0.60f * fall * out;
        }
        // Casting: palms up at its sides, the dead called through the floor.
        float cast = hold(progress(f, CuePayload.BOSS_CAST));
        if (cast > 0.0f) {
            armR.xRot -= 0.95f * cast;
            armL.xRot -= 0.95f * cast;
            armR.zRot += 0.70f * cast;
            armL.zRot -= 0.70f * cast;
            foreR.xRot -= 0.80f * cast;
            foreL.xRot -= 0.80f * cast;
            head.xRot -= 0.30f * cast;
            torso.y -= 3.0f * cast;
        }
        float roar = hold(Math.max(progress(f, CuePayload.BOSS_ROAR),
                Math.max(progress(f, CuePayload.BOSS_ARRIVES), progress(f, CuePayload.BOSS_ENRAGE))));
        if (roar > 0.0f) {
            torso.xRot -= 0.30f * roar;
            head.xRot -= 0.45f * roar;
            head.zRot += Mth.sin(age * 2.1f) * 0.05f * roar;
            jaw.xRot += 0.85f * roar;
            armR.zRot += 1.20f * roar;
            armL.zRot -= 1.20f * roar;
            armR.xRot -= 0.25f * roar;
            armL.xRot -= 0.25f * roar;
        }

        if (f.death() > 0.0f) {
            // It comes apart: everything that was hanging, drops.
            float t = smooth(f.death());
            head.y += 16.0f * t * t;
            head.zRot += 1.10f * t;
            jaw.xRot += 1.0f * t;
            armR.y += 20.0f * t * t;
            armL.y += 17.0f * t * t;
            armR.zRot += 0.9f * t;
            armL.zRot -= 0.8f * t;
            torso.y += 9.0f * t;
            torso.xRot += 0.45f * t;
            heart.xScale = heart.yScale = heart.zScale = Math.max(0.01f, 1.0f + 1.8f * Mth.sin(t * Mth.PI) - t);
        }
    }

    private static void reach(ModelPart torso, ModelPart head, ModelPart jaw, ModelPart armR, ModelPart armL,
                              ModelPart foreR, ModelPart foreL, float k, float shake) {
        torso.xRot -= 0.30f * k;
        torso.zRot += shake;
        torso.y -= 4.0f * k;
        head.xRot += 0.20f * k;
        jaw.xRot += 0.60f * k;
        armR.xRot -= 2.50f * k;
        armL.xRot -= 2.50f * k;
        armR.zRot += 0.35f * k + shake;
        armL.zRot -= 0.35f * k - shake;
        foreR.xRot += 0.30f * k;
        foreL.xRot += 0.30f * k;
    }

    @Override
    protected float burn(Frame f) {
        float base = enraged(f) ? 1.0f : 0.78f + 0.22f * Mth.sin(f.age() * 0.12f);
        float up = progress(f, CuePayload.BOSS_WINDUP);
        return (up >= 0.0f ? 0.7f + 0.3f * up : base) * (1.0f - f.death() * f.death());
    }

    @Override
    protected void place(PoseStack pose, Frame f) {
        float hover = (0.26f + 0.09f * Mth.sin(f.age() * 0.055f)) * (1.0f - f.death());
        pose.translate(0.0f, hover, 0.0f);
    }
}

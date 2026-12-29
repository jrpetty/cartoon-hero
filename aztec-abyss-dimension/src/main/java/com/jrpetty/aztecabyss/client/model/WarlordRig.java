package com.jrpetty.aztecabyss.client.model;

import com.jrpetty.aztecabyss.network.CuePayload;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.monster.Ravager;

/** The Obsidian Warlord: slow feet, a great weight of blade, and a shield it does not need. */
public final class WarlordRig extends BossRig {

    public WarlordRig(ModelPart root) {
        super(root, "warlord", 0.78f);
    }

    @Override
    protected void animate(Frame f) {
        float age = f.age();
        float amt = f.swingAmount();
        float walk = f.swing() * 0.62f;
        boolean mad = enraged(f);

        ModelPart torso = part("torso");
        ModelPart head = part("torso/head");
        ModelPart jaw = part("torso/head/jaw");
        ModelPart armR = part("torso/armR");
        ModelPart foreR = part("torso/armR/foreR");
        ModelPart weapon = part("torso/armR/foreR/weapon");
        ModelPart armL = part("torso/armL");
        ModelPart foreL = part("torso/armL/foreL");
        ModelPart legR = part("legR");
        ModelPart legL = part("legL");

        // Breathing, and the blade's tip dragged low beside it.
        float breath = wave(age, mad ? 0.16f : 0.075f, 0.0f);
        torso.xRot += 0.05f + breath * 0.018f + (mad ? 0.14f : 0.0f);
        armR.zRot += breath * 0.02f;
        armL.zRot -= breath * 0.02f;
        weapon.xRot += 0.66f;
        weapon.yRot += 0.16f;
        jaw.xRot += breath * 0.05f + (mad ? 0.16f : 0.0f);

        // A walk with weight in it: the hips roll, the shoulders answer.
        float step = Mth.sin(walk);
        legR.xRot += step * amt * 0.85f;
        legL.xRot -= step * amt * 0.85f;
        part("legR/shinR").xRot += Math.max(0.0f, -Mth.cos(walk)) * amt * 0.75f;
        part("legL/shinL").xRot += Math.max(0.0f, Mth.cos(walk)) * amt * 0.75f;
        torso.y += Math.abs(Mth.cos(walk)) * amt * 1.4f;
        torso.yRot += step * amt * 0.13f;
        torso.zRot += Mth.cos(walk) * amt * 0.035f;
        armR.xRot -= step * amt * 0.32f;
        armL.xRot += step * amt * 0.42f;
        part("torso/loin").xRot += -Math.abs(step) * amt * 0.45f + wave(age, 0.06f, 1.0f) * 0.03f;
        part("torso/tail").xRot += Math.abs(step) * amt * 0.35f;
        part("torso/cape").xRot += 0.05f + amt * 0.42f + wave(age, 0.055f, 0.4f) * 0.045f;
        head.yRot += f.headYaw() * 0.8f;
        head.xRot += f.headPitch() * 0.6f;
        for (int i = 0; i < 9; i++) {
            part("torso/head/crest/plume" + i).xRot += wave(age, 0.09f, i * 0.8f) * 0.035f + amt * 0.07f;
        }

        // An ordinary hit: a flat, backhanded sweep across the front.
        if (f.entity() instanceof Ravager r && r.getAttackTick() > 0) {
            float t = 1.0f - (r.getAttackTick() - f.partial()) / 10.0f;
            float wind = smooth(t / 0.35f) * (1.0f - strike((t - 0.35f) / 0.40f));
            float cut = strike((t - 0.35f) / 0.40f) * smooth((1.0f - t) / 0.25f);
            armR.xRot += -1.15f * (wind + cut);
            armR.yRot += 0.95f * wind - 1.05f * cut;
            armR.zRot += 0.45f * wind;
            weapon.xRot -= 0.55f * (wind + cut);
            torso.yRot += 0.42f * wind - 0.50f * cut;
        }

        // The slam: both hands over its head, held there, shaking. That pause is
        // the player's to use, so it is made as readable as a pose can be.
        float up = progress(f, CuePayload.BOSS_WINDUP);
        if (up >= 0.0f) {
            float k = smooth(up / 0.45f);
            float shake = k * 0.035f * Mth.sin(age * 2.3f);
            raise(torso, head, jaw, armR, foreR, weapon, armL, foreL, k, shake);
            legR.xRot -= 0.22f * k;
            legL.xRot += 0.22f * k;
        }
        float down = progress(f, CuePayload.BOSS_SLAM);
        if (down >= 0.0f) {
            float fall = strike(down / 0.22f);
            float out = smooth((1.0f - down) / 0.40f);
            raise(torso, head, jaw, armR, foreR, weapon, armL, foreL, (1.0f - fall) * out, 0.0f);
            torso.xRot += 0.92f * fall * out;
            torso.y += 3.0f * fall * out;
            armR.xRot += -1.25f * fall * out;
            armL.xRot += -1.05f * fall * out;
            weapon.xRot += -0.35f * fall * out;
            head.xRot -= 0.55f * fall * out;
            legR.xRot -= 0.55f * fall * out;
            legL.xRot += 0.45f * fall * out;
            part("torso/cape").xRot += 0.55f * fall * out;
        }

        float roar = hold(Math.max(progress(f, CuePayload.BOSS_ROAR),
                Math.max(progress(f, CuePayload.BOSS_ARRIVES), progress(f, CuePayload.BOSS_ENRAGE))));
        if (roar > 0.0f) {
            torso.xRot -= 0.34f * roar;
            head.xRot -= 0.40f * roar;
            head.zRot += Mth.sin(age * 1.7f) * 0.045f * roar;
            jaw.xRot += 0.62f * roar;
            armR.zRot += 1.05f * roar;
            armR.xRot -= 0.35f * roar;
            armL.zRot -= 1.05f * roar;
            armL.xRot -= 0.35f * roar;
            foreR.xRot -= 0.45f * roar;
            foreL.xRot -= 0.15f * roar;
        }

        if (f.death() > 0.0f) {
            float t = smooth(f.death());
            torso.xRot += 0.75f * t;
            head.xRot += 0.55f * t;
            armR.xRot += 0.35f * t;
            armL.xRot += 0.35f * t;
            legR.xRot -= 1.25f * t;
            legL.xRot -= 1.05f * t;
            part("legR/shinR").xRot += 2.0f * t;
            part("legL/shinL").xRot += 1.9f * t;
        }
    }

    private static void raise(ModelPart torso, ModelPart head, ModelPart jaw, ModelPart armR, ModelPart foreR,
                              ModelPart weapon, ModelPart armL, ModelPart foreL, float k, float shake) {
        torso.xRot -= 0.36f * k;
        torso.zRot += shake;
        head.xRot += 0.16f * k;
        jaw.xRot += 0.50f * k;
        armR.xRot -= 2.55f * k + shake;
        armR.zRot -= 0.30f * k;
        foreR.xRot -= 0.25f * k;
        weapon.xRot += 0.55f * k;
        armL.xRot -= 2.35f * k - shake;
        armL.zRot += 0.42f * k;
        foreL.xRot -= 0.35f * k;
    }

    @Override
    protected float burn(Frame f) {
        float base = enraged(f) ? 0.85f + 0.15f * Mth.sin(f.age() * 0.45f) : 0.60f + 0.12f * Mth.sin(f.age() * 0.10f);
        float up = progress(f, CuePayload.BOSS_WINDUP);
        return (up >= 0.0f ? Math.max(base, 0.55f + up * 0.45f) : base) * (1.0f - f.death());
    }

    @Override
    protected void place(PoseStack pose, Frame f) {
        if (f.death() > 0.0f) {
            float t = smooth(f.death());
            pose.translate(0.0f, -0.72f * t, 0.0f);
            pose.mulPose(Axis.XP.rotationDegrees(-10.0f * t));
        }
    }
}

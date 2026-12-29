package com.jrpetty.aztecabyss.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

/**
 * The Griever, moving.
 *
 * <p>Six legs in two tripods, the way anything with six legs walks: three down
 * while three swing. The saw never stops. The tail hangs over its back like a
 * thing being held in reserve, and comes over the top when it strikes, because
 * the sting is the part of a Griever that ends runs.
 */
public final class GrieverRig extends CreatureRig {

    /** The mob is scaled up to fill a corridor; the body is drawn at half that so it fits in one. */
    private static final float SIZE = 0.52f;

    public GrieverRig(ModelPart root) {
        super(root, "griever", SIZE);
    }

    @Override
    protected void animate(Frame f) {
        float amt = f.swingAmount();
        float walk = f.swing() * 0.95f;
        float age = f.age();
        float curl = smooth(f.death());

        for (int side = 0; side < 2; side++) {
            String s = side == 0 ? "R" : "L";
            float sign = side == 0 ? 1.0f : -1.0f;
            for (int i = 0; i < 3; i++) {
                float phase = walk + ((i + side) % 2 == 0 ? 0.0f : Mth.PI);
                float lift = Math.max(0.0f, Mth.sin(phase)) * amt;
                float reach = Mth.cos(phase) * amt;
                ModelPart leg = part("leg" + s + i);
                ModelPart tibia = part("leg" + s + i + "/tibia" + s + i);
                leg.yRot += sign * reach * 0.42f;
                leg.zRot += sign * (lift * 0.46f + Mth.sin(age * 0.09f + i * 2.1f + side) * 0.018f);
                tibia.zRot -= sign * lift * 0.30f;
                // Dying, it folds up like any spider does.
                leg.zRot += sign * curl * 0.75f;
                tibia.zRot -= sign * curl * 0.95f;
            }
        }

        float strike = f.entity().getAttackAnim(f.partial());
        float whip = Mth.sin(strike * Mth.PI);
        float sway = Mth.sin(age * 0.055f);
        String path = "body";
        for (int i = 1; i <= 4; i++) {
            path = path + "/tail" + i;
            ModelPart seg = part(path);
            seg.xRot += Mth.sin(age * 0.075f - i * 0.6f) * 0.045f + whip * (i == 1 ? 0.62f : 0.20f) - curl * 0.35f;
            seg.yRot += sway * 0.075f + Mth.sin(walk * 0.5f) * amt * 0.06f;
        }

        ModelPart body = part("body");
        body.y += Mth.sin(walk * 2.0f) * amt * 0.7f + Mth.sin(age * 0.10f) * 0.25f;
        body.zRot += Mth.sin(walk) * amt * 0.035f;
        // The plates breathe apart and shut, showing the vents between them.
        for (int i = 0; i < 5; i++) {
            part("body/plate" + i).xRot -= (0.5f + 0.5f * Mth.sin(age * 0.10f - i * 0.7f)) * 0.075f;
        }

        ModelPart head = part("head");
        head.yRot += f.headYaw() * 0.55f + Mth.sin(age * 0.31f) * 0.02f;
        head.xRot += f.headPitch() * 0.4f - whip * 0.25f;
        float clack = 0.10f + 0.14f * Math.max(0.0f, Mth.sin(age * 0.42f) * Mth.sin(age * 0.097f)) + whip * 0.45f;
        part("head/mandR").yRot += clack;
        part("head/mandL").yRot -= clack;

        ModelPart armR = part("armR");
        ModelPart armL = part("armL");
        armR.xRot += Mth.sin(age * 0.11f) * 0.08f - whip * 0.55f + curl * 0.9f;
        armR.yRot += Mth.sin(age * 0.07f) * 0.10f - whip * 0.35f;
        armL.xRot += Mth.sin(age * 0.13f + 1.7f) * 0.09f - whip * 0.45f + curl * 0.9f;
        armL.yRot -= Mth.sin(age * 0.08f + 0.9f) * 0.11f - whip * 0.30f;
        part("armR/foreR/saw").xRot = age * (0.75f + whip * 0.9f) * (1.0f - curl);
    }

    @Override
    protected float burn(Frame f) {
        return (0.80f + 0.20f * Mth.sin(f.age() * 0.13f)) * (1.0f - f.death());
    }

    @Override
    protected void place(PoseStack pose, Frame f) {
        if (f.death() > 0.0f) {
            float t = smooth(f.death());
            pose.translate(0.0f, 0.55f * t, 0.0f);
            pose.mulPose(Axis.ZP.rotationDegrees(t * 168.0f));
            pose.translate(0.0f, -0.75f * t, 0.0f);
        }
    }
}

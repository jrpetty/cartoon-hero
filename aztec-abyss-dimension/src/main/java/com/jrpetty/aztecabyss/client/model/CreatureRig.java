package com.jrpetty.aztecabyss.client.model;

import com.jrpetty.aztecabyss.AztecAbyssConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

import java.util.HashMap;
import java.util.Map;

/**
 * One of the mod's own creatures, drawn in place of the vanilla mob it lives in.
 *
 * <p>The mob underneath is still a spider, a ravager or a warden - its
 * pathfinding, its hitbox and its combat are the ones the game has been tuned
 * around - and this is the body. Swapping only the body is what lets a creature
 * be redrawn without a single fight being rebalanced.
 *
 * <p>Each frame starts from the mesh's own rest pose and adds to it, so an
 * animation never has to undo the one before.
 */
public abstract class CreatureRig {

    private final ModelPart root;
    private final ResourceLocation skin;
    private final ResourceLocation glow;
    private final float size;
    private final Map<String, ModelPart> parts = new HashMap<>();

    protected CreatureRig(ModelPart root, String name, float size) {
        this.root = root;
        this.size = size;
        this.skin = ResourceLocation.fromNamespaceAndPath(AztecAbyssConstants.MOD_ID,
                "textures/entity/" + name + ".png");
        this.glow = ResourceLocation.fromNamespaceAndPath(AztecAbyssConstants.MOD_ID,
                "textures/entity/" + name + "_glow.png");
    }

    /** A part by its path from the root, e.g. {@code "torso/armR/foreR"}. */
    protected final ModelPart part(String path) {
        ModelPart known = parts.get(path);
        if (known == null) {
            known = root;
            for (String step : path.split("/")) {
                known = known.getChild(step);
            }
            parts.put(path, known);
        }
        return known;
    }

    /** What a frame of animation is worked out from. */
    public record Frame(LivingEntity entity, float partial, float age, float swing, float swingAmount,
                        float headYaw, float headPitch, float death) {
    }

    /** Poses the creature for this frame, starting from its rest pose. */
    protected abstract void animate(Frame f);

    /** How brightly the glowing parts burn, as a grey; over 1 is clipped. */
    protected float burn(Frame f) {
        return 1.0f;
    }

    /** Moves the whole body, in the creature's own space, before it is drawn. Units are blocks. */
    protected void place(PoseStack pose, Frame f) {
    }

    public final void draw(LivingEntity e, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        root.getAllParts().forEach(ModelPart::resetPose);
        float bodyYaw = Mth.rotLerp(partial, e.yBodyRotO, e.yBodyRot);
        float headYaw = Mth.rotLerp(partial, e.yHeadRotO, e.yHeadRot);
        Frame f = new Frame(e, partial, e.tickCount + partial,
                e.walkAnimation.position(partial), Math.min(1.0f, e.walkAnimation.speed(partial)),
                Mth.clamp(Mth.wrapDegrees(headYaw - bodyYaw), -65.0f, 65.0f) * Mth.DEG_TO_RAD,
                Mth.clamp(Mth.lerp(partial, e.xRotO, e.getXRot()), -40.0f, 40.0f) * Mth.DEG_TO_RAD,
                e.deathTime > 0 ? Math.min(1.0f, (e.deathTime + partial - 1.0f) / 20.0f) : 0.0f);
        animate(f);

        pose.pushPose();
        float scale = e.getScale() * size;
        pose.scale(scale, scale, scale);
        pose.mulPose(Axis.YP.rotationDegrees(180.0f - bodyYaw));
        place(pose, f);
        pose.scale(-1.0f, -1.0f, 1.0f);
        pose.translate(0.0f, -1.501f, 0.0f);

        int overlay = LivingEntityRenderer.getOverlayCoords(e, 0.0f);
        root.render(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(skin)), light, overlay);
        int grey = Math.min(255, Math.round(burn(f) * 255.0f));
        if (grey > 4) {
            root.render(pose, buffers.getBuffer(RenderType.eyes(glow)), 15728640, OverlayTexture.NO_OVERLAY,
                    0xFF000000 | grey << 16 | grey << 8 | grey);
        }
        pose.popPose();
    }

    /** Eases 0..1 in and out. */
    protected static float smooth(float t) {
        float k = Mth.clamp(t, 0.0f, 1.0f);
        return k * k * (3.0f - 2.0f * k);
    }

    /** Fast away, slow to settle: how a heavy thing lands. */
    protected static float strike(float t) {
        float k = 1.0f - Mth.clamp(t, 0.0f, 1.0f);
        return 1.0f - k * k * k * k;
    }
}

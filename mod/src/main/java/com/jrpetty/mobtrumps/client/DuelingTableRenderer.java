package com.jrpetty.mobtrumps.client;

import com.jrpetty.mobtrumps.DuelingTableBlockEntity;
import com.jrpetty.mobtrumps.game.MobCard;
import com.jrpetty.mobtrumps.game.MobCards;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.phys.AABB;

import java.util.HashMap;
import java.util.Map;

/**
 * The game on a dueling table, played out above it: the two mobs of the round
 * just revealed square up on the felt, the winner steps in and the loser
 * keels over, with the score floating over them.
 */
public class DuelingTableRenderer implements BlockEntityRenderer<DuelingTableBlockEntity> {

    private static final int GREEN = 0xFF55E06A;
    private static final int RED = 0xFFF0857D;
    private static final int GOLD = 0xFFFFD54A;
    private static final float FELT_Y = 14.2f / 16f;

    private final Map<String, LivingEntity> cache = new HashMap<>();
    private final Font font;
    private final EntityRenderDispatcher entities;

    public DuelingTableRenderer(BlockEntityRendererProvider.Context context) {
        this.font = context.getFont();
        this.entities = context.getEntityRenderer();
    }

    @Override
    public AABB getRenderBoundingBox(DuelingTableBlockEntity be) {
        // what stands on the table is taller than the table
        return new AABB(be.getBlockPos()).inflate(0.5, 0, 0.5).expandTowards(0, 1.6, 0);
    }

    @Override
    public void render(DuelingTableBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers,
                       int light, int overlay) {
        if (be.getLevel() == null || !be.showing()) {
            return;
        }
        float age = be.getLevel().getGameTime() - be.since() + partialTick;
        float facing = be.getBlockState().getValue(HorizontalDirectionalBlock.FACING).toYRot();
        pose.pushPose();
        try {
            pose.translate(0.5, FELT_Y, 0.5);
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(-facing));
            mob(be.leftMob(), -1, be.winner(), age, partialTick, pose, buffers);
            mob(be.rightMob(), 1, be.winner(), age, partialTick, pose, buffers);
            pose.popPose();
            score(be, facing, pose, buffers);
        } finally {
            pose.popPose();
        }
    }

    private void mob(String id, int side, int winner, float age, float partialTick, PoseStack pose,
                     MultiBufferSource buffers) {
        MobCard card = MobCards.byId(id);
        LivingEntity mob = card == null ? null : CardRenderer.portraitEntity(Minecraft.getInstance(), card, cache);
        if (mob == null) {
            return;
        }
        boolean won = winner == (side < 0 ? 0 : 1);
        boolean lost = winner == (side < 0 ? 1 : 0);
        float t = Mth.clamp((age - 8f) / 10f, 0f, 1f);
        float rise = Mth.clamp(age / 6f, 0f, 1f);
        // most four-legged mobs are longer than their hitbox is wide; the dragon's already covers it
        float w = mob.getBbWidth();
        float fit = 0.5f / Math.max(0.95f, Math.max(mob.getBbHeight(), w > 8f ? w : w * 1.6f)) * rise;
        if (fit < 0.01f) {
            return;
        }
        pose.pushPose();
        try {
            // the winner steps in with a hop; the loser keels over where it stands,
            // onto its side the way a mob dies, and never off the edge of the felt
            float lunge = won ? 0.10f * (float) Math.sin(t * Math.PI) : 0f;
            float hop = won ? 0.12f * (float) Math.abs(Math.sin(t * Math.PI * 2)) : 0f;
            pose.translate(side * (0.27f - lunge), hop, 0);
            pose.mulPose(Axis.YP.rotationDegrees(side < 0 ? 90f : -90f));
            if (lost) {
                float half = mob.getBbHeight() * fit / 2f;
                pose.translate(half * t * t, w * fit * 0.4f * t * t, 0);
                pose.mulPose(Axis.ZP.rotationDegrees(90f * t * t));
            }
            pose.scale(fit, fit, fit);
            mob.setYBodyRot(0f);
            mob.yBodyRotO = 0f;
            mob.setYRot(0f);
            mob.yRotO = 0f;
            mob.setYHeadRot(0f);
            mob.yHeadRotO = 0f;
            entities.setRenderShadow(false);
            entities.render(mob, 0, 0, 0, 0f, partialTick, pose, buffers, LightTexture.FULL_BRIGHT);
        } catch (Exception ignored) {
            // never let a rogue entity model crash the client
        } finally {
            entities.setRenderShadow(true); // global state: see HoloProjectorRenderer
            pose.popPose();
        }
    }

    private void score(DuelingTableBlockEntity be, float facing, PoseStack pose, MultiBufferSource buffers) {
        // people stand all round the table, and the words always face them, so read
        // the players out in the order this viewer sees their mobs standing
        var eye = entities.camera.getPosition();
        double dx = be.getBlockPos().getX() + 0.5 - eye.x;
        double dz = be.getBlockPos().getZ() + 0.5 - eye.z;
        double turn = Math.toRadians(facing);
        boolean flipped = dz * Math.cos(turn) - dx * Math.sin(turn) > 0;
        String line = flipped ? be.rightCards() + " : " + be.leftCards() : be.leftCards() + " : " + be.rightCards();
        String names = flipped ? be.rightName() + "  vs  " + be.leftName() : be.leftName() + "  vs  " + be.rightName();
        String word = be.winner() == DuelingTableBlockEntity.WAITING ? names
                : be.winner() == 2 ? (be.over() ? "A draw" : "A tie!")
                : (be.winner() == 0 ? be.leftName() : be.rightName()) + (be.over() ? " wins the match!" : " takes it");
        int color = be.winner() == 0 ? GREEN : be.winner() == 1 ? RED : GOLD;
        pose.pushPose();
        // low enough to be in view of somebody looking down at the table, and smaller
        // the closer they are, so the player sitting at it can see all of it too
        pose.translate(0, 0.56, 0);
        float near = Mth.clamp((float) Math.sqrt(dx * dx + dz * dz) / 3f, 0.6f, 1f);
        pose.mulPose(entities.cameraOrientation());
        pose.scale(0.01f * near, -0.01f * near, 0.01f * near);
        text(word, -12, be.over() ? GOLD : be.winner() == DuelingTableBlockEntity.WAITING ? 0xFFFFFFFF : color, pose, buffers);
        pose.scale(1.7f, 1.7f, 1.7f);
        text(line, 0, GOLD, pose, buffers);
        pose.popPose();
    }

    private void text(String s, int y, int color, PoseStack pose, MultiBufferSource buffers) {
        // outlined like a glowing sign: a backing panel is drawn over the letters, and dimmed them
        font.drawInBatch8xOutline(Component.literal(s).getVisualOrderText(), -font.width(s) / 2f, y, color,
                0xFF10180F, pose.last().pose(), buffers, LightTexture.FULL_BRIGHT);
    }
}

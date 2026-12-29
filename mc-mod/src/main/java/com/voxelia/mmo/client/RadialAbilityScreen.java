package com.voxelia.mmo.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.voxelia.mmo.skill.AbilityInfo;
import com.voxelia.mmo.skill.Skill;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.Locale;

/**
 * The ability wheel: hold the cycle key and every ability fans out around the
 * crosshair — icon, padlock if it isn't unlocked, seconds left if it's cooling down.
 * Point at one and let go (or click) to select it; Esc or right-click cancels.
 * Tapping the key still steps to the next ability without opening this.
 */
public final class RadialAbilityScreen extends Screen {
    private static final int R_INNER = 30;
    private static final int R_OUTER = 82;
    private static final int ARC_STEPS = 10; // quads per segment edge — smooth enough at GUI scale

    private final boolean releaseToSelect;
    private Skill hovered;

    /** @param releaseToSelect true when opened by holding the key: letting go selects. */
    public RadialAbilityScreen(boolean releaseToSelect) {
        super(Component.literal("Abilities"));
        this.releaseToSelect = releaseToSelect;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        float e = VoxeliaUi.introT();
        int cx = this.width / 2, cy = this.height / 2 - 12;
        Skill[] all = Skill.values();
        int n = all.length;
        double seg = Math.PI * 2 / n;

        // Which segment is the pointer in? Near the centre keeps the current choice.
        double dx = mouseX - cx, dy = mouseY - cy;
        hovered = null;
        if (dx * dx + dy * dy > (R_INNER * 0.6) * (R_INNER * 0.6)) {
            double ang = Math.atan2(dy, dx) + Math.PI / 2 + seg / 2; // 0 at the top, clockwise
            ang = ((ang % (Math.PI * 2)) + Math.PI * 2) % (Math.PI * 2);
            hovered = all[(int) (ang / seg) % n];
        }
        Skill current = ClientAbilities.selectedSkill();
        Skill focus = hovered != null ? hovered : current;

        float scale = 0.9f + 0.1f * e; // a quick bloom open
        g.pose().pushPose();
        g.pose().translate(cx, cy, 0);
        g.pose().scale(scale, scale, 1f);

        // Backdrop disc so the ring reads over any scenery.
        ring(g, 0, R_OUTER + 6, -Math.PI, Math.PI, 0x8C060A0F, 24);
        for (int i = 0; i < n; i++) {
            Skill s = all[i];
            double a0 = -Math.PI / 2 - seg / 2 + i * seg + 0.012;
            double a1 = a0 + seg - 0.024;
            boolean unlocked = ClientAbilities.unlocked(s);
            boolean isHover = s == hovered;
            boolean isCurrent = s == current && unlocked;
            int base = unlocked ? 0xE0182330 : 0xE00E141B;
            int fill = isHover ? (0xE8000000 | (VoxeliaUi.lerp(0xFF182330, 0xFF000000 | s.color(), unlocked ? 0.45f : 0.18f) & 0xFFFFFF)) : base;
            ring(g, R_INNER, R_OUTER, a0, a1, fill, ARC_STEPS);
            ring(g, R_OUTER - 3, R_OUTER, a0, a1, 0xFF000000 | (VoxeliaUi.lerp(0xFF182330, 0xFF000000 | s.color(), unlocked ? 1f : 0.35f) & 0xFFFFFF), ARC_STEPS);
            if (isCurrent) ring(g, R_INNER, R_INNER + 2, a0, a1, VoxeliaUi.LINK, ARC_STEPS);
        }
        ring(g, R_INNER - 2, R_INNER, -Math.PI, Math.PI, 0xFF3A4E63, 24);

        // Icons, padlocks and cooldown seconds on each segment.
        for (int i = 0; i < n; i++) {
            Skill s = all[i];
            double mid = -Math.PI / 2 + i * seg;
            int r = (R_INNER + R_OUTER) / 2 + 1;
            int ix = (int) Math.round(Math.cos(mid) * r) - 8;
            int iy = (int) Math.round(Math.sin(mid) * r) - 10;
            VoxeliaUi.icon(g, SkillIcons.of(s), ix, iy, 16);
            if (!ClientAbilities.unlocked(s)) {
                VoxeliaUi.lockedBadge(g, ix, iy, 16);
            } else {
                long rem = ClientAbilities.cooldownRemainingTicks(s.ordinal());
                if (rem > 0) {
                    String t = rem >= 1200 ? (rem / 1200) + "m" : (rem / 20 + 1) + "s";
                    g.pose().pushPose();
                    g.pose().translate(0, 0, 260);
                    g.drawString(this.font, t, ix + 8 - this.font.width(t) / 2, iy + 17, VoxeliaUi.GOLD);
                    g.pose().popPose();
                }
            }
        }

        // Centre: the key hint.
        String hint = releaseToSelect ? "release" : "click";
        g.drawCenteredString(this.font, hint, 0, -4, VoxeliaUi.DISABLED);
        g.pose().popPose();

        drawInfo(g, focus, cx + R_OUTER + 16, cy);
        super.render(g, mouseX, mouseY, partialTick);
    }

    /**
     * Name, status and description of the ability under the pointer, in a card beside
     * the wheel (vertically centred on it), with the description wrapped in full.
     */
    private void drawInfo(GuiGraphics g, Skill s, int left, int centerY) {
        int w = Math.min(150, this.width - left - 6);
        if (w < 90) return; // a very narrow window: the wheel alone still works
        List<FormattedCharSequence> lines = this.font.split(Component.literal(AbilityInfo.description(s)), w - 14);
        int h = 30 + lines.size() * 10;
        int x = left, y = centerY - h / 2;
        VoxeliaUi.panel(g, x, y, w, h);
        g.fill(x, y, x + 2, y + h, 0xFF000000 | s.color());
        g.drawString(this.font, VoxeliaUi.trim(this.font, s.abilityName(), w - 12), x + 7, y + 5,
            VoxeliaUi.readable(s.color()));
        String status;
        int statusColor;
        int at = ClientAbilities.unlockLevel(s);
        long rem = ClientAbilities.cooldownRemainingTicks(s.ordinal());
        if (at <= 0) { status = "disabled"; statusColor = VoxeliaUi.DISABLED; }
        else if (!ClientAbilities.unlocked(s)) {
            status = s.display() + " " + ClientSkillData.level(s) + "/" + at;
            statusColor = 0xFFEF7A78;
        } else if (rem > 0) {
            status = String.format(Locale.ROOT, "%.0fs cooldown", Math.ceil(rem / 20.0));
            statusColor = VoxeliaUi.GOLD;
        } else { status = "ready"; statusColor = VoxeliaUi.GOOD; }
        g.drawString(this.font, status, x + 7, y + 16, statusColor);
        for (int i = 0; i < lines.size(); i++) {
            g.drawString(this.font, lines.get(i), x + 7, y + 28 + i * 10, VoxeliaUi.TEXT);
        }
    }

    /**
     * A filled ring segment between radii r0 and r1 and angles a0..a1, as quads in the
     * GUI render type (same pipeline as GuiGraphics.fill, so it layers with everything).
     */
    private static void ring(GuiGraphics g, float r0, float r1, double a0, double a1, int argb, int steps) {
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        Matrix4f m = g.pose().last().pose();
        for (int i = 0; i < steps; i++) {
            double t0 = a0 + (a1 - a0) * i / steps;
            double t1 = a0 + (a1 - a0) * (i + 1) / steps;
            float c0 = (float) Math.cos(t0), s0 = (float) Math.sin(t0);
            float c1 = (float) Math.cos(t1), s1 = (float) Math.sin(t1);
            // Same winding as GuiGraphics.fill (negative signed area in screen space, where
            // y grows downward), so the quad survives back-face culling.
            vc.addVertex(m, c0 * r0, s0 * r0, 0).setColor(argb);
            vc.addVertex(m, c1 * r0, s1 * r0, 0).setColor(argb);
            vc.addVertex(m, c1 * r1, s1 * r1, 0).setColor(argb);
            vc.addVertex(m, c0 * r1, s0 * r1, 0).setColor(argb);
        }
    }

    private void choose(Skill s) {
        Minecraft mc = Minecraft.getInstance();
        if (s != null) {
            if (ClientAbilities.select(s)) {
                mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.4f));
                if (mc.player != null) {
                    mc.player.displayClientMessage(Component.literal("Ability: " + s.abilityName())
                        .withStyle(net.minecraft.ChatFormatting.AQUA), true);
                }
            } else {
                mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BASS.value(), 0.7f));
            }
        }
        this.onClose();
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        if (releaseToSelect && VoxeliaKeys.CYCLE_ABILITY.matches(keyCode, scanCode)) {
            choose(hovered);
            return true;
        }
        return super.keyReleased(keyCode, scanCode, modifiers);
    }

    /** The cycle key can be bound to a mouse button (a side button, say): releasing it selects too. */
    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (releaseToSelect && VoxeliaKeys.CYCLE_ABILITY.matchesMouse(button)) {
            choose(hovered);
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) { choose(hovered); return true; }
        if (button == 1) { this.onClose(); return true; }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) { this.onClose(); return true; }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** No vanilla backdrop: it would be drawn over the wheel and dim everything but the icons. */
    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {}
}

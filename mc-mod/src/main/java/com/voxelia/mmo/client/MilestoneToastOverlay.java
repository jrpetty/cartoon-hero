package com.voxelia.mmo.client;

import com.voxelia.mmo.progression.Milestones;
import com.voxelia.mmo.skill.Skill;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.LayeredDraw;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;

import java.util.List;

/**
 * "Perk unlocked" toasts, in the mod's own chrome rather than a vanilla one:
 * a slim lacquered card at the top of the screen with the skill's accent stripe,
 * what you just earned, and how to use it. Sits top-centre, sliding sideways when
 * that would put it under the corner HUD.
 */
public final class MilestoneToastOverlay implements LayeredDraw.Layer {
    public static final MilestoneToastOverlay INSTANCE = new MilestoneToastOverlay();
    private MilestoneToastOverlay() {}

    private static final int H = 26;
    private static final int GAP = 4;
    private static final int TOP = 12;

    @Override
    public void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) return;
        if (VoxeliaUi.voxeliaScreenOpen()) { // a panel would hide it: pause until it closes
            MilestoneToasts.hold();
            return;
        }
        MilestoneToasts.release();

        List<MilestoneToasts.Toast> toasts = MilestoneToasts.active();
        if (toasts.isEmpty()) return;

        Font font = mc.font;
        int screenW = g.guiWidth();
        int top = TOP;
        for (MilestoneToasts.Toast toast : toasts) {
            float a = MilestoneToasts.alpha(toast);
            if (a <= 0f) continue;

            String title = toast.title();
            String blurb = toast.blurb();
            int w = Math.max(font.width(title), font.width(blurb)) + 41;
            // On a cramped screen (corner HUD and a narrow GUI) the one-line card can't
            // sit beside the HUD; wrap the blurb and narrow the card rather than cover it.
            List<FormattedCharSequence> lines = List.of(Language.getInstance().getVisualOrder(FormattedText.of(blurb)));
            int room = roomBesideHud(g, top, H + 10);
            if (w > room && room >= 140) {
                w = room;
                title = VoxeliaUi.trim(font, title, w - 41);
                lines = font.split(FormattedText.of(blurb), w - 41);
            }
            int h = H + (lines.size() - 1) * 10;
            int y = top + (int) ((1f - a) * -6f); // drifts down as it fades in
            int x = clearOfHud(g, (screenW - w) / 2, y, w, h);
            top += h + GAP;

            int alpha = (int) (255 * a);
            int accent = 0xFF000000 | toast.accent();

            // panel
            g.fill(x + 2, y + h, x + w + 2, y + h + 2, (int) (0x50 * a) << 24);
            g.fill(x - 1, y - 1, x + w + 1, y + h + 1, argb(a, 0x52667B));
            g.fillGradient(x, y, x + w, y + h, argb(a * 0.92f, 0x0E1620), argb(a * 0.96f, 0x080D14));
            g.fill(x, y, x + w, y + 1, argb(a * 0.19f, 0xFFFFFF));
            g.fillGradient(x, y, x + 3, y + h,
                argb(a, VoxeliaUi.brighten(accent, 40) & 0xFFFFFF),
                argb(a, VoxeliaUi.lerp(accent, 0xFF0A0F14, 0.4f) & 0xFFFFFF));

            if (a > 0.6f) { // items can't fade, so the icon arrives once the card is mostly in
                g.fill(x + 7, y + 4, x + 25, y + 22, argb(a * 0.25f, 0x000000));
                VoxeliaUi.icon(g, toast.icon(), x + 8, y + 5, 16);
            }
            g.drawString(font, title, x + 30, y + 5, (alpha << 24) | (VoxeliaUi.GOLD & 0xFFFFFF));
            for (int i = 0; i < lines.size(); i++) {
                g.drawString(font, lines.get(i), x + 30, y + 15 + i * 10, (alpha << 24) | (VoxeliaUi.MUTED & 0xFFFFFF));
            }
        }
    }

    /** The widest card that fits beside the corner HUD at this height (the whole screen if it isn't there). */
    private static int roomBesideHud(GuiGraphics g, int y, int h) {
        int[] hud = SkillHudOverlay.bounds(g.guiWidth(), g.guiHeight());
        if (hud == null || y + h < hud[1] || y > hud[3]) return g.guiWidth() - 6;
        boolean hudOnLeft = hud[0] < g.guiWidth() / 2;
        return hudOnLeft ? g.guiWidth() - hud[2] - 9 : hud[0] - 9;
    }

    /**
     * Centred by default; if that would run under the corner HUD, slides sideways just
     * far enough to clear it (and never off-screen).
     */
    private static int clearOfHud(GuiGraphics g, int x, int y, int w, int h) {
        int[] hud = SkillHudOverlay.bounds(g.guiWidth(), g.guiHeight());
        if (hud == null || y + h < hud[1] || y > hud[3]) return x;
        if (x < hud[2] + 4 && x + w > hud[0] - 4) {
            boolean hudOnLeft = hud[0] < g.guiWidth() / 2;
            x = hudOnLeft ? hud[2] + 6 : hud[0] - 6 - w;
        }
        return Math.max(3, Math.min(g.guiWidth() - 3 - w, x));
    }

    private static int argb(float alpha, int rgb) {
        int a = Math.max(0, Math.min(255, (int) (255 * alpha)));
        return (a << 24) | (rgb & 0xFFFFFF);
    }

    static String title(Skill skill, Milestones.Kind kind) {
        return switch (kind) {
            case ABILITY -> skill.abilityName() + " unlocked";
            case HASTE -> "Haste unlocked";
            case TELEKINESIS -> "Telekinesis unlocked";
            case LAST_STAND -> "Last Stand unlocked";
            case WELL_FED -> "Well Fed unlocked";
        };
    }

    static String blurb(Font font, Skill skill, Milestones.Kind kind, int level) {
        String where = skill.display() + " " + level + "  ·  ";
        return where + switch (kind) {
            case ABILITY -> "hold " + key(font, VoxeliaKeys.CYCLE_ABILITY)
                + " to pick it, " + key(font, VoxeliaKeys.USE_ABILITY) + " to use it";
            case HASTE -> "Haste while you hold a pickaxe";
            case TELEKINESIS -> "mined drops go straight to your inventory";
            case LAST_STAND -> "Resistance kicks in below 35% health";
            case WELL_FED -> "saturation and a short regen after eating";
        };
    }

    private static String key(Font font, net.minecraft.client.KeyMapping mapping) {
        return "[" + VoxeliaUi.trim(font, mapping.getTranslatedKeyMessage().getString(), 40) + "]";
    }
}

package com.voxelia.mmo.client;

import com.voxelia.mmo.config.VoxeliaClientConfig;
import com.voxelia.mmo.config.VoxeliaClientConfig.Anchor;
import com.voxelia.mmo.skill.Skill;
import com.voxelia.mmo.skill.SkillCurve;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.LayeredDraw;

import java.util.Locale;

/**
 * Skills HUD in a configurable corner. FULL mode lists every skill (accent tick,
 * level, eased XP bar and a "+N" flash on the row that just earned XP) above the
 * selected ability; ABILITY mode shows just the ability. The ability line counts
 * down a running buff, then its cooldown, pulses when it's ready, and before your
 * first unlock shows progress toward the closest one.
 */
public final class SkillHudOverlay implements LayeredDraw.Layer {
    public static final SkillHudOverlay INSTANCE = new SkillHudOverlay();
    private static final int LINE_H = 14;
    private static final int BLOCK_W = 120;
    private static final int ABILITY_H = 20;
    private static final long FLASH_MS = 2500;

    private SkillHudOverlay() {}

    private static boolean fullMode() {
        return VoxeliaClientConfig.hudMode() == VoxeliaClientConfig.HudMode.FULL;
    }

    private static int blockHeight() {
        return fullMode() ? 12 + Skill.values().length * LINE_H + ABILITY_H : ABILITY_H - 4;
    }

    /**
     * Where the corner HUD's panel currently sits as {x1, y1, x2, y2} in GUI pixels, or
     * null when it isn't drawn — so other overlays (the perk toast) can stay clear of it.
     */
    public static int[] bounds(int guiW, int guiH) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || !VoxeliaClientConfig.showHud()
            || !ClientSkillData.hasData() || VoxeliaUi.voxeliaScreenOpen()) return null;
        int[] o = origin(guiW, guiH);
        return new int[]{o[0] - 5, o[1] - 5, o[0] + BLOCK_W + 1, o[1] + blockHeight() + 1};
    }

    private static int[] origin(int guiW, int guiH) {
        Anchor anchor = VoxeliaClientConfig.anchor();
        boolean left = anchor == Anchor.TOP_LEFT || anchor == Anchor.BOTTOM_LEFT;
        boolean top = anchor == Anchor.TOP_LEFT || anchor == Anchor.TOP_RIGHT;
        int x = left ? VoxeliaClientConfig.offsetX() : guiW - VoxeliaClientConfig.offsetX() - BLOCK_W;
        int y = top ? VoxeliaClientConfig.offsetY() : guiH - VoxeliaClientConfig.offsetY() - blockHeight();
        return new int[]{x, y};
    }

    @Override
    public void render(GuiGraphics graphics, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || !VoxeliaClientConfig.showHud()) return;
        if (VoxeliaUi.voxeliaScreenOpen() || !ClientSkillData.hasData()) return;

        long now = Util.getMillis();
        boolean full = fullMode();
        int blockH = blockHeight();
        int[] o = origin(graphics.guiWidth(), graphics.guiHeight());
        int x = o[0], y = o[1];

        // Lacquered-slate panel, more transparent than the screens (it lives during gameplay).
        if (VoxeliaClientConfig.hudPanel()) {
            graphics.fill(x - 5, y - 5, x + BLOCK_W + 1, y + blockH + 1, 0x803A4E63);
            graphics.fillGradient(x - 4, y - 4, x + BLOCK_W, y + blockH, 0xA80C141C, 0xB8070C12);
            if (full) {
                graphics.fillGradient(x - 4, y - 4, x + BLOCK_W, y + 9, 0xC01D2B3A, 0xC0141E29);
                graphics.fill(x - 4, y + 9, x + BLOCK_W, y + 10, 0x50FFCE54);
            }
        }

        if (full) {
            graphics.drawString(mc.font, "SKILLS", x, y, VoxeliaUi.GOLD);
            y += 12;
            int sel = ClientAbilities.selected();
            for (Skill skill : Skill.values()) {
                drawSkillRow(graphics, mc, skill, x, y, sel, now);
                y += LINE_H;
            }
        } else {
            y -= 2;
        }
        drawAbility(graphics, mc, x, y, now);
    }

    private static void drawSkillRow(GuiGraphics graphics, Minecraft mc, Skill skill, int x, int y, int sel, long now) {
        int xp = ClientSkillData.xp(skill);
        int level = SkillCurve.levelForXp(xp);
        int span = SkillCurve.xpToNext(xp);
        int color = 0xFF000000 | skill.color();
        long sinceGain = now - XpFeed.lastGainMs(skill);
        boolean flash = XpFeed.lastGainMs(skill) > 0 && sinceGain < FLASH_MS;

        if (flash) graphics.fill(x - 2, y - 1, x + BLOCK_W - 4, y + 12, 0x1E89C7FF);
        graphics.fill(x - 2, y, x, y + 8, color); // identity tick
        if (skill.ordinal() == sel && skill.active()) graphics.fill(x - 4, y, x - 2, y + 8, VoxeliaUi.LINK);
        graphics.drawString(mc.font, skill.display(), x + 2, y, VoxeliaUi.TEXT);

        String val = span > 0 ? String.valueOf(level) : "MAX";
        int valX = x + BLOCK_W - 6 - mc.font.width(val);
        graphics.drawString(mc.font, val, valX, y, span > 0 ? 0xFFFFFFFF : VoxeliaUi.GOOD);
        int gain = XpFeed.recentGain(skill, FLASH_MS);
        if (flash && gain > 0) { // gain shown next to the level, so level-ups stay visible
            String text = "+" + gain;
            graphics.drawString(mc.font, text, valX - 3 - mc.font.width(text), y, VoxeliaUi.GOOD);
        }

        int barW = BLOCK_W - 8, barY = y + 9;
        float frac = XpFeed.smoothFraction(skill);
        VoxeliaUi.bar(graphics, x + 2, barY, barW, 2, frac, skill.color(), false);
        if (flash) { // white afterglow fading over the filled portion
            int a = (int) (150f * (FLASH_MS - sinceGain) / FLASH_MS);
            int fw = (int) (barW * frac);
            if (a >= 8 && fw > 0) graphics.fill(x + 2, barY, x + 2 + fw, barY + 2, (a << 24) | 0xFFFFFF);
        }
    }

    /** The selected ability: a running buff, its cooldown, ready (pulsing), or the closest unlock. */
    private static void drawAbility(GuiGraphics graphics, Minecraft mc, int x, int y, long now) {
        Skill selSkill = ClientAbilities.selectedSkill();
        int sel = selSkill.ordinal();
        if (!ClientAbilities.unlocked(selSkill)) {
            // Nothing usable yet: show the closest unlock and how far along you are.
            Skill next = ClientAbilities.nextToUnlock();
            if (next == null) next = selSkill;
            int at = Math.max(1, ClientAbilities.unlockLevel(next));
            int lvl = ClientSkillData.level(next);
            VoxeliaUi.lock(graphics, x, y, 0xFF8893A0);
            String locked = VoxeliaUi.trim(mc.font, next.abilityName(), BLOCK_W - 52);
            graphics.drawString(mc.font, locked, x + 10, y + 1, 0xFF8893A0);
            String at2 = "Lv " + lvl + "/" + at;
            graphics.drawString(mc.font, at2, x + BLOCK_W - 6 - mc.font.width(at2), y + 1, VoxeliaUi.MUTED);
            VoxeliaUi.bar(graphics, x + 2, y + 12, BLOCK_W - 8, 2, Math.min(1f, lvl / (float) at), next.color(), false);
            return;
        }

        long readyAgo = now - AbilityFx.readyMs(selSkill);
        if (AbilityFx.readyMs(selSkill) > 0 && readyAgo < 900) { // just came off cooldown: a bright pulse
            int a = (int) (0x50 * (1f - readyAgo / 900f));
            graphics.fill(x - 2, y, x + BLOCK_W - 4, y + 15, (a << 24) | (VoxeliaUi.LINK & 0xFFFFFF));
        }
        String key = VoxeliaKeys.USE_ABILITY.getTranslatedKeyMessage().getString();
        graphics.fill(x, y + 3, x + 3, y + 6, 0xFF000000 | selSkill.color());
        String label = selSkill.abilityName() + " [" + key + "]";

        long activeMs = AbilityFx.activeRemainingMs(selSkill);
        long remTicks = ClientAbilities.cooldownRemainingTicks(sel);
        if (activeMs > 0) { // the buff is running: count it down in the skill's colour
            int readable = VoxeliaUi.readable(selSkill.color());
            graphics.drawString(mc.font, VoxeliaUi.trim(mc.font, label, BLOCK_W - 44), x + 6, y + 2, readable);
            String t = String.format(Locale.ROOT, "%.1fs", activeMs / 1000f);
            graphics.drawString(mc.font, t, x + BLOCK_W - 6 - mc.font.width(t), y + 2, readable);
            VoxeliaUi.bar(graphics, x + 2, y + 12, BLOCK_W - 8, 2, AbilityFx.activeFraction(selSkill),
                selSkill.color(), false);
        } else if (remTicks > 0) {
            graphics.drawString(mc.font, VoxeliaUi.trim(mc.font, label, BLOCK_W - 44), x + 6, y + 2, 0xFF8893A0);
            float cdFrac = ClientAbilities.cooldownFraction(sel);
            String cd = String.format(Locale.ROOT, "%.1fs", remTicks / 20f);
            graphics.drawString(mc.font, cd, x + BLOCK_W - 6 - mc.font.width(cd), y + 2,
                cdFrac > 0.5f ? VoxeliaUi.WARN : VoxeliaUi.GOLD);
            VoxeliaUi.bar(graphics, x + 2, y + 12, BLOCK_W - 8, 2, 1f - cdFrac, 0x89C7FF, false);
        } else {
            float t = (now % 1600L) / 800f;
            if (t > 1f) t = 2f - t;
            graphics.drawString(mc.font, VoxeliaUi.trim(mc.font, label, BLOCK_W - 40), x + 6, y + 2,
                VoxeliaUi.lerp(VoxeliaUi.LINK, 0xFFDBF1FF, t));
            graphics.drawString(mc.font, "READY", x + BLOCK_W - 6 - mc.font.width("READY"), y + 2, VoxeliaUi.GOOD);
        }
    }
}

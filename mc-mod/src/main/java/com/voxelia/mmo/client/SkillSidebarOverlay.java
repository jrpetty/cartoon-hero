package com.voxelia.mmo.client;

import com.voxelia.mmo.config.VoxeliaClientConfig;
import com.voxelia.mmo.skill.Skill;
import com.voxelia.mmo.skill.SkillCurve;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.LayeredDraw;

/**
 * A vanilla-scoreboard-style sidebar (right edge, vertically centred) listing
 * every skill's level, capped by a Character line. Toggled
 * with /voxelia sidebar, the sidebar keybind, or the client config. Independent
 * of the corner HUD so players can run either, both, or neither.
 */
public final class SkillSidebarOverlay implements LayeredDraw.Layer {
    public static final SkillSidebarOverlay INSTANCE = new SkillSidebarOverlay();
    private static final int ROW_H = 10;
    private static final int MARGIN = 3;
    private static final int PAD_X = 4;
    private static final int GAP = 12; // min gap between a row's name and its value

    private SkillSidebarOverlay() {}

    /**
     * Where the sidebar sits as {x1, y1, x2, y2} in GUI pixels, or null when it isn't
     * drawn — so the XP popups can stack clear of it.
     */
    public static int[] bounds(Font font, int guiW, int guiH) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || !VoxeliaClientConfig.showSidebar()
            || !ClientSkillData.hasData() || VoxeliaUi.voxeliaScreenOpen()) return null;
        int[] size = size(font);
        int x = guiW - MARGIN - size[0];
        int y = (guiH - size[1]) / 2;
        return new int[]{x - 1, y - 1, x + size[0] + 3, y + size[1] + 3};
    }

    /** {width, height} of the panel for the current levels. */
    private static int[] size(Font font) {
        Skill[] all = Skill.values();
        int contentW = font.width("✦ VOXELIA ✦");
        int totalLvl = 0;
        for (Skill s : all) {
            int lvl = ClientSkillData.level(s);
            totalLvl += lvl;
            String val = SkillCurve.xpToNext(ClientSkillData.xp(s)) > 0 ? String.valueOf(lvl) : "MAX";
            contentW = Math.max(contentW, font.width(s.display()) + GAP + font.width(val));
        }
        int charLvl = Math.max(1, Math.round(totalLvl / (float) all.length));
        contentW = Math.max(contentW, font.width("Character") + GAP + font.width("Lv " + charLvl));
        return new int[]{contentW + PAD_X * 2, 12 + all.length * ROW_H + 3 + ROW_H + 3};
    }

    @Override
    public void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || !VoxeliaClientConfig.showSidebar()) return;
        if (VoxeliaUi.voxeliaScreenOpen()) return;
        if (!ClientSkillData.hasData()) return;

        Font font = mc.font;
        Skill[] all = Skill.values();
        String title = "✦ VOXELIA ✦";

        String[] names = new String[all.length];
        String[] vals = new String[all.length];
        int totalLvl = 0;
        for (int i = 0; i < all.length; i++) {
            Skill s = all[i];
            int lvl = ClientSkillData.level(s);
            totalLvl += lvl;
            names[i] = s.display();
            vals[i] = SkillCurve.xpToNext(ClientSkillData.xp(s)) > 0 ? String.valueOf(lvl) : "MAX";
        }
        String charVal = "Lv " + Math.max(1, Math.round(totalLvl / (float) all.length));

        int[] size = size(font); // the same maths bounds() uses, so the XP popups agree
        int w = size[0];
        int titleH = 12;
        int h = size[1];
        int x = g.guiWidth() - MARGIN - w;
        int y = (g.guiHeight() - h) / 2;

        VoxeliaUi.panel(g, x, y, w, h);
        g.fillGradient(x, y, x + w, y + titleH, 0xFF24354A, 0xFF16202C);
        g.drawString(font, title, x + (w - font.width(title)) / 2, y + 2, VoxeliaUi.GOLD);
        g.fill(x + 3, y + titleH, x + w - 3, y + titleH + 1, 0x66FFCE54);

        int ry = y + titleH + 2;
        for (int i = 0; i < all.length; i++) {
            if ((i & 1) == 1) g.fill(x + 1, ry - 1, x + w - 1, ry + ROW_H - 1, 0x18FFFFFF);
            g.fill(x + 1, ry, x + 3, ry + 8, 0xFF000000 | all[i].color());
            g.drawString(font, names[i], x + PAD_X + 2, ry, VoxeliaUi.TEXT);
            boolean max = vals[i].equals("MAX");
            g.drawString(font, vals[i], x + w - PAD_X - font.width(vals[i]), ry,
                max ? VoxeliaUi.GOOD : 0xFFFFD54F);
            ry += ROW_H;
        }

        g.fill(x + 3, ry + 1, x + w - 3, ry + 2, 0x50FFCE54);
        ry += 3;
        g.drawString(font, "Character", x + PAD_X + 2, ry, VoxeliaUi.GOLD);
        g.drawString(font, charVal, x + w - PAD_X - font.width(charVal), ry, 0xFFFFFFFF);
    }
}

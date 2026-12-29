package com.voxelia.mmo.client;

import com.voxelia.mmo.config.VoxeliaClientConfig;
import com.voxelia.mmo.skill.SkillCurve;
import net.minecraft.Util;
import net.minecraft.client.AttackIndicatorStatus;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.LayeredDraw;
import net.minecraft.world.entity.HumanoidArm;

import java.util.List;
import java.util.Locale;

/**
 * "+12 Mining" cards beside the hotbar: one per skill that just gained XP, with its
 * icon, the run's total, an eased progress bar and a gold "LEVEL UP" when a level
 * lands. Up to three stack upward, newest nearest the hotbar, and each fades a few
 * seconds after its last gain. Works with the corner HUD off.
 */
public final class XpPopupOverlay implements LayeredDraw.Layer {
    public static final XpPopupOverlay INSTANCE = new XpPopupOverlay();
    private XpPopupOverlay() {}

    private static final int W = 140;
    private static final int H = 22;
    private static final int GAP = 3;
    private static final int MAX = 3;
    private static final long FADE_MS = 600L;
    private static final long LEVEL_UP_MS = 2600L;

    @Override
    public void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || !VoxeliaClientConfig.xpPopups()) return;
        if (!ClientSkillData.hasData() || VoxeliaUi.voxeliaScreenOpen()) return;
        List<XpFeed.Gain> gains = XpFeed.recent();
        if (gains.isEmpty()) return;
        if (gains.size() > MAX) gains = gains.subList(gains.size() - MAX, gains.size());

        // Beside the hotbar — right side first, left if the right is blocked — clear of
        // the offhand slot, the hotbar attack indicator, the sidebar and the corner HUD.
        int guiW = g.guiWidth(), guiH = g.guiHeight();
        int cx = guiW / 2;
        // Vanilla puts the offhand slot on the off-hand side and the hotbar attack
        // indicator on the main-hand side (Gui.renderItemHotbar); keep clear of both.
        boolean leftHanded = mc.player.getMainArm() == HumanoidArm.LEFT;
        boolean offhand = !mc.player.getOffhandItem().isEmpty();
        boolean indicator = mc.options.attackIndicator().get() == AttackIndicatorStatus.HOTBAR;
        int rightX = cx + 91 + 6 + (indicator && !leftHanded ? 22 : 0) + (leftHanded && offhand ? 29 : 0);
        int leftX2 = cx - 91 - 6 - (indicator && leftHanded ? 22 : 0) - (!leftHanded && offhand ? 29 : 0);
        int bottom = guiH - 2;
        int[][] obstacles = {
            SkillSidebarOverlay.bounds(mc.font, guiW, guiH),
            SkillHudOverlay.bounds(guiW, guiH),
        };
        int rightW = Math.min(W, guiW - rightX - 3);
        int leftW = Math.min(W, leftX2 - 3);
        int rightRoom = rightW >= 100 ? room(rightX, rightX + rightW, bottom, obstacles) : 0;
        int leftRoom = leftW >= 100 ? room(leftX2 - leftW, leftX2, bottom, obstacles) : 0;
        int x, w, roomPx;
        if (rightRoom >= H || rightRoom >= leftRoom) { x = rightX; w = rightW; roomPx = rightRoom; }
        else { x = leftX2 - leftW; w = leftW; roomPx = leftRoom; }
        if (roomPx < H) {
            // Neither side has room (a 4:3 screen at auto GUI scale, say): stack up to two
            // cards above the hotbar, clear of the hearts and armour rows, in whatever gap
            // the corner HUD and sidebar leave. With no gap at all, skip them — the corner
            // HUD's own "+N" flash still shows the gain.
            bottom = guiH - 22 - 52;
            int top = bottom - (2 * H + GAP);
            int left = 3, right = guiW - 3;
            for (int[] o : obstacles) {
                if (o == null || o[3] < top || o[1] > bottom) continue; // not at this height
                if (o[2] <= cx) left = Math.max(left, o[2] + 3);
                else if (o[0] >= cx) right = Math.min(right, o[0] - 3);
                else right = left; // straddles the middle
            }
            if (right - left < 100) return;
            w = Math.min(W, right - left);
            x = (left + right - w) / 2;
            roomPx = 2 * H + GAP;
        }
        int fits = Math.min(gains.size(), (roomPx + GAP) / (H + GAP));
        if (fits <= 0) return;
        if (fits < gains.size()) gains = gains.subList(gains.size() - fits, gains.size());
        int y = bottom - H;

        long now = Util.getMillis();
        for (int k = gains.size() - 1; k >= 0; k--) {
            XpFeed.Gain gain = gains.get(k);
            long age = now - gain.lastMs();
            float a = age <= XpFeed.RUN_MS ? 1f : Math.max(0f, 1f - (age - XpFeed.RUN_MS) / (float) FADE_MS);
            if (a > 0.02f) drawCard(g, mc.font, gain, x, y, w, a, now);
            y -= H + GAP;
        }
    }

    /** Vertical room (in px) for the stack in the column x1..x2, rising from {@code bottom}. */
    private static int room(int x1, int x2, int bottom, int[][] obstacles) {
        int top = 0;
        for (int[] o : obstacles) {
            if (o == null || o[2] <= x1 || o[0] >= x2 || o[1] >= bottom) continue; // not in this column
            top = Math.max(top, o[3] + 3);
        }
        return Math.max(0, bottom - top);
    }

    private static void drawCard(GuiGraphics g, Font font, XpFeed.Gain gain, int x, int y, int w, float a, long now) {
        boolean levelUp = gain.levelUpMs() > 0 && now - gain.levelUpMs() < LEVEL_UP_MS
            && gain.levelUpMs() >= gain.lastMs() - XpFeed.RUN_MS;
        int accent = 0xFF000000 | gain.skill().color();
        int border = levelUp ? VoxeliaUi.lerp(0xFF8A6A1E, 0xFFFFCE54, VoxeliaUi.pulse()) : 0xFF3A4E63;

        g.fill(x + 2, y + H, x + w + 2, y + H + 2, argb(a * 0.31f, 0x000000));
        g.fill(x - 1, y - 1, x + w + 1, y + H + 1, argb(a, border & 0xFFFFFF));
        g.fillGradient(x, y, x + w, y + H, argb(a * 0.9f, 0x111A25), argb(a * 0.94f, 0x0A1018));
        if (levelUp) g.fillGradient(x, y, x + w, y + H, argb(a * 0.22f, 0xFFCE54), argb(0f, 0xFFCE54));
        g.fill(x, y, x + w, y + 1, argb(a * 0.18f, 0xFFFFFF));
        g.fill(x, y, x + 2, y + H, argb(a, accent & 0xFFFFFF));

        if (a > 0.6f) VoxeliaUi.icon(g, SkillIcons.of(gain.skill()), x + 5, y + 3, 16);

        int tx = x + 25;
        int maxRight = x + w - 5;
        String amount = String.format(Locale.ROOT, "+%,d", gain.amount());
        // On a narrow card (a small window, a crowded HUD) the right-hand label gives way
        // before the skill's name would be cut short: the name is what the card is about.
        if (levelUp) {
            // "▲ Fishing 79" in gold on the left, the run's XP on the right.
            String head = "▲ " + gain.skill().display() + " " + gain.toLevel();
            boolean roomForAmount = font.width(head) + 6 + font.width(amount) <= maxRight - tx;
            if (roomForAmount) g.drawString(font, amount, maxRight - font.width(amount), y + 3, argb(a, 0x7CFC5A));
            int headRoom = maxRight - tx - (roomForAmount ? font.width(amount) + 6 : 0);
            g.drawString(font, VoxeliaUi.trim(font, head, headRoom), tx, y + 3, argb(a, VoxeliaUi.GOLD & 0xFFFFFF));
        } else {
            int level = ClientSkillData.level(gain.skill());
            boolean max = SkillCurve.xpToNext(ClientSkillData.xp(gain.skill())) <= 0;
            String right = max ? "MAX" : "Lv " + level;
            g.drawString(font, amount, tx, y + 3, argb(a, 0x7CFC5A));
            int nameX = tx + font.width(amount) + 4;
            String full = gain.skill().display();
            boolean roomForRight = nameX + font.width(full) + 5 + font.width(right) <= maxRight;
            if (roomForRight) {
                g.drawString(font, right, maxRight - font.width(right), y + 3,
                    argb(a, (max ? VoxeliaUi.GOOD : 0xFFFFFFFF) & 0xFFFFFF));
            }
            String name = VoxeliaUi.trim(font, full, maxRight - nameX - (roomForRight ? font.width(right) + 5 : 0));
            g.drawString(font, name, nameX, y + 3, argb(a, VoxeliaUi.readable(gain.skill().color()) & 0xFFFFFF));
        }

        int barX = tx, barW = w - (tx - x) - 5, barY = y + 14;
        g.fill(barX - 1, barY - 1, barX + barW + 1, barY + 4, argb(a * 0.56f, 0x04080D));
        g.fill(barX, barY, barX + barW, barY + 3, argb(a * 0.88f, 0x090D12));
        int fw = (int) (barW * XpFeed.smoothFraction(gain.skill()));
        if (fw > 0) {
            int top = VoxeliaUi.brighten(accent, 40), bottom = accent;
            if (levelUp) {
                top = VoxeliaUi.lerp(top, 0xFFFFE9A8, VoxeliaUi.pulse() * 0.6f);
                bottom = VoxeliaUi.lerp(bottom, 0xFFFFCE54, 0.5f);
            }
            g.fillGradient(barX, barY, barX + fw, barY + 3, argb(a, top & 0xFFFFFF), argb(a, bottom & 0xFFFFFF));
            if (fw >= 2) g.fill(barX + fw - 1, barY, barX + fw, barY + 3, argb(a * 0.7f, 0xFFFFFF));
        }
    }

    private static int argb(float alpha, int rgb) {
        int al = Math.max(0, Math.min(255, (int) (255 * alpha)));
        return (al << 24) | (rgb & 0xFFFFFF);
    }
}

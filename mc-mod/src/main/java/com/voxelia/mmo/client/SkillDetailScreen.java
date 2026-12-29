package com.voxelia.mmo.client;

import com.voxelia.mmo.progression.Milestones;
import com.voxelia.mmo.skill.AbilityInfo;
import com.voxelia.mmo.skill.Skill;
import com.voxelia.mmo.skill.SkillCurve;
import com.voxelia.mmo.skill.Talent;
import com.voxelia.mmo.skill.XpRates;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * One skill, everything about it (click a card on the Skills screen): level and XP,
 * a 1–500 timeline of what it unlocks and when, exactly what trains it and what each
 * action pays, its ability with a Select button, and what it's giving you right now.
 * ← and → page through the skills.
 */
public final class SkillDetailScreen extends Screen {
    private static final int PANEL_W = 344;
    private static final int PAD = 8;
    private static final int TITLE_H = 17;
    private static final int FOOTER_H = 14;
    private static final int ROW_H = 10;
    private static final int COL_W = (PANEL_W - 3 * PAD) / 2;
    private static final int MAX_ROWS = 8;
    private static final Pattern LEADING_INT = Pattern.compile("^(\\d+)");

    private record Hit(int x1, int y1, int x2, int y2, List<Component> tip) {}

    private final ScreenMenu menu = new ScreenMenu();
    private final PanelFit fit = new PanelFit();
    private final List<Hit> hits = new ArrayList<>();
    private Skill skill;
    private int[] backLink = new int[4];
    private int[] selectBtn = new int[4];
    private int[] talentLink = new int[4];
    private int[] prevBtn = new int[4];
    private int[] nextBtn = new int[4];
    private long selectFlashMs;

    public SkillDetailScreen(Skill skill) {
        super(Component.literal("Voxelia — " + skill.display()));
        this.skill = skill;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        float e = VoxeliaUi.introT();
        g.pose().pushPose();
        g.pose().translate(0, (1f - e) * 6f, 0);
        hits.clear();

        int h = TITLE_H + 4 + 32 + 3 + 9 + 2 + 5 + 12 + 29 + 4 + ROW_H + MAX_ROWS * ROW_H + 11 + 3 + FOOTER_H;
        int x = (this.width - PANEL_W) / 2 - menu.panelShift(this.font, PANEL_W, this.width);
        int y = (this.height - h) / 2;

        // Too small a GUI for the panel (4:3 / 5:4 at auto scale): shrink it to fit and map
        // the mouse into layout space; tooltips still draw at the real pointer.
        boolean fitted = fit.begin(g, PANEL_W, h, this.width, this.height);
        final int screenMouseX = mouseX, screenMouseY = mouseY;
        mouseX = (int) Math.floor(fit.x(mouseX));
        mouseY = (int) Math.floor(fit.y(mouseY));
        boolean live = !menu.isOpen();
        int accent = 0xFF000000 | skill.color();
        int readable = VoxeliaUi.readable(skill.color());

        VoxeliaUi.panel(g, x, y, PANEL_W, h);
        VoxeliaUi.titleBar(g, this.font, x, y, PANEL_W, "");
        int totalPts = 0;
        for (Skill s : Skill.values()) totalPts += ClientTalents.available(s);
        menu.renderButton(g, this.font, x, y, PANEL_W, mouseX, mouseY, totalPts > 0);

        // Breadcrumb: "‹ SKILLS / MINING" — the first part goes back.
        String back = "‹ SKILLS";
        backLink = new int[]{x + 4, y + 1, x + 8 + this.font.width(back), y + 15};
        boolean overBack = live && in(backLink, mouseX, mouseY);
        g.drawString(this.font, back, x + 6, y + 4, overBack ? VoxeliaUi.brighten(VoxeliaUi.LINK, 40) : VoxeliaUi.LINK);
        int bx = x + 6 + this.font.width(back);
        bx = seg(g, bx, y + 4, "  /  ", VoxeliaUi.DISABLED);
        g.drawString(this.font, skill.display().toUpperCase(Locale.ROOT), bx, y + 4, readable);

        // ── Hero: big icon, name, level, total XP ───────────────────────────
        int xp = ClientSkillData.xp(skill);
        int level = SkillCurve.levelForXp(xp);
        int into = SkillCurve.xpIntoLevel(xp);
        int span = SkillCurve.xpToNext(xp);
        boolean maxed = span <= 0;
        int hy = y + TITLE_H + 4;
        int ix = x + PAD + 2, iy = hy;
        g.fill(ix - 2, iy - 2, ix + 34, iy + 34, 0x50000000);
        g.fill(ix - 2, iy - 2, ix + 34, iy - 1, 0x30000000);
        g.fill(ix - 2, iy + 33, ix + 34, iy + 34, (accent & 0xFFFFFF) | 0x90000000);
        VoxeliaUi.icon(g, SkillIcons.of(skill), ix, iy, 32);

        int nx = ix + 42;
        g.pose().pushPose();
        g.pose().translate(nx, hy + 1, 0);
        g.pose().scale(2f, 2f, 1f);
        g.drawString(this.font, skill.display(), 0, 0, readable);
        g.pose().popPose();
        String sub = "Level " + level + "  ·  " + skill.noun();
        int subEnd = seg(g, nx, hy + 22, sub, VoxeliaUi.MUTED);
        int pts = ClientTalents.available(skill);
        if (pts > 0) {
            String pill = pts + (pts == 1 ? " point" : " points");
            VoxeliaUi.pill(g, this.font, subEnd + 8 + this.font.width(pill) + 8, hy + 20, pill, 0x6EE86E, true);
        }
        String total = String.format(Locale.ROOT, "%,d XP", xp);
        g.drawString(this.font, total, x + PANEL_W - PAD - this.font.width(total), hy + 4, VoxeliaUi.TEXT);
        String tlabel = maxed ? "MAX LEVEL" : "total";
        g.drawString(this.font, tlabel, x + PANEL_W - PAD - this.font.width(tlabel), hy + 14,
            maxed ? VoxeliaUi.GOOD : VoxeliaUi.DISABLED);

        // ── XP to next level ────────────────────────────────────────────────
        int ly = hy + 32 + 3;
        if (maxed) {
            g.drawString(this.font, "Every level earned — " + skill.display() + " is maxed out.", x + PAD, ly, VoxeliaUi.GOOD);
        } else {
            g.drawString(this.font, String.format(Locale.ROOT, "%,d / %,d XP to level %d", into, span, level + 1),
                x + PAD, ly, VoxeliaUi.TEXT);
            String pct = (int) (100f * into / span) + "%";
            g.drawString(this.font, pct, x + PANEL_W - PAD - this.font.width(pct), ly, VoxeliaUi.MUTED);
        }
        VoxeliaUi.bar(g, x + PAD, ly + 11, PANEL_W - 2 * PAD, 5, maxed ? 1f : XpFeed.smoothFraction(skill),
            maxed ? 0x7CFC00 : skill.color(), true);

        // ── Timeline: level 1 → 500 with everything this skill unlocks ──────
        int ty = ly + 11 + 5 + 12;
        drawTimeline(g, x + PAD + 4, x + PANEL_W - PAD - 4, ty, level, accent, readable, mouseX, mouseY, live);

        // ── Left: how to train ──────────────────────────────────────────────
        int cy = ty + 29 + 4;
        int lx = x + PAD;
        g.drawString(this.font, "HOW TO TRAIN", lx, cy, VoxeliaUi.MUTED);
        double rate = ClientPerks.xpMultiplier() * prodigyMultiplier();
        if (Math.abs(rate - 1.0) > 0.001) {
            String r = String.format(Locale.ROOT, "×%.2f", rate);
            int rx1 = lx + COL_W - this.font.width(r);
            g.drawString(this.font, r, rx1, cy, VoxeliaUi.GOOD);
            hits.add(new Hit(rx1 - 2, cy - 2, lx + COL_W + 1, cy + 10, List.of(
                Component.literal("Your XP rate for " + skill.display()).withStyle(ChatFormatting.GOLD),
                Component.literal(String.format(Locale.ROOT, "Server rate  ×%.2f", ClientPerks.xpMultiplier()))
                    .withStyle(ChatFormatting.GRAY),
                Component.literal(String.format(Locale.ROOT, "Prodigy talent  ×%.2f", prodigyMultiplier()))
                    .withStyle(ChatFormatting.GRAY),
                Component.literal("The table shows base XP before these.").withStyle(ChatFormatting.DARK_GRAY))));
        } else {
            String xpHead = "XP";
            g.drawString(this.font, xpHead, lx + COL_W - this.font.width(xpHead), cy, VoxeliaUi.DISABLED);
        }
        List<XpRates.Row> rows = XpRates.guide(skill);
        int ry = cy + ROW_H + 1;
        for (int i = 0; i < Math.min(MAX_ROWS, rows.size()); i++) {
            XpRates.Row row = rows.get(i);
            int rowY = ry + i * ROW_H;
            if (i % 2 == 0) g.fill(lx - 2, rowY - 1, lx + COL_W + 2, rowY + ROW_H - 1, 0x0CFFFFFF);
            int valW = this.font.width(row.xp());
            g.drawString(this.font, VoxeliaUi.trim(this.font, row.source(), COL_W - valW - 6), lx, rowY, VoxeliaUi.TEXT);
            g.drawString(this.font, row.xp(), lx + COL_W - valW, rowY, VoxeliaUi.GOLD);
        }
        String note = XpRates.guideNote(skill);
        if (skill == Skill.COMBAT) {
            note = String.format(Locale.ROOT, "Spawner and bred mobs pay ×%.2f.", ClientPerks.farmedMultiplier());
        }
        int shown = Math.min(MAX_ROWS, rows.size());
        if (!note.isEmpty()) {
            g.drawString(this.font, VoxeliaUi.trim(this.font, note, COL_W), lx, ry + shown * ROW_H + 3, VoxeliaUi.MUTED);
        }
        // Short tables leave room for the question players actually ask: how much more?
        if (shown <= 4 && !maxed) {
            drawNextLevelEstimate(g, lx, ry + shown * ROW_H + 18, rows, span - into, rate, y + h - FOOTER_H - 1);
        }

        // ── Right: the ability card, then live perks ────────────────────────
        int rx = x + PAD + COL_W + PAD;
        drawAbilityCard(g, rx, cy - 2, mouseX, mouseY, live, readable);
        int py = cy - 2 + 50 + 4;
        g.drawString(this.font, "PERKS NOW", rx, py, VoxeliaUi.MUTED);
        List<String> perks = ClientPerks.bullets(skill);
        if (perks.isEmpty()) {
            g.drawString(this.font, "Waiting for the server…", rx, py + ROW_H + 1, VoxeliaUi.DISABLED);
        }
        for (int i = 0; i < Math.min(4, perks.size()); i++) {
            g.drawString(this.font, VoxeliaUi.trim(this.font, "· " + perks.get(i), COL_W), rx,
                py + ROW_H + 1 + i * ROW_H, 0xFF8FE3F0);
        }

        // ── Footer: browse skills, and the talent summary with a link ──────
        int footY = y + h - FOOTER_H;
        VoxeliaUi.footer(g, x, footY, PANEL_W, FOOTER_H);
        int fy = footY + 3;
        prevBtn = new int[]{x + PAD - 2, footY, x + PAD + this.font.width("◀") + 2, footY + FOOTER_H};
        boolean overPrev = live && in(prevBtn, mouseX, mouseY);
        g.drawString(this.font, "◀", x + PAD, fy, overPrev ? 0xFFFFFFFF : VoxeliaUi.LINK);
        int fx = x + PAD + this.font.width("◀") + 4;
        Skill prev = cycle(-1), next = cycle(1);
        fx = seg(g, fx, fy, prev.display(), VoxeliaUi.MUTED);
        fx = seg(g, fx, fy, "  ·  ", VoxeliaUi.DISABLED);
        fx = seg(g, fx, fy, next.display(), VoxeliaUi.MUTED);
        nextBtn = new int[]{fx + 2, footY, fx + 6 + this.font.width("▶"), footY + FOOTER_H};
        boolean overNext = live && in(nextBtn, mouseX, mouseY);
        g.drawString(this.font, "▶", fx + 4, fy, overNext ? 0xFFFFFFFF : VoxeliaUi.LINK);

        int spent = ClientTalents.spentIn(skill);
        int cap = Talent.forSkill(skill).size() * ClientTalents.maxRank();
        String link = "Talent Tree " + spent + "/" + cap + " ›";
        int linkX = x + PANEL_W - PAD - this.font.width(link);
        talentLink = new int[]{linkX - 2, footY, x + PANEL_W - PAD + 2, footY + FOOTER_H};
        boolean overLink = live && in(talentLink, mouseX, mouseY);
        g.drawString(this.font, link, linkX, fy, overLink ? VoxeliaUi.brighten(VoxeliaUi.LINK, 40) : VoxeliaUi.LINK);

        menu.renderDropdown(g, this.font, ScreenMenu.Page.SKILL_DETAIL, mouseX, mouseY);
        fit.end(g, fitted);
        g.pose().popPose();
        super.render(g, mouseX, mouseY, partialTick);
        g.flush(); // finish the panel before any tooltip, or its text bleeds through

        if (!live) return;
        for (Hit hit : hits) {
            if (mouseX >= hit.x1 && mouseX < hit.x2 && mouseY >= hit.y1 && mouseY < hit.y2) {
                g.renderComponentTooltip(this.font, hit.tip, screenMouseX, screenMouseY);
                break;
            }
        }
    }

    /**
     * The 1–500 track: filled to the current level, a tick for every talent point,
     * diamonds for the ability and passives, a pointer for "you are here" and a label
     * for the next thing that unlocks.
     */
    private void drawTimeline(GuiGraphics g, int x0, int x1, int ty, int level, int accent, int readable,
                              int mouseX, int mouseY, boolean live) {
        int max = SkillCurve.MAX_LEVEL;
        int w = x1 - x0;
        int trackY = ty + 12;
        g.fill(x0 - 1, trackY - 1, x1 + 1, trackY + 4, 0x9004080D);
        g.fill(x0, trackY, x1, trackY + 3, VoxeliaUi.TRACK);
        int filled = x0 + Math.round(w * (level - 1) / (float) (max - 1));
        if (filled > x0) {
            g.fillGradient(x0, trackY, filled, trackY + 3, VoxeliaUi.brighten(accent, 40), accent);
            g.fill(x0, trackY, filled, trackY + 1, 0x50FFFFFF);
        }

        // Talent-point ticks under the track — thinned out if a server's settings put
        // them closer than 3 px apart, so the track stays readable.
        int per = Math.max(1, ClientTalents.levelsPerPoint());
        int every = per;
        while (w * every / (float) (max - 1) < 3f) every += per;
        for (int lv = every; lv <= max; lv += every) {
            int px = pos(x0, w, lv);
            boolean got = level >= lv;
            g.fill(px, trackY + 4, px + 1, trackY + 7, got ? 0xFFFFCE54 : 0xFF3A4652);
        }

        // Special milestones: the ability and any passives this skill owns.
        record Mark(int level, String name, String what, boolean ability) {}
        List<Mark> marks = new ArrayList<>();
        int abilityAt = ClientAbilities.unlockLevel(skill);
        if (abilityAt > 0) marks.add(new Mark(abilityAt, skill.abilityName(), AbilityInfo.description(skill), true));
        for (Milestones.Kind k : Milestones.Kind.values()) {
            if (k == Milestones.Kind.ABILITY || Milestones.passiveSkill(k) != skill) continue;
            int at = ClientPerks.passiveLevel(k);
            if (at > 0) marks.add(new Mark(at, AbilityInfo.passiveName(k.name()), AbilityInfo.passiveDescription(k.name()), false));
        }
        for (Mark m : marks) {
            int px = pos(x0, w, m.level);
            boolean got = level >= m.level;
            int col = got ? (m.ability ? VoxeliaUi.LINK : VoxeliaUi.GOOD) : 0xFF6A7580;
            diamond(g, px, trackY + 1, m.ability ? 4 : 3, col);
            List<Component> tip = new ArrayList<>();
            tip.add(Component.literal(m.name + " · Lv " + m.level).withStyle(got ? ChatFormatting.AQUA : ChatFormatting.GOLD));
            tip.add(Component.literal(m.what).withStyle(ChatFormatting.GRAY));
            tip.add(got ? Component.literal("Unlocked").withStyle(ChatFormatting.GREEN)
                : Component.literal((m.level - level) + " levels to go").withStyle(ChatFormatting.RED));
            hits.add(new Hit(px - 5, trackY - 5, px + 6, trackY + 8, tip));
        }

        // "You are here": a pointer above the track, with the level.
        int cur = pos(x0, w, level);
        g.fill(cur - 2, trackY - 4, cur + 3, trackY - 3, 0xFFFFFFFF);
        g.fill(cur - 1, trackY - 3, cur + 2, trackY - 2, 0xFFFFFFFF);
        g.fill(cur, trackY - 2, cur + 1, trackY - 1, 0xFFFFFFFF);
        String here = "Lv " + level;
        int hx = Math.max(x0, Math.min(x1 - this.font.width(here), cur - this.font.width(here) / 2));
        g.drawString(this.font, here, hx, ty - 1, 0xFFFFFFFF);
        if (hx > x0 + 10) g.drawString(this.font, "1", x0 - 1, ty - 1, VoxeliaUi.DISABLED);
        String maxLabel = String.valueOf(max);
        if (hx + this.font.width(here) < x1 - this.font.width(maxLabel) - 4) {
            g.drawString(this.font, maxLabel, x1 - this.font.width(maxLabel) + 1, ty - 1, VoxeliaUi.DISABLED);
        }

        // The next thing that unlocks, labelled under the track.
        int nextAt = Integer.MAX_VALUE;
        String nextName = null;
        for (Mark m : marks) {
            if (m.level > level && m.level < nextAt) { nextAt = m.level; nextName = m.name; }
        }
        int nextPoint = level >= max ? Integer.MAX_VALUE : (level / per + 1) * per;
        if (nextPoint < nextAt && nextPoint <= max) { nextAt = nextPoint; nextName = "Talent point"; }
        if (nextName != null) {
            String label = "Next: " + nextName + " at " + nextAt + "  (" + (nextAt - level) + " to go)";
            int nxp = pos(x0, w, nextAt);
            int lx = Math.max(x0, Math.min(x1 - this.font.width(label), nxp - this.font.width(label) / 2));
            g.fill(nxp, trackY + 4, nxp + 1, trackY + 9, 0xFFFFCE54);
            g.drawString(this.font, label, lx, trackY + 10, VoxeliaUi.GOLD);
        } else {
            String done = "Everything on this track is unlocked.";
            g.drawString(this.font, done, x0 + (w - this.font.width(done)) / 2, trackY + 10, VoxeliaUi.GOOD);
        }
    }

    private static int pos(int x0, int w, int level) {
        return x0 + Math.round(w * (Math.max(1, level) - 1) / (float) (SkillCurve.MAX_LEVEL - 1));
    }

    /** A small pixel diamond centred on (cx, cy) with a dark outline. */
    private static void diamond(GuiGraphics g, int cx, int cy, int r, int color) {
        for (int i = -r - 1; i <= r + 1; i++) {
            int half = r + 1 - Math.abs(i);
            g.fill(cx - half, cy + i, cx + half + 1, cy + i + 1, 0xFF0B1118);
        }
        for (int i = -r; i <= r; i++) {
            int half = r - Math.abs(i);
            g.fill(cx - half, cy + i, cx + half + 1, cy + i + 1, color);
        }
    }

    private void drawAbilityCard(GuiGraphics g, int x, int y, int mouseX, int mouseY, boolean live, int readable) {
        int w = COL_W, h = 50;
        g.fillGradient(x - 3, y, x + w + 3, y + h, 0x401E2B3A, 0x30131C27);
        g.fill(x - 3, y, x - 2, y + h, 0xFF000000 | skill.color());

        int at = ClientAbilities.unlockLevel(skill);
        boolean unlocked = ClientAbilities.unlocked(skill);
        boolean selected = unlocked && ClientAbilities.selectedSkill() == skill;
        g.drawString(this.font, skill.abilityName(), x + 2, y + 3, readable);
        int cd = ClientPerks.cooldownSeconds(skill);
        if (cd > 0) {
            String cdText = "⟳ " + formatSeconds(cd);
            g.drawString(this.font, cdText, x + w - this.font.width(cdText), y + 3, VoxeliaUi.MUTED);
        }
        List<FormattedCharSequence> lines = this.font.split(Component.literal(AbilityInfo.description(skill)), w - 2);
        for (int i = 0; i < Math.min(2, lines.size()); i++) {
            g.drawString(this.font, lines.get(i), x + 2, y + 14 + i * ROW_H, VoxeliaUi.TEXT);
        }

        int sy = y + 36;
        selectBtn = new int[4];
        if (at <= 0) {
            g.drawString(this.font, "Disabled on this server", x + 2, sy, VoxeliaUi.DISABLED);
        } else if (!unlocked) {
            VoxeliaUi.lock(g, x + 2, sy - 1, 0xFFC8D0D8);
            int togo = at - ClientSkillData.level(skill);
            g.drawString(this.font, "Unlocks at Lv " + at + "  ·  " + togo + " to go", x + 12, sy, 0xFFEF7A78);
        } else if (selected) {
            String key = VoxeliaUi.trim(this.font, VoxeliaKeys.USE_ABILITY.getTranslatedKeyMessage().getString(), 40);
            g.drawString(this.font, VoxeliaUi.trim(this.font, "✔ Selected  ·  press [" + key + "] to use", w - 2),
                x + 2, sy, VoxeliaUi.LINK);
        } else {
            String label = "Select";
            int bw = this.font.width(label) + 14;
            selectBtn = new int[]{x + 1, sy - 3, x + 1 + bw, sy + 9};
            boolean over = live && in(selectBtn, mouseX, mouseY);
            int base = over ? 0xFF4FA35A : 0xFF3C8A47;
            g.fill(selectBtn[0], selectBtn[1], selectBtn[2], selectBtn[3], base);
            g.fill(selectBtn[0], selectBtn[1], selectBtn[2], selectBtn[1] + 1, 0x60FFFFFF);
            g.fill(selectBtn[0], selectBtn[3] - 1, selectBtn[2], selectBtn[3], 0x50000000);
            g.drawString(this.font, label, x + 8, sy - 1, 0xFFFFFFFF);
            g.drawString(this.font, "make it active", selectBtn[2] + 6, sy - 1, VoxeliaUi.MUTED);
        }
        VoxeliaUi.flash(g, x - 3, y, x + w + 3, y + h, selectFlashMs);
    }

    /**
     * "NEXT LEVEL — 300 XP to go" and, for each simple source, roughly how many of
     * it that is at the player's real rate ("≈ 75 hunger points eaten").
     */
    private void drawNextLevelEstimate(GuiGraphics g, int x, int y, List<XpRates.Row> rows, int remaining,
                                       double rate, int maxY) {
        if (y + ROW_H + 9 > maxY) return;
        g.drawString(this.font, "NEXT LEVEL", x, y, VoxeliaUi.MUTED);
        String left = String.format(Locale.ROOT, "%,d XP to go", remaining);
        g.drawString(this.font, left, x + COL_W - this.font.width(left), y, VoxeliaUi.TEXT);
        int line = 0;
        for (XpRates.Row row : rows) {
            if (line >= 3 || y + ROW_H + 1 + line * ROW_H + 9 > maxY) break; // never into the footer
            if (row.unit() == null) continue; // only plain per-action sources can be counted
            Matcher m = LEADING_INT.matcher(row.xp());
            if (!m.find()) continue;
            // The server rounds each award and pays at least 1, so count in whole awards.
            int each = Math.max(1, (int) Math.round(Integer.parseInt(m.group(1)) * rate));
            int count = (int) Math.ceil(remaining / (double) each);
            String text = String.format(Locale.ROOT, "≈ %,d ", count);
            int tx = x + 4;
            g.drawString(this.font, text, tx, y + ROW_H + 1 + line * ROW_H, VoxeliaUi.GOLD);
            String what = VoxeliaUi.trim(this.font, row.unit(), COL_W - 4 - this.font.width(text));
            g.drawString(this.font, what, tx + this.font.width(text), y + ROW_H + 1 + line * ROW_H, VoxeliaUi.TEXT);
            line++;
        }
    }

    private double prodigyMultiplier() {
        Talent prodigy = Talent.of(skill, Talent.Category.XP);
        return prodigy == null ? 1.0 : prodigy.multiplierAt(ClientTalents.rank(prodigy));
    }

    private static String formatSeconds(int s) {
        if (s < 60) return s + "s";
        return (s % 60 == 0) ? (s / 60) + "m" : (s / 60) + "m " + (s % 60) + "s";
    }

    private Skill cycle(int dir) {
        Skill[] all = Skill.values();
        return all[((skill.ordinal() + dir) % all.length + all.length) % all.length];
    }

    private void page(int dir) {
        skill = cycle(dir);
        click(1.2f);
    }

    private static void click(float pitch) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, pitch));
    }

    private int seg(GuiGraphics g, int x, int y, String text, int color) {
        g.drawString(this.font, text, x, y, color);
        return x + this.font.width(text);
    }

    private static boolean in(int[] r, double mx, double my) {
        return r != null && mx >= r[0] && mx < r[2] && my >= r[1] && my < r[3];
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        mouseX = fit.x(mouseX);
        mouseY = fit.y(mouseY);
        if (button == 0) {
            if (menu.mouseClicked(mouseX, mouseY, ScreenMenu.Page.SKILL_DETAIL)) return true;
            if (in(backLink, mouseX, mouseY)) {
                click(1.0f);
                Minecraft.getInstance().setScreen(new SkillsScreen());
                return true;
            }
            if (in(selectBtn, mouseX, mouseY) && ClientAbilities.select(skill)) {
                selectFlashMs = Util.getMillis();
                Minecraft.getInstance().getSoundManager()
                    .play(SimpleSoundInstance.forUI(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.4f));
                return true;
            }
            if (in(talentLink, mouseX, mouseY)) {
                click(1.0f);
                Minecraft.getInstance().setScreen(new TalentScreen(skill));
                return true;
            }
            if (in(prevBtn, mouseX, mouseY)) { page(-1); return true; }
            if (in(nextBtn, mouseX, mouseY)) { page(1); return true; }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            if (menu.close()) return true;
            Minecraft.getInstance().setScreen(new SkillsScreen()); // ESC steps back, not out
            return true;
        }
        // Arrow keys only: A/D are movement keys, and a held strafe key's repeats would
        // spin through every page the moment this screen opened.
        if (keyCode == GLFW.GLFW_KEY_LEFT) { page(-1); return true; }
        if (keyCode == GLFW.GLFW_KEY_RIGHT) { page(1); return true; }
        if (VoxeliaKeys.OPEN_MENU.matches(keyCode, scanCode)) {
            Minecraft.getInstance().setScreen(new SkillsScreen());
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /**
     * No vanilla backdrop at all — no blur and no dimming. Screen.render draws the
     * background first, and these screens call super.render after drawing their panel,
     * so the vanilla backdrop used to land ON TOP of the panel and dim everything but
     * the item icons. The live game shows through, crisp.
     */
    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {}
}

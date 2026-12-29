package com.jrpetty.mobtrumps.client;

import com.jrpetty.mobtrumps.DeckManager;
import com.jrpetty.mobtrumps.DuelTables;
import com.jrpetty.mobtrumps.TableActionPayload;
import com.jrpetty.mobtrumps.game.BattleLayout;
import com.jrpetty.mobtrumps.game.BenchLayout;
import com.jrpetty.mobtrumps.game.MobCard;
import com.jrpetty.mobtrumps.game.MobCards;
import com.mojang.math.Axis;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The dueling table's home screen — the casino floor of Mob Trumps. Everything
 * eases in when it opens: the title pops, the VS AI panel slides in from the
 * left, VS PLAYER from the right and the deck bar rises from the bottom, with
 * hit-boxes tracking the animation the whole way. Pick VS AI (easy / normal /
 * hard) or VS PLAYER (best of 1/3/5, or draft), and choose whether you battle
 * with your own deck — previewed face-up in a little fan — or a random deal.
 */
public class TableMenuScreen extends Screen {

    // felt & trim palette
    /** Where the deck fan's centre sits, measured back from the panel's right edge. */
    private static final int FAN_INSET = 40;
    /** Half the fan's drawn width, tilt included — the button row must clear it. */
    private static final int FAN_HALF_W = 26;

    private static final int FELT_LIGHT = 0xFF14503C;
    private static final int FELT_DARK = 0xFF072A1F;
    private static final int PANEL = 0xC0081E16;
    private static final int PANEL_EDGE = 0xFF2E5C48;
    private static final int GOLD = 0xFFE9C46A;
    private static final int GOLD_DIM = 0xFF9A7F45;
    private static final int TEXT_DIM = 0xFFB9C8C0;

    private static final long ENTER_MS = 300L;

    private final BlockPos pos;
    private final String seatedName;
    private final int seatedMode;
    private final boolean selfSeated;

    /** Remembered for the session so re-opening the table keeps your choice. */
    private static boolean useMyDeck = true;

    private record Btn(String key, int x, int y, int w, int h, boolean enabled) {
        boolean hit(double mx, double my) {
            return enabled && mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    /** The button of the side game this player left half played, or empty. */
    private final String waiting;
    private final List<Btn> buttons = new ArrayList<>();
    private final long openedAt = System.currentTimeMillis();

    public TableMenuScreen(BlockPos pos, String seatedName, int seatedMode, boolean selfSeated, String waiting) {
        super(Component.literal("Dueling Table"));
        this.waiting = waiting == null ? "" : waiting;
        this.pos = pos;
        this.seatedName = seatedName == null ? "" : seatedName;
        this.seatedMode = seatedMode;
        this.selfSeated = selfSeated;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** A deck plays once it holds a full hand — exactly what every game deals. */
    private boolean deckReady() {
        return ClientCollection.deck().size() >= DeckManager.DECK_SIZE;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // vanilla background (and its blur pass) FIRST — calling this at the end
        // of the frame blurs the whole menu instead of the world behind it
        super.render(g, mouseX, mouseY, partialTick);
        long t = System.currentTimeMillis() - openedAt;
        float in = easeOutCubic(Mth.clamp(t / (float) ENTER_MS, 0f, 1f));
        buttons.clear();

        // --- the table: layered felt, speckle grain, vignette, gold rails ---
        g.fillGradient(0, 0, width, height, FELT_LIGHT, FELT_DARK);
        for (int i = 0; i < 90; i++) {
            int sx = (i * 97 + 31) % Math.max(1, width);
            int sy = (i * 61 + 17) % Math.max(1, height);
            g.fill(sx, sy, sx + 1, sy + 1, 0x0DFFFFFF);
        }
        g.fillGradient(0, 0, width, height / 3, 0x66000000, 0x00000000);
        g.fillGradient(0, height * 2 / 3, width, height, 0x00000000, 0x88000000);
        g.fill(0, 0, width, 2, GOLD_DIM);
        g.fill(0, height - 2, width, height, GOLD_DIM);

        // decorative tilted card backs breathing on the felt
        decoCard(g, 30, height - 46, -14f + 2f * (float) Math.sin(t / 900.0));
        decoCard(g, width - 64, height - 42, 11f + 2f * (float) Math.sin(t / 760.0 + 1.7));

        // --- title: pops in with overshoot, then wears a slow shine sweep ---
        float titleScale = 2.1f * easeOutBack(Mth.clamp(t / (float) ENTER_MS, 0f, 1f));
        var pose = g.pose();
        pose.pushPose();
        pose.translate(width / 2f, 22f, 0);
        pose.scale(Math.max(0.05f, titleScale), Math.max(0.05f, titleScale), 1f);
        String title = "MOB TRUMPS";
        // a glint that runs through the letters themselves, one after another
        float glint = t < ENTER_MS || ClientPrefs.reducedMotion() ? -9f : ((t - ENTER_MS) % 2600L) / 2600f * 26f - 4f;
        int tx = -font.width(title) / 2;
        for (int i = 0; i < title.length(); i++) {
            String c = title.substring(i, i + 1);
            float near = Math.max(0f, 1f - Math.abs(i - glint) / 1.6f);
            g.drawString(font, c, tx, -4, mix(GOLD, 0xFFFFFFFF, near * 0.85f), true);
            tx += font.width(c);
        }
        pose.popPose();
        g.drawCenteredString(font, "— DUELING TABLE —", width / 2, 38, TEXT_DIM);

        BenchLayout.Layout L = BenchLayout.solve(width, height);
        // panels slide in from their own side; rects follow the same offsets
        int slide = Math.round((1f - in) * 34f);
        BattleLayout.Rect ai = shift(L.left(), -slide, 0);
        BattleLayout.Rect pvp = shift(L.right(), slide, 0);
        tooltip = null;

        // --- VS AI: how hard, the campaign it builds to, and the side games ---
        panel(g, ai.x(), ai.y(), ai.w(), ai.h(), "VS  AI");
        tile(g, "cpu_0", L.tile(ai, 0, 0, 3), "EASY", "", 1, 0xFF2E7D46,
                "Picks at random and rarely uses an item. Six cards each, at most ten rounds.", mouseX, mouseY);
        tile(g, "cpu_1", L.tile(ai, 0, 1, 3), "NORMAL", "", 2, 0xFF2A5F8A,
                "Leads its best stat, and saves its totem and TNT for the right card.", mouseX, mouseY);
        tile(g, "cpu_2", L.tile(ai, 0, 2, 3), "HARD", "", 3, 0xFF8A3A2E,
                "Plays the odds, bluffs, and uses every item it has. Its cards are levelled to match your holos.",
                mouseX, mouseY);
        int cleared = ClientCampaign.clearedCount();
        int missions = com.jrpetty.mobtrumps.game.CampaignDecks.count();
        tile(g, "campaign", L.tile(ai, 1, 0, 1), "CAMPAIGN",
                cleared >= missions ? "Every mission is yours" : "Mission " + (cleared + 1) + " is next · "
                        + cleared + " of " + missions + " cleared", 0, 0xFF5A3A8A,
                "One deck after another, from the farmyard to the bosses. Clear one for its Trophy card.",
                mouseX, mouseY);
        tile(g, "twentyone", L.tile(ai, 2, 0, 2), "TWENTY-ONE", "Call, then turn", 0, 0xFF7A5AA8,
                "Call a stat, then the card turns. Closest to 21 without going over.", mouseX, mouseY);
        tile(g, "guesswho", L.tile(ai, 2, 1, 2), "GUESS WHO", "Find the mob", 0, 0xFF2E6E8A,
                "Ask questions until 81 mobs are down to one.", mouseX, mouseY);
        tile(g, "bluff", L.tile(ai, 3, 0, 2), "MOB BLUFF", "Lie about it", 0, 0xFF2C6E49,
                "Play face down, say what it was, and hope they believe you.", mouseX, mouseY);
        tile(g, "memory", L.tile(ai, 3, 1, 2), "MEMORY", "Keep the pairs", 0, 0xFF8A6A2E,
                "Turn two cards at a time and keep every pair you find.", mouseX, mouseY);

        // --- VS PLAYER ---
        panel(g, pvp.x(), pvp.y(), pvp.w(), pvp.h(), "VS  PLAYER");
        String modeLabel = DuelTables.Mode.values()[
                Mth.clamp(seatedMode, 0, DuelTables.Mode.values().length - 1)].label;
        if (!seatedName.isEmpty() && !selfSeated) {
            // someone is waiting: one big pulsing challenge button
            BattleLayout.Rect top = L.tile(pvp, 0, 0, 1);
            float pulse = 0.75f + 0.25f * (float) Math.sin(t / 300.0);
            int glow = ((int) (0x50 * pulse) << 24) | 0x00FFD54A;
            int cy = pvp.y() + BenchLayout.HEAD_H + 12;
            g.fill(top.x() - 3, cy - 3, top.right() + 3, cy + 31, glow);
            bigButton(g, "challenge", top.x(), cy, top.w(), 28,
                    fit("CHALLENGE " + seatedName.toUpperCase(Locale.ROOT), top.w() - 8),
                    0xFF9A6A18, 0xFFC08A28, mouseX, mouseY, true);
            drawCenteredFitted(g, "They chose " + modeLabel, pvp.midX(), cy + 40, top.w(), GOLD);
            drawCenteredFitted(g, "Sit down and play them", pvp.midX(), cy + 53, top.w(), TEXT_DIM);
        } else if (selfSeated) {
            // gentle "waiting" dots so the seat feels alive
            String dots = ".".repeat((int) ((t / 400) % 4));
            BattleLayout.Rect top = L.tile(pvp, 0, 0, 1);
            int cy = pvp.y() + BenchLayout.HEAD_H + 12;
            drawCenteredFitted(g, "You're seated — " + modeLabel, pvp.midX(), cy, top.w(), GOLD);
            drawCenteredFitted(g, "Waiting for a challenger" + dots, pvp.midX(), cy + 13, top.w(), TEXT_DIM);
            bigButton(g, "stand", top.x() + 8, cy + 30, top.w() - 16, 20, "Stand up",
                    0xFF5A2530, 0xFF7A3140, mouseX, mouseY, true);
        } else {
            // the match lengths across the top and every other seat mode two by
            // two below, driven off the enum so a new game cannot be added
            // server-side and silently missing from this list
            int side = 0;
            for (DuelTables.Mode m : DuelTables.Mode.values()) {
                BattleLayout.Rect r = m.ordinal() < 3 ? L.tile(pvp, 0, m.ordinal(), 3)
                        : L.tile(pvp, 2 + side / 2, side++ % 2, 2);
                tile(g, "seat_" + m.ordinal(), r, m.label.toUpperCase(Locale.ROOT),
                        m.ordinal() < 3 ? "" : seatBlurb(m), 0, seatColor(m),
                        seatRule(m) + " You wait here until another player clicks the table.", mouseX, mouseY);
            }
            tile(g, "ranked", L.tile(pvp, 1, 0, 2), "RANKED", "Your standing", 0, 0xFF2A5F8A,
                    "Your rank, and where everyone stands this season.", mouseX, mouseY);
            tile(g, "hall", L.tile(pvp, 1, 1, 2), "HALL", "Server firsts", 0, 0xFF8A6A1A,
                    "Who on this server found each card first, and who finished each set.", mouseX, mouseY);
        }

        // --- the deck bar: rises in from the bottom ---
        BattleLayout.Rect bar = shift(L.deck(), 0, Math.round((1f - in) * 26f));
        g.fill(bar.x(), bar.y(), bar.right(), bar.bottom(), PANEL);
        g.renderOutline(bar.x(), bar.y(), bar.w(), bar.h(), PANEL_EDGE);
        g.drawString(font, "BATTLE DECK", bar.x() + 8, bar.y() + 5, GOLD, false);
        boolean ready = deckReady();
        int deckN = Math.min(ClientCollection.deck().size(), DeckManager.DECK_SIZE);
        // three choices and the fan of what you are bringing: with the campaign,
        // the ladder and the hall on the panels above, nothing here is squeezed
        int px = bar.x() + 8;
        px = pill(g, "deck_my", px, bar.y() + 17, "My deck " + deckN + "/" + DeckManager.DECK_SIZE,
                useMyDeck && ready, ready, mouseX, mouseY) + 5;
        px = pill(g, "deck_rand", px, bar.y() + 17, "Random", !useMyDeck || !ready, true, mouseX, mouseY) + 5;
        String edit = ready ? "Edit deck" : "Build deck";
        bigButton(g, "deck_edit", px, bar.y() + 17, font.width(edit) + 16, 13, edit,
                0xFF2A5F8A, 0xFF3A7FB4, mouseX, mouseY, true);
        // a dealt hand costs nothing to enter, so beyond its XP it earns nothing
        String note = !ready
                ? "Pick " + DeckManager.DECK_SIZE + " cards to play for keeps — random deals are practice"
                : (useMyDeck ? "Your deck: wins and awards count · every game pays XP"
                             : "Practice: XP only — no wins, no awards");
        int fanCx = bar.right() - FAN_INSET;
        drawFitted(g, note, bar.x() + 8, bar.y() + 33, fanCx - FAN_HALF_W - 10 - bar.x(),
                !ready ? 0xFFCB8A8A : (useMyDeck ? 0xFF8FD08F : TEXT_DIM));

        // a face-up fan of your actual top deck cards, so the choice is real
        fan(g, fanCx, bar.y() + 41, t);

        // slim footer strip so the hint reads as part of the frame
        g.fill(0, height - 13, width, height - 2, 0x66051A12);
        g.drawCenteredString(font, "ESC to close", width / 2, height - 11, 0xFF7E9288);

        if (tooltip != null && minecraft != null) {
            g.renderTooltip(font, Tooltip.splitTooltip(minecraft, Component.literal(tooltip)), mouseX, mouseY);
        }
    }

    private static BattleLayout.Rect shift(BattleLayout.Rect r, int dx, int dy) {
        return new BattleLayout.Rect(r.x() + dx, r.y() + dy, r.w(), r.h());
    }

    // --- widgets ---

    /** Two or three words for the button itself. */
    private static String seatBlurb(DuelTables.Mode m) {
        return switch (m) {
            case BO1, BO3, BO5 -> "";
            case DRAFT -> "Pick your six";
            case MEMORY -> "Most pairs wins";
            case GUESS_WHO -> "Find their mob";
            case BLUFF -> "Catch the lie";
        };
    }

    /** The mode in a sentence, for its tooltip. */
    private static String seatRule(DuelTables.Mode m) {
        return switch (m) {
            case BO1 -> "One game decides it.";
            case BO3 -> "First to two wins.";
            case BO5 -> "First to three wins.";
            case DRAFT -> "Take turns picking six from a pool of every card, then play them.";
            case MEMORY -> "Turn two cards a turn; most pairs wins.";
            case GUESS_WHO -> "Each of you picks a mob for the other to find.";
            case BLUFF -> "Head to head, with your stake on the table.";
        };
    }

    private static int seatColor(DuelTables.Mode m) {
        return switch (m) {
            case BO1, BO3, BO5 -> 0xFF3A5E2C;
            case DRAFT -> 0xFF5E4A8A;
            case MEMORY -> 0xFF8A6A2E;
            case GUESS_WHO -> 0xFF2E6E8A;
            case BLUFF -> 0xFF2C6E49;
        };
    }

    private void panel(GuiGraphics g, int x, int y, int w, int h, String head) {
        g.fill(x + 2, y + 3, x + w + 2, y + h + 3, 0x44000000); // drop shadow
        g.fill(x, y, x + w, y + h, PANEL);
        g.renderOutline(x, y, w, h, PANEL_EDGE);
        g.fill(x, y, x + w, y + 14, 0x66000000);
        g.fill(x, y + 14, x + w, y + 15, GOLD_DIM);
        g.drawCenteredString(font, head, x + w / 2, y + 3, GOLD);
        // little gold L-marks in the corners
        int len = 6;
        for (int[] c : new int[][]{{x + 3, y + 3, 1, 1}, {x + w - 3, y + 3, -1, 1},
                {x + 3, y + h - 3, 1, -1}, {x + w - 3, y + h - 3, -1, -1}}) {
            g.fill(c[0], c[1], c[0] + c[2] * len, c[1] + c[3], GOLD_DIM);
            g.fill(c[0], c[1], c[0] + c[2], c[1] + c[3] * len, GOLD_DIM);
        }
    }

    /** The rule for whatever the mouse is on, drawn last so nothing covers it. */
    private String tooltip;

    /**
     * One mode: a label, difficulty pips or a short second line where there is
     * height for it, and the full rule in a tooltip.
     */
    private void tile(GuiGraphics g, String key, BattleLayout.Rect r, String label, String blurb, int pips,
                      int base, String rule, int mouseX, int mouseY) {
        Btn btn = new Btn(key, r.x(), r.y(), r.w(), r.h(), true);
        buttons.add(btn);
        boolean unfinished = key.equals(waiting);
        if (unfinished) {
            blurb = "Still in play";
            rule = "You left this game half played. Go back to it here.";
            float pulse = ClientPrefs.reducedMotion() ? 1f
                    : 0.65f + 0.35f * (float) Math.sin((System.currentTimeMillis() - openedAt) / 300.0);
            g.fill(r.x() - 2, r.y() - 2, r.right() + 2, r.bottom() + 2, (int) (0xB0 * pulse) << 24 | GOLD & 0xFFFFFF);
        }
        boolean hover = btn.hit(mouseX, mouseY);
        if (hover) {
            // layered outer glow instead of scaling, so hit-boxes never lie
            g.fill(r.x() - 2, r.y() - 2, r.right() + 2, r.bottom() + 2, 0x3CE9C46A);
            tooltip = "§e" + label + "§r\n" + rule;
        }
        int top = hover ? brighten(base) : base;
        g.fillGradient(r.x(), r.y(), r.right(), r.bottom(), top, ClientPrefs.scale(top, 0.72f));
        g.fill(r.x(), r.y(), r.right(), r.y() + 1, 0x50FFFFFF);
        g.renderOutline(r.x(), r.y(), r.w(), r.h(), hover || unfinished ? GOLD : 0x66FFFFFF);
        boolean second = r.h() >= BenchLayout.TWO_LINES && (pips > 0 || !blurb.isEmpty());
        int ty = second ? r.y() + (r.h() - 18) / 2 : r.y() + (r.h() - 8) / 2;
        drawCenteredFitted(g, label, r.midX(), ty, r.w() - 6, 0xFFFFFFFF);
        if (!second) {
            return;
        }
        if (pips > 0) {
            int px = r.midX() - (pips * 6 - 2) / 2;
            for (int i = 0; i < pips; i++) {
                g.fill(px + i * 6, ty + 12, px + i * 6 + 4, ty + 16, GOLD);
                g.fill(px + i * 6, ty + 12, px + i * 6 + 4, ty + 13, 0xFFFFF0B0);
            }
        } else {
            drawCenteredFitted(g, blurb, r.midX(), ty + 10, r.w() - 6, unfinished ? GOLD : hover ? 0xFFEFE8D0 : 0xFFC8D4CC);
        }
    }

    private void bigButton(GuiGraphics g, String key, int x, int y, int w, int h, String label,
                           int base, int hoverCol, int mouseX, int mouseY, boolean enabled) {
        Btn btn = new Btn(key, x, y, w, h, enabled);
        buttons.add(btn);
        boolean hover = btn.hit(mouseX, mouseY);
        if (hover) {
            g.fill(x - 2, y - 2, x + w + 2, y + h + 2, 0x30E9C46A);
        }
        g.fill(x, y, x + w, y + h, hover ? hoverCol : base);
        g.renderOutline(x, y, w, h, hover ? GOLD : 0x66FFFFFF);
        g.drawString(font, label, x + (w - font.width(label)) / 2, y + (h - 8) / 2 + 1, 0xFFFFFFFF, true);
    }

    /** Draw a pill and return its right edge. */
    private int pill(GuiGraphics g, String key, int x, int y, String label,
                      boolean active, boolean enabled, int mouseX, int mouseY) {
        int w = font.width(label) + 14;
        Btn btn = new Btn(key, x, y, w, 13, enabled);
        buttons.add(btn);
        boolean hover = btn.hit(mouseX, mouseY);
        int bg = !enabled ? 0xFF23312B : active ? 0xFF2E7D46 : hover ? 0xFF20463A : 0xFF16352A;
        g.fill(x, y, x + w, y + 13, bg);
        g.renderOutline(x, y, w, 13, active ? 0xFF55E06A : PANEL_EDGE);
        g.drawString(font, label, x + 7, y + 3,
                !enabled ? 0xFF5E6E66 : active ? 0xFFFFFFFF : TEXT_DIM, false);
        return x + w;
    }

    private static int mix(int a, int b, float t) {
        int r = Math.round(Mth.lerp(t, (a >> 16) & 0xFF, (b >> 16) & 0xFF));
        int gg = Math.round(Mth.lerp(t, (a >> 8) & 0xFF, (b >> 8) & 0xFF));
        int bb = Math.round(Mth.lerp(t, a & 0xFF, b & 0xFF));
        return 0xFF000000 | r << 16 | gg << 8 | bb;
    }

    /** A tilted decorative card back on the felt. */
    private void decoCard(GuiGraphics g, int x, int y, float deg) {
        var pose = g.pose();
        pose.pushPose();
        pose.translate(x, y, 0);
        pose.mulPose(Axis.ZP.rotationDegrees(deg));
        pose.scale(0.32f, 0.32f, 1f);
        pose.translate(-CardRenderer.CARD_W / 2f, -CardRenderer.CARD_H / 2f, 0);
        CardRenderer.renderBack(g, font, 0, 0, 1f);
        pose.popPose();
    }

    /**
     * A little fan of your top deck cards, FACE UP, breathing gently — a real
     * preview of what you'll battle with. Card backs when the deck is empty.
     */
    private void fan(GuiGraphics g, int cx, int baseY, long t) {
        List<String> deck = ClientCollection.deck();
        int cards = 3;
        for (int i = 0; i < cards; i++) {
            float breathe = 1.2f * (float) Math.sin(t / 800.0 + i * 0.9);
            float deg = (i - (cards - 1) / 2f) * 14f + breathe;
            var pose = g.pose();
            pose.pushPose();
            pose.translate(cx + i * 7 - (cards - 1) * 3, baseY, 0);
            pose.mulPose(Axis.ZP.rotationDegrees(deg));
            pose.scale(0.16f, 0.16f, 1f);
            pose.translate(-CardRenderer.CARD_W / 2f, -CardRenderer.CARD_H, 0);
            MobCard card = i < deck.size() ? MobCards.byId(deck.get(i)) : null;
            if (card != null) {
                CardRenderer.renderCard(g, font, card, 0, 0, 1f, 0, 0, null, false, false);
            } else {
                CardRenderer.renderBack(g, font, 0, 0, 1f);
            }
            pose.popPose();
        }
    }

    /** Draw text at x, squeezing it horizontally if it would exceed maxWidth. */
    /** Cut a label down to a width it was budgeted, with an ellipsis if cut. */
    private String fit(String text, int maxWidth) {
        if (maxWidth <= 0) {
            return "";
        }
        if (font.width(text) <= maxWidth) {
            return text;
        }
        String cut = font.plainSubstrByWidth(text, Math.max(1, maxWidth - font.width("…")));
        return cut.isEmpty() ? "" : cut + "…";
    }

    private void drawFitted(GuiGraphics g, String text, int x, int y, int maxWidth, int color) {
        int tw = font.width(text);
        if (tw <= maxWidth) {
            g.drawString(font, text, x, y, color, false);
            return;
        }
        float scale = maxWidth / (float) tw;
        var pose = g.pose();
        pose.pushPose();
        pose.translate(x, y + (font.lineHeight * (1 - scale)) / 2f, 0);
        pose.scale(scale, scale, 1f);
        g.drawString(font, text, 0, 0, color, false);
        pose.popPose();
    }

    /** As {@link #drawFitted}, centred on cx. */
    private void drawCenteredFitted(GuiGraphics g, String text, int cx, int y, int maxWidth, int color) {
        int tw = font.width(text);
        float scale = tw <= maxWidth ? 1f : maxWidth / (float) tw;
        var pose = g.pose();
        pose.pushPose();
        pose.translate(cx, y + (font.lineHeight * (1 - scale)) / 2f, 0);
        pose.scale(scale, scale, 1f);
        g.drawString(font, text, -tw / 2, 0, color, false);
        pose.popPose();
    }

    private static int brighten(int argb) {
        int r = Math.min(255, ((argb >> 16) & 0xFF) + 28);
        int gg = Math.min(255, ((argb >> 8) & 0xFF) + 28);
        int b = Math.min(255, (argb & 0xFF) + 28);
        return (argb & 0xFF000000) | (r << 16) | (gg << 8) | b;
    }

    private static float easeOutCubic(float t) {
        float u = 1f - t;
        return 1f - u * u * u;
    }

    private static float easeOutBack(float t) {
        float c1 = 1.70158f;
        float c3 = c1 + 1f;
        float u = t - 1f;
        return 1f + c3 * u * u * u + c1 * u * u;
    }

    // --- interaction ---

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) {
            return super.mouseClicked(mouseX, mouseY, button);
        }
        for (Btn btn : buttons) {
            if (!btn.hit(mouseX, mouseY)) {
                continue;
            }
            click();
            String key = btn.key();
            if (key.startsWith("cpu_")) {
                int difficulty = key.charAt(4) - '0';
                send(TableActionPayload.CPU, difficulty, useMyDeck && deckReady());
                // the battle screen replaces this menu when the server deals
            } else if (key.startsWith("seat_")) {
                send(TableActionPayload.SEAT, key.charAt(5) - '0', false);
                onClose();
            } else if (key.equals("challenge")) {
                send(TableActionPayload.CHALLENGE, 0, false);
                onClose();
            } else if (key.equals("stand")) {
                send(TableActionPayload.STAND, 0, false);
                onClose();
            } else if (key.equals("deck_my")) {
                useMyDeck = true;
            } else if (key.equals("deck_rand")) {
                useMyDeck = false;
            } else if (key.equals("hall") && minecraft != null) {
                minecraft.setScreen(new HallScreen());
            } else if (key.equals("ranked")) {
                // the server owns the standings, so it opens the screen
                send(TableActionPayload.RANKED, 0, false);
                return true;
            } else if (key.equals("campaign") && minecraft != null) {
                minecraft.setScreen(new CampaignScreen());
                return true;
            } else if (key.equals("twentyone")) {
                send(TableActionPayload.TWENTY_ONE, 0, false);
                return true;
            } else if (key.equals("guesswho")) {
                send(TableActionPayload.GUESS_WHO, 0, false);
                return true;
            } else if (key.equals("bluff")) {
                send(TableActionPayload.BLUFF, 0, false);
                return true;
            } else if (key.equals("memory")) {
                send(TableActionPayload.MEMORY, 0, false);
                return true;
            } else if (key.equals("deck_edit") && minecraft != null) {
                minecraft.setScreen(new DeckBuilderScreen(this));
            }
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private void send(int action, int arg, boolean useDeck) {
        PacketDistributor.sendToServer(new TableActionPayload(pos, action, arg, useDeck));
    }

    private void click() {
        if (minecraft != null) {
            minecraft.getSoundManager().play(
                    SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.0f));
        }
    }
}

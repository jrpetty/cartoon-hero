package com.jrpetty.mobtrumps.client;

import com.jrpetty.mobtrumps.GuessWhoActionPayload;
import com.jrpetty.mobtrumps.GuessWhoManager;
import com.jrpetty.mobtrumps.game.GuessQuestion;
import com.jrpetty.mobtrumps.game.GuessWhoWager;
import com.jrpetty.mobtrumps.game.MobCard;
import com.jrpetty.mobtrumps.game.MobCards;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The Guess Who board: eighty-one faces, one of them hidden, and a list of
 * questions to narrow it down with.
 *
 * <p><b>Nothing here decides what gets eliminated.</b> A question goes to the
 * server, which answers it against the mob it is hiding and sends back the faces
 * that survive; this screen draws that set. So the striking-off cannot be
 * skipped, fudged or miscounted — the satisfying part of Guess Who is knocking
 * the faces down, and the trustworthy part is that you are not the one deciding
 * which.
 *
 * <p>A face that has just been eliminated turns over rather than vanishing, so
 * you can see the answer sweep across the board. Everything is laid out from the
 * space available: the tiles shrink and the question panel narrows before
 * anything is allowed off-screen.
 */
public class GuessWhoScreen extends Screen {

    private static final int BACK_1 = 0xFF241F33;
    private static final int BACK_0 = 0xFF120F1C;
    private static final int GOLD = 0xFFE9C46A;
    private static final int GOLD_DIM = 0xFF8A6A2A;
    private static final int INK = 0xFFF2ECDD;
    private static final int DIM = 0xFF8C86A0;
    private static final int FAINT = 0xFF564F68;
    private static final int YES = 0xFF6BE87A;
    private static final int NO = 0xFFF0625A;
    private static final int PANEL = 0xE014101F;
    private static final int EDGE = 0xFF35304A;

    /** How long a struck-off face takes to turn over. */
    private static final long FLIP_MS = 260L;
    /** Stagger across the board, so the answer sweeps rather than snaps. */
    private static final long SWEEP_MS = 320L;

    /**
     * How many faces may be live mobs at once.
     *
     * <p>A mob portrait is not a sprite — every one is a full entity model, and
     * vanilla's inventory renderer flushes the GUI buffer either side of each,
     * so it is the single most expensive thing a screen can ask for. Every other
     * table in this mod draws under a dozen. A full board is eighty-one.
     *
     * <p>So the board earns them: while the field is wide the tiles are cards,
     * and once it narrows to the last two dozen suspects they come alive. That
     * is the half of the game where you are actually looking at faces rather
     * than eliminating swathes of them, it costs no more than the Bluff table
     * does, and the board visibly waking up as you close in is worth having on
     * its own.
     */
    private static final int LIVE_MOB_TILES = 24;

    /** This frame's partial tick, so hand-drawn widgets can be rendered. */
    private float partial;

    private final Map<String, LivingEntity> entityCache = new HashMap<>();
    /** Window the current board/dock layout was solved for; -1 forces a solve. */
    private int solvedForW = -1;
    private int solvedForH = -1;
    /** The living faces, rebuilt when the board changes rather than per row. */
    private List<MobCard> aliveCache = List.of();
    private long aliveCacheAt = -1L;
    /**
     * Whether a question would split the field, keyed by template and value.
     * Answering it means walking every living face, and the list asks it for
     * every visible row of every frame.
     */
    private final Map<Long, Boolean> usefulCache = new HashMap<>();
    /** Last search box contents and what they matched. */
    private String searchCacheFor = null;
    private List<GuessQuestion.Template> searchCache = List.of();
    private EditBox search;
    /** The wager box on the pre-round screen. */
    private EditBox wager;
    private int[] startRect;
    private final LeaveGuard guard = new LeaveGuard();
    private final List<int[]> quickRects = new ArrayList<>();

    // solved per frame
    private int tileW;
    private int tileH;
    private int cols;
    private int boardX;
    private int boardY;
    private int panelX;
    private int panelW;
    private float tileScale;
    /** Foot of the question panel — above the preview dock, never behind it. */
    private int panelBottom;
    private int previewH;
    private float previewScale;

    private final List<int[]> questionRects = new ArrayList<>();
    private final List<Integer> questionIndex = new ArrayList<>();
    private int[] newGameRect;
    private int[] confirmRect;
    private int[] cancelRect;
    private int scroll;
    /** Value chosen for each threshold row, remembered while the screen is open. */
    private final Map<Integer, Integer> values = new HashMap<>();
    /** A face clicked but not yet confirmed — naming the wrong one ends the game. */
    private String pendingGuess;
    private String hoveredMob;

    public GuessWhoScreen() {
        super(Component.literal("Guess Who"));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    protected void init() {
        super.init();
        panelW = Mth.clamp(width / 3, 150, 216);
        panelX = width - panelW - 8;
        search = new EditBox(font, panelX + 4, 42, panelW - 8, 14,
                Component.literal("search"));
        search.setHint(Component.literal("search questions…"));
        search.setMaxLength(32);
        search.setResponder(s -> scroll = 0);
        addRenderableWidget(search);

        // The wager box. Digits only, and wide enough for the table's ceiling —
        // a player who wants to put a hundred million on one board can type it.
        int bw = Math.min(150, width - 60);
        wager = new EditBox(font, (width - bw) / 2, height / 2 - 6, bw, 18,
                Component.literal("wager"));
        wager.setMaxLength(9);
        wager.setFilter(t -> t.chars().allMatch(Character::isDigit));
        wager.setValue(String.valueOf(Math.max(GuessWhoWager.MIN_STAKE, ClientGuessWho.stake())));
        addRenderableWidget(wager);
    }

    /** What is typed in the box right now, clamped to what the table allows. */
    private int typedStake() {
        try {
            return GuessWhoWager.clampStake(Integer.parseInt(wager.getValue().trim()));
        } catch (NumberFormatException e) {
            return GuessWhoWager.MIN_STAKE;
        }
    }

    /**
     * The pre-round screen: name a wager, then start.
     *
     * <p>The whole ladder is on show before a single fragment is committed. A
     * player betting a hundred million on their own speed should be able to see
     * exactly what six questions pays and what nine costs, without having to
     * find out the expensive way.
     */
    private void drawStakeScreen(GuiGraphics g, int mouseX, int mouseY) {
        quickRects.clear();
        startRect = null;

        var pose = g.pose();
        pose.pushPose();
        pose.translate(width / 2f, 26f, 0);
        pose.scale(1.8f, 1.8f, 1f);
        String title = "GUESS WHO";
        g.drawString(font, title, -font.width(title) / 2, 0, GOLD, true);
        pose.popPose();
        
        int purse = ClientGuessWho.purse();
        int stake = typedStake();
        boolean free = purse < GuessWhoWager.MIN_STAKE;
        boolean afford = free || purse >= stake;
        g.drawCenteredString(font, free ? "find the hidden mob in as few questions as you can"
                : "name your wager, then find the mob", width / 2, 48, DIM);
        if (free) {
            int y = Math.max(66, height / 2 - 34);
            for (String line : new String[]{"One of the 81 mobs is hidden. Ask yes-or-no questions,",
                    "and every face that doesn't fit drops off the board.",
                    "Click a face to name it, but one wrong name ends the round."}) {
                for (var part : font.split(Component.literal(line), width - 40)) {
                    g.drawCenteredString(font, part, width / 2, y, INK);
                    y += 13;
                }
            }
            g.drawCenteredString(font, fit("You have no fragments yet, so this round is free and pays XP only.", width - 16),
                    width / 2, y + 9, GOLD_DIM);
            startButton(g, "PLAY FOR FREE", true, mouseX, mouseY);
            return;
        }

        // high enough that the pay ladder below always has room
        int wagerY = Math.min(height / 2 - 6, height - 150);
        g.drawCenteredString(font, "WAGER", width / 2, wagerY - 14, GOLD_DIM);
        wager.setX((width - wager.getWidth()) / 2);
        wager.setY(wagerY);
        wager.render(g, mouseX, mouseY, partial);

        // quick amounts, so a big bet is not a lot of typing
        int[] quick = {GuessWhoWager.MIN_STAKE, 100, 1000, 10_000, Math.max(GuessWhoWager.MIN_STAKE, purse)};
        String[] labels = {String.valueOf(GuessWhoWager.MIN_STAKE), "100", "1k", "10k", "All in"};
        int total = 0;
        for (String label : labels) {
            total += font.width(label) + 14 + 4;
        }
        int qx = (width - total) / 2;
        int qy = wagerY + 22;
        for (int i = 0; i < quick.length; i++) {
            int bw = font.width(labels[i]) + 14;
            boolean hot = inRect(mouseX, mouseY, new int[]{qx, qy, bw, 14});
            g.fill(qx, qy, qx + bw, qy + 14, hot ? 0xFF3A3252 : 0xFF221D33);
            g.renderOutline(qx, qy, bw, 14, hot ? GOLD : EDGE);
            g.drawCenteredString(font, labels[i], qx + bw / 2, qy + 3, hot ? INK : DIM);
            quickRects.add(new int[]{qx, qy, bw, 14, quick[i]});
            qx += bw + 4;
        }

        g.drawCenteredString(font, "you hold " + purse + " fragments", width / 2, qy + 20, afford ? DIM : NO);

        // the ladder, so nothing about the payout is a surprise
        int ly = qy + 36;
        if (ly + 50 <= height - 36) {
            g.drawCenteredString(font, "FIND IT IN", width / 2, ly, GOLD_DIM);
            ly += 12;
            int cellW = Math.min(52, (width - 40) / 7);
            int lx = width / 2 - cellW * 7 / 2;
            for (int q = 4; q <= 10; q++) {
                int pct = GuessWhoWager.percentFor(q);
                boolean good = pct > 100;
                String qs = q == 10 ? "10+" : String.valueOf(q);
                String ps = (pct - 100 >= 0 ? "+" : "") + (pct - 100) + "%";
                g.fill(lx + 1, ly, lx + cellW - 1, ly + 24, 0x40000000);
                g.drawCenteredString(font, qs, lx + cellW / 2, ly + 2, INK);
                g.drawCenteredString(font, ps, lx + cellW / 2, ly + 13, good ? YES : NO);
                lx += cellW;
            }
            ly += 28;
            int win = GuessWhoWager.payout(stake, 6);
            if (ly + 10 <= height - 36) g.drawCenteredString(font, "six questions on " + stake + " pays " + win
                    + "  (+" + (win - stake) + ")", width / 2, ly, DIM);
        }

        startButton(g, afford ? "START ROUND" : "NOT ENOUGH FRAGMENTS", afford, mouseX, mouseY);
    }

    private void startButton(GuiGraphics g, String label, boolean afford, int mouseX, int mouseY) {
        int bw = font.width(label) + 30;
        int bx = (width - bw) / 2;
        int by = height - 34;
        boolean hot = afford && inRect(mouseX, mouseY, new int[]{bx, by, bw, 20});
        g.fill(bx, by, bx + bw, by + 20, !afford ? 0xFF2A2233 : hot ? 0xFF3C8F5F : 0xFF2C6E49);
        g.renderOutline(bx, by, bw, 20, !afford ? EDGE : hot ? GOLD : GOLD_DIM);
        g.drawCenteredString(font, label, bx + bw / 2, by + 6, afford ? INK : FAINT);
        if (afford) {
            startRect = new int[]{bx, by, bw, 20};
        }
    }

    /**
     * Fit an 81-tile board into whatever space is left of the question panel.
     *
     * <p>Biggest tiles first, and among the arrangements that fit, the fewest
     * columns — a board wants to look like a board. Taking the widest row that
     * fits gave 46 across and 2 down on a large window, which is a strip of
     * faces rather than something you can scan.
     */
    /**
     * Split the right-hand column between the questions and the preview dock.
     *
     * <p>The dock is reserved whether or not anything is hovered, so the
     * question list never jumps as the cursor crosses the board, and — the
     * point of the exercise — the preview cannot come down on top of a question
     * you were about to click. The questions keep the majority of the column;
     * the dock takes what is genuinely spare, down to a floor at which the
     * preview is still meaningfully larger than a board tile.
     */
    private void solveDock() {
        int columnTop = 34;
        int columnBottom = height - 26;
        // search box, four question rows and the rule above the answer log
        int minPanelBody = 117;
        int spare = columnBottom - columnTop - minPanelBody;
        // the card sits at the left of the dock with the name beside it rather
        // than beneath, so the card gets the dock's whole height — on a short
        // window that is the difference between a thumbnail and a card
        float ds = Math.min(0.52f, Math.min((panelW * 0.55f - 10) / CardRenderer.CARD_W,
                (spare - 8) / (float) CardRenderer.CARD_H));
        ds = Mth.clamp(ds, 0.13f, 0.52f);
        previewH = Math.min(Math.round(CardRenderer.CARD_H * ds) + 8,
                (columnBottom - columnTop) * 45 / 100);
        previewScale = Math.max(0.13f, (previewH - 8) / (float) CardRenderer.CARD_H);
        panelBottom = columnBottom - previewH;
    }

    private void solveBoard() {
        int availW = panelX - 16;
        int availH = height - 74;
        int total = MobCards.ALL.size();
        for (float scale = 0.28f; scale >= 0.055f; scale -= 0.005f) {
            int tw = Math.max(8, Math.round(CardRenderer.CARD_W * scale));
            int th = Math.max(11, Math.round(CardRenderer.CARD_H * scale));
            int maxCols = Math.max(1, (availW + 2) / (tw + 2));
            int maxRows = Math.max(1, (availH + 2) / (th + 2));
            // of the arrangements that fit, the one whose shape best matches the
            // space it sits in — so the board fills the area rather than becoming
            // a long strip on a wide window or a column on a tall one
            int bestCols = -1;
            double bestGap = Double.MAX_VALUE;
            for (int c = 1; c <= maxCols; c++) {
                int rows = (total + c - 1) / c;
                if (rows > maxRows) {
                    continue;
                }
                double boardAspect = (c * (tw + 2) - 2) / (double) Math.max(1, rows * (th + 2) - 2);
                double gap = Math.abs(Math.log(boardAspect / (availW / (double) availH)));
                if (gap < bestGap) {
                    bestGap = gap;
                    bestCols = c;
                }
            }
            if (bestCols > 0) {
                int rows = (total + bestCols - 1) / bestCols;
                tileScale = scale;
                tileW = tw;
                tileH = th;
                cols = bestCols;
                boardX = 8 + Math.max(0, (availW - (bestCols * (tw + 2) - 2)) / 2);
                boardY = 40 + Math.max(0, (availH - rows * (th + 2)) / 2);
                return;
            }
        }
        tileScale = 0.055f;
        tileW = Math.max(8, Math.round(CardRenderer.CARD_W * tileScale));
        tileH = Math.max(11, Math.round(CardRenderer.CARD_H * tileScale));
        cols = Math.max(1, (availW + 2) / (tileW + 2));
        boardX = 8;
        boardY = 40;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // super.render draws the registered widgets, and the gradient below
        // paints straight over them — so every text box on this screen has to
        // be drawn again by hand, after the background, or it is invisible.
        // The search box had been in exactly that state.
        partial = partialTick;
        super.render(g, mouseX, mouseY, partialTick);
        g.fillGradient(0, 0, width, height, BACK_1, BACK_0);
        g.fill(0, 0, width, 2, GOLD_DIM);
        g.fill(0, height - 2, width, height, GOLD_DIM);

        if (ClientGuessWho.staking()) {
            // no board exists yet, so nothing below this should be laid out
            search.visible = false;
            boolean free = ClientGuessWho.purse() < GuessWhoWager.MIN_STAKE;
            wager.visible = !free; // nothing to bet, nothing to type
            wager.setEditable(!free);
            drawStakeScreen(g, mouseX, mouseY);
            return;
        }
        search.visible = true;
        wager.visible = false;
        wager.setEditable(false);

        // Both solves search a space of scales and column counts and depend on
        // nothing but the window, so they run when the window changes and not
        // sixty times a second. solveBoard alone was ~1,500 iterations and a
        // Math.log apiece, every frame, to arrive at the same answer.
        if (solvedForW != width || solvedForH != height) {
            solvedForW = width;
            solvedForH = height;
            solveDock();
            solveBoard();
        }
        long since = System.currentTimeMillis() - ClientGuessWho.changedAt();
        boolean playing = ClientGuessWho.playing();

        drawHeader(g);
        drawBoard(g, mouseX, mouseY, since, playing);
        drawPanel(g, mouseX, mouseY, playing);
        drawFooter(g, mouseX, mouseY, playing);
        if (ClientGuessWho.picking()) {
            // nothing to ask yet — the panel is a preview of what is coming
            g.fill(panelX, 34, panelX + panelW, panelBottom, 0x99000000);
            int vy = (34 + panelBottom) / 2;
            g.drawString(font, "questions unlock", panelX + 8, vy - 10, DIM, false);
            g.drawString(font, "once both have hidden", panelX + 8, vy, DIM, false);
        }
        // the dock is below the veil's reach, so the mob you are considering
        // hiding is still legible while you choose it
        drawPreview(g);
    }

    private void drawHeader(GuiGraphics g) {
        var pose = g.pose();
        pose.pushPose();
        pose.translate(10f, 6f, 0);
        pose.scale(1.5f, 1.5f, 1f);
        g.drawString(font, "GUESS WHO", 0, 0, GOLD, true);
        pose.popPose();

        if (ClientGuessWho.picking()) {
            g.drawString(font, "PICK THE MOB "
                            + ClientGuessWho.opponentName().toUpperCase(java.util.Locale.ROOT)
                            + " HAS TO FIND", 12, 26, GOLD, false);
            return;
        }
        int left = ClientGuessWho.aliveCount();
        String count = left + (left == 1 ? " face left" : " faces left");
        g.drawString(font, count, 12, 26, left <= 2 ? GOLD : DIM, false);
        int x = 12 + font.width(count) + 12;
        String asked = ClientGuessWho.asked() + " asked";
        g.drawString(font, asked, x, 26, DIM, false);
        x += font.width(asked) + 14;

        if (ClientGuessWho.versusPlayer()) {
            // how the other side is getting on, so a race feels like a race
            String them = "vs " + ClientGuessWho.opponentName() + " — "
                    + ClientGuessWho.opponentLeft() + " left, "
                    + ClientGuessWho.opponentAsked() + " asked";
            g.drawString(font, them, x, 26, FAINT, false);
            String turn = ClientGuessWho.waitingOnThem() ? "THEIR TURN"
                    : ClientGuessWho.playing() ? "YOUR TURN" : "";
            if (!turn.isEmpty()) {
                boolean mine = ClientGuessWho.playing();
                int tw = font.width(turn) + 10;
                int tx = panelX - tw - 8;
                g.fill(tx, 22, tx + tw, 34, mine ? 0x442E7D46 : 0x44000000);
                g.renderOutline(tx, 22, tw, 12, mine ? YES : EDGE);
                g.drawString(font, turn, tx + 5, 24, mine ? YES : DIM, false);
            }
        }
    }

    /** The eighty-one faces. Struck-off ones turn face down where they stand. */
    private void drawBoard(GuiGraphics g, int mouseX, int mouseY, long since, boolean playing) {
        hoveredMob = null;
        List<MobCard> all = MobCards.ALL;
        String secret = ClientGuessWho.secret();
        // Whether the faces are live mobs this frame — see liveMobBudget().
        boolean liveMobs = ClientGuessWho.aliveCount() <= LIVE_MOB_TILES;
        for (int i = 0; i < all.size(); i++) {
            MobCard card = all.get(i);
            int x = boardX + (i % cols) * (tileW + 2);
            int y = boardY + (i / cols) * (tileH + 2);
            boolean alive = ClientGuessWho.isAlive(card.id());
            boolean going = ClientGuessWho.justEliminated(card.id());

            // the sweep: tiles further along the board turn a moment later
            long delay = going ? (long) (i % cols) * SWEEP_MS / Math.max(1, cols) : 0L;
            float flip = going
                    ? Mth.clamp((since - delay) / (float) FLIP_MS, 0f, 1f)
                    : (alive ? 0f : 1f);

            boolean isSecret = !secret.isEmpty() && secret.equals(card.id());
            boolean selectable = playing || ClientGuessWho.picking();
            boolean hover = selectable && alive && mouseX >= x && mouseX < x + tileW
                    && mouseY >= y && mouseY < y + tileH;
            if (hover) {
                hoveredMob = card.id();
            }

            var pose = g.pose();
            pose.pushPose();
            // Squeeze horizontally through the turn so it reads as a card
            // flipping — around the tile's real centre, because the card below
            // is drawn AT x,y rather than at the origin. It used to be drawn at
            // 0,0 and moved entirely by this pose, and renderCard places the
            // live mob in screen space from the x,y it is handed: every one of
            // the eighty-one mobs was being rendered into the top-left corner
            // of the window and scissored away there. Full cost, no faces.
            float squeeze = flip < 0.5f ? 1f - flip * 2f : (flip - 0.5f) * 2f;
            float cx = x + tileW / 2f;
            float cy = y + tileH / 2f;
            pose.translate(cx, cy, 0);
            pose.scale(Math.max(0.02f, squeeze), 1f, 1f);
            if (hover) {
                pose.scale(1.12f, 1.12f, 1f);
            }
            pose.translate(-cx, -cy, 0);
            if (flip < 0.5f) {
                // A mob only joins a tile that is sitting still and showing:
                // an entity render inside a squashed pose is not worth the risk
                // it was never taking before, and a mid-flip mob would be
                // stretched anyway.
                LivingEntity mob = liveMobs && squeeze >= 1f
                        ? CardRenderer.portraitEntity(minecraft, card, entityCache) : null;
                CardRenderer.renderCard(g, font, card, x, y, tileScale, -1, -1, mob, false, false);
            } else {
                CardRenderer.renderBack(g, font, x, y, tileScale);
                g.fill(x, y, x + tileW, y + tileH, 0x77000000);
            }
            pose.popPose();

            if (isSecret) {
                // the answer, once it is over
                g.renderOutline(x - 1, y - 1, tileW + 2, tileH + 2, GOLD);
                g.renderOutline(x - 2, y - 2, tileW + 4, tileH + 4, 0x66E9C46A);
            } else if (card.id().equals(pendingGuess)) {
                g.renderOutline(x - 1, y - 1, tileW + 2, tileH + 2, NO);
            } else if (hover) {
                g.renderOutline(x - 1, y - 1, tileW + 2, tileH + 2, GOLD_DIM);
            }
        }

    }

    /** Search box, the question catalogue, and the answers so far. */
    private void drawPanel(GuiGraphics g, int mouseX, int mouseY, boolean playing) {
        g.fill(panelX, 34, panelX + panelW, panelBottom, PANEL);
        g.renderOutline(panelX, 34, panelW, panelBottom - 34, EDGE);
        g.fill(panelX, 34, panelX + panelW, 36, GOLD_DIM);
        search.render(g, mouseX, mouseY, partial);

        List<GuessQuestion.Template> hits = searchHits(search.getValue());
        int listTop = 60;
        int logH = Math.min(40, Math.max(0, (panelBottom - listTop) / 4));
        int listBottom = panelBottom - 4 - logH;
        int rowH = 16;
        int visible = Math.max(1, (listBottom - listTop) / rowH);
        scroll = Mth.clamp(scroll, 0, Math.max(0, hits.size() - visible));

        questionRects.clear();
        questionIndex.clear();
        for (int r = 0; r < visible && scroll + r < hits.size(); r++) {
            GuessQuestion.Template t = hits.get(scroll + r);
            int idx = GuessQuestion.indexOf(t);
            int y = listTop + r * rowH;
            int value = valueFor(idx, t);
            boolean useful = playing && usefulNow(idx, t, t.needsValue() ? value : 0);
            boolean over = mouseX >= panelX + 3 && mouseX < panelX + panelW - 3
                    && mouseY >= y && mouseY < y + rowH - 1;

            g.fill(panelX + 3, y, panelX + panelW - 3, y + rowH - 1,
                    !useful ? 0x14000000 : over ? 0x3AE9C46A : 0x22FFFFFF);
            if (useful && over) {
                g.renderOutline(panelX + 3, y, panelW - 6, rowH - 1, GOLD);
            }

            int textColour = useful ? INK : 0xFF4A4560;
            if (t.needsValue()) {
                // "Is its Health less than [ 5 ]?" — the number sits in its own box
                int tx = panelX + 7;
                String head = fit(t.beforeValue(), panelW - 46);
                g.drawString(font, head, tx, y + 4, textColour, false);
                int bx = tx + font.width(head) + 1;
                g.fill(bx, y + 2, bx + 15, y + rowH - 3, 0xFF0B0812);
                g.renderOutline(bx, y + 2, 15, rowH - 5, useful ? GOLD_DIM : EDGE);
                String v = String.valueOf(value);
                g.drawString(font, v, bx + 8 - font.width(v) / 2, y + 4,
                        useful ? GOLD : 0xFF4A4560, false);
                String tail = t.afterValue();
                if (!tail.isEmpty()) {
                    g.drawString(font, fit(tail, panelW - 30), bx + 17, y + 4,
                            textColour, false);
                }
                questionRects.add(new int[]{panelX + 3, y, panelW - 6, rowH - 1, bx, 15});
            } else {
                g.drawString(font, fit(t.label(), panelW - 14), panelX + 7, y + 4,
                        textColour, false);
                questionRects.add(new int[]{panelX + 3, y, panelW - 6, rowH - 1, -1, 0});
            }
            questionIndex.add(idx);
        }

        if (hits.isEmpty()) {
            g.drawString(font, "nothing matches", panelX + 8, listTop + 4, FAINT, false);
        }
        if (hits.size() > visible) {
            int trackH = listBottom - listTop;
            g.fill(panelX + panelW - 5, listTop, panelX + panelW - 3, listTop + trackH, 0x30FFFFFF);
            int thumb = Math.max(12, trackH * visible / hits.size());
            int ty = listTop + (int) ((long) (trackH - thumb) * scroll
                    / Math.max(1, hits.size() - visible));
            g.fill(panelX + panelW - 5, ty, panelX + panelW - 3, ty + thumb, GOLD_DIM);
        }

        // what has been asked, newest first
        g.fill(panelX + 3, listBottom + 2, panelX + panelW - 3, listBottom + 3, 0x30FFFFFF);
        List<ClientGuessWho.Asked> log = ClientGuessWho.log();
        int ly = listBottom + 6;
        for (int i = log.size() - 1; i >= 0 && ly < panelBottom - 4; i--) {
            ClientGuessWho.Asked a = log.get(i);
            if (a.template() < 0 || a.template() >= GuessQuestion.TEMPLATES.size()) {
                continue;
            }
            GuessQuestion.Template t = GuessQuestion.TEMPLATES.get(a.template());
            String tag = a.answer() ? "YES" : "NO";
            g.drawString(font, tag, panelX + 7, ly, a.answer() ? YES : NO, false);
            g.drawString(font, fit(t.text(a.value()), panelW - 34), panelX + 29, ly, DIM, false);
            ly += 10;
        }
    }

    private void drawFooter(GuiGraphics g, int mouseX, int mouseY, boolean playing) {
        newGameRect = null;
        confirmRect = null;
        cancelRect = null;
        int y = height - 22;

        if (ClientGuessWho.picking()) {
            g.drawString(font, "click any face to hide it — every one of the 81 can be found",
                    12, y + 4, GOLD, false);
            return;
        }
        if (ClientGuessWho.waitingOnThem()) {
            String msg = ClientGuessWho.aliveCount() == MobCards.ALL.size()
                    ? "waiting for " + ClientGuessWho.opponentName() + " to hide one…"
                    : ClientGuessWho.opponentName() + " is thinking…";
            g.drawString(font, msg, 12, y + 4, DIM, false);
            return;
        }
        if (!playing) {
            String secret = ClientGuessWho.secret();
            MobCard card = MobCards.byId(secret);
            boolean won = ClientGuessWho.phase() == GuessWhoManager.PHASE_WON;
            String text = won
                    ? "FOUND IT — " + (card == null ? "?" : card.displayName().toUpperCase())
                            + " in " + ClientGuessWho.asked() + " questions"
                    : "IT WAS " + (card == null ? "?" : card.displayName().toUpperCase());
            g.drawString(font, text, 12, y + 4, won ? YES : NO, true);
            if (!ClientGuessWho.versusPlayer()) {
                newGameRect = new int[]{width / 2 - 50, y, 100, 16};
                button(g, newGameRect, "NEW BOARD", mouseX, mouseY, true);
            } else {
                g.drawString(font, "Meet at a dueling table to play again",
                        width / 2 - 90, y + 4, FAINT, false);
            }
            return;
        }

        if (pendingGuess != null) {
            MobCard card = MobCards.byId(pendingGuess);
            String q = "Name it: " + (card == null ? "?" : card.displayName()) + "?";
            g.drawString(font, q, 12, y + 4, GOLD, false);
            int bx = 12 + font.width(q) + 10;
            confirmRect = new int[]{bx, y, 60, 16};
            cancelRect = new int[]{bx + 66, y, 54, 16};
            button(g, confirmRect, "NAME IT", mouseX, mouseY, true);
            button(g, cancelRect, "CANCEL", mouseX, mouseY, true);
            g.drawString(font, "a wrong name ends the board",
                    bx + 126, y + 4, ClientGuessWho.aliveCount() > 1 ? NO : DIM, false);
        } else {
            boolean warn = costly() && guard.armed();
            g.drawString(font, !warn ? "click a face to name it  ·  ask questions on the right"
                            : ClientGuessWho.versusPlayer() ? "press ESC again to leave the game"
                            : "press ESC again to leave and lose your " + ClientGuessWho.stake() + " fragments",
                    12, y + 4, warn ? NO : FAINT, false);
        }
    }

    /**
     * The hovered mob, shown big in the bottom-right corner.
     *
     * <p>A board tile is barely fifty pixels across, which is enough to
     * recognise a mob you already know and not enough to read one you do not.
     * The preview is the same card at a size where the portrait and the numbers
     * are legible, parked in a corner rather than chasing the cursor — a tooltip
     * that follows the mouse across a grid of eighty-one tiles covers the very
     * faces you are trying to compare.
     */
    private void drawPreview(GuiGraphics g) {
        int top = panelBottom + 2;
        int bottom = height - 26;
        g.fill(panelX, top, panelX + panelW, bottom, PANEL);
        g.renderOutline(panelX, top, panelW, bottom - top, EDGE);

        MobCard card = hoveredMob == null ? null : MobCards.byId(hoveredMob);
        if (card == null) {
            String hint = fit("hover a face", panelW - 10);
            g.drawString(font, hint, panelX + (panelW - font.width(hint)) / 2,
                    (top + bottom) / 2 - 4, FAINT, false);
            return;
        }

        int cw = Math.round(CardRenderer.CARD_W * previewScale);
        int ch = Math.round(CardRenderer.CARD_H * previewScale);
        int cx = panelX + 5;
        int cy = top + 3;
        g.renderOutline(cx - 2, cy - 2, cw + 4, ch + 4, GOLD_DIM);

        LivingEntity mob = CardRenderer.portraitEntity(minecraft, card, entityCache);
        CardRenderer.renderCard(g, font, card, cx, cy, previewScale, -1, -1, mob, false, false);

        int tx = cx + cw + 6;
        int tw = panelX + panelW - 4 - tx;
        int ty = cy + Math.max(0, (ch - 20) / 2);
        boolean alive = ClientGuessWho.isAlive(card.id());
        g.drawString(font, fit(card.displayName(), tw), tx, ty, alive ? INK : DIM, true);
        g.drawString(font, alive ? "still in" : "struck off", tx, ty + 11, alive ? YES : NO, false);
    }

    /**
     * The living faces. Rebuilt only when the board actually changes — this was
     * allocating a fresh list and walking all eighty-one cards once per visible
     * question row, per frame.
     */
    private List<MobCard> aliveCards() {
        long changed = ClientGuessWho.revision();
        if (aliveCacheAt != changed) {
            List<MobCard> out = new ArrayList<>();
            for (MobCard card : MobCards.ALL) {
                if (ClientGuessWho.isAlive(card.id())) {
                    out.add(card);
                }
            }
            aliveCache = out;
            aliveCacheAt = changed;
            // the answers were about the old field
            usefulCache.clear();
        }
        return aliveCache;
    }

    /**
     * Would this question actually split what is left? Same answer for the same
     * board, so it is worked out once per template-and-value rather than for
     * every row of every frame.
     */
    private boolean usefulNow(int index, GuessQuestion.Template t, int value) {
        List<MobCard> pool = aliveCards();      // also refreshes the cache below
        long key = (long) index << 32 | (value & 0xFFFFFFFFL);
        Boolean known = usefulCache.get(key);
        if (known != null) {
            return known;
        }
        boolean useful = GuessQuestion.isUseful(pool, t, value);
        usefulCache.put(key, useful);
        return useful;
    }

    /**
     * The rows matching what is typed, remembered until it changes. Searching
     * lower-cases and strips a placeholder out of every label in the catalogue,
     * which is not work to repeat sixty times a second for a box nobody is
     * touching.
     */
    private List<GuessQuestion.Template> searchHits(String query) {
        if (!query.equals(searchCacheFor)) {
            searchCacheFor = query;
            searchCache = GuessQuestion.search(query);
        }
        return searchCache;
    }

    private int valueFor(int index, GuessQuestion.Template t) {
        return t.clamp(values.getOrDefault(index, 5));
    }

    private String fit(String text, int maxWidth) {
        if (maxWidth <= 0 || font.width(text) <= maxWidth) {
            return text;
        }
        String cut = font.plainSubstrByWidth(text, Math.max(1, maxWidth - font.width("…")));
        return cut.isEmpty() ? "" : cut + "…";
    }

    private void button(GuiGraphics g, int[] r, String label, int mouseX, int mouseY,
                        boolean enabled) {
        boolean over = enabled && mouseX >= r[0] && mouseX < r[0] + r[2]
                && mouseY >= r[1] && mouseY < r[1] + r[3];
        g.fill(r[0], r[1], r[0] + r[2], r[1] + r[3], over ? 0xFF3E3468 : 0xFF262040);
        g.renderOutline(r[0], r[1], r[2], r[3], enabled ? GOLD_DIM : EDGE);
        g.drawString(font, label, r[0] + (r[2] - font.width(label)) / 2, r[1] + 4,
                enabled ? INK : 0xFF4A4560, false);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (ClientGuessWho.staking()) {
            int mx = (int) mouseX;
            int my = (int) mouseY;
            for (int[] q : quickRects) {
                if (inRect(mx, my, q)) {
                    wager.setValue(String.valueOf(q[4]));
                    click(1.0f);
                    return true;
                }
            }
            if (startRect != null && inRect(mx, my, startRect)) {
                send(GuessWhoActionPayload.newGame(typedStake()));
                click(1.2f);
                return true;
            }
            return super.mouseClicked(mouseX, mouseY, button);
        }
        if (button == 0) {
            if (hit(newGameRect, mouseX, mouseY)) {
                pendingGuess = null;
                send(GuessWhoActionPayload.newGame(typedStake()));
                click();
                return true;
            }
            if (hit(confirmRect, mouseX, mouseY) && pendingGuess != null) {
                send(GuessWhoActionPayload.guess(pendingGuess));
                pendingGuess = null;
                click();
                return true;
            }
            if (hit(cancelRect, mouseX, mouseY)) {
                pendingGuess = null;
                click();
                return true;
            }
            // a question row: the value box steps the number, the row asks it
            for (int i = 0; i < questionRects.size(); i++) {
                int[] r = questionRects.get(i);
                if (mouseX < r[0] || mouseX >= r[0] + r[2]
                        || mouseY < r[1] || mouseY >= r[1] + r[3]) {
                    continue;
                }
                int idx = questionIndex.get(i);
                GuessQuestion.Template t = GuessQuestion.TEMPLATES.get(idx);
                if (r[4] >= 0 && mouseX >= r[4] && mouseX < r[4] + r[5]) {
                    step(idx, t, 1);
                    click();
                    return true;
                }
                if (ClientGuessWho.playing()) {
                    send(GuessWhoActionPayload.ask(idx, valueFor(idx, t)));
                    click();
                }
                return true;
            }
            if (ClientGuessWho.picking() && hoveredMob != null) {
                send(GuessWhoActionPayload.pick(hoveredMob));
                click();
                return true;
            }
            if (ClientGuessWho.playing() && hoveredMob != null) {
                pendingGuess = hoveredMob;
                click();
                return true;
            }
        } else if (button == 1) {
            // right-click a value box steps it back down
            for (int i = 0; i < questionRects.size(); i++) {
                int[] r = questionRects.get(i);
                if (r[4] >= 0 && mouseX >= r[4] && mouseX < r[4] + r[5]
                        && mouseY >= r[1] && mouseY < r[1] + r[3]) {
                    int idx = questionIndex.get(i);
                    step(idx, GuessQuestion.TEMPLATES.get(idx), -1);
                    click();
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private void step(int index, GuessQuestion.Template t, int by) {
        int next = valueFor(index, t) + by;
        if (next > t.maxValue()) {
            next = t.minValue();
        }
        if (next < t.minValue()) {
            next = t.maxValue();
        }
        values.put(index, next);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double dx, double dy) {
        // over a value box, the wheel changes the number; elsewhere it scrolls
        for (int i = 0; i < questionRects.size(); i++) {
            int[] r = questionRects.get(i);
            if (r[4] >= 0 && mouseX >= r[4] && mouseX < r[4] + r[5]
                    && mouseY >= r[1] && mouseY < r[1] + r[3]) {
                int idx = questionIndex.get(i);
                step(idx, GuessQuestion.TEMPLATES.get(idx), (int) Math.signum(dy));
                return true;
            }
        }
        if (mouseX >= panelX) {
            scroll = Math.max(0, scroll - (int) Math.signum(dy));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, dx, dy);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == 256 && pendingGuess != null) {
            pendingGuess = null; // escape backs out of a guess before it leaves
            return true;
        }
        if (key == 256 && !guard.leaves(costly())) {
            click();
            return true;
        }
        if (search != null && search.isFocused()) {
            return search.keyPressed(key, scan, mods) || super.keyPressed(key, scan, mods);
        }
        return super.keyPressed(key, scan, mods);
    }

    /** Whether leaving now would lose a wager, or hand the game to the other player. */
    private static boolean costly() {
        return !ClientGuessWho.staking() && !ClientGuessWho.over()
                && (ClientGuessWho.versusPlayer() || ClientGuessWho.stake() > 0);
    }

    private static boolean hit(int[] r, double mouseX, double mouseY) {
        return r != null && mouseX >= r[0] && mouseX < r[0] + r[2]
                && mouseY >= r[1] && mouseY < r[1] + r[3];
    }

    private void click() {
        click(1.0f);
    }

    private void click(float pitch) {
        if (minecraft != null) {
            minecraft.getSoundManager().play(
                    SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), pitch));
        }
    }

    private static boolean inRect(int mx, int my, int[] rect) {
        return rect != null && mx >= rect[0] && mx < rect[0] + rect[2]
                && my >= rect[1] && my < rect[1] + rect[3];
    }

    private static void send(GuessWhoActionPayload payload) {
        PacketDistributor.sendToServer(payload);
    }

    @Override
    public void onClose() {
        send(GuessWhoActionPayload.leave());
        super.onClose();
    }
}

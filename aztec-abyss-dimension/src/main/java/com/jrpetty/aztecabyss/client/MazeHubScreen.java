package com.jrpetty.aztecabyss.client;

import com.jrpetty.aztecabyss.maze.MazeBuilder;
import com.jrpetty.aztecabyss.maze.MazeData;
import com.jrpetty.aztecabyss.maze.MazePlan;
import com.jrpetty.aztecabyss.network.MazeHubPayload;
import com.jrpetty.aztecabyss.network.MazeStatePayload;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.Locale;

/**
 * The Glade's table: everything the maze knows about you and everything you
 * know about the maze, on two pages.
 *
 * <h2>Why a hub</h2>
 *
 * <p>The maze grew its UI the way settlements grow lanes: a screen here, a
 * command there, a chat print where neither fit. By the time it was finished
 * there were four screens and eleven commands and no front door. This is the
 * front door - M opens it, and the screens that
 * already work (the trade sheet, the order slate) are reached from here rather
 * than rebuilt here.
 *
 * <h2>The chart page</h2>
 *
 * <p>The centrepiece, and the reason this screen exists: every corridor anybody
 * has walked, drawn with the openings it really has, in the colour of its own
 * walls and brighter where <em>you</em> have personally been. See
 * {@link MazeChartSheet}. The doors, the torches and you are drawn over it.
 *
 * <p>What it deliberately does not show: the exit. The chart is what the
 * Gladers <em>know</em>, and the way out is the one thing the maze never lets
 * anybody know for long - it moves every midnight. A map that marked the exit
 * would end the game's whole question.
 *
 * <p>The status page reads {@link ClientMazeState} live rather than the
 * snapshot this screen opened with, so the door clock keeps counting while the
 * screen is up. The chart is the delivered copy - it changes at walking pace,
 * and a re-open is a re-request.
 */
public class MazeHubScreen extends AbyssScreen {

    private enum Tab { STATUS, CHART }

    // The mod's ink palette.
    private static final int CARD_FILL = UiKit.PANEL;
    private static final int CARD_EDGE = UiKit.EDGE;
    private static final int TEXT = UiKit.TEXT;
    private static final int TEXT_DIM = UiKit.TEXT_DIM;
    private static final int TEXT_FAINT = UiKit.TEXT_FAINT;
    private static final int GOLD = 0xFFF0C75A;
    private static final int RED = 0xFFE05555;
    private static final int GREEN = UiKit.GREEN;

    private final BitSet glade;
    private final BitSet mine;
    private final BitSet marks;
    private final List<String[]> roster = new ArrayList<>();
    private final List<net.minecraft.core.BlockPos> waypoints = new ArrayList<>();

    private Tab tab = Tab.STATUS;
    private boolean confirmingLeave = false;

    public MazeHubScreen(MazeHubPayload payload) {
        super(Component.literal("The Glade"));
        this.glade = BitSet.valueOf(payload.glade());
        this.mine = BitSet.valueOf(payload.mine());
        this.marks = BitSet.valueOf(payload.marks());
        for (String row : payload.roster()) {
            roster.add(row.split("\\|", -1));
        }
        for (long packed : payload.waypoints()) {
            waypoints.add(net.minecraft.core.BlockPos.of(packed));
        }
    }

    // ------------------------------------------------------------------
    // Widgets
    // ------------------------------------------------------------------

    @Override
    protected boolean keepDesignLayout() {
        return true;
    }

    @Override
    protected void initWidgets() {
        int cx = this.width / 2;

        // Tabs, drawn as the two halves of one pill.
        addRenderableWidget(tabButton(cx - 102, "Status", Tab.STATUS));
        addRenderableWidget(tabButton(cx + 2, "Chart", Tab.CHART));

        // The rest of the maze's UI, reached rather than rebuilt. Each asks the
        // server for its screen, which answers exactly as the commands did.
        int y = this.height - 30;
        addRenderableWidget(Button.builder(Component.literal("Trade sheet"),
                b -> ask(com.jrpetty.aztecabyss.network.MazeHubActionPayload.SKILLS))
                .bounds(cx - 203, y, 96, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Order slate"),
                b -> ask(com.jrpetty.aztecabyss.network.MazeHubActionPayload.ORDERS))
                .bounds(cx - 101, y, 96, 20).build());
        // Going home is a button, not a command - and asks twice, because it
        // is the one button here that takes you out of the game.
        Button leave = Button.builder(Component.literal(confirmingLeave
                        ? roster.size() <= 1 ? "Ends the game. Sure?" : "Sure? Click again" : "Leave the maze"),
                b -> {
                    if (confirmingLeave) {
                        ask(com.jrpetty.aztecabyss.network.MazeHubActionPayload.LEAVE);
                    } else {
                        confirmingLeave = true;
                        this.clearWidgets();
                        this.init();
                    }
                })
                .bounds(cx + 5, y, 96, 20).build();
        leave.active = inGlade();
        if (!leave.active) {
            leave.setTooltip(net.minecraft.client.gui.components.Tooltip.create(
                    Component.literal("Only from inside the Glade.")));
        } else if (roster.size() <= 1) {
            leave.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(
                    "You are the only one here. The game ends when the last person walks out; the Glade and"
                            + " your trade are kept.")));
        }
        addRenderableWidget(leave);
        addRenderableWidget(Button.builder(Component.literal("Close"),
                b -> onClose()).bounds(cx + 107, y, 96, 20).build());
    }

    private Button tabButton(int x, String label, Tab target) {
        Button b = Button.builder(Component.literal(label), btn -> {
            tab = target;
            this.clearWidgets();
            this.init();
        }).bounds(x, 34, 100, 20).build();
        b.active = tab != target;
        return b;
    }

    private boolean inGlade() {
        if (minecraft == null || minecraft.player == null) {
            return false;
        }
        var at = minecraft.player.blockPosition();
        return MazeData.inGlade(at.getX() / MazeData.CELL, at.getZ() / MazeData.CELL);
    }

    private void ask(int action) {
        onClose();
        net.neoforged.neoforge.network.PacketDistributor.sendToServer(
                new com.jrpetty.aztecabyss.network.MazeHubActionPayload(action));
    }

    @Override
    protected int glow() {
        return UiKit.MAZE_GLOW;
    }

    // ------------------------------------------------------------------
    // Render
    // ------------------------------------------------------------------

    @Override
    protected void renderContent(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int cx = this.width / 2;

        g.drawCenteredString(this.font, "THE GLADE", cx, 10, TEXT_FAINT);
        MazeStatePayload s = ClientMazeState.state();
        if (s != null) {
            // Day one is day one. The server counts from zero; every line a
            // player reads - the bar, the chat, the Hall - counts from one.
            String head = "DAY " + (s.day() + 1) + (s.dayLimit() > 0 ? " OF " + s.dayLimit() : "") + "   ·   "
                    + (s.doorsOpen() ? "doors seal " : "dawn ")
                    + MazeHud.mmss(ClientMazeState.doorSeconds());
            g.drawCenteredString(this.font, Component.literal(head), cx, 22,
                    s.doorsOpen() ? TEXT : RED);
        }

        if (tab == Tab.STATUS) {
            renderStatus(g, s);
        } else {
            renderChart(g, s, mouseX, mouseY);
        }
    }

    // ------------------------------------------------------------------
    // Status page
    // ------------------------------------------------------------------

    private void renderStatus(GuiGraphics g, MazeStatePayload s) {
        if (s == null) {
            g.drawCenteredString(this.font, Component.literal("waiting on the maze…"),
                    this.width / 2, this.height / 2, TEXT_FAINT);
            return;
        }
        int cx = this.width / 2;
        int top = 66;
        int colW = 150;
        int gap = 12;
        int leftX = cx - colW - gap / 2;
        int rightX = cx + gap / 2;

        // --- you ------------------------------------------------------
        int y = card(g, leftX, top, colW, 92, "YOU");
        if (s.job().isEmpty()) {
            g.drawString(this.font, "no trade sworn", leftX + 10, y, TEXT_DIM, true);
            g.drawString(this.font, "sign on at the Trade Board", leftX + 10, y + 11, TEXT_FAINT, true);
        } else {
            int accent = MazeHud.jobAccent(s.job());
            g.fill(leftX + 10, y + 1, leftX + 15, y + 6, accent);
            g.drawString(this.font, MazeHud.jobName(s.job()) + "  ·  lv " + s.jobLevel(),
                    leftX + 19, y, accent, true);
        }
        y += 15;
        if (s.changingSeconds() >= 0) {
            g.drawString(this.font, "CHANGING " + s.changingSeconds() + "s", leftX + 10, y,
                    MazeHud.pulse(RED, 0.5f + 0.5f * (float) Math.sin(age() / 2.5)), true);
        } else if (s.stings() > 0) {
            StringBuilder pips = new StringBuilder();
            for (int i = 0; i < s.stingMax(); i++) {
                pips.append(i < s.stings() ? '◆' : '◇');
            }
            g.drawString(this.font, pips + "  stung " + s.stings() + "/" + s.stingMax(),
                    leftX + 10, y, RED, true);
        } else {
            g.drawString(this.font, "unstung", leftX + 10, y, TEXT_DIM, true);
        }
        y += 13;
        g.drawString(this.font, "chart  §f" + s.myPct() + "%§7 · glade §f"
                + s.gladePct() + "%", leftX + 10, y, TEXT_DIM, true);
        y += 13;
        if (s.carrying() > 0 || s.runSeconds() >= 0) {
            String line = (s.carrying() > 0 ? "▲" + s.carrying() + " carried" : "")
                    + (s.carrying() > 0 && s.runSeconds() >= 0 ? " · " : "")
                    + (s.runSeconds() >= 0 ? "run " + MazeHud.mmss(s.runSeconds()) : "");
            g.drawString(this.font, line, leftX + 10, y, TEXT, true);
        } else {
            g.drawString(this.font, "in the Glade", leftX + 10, y, TEXT_FAINT, true);
        }

        // --- the settlement --------------------------------------------
        y = card(g, leftX, top + 100, colW, 78, "THE GLADE'S LEDGER");
        g.drawString(this.font, "larder  §f" + s.larder(), leftX + 10, y, TEXT_DIM, true);
        y += 13;
        g.drawString(this.font, "ordered  §f" + s.orderCommitted()
                + "§7 · pot §f" + s.orderRemaining(), leftX + 10, y, TEXT_DIM, true);
        y += 13;
        g.drawString(this.font, "threat  §f"
                        + (s.threatX10() / 10) + "." + (s.threatX10() % 10) + "×",
                leftX + 10, y, s.threatX10() >= 20 ? RED : TEXT_DIM, true);
        y += 13;
        if (s.escapeSeconds() >= 0) {
            g.drawString(this.font, "WAY OUT OPEN " + MazeHud.mmss(s.escapeSeconds()),
                    leftX + 10, y, GOLD, true);
        } else if (s.raid()) {
            g.drawString(this.font, "THE WALL IS UNDER ATTACK", leftX + 10, y, RED, true);
        } else {
            g.drawString(this.font, "no alarms", leftX + 10, y, TEXT_FAINT, true);
        }

        // --- roster -----------------------------------------------------
        int rh = 30 + Math.max(1, roster.size()) * 13;
        y = card(g, rightX, top, colW, Math.min(rh, 178), "GLADERS · " + roster.size());
        int shown = 0;
        for (String[] row : roster) {
            if (shown >= 11) {
                g.drawString(this.font, "+" + (roster.size() - shown) + " more",
                        rightX + 10, y, TEXT_FAINT, true);
                break;
            }
            String name = row.length > 0 ? row[0] : "?";
            String job = row.length > 1 ? row[1] : "";
            String lv = row.length > 2 ? row[2] : "0";
            String pct = row.length > 3 ? row[3] : "0";
            g.drawString(this.font, name, rightX + 10, y, TEXT, true);
            String tail = strip(job) + " " + lv + " · " + pct + "%";
            g.drawString(this.font, tail, rightX + colW - 10 - this.font.width(tail), y, TEXT_DIM, true);
            y += 13;
            shown++;
        }
    }

    /** Draws a card's chrome and title; returns the y where content starts. */
    private int card(GuiGraphics g, int x, int y, int w, int h, String title) {
        UiKit.panel(g, x, y, w, h, CARD_FILL, CARD_EDGE);
        g.drawString(this.font, title, x + 10, y + 8, TEXT_FAINT, true);
        UiKit.rule(g, x + 10, x + w - 10, y + 18, UiKit.alpha(UiKit.EDGE_HOT, 0x80));
        return y + 23;
    }

    private static String strip(String s) {
        return UiKit.strip(s);
    }

    // ------------------------------------------------------------------
    // Chart page
    // ------------------------------------------------------------------

    /** Baked the first time the page is turned to. */
    private MazeChartSheet sheet;

    @Override
    public void removed() {
        super.removed();
        if (sheet != null) {
            sheet.close();
            sheet = null;
        }
    }

    private void renderChart(GuiGraphics g, MazeStatePayload s, int mouseX, int mouseY) {
        if (sheet == null) {
            sheet = new MazeChartSheet(glade, mine, marks);
        }
        int column = 176;
        int top = 64;
        int side = Math.min(this.height - top - 46, this.width - column - 70);
        int left = (this.width - side - column - 22) / 2 + 6;
        UiKit.panel(g, left - 8, top - 8, side + 16, side + 16, UiKit.PANEL_DEEP, CARD_EDGE);
        sheet.draw(g, left, top, side);
        float px = side / (float) MazeData.GRID;

        // The four doors, from the builder's own table, so "which door is which"
        // is answerable from the map.
        for (int[] door : MazeBuilder.DOOR_CELLS) {
            int x0 = left + Math.round((door[0] + 0.5f) * px);
            int y0 = top + Math.round((door[1] + 0.5f) * px);
            g.fill(x0 - 2, y0 - 2, x0 + 2, y0 + 2, GREEN);
        }

        // The Chartwrights' torches, burning where they were planted. Each
        // flickers on its own phase so a row of them ripples instead of
        // blinking as one.
        for (var wp : waypoints) {
            int wx = left + clampPix(Math.round(wp.getX() * px / MazeData.CELL), side - 1);
            int wy = top + clampPix(Math.round(wp.getZ() * px / MazeData.CELL), side - 1);
            float flick = 0.72f + 0.28f * (float) Math.sin((age() + wp.getX() * 5 + wp.getZ() * 3) / 3.0);
            int halo = MazeHud.pulse(0xFF2E6E80, flick);
            g.fill(wx - 2, wy - 1, wx + 2, wy + 1, halo);
            g.fill(wx - 1, wy - 2, wx + 1, wy + 2, halo);
            g.fill(wx - 1, wy - 1, wx + 1, wy + 1, MazeHud.pulse(0xFF9FF2FF, flick));
        }

        // You, breathing, and which way you are facing.
        if (minecraft != null && minecraft.player != null) {
            var p = minecraft.player;
            float bx = left + net.minecraft.util.Mth.clamp((float) p.getX() / MazeData.SPAN, 0, 1) * side;
            float by = top + net.minecraft.util.Mth.clamp((float) p.getZ() / MazeData.SPAN, 0, 1) * side;
            int blip = MazeHud.pulse(0xFFFFFFFF, 0.65f + 0.35f * (float) Math.sin(age() / 4.0));
            g.pose().pushPose();
            g.pose().translate(bx, by, 0);
            g.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(p.getYRot()));
            // An arrowhead, pointing down the page at a yaw of nothing: that is south.
            g.fill(-4, -3, 4, -2, 0xFF000000);
            for (int i = 0; i < 6; i++) {
                int half = 3 - i / 2;
                g.fill(-half - 1, i - 2, half + 1, i - 1, 0xFF000000);
                g.fill(-half, i - 2, half, i - 1, blip);
            }
            g.pose().popPose();
        }

        // Compass. North is -Z, which is the top of this drawing already.
        g.drawCenteredString(this.font, "N", left + side / 2, top - 6, TEXT);
        g.drawCenteredString(this.font, "S", left + side / 2, top + side - 2, TEXT);
        g.drawString(this.font, "W", left - 6, top + side / 2 - 4, TEXT, true);
        g.drawString(this.font, "E", left + side + 1, top + side / 2 - 4, TEXT, true);

        // Beside it, the eight sections and how well anybody knows them.
        int x = left + side + 22;
        int over = -1;
        if (mouseX >= left && mouseY >= top && mouseX < left + side && mouseY < top + side) {
            over = MazeMood.placeOf(new net.minecraft.core.BlockPos(
                    (int) ((mouseX - left) * (long) MazeData.SPAN / side), 0,
                    (int) ((mouseY - top) * (long) MazeData.SPAN / side)));
        }
        int y = card(g, x, top - 8, column, 32 + MazePlan.SECTIONS * 17, "THE EIGHT SECTIONS") + 1;
        for (int i = 0; i < MazePlan.SECTIONS; i++) {
            int hue = MazePlan.hue(i);
            if (over == i) {
                g.fill(x + 5, y - 2, x + column - 5, y + 13, UiKit.alpha(hue, 0x38));
            }
            g.fill(x + 10, y + 1, x + 16, y + 7, hue);
            g.drawString(this.font, MazePlan.name(i), x + 21, y, over == i ? TEXT : TEXT_DIM, true);
            String pct = sheet.known[i] + "%";
            g.drawString(this.font, pct, x + column - 10 - this.font.width(pct), y,
                    sheet.known[i] > 0 ? TEXT : TEXT_FAINT, true);
            g.fill(x + 21, y + 10, x + column - 10, y + 11, UiKit.EDGE);
            g.fill(x + 21, y + 10, x + 21 + (column - 31) * sheet.known[i] / 100, y + 11, hue);
            y += 17;
        }
        y += 8;
        if (s != null) {
            g.drawString(this.font, Component.literal("§f" + s.myPct() + "%§7 yours   §f" + s.gladePct()
                    + "%§7 the Glade's"), x + 10, y, TEXT_DIM, true);
            y += 14;
        }
        String[][] legend = {
                {"§7bright: walked by you"}, {"§7dim: walked by somebody"}, {"§6■ §7a wall that moves"},
                {"§a■ §7door   §b✦ §7torch   §6◆ §7mark"}, {"§4● §7where they come up"}};
        for (String[] row : legend) {
            if (y > this.height - 44) {
                break;
            }
            g.drawString(this.font, Component.literal(row[0]), x + 10, y, TEXT_FAINT, true);
            y += 11;
        }
        if (y <= this.height - 44) {
            g.drawString(this.font, Component.literal("§8The way out is never on it."), x + 10, y + 3,
                    TEXT_FAINT, true);
        }
    }

    /** Keeps a block-precise pixel inside the map plate. */
    private static int clampPix(int v, int max) {
        return Math.max(0, Math.min(max, v));
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        // M closes what M opened.
        if (ClientSetup.MAZE_HUB.matches(keyCode, scanCode)) {
            onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
}

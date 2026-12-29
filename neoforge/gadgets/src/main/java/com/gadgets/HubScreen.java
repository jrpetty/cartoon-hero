package com.gadgets;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

/**
 * The Command Hub board: every linked counter and monitor, live, in one place.
 *
 * <p>A filter box and a sort toggle narrow the list; each row carries its own
 * disconnect control. The board re-syncs every second and the filter can change
 * on any keystroke, so the row list is derived fresh in {@link #visibleRows()}
 * and everything — the drawn rows, the ✕ hit boxes, the page count — reads from
 * that one method. Nothing caches a row index between frames: an index baked
 * into a widget at init time would point at the wrong gadget the moment the
 * board reordered underneath it.
 */
public class HubScreen extends GadgetScreen {
    private static final int ROWS_PER_PAGE = 8;
    /**
     * Every row is two lines of text — the name over its kind and position, the
     * reading over its detail. Two nine-pixel lines need twenty-two pixels of
     * row to sit in; at eighteen the second line ran under the next row's
     * background and had its feet cut off.
     */
    private static final int ROW_H = 22;
    private static final int CONTROLS_TOP = 36;
    private static final int HEADER_TOP = 56;
    private static final int ROW_TOP = 68;
    private static final int TABLE_BG = 0xFF161A20;
    private static final int ROW_ALT = 0xFF1B2028;
    private static final int CLOSE_W = 16;
    /** Column origins: reading, then the six-minute sparkline before the ✕. */
    private static final int READ_X = 148;
    private static final int SPARK_X = 242;
    private static final int SPARK_W = 48;
    private static final String[] SORT_LABELS = {"Link order", "Alerts first", "A–Z"};

    private final CommandHubBlockEntity be;
    private int page = 0;
    /** 0 = link order, 1 = alarmed first, 2 = alphabetical. A view over the
     *  synced board — never sent to the server. */
    private int sortMode = 0;
    private String filter = "";
    /** Two-step guard so a stray click can never wipe the board. */
    private boolean armed = false;

    /** False = the live board, true = the history log. */
    private boolean showLog = false;
    private int logPage = 0;

    /** Ticks left on the "Copied" flash after clicking the hub's code. */
    private int copied = 0;

    /** The header doubles as the hub's name: click it, type, Enter. */
    private EditBox nameBox;
    private boolean renaming = false;

    private EditBox filterBox;
    private Button sortButton;
    private Button viewButton;
    private Button prevButton;
    private Button nextButton;
    private Button clearButton;
    private PanelButton holoButton;

    /**
     * Where this board came from when it is a Base Tablet's copy — the hub's
     * name and how old the reading is. Empty when you are stood at the hub.
     */
    private final String provenance;

    /** Where Escape goes back to. Set only when a tablet opened this board. */
    private final Screen parent;

    public HubScreen(CommandHubBlockEntity be) {
        this(be, "", null);
    }

    /**
     * A board read remotely. Everything is shown and nothing can be changed:
     * unlinking a gadget from a thousand blocks away is the one thing a tablet
     * has no business doing, and a button that silently failed would be worse
     * than one that is not there.
     */
    public HubScreen(CommandHubBlockEntity be, String provenance, Screen parent) {
        // The provenance IS the title on a remote board. It used to be drawn
        // right-aligned in the same strip as a centred "Command Hub · remote",
        // and the two met in the middle — one header, one string.
        super(Component.literal(provenance.isEmpty() ? "Command Hub" : "Remote — " + provenance), 320, 276);
        this.be = be;
        this.provenance = provenance;
        this.parent = parent;
    }

    /** Back to the tablet rather than out to the world — this is a page of it. */
    @Override
    public void onClose() {
        if (parent != null && minecraft != null) {
            minecraft.setScreen(parent);
            return;
        }
        super.onClose();
    }

    private boolean readOnly() {
        return !provenance.isEmpty();
    }

    /** Board indices to show, after filtering and sorting. */
    private List<Integer> visibleRows() {
        List<CommandHubBlockEntity.Node> nodes = be.getNodes();
        String needle = filter.trim().toLowerCase(Locale.ROOT);
        List<Integer> rows = new ArrayList<>(nodes.size());
        for (int i = 0; i < nodes.size(); i++) {
            if (needle.isEmpty() || haystack(nodes.get(i)).contains(needle)) {
                rows.add(i);
            }
        }
        switch (sortMode) {
            case 1 -> rows.sort((a, c) -> Boolean.compare(!nodes.get(a).alarmed(), !nodes.get(c).alarmed()));
            case 2 -> rows.sort((a, c) -> nodes.get(a).label.compareToIgnoreCase(nodes.get(c).label));
            default -> {
                // link order — already in that order
            }
        }
        return rows;
    }

    /** What the filter matches against: name, kind and coordinates. */
    private static String haystack(CommandHubBlockEntity.Node n) {
        BlockPos p = BlockPos.of(n.pos);
        return (n.label + " " + CommandHubBlockEntity.kindOf(n.type)
                + " " + p.getX() + " " + p.getY() + " " + p.getZ()).toLowerCase(Locale.ROOT);
    }

    private int maxPage() {
        int items = showLog ? be.getEvents().size() : visibleRows().size();
        return Math.max(0, (items - 1) / ROWS_PER_PAGE);
    }

    private int page() {
        return Math.min(showLog ? logPage : page, maxPage());
    }

    private void setPage(int value) {
        if (showLog) {
            logPage = value;
        } else {
            page = value;
        }
    }

    @Override
    protected void init() {
        super.init();

        // Every widget here is independent of the board's contents, so none of
        // them go stale when it re-syncs. Row controls are hit-tested instead.
        filterBox = new EditBox(font, left + 12, top + CONTROLS_TOP, 140, 14, Component.literal("Filter"));
        filterBox.setMaxLength(32);
        filterBox.setHint(Component.literal("filter by name…"));
        filterBox.setValue(filter);
        filterBox.setResponder(text -> {
            filter = text;
            page = 0;
        });
        addRenderableWidget(filterBox);

        sortButton = addRenderableWidget(PanelButton.of(Component.literal("Sort: " + SORT_LABELS[sortMode]), b -> {
            sortMode = (sortMode + 1) % SORT_LABELS.length;
            page = 0;
        }, left + panelW - 114, top + CONTROLS_TOP, 102, 14));

        viewButton = addRenderableWidget(PanelButton.of(Component.literal("Log"), b -> {
            showLog = !showLog;
            armed = false;
        }, left + 158, top + CONTROLS_TOP, 42, 14));

        prevButton = addRenderableWidget(PanelButton.of(Component.literal("◀"), b ->
                setPage(Math.max(0, page() - 1)), left + 12, top + panelH - 24, 20, 14));
        nextButton = addRenderableWidget(PanelButton.of(Component.literal("▶"), b ->
                setPage(Math.min(maxPage(), page() + 1)), left + 36, top + panelH - 24, 20, 14));

        if (!readOnly()) {
            nameBox = new EditBox(font, left + panelW / 2 - 65, top + 1, 130, 13, Component.literal("Hub name"));
            nameBox.setMaxLength(24);
            nameBox.setHint(Component.literal("name this hub"));
            nameBox.setValue(be.getCustomName());
            nameBox.visible = renaming;
            addRenderableWidget(nameBox);
        }

        // Doubles as the log's clear button, since the two views never share a
        // moment: whichever is showing is the one this acts on.
        if (readOnly()) {
            return; // no clear-all, and no ✕ hit boxes either — see mouseClicked
        }
        clearButton = addRenderableWidget(PanelButton.of(Component.literal("Disconnect all"), b -> {
            if (showLog) {
                send(be.getBlockPos(), "hub_log_clear", 0);
                return;
            }
            if (armed) {
                send(be.getBlockPos(), "hub_clear", 0);
                armed = false;
            } else {
                armed = true;
            }
        }, left + panelW - 130, top + panelH - 24, 118, 14));

        // The projection is the hub's own setting, so it lives on the hub's board.
        holoButton = addRenderableWidget(PanelButton.of(Component.literal("Hologram"),
                b -> send(be.getBlockPos(), "hub_holo", be.showsHologram() ? 0 : 1),
                left + 100, top + panelH - 24, 80, 14));
    }

    /** The ✕ box for the row drawn at {@code slot} on the current page. */
    private boolean overClose(int slot, double mouseX, double mouseY) {
        int y = top + ROW_TOP + slot * ROW_H - 3;
        int x = left + panelW - 26;
        return mouseX >= x && mouseX < x + CLOSE_W && mouseY >= y && mouseY < y + CLOSE_W;
    }

    /** The header text's box — clicking it renames the hub. */
    private boolean overTitle(double mouseX, double mouseY) {
        if (readOnly() || renaming) {
            return false;
        }
        int w = font.width(headerTitle()) + 12;
        int x0 = left + (panelW - w) / 2;
        return mouseX >= x0 - 3 && mouseX < x0 + w + 3 && mouseY >= top + 1 && mouseY < top + 14;
    }

    private void startRename() {
        renaming = true;
        nameBox.setValue(be.getCustomName());
        nameBox.visible = true;
        setFocused(nameBox);
        nameBox.setFocused(true);
    }

    private void finishRename(boolean keep) {
        if (keep && !nameBox.getValue().strip().equals(be.getCustomName())) {
            sendText(be.getBlockPos(), "set_name", nameBox.getValue().strip());
        }
        renaming = false;
        nameBox.visible = false;
        nameBox.setFocused(false);
        setFocused(null);
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (renaming) {
            if (key == 257 || key == 335) {
                finishRename(true);
                return true;
            }
            if (key == 256) {
                finishRename(false); // Escape backs out of the rename, not the screen
                return true;
            }
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    protected Component headerTitle() {
        if (renaming) {
            return Component.empty();
        }
        if (readOnly()) {
            return Component.literal(fit("Remote — " + provenance, panelW - 24));
        }
        // The name shares the header with the code on the right, so it gets
        // the room either side of centre that the code leaves free.
        int codeW = LinkCode.isCode(be.getCode()) ? font.width(codeText()) + 14 : 0;
        String name = be.getCustomName().isBlank() ? "Command Hub" : be.getCustomName();
        return Component.literal(fit(name, panelW - 2 * codeW - 24));
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (renaming && button == 0 && !nameBox.isMouseOver(mouseX, mouseY)) {
            finishRename(true); // clicking away keeps what was typed
        }
        if (button == 0 && overTitle(mouseX, mouseY)) {
            startRename();
            return true;
        }
        if (button == 0 && overCode(mouseX, mouseY) && minecraft != null) {
            // Eight digits read off a screen and typed into a tablet is exactly
            // the sort of thing that gets one digit wrong.
            minecraft.keyboardHandler.setClipboard(be.getCode());
            copied = 40;
            return true;
        }
        // The log draws no ✕ controls, so it must not hit-test for them either.
        if (button == 0 && !showLog) {
            List<Integer> rows = visibleRows();
            int start = page() * ROWS_PER_PAGE;
            for (int i = start; i < Math.min(rows.size(), start + ROWS_PER_PAGE); i++) {
                if (!readOnly() && overClose(i - start, mouseX, mouseY)) {
                    CommandHubBlockEntity.Node n = be.getNodes().get(rows.get(i));
                    // Addressed by dimension and position, not row, so the click
                    // lands on the gadget the player actually pointed at.
                    sendText(be.getBlockPos(), "hub_unlink", n.dim + "@" + n.pos);
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    /** "Code 1234 5678" — what a Base Tablet has to be told to find this hub. */
    private String codeText() {
        return "Code " + LinkCode.pretty(be.getCode());
    }

    private boolean overCode(double mouseX, double mouseY) {
        if (readOnly() || !LinkCode.isCode(be.getCode())) {
            return false;
        }
        int w = font.width(codeText());
        int x = left + panelW - 8 - w;
        return mouseX >= x - 3 && mouseX < x + w + 3 && mouseY >= top + 1 && mouseY < top + 14;
    }

    /**
     * The hub's code, in the title bar and click-to-copy.
     *
     * <p>Drawn after everything else so its tooltip lands on top, and drawn on
     * every view — a code you can only find by paging to the right screen is a
     * code you write down wrong.
     */
    private void renderCode(GuiGraphics gfx, int mouseX, int mouseY) {
        if (readOnly() || !LinkCode.isCode(be.getCode())) {
            return;
        }
        String text = codeText();
        boolean hot = overCode(mouseX, mouseY);
        gfx.drawString(font, text, left + panelW - 8 - font.width(text), top + 3,
                copied > 0 ? GREEN : hot ? AMBER : GRAY, false);
        if (hot) {
            gfx.renderComponentTooltip(font, List.<Component>of(
                    Component.literal("Base Tablet code").withStyle(ChatFormatting.GOLD),
                    Component.literal("Type it into a tablet to read this board anywhere")
                            .withStyle(ChatFormatting.GRAY),
                    Component.literal(copied > 0 ? "Copied" : "Click to copy")
                            .withStyle(copied > 0 ? ChatFormatting.GREEN : ChatFormatting.DARK_GRAY)
            ), mouseX, mouseY);
        }
    }

    @Override
    public void tick() {
        if (copied > 0) {
            copied--;
        }
    }

    @Override
    public void render(GuiGraphics gfx, int mouseX, int mouseY, float delta) {
        renderPanel(gfx, mouseX, mouseY, delta);
        if (overTitle(mouseX, mouseY)) {
            // A pencil and a lit underline: the header is a control, say so.
            int w = font.width(headerTitle());
            int x0 = left + (panelW - w) / 2;
            gfx.fill(x0, top + 12, x0 + w, top + 13, AMBER);
            gfx.drawString(font, "✎", x0 + w + 3, top + 3, AMBER, false);
        }
        renderCode(gfx, mouseX, mouseY);
        if (overTitle(mouseX, mouseY)) {
            gfx.renderComponentTooltip(font, List.<Component>of(
                    Component.literal("Click to rename this hub").withStyle(ChatFormatting.GOLD),
                    Component.literal("Tablets show the name too").withStyle(ChatFormatting.GRAY)
            ), mouseX, mouseY);
        }
    }

    private void renderPanel(GuiGraphics gfx, int mouseX, int mouseY, float delta) {
        List<CommandHubBlockEntity.Node> nodes = be.getNodes();
        List<Integer> rows = visibleRows();
        int maxPage = maxPage();
        int page = page();
        setPage(page);

        // Widget state follows the data rather than being rebuilt with it.
        sortButton.setMessage(Component.literal("Sort: " + SORT_LABELS[sortMode]));
        sortButton.active = !showLog && !nodes.isEmpty();
        sortButton.visible = !showLog;
        filterBox.visible = !showLog;
        viewButton.setMessage(Component.literal(showLog ? "Board" : "Log"));
        prevButton.active = page > 0;
        nextButton.active = page < maxPage;
        if (holoButton != null) {
            holoButton.selected(be.showsHologram());
            holoButton.setMessage(Component.literal(be.showsHologram() ? "Hologram on" : "Hologram off"));
        }
        if (clearButton != null) { // absent on a tablet's read-only copy
            clearButton.setMessage(Component.literal(showLog ? "Clear log"
                    : armed ? "Confirm — clear all" : "Disconnect all"));
            clearButton.active = showLog ? !be.getEvents().isEmpty() : !nodes.isEmpty();
        }

        super.render(gfx, mouseX, mouseY, delta);
        int x = left + 12;

        // Totals bar — the same header in both views.
        int alarms = be.alarmCount();
        gfx.fill(left + 8, top + 18, left + panelW - 8, top + 32, TABLE_BG);
        gfx.drawString(font, nodes.size() + "/" + CommandHubBlockEntity.MAX_NODES + " linked", x, top + 21, AMBER, false);
        gfx.drawString(font, ItemCounterBlockEntity.fmt(be.totalRateMin()) + " items/min",
                left + 108, top + 21, AMBER, false);
        gfx.drawString(font, alarms == 0 ? "all clear" : alarms + " alert" + (alarms == 1 ? "" : "s"),
                left + 226, top + 21, alarms == 0 ? GREEN : RED, false);

        if (showLog) {
            renderLog(gfx, x, page, maxPage);
            return;
        }

        if (nodes.isEmpty()) {
            gfx.drawString(font, "Nothing linked yet.", x, top + HEADER_TOP + 8, GRAY, false);
            gfx.drawString(font, "Take the Monitor Wand, click this hub,", x, top + HEADER_TOP + 22, GRAY, false);
            gfx.drawString(font, "then click counters, monitors and gauges.", x, top + HEADER_TOP + 34, GRAY, false);
            gfx.drawString(font, "Sneak-click a linked one to unlink it.", x, top + HEADER_TOP + 46, GRAY, false);
            return;
        }

        gfx.drawString(font, "GADGET", x, top + HEADER_TOP, DIM, false);
        gfx.drawString(font, "READING", left + READ_X, top + HEADER_TOP, DIM, false);
        gfx.drawString(font, "LAST 6 MIN", left + SPARK_X, top + HEADER_TOP, DIM, false);

        if (rows.isEmpty()) {
            gfx.drawString(font, "No gadget matches \"" + filter.trim() + "\".", x, top + ROW_TOP, GRAY, false);
            return;
        }

        int start = page * ROWS_PER_PAGE;
        for (int i = start; i < Math.min(rows.size(), start + ROWS_PER_PAGE); i++) {
            CommandHubBlockEntity.Node n = nodes.get(rows.get(i));
            int slot = i - start;
            int y = top + ROW_TOP + slot * ROW_H;
            if (slot % 2 == 0) {
                gfx.fill(left + 8, y - 4, left + panelW - 8, y + 18, ROW_ALT);
            }

            BlockPos p = BlockPos.of(n.pos);
            String kind = CommandHubBlockEntity.kindOf(n.type);
            String name = n.label.isBlank() ? "(unnamed " + kind + ")" : n.label;
            boolean alarmed = n.alarmed();

            // Severity stripe down the left edge, and a lit band under the cursor:
            // what needs you is findable by shape before it is read.
            if (alarmed || !n.online) {
                gfx.fill(left + 8, y - 4, left + 10, y + 18, alarmed ? RED : 0xFF4A505C);
            }
            if (mouseY >= y - 4 && mouseY < y + 18 && mouseX >= left + 8 && mouseX < left + panelW - 8) {
                gfx.fill(left + 10, y - 4, left + panelW - 8, y + 18, 0x14FFC864);
            }

            int dot = !n.online ? GRAY : alarmed ? RED : GREEN;
            gfx.drawString(font, "●", x, y, dot, false);
            gfx.drawString(font, fit(name, READ_X - 28), x + 12, y, n.online ? AMBER : GRAY, false);
            // Spaced, because "-8,276,564" reads as one eight-digit number.
            gfx.drawString(font, fit(kind + " · " + p.getX() + ", " + p.getY() + ", " + p.getZ(), READ_X - 28),
                    x + 12, y + 9, GRAY, false);

            int rx = left + READ_X;
            int room = SPARK_X - READ_X - 6;
            if (!n.online) {
                gfx.drawString(font, "offline", rx, y, GRAY, false);
                gfx.drawString(font, "chunk unloaded", rx, y + 9, 0xFF5C6472, false);
            } else if (n.type == CommandHubBlockEntity.TYPE_COUNTER) {
                String rate = ItemCounterBlockEntity.compact(n.a) + "/m";
                gfx.drawString(font, rate, rx, y, alarmed ? RED : AMBER, false);
                int change = Trend.changePercent(n.hist);
                if (!alarmed && Math.abs(change) >= 20) {
                    // Only a real swing earns an arrow; jitter is not news.
                    gfx.drawString(font, (change > 0 ? "▲ +" : "▼ ") + change + "%",
                            rx + font.width(rate) + 5, y, change > 0 ? GREEN : DIM, false);
                }
                gfx.drawString(font, fit(alarmed ? "STALLED — no items" : ItemCounterBlockEntity.compact(n.b)
                                + "/h · " + ItemCounterBlockEntity.compact(n.c) + " tot", room),
                        rx, y + 9, alarmed ? RED : GRAY, false);
            } else if (n.type == CommandHubBlockEntity.TYPE_MONITOR) {
                gfx.drawString(font, fit(ItemCounterBlockEntity.fmt(n.a), room), rx, y, alarmed ? RED : GREEN, false);
                String eta = n.a > n.b ? Trend.etaTo(n.hist, n.b) : "";
                String detail = alarmed ? "LOW  < " + n.b
                        : !eta.isEmpty() ? "low in " + eta
                        : n.d + (n.d == 1 ? " type" : " types");
                gfx.drawString(font, fit(detail, room), rx, y + 9,
                        alarmed ? RED : !eta.isEmpty() ? DIM : GRAY, false);
            } else {
                // Fluid reads as a fill percentage, and — given a few points of
                // history — how long until it is full or dry.
                gfx.drawString(font, n.d + "%", rx, y, alarmed ? RED : GREEN, false);
                String toEmpty = Trend.etaTo(n.hist, 0);
                String toFull = Trend.etaTo(n.hist, n.b);
                String detail = !toEmpty.isEmpty() ? "dry in " + toEmpty
                        : !toFull.isEmpty() ? "full in " + toFull
                        : ItemCounterBlockEntity.compact(n.a) + " / " + ItemCounterBlockEntity.compact(n.b);
                gfx.drawString(font, fit(detail, room), rx, y + 9,
                        alarmed ? RED : !toEmpty.isEmpty() ? DIM : GRAY, false);
            }

            int sparkColour = !n.online ? GRAY : alarmed ? RED
                    : n.type == CommandHubBlockEntity.TYPE_COUNTER ? AMBER : GREEN;
            long floor = 0;
            long ceiling = n.type == CommandHubBlockEntity.TYPE_FLUID ? n.b : -1;
            long mark = n.type == CommandHubBlockEntity.TYPE_MONITOR ? n.b : -1;
            Spark.draw(gfx, left + SPARK_X, y - 2, SPARK_W, 17, n.hist, floor, ceiling, mark, sparkColour);

            // Drawn where mouseClicked hit-tests, from the same row list.
            if (readOnly()) {
                continue; // nothing to unlink with, so nothing to draw
            }
            boolean hot = overClose(slot, mouseX, mouseY);
            gfx.fill(left + panelW - 26, y - 3, left + panelW - 26 + CLOSE_W, y - 3 + CLOSE_W,
                    hot ? 0xFF3A2020 : 0xFF20242C);
            gfx.renderOutline(left + panelW - 26, y - 3, CLOSE_W, CLOSE_W, hot ? RED : FRAME);
            gfx.drawString(font, "✕", left + panelW - 21, y + 1, hot ? RED : GRAY, false);
        }

        if (maxPage > 0) {
            gfx.drawString(font, (page + 1) + " / " + (maxPage + 1), left + 62, top + panelH - 21, GRAY, false);
        }
    }

    /** The history view: what changed, and when, newest first. */
    private void renderLog(GuiGraphics gfx, int x, int page, int maxPage) {
        List<CommandHubBlockEntity.Event> events = be.getEvents();
        if (events.isEmpty()) {
            gfx.drawString(font, "Nothing has happened yet.", x, top + HEADER_TOP + 8, GRAY, false);
            gfx.drawString(font, "Stalls and low stock get recorded here", x, top + HEADER_TOP + 22, GRAY, false);
            gfx.drawString(font, "as they happen, so you can see what broke", x, top + HEADER_TOP + 34, GRAY, false);
            gfx.drawString(font, "while you were away.", x, top + HEADER_TOP + 46, GRAY, false);
            return;
        }

        gfx.drawString(font, "WHEN", x, top + HEADER_TOP, DIM, false);
        gfx.drawString(font, "WHAT", left + 122, top + HEADER_TOP, DIM, false);

        int start = page * ROWS_PER_PAGE;
        for (int i = start; i < Math.min(events.size(), start + ROWS_PER_PAGE); i++) {
            CommandHubBlockEntity.Event e = events.get(i);
            int slot = i - start;
            int y = top + ROW_TOP + slot * ROW_H;
            if (slot % 2 == 0) {
                gfx.fill(left + 8, y - 4, left + panelW - 8, y + 18, ROW_ALT);
            }
            gfx.drawString(font, "●", x, y, e.raised() ? RED : GREEN, false);
            gfx.drawString(font, e.when(), x + 12, y, GRAY, false);
            gfx.drawString(font, trim(e.label(), 22), left + 122, y, AMBER, false);
            gfx.drawString(font, e.what(), left + 122, y + 9, e.raised() ? RED : GREEN, false);
        }

        if (maxPage > 0) {
            gfx.drawString(font, (page + 1) + " / " + (maxPage + 1), left + 62, top + panelH - 21, GRAY, false);
        }
    }

    private static String trim(String s, int max) {
        return s.length() > max ? s.substring(0, max - 1) + "…" : s;
    }
}

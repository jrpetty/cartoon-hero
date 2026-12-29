package com.gadgets;

import java.util.List;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

/**
 * Pick which line of the linked hub's board this monitor shows.
 *
 * <p>Rows are drawn exactly like the hub's own board — status dot, the
 * gadget's name over its kind and position, a severity stripe when something
 * is wrong — so choosing a line here looks like pointing at a line there. The
 * line already on screen is lit rather than disabled.
 */
public class HubMonitorScreen extends GadgetScreen {
    private static final int ROWS_PER_PAGE = 7;
    private static final int ROW_H = 22;
    private static final int ROW_TOP = 40;
    private static final int W = 280;

    private static final int ROW_ALT = 0xFF1B2028;

    private final CommandHubMonitorBlockEntity be;
    private int page = 0;

    public HubMonitorScreen(CommandHubMonitorBlockEntity be) {
        super(Component.literal("Hub Monitor"), W, ROW_TOP + ROWS_PER_PAGE * ROW_H + 30);
        this.be = be;
    }

    private int maxPage() {
        return Math.max(0, (be.choices().size() - 1) / ROWS_PER_PAGE);
    }

    @Override
    protected void init() {
        super.init();
        page = Math.min(page, maxPage());
        List<CommandHubMonitorBlockEntity.Choice> all = be.choices();
        int start = page * ROWS_PER_PAGE;

        for (int i = start; i < Math.min(all.size(), start + ROWS_PER_PAGE); i++) {
            CommandHubMonitorBlockEntity.Choice choice = all.get(i);
            int y = top + ROW_TOP + (i - start) * ROW_H;
            boolean showing = be.isShowing(choice);
            addRenderableWidget(PanelButton.of(Component.literal(showing ? "Showing" : "Show"), b -> {
                sendText(be.getBlockPos(), "hubmon_pick", choice.dim() + "@" + choice.pos());
                onClose();
            }, left + W - 74, y - 1, 62, 16).selected(showing));
        }

        if (maxPage() > 0) {
            addRenderableWidget(PanelButton.of(Component.literal("◀"), b -> {
                page = Math.max(0, page - 1);
                rebuildWidgets();
            }, left + 12, top + panelH - 22, 20, 14));
            addRenderableWidget(PanelButton.of(Component.literal("▶"), b -> {
                page = Math.min(maxPage(), page + 1);
                rebuildWidgets();
            }, left + 36, top + panelH - 22, 20, 14));
        }

        addRenderableWidget(PanelButton.of(Component.literal("Blank screen"), b -> {
            sendText(be.getBlockPos(), "hubmon_pick", "");
            onClose();
        }, left + W - 94, top + panelH - 22, 82, 14));
    }

    /**
     * Row stripes belong to the background: painted after the widgets, as they
     * first were, they covered every other row's button.
     */
    @Override
    public void renderBackground(GuiGraphics gfx, int mouseX, int mouseY, float delta) {
        super.renderBackground(gfx, mouseX, mouseY, delta);
        List<CommandHubMonitorBlockEntity.Choice> all = be.choices();
        int start = Math.min(page, maxPage()) * ROWS_PER_PAGE;
        for (int i = start; i < Math.min(all.size(), start + ROWS_PER_PAGE); i++) {
            CommandHubMonitorBlockEntity.Choice choice = all.get(i);
            int slot = i - start;
            int y = top + ROW_TOP + slot * ROW_H;
            if (slot % 2 == 0) {
                gfx.fill(left + 8, y - 4, left + W - 8, y + 18, ROW_ALT);
            }
            if (choice.alarmed()) {
                gfx.fill(left + 8, y - 4, left + 10, y + 18, RED);
            }
            if (be.isShowing(choice)) {
                gfx.fill(left + 10, y - 4, left + W - 8, y + 18, 0x18FFC864);
            }
        }
    }

    @Override
    public void render(GuiGraphics gfx, int mouseX, int mouseY, float delta) {
        super.render(gfx, mouseX, mouseY, delta);
        int x = left + 12;
        BlockPos hub = be.hubBlockPos();
        String hubName = be.hubName().isBlank()
                ? "Hub " + hub.getX() + ", " + hub.getY() + ", " + hub.getZ() : be.hubName();
        gfx.fill(left + 8, top + 18, left + W - 8, top + 32, 0xFF161A20);
        gfx.drawString(font, "SHOWING A LINE OF", x, top + 21, DIM, false);
        gfx.drawString(font, fit(hubName, W - 140), left + W - 12 - font.width(fit(hubName, W - 140)),
                top + 21, AMBER, false);

        List<CommandHubMonitorBlockEntity.Choice> all = be.choices();
        if (all.isEmpty()) {
            gfx.drawString(font, "The hub has nothing linked yet.", x, top + ROW_TOP + 4, GRAY, false);
            gfx.drawString(font, "Link counters and monitors to it first,", x, top + ROW_TOP + 18, GRAY, false);
            gfx.drawString(font, "with the Monitor Wand.", x, top + ROW_TOP + 30, GRAY, false);
            return;
        }

        page = Math.min(page, maxPage());
        int start = page * ROWS_PER_PAGE;
        for (int i = start; i < Math.min(all.size(), start + ROWS_PER_PAGE); i++) {
            CommandHubMonitorBlockEntity.Choice choice = all.get(i);
            int slot = i - start;
            int y = top + ROW_TOP + slot * ROW_H;
            boolean showing = be.isShowing(choice);
            BlockPos p = BlockPos.of(choice.pos());
            String kind = CommandHubBlockEntity.kindOf(choice.type());
            String name = choice.label().isBlank() ? "(unnamed " + kind + ")" : choice.label();
            gfx.drawString(font, "●", x, y, choice.alarmed() ? RED : GREEN, false);
            gfx.drawString(font, fit(name, W - 110), x + 12, y, showing ? AMBER : 0xFFE8D8B8, false);
            gfx.drawString(font, fit(kind + " · " + p.getX() + ", " + p.getY() + ", " + p.getZ(), W - 110),
                    x + 12, y + 9, GRAY, false);
        }
        if (maxPage() > 0) {
            gfx.drawString(font, (page + 1) + " / " + (maxPage() + 1), left + 62, top + panelH - 19, GRAY, false);
        }
    }
}

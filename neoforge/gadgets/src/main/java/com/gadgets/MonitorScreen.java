package com.gadgets;

import java.util.List;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Stock Monitor config: the live total and how close it is to the alert line,
 * what is being totalled, and the alert level.
 *
 * <p>The readout carries a bar with the alert level marked on it, so "low" is
 * a picture — the fill sitting left of the line — rather than two numbers to
 * compare. Every band below has a fixed height, so nothing moves as the
 * tracked list grows.
 */
public class MonitorScreen extends GadgetScreen {
    private static final int W = 240;
    private static final int COL = 50;

    private static final int NAME_Y = 20;
    private static final int LIVE_Y = 40;
    private static final int LIVE_H = 46;
    private static final int TRACK_Y = 94;
    private static final int CELL_H = 18;
    private static final int TRACK_ROWS = (StockMonitorBlockEntity.MAX_TRACKED + 1) / 2;
    private static final int HOW_Y = TRACK_Y + TRACK_ROWS * CELL_H + 6;
    private static final int ALERT_Y = HOW_Y + 28;

    private static final int WELL_FACE = 0xFF161A20;
    private static final int TRACK_BG = 0xFF241C14;

    private final StockMonitorBlockEntity be;
    private EditBox nameField;
    private final PanelButton[] alertButtons = new PanelButton[StockMonitorBlockEntity.THRESHOLDS.length];

    public MonitorScreen(StockMonitorBlockEntity be) {
        super(Component.literal("Stock Monitor"), W, ALERT_Y + 48);
        this.be = be;
    }

    @Override
    protected void init() {
        super.init();
        nameField = new EditBox(font, left + COL, top + NAME_Y, 116, 14, Component.literal("Name"));
        nameField.setMaxLength(24);
        nameField.setHint(Component.literal("name this monitor"));
        nameField.setValue(be.getCustomName());
        addRenderableWidget(nameField);
        addRenderableWidget(PanelButton.of(Component.literal("Save"), b ->
                sendText(be.getBlockPos(), "set_name", nameField.getValue()), left + 170, top + NAME_Y, 58, 14));

        // Tag mode has no list to edit, so it gets one button back to item mode.
        if (be.isTagMode()) {
            addRenderableWidget(PanelButton.of(Component.literal("Clear tag"), b -> {
                send(be.getBlockPos(), "monitor_clear", 0);
                rebuildWidgets();
            }, left + W - 70, top + TRACK_Y - 1, 58, 12));
        } else {
            List<Item> tracked = be.getTracked();
            for (int i = 0; i < tracked.size(); i++) {
                String id = BuiltInRegistries.ITEM.getKey(tracked.get(i)).toString();
                addRenderableWidget(PanelButton.of(Component.literal("✕"), b -> {
                    sendText(be.getBlockPos(), "monitor_untrack", id);
                    rebuildWidgets();
                }, cellX(i) + cellW() - 14, cellY(i) + 3, 12, 10));
            }
        }

        for (int i = 0; i < StockMonitorBlockEntity.THRESHOLDS.length; i++) {
            final int value = StockMonitorBlockEntity.THRESHOLDS[i];
            alertButtons[i] = addRenderableWidget(PanelButton.of(Component.literal(String.valueOf(value)),
                    b -> send(be.getBlockPos(), "monitor_threshold", value),
                    left + COL + i * 25, top + ALERT_Y, 23, 14));
        }
    }

    private int cellW() {
        return (W - COL - 12) / 2;
    }

    private int cellX(int i) {
        return left + COL + (i % 2) * cellW();
    }

    private int cellY(int i) {
        return top + TRACK_Y + (i / 2) * CELL_H;
    }

    /** Cell stripes sit under the ✕ buttons, so they are background, not foreground. */
    @Override
    public void renderBackground(GuiGraphics gfx, int mouseX, int mouseY, float delta) {
        super.renderBackground(gfx, mouseX, mouseY, delta);
        if (!be.isTagMode()) {
            for (int i = 0; i < be.getTracked().size(); i++) {
                if ((i / 2) % 2 == 0) {
                    gfx.fill(cellX(i) - 1, cellY(i), cellX(i) + cellW() - 1, cellY(i) + CELL_H, 0xFF1B2028);
                }
            }
        }
    }

    @Override
    public void render(GuiGraphics gfx, int mouseX, int mouseY, float delta) {
        for (int i = 0; i < alertButtons.length; i++) {
            alertButtons[i].selected(be.getThreshold() == StockMonitorBlockEntity.THRESHOLDS[i]);
        }
        super.render(gfx, mouseX, mouseY, delta);
        int x = left + 12;
        int right = left + W - 12;
        label(gfx, "NAME", NAME_Y + 3);

        // --- live: the total, its state, and a bar with the alert line on it.
        panel(gfx, left + 8, top + LIVE_Y, left + W - 8, top + LIVE_Y + LIVE_H, WELL_FACE);
        boolean present = be.hasContainer();
        boolean low = be.isLow();
        int tone = !present ? RED : low ? RED : GREEN;
        String value = present ? ItemCounterBlockEntity.fmt(be.getCount()) : "?";
        gfx.pose().pushPose();
        gfx.pose().translate(x, top + LIVE_Y + 6, 0);
        gfx.pose().scale(2F, 2F, 1F);
        gfx.drawString(font, value, 0, 0, tone, false);
        gfx.pose().popPose();
        gfx.drawString(font, present ? "in stock" : "no inventory in front", x + font.width(value) * 2 + 4,
                top + LIVE_Y + 14, present ? AMBER : RED, false);
        String state = !present ? "" : low ? "● LOW" : "● OK";
        gfx.drawString(font, state, right - font.width(state), top + LIVE_Y + 6, tone, false);

        if (present) {
            int barX = x;
            int barW = W - 24;
            int barY = top + LIVE_Y + 26;
            long threshold = Math.max(1, be.getThreshold());
            // Scaled so the alert line sits a quarter of the way in at worst:
            // the region that matters is always wide enough to see.
            long scale = Math.max(threshold * 4, be.getCount());
            gfx.fill(barX, barY, barX + barW, barY + 6, TRACK_BG);
            int filled = (int) (barW * Math.min(be.getCount(), scale) / scale);
            if (filled > 0) {
                gfx.fill(barX, barY, barX + filled, barY + 6, tone);
                gfx.fill(barX, barY, barX + filled, barY + 1, low ? 0xFFFF8A8A : 0xFFAEF2AE);
            }
            int mark = barX + (int) (barW * threshold / scale);
            gfx.fill(mark, barY - 2, mark + 1, barY + 8, 0xFFFFFFFF);
            String detail = be.getDistinctTypes() + (be.getDistinctTypes() == 1 ? " item type" : " item types")
                    + " · alert below " + be.getThreshold();
            gfx.drawString(font, fit(detail, barW), x, top + LIVE_Y + 35, GRAY, false);
        }

        // --- what is being totalled.
        label(gfx, "TRACK", TRACK_Y + 5);
        int cx = left + COL;
        if (be.isTagMode()) {
            gfx.drawString(font, fit("#" + StockMonitorBlockEntity.shortTag(be.getTagId()), W - COL - 80),
                    cx, top + TRACK_Y + 1, AMBER, false);
            gfx.drawString(font, "every item in this tag", cx, top + TRACK_Y + 13, GRAY, false);
        } else {
            List<Item> tracked = be.getTracked();
            if (tracked.isEmpty()) {
                gfx.drawString(font, "everything in the inventory", cx, top + TRACK_Y + 5, AMBER, false);
            }
            for (int i = 0; i < tracked.size(); i++) {
                int cellX = cellX(i);
                int cellY = cellY(i);
                gfx.renderItem(new ItemStack(tracked.get(i)), cellX, cellY + 1);
                gfx.drawString(font, fit(tracked.get(i).getDescription().getString(), cellW() - 36),
                        cellX + 18, cellY + 5, AMBER, false);
            }
        }

        label(gfx, "HOW", HOW_Y);
        gfx.drawString(font, fit("Click with an item: add or remove it", W - COL - 12), cx, top + HOW_Y, GRAY, false);
        gfx.drawString(font, fit("Sneak-click: track its tag instead", W - COL - 12), cx, top + HOW_Y + 11, GRAY, false);

        label(gfx, "ALERT", ALERT_Y + 3);
        gfx.drawString(font, fit("Emits redstone while low", W - COL - 12),
                cx, top + ALERT_Y + 20, GRAY, false);
        gfx.drawString(font, fit("Wand: link it to a Command Hub", W - COL - 12),
                cx, top + ALERT_Y + 31, GRAY, false);
    }

    private void label(GuiGraphics gfx, String text, int y) {
        gfx.drawString(font, text, left + 12, top + y, DIM, false);
    }
}

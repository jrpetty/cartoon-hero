package com.gadgets;

import java.util.List;
import java.util.Map;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Item Counter dashboard: the live rate first and largest, then what is being
 * counted and how, then the knobs.
 *
 * <p>Every row below the readout is a short caps label in a fixed left column
 * with its controls in one column to the right, so the screen scans top to
 * bottom like an instrument panel instead of reading like a paragraph. The
 * current choice in each row is lit rather than greyed out — a greyed button
 * reads as "unavailable", which is the opposite of "this is your setting".
 */
public class CounterScreen extends GadgetScreen {
    private static final int W = 240;
    private static final int COL = 54;

    private static final int NAME_Y = 20;
    private static final int LIVE_Y = 40;
    private static final int LIVE_H = 42;
    private static final int STATUS_Y = 88;
    private static final int COUNT_Y = 102;
    private static final int FILTER_Y = 124;
    private static final int TOP_Y = 168;
    private static final int TOP_ROWS = 3;
    private static final int TOP_ROW_H = 18;
    private static final int PULSE_Y = 230;
    private static final int FACE_Y = 248;
    private static final int RESET_Y = 270;

    /**
     * Filtered items listed before the rest are summarised. The section is a
     * fixed height so nothing below it can move as the list grows.
     */
    private static final int FILTER_ROWS = 3;

    private static final int WELL_FACE = 0xFF161A20;

    private final ItemCounterBlockEntity be;
    private EditBox nameField;
    /** Option rows, re-lit every frame from the block so a click shows as soon
     *  as the server confirms it rather than when the screen is next rebuilt. */
    private final PanelButton[] countButtons = new PanelButton[ItemCounterBlockEntity.COUNT_LABELS.length];
    private final PanelButton[] pulseButtons = new PanelButton[ItemCounterBlockEntity.THRESHOLDS.length];
    private final PanelButton[] faceButtons = new PanelButton[ItemCounterBlockEntity.MODE_LABELS.length];
    /** The name last pushed into the box, so a server update can refresh it
     *  without stamping over what the player is part-way through typing. */
    private String shownName = "";

    public CounterScreen(ItemCounterBlockEntity be) {
        super(Component.literal("Item Counter"), W, RESET_Y + 28);
        this.be = be;
    }

    @Override
    protected void init() {
        super.init();
        shownName = be.getCustomName();
        nameField = new EditBox(font, left + COL, top + NAME_Y, 112, 14, Component.literal("Name"));
        nameField.setMaxLength(24);
        nameField.setHint(Component.literal("name this counter"));
        nameField.setValue(shownName);
        addRenderableWidget(nameField);
        addRenderableWidget(PanelButton.of(Component.literal("Save"), b ->
                sendText(be.getBlockPos(), "set_name", nameField.getValue()), left + 170, top + NAME_Y, 58, 14));

        // Which direction of movement counts.
        for (int i = 0; i < ItemCounterBlockEntity.COUNT_LABELS.length; i++) {
            final int mode = i;
            countButtons[i] = addRenderableWidget(PanelButton.of(Component.literal(ItemCounterBlockEntity.COUNT_LABELS[i]),
                    b -> send(be.getBlockPos(), "counter_direction", mode),
                    left + COL + i * 58, top + COUNT_Y, 54, 14));
        }

        // One remove control per filtered item, plus a reset to "everything".
        List<Item> filter = be.getFilter();
        for (int i = 0; i < shownFilterRows(filter.size()); i++) {
            String id = BuiltInRegistries.ITEM.getKey(filter.get(i)).toString();
            addRenderableWidget(PanelButton.of(Component.literal("✕"), b -> {
                sendText(be.getBlockPos(), "counter_unfilter", id);
                rebuildWidgets();
            }, left + W - 24, top + FILTER_Y + 12 + i * 11, 12, 10));
        }
        if (!filter.isEmpty()) {
            addRenderableWidget(PanelButton.of(Component.literal("Count all"), b -> {
                send(be.getBlockPos(), "counter_unfilter_all", 0);
                rebuildWidgets();
            }, left + W - 70, top + FILTER_Y - 2, 58, 12));
        }

        for (int i = 0; i < ItemCounterBlockEntity.THRESHOLDS.length; i++) {
            final int value = ItemCounterBlockEntity.THRESHOLDS[i];
            pulseButtons[i] = addRenderableWidget(PanelButton.of(Component.literal(String.valueOf(value)),
                    b -> send(be.getBlockPos(), "counter_threshold", value),
                    left + COL + i * 29, top + PULSE_Y, 26, 14));
        }
        for (int i = 0; i < ItemCounterBlockEntity.MODE_LABELS.length; i++) {
            final int idx = i;
            faceButtons[i] = addRenderableWidget(PanelButton.of(Component.literal(ItemCounterBlockEntity.MODE_LABELS[i]),
                    b -> send(be.getBlockPos(), "counter_mode", idx),
                    left + COL - 6 + i * 36, top + FACE_Y, 34, 14));
        }
        addRenderableWidget(PanelButton.of(Component.literal("Reset statistics"), b ->
                send(be.getBlockPos(), "counter_reset", 0), left + 12, top + RESET_Y, W - 24, 16));
    }

    @Override
    public void render(GuiGraphics gfx, int mouseX, int mouseY, float delta) {
        // The name arrives from the server after the screen opens, so refresh
        // the box when it changes — unless the player is editing it themselves.
        String current = be.getCustomName();
        if (!current.equals(shownName) && !nameField.isFocused()) {
            shownName = current;
            nameField.setValue(current);
        }

        for (int i = 0; i < countButtons.length; i++) {
            countButtons[i].selected(be.getCountMode() == i);
        }
        for (int i = 0; i < pulseButtons.length; i++) {
            pulseButtons[i].selected(be.getThreshold() == ItemCounterBlockEntity.THRESHOLDS[i]);
        }
        for (int i = 0; i < faceButtons.length; i++) {
            faceButtons[i].selected(be.getDisplayMode() == i);
        }

        super.render(gfx, mouseX, mouseY, delta);
        int x = left + 12;
        int cx = left + COL;
        int right = left + W - 12;
        label(gfx, "NAME", NAME_Y + 3);

        // --- the live readout: the number worth reading first, and the rest of the story beside it.
        panel(gfx, left + 8, top + LIVE_Y, left + W - 8, top + LIVE_Y + LIVE_H, WELL_FACE);
        boolean stalled = be.isStalled();
        int tone = stalled ? RED : AMBER;
        String rate = ItemCounterBlockEntity.fmt(be.getRateMin());
        gfx.pose().pushPose();
        gfx.pose().translate(x, top + LIVE_Y + 6, 0);
        gfx.pose().scale(2F, 2F, 1F);
        gfx.drawString(font, rate, 0, 0, tone, false);
        gfx.pose().popPose();
        gfx.drawString(font, "/min", x + font.width(rate) * 2 + 3, top + LIVE_Y + 14, tone, false);

        String hour = ItemCounterBlockEntity.fmt(be.getRateHour()) + " /hour";
        gfx.drawString(font, hour, right - font.width(hour), top + LIVE_Y + 6, AMBER, false);
        String pulse = stalled ? "STALLED" : "pulse " + be.getCount() + " / " + be.getThreshold();
        gfx.drawString(font, pulse, right - font.width(pulse), top + LIVE_Y + 17, stalled ? RED : DIM, false);
        String total = ItemCounterBlockEntity.fmt(be.getTotal()) + " counted in "
                + ItemCounterBlockEntity.duration(be.getUptimeTicks());
        gfx.drawString(font, fit(total, W - 24), x, top + LIVE_Y + 30, GRAY, false);

        // --- what the counter is actually looking at, with a lamp for "working".
        String where;
        int lamp;
        if (be.isWatchingContainer()) {
            where = "Watching the inventory ahead · " + be.getCountLabel();
            lamp = GREEN;
        } else if (be.isBlocked()) {
            where = "Solid block ahead · nothing can pass";
            lamp = RED;
        } else {
            where = "Open air ahead · counting items falling past";
            lamp = AMBER;
        }
        gfx.drawString(font, "●", x, top + STATUS_Y, lamp, false);
        gfx.drawString(font, fit(where, W - 36), x + 10, top + STATUS_Y, GRAY, false);

        label(gfx, "COUNT", COUNT_Y + 3);

        // --- filter: everything, or the short list the player clicked in.
        label(gfx, "FILTER", FILTER_Y);
        List<Item> filter = be.getFilter();
        if (filter.isEmpty()) {
            gfx.drawString(font, "everything", cx, top + FILTER_Y, AMBER, false);
            gfx.drawString(font, fit("Click with an item to count only it", W - COL - 12),
                    cx, top + FILTER_Y + 12, GRAY, false);
        } else {
            gfx.drawString(font, fit(be.describeFilter(), W - COL - 76), cx, top + FILTER_Y, AMBER, false);
            int shown = shownFilterRows(filter.size());
            for (int i = 0; i < shown; i++) {
                gfx.drawString(font, fit("· " + filter.get(i).getDescription().getString(), W - COL - 30),
                        cx, top + FILTER_Y + 13 + i * 11, GRAY, false);
            }
            if (filter.size() > shown) {
                gfx.drawString(font, "· +" + (filter.size() - shown) + " more",
                        cx, top + FILTER_Y + 13 + shown * 11, DIM, false);
            }
        }

        // --- top items, drawn as the items themselves.
        label(gfx, "TOP", TOP_Y + 4);
        List<Map.Entry<String, Long>> topItems = be.topItems(TOP_ROWS);
        if (topItems.isEmpty()) {
            gfx.drawString(font, "nothing counted yet", cx, top + TOP_Y + 4, GRAY, false);
        }
        for (int i = 0; i < topItems.size(); i++) {
            Map.Entry<String, Long> e = topItems.get(i);
            int y = top + TOP_Y + i * TOP_ROW_H;
            if (i % 2 == 0) {
                gfx.fill(cx - 2, y - 1, right + 2, y + 17, 0xFF1B2028);
            }
            ResourceLocation id = ResourceLocation.tryParse(e.getKey());
            Item item = id == null ? null : BuiltInRegistries.ITEM.getOptional(id).orElse(null);
            if (item != null) {
                gfx.renderItem(new ItemStack(item), cx, y);
            }
            String count = "× " + ItemCounterBlockEntity.fmt(e.getValue());
            gfx.drawString(font, fit(ItemCounterBlockEntity.displayName(e.getKey()), W - COL - 30 - font.width(count)),
                    cx + 20, y + 5, AMBER, false);
            gfx.drawString(font, count, right - font.width(count), y + 5, GRAY, false);
        }

        label(gfx, "PULSE", PULSE_Y + 3);
        label(gfx, "FACE", FACE_Y + 3);
    }

    private void label(GuiGraphics gfx, String text, int y) {
        gfx.drawString(font, text, left + 12, top + y, DIM, false);
    }

    /**
     * How many filtered items get their own row. When the list overflows, the
     * "+N more" line takes the last row instead of being drawn after it.
     */
    private static int shownFilterRows(int size) {
        return size <= FILTER_ROWS ? size : FILTER_ROWS - 1;
    }
}

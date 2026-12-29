package com.gadgets;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * The Enhancement Bench screen, in the same machined console as every other
 * gadget: inset slots with the hook's slot ringed in amber, and a recessed
 * readout describing whatever the grid is currently set up to do.
 *
 * <p>It can't extend {@link GadgetScreen} — a container screen has its own
 * base class — so it borrows that class's chrome and slot painting instead.
 */
public class EnhancementScreen extends AbstractContainerScreen<EnhancementMenu> {
    private static final int AMBER = 0xFFFFC864;
    private static final int DIM = 0xFFC08840;
    private static final int GRAY = 0xFF8E96A4;
    private static final int GREEN = 0xFF7CE87C;
    private static final int RED = 0xFFFF5555;
    private static final int READOUT_TOP = 78;
    private static final int LINE = 10;
    private static final int MAX_LINES = 2;

    private Button enhanceButton;

    public EnhancementScreen(EnhancementMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = 176;
        // Tall enough for the worst-case status block: a two-line preview title,
        // a two-line detail line and the condition row, all clear of the
        // inventory label below them.
        this.imageHeight = 224;
        this.inventoryLabelY = this.imageHeight - 94;
    }

    @Override
    protected void init() {
        super.init();
        enhanceButton = PanelButton.of(Component.literal("Enhance"), b -> {
            Minecraft client = Minecraft.getInstance();
            if (client.gameMode != null) {
                client.gameMode.handleInventoryButtonClick(menu.containerId, EnhancementMenu.BUTTON_ENHANCE);
            }
        }, leftPos + 96, topPos + 38, 68, 20);
        addRenderableWidget(enhanceButton);
    }

    @Override
    protected void renderBg(GuiGraphics gfx, float delta, int mouseX, int mouseY) {
        GadgetScreen.chrome(gfx, leftPos, topPos, imageWidth, imageHeight);
        GadgetScreen.panel(gfx, leftPos + 6, topPos + READOUT_TOP, leftPos + imageWidth - 6,
                topPos + inventoryLabelY - 4, 0xFF161A20);
        for (int i = 0; i < menu.slots.size(); i++) {
            var slot = menu.slots.get(i);
            GadgetScreen.slot(gfx, leftPos + slot.x, topPos + slot.y, i == EnhancementMenu.HOOK_SLOT);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics gfx, int mouseX, int mouseY) {
        gfx.drawString(font, title, (imageWidth - font.width(title)) / 2, 3, AMBER, false);
        gfx.drawString(font, "INVENTORY", 8, inventoryLabelY, DIM, false);

        // One cursor down the panel so nothing can land on top of anything else,
        // however long the wrapped strings turn out to be.
        EnhancementMenu.Preview preview = menu.preview();
        int y = READOUT_TOP + 5;
        y = drawWrapped(gfx, preview.title(), y, preview.ready() ? GREEN : GRAY);
        if (!preview.detail().isEmpty()) {
            y = drawWrapped(gfx, preview.detail(), y, GRAY);
        }

        ItemStack hook = menu.slots.get(EnhancementMenu.HOOK_SLOT).getItem();
        if (!hook.isEmpty()) {
            int left = GrappleUpgrades.usesLeft(hook);
            gfx.drawString(font, "Condition " + left + "/" + GrappleUpgrades.MAX_USES
                            + " · " + GrappleUpgrades.installed(hook).size() + "/5 upgrades", 8, y,
                    left <= 10 ? RED : DIM, false);
        }
    }

    /** Draws {@code text} wrapped to the panel, capped at two lines, and
     *  returns the y the next row should use. */
    private int drawWrapped(GuiGraphics gfx, String text, int y, int colour) {
        List<FormattedCharSequence> lines = font.split(Component.literal(text), imageWidth - 16);
        for (int i = 0; i < Math.min(lines.size(), MAX_LINES); i++) {
            gfx.drawString(font, lines.get(i), 8, y, colour, false);
            y += LINE;
        }
        return y;
    }

    @Override
    public void render(GuiGraphics gfx, int mouseX, int mouseY, float delta) {
        // AbstractContainerScreen#render already draws the hovered-slot tooltip.
        super.render(gfx, mouseX, mouseY, delta);
        if (enhanceButton != null) {
            enhanceButton.active = menu.preview().ready();
        }
    }

}

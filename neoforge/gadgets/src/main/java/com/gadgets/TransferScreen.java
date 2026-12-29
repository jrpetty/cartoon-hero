package com.gadgets;

import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The Item Sender and Receiver share this: a name, which way the block moves
 * items, what it is carrying, what level it has reached and what the next one
 * costs.
 *
 * <p>Two things are drawn rather than written, because both were the actual
 * complaints. The flow strip shows the chest, the block and the portal in the
 * order items pass through them, so which end is which stops being something
 * you have to remember. And the upgrade cost is drawn as the three item icons
 * with what you are carrying against what it takes, so a refused upgrade says
 * which ingredient you are short of before you press anything.
 */
public class TransferScreen extends GadgetScreen {
    private static final int NAME_Y = 18;
    /** The flow strip's box; its caption sits {@value #FLOW_CAPTION} below the top. */
    private static final int FLOW_Y = 40;
    private static final int FLOW_H = 30;
    private static final int FLOW_CAPTION = 34;
    private static final int CODE_Y = 88;
    private static final int LINK_Y = 108;
    private static final int CARGO_Y = 122;
    private static final int LEVEL_Y = 146;
    private static final int PIPS_Y = 160;
    private static final int COST_Y = 176;
    private static final int COST_ROW = 190;
    private static final int BUTTON_Y = 214;

    private static final int SLOT_BG = 0xFF20262E;
    private static final int PORTAL = 0xFF9660DC;

    private final TransferNode node;
    private final boolean sender;
    private EditBox nameField;
    private EditBox codeField;
    private Button upgrade;
    private Button release;
    private String shownName = "";
    /** Ticks left on the "Copied" flash after clicking a receiver's code. */
    private int copied = 0;

    public TransferScreen(TransferNode node, boolean sender) {
        super(Component.literal(sender ? "Item Sender" : "Item Receiver"), 240, BUTTON_Y + 28);
        this.node = node;
        this.sender = sender;
    }

    @Override
    protected void init() {
        super.init();
        shownName = node.getCustomName();
        nameField = new EditBox(font, left + 52, top + NAME_Y, 116, 14, Component.literal("Name"));
        nameField.setMaxLength(24);
        nameField.setHint(Component.literal(sender ? "name this sender" : "name this receiver"));
        nameField.setValue(shownName);
        addRenderableWidget(nameField);
        addRenderableWidget(PanelButton.of(Component.literal("Save"), b ->
                        sendText(node.getBlockPos(), "set_name", nameField.getValue()), left + 172, top + NAME_Y, 56, 14));

        if (sender) {
            // Eight digits, typed off the face of the receiver you want.
            codeField = new EditBox(font, left + 52, top + CODE_Y, 116, 14, Component.literal("Code"));
            codeField.setMaxLength(TransferNode.CODE_LENGTH);
            codeField.setFilter(t -> t.chars().allMatch(Character::isDigit));
            codeField.setHint(Component.literal("00000000"));
            codeField.setValue(node.getChannel());
            addRenderableWidget(codeField);
            addRenderableWidget(PanelButton.of(Component.literal("Link"), b ->
                            sendText(node.getBlockPos(), "transfer_code", codeField.getValue()), left + 172, top + CODE_Y, 56, 14));
        } else {
            release = addRenderableWidget(PanelButton.of(Component.literal("Release"), b -> {
                        send(node.getBlockPos(), "transfer_release", 0);
                        rebuildWidgets();
                    }, left + 172, top + CODE_Y + 2, 56, 14));
        }

        boolean maxed = node.getTier() >= TransferNode.MAX_TIER;
        upgrade = addRenderableWidget(PanelButton.of(
                        Component.literal(maxed
                                ? "Fully upgraded"
                                : "Upgrade to level " + (node.getTier() + 1)),
                        b -> {
                            send(node.getBlockPos(), "transfer_upgrade", 0);
                            rebuildWidgets();
                        }, left + 12, top + BUTTON_Y, 216, 18));
    }

    @Override
    public void render(GuiGraphics gfx, int mouseX, int mouseY, float delta) {
        // Follow the block, including when it goes to no code at all: a field
        // still showing eight digits after the link was dropped is the screen
        // telling you that you are paired when you are not.
        if (codeField != null && !codeField.isFocused()
                && (node.getChannel().isEmpty() || TransferNode.isCode(node.getChannel()))
                && !codeField.getValue().equals(node.getChannel())) {
            codeField.setValue(node.getChannel());
        }
        String current = node.getCustomName();
        if (!current.equals(shownName) && !nameField.isFocused()) {
            shownName = current;
            nameField.setValue(current);
        }

        // Re-checked every frame: dropping the pearls into a chest while the
        // screen is open should grey the button out, not fail on the press.
        if (upgrade != null) {
            upgrade.active = node.getTier() < TransferNode.MAX_TIER && affordable();
        }
        if (release != null) {
            release.active = node.linkState() == TransferNode.LINK_PAIRED;
        }

        super.render(gfx, mouseX, mouseY, delta);
        int x = left + 12;
        gfx.drawString(font, "Name", x, top + NAME_Y + 4, DIM, false);

        flowStrip(gfx, x);

        code(gfx, x, mouseX, mouseY);
        cargo(gfx, x);
        level(gfx, x);
        cost(gfx, x, mouseX, mouseY);

        // Last, so it sits over everything it explains.
        if (overCode(mouseX, mouseY)) {
            gfx.renderComponentTooltip(font, List.<Component>of(
                    Component.literal("Pairing code").withStyle(ChatFormatting.GOLD),
                    Component.literal("Type it into a sender to pair with this receiver")
                            .withStyle(ChatFormatting.GRAY),
                    Component.literal(copied > 0 ? "Copied" : "Click to copy")
                            .withStyle(copied > 0 ? ChatFormatting.GREEN : ChatFormatting.DARK_GRAY)
            ), mouseX, mouseY);
        }
    }

    /** The box the receiver's code is drawn in — twice normal size, so twice as wide. */
    private boolean overCode(double mouseX, double mouseY) {
        if (sender || !TransferNode.isCode(node.getChannel())) {
            return false;
        }
        int x0 = left + 12 + 40;
        int w = font.width(TransferNode.pretty(node.getChannel())) * 2;
        return mouseX >= x0 - 2 && mouseX < x0 + w + 2
                && mouseY >= top + CODE_Y - 1 && mouseY < top + CODE_Y + 17;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && overCode(mouseX, mouseY) && minecraft != null) {
            // Eight digits carried by eye from one block to another is exactly
            // where a transcription slip lands, and a wrong code looks the same
            // as an unbuilt one.
            minecraft.keyboardHandler.setClipboard(node.getChannel());
            copied = 40;
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public void tick() {
        if (copied > 0) {
            copied--;
        }
    }

    /**
     * Chest → block → portal, in the order an item actually passes through
     * them, mirrored for a receiver. The arrow between the chest and the block
     * is the whole point: it is the only thing in the game that says which end
     * of these cubes the items use.
     */
    private void flowStrip(GuiGraphics gfx, int x) {
        int y = top + FLOW_Y;
        gfx.fill(x, y, left + panelW - 12, y + FLOW_H, SLOT_BG);
        gfx.renderOutline(x, y, panelW - 24, FLOW_H, FRAME);

        // Each end drawn as the thing itself — the chest, the portal — with its
        // label, and a lit arrow running between them in the direction items go.
        ItemStack chest = new ItemStack(Items.CHEST);
        ItemStack portal = new ItemStack(Items.ENDER_EYE);
        String a = sender ? "CHEST ABOVE" : "PORTAL";
        String b = sender ? "PORTAL" : "CHEST BELOW";
        int right = left + panelW - 12;
        gfx.renderItem(sender ? chest : portal, x + 6, y + 7);
        gfx.drawString(font, a, x + 25, y + 11, sender ? AMBER : PORTAL, false);
        int bw = font.width(b);
        gfx.renderItem(sender ? portal : chest, right - 22, y + 7);
        gfx.drawString(font, b, right - 26 - bw, y + 11, sender ? PORTAL : AMBER, false);

        int from = x + 25 + font.width(a) + 6;
        int to = right - 26 - bw - 8;
        for (int dx = from; dx < to - 4; dx += 4) {
            gfx.fill(dx, y + 14, dx + 2, y + 15, AMBER);
        }
        gfx.drawString(font, "▶", to - 4, y + 11, AMBER, false);

        gfx.drawString(font, fit(sender
                        ? "Pulls items one at a time from above"
                        : "Drops arrivals into the inventory below", panelW - 24),
                x, y + FLOW_CAPTION, GRAY, false);
    }

    /**
     * The pairing. A receiver mints a code and shows it large, because the
     * whole point is that you read it off one block and type it into another;
     * a sender gets the field you type it into.
     */
    private void code(GuiGraphics gfx, int x, int mouseX, int mouseY) {
        gfx.drawString(font, "Code", x, top + CODE_Y + 4, DIM, false);
        if (!sender) {
            gfx.pose().pushPose();
            gfx.pose().translate((float) (x + 40), (float) (top + CODE_Y), 0.0F);
            gfx.pose().scale(2.0F, 2.0F, 1.0F);
            gfx.drawString(font, TransferNode.pretty(node.getChannel()), 0, 0,
                    copied > 0 ? GREEN : overCode(mouseX, mouseY) ? 0xFFFFE0A0 : AMBER, false);
            gfx.pose().popPose();
        }

        int state = node.linkState();
        int colour = switch (state) {
            case TransferNode.LINK_PAIRED -> GREEN;
            case TransferNode.LINK_TAKEN -> RED;
            case TransferNode.LINK_SEARCHING -> DIM;
            default -> GRAY;
        };
        gfx.drawString(font, node.linkLine(), x, top + LINK_Y, colour, false);
    }

    /** What the block is carrying, drawn as the item itself. */
    private void cargo(GuiGraphics gfx, int x) {
        ItemStack stack = node.flowing();
        gfx.fill(x, top + CARGO_Y, x + 18, top + CARGO_Y + 18, SLOT_BG);
        gfx.renderOutline(x, top + CARGO_Y, 18, 18, FRAME);
        if (!stack.isEmpty()) {
            gfx.renderItem(stack, x + 1, top + CARGO_Y + 1);
        }
        gfx.drawString(font, sender ? "Next through the portal" : "Last through the portal",
                x + 24, top + CARGO_Y + 1, DIM, false);
        gfx.drawString(font, stack.isEmpty()
                        ? (sender ? "nothing to send" : "nothing yet")
                        : stack.getHoverName().getString(),
                x + 24, top + CARGO_Y + 11, stack.isEmpty() ? GRAY : AMBER, false);
    }

    /** The level, its rate, and a chevron per level so progress reads at a glance. */
    private void level(GuiGraphics gfx, int x) {
        int tier = node.getTier();
        gfx.drawString(font, "LEVEL " + tier + " / " + TransferNode.MAX_TIER,
                x, top + LEVEL_Y, AMBER, false);
        String rate = TransferNode.ratePerMinute(tier) + " items/min";
        gfx.drawString(font, rate, left + panelW - 12 - font.width(rate), top + LEVEL_Y, GREEN, false);

        int gap = 3;
        int pip = (panelW - 24 - gap * (TransferNode.MAX_TIER - 1)) / TransferNode.MAX_TIER;
        for (int i = 1; i <= TransferNode.MAX_TIER; i++) {
            int px = x + (i - 1) * (pip + gap);
            gfx.fill(px, top + PIPS_Y, px + pip, top + PIPS_Y + 8, i <= tier ? AMBER : FRAME);
            // A lit pip gets a darker underline, so the lit run reads as a bar
            // rather than as a row of identical blocks.
            if (i <= tier) {
                gfx.fill(px, top + PIPS_Y + 6, px + pip, top + PIPS_Y + 8, DIM);
            }
        }
    }

    /** The upgrade price, as icons with carried-against-needed under each. */
    private void cost(GuiGraphics gfx, int x, int mouseX, int mouseY) {
        if (node.getTier() >= TransferNode.MAX_TIER) {
            gfx.drawString(font, "This end is as fast as it goes.", x, top + COST_Y, GREEN, false);
            gfx.drawString(font, "A link still runs at its slower end.", x, top + COST_ROW, GRAY, false);
            return;
        }
        gfx.drawString(font, "Next level costs", x, top + COST_Y, DIM, false);

        Item[] items = {Items.IRON_BLOCK, Items.ENDER_PEARL, Items.HOPPER};
        int[] needs = {TransferNode.UPGRADE_IRON_BLOCKS, TransferNode.UPGRADE_ENDER_PEARLS,
                TransferNode.UPGRADE_HOPPERS};
        for (int i = 0; i < items.length; i++) {
            int ix = x + i * 74;
            int iy = top + COST_ROW;
            gfx.fill(ix, iy, ix + 18, iy + 18, SLOT_BG);
            gfx.renderOutline(ix, iy, 18, 18, FRAME);
            ItemStack icon = new ItemStack(items[i]);
            gfx.renderItem(icon, ix + 1, iy + 1);
            int have = carried(items[i]);
            boolean enough = have >= needs[i];
            gfx.drawString(font, have + " / " + needs[i], ix + 22, iy + 5, enough ? GREEN : RED, false);
            if (mouseX >= ix && mouseX < ix + 18 && mouseY >= iy && mouseY < iy + 18) {
                gfx.renderTooltip(font, icon, mouseX, mouseY);
            }
        }
    }

    private boolean affordable() {
        return minecraft != null && minecraft.player != null
                && (minecraft.player.getAbilities().instabuild
                || (carried(Items.IRON_BLOCK) >= TransferNode.UPGRADE_IRON_BLOCKS
                && carried(Items.ENDER_PEARL) >= TransferNode.UPGRADE_ENDER_PEARLS
                && carried(Items.HOPPER) >= TransferNode.UPGRADE_HOPPERS));
    }

    private int carried(Item item) {
        if (minecraft == null || minecraft.player == null) {
            return 0;
        }
        int found = 0;
        var inv = minecraft.player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack stack = inv.getItem(i);
            if (stack.is(item)) {
                found += stack.getCount();
            }
        }
        return found;
    }
}

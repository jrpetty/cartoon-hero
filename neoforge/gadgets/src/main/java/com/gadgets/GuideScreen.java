package com.gadgets;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.ShapedRecipe;

/**
 * The Field Guide: an index of every gadget on the left, its page on the right.
 *
 * <p>A page is the gadget's icon and name, one line on what it is <em>for</em>,
 * its how-to lines (the same lines its tooltip shows, so the two never drift),
 * and its crafting grid. The grid is read from the live recipe manager, so a
 * datapack that changes a recipe changes the guide too; ingredients that accept
 * several items (a tag) cycle through them once a second.
 */
public class GuideScreen extends GadgetScreen {
    private static final int W = 330;
    private static final int H = 236;
    private static final int LIST_W = 110;
    private static final int ROW = 18;
    private static final int LIST_TOP = 20;
    private static final int VISIBLE = 11;

    private static final int LIST_BG = 0xFF12161C;
    private static final int ROW_ALT = 0xFF171C23;
    private static final int ROW_HOT = 0xFF232A35;
    private static final int ROW_ON = 0xFF3A2C12;

    /** One page: which item, a section heading, what it's for, and the tooltip lines to reuse. */
    private record Entry(String id, String section, String purpose, int tips) {
    }

    private static final List<Entry> ENTRIES = List.of(
            new Entry("command_hub", "MONITORING", "The heart of a base: one live board for every gadget you link to it, with a redstone alarm and a hologram above it.", 5),
            new Entry("monitor_wand", "MONITORING", "Links gadgets to a Command Hub. Click the hub, then each gadget.", 2),
            new Entry("item_counter", "MONITORING", "Counts what flows into the inventory it faces — per minute, per hour and in total.", 6),
            new Entry("stock_monitor", "MONITORING", "Totals what an inventory holds and raises redstone when it runs low.", 5),
            new Entry("fluid_monitor", "MONITORING", "Reads how full the tank it faces is, from any mod that exposes a tank.", 3),
            new Entry("command_hub_monitor", "MONITORING", "A wall screen that mirrors one line of a hub's board.", 3),
            new Entry("base_tablet", "MONITORING", "Your hub's board in your pocket — linked by the hub's code, locked by your passcode.", 0),
            new Entry("item_sender", "TRANSPORT", "Teleports items from the inventory above it to a paired receiver anywhere in the world.", 3),
            new Entry("item_receiver", "TRANSPORT", "Mints an eight-digit code; the one sender that types it delivers here.", 3),
            new Entry("ender_core", "TRANSPORT", "The crafting heart of the transfer blocks.", 0),
            new Entry("item_magnet", "TRANSPORT", "Pulls dropped items into the inventory below it.", 3),
            new Entry("trash_can", "TRANSPORT", "Voids whatever is piped in — everything, or one item.", 3),
            new Entry("redstone_transmitter", "REDSTONE", "Broadcasts a redstone signal on a wireless channel.", 2),
            new Entry("redstone_receiver", "REDSTONE", "Outputs a wireless channel's signal from its front face.", 2),
            new Entry("redstone_linker", "REDSTONE", "Copies a channel from one wireless block to another.", 2),
            new Entry("player_sensor", "REDSTONE", "Emits redstone as strong as the number of chosen entities in range.", 3),
            new Entry("grappling_hook", "TRAVEL", "Fire, latch on, and reel yourself across gaps.", 0),
            new Entry("enhancement_table", "TRAVEL", "Fuses upgrades into a Grappling Hook, and repairs it.", 2),
            new Entry("rope_arrow", "TRAVEL", "An arrow that hangs climbable rope where it lands.", 2),
            new Entry("light_arrow", "TRAVEL", "An arrow that plants a torch where it lands.", 2),
            new Entry("rope", "TRAVEL", "Climbable like a vine.", 1),
            new Entry("display_pedestal", "BUILDING", "Floats an item above it, spinning or still, at any size.", 5),
            new Entry("drain", "BUILDING", "A walkable grate that fluids fall through, disguisable as any block.", 3)
    );

    private int selected;
    private int scroll;
    private long openedAt;

    public GuideScreen() {
        super(Component.literal("Gadgets Field Guide"), W, H);
    }

    @Override
    protected void init() {
        super.init();
        openedAt = System.currentTimeMillis();
    }

    private int maxScroll() {
        return Math.max(0, ENTRIES.size() - VISIBLE);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double dx, double dy) {
        if (mouseX < left + LIST_W + 8) {
            scroll = Math.max(0, Math.min(maxScroll(), scroll - (int) Math.signum(dy)));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, dx, dy);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int row = rowAt(mouseX, mouseY);
        if (button == 0 && row >= 0) {
            selected = row;
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        // Up/down walk the index, keeping the selection in view.
        if (key == 265 || key == 264) {
            selected = Math.max(0, Math.min(ENTRIES.size() - 1, selected + (key == 264 ? 1 : -1)));
            scroll = Math.max(Math.min(scroll, selected), selected - VISIBLE + 1);
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    private int rowAt(double mouseX, double mouseY) {
        if (mouseX < left + 8 || mouseX >= left + 8 + LIST_W) {
            return -1;
        }
        int slot = (int) Math.floor((mouseY - (top + LIST_TOP)) / ROW);
        if (slot < 0 || slot >= VISIBLE) {
            return -1;
        }
        int row = scroll + slot;
        return row < ENTRIES.size() ? row : -1;
    }

    @Override
    public void render(GuiGraphics gfx, int mouseX, int mouseY, float delta) {
        super.render(gfx, mouseX, mouseY, delta);
        renderIndex(gfx, mouseX, mouseY);
        renderPage(gfx, ENTRIES.get(selected));
    }

    private void renderIndex(GuiGraphics gfx, int mouseX, int mouseY) {
        int x0 = left + 8;
        int y0 = top + LIST_TOP;
        panel(gfx, x0 - 1, y0 - 1, x0 + LIST_W + 1, y0 + VISIBLE * ROW + 1, LIST_BG);
        int hot = rowAt(mouseX, mouseY);
        for (int slot = 0; slot < VISIBLE && scroll + slot < ENTRIES.size(); slot++) {
            int i = scroll + slot;
            Entry e = ENTRIES.get(i);
            int y = y0 + slot * ROW;
            int bg = i == selected ? ROW_ON : i == hot ? ROW_HOT : slot % 2 == 1 ? ROW_ALT : 0;
            if (bg != 0) {
                gfx.fill(x0, y, x0 + LIST_W, y + ROW, bg);
            }
            if (i == selected) {
                gfx.fill(x0, y, x0 + 2, y + ROW, AMBER);
            }
            gfx.renderItem(stack(e.id()), x0 + 3, y + 1);
            gfx.drawString(font, fit(name(e.id()), LIST_W - 26), x0 + 22, y + 5,
                    i == selected ? AMBER : 0xFFCBD2DC, false);
        }
        // A thin scroll thumb when the index is longer than the window.
        if (maxScroll() > 0) {
            int trackH = VISIBLE * ROW;
            int thumbH = Math.max(12, trackH * VISIBLE / ENTRIES.size());
            int thumbY = y0 + (trackH - thumbH) * scroll / maxScroll();
            gfx.fill(x0 + LIST_W - 2, thumbY, x0 + LIST_W, thumbY + thumbH, DIM);
        }
        gfx.drawString(font, "scroll · ↑↓", x0 + 2, y0 + VISIBLE * ROW + 5, 0xFF5C6472, false);
    }

    private void renderPage(GuiGraphics gfx, Entry e) {
        int px = left + LIST_W + 16;
        int right = left + W - 10;
        int width = right - px;

        gfx.drawString(font, e.section(), px, top + LIST_TOP, DIM, false);
        // The item at double size, its name beside it.
        gfx.pose().pushPose();
        gfx.pose().translate(px, top + LIST_TOP + 11, 0);
        gfx.pose().scale(2F, 2F, 1F);
        gfx.renderItem(stack(e.id()), 0, 0);
        gfx.pose().popPose();
        gfx.drawString(font, fit(name(e.id()), width - 40), px + 38, top + LIST_TOP + 20, AMBER, false);

        int y = top + LIST_TOP + 48;
        for (FormattedCharSequence line : font.split(Component.literal(e.purpose()), width)) {
            gfx.drawString(font, line, px, y, 0xFFE8E0D0, false);
            y += 10;
        }
        y += 4;
        int recipeTop = top + H - 66;
        for (int i = 1; i <= e.tips(); i++) {
            String tip = Component.translatable("tip.gadgets." + e.id() + "." + i).getString();
            List<FormattedCharSequence> lines = font.split(Component.literal(tip), width - 8);
            // Whole tips or none: the recipe owns the bottom of the page, and a
            // tip cut off mid-sentence is worse than one left for the tooltip.
            if (y + lines.size() * 10 > recipeTop - 6) {
                break;
            }
            gfx.drawString(font, "·", px, y, DIM, false);
            for (FormattedCharSequence line : lines) {
                gfx.drawString(font, line, px + 8, y, GRAY, false);
                y += 10;
            }
        }

        renderRecipe(gfx, e.id(), px, recipeTop);
    }

    /** The crafting grid, an arrow, and the result — or a note when there is no recipe to draw. */
    private void renderRecipe(GuiGraphics gfx, String id, int x, int y) {
        gfx.drawString(font, "RECIPE", x, y - 2, DIM, false);
        int gy = y + 9;
        Optional<RecipeHolder<?>> holder = minecraft == null || minecraft.level == null ? Optional.empty()
                : minecraft.level.getRecipeManager().byKey(ResourceLocation.fromNamespaceAndPath(Gadgets.MODID, id));
        if (holder.isEmpty()) {
            gfx.drawString(font, "no crafting recipe", x, gy + 4, GRAY, false);
            return;
        }
        Recipe<?> recipe = holder.get().value();
        int w = recipe instanceof ShapedRecipe shaped ? shaped.getWidth() : 3;
        List<Ingredient> ingredients = new ArrayList<>(recipe.getIngredients());
        long tick = (System.currentTimeMillis() - openedAt) / 1000;
        for (int slot = 0; slot < 9; slot++) {
            int sx = x + (slot % 3) * 18;
            int sy = gy + (slot / 3) * 18;
            slot(gfx, sx, sy, false);
            int col = slot % 3;
            int row = slot / 3;
            int index = col < w ? row * w + col : -1;
            if (index >= 0 && index < ingredients.size()) {
                ItemStack[] options = ingredients.get(index).getItems();
                if (options.length > 0) {
                    gfx.renderFakeItem(options[(int) (tick % options.length)], sx, sy);
                }
            }
        }
        int ax = x + 3 * 18 + 6;
        gfx.drawString(font, "→", ax, gy + 22, AMBER, false);
        int rx = ax + 16;
        ItemStack result = recipe.getResultItem(minecraft.level.registryAccess());
        slot(gfx, rx, gy + 18, true);
        gfx.renderFakeItem(result, rx, gy + 18);
        gfx.renderItemDecorations(font, result, rx, gy + 18);
    }

    private static ItemStack stack(String id) {
        return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(Gadgets.MODID, id)));
    }

    private static String name(String id) {
        return stack(id).getHoverName().getString();
    }
}

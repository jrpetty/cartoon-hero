package com.gadgets;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Entity Sensor config: what is in range right now, how far it looks, and what
 * it looks for.
 *
 * <p>The live count is read straight off the block's redstone strength, so the
 * screen shows exactly what the wire sees — fifteen segments, one per level of
 * signal — rather than a description of how the signal is meant to work.
 */
public class SensorScreen extends GadgetScreen {
    private static final String[] MODE_NAMES = {"Players", "Hostile", "Animals", "All"};
    private static final int W = 240;
    private static final int COL = 52;

    private static final int LIVE_Y = 20;
    private static final int LIVE_H = 38;
    private static final int RADIUS_Y = 66;
    private static final int WATCH_Y = 86;
    private static final int HOW_Y = 122;

    private static final int SEG_OFF = 0xFF22282F;

    private final PlayerSensorBlockEntity be;
    private final PanelButton[] modeButtons = new PanelButton[MODE_NAMES.length];

    public SensorScreen(PlayerSensorBlockEntity be) {
        super(Component.literal("Entity Sensor"), W, HOW_Y + 34);
        this.be = be;
    }

    @Override
    protected void init() {
        super.init();
        addRenderableWidget(PanelButton.of(Component.literal("−"), b ->
                send(be.getBlockPos(), "sensor_radius", be.getRadius() - 2), left + COL, top + RADIUS_Y, 18, 14));
        addRenderableWidget(PanelButton.of(Component.literal("+"), b ->
                send(be.getBlockPos(), "sensor_radius", be.getRadius() + 2), left + COL + 98, top + RADIUS_Y, 18, 14));
        for (int i = 0; i < MODE_NAMES.length; i++) {
            final int idx = i;
            modeButtons[i] = addRenderableWidget(PanelButton.of(Component.literal(MODE_NAMES[i]),
                    b -> send(be.getBlockPos(), "sensor_mode", idx),
                    left + COL - 4 + i * 45, top + WATCH_Y, 44, 14));
        }
    }

    @Override
    public void render(GuiGraphics gfx, int mouseX, int mouseY, float delta) {
        int idx = be.modeIndex();
        for (int i = 0; i < modeButtons.length; i++) {
            modeButtons[i].selected(idx == i);
        }
        super.render(gfx, mouseX, mouseY, delta);
        int x = left + 12;
        int right = left + W - 12;

        // --- live: how many are in range, as the wire sees it.
        BlockState state = be.getBlockState();
        int power = state.hasProperty(PlayerSensorBlock.POWER) ? state.getValue(PlayerSensorBlock.POWER) : 0;
        panel(gfx, left + 8, top + LIVE_Y, left + W - 8, top + LIVE_Y + LIVE_H, 0xFF161A20);
        int tone = power > 0 ? GREEN : GRAY;
        String count = power >= 15 ? "15+" : String.valueOf(power);
        gfx.pose().pushPose();
        gfx.pose().translate(x, top + LIVE_Y + 5, 0);
        gfx.pose().scale(2F, 2F, 1F);
        gfx.drawString(font, count, 0, 0, tone, false);
        gfx.pose().popPose();
        gfx.drawString(font, "in range", x + font.width(count) * 2 + 4, top + LIVE_Y + 13, AMBER, false);
        String signal = "signal " + power;
        gfx.drawString(font, signal, right - font.width(signal), top + LIVE_Y + 5, power > 0 ? GREEN : DIM, false);

        // Fifteen segments: one per level of redstone strength.
        int segW = (W - 24 - 14 * 2) / 15;
        for (int i = 0; i < 15; i++) {
            int sx = x + i * (segW + 2);
            int sy = top + LIVE_Y + 27;
            boolean lit = i < power;
            gfx.fill(sx, sy, sx + segW, sy + 5, lit ? GREEN : SEG_OFF);
            if (lit) {
                gfx.fill(sx, sy, sx + segW, sy + 1, 0xFFAEF2AE);
            }
        }

        label(gfx, "RADIUS", RADIUS_Y + 3);
        String radius = be.getRadius() + " blocks";
        gfx.drawString(font, radius, left + COL + 18 + (80 - font.width(radius)) / 2, top + RADIUS_Y + 3, AMBER, false);

        label(gfx, "WATCH", WATCH_Y + 3);
        if (idx < 0) {
            // A spawn egg picked one mob type; none of the four buttons is lit.
            gfx.drawString(font, fit("only " + be.getTarget(), W - COL - 12), left + COL, top + WATCH_Y + 17, AMBER, false);
        }

        label(gfx, "HOW", HOW_Y);
        gfx.drawString(font, fit("Signal = how many are in range", W - COL - 12),
                left + COL, top + HOW_Y, GRAY, false);
        gfx.drawString(font, fit("Spawn egg on it: one mob only", W - COL - 12),
                left + COL, top + HOW_Y + 11, GRAY, false);
    }

    private void label(GuiGraphics gfx, String text, int y) {
        gfx.drawString(font, text, left + 12, top + y, DIM, false);
    }
}

package com.voxelia.mmo.client;

import net.minecraft.client.gui.GuiGraphics;

/**
 * Shrinks a Voxelia panel to fit when the GUI is too small for it — a 4:3 or 5:4
 * monitor at auto GUI scale is only 320–341 px wide — instead of letting it run off
 * the screen. It scales around the screen centre and maps the mouse back into the
 * panel's own layout space, so every hit-test keeps working unchanged. At normal
 * sizes it does nothing at all.
 */
final class PanelFit {
    private float scale = 1f;
    private float cx;
    private float cy;

    /**
     * Call once the panel's size is known, before drawing it. Returns true if it pushed
     * a scaled pose, which {@link #end} pops.
     */
    boolean begin(GuiGraphics g, int panelW, int panelH, int screenW, int screenH) {
        cx = screenW / 2f;
        cy = screenH / 2f;
        scale = Math.min(1f, Math.min((screenW - 4) / (float) panelW, (screenH - 4) / (float) panelH));
        if (scale >= 1f) {
            scale = 1f;
            return false;
        }
        g.pose().pushPose();
        g.pose().translate(cx, cy, 0);
        g.pose().scale(scale, scale, 1f);
        g.pose().translate(-cx, -cy, 0);
        return true;
    }

    void end(GuiGraphics g, boolean pushed) {
        if (pushed) g.pose().popPose();
    }

    /** A screen-space mouse x mapped into the panel's layout space. */
    double x(double mouseX) {
        return scale >= 1f ? mouseX : cx + (mouseX - cx) / scale;
    }

    /** A screen-space mouse y mapped into the panel's layout space. */
    double y(double mouseY) {
        return scale >= 1f ? mouseY : cy + (mouseY - cy) / scale;
    }
}

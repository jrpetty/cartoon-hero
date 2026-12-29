package com.gadgets;

import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * The hub's board, projected as a hologram above the console.
 *
 * <p>A wall of gadgets is only useful if you can read it from where you are
 * standing, and the console's own glass holds three short lines. This floats a
 * translucent panel over the hub — its name and state, then each linked gadget
 * with a status dot and its reading, alerts first — fed by a faint beam from
 * the console, gently bobbing, a scan line sweeping down it. Everything is lit
 * at full brightness so it reads like an emitted image at night.
 *
 * <p>Drawn entirely from coloured quads and glyphs in the translucent pass: no
 * textures, no shaders, nothing a resource pack or shader mod can break. All
 * quads go first and all text after: the buffer source finishes one render
 * type's builder the moment another is requested, so a quad consumer held
 * across a text draw is a closed builder — and writing to it crashes the game.
 */
final class HubHologram {
    /** Hologram units per block: text is 9 units tall, so rows read at ~1/10 block. */
    private static final float UNITS = 96F;
    private static final float S = 1F / UNITS;
    private static final int W = 150;
    private static final int HEADER = 15;
    private static final int ROW = 11;
    private static final int MAX_ROWS = 6;
    /** Height above the hub's base where the panel's bottom edge floats, in blocks. */
    private static final float LIFT = 1.30F;
    private static final float TILT = 10F;

    private static final int PANEL = 0x9A0A1016;
    private static final int PANEL_EDGE = 0xCC3C6A7A;
    private static final int STRIPE = 0x2E9ADFFF;
    private static final int ACCENT = 0xE6FFC864;
    private static final int ACCENT_ALARM = 0xE6FF5555;
    private static final int BEAM_LOW = 0x40FFC864;
    private static final int BEAM_HIGH = 0x06FFC864;
    private static final int SCAN = 0x229ADFFF;

    private static final int NAME = 0xFFFFE6B0;
    private static final int AMBER = 0xFFFFC864;
    private static final int GREEN = 0xFF7CE87C;
    private static final int RED = 0xFFFF6A6A;
    private static final int GRAY = 0xFF8E96A4;

    private HubHologram() {
    }

    static void render(CommandHubBlockEntity be, Direction front, float time, PoseStack pose,
                       MultiBufferSource buffers, Font font) {
        List<CommandHubBlockEntity.Node> rows = new ArrayList<>(be.getNodes());
        // Alerts first: the reason anyone looks up at the board.
        rows.sort((a, b) -> Boolean.compare(b.alarmed(), a.alarmed()));
        int shown = Math.min(rows.size(), MAX_ROWS);
        int more = rows.size() - shown;
        int height = HEADER + Math.max(1, shown) * ROW + (more > 0 ? ROW : 0) + 5;
        int alarms = be.alarmCount();
        int light = LightTexture.FULL_BRIGHT;

        pose.pushPose();
        float bob = Mth.sin(time / 22F) * 0.025F;
        pose.translate(0.5, LIFT + bob, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-front.toYRot()));
        pose.mulPose(Axis.XP.rotationDegrees(-TILT));
        pose.scale(S, -S, S);
        Matrix4f m = pose.last().pose();
        VertexConsumer quads = buffers.getBuffer(RenderType.textBackground());

        // The beam: a trapezoid from the console's top up to the panel's foot,
        // brightest at the console and fading as it rises.
        float beamFoot = (LIFT + bob - 0.95F) * UNITS;
        quad(quads, m, -6, beamFoot, 6, beamFoot, W / 2F, 0, -W / 2F, 0, BEAM_LOW, BEAM_LOW, BEAM_HIGH, BEAM_HIGH, -0.4F, light);

        // Panel: body, a hairline frame, and the accent bar under the header.
        rect(quads, m, -W / 2F, -height, W / 2F, 0, PANEL, 0F, light);
        frame(quads, m, -W / 2F, -height, W / 2F, 0, PANEL_EDGE, 0.1F, light);
        rect(quads, m, -W / 2F + 1, -height + HEADER - 2, W / 2F - 1, -height + HEADER - 1,
                alarms > 0 ? ACCENT_ALARM : ACCENT, 0.15F, light);
        // A scan line sweeping down the panel every few seconds.
        float sweep = (time % 70F) / 70F * height;
        rect(quads, m, -W / 2F + 1, -height + sweep, W / 2F - 1, -height + Math.min(height, sweep + 3), SCAN, 0.2F, light);
        // Alternate row stripes, still in the quad pass.
        for (int i = 1; i < shown; i += 2) {
            float y = -height + HEADER + 2 + i * ROW;
            rect(quads, m, -W / 2F + 1, y - 1, W / 2F - 1, y + ROW - 1, STRIPE, 0.05F, light);
        }

        // --- text pass: nothing below may touch `quads` again.
        float x0 = -W / 2F + 5;
        float x1 = W / 2F - 5;
        pose.translate(0, 0, 0.6F);
        m = pose.last().pose();

        String name = fit(font, be.hubName(), W - 70);
        text(font, m, buffers, name, x0, -height + 3, NAME, light);
        String state = alarms == 0 ? "● ALL CLEAR" : "● " + alarms + (alarms == 1 ? " ALERT" : " ALERTS");
        text(font, m, buffers, state, x1 - font.width(state), -height + 3, alarms == 0 ? GREEN : RED, light);

        if (rows.isEmpty()) {
            text(font, m, buffers, "nothing linked yet", x0, -height + HEADER + 2, GRAY, light);
        }
        for (int i = 0; i < shown; i++) {
            CommandHubBlockEntity.Node n = rows.get(i);
            float y = -height + HEADER + 2 + i * ROW;
            String reading = reading(n);
            int readingColour = !n.online ? GRAY : n.alarmed() ? RED
                    : n.type == CommandHubBlockEntity.TYPE_COUNTER ? AMBER : GREEN;
            text(font, m, buffers, "●", x0, y, !n.online ? GRAY : n.alarmed() ? RED : GREEN, light);
            String label = n.label.isBlank() ? CommandHubBlockEntity.kindOf(n.type) : n.label;
            text(font, m, buffers, fit(font, label, (int) (x1 - x0) - 14 - font.width(reading) - 6),
                    x0 + 9, y, n.online ? NAME : GRAY, light);
            text(font, m, buffers, reading, x1 - font.width(reading), y, readingColour, light);
        }
        if (more > 0) {
            text(font, m, buffers, "+" + more + " more on the board", x0, -height + HEADER + 2 + shown * ROW, GRAY, light);
        }
        pose.popPose();
    }

    /** The same reading the board shows, shortened for one line. */
    private static String reading(CommandHubBlockEntity.Node n) {
        if (!n.online) {
            return "offline";
        }
        if (n.type == CommandHubBlockEntity.TYPE_COUNTER) {
            return n.alarmed() ? "STALLED" : ItemCounterBlockEntity.compact(n.a) + "/m";
        }
        if (n.type == CommandHubBlockEntity.TYPE_MONITOR) {
            return (n.alarmed() ? "LOW " : "") + ItemCounterBlockEntity.compact(n.a);
        }
        return n.d + "%";
    }

    private static void text(Font font, Matrix4f m, MultiBufferSource buffers, String s, float x, float y,
                             int colour, int light) {
        font.drawInBatch(s, x, y, colour, false, m, buffers, Font.DisplayMode.NORMAL, 0, light);
    }

    private static String fit(Font font, String text, int width) {
        if (font.width(text) <= width) {
            return text;
        }
        String out = text;
        while (!out.isEmpty() && font.width(out + "…") > width) {
            out = out.substring(0, out.length() - 1);
        }
        return out + "…";
    }

    private static void rect(VertexConsumer v, Matrix4f m, float x0, float y0, float x1, float y1,
                             int argb, float z, int light) {
        quad(v, m, x0, y1, x1, y1, x1, y0, x0, y0, argb, argb, argb, argb, z, light);
    }

    private static void frame(VertexConsumer v, Matrix4f m, float x0, float y0, float x1, float y1,
                              int argb, float z, int light) {
        rect(v, m, x0, y0, x1, y0 + 1, argb, z, light);
        rect(v, m, x0, y1 - 1, x1, y1, argb, z, light);
        rect(v, m, x0, y0 + 1, x0 + 1, y1 - 1, argb, z, light);
        rect(v, m, x1 - 1, y0 + 1, x1, y1 - 1, argb, z, light);
    }

    /**
     * One quad, emitted with both windings so it shows from either side
     * whatever the render type's culling — a hologram has no back face.
     */
    private static void quad(VertexConsumer v, Matrix4f m,
                             float ax, float ay, float bx, float by, float cx, float cy, float dx, float dy,
                             int ca, int cb, int cc, int cd, float z, int light) {
        v.addVertex(m, ax, ay, z).setColor(ca).setLight(light);
        v.addVertex(m, bx, by, z).setColor(cb).setLight(light);
        v.addVertex(m, cx, cy, z).setColor(cc).setLight(light);
        v.addVertex(m, dx, dy, z).setColor(cd).setLight(light);
        v.addVertex(m, dx, dy, z).setColor(cd).setLight(light);
        v.addVertex(m, cx, cy, z).setColor(cc).setLight(light);
        v.addVertex(m, bx, by, z).setColor(cb).setLight(light);
        v.addVertex(m, ax, ay, z).setColor(ca).setLight(light);
    }
}

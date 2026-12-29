package com.jrpetty.mobtrumps.client;

import com.jrpetty.mobtrumps.NoticePayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastComponent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;

/** The mod's own toast: felt, a coloured frame, and as many lines as the words need. */
public final class NoticeToast implements Toast {

    static final int WIDTH = 176;
    private static final int TEXT_X = 28;
    private static final int MAX_LINES = 4;
    private static final long SHOW_MS = 5000L;

    /** When any notice was last on screen, so other corner pop-ups can step aside. */
    private static long lastDrawn;

    private final Object token;
    private NoticePayload shown;
    private ItemStack icon;
    private List<FormattedCharSequence> lines;
    private boolean changed = true;
    private long changedAt;

    private NoticeToast(NoticePayload payload) {
        this.token = payload.key().isEmpty() ? NO_TOKEN : payload.key();
        set(payload);
    }

    static void show(NoticePayload payload) {
        ToastComponent toasts = Minecraft.getInstance().getToasts();
        NoticeToast live = payload.key().isEmpty() ? null : toasts.getToast(NoticeToast.class, payload.key());
        // a taller card would run into the slot below, so it only replaces in place when it fits
        if (live != null && live.slotCount() >= new NoticeToast(payload).slotCount()) {
            live.set(payload);
        } else {
            toasts.addToast(new NoticeToast(payload));
        }
    }

    static boolean showing() {
        return System.currentTimeMillis() - lastDrawn < 150L;
    }

    private void set(NoticePayload payload) {
        shown = payload;
        ResourceLocation id = ResourceLocation.tryParse(payload.icon());
        icon = new ItemStack(id == null ? Items.PAPER : BuiltInRegistries.ITEM.get(id));
        Font font = Minecraft.getInstance().font;
        List<FormattedCharSequence> all = font.split(Component.literal(payload.text()), WIDTH - TEXT_X - 8);
        lines = all.size() > MAX_LINES ? all.subList(0, MAX_LINES) : all;
        changed = true;
    }

    @Override
    public Object getToken() {
        return token;
    }

    @Override
    public int width() {
        return WIDTH;
    }

    @Override
    public int height() {
        return Math.max(32, 22 + lines.size() * 10);
    }

    @Override
    public Visibility render(GuiGraphics g, ToastComponent toasts, long visibleFor) {
        if (changed) {
            changedAt = visibleFor;
            changed = false;
        }
        lastDrawn = System.currentTimeMillis();
        Font font = toasts.getMinecraft().font;
        int h = height() - 2;
        int color = 0xFF000000 | shown.color();
        g.fill(0, 0, WIDTH - 2, h, 0xF6071812);
        g.fillGradient(1, 1, WIDTH - 3, h / 2, 0x30FFFFFF, 0x00FFFFFF);
        g.renderOutline(0, 0, WIDTH - 2, h, color);
        g.fill(0, 0, 3, h, color);
        g.renderItem(icon, 7, (h - 16) / 2);
        g.drawString(font, shown.title(), TEXT_X, 6, color, false);
        int y = 18;
        for (FormattedCharSequence line : lines) {
            g.drawString(font, line, TEXT_X, y, 0xFFE8E4D8, false);
            y += 10;
        }
        return visibleFor - changedAt < SHOW_MS * toasts.getNotificationDisplayTimeMultiplier()
                ? Visibility.SHOW : Visibility.HIDE;
    }
}

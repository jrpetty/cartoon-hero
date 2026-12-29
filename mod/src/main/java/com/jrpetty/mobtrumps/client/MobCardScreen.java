package com.jrpetty.mobtrumps.client;

import com.jrpetty.mobtrumps.game.CardLore;
import com.jrpetty.mobtrumps.game.Ability;
import com.jrpetty.mobtrumps.game.MobCard;
import com.jrpetty.mobtrumps.game.MobCards;
import com.jrpetty.mobtrumps.game.Stat;
import com.jrpetty.mobtrumps.game.Tier;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

import java.util.HashMap;
import java.util.Map;

/**
 * Full-size card view in the style of a classic Top Trumps card,
 * opened by right-clicking a Mob Card or from the collection book.
 * Cards ease in on open, wear a rarity halo, and catch a shine sweep.
 */
public class MobCardScreen extends Screen {

    private static final long ENTER_MS = 240L;
    private static final long SHINE_MS = 900L;

    private final MobCard card;
    private final Screen parent;
    private final boolean foil;
    private final Map<String, LivingEntity> entityCache = new HashMap<>();
    private long openedAt = -1;

    public MobCardScreen(MobCard card) {
        this(card, null, false);
    }

    public MobCardScreen(MobCard card, Screen parent) {
        this(card, parent, false);
    }

    public MobCardScreen(MobCard card, Screen parent, boolean foil) {
        super(Component.literal(card.displayName()));
        this.card = card;
        this.parent = parent;
        this.foil = foil;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        if (parent != null && minecraft != null) {
            minecraft.setScreen(parent);
        } else {
            super.onClose();
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        if (openedAt < 0) {
            openedAt = System.currentTimeMillis();
        }
        long elapsed = System.currentTimeMillis() - openedAt;

        // the card on one side and its story on the other. The story used to run
        // underneath, but the card alone is nearly as tall as the window most
        // people play in, so nobody ever saw it
        float size = Mth.clamp((height - 24) / (float) CardRenderer.CARD_H, 0.4f, 1.5f);
        size = Math.min(size, Math.max(0.4f, (width - MIN_STORY - 3 * GUTTER) / (float) CardRenderer.CARD_W));
        int w = Math.round(CardRenderer.CARD_W * size);
        int h = Math.round(CardRenderer.CARD_H * size);
        float roomy = Math.max(1f, size); // the words grow with the card beside them
        int storyW = Math.min(Math.round(MAX_STORY * roomy), width - w - 3 * GUTTER);
        int x = (width - w - GUTTER - storyW) / 2;
        int y = (height - h) / 2;
        int cx = x + w / 2;
        int cy = y + h / 2;

        // rarity halo behind the card
        int glow = tierGlow(card.tier(), foil);
        if (glow != 0) {
            float pulse = 0.7f + 0.3f * (float) Math.sin(System.currentTimeMillis() / 500.0);
            for (int i = 6; i >= 1; i--) {
                int spread = i * 3;
                int alpha = (int) (0x2A * pulse * (1f - (i - 1) / 6f)) << 24;
                g.fill(x - spread, y - spread, x + w + spread, y + h + spread, (glow & 0x00FFFFFF) | alpha);
            }
        }

        // ease-in: scale up with a slight overshoot
        float t = Mth.clamp(elapsed / (float) ENTER_MS, 0f, 1f);
        float ease = 1f - (1f - t) * (1f - t);
        float scale = 0.82f + 0.18f * ease + 0.03f * (float) Math.sin(t * Math.PI);

        var pose = g.pose();
        pose.pushPose();
        pose.translate(cx, cy, 0);
        pose.scale(scale, scale, 1f);
        pose.translate(-cx, -cy, 0);

        g.fill(x + 4, y + 5, x + w + 5, y + h + 6, 0x66000000); // shadow
        LivingEntity mob = CardRenderer.portraitEntity(minecraft, card, entityCache);
        int level = ClientCollection.displayLevel(card.id(), foil);
        CardRenderer.renderCard(g, font, card, level, x, y, size, mouseX, mouseY, mob, foil, true);

        // one-time shine sweep across the card on open
        if (elapsed < SHINE_MS) {
            float p = elapsed / (float) SHINE_MS;
            int sweep = x - 20 + (int) (p * (w + 40));
            for (int b = -6; b <= 6; b++) {
                int sx = sweep + b;
                if (sx < x + 6 || sx > x + w - 6) continue;
                int a = (int) ((1f - Math.abs(b) / 6f) * 0x40 * (1f - p)) << 24;
                g.fill(sx, y + 6, sx + 1, y + h - 6, 0x00FFFFFF | a);
            }
        }
        pose.popPose();

        // the story: at full size if it fits, stepped down until it does
        int sx = x + w + GUTTER;
        g.fill(sx, y, sx + storyW, y + h, 0xE0121A17);
        g.renderOutline(sx, y, storyW, h, 0xFF000000 | card.category().accent());
        float fit = roomy;
        while (fit > 0.55f && story(null, 0, 0, Math.round((storyW - 16) / fit), 0) * fit > h - 14) {
            fit -= 0.05f;
        }
        pose.pushPose();
        pose.translate(sx + 8, y + 8, 0);
        pose.scale(fit, fit, 1f);
        story(g, 0, 0, Math.round((storyW - 16) / fit), Math.round((h - 14) / fit));
        pose.popPose();
    }

    private static final int GUTTER = 12;
    private static final int MIN_STORY = 130;
    private static final int MAX_STORY = 216;

    /**
     * Everything there is to say about the card, top to bottom, returning its
     * height. With no graphics it only measures, so the page can choose a size
     * at which all of it is readable.
     */
    private int story(GuiGraphics g, int x, int y, int room, int height) {
        int top = y;
        y = text(g, card.displayName().toUpperCase(java.util.Locale.ROOT), x, y, room, 0xFFFFFFFF, false);
        y = text(g, card.tier().label() + " · " + card.category().label(), x, y, room,
                0xFF000000 | card.category().accent(), false) + 5;

        // what it does in a battle
        Ability ability = Ability.of(card);
        if (g != null) {
            g.fill(x, y, x + 13, y + 13, ClientPrefs.scale(0xFF000000 | card.category().accent(), 0.5f));
            CardRenderer.emblem(g, ability, x + 2, y + 2, 0xFFFFFFFF);
            g.drawString(font, ability.label, x + 18, y + 3, 0xFFFFD54A, false);
        }
        y = text(g, ability.text, x, y + 16, room, 0xFFE4ECE6, false) + 2;
        MobCard played = card.upgraded(ClientCollection.displayLevel(card.id(), foil));
        Stat best = MobCards.bestPick(played);
        y = text(g, "Best pick: " + best.label + " " + played.stat(best) + ", wins about "
                + Math.round(MobCards.winOdds(best, played.stat(best)) * 100) + "% of the time",
                x, y, room, 0xFF9BE7B0, false) + 5;

        // how many of this mob you've collected + milestone / upgrade progress
        int have = ClientCollection.killCount(card.id());
        Tier tier = card.tier();
        int lvl = tier.upgradeLevel(have);
        int next = tier.nextMilestone(have);
        int collected = lvl > 0 ? 0xFFC77BFF : have > 0 ? 0xFF7BE38A : 0xFFB9BFC9;
        y = text(g, have == 0 ? "Not hunted yet" : "Hunted " + have + (lvl > 0 ? " · " + holoLabel(lvl) : ""),
                x, y, room, collected, false);
        if (next > 0) {
            if (g != null) {
                g.fill(x, y + 1, x + room, y + 6, 0xFF0A100D);
                g.fill(x, y + 1, x + Math.round(room * Math.min(1f, have / (float) next)), y + 6, collected);
            }
            y = text(g, have + " / " + next + " to " + holoLabel(lvl + 1), x, y + 9, room, 0xFF9AA0A6, false) + 5;
        } else {
            y = text(g, "Fully upgraded ★", x, y, room, 0xFFFFD54A, false) + 5;
        }

        // lore: a flavour line and a real Minecraft fact
        CardLore.Lore lore = CardLore.of(card.id());
        y = text(g, lore.flavor(), x, y, room, 0xFFE8C56A, true) + 4;
        y = text(g, "Did you know? " + lore.fact(), x, y, room, 0xFFB4BCB7, false) + 14;
        if (g != null) {
            g.drawString(font, parent != null ? "ESC: back to the book" : "ESC: close", x, height - 8, 0xFF78837D, false);
        }
        return y - top;
    }

    private int text(GuiGraphics g, String text, int x, int y, int room, int color, boolean italic) {
        Component line = italic ? Component.literal(text).withStyle(ChatFormatting.ITALIC) : Component.literal(text);
        for (var part : font.split(line, room)) {
            if (g != null) {
                g.drawString(font, part, x, y, color, false);
            }
            y += 10;
        }
        return y;
    }

    /** "Holo" / "Holo II" / "Holo III" for upgrade levels 1-3. */
    static String holoLabel(int level) {
        return switch (level) {
            case 1 -> "Holo";
            case 2 -> "Holo II";
            case 3 -> "Holo III";
            default -> "Holo +" + level;
        };
    }

    private int tierGlow(Tier tier, boolean isFoil) {
        if (isFoil) return 0xFFFFFFFF;
        return switch (tier) {
            case LEGENDARY -> 0xFFFFD54A;
            case EPIC -> 0xFFC77BFF;
            case RARE -> 0xFF55D0F0;
            default -> 0;
        };
    }
}

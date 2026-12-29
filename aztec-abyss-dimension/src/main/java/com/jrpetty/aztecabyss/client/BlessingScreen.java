package com.jrpetty.aztecabyss.client;

import com.jrpetty.aztecabyss.AztecAbyssConstants;
import com.jrpetty.aztecabyss.blessing.Blessing;
import com.jrpetty.aztecabyss.blessing.God;
import com.jrpetty.aztecabyss.network.BlessingChoicePayload;
import com.jrpetty.aztecabyss.network.BlessingOfferPayload;
import com.jrpetty.aztecabyss.registry.ModSounds;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.Locale;

/**
 * Three cards and one choice.
 *
 * <p>Drawn over the arena rather than instead of it - the sky is still there
 * and the drums are still a breath away - and dealt rather than shown: each
 * card turns over in its own time, because the moment before you can read the
 * third one is the best part.
 *
 * <p>Everything on a card is there to answer one of three questions, in order
 * of how fast they are asked: whose is it (the face, the colour), what does it
 * do (the sentence, with this rank's own figures), and where does it leave me
 * (the pips, and how close that god is to answering).
 */
public final class BlessingScreen extends AbyssScreen {

    private static final ResourceLocation RAYS = ResourceLocation.fromNamespaceAndPath(
            AztecAbyssConstants.MOD_ID, "textures/environment/rays.png");

    private static final int CARD_W = 140;
    private static final int CARD_H = 172;
    private static final int GAP = 12;
    /** Sixtieths of a second between one card being dealt and the next, and how long one takes to turn. */
    private static final int STAGGER = 11;
    private static final int TURN = 24;

    private List<ClientBlessings.Rank> cards;
    private boolean opening;
    private int rerolls;
    private int patience;
    private int dealtAt;
    private int heard = 0;
    private int taken = -1;
    private int takenAt;
    private Button again;
    private final float[] lift = new float[3];

    public BlessingScreen(BlessingOfferPayload offer) {
        super(Component.literal("Choose a blessing"));
        read(offer);
    }

    private void read(BlessingOfferPayload offer) {
        this.cards = ClientBlessings.unpack(offer.cards());
        this.opening = offer.opening();
        this.rerolls = offer.rerolls();
        this.patience = Math.max(1, offer.ticks());
    }

    /** A new hand, over the old one. */
    void deal(BlessingOfferPayload offer) {
        read(offer);
        this.dealtAt = age();
        this.heard = 0;
        this.taken = -1;
        rebuildWidgets();
    }

    private int left() {
        return this.width / 2 - (cards.size() * CARD_W + (cards.size() - 1) * GAP) / 2;
    }

    private int top() {
        return Math.max(44, this.height / 2 - CARD_H / 2 + 2);
    }

    @Override
    protected void initWidgets() {
        again = Button.builder(Component.literal(rerolls > 0 ? "Ask again  (" + rerolls + " left)" : "They will not be asked again"),
                        b -> {
                            b.active = false;
                            PacketDistributor.sendToServer(new BlessingChoicePayload(BlessingChoicePayload.REROLL));
                        })
                .bounds(this.width / 2 - 82, top() + CARD_H + 13, 164, 20).build();
        again.active = rerolls > 0;
        addRenderableWidget(again);
    }

    // ------------------------------------------------------------------
    // Choosing
    // ------------------------------------------------------------------

    private void take(int i) {
        if (taken >= 0 || i < 0 || i >= cards.size() || turned(i) < 1.0f) {
            return;
        }
        taken = i;
        takenAt = age();
        again.active = false;
        PacketDistributor.sendToServer(new BlessingChoicePayload(i));
        AbyssMood.flash(cards.get(i).blessing().rarity() == Blessing.Rarity.LEGENDARY ? 1.0f : 0.45f);
    }

    private int cardAt(double mx, double my) {
        if (my < top() - 6 || my > top() + CARD_H) {
            return -1;
        }
        for (int i = 0; i < cards.size(); i++) {
            int x = left() + i * (CARD_W + GAP);
            if (mx >= x && mx < x + CARD_W) {
                return i;
            }
        }
        return -1;
    }

    @Override
    protected boolean clickedAt(double mouseX, double mouseY, int button) {
        int i = cardAt(mouseX, mouseY);
        if (i >= 0) {
            take(i);
            return true;
        }
        return super.clickedAt(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key >= GLFW.GLFW_KEY_1 && key <= GLFW.GLFW_KEY_3) {
            take(key - GLFW.GLFW_KEY_1);
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public void tick() {
        super.tick();
        if (taken >= 0 && age() - takenAt > 34) {
            onClose();
        } else if (taken < 0 && ClientBlessings.ticksLeft() <= 0) {
            onClose();
        }
        for (; heard < cards.size() && age() - dealtAt >= heard * STAGGER + 6; heard++) {
            boolean legend = cards.get(heard).blessing().rarity() == Blessing.Rarity.LEGENDARY;
            this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(
                    legend ? ModSounds.CRIT.get() : SoundEvents.BOOK_PAGE_TURN, legend ? 0.8f : 0.85f + heard * 0.12f, 1.0f));
        }
    }

    // ------------------------------------------------------------------
    // Drawing
    // ------------------------------------------------------------------

    /** The world stays; it is only turned down. */
    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        float k = Mth.clamp(age() / 24.0f, 0.0f, 1.0f);
        g.fillGradient(0, 0, this.width, this.height, (int) (0x9A * k) << 24 | 0x05030A, (int) (0xE4 * k) << 24 | 0x05030A);
    }

    /** How far over card {@code i} has turned, 0 to 1. */
    private float turned(int i) {
        return Mth.clamp((age() - dealtAt - i * STAGGER) / (float) TURN, 0.0f, 1.0f);
    }

    @Override
    protected void renderContent(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int cx = this.width / 2;
        int round = EngineHud.showing() ? 0 : ClientAbyssState.getRound();
        UiKit.masthead(g, this.font, opening ? "THE FIRST OFFERING"
                        : round > 0 ? "ROUND " + round + " CLEARED" : "THE GODS HAVE NOTICED",
                opening ? "CHOOSE YOUR PATRON" : "CHOOSE A BLESSING", cx, top() - 40, UiKit.GOLD);

        int hot = taken >= 0 ? taken : cardAt(mouseX, mouseY);
        for (int i = 0; i < cards.size(); i++) {
            float aim = hot == i && turned(i) >= 1.0f ? 1.0f : 0.0f;
            lift[i] += (aim - lift[i]) * 0.22f;
            drawCard(g, i, left() + i * (CARD_W + GAP), top());
        }

        // Patience, along the bottom: the only clock in the arena while this is up.
        int barW = cards.size() * CARD_W + (cards.size() - 1) * GAP;
        float leftOver = Mth.clamp(ClientBlessings.ticksLeft() / (float) patience, 0.0f, 1.0f);
        int colour = leftOver < 0.25f ? UiKit.RED : UiKit.GOLD;
        int y = top() + CARD_H + 6;
        g.fill(cx - barW / 2, y, cx + barW / 2, y + 2, 0x40FFFFFF);
        g.fill(cx - (int) (barW * leftOver / 2), y, cx + (int) (barW * leftOver / 2), y + 2, colour);
        if (leftOver < 0.25f) {
            g.drawCenteredString(this.font, "They will choose for you in " + (ClientBlessings.ticksLeft() / 20 + 1),
                    cx, y + 32, UiKit.RED);
        }
    }

    private void drawCard(GuiGraphics g, int i, int x, int y) {
        float turn = turned(i);
        if (turn <= 0.0f) {
            return;
        }
        ClientBlessings.Rank card = cards.get(i);
        Blessing b = card.blessing();
        God god = b.god();
        boolean legend = b.rarity() == Blessing.Rarity.LEGENDARY;
        int colour = god.colour();
        int frame = legend ? UiKit.GOLD : b.rarity() == Blessing.Rarity.RARE ? b.rarity().colour() : UiKit.EDGE_HOT;
        float up = lift[i];

        float ease = 1.0f - (1.0f - turn) * (1.0f - turn) * (1.0f - turn);
        float flip = Mth.sin(ease * Mth.HALF_PI);
        float grow = 1.0f + up * 0.045f;
        float fade = 1.0f;
        if (taken >= 0) {
            float t = Mth.clamp((age() - takenAt) / 30.0f, 0.0f, 1.0f);
            if (taken == i) {
                grow += t * 0.10f;
            } else {
                fade = 1.0f - t;
                grow -= t * 0.12f;
                if (fade <= 0.02f) {
                    return;
                }
            }
        }

        g.pose().pushPose();
        g.pose().translate(x + CARD_W / 2.0f, y + CARD_H / 2.0f + (1.0f - ease) * 46.0f - up * 5.0f, i * 40.0f);
        g.pose().scale(Math.max(0.02f, flip) * grow, grow, 1.0f);
        g.pose().translate(-CARD_W / 2.0f, -CARD_H / 2.0f, 0.0f);

        if (legend || up > 0.02f) {
            // A light standing behind the card that is about to be yours - and
            // behind a legendary one whether you are looking at it or not.
            float s = (legend ? 0.60f : 0.0f) + up * 0.55f;
            light(g, CARD_W / 2.0f, CARD_H / 2.0f, 320, legend ? UiKit.GOLD : colour, s * fade, age() * 0.004f);
        }

        g.fill(3, 4, CARD_W + 3, CARD_H + 4, 0x70000000);
        g.fill(0, 0, CARD_W, CARD_H, 0xFF100E18);
        g.fillGradient(1, 1, CARD_W - 1, 84, UiKit.lerp(0xFF100E18, colour, 0.34f + up * 0.12f), 0xFF100E18);
        light(g, CARD_W / 2.0f, 40.0f, 118, colour, (0.50f + up * 0.35f) * fade, -age() * 0.006f - i);
        UiKit.outline(g, 0, 0, CARD_W, CARD_H, frame);
        UiKit.outline(g, 1, 1, CARD_W - 2, CARD_H - 2, UiKit.alpha(frame, legend ? 0x90 : 0x40));
        corners(g, frame);

        // The face, bobbing by a pixel once you look at it.
        int bob = up > 0.4f ? Math.round(Mth.sin(age() * 0.09f)) : 0;
        g.blit(emblem(god), CARD_W / 2 - 24, 15 + bob, 0.0f, 0.0f, 48, 48, 48, 48);

        g.drawString(this.font, String.valueOf(i + 1), 15, 5, UiKit.TEXT_DIM, true);
        String rarity = b.rarity().label();
        g.drawString(this.font, rarity, CARD_W - 14 - this.font.width(rarity), 5, b.rarity().colour(), true);

        int mid = CARD_W / 2;
        g.drawCenteredString(this.font, Component.literal(b.title()).withStyle(s -> s.withBold(true)), mid, 69,
                legend ? 0xFFFFE9A8 : UiKit.TEXT);
        g.drawCenteredString(this.font, small(god.title()), mid, 81, colour);
        UiKit.rule(g, 22, CARD_W - 22, 92, UiKit.alpha(colour, 0x70));

        int ty = 98;
        for (FormattedCharSequence line : this.font.split(Component.literal(b.text(card.rank())), CARD_W - 18)) {
            g.drawCenteredString(this.font, line, mid, ty, UiKit.TEXT_DIM);
            ty += 10;
        }

        // Along the foot: the thing itself, how far along it goes, and its god.
        int fy = CARD_H - 27;
        g.renderItem(new ItemStack(b.icon()), 8, fy);
        for (int p = 0; p < b.maxRank(); p++) {
            int px = 30 + p * 9;
            boolean had = p < card.rank() - 1;
            boolean now = p == card.rank() - 1;
            int c = had ? colour : now ? UiKit.pulse(0xFFFFFFFF, 0.65f + 0.35f * Mth.sin(age() * 0.12f)) : 0xFF35313F;
            g.fill(px, fy + 4, px + 7, fy + 11, 0xFF060409);
            g.fill(px + 1, fy + 5, px + 6, fy + 10, c);
        }
        int devotion = Math.min(God.DEVOTION, ClientBlessings.devotion(god) + 1);
        String dev = "devotion " + devotion + "/" + God.DEVOTION;
        g.drawString(this.font, dev, CARD_W - 9 - this.font.width(dev), fy + 5,
                devotion >= God.DEVOTION ? UiKit.GOLD : UiKit.TEXT_MUTED, true);

        // The turn catches the light; the choice is all light.
        float glint = (1.0f - turn) * 0.9f;
        if (taken == i) {
            glint = Math.max(glint, 1.0f - Mth.clamp((age() - takenAt) / 16.0f, 0.0f, 1.0f));
        }
        g.pose().translate(0, 0, 250);
        if (glint > 0.01f) {
            g.fill(0, 0, CARD_W, CARD_H, (int) (glint * 230) << 24 | 0xFFF6DC);
        }
        if (fade < 1.0f) {
            g.fill(0, 0, CARD_W, CARD_H, (int) ((1.0f - fade) * 255) << 24 | 0x05030A);
        }
        g.pose().popPose();
    }

    /** A name in capitals, given back its small letters: XIPE TOTEC, Xipe Totec. */
    private static String small(String s) {
        StringBuilder out = new StringBuilder();
        for (String word : s.split(" ")) {
            out.append(out.isEmpty() ? "" : " ").append(word.charAt(0)).append(word.substring(1).toLowerCase(Locale.ROOT));
        }
        return out.toString();
    }

    private static ResourceLocation emblem(God god) {
        return ResourceLocation.fromNamespaceAndPath(AztecAbyssConstants.MOD_ID, "textures/gui/god/" + god.key() + ".png");
    }

    /** Stepped corners, the way a codex page or a temple roof ends. */
    private static void corners(GuiGraphics g, int colour) {
        for (int k = 0; k < 4; k++) {
            boolean right = (k & 1) == 1;
            boolean low = (k & 2) == 2;
            for (int s = 0; s < 3; s++) {
                int len = 9 - s * 3;
                int x0 = right ? CARD_W - 3 - len : 3;
                int y0 = low ? CARD_H - 4 - s * 2 : 3 + s * 2;
                g.fill(x0, y0, x0 + len, y0 + 1, colour);
            }
        }
    }

    /** The sky's own rays, turning slowly behind something, in its colour. */
    private static void light(GuiGraphics g, float x, float y, int size, int argb, float strength, float spin) {
        if (strength <= 0.01f) {
            return;
        }
        g.pose().pushPose();
        g.pose().translate(x, y, 0.0f);
        g.pose().mulPose(Axis.ZP.rotation(spin));
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        // The rays are painted orange; dividing that back out leaves them white to tint.
        RenderSystem.setShaderColor(((argb >> 16) & 255) / 255.0f * strength,
                Math.min(1.0f, ((argb >> 8) & 255) / 255.0f * strength * 2.2f),
                Math.min(1.0f, (argb & 255) / 255.0f * strength * 5.0f), 1.0f);
        g.blit(RAYS, -size / 2, -size / 2, 0.0f, 0.0f, size, size, size, size);
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        RenderSystem.defaultBlendFunc();
        g.pose().popPose();
    }
}

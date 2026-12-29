package com.jrpetty.aztecabyss.client;

import com.jrpetty.aztecabyss.AztecAbyssConstants;
import com.jrpetty.aztecabyss.blessing.Blessing;
import com.jrpetty.aztecabyss.blessing.God;
import com.jrpetty.aztecabyss.network.BlessingChoicePayload;
import com.jrpetty.aztecabyss.network.BlessingOfferPayload;
import com.jrpetty.aztecabyss.network.BlessingStatePayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;

/**
 * The client's side of the blessings: what is held, what is on offer, and when
 * it is polite to ask.
 *
 * <p>An offer does not open the moment it arrives. It arrives as the last mob
 * falls, or while the arena is still loading in, and a screen thrown up over
 * either would swallow the click that was meant for a zombie. It waits a beat,
 * and it waits for whatever else is open to be closed.
 */
@EventBusSubscriber(modid = AztecAbyssConstants.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.GAME)
public final class ClientBlessings {

    /** One blessing at a rank. */
    public record Rank(Blessing blessing, int rank) {
        static Rank of(int packed) {
            Blessing b = Blessing.byId(packed / 8);
            return b == null ? null : new Rank(b, packed % 8);
        }
    }

    private static final int BEAT = 26;

    private static List<Rank> held = List.of();
    /** What was held when the run ended: the recap comes after the gods have taken it back. */
    private static List<Rank> last = List.of();
    private static BlessingOfferPayload offer;
    private static boolean pending;
    private static int openIn = -1;
    private static long deadline;

    private ClientBlessings() {
    }

    public static void accept(BlessingStatePayload payload) {
        List<Rank> now = unpack(payload.held());
        if (now.isEmpty() && !held.isEmpty()) {
            last = held;
        } else if (!now.isEmpty()) {
            last = now;
        }
        held = now;
        pending = payload.pending();
        if (!pending) {
            offer = null;
            openIn = -1;
        }
    }

    public static void offer(BlessingOfferPayload payload) {
        Minecraft mc = Minecraft.getInstance();
        offer = payload;
        pending = true;
        if (payload.opening()) {
            last = List.of();
        }
        deadline = mc.level == null ? 0 : mc.level.getGameTime() + payload.ticks();
        if (mc.screen instanceof BlessingScreen open) {
            open.deal(payload);
        } else {
            openIn = BEAT;
        }
    }

    static List<Rank> unpack(List<Integer> packed) {
        List<Rank> out = new ArrayList<>();
        for (int p : packed) {
            Rank r = Rank.of(p);
            if (r != null) {
                out.add(r);
            }
        }
        return out;
    }

    /** How many different blessings are held, for the client tour. */
    public static int carrying() {
        return held.size();
    }

    static List<Rank> held() {
        return held;
    }

    static List<Rank> lastRun() {
        return last;
    }

    static int devotion(God god) {
        int n = 0;
        for (Rank r : held) {
            if (r.blessing.god() == god) {
                n += r.rank;
            }
        }
        return n;
    }

    /** Ticks left before the gods choose. */
    static int ticksLeft() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0 : (int) Math.max(0, deadline - mc.level.getGameTime());
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }
        while (ClientSetup.BLESSINGS.consumeClick()) {
            if (pending && mc.screen == null) {
                PacketDistributor.sendToServer(new BlessingChoicePayload(BlessingChoicePayload.REOPEN));
                openIn = 0;
            }
        }
        if (openIn >= 0 && offer != null && mc.screen == null && mc.player.tickCount > 30 && --openIn < 0) {
            mc.setScreen(new BlessingScreen(offer));
        }
    }

    @SubscribeEvent
    public static void onLoggedOut(ClientPlayerNetworkEvent.LoggingOut event) {
        held = List.of();
        last = List.of();
        offer = null;
        pending = false;
        openIn = -1;
    }

    // ------------------------------------------------------------------
    // On the HUD
    // ------------------------------------------------------------------

    /**
     * What you are carrying, as a row of icons under the run panel, each on its
     * god's colour with its rank in pips.
     *
     * @return the y just under it
     */
    static int drawHeld(GuiGraphics g, Font font, int x, int y, float time) {
        if (pending && !(Minecraft.getInstance().screen instanceof BlessingScreen)) {
            float k = 0.65f + 0.35f * (float) Math.sin(time / 5.0f);
            String key = ClientSetup.BLESSINGS.getTranslatedKeyMessage().getString().toUpperCase(java.util.Locale.ROOT);
            String line = "[" + key + "] Choose your blessing  " + (ticksLeft() / 20 + 1) + "s";
            g.fill(x, y, x + 150, y + 14, 0xD90B0A10);
            UiKit.outline(g, x, y, 150, 14, UiKit.pulse(UiKit.GOLD, k));
            g.drawString(font, font.plainSubstrByWidth(line, 142), x + 5, y + 3, UiKit.pulse(UiKit.GOLD, k), true);
            y += 18;
        }
        if (held.isEmpty()) {
            return y;
        }
        icons(g, held, x, y, 8);
        return y + ((held.size() + 7) / 8) * 19 + 3;
    }

    static void icons(GuiGraphics g, List<Rank> ranks, int x, int y, int perRow) {
        for (int i = 0; i < ranks.size(); i++) {
            Rank r = ranks.get(i);
            int ix = x + (i % perRow) * 19;
            int iy = y + (i / perRow) * 19;
            int colour = r.blessing.god().colour();
            boolean legend = r.blessing.rarity() == Blessing.Rarity.LEGENDARY;
            g.fill(ix, iy, ix + 18, iy + 18, 0xE0100E17);
            g.fillGradient(ix + 1, iy + 1, ix + 17, iy + 17, UiKit.alpha(colour, 0x18), UiKit.alpha(colour, 0x60));
            UiKit.outline(g, ix, iy, 18, 18, legend ? UiKit.GOLD : UiKit.alpha(colour, 0xB0));
            g.renderItem(new ItemStack(r.blessing.icon()), ix + 1, iy);
            // Pips over the item, so they read against anything.
            g.pose().pushPose();
            g.pose().translate(0, 0, 200);
            for (int p = 0; p < r.blessing.maxRank() && !legend; p++) {
                int px = ix + 9 - r.blessing.maxRank() * 2 + p * 4 + 1;
                g.fill(px - 1, iy + 14, px + 2, iy + 17, 0xFF0B0A10);
                g.fill(px, iy + 15, px + 2, iy + 17, p < r.rank ? colour : 0xFF3A3648);
            }
            g.pose().popPose();
        }
    }
}

package com.jrpetty.aztecabyss.maze;

import com.jrpetty.aztecabyss.network.ModNetworking;
import com.jrpetty.aztecabyss.worldgen.Bulk;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

/**
 * Everything in the Glade you walk up to instead of a command you remember.
 *
 * <p>The trade sheet, the requisition slate, rolling a bandage and drawing a
 * ration all used to live behind a slash command. That is fine for an operator
 * and wrong for everybody else: somebody who has not been told the word will
 * never find the thing, and two of the four trades had their main ability behind
 * one.
 *
 * <p>So they are things you can walk up to, each in front of one of the {@link
 * GladeStones standing stones} round the Box, with a sign over it that says what
 * it does. The commands still answer, but nobody needs them.
 */
public final class MazeStations {

    private MazeStations() {
    }

    static boolean isStation(BlockPos at) {
        // The stone behind it is part of it: take that down and the sign goes too.
        return GladeStones.deskAt(at) != null;
    }

    static void build(ServerLevel level, Bulk.Writer w) {
        GladeStones.desks(level, w);
    }

    /**
     * Right-clicking one of them.
     *
     * @return true if this was a station, and the click has been handled
     */
    public static boolean onUse(ServerLevel level, ServerPlayer who, BlockPos clicked) {
        // Whichever part of it was clicked: the desk, the sign over it or the stone.
        BlockPos at = GladeStones.deskAt(clicked);
        if (at == null || clicked.getY() == at.getY() && !clicked.equals(at)
                && (clicked.equals(at.north()) || clicked.equals(at.south()))) {
            // The crafting table and the furnace beside the larder are only that.
            return false;
        }
        if (at.equals(GladeStones.SKILLS)) {
            ModNetworking.sendSkills(who);
            level.playSound(null, at, SoundEvents.BOOK_PAGE_TURN,
                    SoundSource.BLOCKS, 0.9F, 1.0F);
            return true;
        }
        if (at.equals(GladeStones.SLATE)) {
            if (MazeJobs.get(level).jobOf(who.getUUID()) == null) {
                // The slate is open to anybody, but it is worth saying: a trade
                // with nobody in it is a quota nobody fills.
                who.displayClientMessage(Component.literal(
                        "§7You have no trade yet. §8Take one at the four coloured stones."), true);
            }
            ModNetworking.sendOrders(who);
            level.playSound(null, at, SoundEvents.BOOK_PAGE_TURN,
                    SoundSource.BLOCKS, 0.9F, 0.8F);
            return true;
        }
        if (at.equals(GladeStones.CHARTS)) {
            pinChart(level, who);
            return true;
        }
        if (at.equals(GladeStones.BENCH)) {
            MazeEvents.useBench(level, who);
            return true;
        }
        if (at.equals(GladeStones.LARDER)) {
            MazeEvents.drawRations(level, who);
            return true;
        }
        if (at.equals(GladeStones.MAP)) {
            ModNetworking.sendMazeHub(who);
            level.playSound(null, at, SoundEvents.BOOK_PAGE_TURN,
                    SoundSource.BLOCKS, 0.9F, 1.0F);
            return true;
        }
        return false;
    }

    /**
     * Pins a living copy of a Runner's Chart to the table.
     *
     * <p>Copies of a vanilla map share their data, so the pinned sheet keeps
     * filling in as its Runner keeps walking - the Glade watches the picture
     * grow without anyone standing at the table. It hangs in an item frame,
     * which is the point: the group's knowledge becomes a physical thing that
     * lives in the safe ground, rather than dying in a pocket in a corridor.
     */
    private static void pinChart(ServerLevel level, ServerPlayer who) {
        if (MazeSkills.rankOf(level, who.getUUID(), "chartwright") < 1) {
            who.displayClientMessage(Component.literal(
                    "§7The table is for Chartwrights. §8Learn it at the stone that says Your Trade."), true);
            level.playSound(null, GladeStones.CHARTS, SoundEvents.BOOK_PAGE_TURN,
                    SoundSource.BLOCKS, 0.7F, 0.6F);
            return;
        }
        net.minecraft.world.item.ItemStack held = who.getMainHandItem();
        if (!held.is(net.minecraft.world.item.Items.FILLED_MAP)) {
            who.displayClientMessage(Component.literal(
                    "§7Hold your Runner's Chart to pin a copy."), true);
            return;
        }
        net.minecraft.world.item.ItemStack copy = held.copy();
        copy.setCount(1);
        copy.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,
                Component.literal("§bThe Glade's Chart §7— " + who.getGameProfile().getName()));
        BlockPos framePos = GladeStones.CHARTS.above();
        var frames = level.getEntitiesOfClass(net.minecraft.world.entity.decoration.ItemFrame.class,
                new net.minecraft.world.phys.AABB(framePos), f -> true);
        net.minecraft.world.entity.decoration.ItemFrame frame =
                frames.isEmpty() ? null : frames.get(0);
        if (frame == null) {
            frame = new net.minecraft.world.entity.decoration.ItemFrame(
                    level, framePos, Direction.UP);
            frame.setInvulnerable(true);
            level.addFreshEntity(frame);
        }
        frame.setItem(copy);
        level.playSound(null, GladeStones.CHARTS, SoundEvents.BOOK_PAGE_TURN,
                SoundSource.BLOCKS, 1.0F, 1.2F);
        for (ServerPlayer p : level.players()) {
            p.displayClientMessage(Component.literal("§b✦ "
                    + who.getGameProfile().getName()
                    + " pinned their chart to the table."), false);
        }
    }
}

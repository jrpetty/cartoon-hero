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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * Everything in the Glade you walk up to instead of a command you remember.
 *
 * <p>The trade sheet, the requisition slate, rolling a bandage and drawing a
 * ration all used to live behind a slash command. That is fine for an operator
 * and wrong for everybody else: somebody who has not been told the word will
 * never find the thing, and two of the four trades had their main ability behind
 * one.
 *
 * <p>So they are furniture, in a row along the back wall of the Longhouse, each
 * with a sign over it that says what it does. The commands still answer, but
 * nobody needs them.
 */
public final class MazeStations {

    private static final int Y = MazeData.FLOOR_Y;
    private static final int X = GladeBuilder.HALL_X + 1;
    private static final int Z = GladeBuilder.HALL_Z;

    private MazeStations() {
    }

    public static BlockPos skillsDesk() {
        return new BlockPos(X, Y + 1, Z + 2);
    }

    /** Where bandages are rolled, and where a Med-jack sees to somebody. */
    public static BlockPos medicalBench() {
        return new BlockPos(X, Y + 1, Z + 4);
    }

    public static BlockPos chartTable() {
        return new BlockPos(X, Y + 1, Z + 6);
    }

    /** Where the Track-hoes' harvest comes back out. */
    public static BlockPos larder() {
        return new BlockPos(X, Y + 1, Z + 8);
    }

    public static BlockPos orderDesk() {
        return new BlockPos(X, Y + 1, Z + 10);
    }

    static boolean isStation(BlockPos at) {
        // The sign is part of it, and so is the wall the sign is on: take that
        // down and the sign goes with it.
        return at.getX() >= X - 1 && at.getX() <= X && at.getZ() >= Z + 1 && at.getZ() <= Z + 11
                && at.getY() >= Y && at.getY() <= Y + 4;
    }

    static void build(ServerLevel level, Bulk.Writer w) {
        w.set(skillsDesk(), Blocks.LECTERN.defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST));
        w.set(medicalBench(), Blocks.LOOM.defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST));
        w.set(chartTable(), Blocks.CARTOGRAPHY_TABLE.defaultBlockState());
        w.set(larder(), Blocks.BARREL.defaultBlockState()
                .setValue(BlockStateProperties.FACING, Direction.EAST));
        w.set(orderDesk(), Blocks.SMITHING_TABLE.defaultBlockState());
        label(level, skillsDesk(), "§6§lYOUR TRADE", "§0What you have", "§0learned.");
        label(level, medicalBench(), "§4§lBANDAGES", "§0" + MazeBandage.STRING_COST + " string and",
                "§0" + MazeBandage.PAPER_COST + " paper.");
        label(level, chartTable(), "§1§lCHART TABLE", "§0Pin what you", "§0have walked.");
        label(level, larder(), "§2§lTHE LARDER", "§0Bread, while", "§0it lasts.");
        label(level, orderDesk(), "§6§lTHE SLATE", "§0What the Box", "§0brings up.");
    }

    private static void label(ServerLevel level, BlockPos desk, String... lines) {
        MazeSigns.wall(level, desk.above(2), Direction.EAST, lines[0], lines[1], lines[2], "§8right-click");
    }

    /**
     * Right-clicking one of them.
     *
     * @return true if this was a station, and the click has been handled
     */
    public static boolean onUse(ServerLevel level, ServerPlayer who, BlockPos clicked) {
        // Whichever part of it was clicked: the desk, or the sign over it.
        BlockPos at = clicked.getX() == X && clicked.getY() == Y + 3 ? clicked.below(2) : clicked;
        if (at.equals(skillsDesk())) {
            ModNetworking.sendSkills(who);
            level.playSound(null, at, SoundEvents.BOOK_PAGE_TURN,
                    SoundSource.BLOCKS, 0.9F, 1.0F);
            return true;
        }
        if (at.equals(orderDesk())) {
            if (MazeJobs.get(level).jobOf(who.getUUID()) == null) {
                // The slate is open to anybody, but it is worth saying: a trade
                // with nobody in it is a quota nobody fills.
                who.displayClientMessage(Component.literal(
                        "§7You have no trade yet. §8The board is by the bell."), true);
            }
            ModNetworking.sendOrders(who);
            level.playSound(null, at, SoundEvents.BOOK_PAGE_TURN,
                    SoundSource.BLOCKS, 0.9F, 0.8F);
            return true;
        }
        if (at.equals(chartTable())) {
            pinChart(level, who);
            return true;
        }
        if (at.equals(medicalBench())) {
            MazeEvents.useBench(level, who);
            return true;
        }
        if (at.equals(larder())) {
            MazeEvents.drawRations(level, who);
            return true;
        }
        if (at.equals(GladeBuilder.mapTable())) {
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
                    "§7The table is for Chartwrights. §8Learn it at the trade desk."), true);
            level.playSound(null, chartTable(), SoundEvents.BOOK_PAGE_TURN,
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
        BlockPos framePos = chartTable().above();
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
        level.playSound(null, chartTable(), SoundEvents.BOOK_PAGE_TURN,
                SoundSource.BLOCKS, 1.0F, 1.2F);
        for (ServerPlayer p : level.players()) {
            p.displayClientMessage(Component.literal("§b✦ "
                    + who.getGameProfile().getName()
                    + " pinned their chart to the table."), false);
        }
    }
}

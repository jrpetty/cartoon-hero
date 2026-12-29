package com.jrpetty.aztecabyss.maze;

import com.jrpetty.aztecabyss.worldgen.Deco;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.List;

/**
 * What the Glade had put by, carried across when the maze is raised again.
 *
 * <p>A new version of the maze is stamped over the old one, clearing and all, and
 * every chest in it used to go under with whatever was inside. Everything in the
 * Glade that holds anything is emptied into here first, and comes back in the
 * barrels along the back of the barn. Written to disk in between, because a build
 * can be interrupted.
 */
final class MazeSalvage extends SavedData {

    private static final String NAME = "aztecabyss_maze_salvage";

    private final List<ItemStack> kept = new ArrayList<>();

    private MazeSalvage() {
    }

    /** Empties every container standing in the Glade. */
    static void gather(ServerLevel level) {
        MazeSalvage store = get(level);
        int from = MazeData.gladeMinBlock() >> 4;
        int to = MazeData.gladeMaxBlock() >> 4;
        for (int cx = from; cx <= to; cx++) {
            for (int cz = from; cz <= to; cz++) {
                for (BlockEntity be : List.copyOf(level.getChunk(cx, cz).getBlockEntities().values())) {
                    BlockPos at = be.getBlockPos();
                    if (!(be instanceof Container box) || at.getY() <= 2
                            || !MazeData.inGlade(at.getX() / MazeData.CELL, at.getZ() / MazeData.CELL)) {
                        continue;
                    }
                    for (int i = 0; i < box.getContainerSize(); i++) {
                        ItemStack stack = box.getItem(i);
                        if (!stack.isEmpty()) {
                            store.keep(stack.copy());
                        }
                    }
                    box.clearContent();
                }
            }
        }
        store.setDirty();
    }

    private void keep(ItemStack stack) {
        for (ItemStack have : kept) {
            if (stack.isEmpty()) {
                return;
            }
            if (ItemStack.isSameItemSameComponents(have, stack)) {
                int move = Math.min(stack.getCount(), have.getMaxStackSize() - have.getCount());
                if (move > 0) {
                    have.grow(move);
                    stack.shrink(move);
                }
            }
        }
        if (!stack.isEmpty()) {
            kept.add(stack);
        }
    }

    /** Into the barn with it, as many barrels as it takes. */
    static void putBack(ServerLevel level) {
        MazeSalvage store = get(level);
        if (store.kept.isEmpty()) {
            return;
        }
        int next = 0;
        for (BlockPos at : GladeBuilder.stores()) {
            if (next >= store.kept.size()) {
                break;
            }
            if (!level.getBlockState(at).is(Blocks.BARREL)) {
                level.setBlock(at, Blocks.BARREL.defaultBlockState()
                        .setValue(BlockStateProperties.FACING, Direction.SOUTH), 2);
            }
            if (!(level.getBlockEntity(at) instanceof Container barrel)) {
                continue;
            }
            for (int i = 0; i < barrel.getContainerSize() && next < store.kept.size(); i++) {
                if (barrel.getItem(i).isEmpty()) {
                    barrel.setItem(i, store.kept.get(next++));
                }
            }
            barrel.setChanged();
        }
        // Eight hundred stacks fit. Anything past that goes on the floor of it.
        List<BlockPos> stores = GladeBuilder.stores();
        while (next < store.kept.size()) {
            BlockPos at = stores.get(Math.floorMod(Deco.hash(next, 1, 2, 3), 10)).south(3);
            Block.popResource(level, at, store.kept.get(next++));
        }
        store.kept.clear();
        store.setDirty();
        if (level.getServer() != null) {
            for (ServerPlayer p : level.getServer().getPlayerList().getPlayers()) {
                p.displayClientMessage(Component.literal(
                        "§6✦ The maze has been raised again. §7Everything the Glade had put by is in the barn."), false);
            }
        }
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (ItemStack stack : kept) {
            if (!stack.isEmpty()) {
                list.add(stack.save(registries));
            }
        }
        tag.put("Kept", list);
        return tag;
    }

    private static MazeSalvage load(CompoundTag tag, HolderLookup.Provider registries) {
        MazeSalvage out = new MazeSalvage();
        ListTag list = tag.getList("Kept", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            ItemStack.parse(registries, list.getCompound(i)).ifPresent(out.kept::add);
        }
        return out;
    }

    private static MazeSalvage get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(MazeSalvage::new, MazeSalvage::load, null), NAME);
    }
}

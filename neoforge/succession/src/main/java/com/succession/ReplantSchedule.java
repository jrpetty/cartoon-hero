package com.succession;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Felled trees waiting to grow back in one dimension. Saved with the world, so a restart
 * between felling and regrowth doesn't lose the sapling, and bounded, so a lumberjack
 * server can't grow it without limit.
 */
public final class ReplantSchedule extends SavedData {

    private static final String ID = SuccessionMod.MODID + "_replanting";
    /** Past this many pending replants, the oldest gives way. */
    public static final int CAPACITY = 4096;

    public record Pending(BlockPos pos, Block sapling, long due) {}

    /** Keyed by packed position, in the order they were scheduled. */
    private final LinkedHashMap<Long, Pending> pending = new LinkedHashMap<>();

    public static ReplantSchedule get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new SavedData.Factory<>(ReplantSchedule::new, ReplantSchedule::load), ID);
    }

    public void schedule(BlockPos pos, Block sapling, long due) {
        // Re-felling a spot restarts its clock and moves it to the back of the line.
        pending.remove(pos.asLong());
        pending.put(pos.asLong(), new Pending(pos.immutable(), sapling, due));
        Iterator<Long> oldest = pending.keySet().iterator();
        while (pending.size() > CAPACITY) {
            oldest.next();
            oldest.remove();
        }
        setDirty();
    }

    public int size() {
        return pending.size();
    }

    public Optional<Pending> at(BlockPos pos) {
        return Optional.ofNullable(pending.get(pos.asLong()));
    }

    /**
     * Removes and returns every replant due by {@code now} whose spot is {@code loaded}.
     * Ones in unloaded chunks wait for the chunk to come back rather than loading it.
     */
    public List<Pending> takeDue(long now, Predicate<BlockPos> loaded) {
        List<Pending> due = new ArrayList<>();
        Iterator<Pending> it = pending.values().iterator();
        while (it.hasNext()) {
            Pending p = it.next();
            if (p.due() <= now && loaded.test(p.pos())) {
                due.add(p);
                it.remove();
            }
        }
        if (!due.isEmpty()) {
            setDirty();
        }
        return due;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (Pending p : pending.values()) {
            CompoundTag entry = new CompoundTag();
            entry.putLong("pos", p.pos().asLong());
            entry.putString("sapling", BuiltInRegistries.BLOCK.getKey(p.sapling()).toString());
            entry.putLong("due", p.due());
            list.add(entry);
        }
        tag.put("pending", list);
        return tag;
    }

    public static ReplantSchedule load(CompoundTag tag, HolderLookup.Provider registries) {
        ReplantSchedule schedule = new ReplantSchedule();
        ListTag list = tag.getList("pending", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            ResourceLocation id = ResourceLocation.tryParse(entry.getString("sapling"));
            // A sapling from a mod that has since been removed is dropped, not planted as air.
            Optional<Block> sapling = id == null ? Optional.empty() : BuiltInRegistries.BLOCK.getOptional(id);
            if (sapling.isPresent()) {
                BlockPos pos = BlockPos.of(entry.getLong("pos"));
                schedule.pending.put(pos.asLong(), new Pending(pos, sapling.get(), entry.getLong("due")));
            }
        }
        return schedule;
    }
}

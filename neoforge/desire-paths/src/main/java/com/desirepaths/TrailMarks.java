package com.desirepaths;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.attachment.IAttachmentHolder;
import net.neoforged.neoforge.attachment.IAttachmentSerializer;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * A chunk's memory of footsteps: every block in it the mod is wearing or has worn.
 *
 * <p>It is attached to the chunk and saved inside it, rather than kept in one
 * world-wide table, so it loads and unloads with the ground it describes,
 * survives restarts, can never outgrow the chunks that exist, and disappears
 * if the chunk is ever deleted or regenerated.
 */
final class TrailMarks {

    /**
     * More than a chunk's whole surface, so it never binds in play; it only
     * stops pathological builds (stacked grass floors) from growing a chunk's
     * save without limit. Footsteps that never wore anything fade within a
     * reclaim delay, freeing room again.
     */
    static final int MAX_MARKS = 1024;

    static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, DesirePaths.MODID);

    static final Supplier<AttachmentType<TrailMarks>> TYPE = ATTACHMENTS.register("trail_marks",
            () -> AttachmentType.builder(TrailMarks::new).serialize(new Serializer()).build());

    /** One worn (or wearing) block. */
    static final class Mark {
        /** The block as first found; the stage-0 end of its wear chain. */
        final BlockState origin;
        int stage;
        /** Wear banked toward the next stage, in hundredths of a footfall. */
        int wear;
        /** The chunk's inhabited time when last trodden on. */
        long lastTrod;

        Mark(BlockState origin, int stage, int wear, long lastTrod) {
            this.origin = origin;
            this.stage = stage;
            this.wear = wear;
            this.lastTrod = lastTrod;
        }
    }

    /** Keyed by {@link #key}; only ever touched on the server thread. */
    final Int2ObjectOpenHashMap<Mark> marks = new Int2ObjectOpenHashMap<>();

    /**
     * The chunk clock when the chunk was last flagged for saving because time
     * passed. Not saved: it only spaces those flags out.
     */
    long checkpoint;

    /** Packs a block's position within its chunk: y in the high bits, then x, then z. */
    static int key(BlockPos pos) {
        return pos.getY() << 8 | (pos.getX() & 15) << 4 | pos.getZ() & 15;
    }

    static BlockPos pos(ChunkPos chunk, int key) {
        return new BlockPos(chunk.getMinBlockX() + (key >> 4 & 15), key >> 8, chunk.getMinBlockZ() + (key & 15));
    }

    /**
     * Saves marks as a palette of origin states plus parallel arrays, which keeps
     * a chunk full of path compact and quick to write on every autosave.
     */
    private static final class Serializer implements IAttachmentSerializer<CompoundTag, TrailMarks> {

        @Override
        public @Nullable CompoundTag write(TrailMarks trails, HolderLookup.Provider provider) {
            if (trails.marks.isEmpty()) {
                return null;
            }
            int size = trails.marks.size();
            int[] keys = new int[size];
            int[] stages = new int[size];
            int[] wear = new int[size];
            long[] trod = new long[size];
            Object2IntOpenHashMap<BlockState> paletteIndex = new Object2IntOpenHashMap<>();
            ListTag palette = new ListTag();

            int i = 0;
            for (Int2ObjectMap.Entry<Mark> entry : trails.marks.int2ObjectEntrySet()) {
                Mark mark = entry.getValue();
                int index = paletteIndex.getOrDefault(mark.origin, -1);
                if (index < 0) {
                    index = palette.size();
                    palette.add(NbtUtils.writeBlockState(mark.origin));
                    paletteIndex.put(mark.origin, index);
                }
                keys[i] = entry.getIntKey();
                stages[i] = index << 8 | mark.stage;
                wear[i] = mark.wear;
                trod[i] = mark.lastTrod;
                i++;
            }

            CompoundTag tag = new CompoundTag();
            tag.put("palette", palette);
            tag.putIntArray("pos", keys);
            tag.putIntArray("stage", stages);
            tag.putIntArray("wear", wear);
            tag.putLongArray("trod", trod);
            return tag;
        }

        @Override
        public TrailMarks read(IAttachmentHolder holder, CompoundTag tag, HolderLookup.Provider provider) {
            HolderGetter<Block> blocks = provider.lookupOrThrow(Registries.BLOCK);
            ListTag paletteTag = tag.getList("palette", Tag.TAG_COMPOUND);
            List<BlockState> palette = new ArrayList<>(paletteTag.size());
            for (int i = 0; i < paletteTag.size(); i++) {
                palette.add(NbtUtils.readBlockState(blocks, paletteTag.getCompound(i)));
            }

            int[] keys = tag.getIntArray("pos");
            int[] stages = tag.getIntArray("stage");
            int[] wear = tag.getIntArray("wear");
            long[] trod = tag.getLongArray("trod");
            int size = Math.min(Math.min(keys.length, stages.length), Math.min(wear.length, trod.length));

            TrailMarks trails = new TrailMarks();
            for (int i = 0; i < size; i++) {
                int index = stages[i] >>> 8;
                int stage = stages[i] & 0xFF;
                BlockState origin = index < palette.size() ? palette.get(index) : null;
                // An origin that reads back as air belonged to a block that no longer
                // exists (a removed mod); with nothing to restore, the mark is dropped.
                if (origin != null && !origin.isAir() && stage <= Ground.maxStage(origin)) {
                    trails.marks.put(keys[i], new Mark(origin, stage, wear[i], trod[i]));
                }
            }
            return trails;
        }
    }
}

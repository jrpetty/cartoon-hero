package com.voxelia.mmo.skill;

import com.mojang.serialization.Codec;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;

import java.util.Arrays;

/**
 * The blocks in one chunk that a player placed, as packed block positions. Stored
 * on the chunk (so it saves and unloads with it) and only for blocks that would pay
 * XP when broken — breaking one of these pays nothing, which closes the classic
 * place-and-break farm.
 */
public final class PlacedBlocks {
    public static final Codec<PlacedBlocks> CODEC = Codec.LONG_STREAM.xmap(
        stream -> new PlacedBlocks(stream.toArray()),
        placed -> Arrays.stream(placed.positions.toLongArray()));

    private final LongOpenHashSet positions;

    public PlacedBlocks() {
        this.positions = new LongOpenHashSet();
    }

    private PlacedBlocks(long[] packed) {
        this.positions = new LongOpenHashSet(packed);
    }

    /** Returns true if the position wasn't already recorded. */
    public boolean add(long packedPos) { return positions.add(packedPos); }

    /** Returns true if the position was recorded (and now isn't). */
    public boolean remove(long packedPos) { return positions.remove(packedPos); }

    public boolean contains(long packedPos) { return positions.contains(packedPos); }

    public boolean isEmpty() { return positions.isEmpty(); }

    public int size() { return positions.size(); }
}

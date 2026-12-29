package com.jrpetty.mobtrumps;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.UUID;

/**
 * The game being played on a dueling table, for everyone standing round it.
 *
 * <p>Only what the players themselves have already seen: a card's mob appears
 * here when its round is revealed, never before. Nothing is saved with the
 * world — a show belongs to a running game, and every state carries the tick
 * it goes stale at, so a table can never be left haunted by one that ended
 * badly.
 */
public class DuelingTableBlockEntity extends BlockEntity {

    public static final int WAITING = -1;

    private String leftMob = "";
    private String rightMob = "";
    private String leftName = "";
    private String rightName = "";
    private int leftCards;
    private int rightCards;
    /** Who took the round shown: 0 left, 1 right, 2 neither, {@link #WAITING} before it is played. */
    private int winner = WAITING;
    private boolean over;
    private long until;
    private long since;
    /** Whose game is up here; server side only. Two games at one table must not flicker between them. */
    private UUID owner;

    public DuelingTableBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.DUELING_TABLE_BE.get(), pos, state);
    }

    public boolean showing() {
        return level != null && level.getGameTime() < until;
    }

    public String leftMob() { return leftMob; }
    public String rightMob() { return rightMob; }
    public String leftName() { return leftName; }
    public String rightName() { return rightName; }
    public int leftCards() { return leftCards; }
    public int rightCards() { return rightCards; }
    public int winner() { return winner; }
    public boolean over() { return over; }
    /** The game tick this state began on. */
    public long since() { return since; }

    /** Whether this player's game may use the table: nobody else's is on it. */
    boolean freeFor(UUID player) {
        return owner == null || owner.equals(player) || over || !showing();
    }

    void show(UUID owner, String leftName, int leftCards, String leftMob, String rightName, int rightCards, String rightMob,
              int winner, boolean over, int ticks) {
        this.owner = owner;
        this.leftName = leftName;
        this.leftCards = leftCards;
        this.leftMob = leftMob;
        this.rightName = rightName;
        this.rightCards = rightCards;
        this.rightMob = rightMob;
        this.winner = winner;
        this.over = over;
        this.since = level == null ? 0 : level.getGameTime();
        this.until = since + ticks;
        push();
    }

    void hide() {
        owner = null;
        if (until != 0) {
            until = 0;
            push();
        }
    }

    private void push() {
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        leftName = tag.getString("LeftName");
        rightName = tag.getString("RightName");
        leftMob = tag.getString("LeftMob");
        rightMob = tag.getString("RightMob");
        leftCards = tag.getInt("LeftCards");
        rightCards = tag.getInt("RightCards");
        winner = tag.contains("Winner") ? tag.getInt("Winner") : WAITING;
        over = tag.getBoolean("Over");
        since = tag.getLong("Since");
        until = tag.getLong("Until");
        if (level != null && level.isClientSide) {
            // a table placed before tables had anything to show was built into
            // its chunk without one; rebuilding the section is what lets the
            // renderer find it
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_ALL);
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putString("LeftName", leftName);
        tag.putString("RightName", rightName);
        tag.putString("LeftMob", leftMob);
        tag.putString("RightMob", rightMob);
        tag.putInt("LeftCards", leftCards);
        tag.putInt("RightCards", rightCards);
        tag.putInt("Winner", winner);
        tag.putBoolean("Over", over);
        tag.putLong("Since", since);
        tag.putLong("Until", until);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}

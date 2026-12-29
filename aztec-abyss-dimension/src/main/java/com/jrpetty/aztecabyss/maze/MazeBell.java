package com.jrpetty.aztecabyss.maze;

import com.jrpetty.aztecabyss.config.AbyssConfig;
import com.jrpetty.aztecabyss.worldgen.Bulk;
import com.jrpetty.aztecabyss.worldgen.Deco;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BellAttachType;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * The bell, and the last two minutes.
 *
 * <p>The doors closing was a single line of chat sixty seconds out. If you were
 * deep in the maze with something chasing you, that line arrived, scrolled, and
 * was gone - and the next thing you knew about the deadline was the sound of it
 * sealing. A warning you can miss is not a warning, and the one deadline in this
 * mode that kills people was the one thing it said quietest.
 *
 * <p>So the Glade has a bell, and for the last two minutes of every day it
 * tolls. It is not a message. It is a sound that arrives whether you are looking
 * at the screen or not, from a place you know the direction of.
 *
 * <h2>Why it speeds up</h2>
 *
 * <p>Every ten seconds at first, every five inside a minute, every second inside
 * twenty. The cadence is the information: you do not have to count, because the
 * gaps tell you how bad it is. A metronome that never changes is something you
 * stop hearing after the second toll.
 *
 * <h2>Why it is quieter far away</h2>
 *
 * <p>Played at each listener rather than at the tower, so it genuinely reaches
 * the far corners of a 576-block map - but scaled by how far out they are, and
 * pitched down with distance. Somebody in the clearing hears a bell rung nearby;
 * somebody forty cells out hears something deep and far off that they have to
 * stop and listen for. Both of them know exactly what it is.
 */
public final class MazeBell {

    private static final int Y = MazeData.FLOOR_Y;
    /** Across the clearing from the fire, on the way to the Longhouse. */
    private static final int TOWER_X = MazeData.SPAWN_X - 10;
    private static final int TOWER_Z = MazeData.SPAWN_Z;

    /** The last second the bell was rung on, so one toll is one toll. */
    private static int lastTolledAt = -1;

    private MazeBell() {
    }

    public static void reset() {
        lastTolledAt = -1;
    }

    public static BlockPos bell() {
        return new BlockPos(TOWER_X, Y + 5, TOWER_Z);
    }

    /**
     * Four posts and a roof, with the bell hung under it.
     *
     * <p>Tall and lit, so that "head for the bell" works as a direction at night.
     */
    static void build(ServerLevel level, Bulk.Writer w) {
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                int far = Math.max(Math.abs(dx), Math.abs(dz));
                boolean corner = Math.abs(dx) == 1 && Math.abs(dz) == 1;
                int x = TOWER_X + dx;
                int z = TOWER_Z + dz;
                if (far < 2 || Math.abs(dx) + Math.abs(dz) < 4) {
                    w.set(x, Y, z, (far == 2 ? Blocks.COBBLESTONE : Blocks.STONE_BRICKS).defaultBlockState());
                }
                if (corner) {
                    w.set(x, Y + 1, z, Blocks.COBBLESTONE.defaultBlockState());
                    w.column(x, z, Y + 2, Y + 6, MazeStone.upright(Blocks.STRIPPED_DARK_OAK_LOG));
                } else if (far == 1) {
                    w.set(x, Y + 6, z, MazeStone.lying(Blocks.STRIPPED_DARK_OAK_LOG,
                            dz != 0 ? Direction.Axis.X : Direction.Axis.Z));
                }
                BlockState slab = Deco.slab(Blocks.DARK_OAK_SLAB, false);
                BlockState board = Blocks.DARK_OAK_PLANKS.defaultBlockState();
                w.set(x, Y + 7, z, far == 2 ? slab : board);
                if (far < 2) {
                    w.set(x, Y + 8, z, far == 1 ? slab : board);
                }
            }
        }
        w.set(TOWER_X, Y + 6, TOWER_Z, MazeStone.lying(Blocks.STRIPPED_DARK_OAK_LOG, Direction.Axis.X));
        w.set(bell(), Blocks.BELL.defaultBlockState()
                .setValue(BlockStateProperties.BELL_ATTACHMENT, BellAttachType.CEILING)
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST));
        w.set(TOWER_X, Y + 6, TOWER_Z - 2, MazeStone.lying(Blocks.STRIPPED_DARK_OAK_LOG, Direction.Axis.Z));
        w.set(TOWER_X, Y + 6, TOWER_Z + 2, MazeStone.lying(Blocks.STRIPPED_DARK_OAK_LOG, Direction.Axis.Z));
        w.set(TOWER_X, Y + 5, TOWER_Z - 2, Deco.hangingLantern(false));
        w.set(TOWER_X, Y + 5, TOWER_Z + 2, Deco.hangingLantern(false));
        MazeSigns.wall(level, new BlockPos(TOWER_X + 2, Y + 2, TOWER_Z + 1), Direction.EAST,
                "§6§lTHE BELL", "§0Sneak and ring it", "§0to call a race", "§0to the way out.");
    }

    /** Any of the tower. */
    static boolean isTower(BlockPos at) {
        return Math.abs(at.getX() - TOWER_X) <= 2 && Math.abs(at.getZ() - TOWER_Z) <= 2
                && at.getY() >= Y && at.getY() <= Y + 8;
    }

    /**
     * Everybody to the line, from the bell.
     *
     * <p>Only with everybody home. The line is in the Box, and a race that could be
     * called with somebody out there would be a rope to pull them in on.
     */
    static void callRace(ServerLevel level, ServerPlayer who) {
        String no = null;
        if (MazeRace.isActive()) {
            if (!MazeRace.isRunning(level)) {
                return;
            }
            level.playSound(null, bell(), SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 2.0F, 0.7F);
            MazeRace.stop(level, "called off by " + who.getGameProfile().getName());
            return;
        }
        MazeClock clock = MazeClock.get(level);
        int runners = 0;
        for (ServerPlayer p : level.players()) {
            if (p.isSpectator() || !p.isAlive()) {
                continue;
            }
            runners++;
            if (!MazeData.inGlade(p.getBlockX() / MazeData.CELL, p.getBlockZ() / MazeData.CELL)) {
                no = "§7Not while " + p.getGameProfile().getName() + " is out there.";
            }
        }
        if (clock.isNight()) {
            no = "§7The doors are shut. §8Race in the morning.";
        } else if (runners < 2) {
            no = "§7A race takes two.";
        }
        if (no != null) {
            who.displayClientMessage(Component.literal(no), true);
            return;
        }
        level.playSound(null, bell(), SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 2.0F, 1.4F);
        for (ServerPlayer p : level.players()) {
            p.displayClientMessage(Component.literal(
                    "§6┰ " + who.getGameProfile().getName() + " has called a race. §7First to the way out."), false);
        }
        MazeRace.start(level);
    }

    // ------------------------------------------------------------------

    /** Seconds until the doors seal, or -1 if they are already shut. */
    private static int secondsToSeal(MazeClock clock) {
        if (clock.isNight()) {
            return -1;
        }
        return (MazeClock.dayTicks() - clock.phase()) / 20;
    }

    /**
     * Should the bell sound on this second?
     *
     * <p>The gaps are the message. Ten seconds apart is "you have time", five is
     * "start heading back", every second is "run".
     */
    private static boolean tollsOn(int left) {
        if (left > 60) {
            return left % 10 == 0;
        }
        if (left > 20) {
            return left % 5 == 0;
        }
        return true;
    }

    /**
     * Rings it, once a second at most, for the last stretch of the day.
     *
     * <p>Called from the per-second block of the runtime tick. Guarded on the
     * second it last rang rather than on a boolean, so a server restart mid-toll
     * cannot leave the bell silent for the rest of the day.
     */
    public static void tick(ServerLevel level, MazeClock clock) {
        int window = AbyssConfig.MAZE_BELL_SECONDS.get();
        if (window <= 0) {
            return;
        }
        int left = secondsToSeal(clock);
        if (left < 0 || left > window) {
            return;
        }
        if (left == lastTolledAt || !tollsOn(left)) {
            return;
        }
        lastTolledAt = left;

        for (ServerPlayer p : level.players()) {
            double dx = p.getX() - MazeData.SPAWN_X;
            double dz = p.getZ() - MazeData.SPAWN_Z;
            double away = Math.sqrt(dx * dx + dz * dz);
            // Half the map away is as far as it gets; past that it does not get
            // any fainter, because a bell you cannot hear at all is the bug this
            // is fixing.
            double reach = Math.min(1.0, away / (MazeData.SPAN / 2.0));

            float volume = (float) (1.7 - 1.2 * reach);
            // Deeper the further out you are. The same bell, heard across a lot
            // of stone.
            float pitch = (float) (1.0 - 0.35 * reach);
            if (left <= 20) {
                // The last twenty seconds ring a shade higher and harder. It is
                // the same bell being rung by somebody who has started to panic.
                volume += 0.4F;
                pitch += 0.12F;
            }
            level.playSound(null, p.blockPosition(), SoundEvents.BELL_BLOCK,
                    SoundSource.BLOCKS, volume, pitch);

            // The count itself, but only for the people it is actually about.
            // Somebody standing in the clearing does not need a countdown.
            if (!MazeData.inGlade(p.blockPosition().getX() / MazeData.CELL,
                    p.blockPosition().getZ() / MazeData.CELL)) {
                p.displayClientMessage(Component.literal(
                        (left <= 20 ? "§c§l" : "§6") + "┰ THE DOORS — "
                                + (left / 60) + ":" + (left % 60 < 10 ? "0" : "") + (left % 60)), true);
            }
        }
    }
}

package com.jrpetty.aztecabyss.maze;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * Every sign the maze puts up.
 *
 * <p>All of them waxed. An unwaxed sign opens its editor for whoever clicks it,
 * which on a sign that says "right-click" is the wrong thing to happen.
 */
final class MazeSigns {

    private MazeSigns() {
    }

    /** A sign on the block behind it. Up to four lines. */
    static void wall(ServerLevel level, BlockPos at, Direction facing, String... lines) {
        wall(level, at, facing, Blocks.OAK_WALL_SIGN, false, lines);
    }

    static void wall(ServerLevel level, BlockPos at, Direction facing, Block kind, boolean lit, String... lines) {
        level.setBlock(at, kind.defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, facing), 2);
        write(level, at, lit, lines);
    }

    /** A sign on a post, written on both sides. {@code turn} is sixteenths round from south. */
    static void standing(ServerLevel level, BlockPos at, int turn, String... lines) {
        level.setBlock(at, Blocks.OAK_SIGN.defaultBlockState()
                .setValue(BlockStateProperties.ROTATION_16, turn), 2);
        write(level, at, false, lines);
        if (level.getBlockEntity(at) instanceof SignBlockEntity sign) {
            sign.setText(sign.getFrontText(), false);
        }
    }

    /** Rewrites a sign that is already up, front only. */
    static void write(ServerLevel level, BlockPos at, boolean lit, String... lines) {
        if (!(level.getBlockEntity(at) instanceof SignBlockEntity sign)) {
            return;
        }
        sign.updateText(text -> {
            for (int i = 0; i < 4; i++) {
                text = text.setMessage(i, Component.literal(i < lines.length ? lines[i] : ""));
            }
            return text.setHasGlowingText(lit);
        }, true);
        sign.setWaxed(true);
    }
}

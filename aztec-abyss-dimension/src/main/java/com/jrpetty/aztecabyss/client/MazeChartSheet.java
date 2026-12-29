package com.jrpetty.aztecabyss.client;

import com.jrpetty.aztecabyss.maze.DeadGlade;
import com.jrpetty.aztecabyss.maze.GrieverHoles;
import com.jrpetty.aztecabyss.maze.MazeBuilder;
import com.jrpetty.aztecabyss.maze.MazeData;
import com.jrpetty.aztecabyss.maze.MazePlan;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;

import java.util.BitSet;

/**
 * The chart, drawn as a map: walls, corridors and all.
 *
 * <p>It used to be a grid of coloured squares, one to a cell, which told you
 * where somebody had been and nothing about how they had got there. A chart you
 * cannot plan a route on is a scoreboard. So every cell anybody has walked is
 * drawn with the openings it really has, off the same plan the walls themselves
 * were built from, and a wall that moves is drawn as one that moves.
 *
 * <p>Painted once into a texture when the sheet is opened. Nine thousand cells
 * is a great many rectangles to be drawing sixty times a second.
 */
final class MazeChartSheet {

    /** Pixels to a cell. The outer ring of them is wall. */
    private static final int CELL = 8;
    static final int SIZE = MazeData.GRID * CELL;

    private static final int UNKNOWN = 0xFF0C0B12;
    private static final int STONE = 0xFF050508;
    private static final int GRASS = 0xFF24402A;
    private static final int AMBER = 0xFFE0A040;

    private final ResourceLocation id;
    /** How much of each section the Glade has walked, in per cent. */
    final int[] known = new int[MazePlan.SECTIONS];

    MazeChartSheet(BitSet glade, BitSet mine, BitSet marks) {
        MazeData.load();
        NativeImage image = new NativeImage(SIZE, SIZE, false);
        int[] total = new int[MazePlan.SECTIONS];
        for (int cz = 0; cz < MazeData.GRID; cz++) {
            for (int cx = 0; cx < MazeData.GRID; cx++) {
                int i = cz * MazeData.GRID + cx;
                boolean seen = glade.get(i) || mine.get(i);
                if (MazeData.inGlade(cx, cz)) {
                    clearing(image, cx, cz);
                    continue;
                }
                int section = MazeBuilder.sectionOf(cx, cz);
                boolean camp = DeadGlade.coversCell(cx, cz);
                if (!camp) {
                    total[section]++;
                    known[section] += seen ? 1 : 0;
                }
                cell(image, cx, cz, camp ? 0xFF8A8C80 : MazePlan.hue(section), seen, mine.get(i), camp, glade, mine);
                if (marks.get(i)) {
                    box(image, cx * CELL + 2, cz * CELL + 2, 4, 4, 0xFFF0C75A);
                }
            }
        }
        for (int i = 0; i < GrieverHoles.COUNT; i++) {
            BlockPos hole = GrieverHoles.hole(i);
            int cx = hole.getX() / MazeData.CELL;
            int cz = hole.getZ() / MazeData.CELL;
            if (glade.get(cz * MazeData.GRID + cx) || mine.get(cz * MazeData.GRID + cx)) {
                box(image, cx * CELL + 1, cz * CELL + 1, 6, 6, 0xFF7A1C18);
                box(image, cx * CELL + 2, cz * CELL + 2, 4, 4, 0xFF050305);
            }
        }
        for (int s = 0; s < total.length; s++) {
            known[s] = total[s] == 0 ? 0 : known[s] * 100 / total[s];
        }
        DynamicTexture texture = new DynamicTexture(image);
        texture.setFilter(true, false);
        id = Minecraft.getInstance().getTextureManager().register("aztecabyss_maze_chart", texture);
    }

    private static void clearing(NativeImage image, int cx, int cz) {
        box(image, cx * CELL, cz * CELL, CELL, CELL, GRASS);
        boolean n = cz == MazeData.GLADE_MIN_CELL;
        boolean s = cz == MazeData.GLADE_MAX_CELL;
        boolean w = cx == MazeData.GLADE_MIN_CELL;
        boolean e = cx == MazeData.GLADE_MAX_CELL;
        int wall = 0xFF6E7C70;
        if (n) {
            box(image, cx * CELL, cz * CELL, CELL, 2, wall);
        }
        if (s) {
            box(image, cx * CELL, cz * CELL + CELL - 2, CELL, 2, wall);
        }
        if (w) {
            box(image, cx * CELL, cz * CELL, 2, CELL, wall);
        }
        if (e) {
            box(image, cx * CELL + CELL - 2, cz * CELL, 2, CELL, wall);
        }
    }

    private static void cell(NativeImage image, int cx, int cz, int hue, boolean seen, boolean yours, boolean camp,
                             BitSet glade, BitSet mine) {
        int x = cx * CELL;
        int y = cz * CELL;
        if (!seen) {
            // A breath of the section's colour, so the eight wedges are there
            // to be filled in from the first time anybody opens it.
            box(image, x, y, CELL, CELL, UiKit.lerp(UNKNOWN, hue, 0.045f));
            return;
        }
        boolean road = !camp && MazePlan.roadAt(cx, cz) > 0;
        int floor = UiKit.lerp(STONE, hue, yours ? 0.88f : 0.40f);
        if (road) {
            floor = UiKit.lerp(floor, 0xFFFFFFFF, yours ? 0.35f : 0.18f);
        }
        box(image, x, y, CELL, CELL, STONE);
        box(image, x + 1, y + 1, CELL - 2, CELL - 2, floor);
        int[][] ways = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int[] d : ways) {
            int nx = cx + d[0];
            int nz = cz + d[1];
            boolean open = camp && DeadGlade.coversCell(nx, nz) || MazeData.isOpen(cx, cz, nx, nz, null)
                    || door(cx, cz, nx, nz);
            boolean moves = !open && MazeData.toggleBetween(cx, cz, nx, nz) != null;
            if (!open && !moves) {
                continue;
            }
            int edge = open ? floor : AMBER;
            int from = open ? 1 : 3;
            int long_ = open ? CELL - 2 : 2;
            int ex = d[0] > 0 ? x + CELL - 1 : d[0] < 0 ? x : x + from;
            int ey = d[1] > 0 ? y + CELL - 1 : d[1] < 0 ? y : y + from;
            box(image, ex, ey, d[0] != 0 ? 1 : long_, d[1] != 0 ? 1 : long_, edge);
        }
    }

    /** Whether this is the way through one of the Glade's four doors. */
    private static boolean door(int cx, int cz, int nx, int nz) {
        if (!MazeData.inGlade(nx, nz)) {
            return false;
        }
        for (int[] d : MazeBuilder.DOOR_CELLS) {
            if (d[0] == cx && d[1] == cz) {
                return true;
            }
        }
        return false;
    }

    private static void box(NativeImage image, int x, int y, int w, int h, int argb) {
        int abgr = argb & 0xFF00FF00 | (argb & 0xFF) << 16 | argb >> 16 & 0xFF;
        for (int py = y; py < y + h; py++) {
            for (int px = x; px < x + w; px++) {
                image.setPixelRGBA(px, py, abgr);
            }
        }
    }

    void draw(GuiGraphics g, int x, int y, int side) {
        g.blit(id, x, y, side, side, 0.0f, 0.0f, SIZE, SIZE, SIZE, SIZE);
    }

    void close() {
        Minecraft.getInstance().getTextureManager().release(id);
    }
}

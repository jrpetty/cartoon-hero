package com.jrpetty.mobtrumps.game;

import com.jrpetty.mobtrumps.game.BattleLayout.Rect;

/**
 * Where everything on the dueling table's home screen goes.
 *
 * <p>Two panels of four rows each. The first row is the main event — three
 * difficulties on one side, three match lengths on the other — then one row for
 * what the mode builds toward, then the four side games two by two. It used to
 * be seven full-width buttons a side, which at the size most people play left
 * eleven pixels for each: less than the text needs.
 *
 * <p>Pure arithmetic, so the harness can sweep every window size.
 */
public final class BenchLayout {

    public static final int TOP = 52;
    public static final int DECK_H = 44;
    public static final int HEAD_H = 15;
    public static final int GAP = 3;
    public static final int ROWS = 4;
    /** A label and nothing else; below this text would leave its button. */
    public static final int MIN_ROW = 13;
    public static final int MAX_ROW = 46;
    /** From here up a button has room for a second line. */
    public static final int TWO_LINES = 22;

    public record Layout(Rect left, Rect right, Rect deck, int rowH) {

        /** Button {@code i} of {@code n} across row {@code row} of a panel. */
        public Rect tile(Rect panel, int row, int i, int n) {
            int inner = panel.w() - 12;
            int x0 = panel.x() + 6 + (inner + GAP) * i / n;
            int x1 = panel.x() + 6 + (inner + GAP) * (i + 1) / n - GAP;
            return new Rect(x0, panel.y() + HEAD_H + 4 + row * (rowH + GAP), x1 - x0, rowH);
        }
    }

    private BenchLayout() {
    }

    public static Layout solve(int width, int height) {
        int panelW = Math.min(Math.max(440, width * 3 / 5), Math.min(560, width - 16));
        int colW = (panelW - 10) / 2;
        int x = (width - panelW) / 2;
        Rect deck = new Rect(x, height - 15 - DECK_H, panelW, DECK_H);
        int room = deck.y() - 5 - TOP;
        int rowH = Math.max(MIN_ROW, Math.min(MAX_ROW,
                (room - HEAD_H - 4 - 5 - (ROWS - 1) * GAP) / ROWS));
        int panelH = HEAD_H + 4 + ROWS * rowH + (ROWS - 1) * GAP + 5;
        return new Layout(new Rect(x, TOP, colW, panelH),
                new Rect(x + panelW - colW, TOP, colW, panelH), deck, rowH);
    }
}

#!/usr/bin/env python3
"""Draw the dueling table's top: a dark wood rim, green felt with a gold
pinline, and a pair of face-down cards across a centre mark.

    python3 tools/gentable.py
"""
import os
import random

from PIL import Image

OUT = os.path.join(os.path.dirname(__file__), "..", "src/main/resources/assets/mobtrumps/textures/block")
S = 32

WOOD = [(66, 43, 21), (58, 37, 18), (74, 49, 25), (52, 33, 16)]
FELT = [(31, 112, 82), (28, 104, 76), (34, 119, 88), (30, 108, 79)]
GOLD, GOLD_DIM = (214, 176, 92), (150, 118, 58)
BACK, BACK_LIT, IVORY, GREEN = (43, 31, 84), (66, 38, 92), (240, 234, 218), (98, 190, 88)


def main():
    rng = random.Random(7)
    im = Image.new("RGBA", (S, S))
    px = im.load()
    for y in range(S):
        for x in range(S):
            edge = min(x, y, S - 1 - x, S - 1 - y)
            if edge < 3:
                # planks running along each side, so the corners read as joints
                along = x if min(y, S - 1 - y) < 3 else y
                c = WOOD[(along // 5 + edge) % len(WOOD)]
                if edge == 0:
                    c = tuple(max(0, v - 16) for v in c)
            elif edge == 3:
                c = GOLD if (x + y) % 5 else GOLD_DIM
            elif edge == 4:
                c = (20, 78, 57)  # the rim's shadow on the cloth
            else:
                c = FELT[rng.randrange(len(FELT))]
            px[x, y] = (*c, 255)

    def card(cx, cy):
        for y in range(9):
            for x in range(7):
                rim = x in (0, 6) or y in (0, 8)
                c = IVORY if rim else BACK if (x + y) % 2 else BACK_LIT
                px[cx + x, cy + y] = (*c, 255)
            px[cx + 7, cy + y] = (18, 70, 51, 255)
        for x in range(7):
            px[cx + x, cy + 9] = (18, 70, 51, 255)
        for dx, dy, c in ((3, 3, GOLD), (2, 4, GOLD), (4, 4, GOLD), (3, 5, GOLD), (3, 4, GREEN)):
            px[cx + dx, cy + dy] = (*c, 255)

    card(7, 11)
    card(18, 11)
    os.makedirs(OUT, exist_ok=True)
    im.save(os.path.join(OUT, "dueling_table_top.png"))


if __name__ == "__main__":
    main()

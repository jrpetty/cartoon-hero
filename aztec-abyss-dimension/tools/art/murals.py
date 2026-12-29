"""The eight murals on the Temple's wall, one block to the pixel.

Six are the gods' own portraits (textures/gui/god), and two are the Fifth Sun
as a calendar stone, drawn here. Each colour becomes the nearest solid block,
and the result is written out as Java, because a wall that is built with the
world has to come from the jar and not from a resource pack.

    python3 tools/art/murals.py [preview.png]
"""
import math
import os
import sys

from PIL import Image, ImageDraw

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.join(HERE, '..', '..')
GODS = os.path.join(ROOT, 'src/main/resources/assets/aztecabyss/textures/gui/god')
OUT = os.path.join(ROOT, 'src/main/java/com/jrpetty/aztecabyss/worldgen/MuralArt.java')
SIZE = 48

# What each block looks like from across an arena. Nothing here burns, falls,
# ticks or holds anything.
BLOCKS = {
    'WHITE_CONCRETE': (207, 213, 214), 'ORANGE_CONCRETE': (224, 97, 1), 'LIGHT_BLUE_CONCRETE': (36, 137, 199),
    'YELLOW_CONCRETE': (241, 175, 21), 'LIME_CONCRETE': (94, 169, 24), 'GRAY_CONCRETE': (55, 58, 62),
    'CYAN_CONCRETE': (21, 119, 136), 'PURPLE_CONCRETE': (100, 32, 156), 'BLUE_CONCRETE': (45, 47, 143),
    'BROWN_CONCRETE': (96, 60, 32), 'GREEN_CONCRETE': (73, 91, 36), 'RED_CONCRETE': (142, 33, 33),
    'BLACK_CONCRETE': (8, 10, 15), 'WHITE_TERRACOTTA': (210, 178, 161), 'ORANGE_TERRACOTTA': (162, 84, 38),
    'YELLOW_TERRACOTTA': (186, 133, 35), 'RED_TERRACOTTA': (143, 61, 47), 'BROWN_TERRACOTTA': (77, 51, 36),
    'BLACK_TERRACOTTA': (37, 23, 17), 'BLUE_TERRACOTTA': (74, 60, 91), 'GRAY_TERRACOTTA': (58, 42, 36),
    'PINK_TERRACOTTA': (162, 78, 79), 'TERRACOTTA': (152, 94, 68), 'GOLD_BLOCK': (246, 208, 61),
    'RAW_GOLD_BLOCK': (221, 169, 46), 'SANDSTONE': (216, 203, 156), 'SMOOTH_QUARTZ': (236, 230, 223),
    'END_STONE_BRICKS': (218, 224, 162), 'NETHER_WART_BLOCK': (115, 3, 2), 'EMERALD_BLOCK': (42, 203, 88),
    'DARK_PRISMARINE': (52, 92, 76), 'PRISMARINE_BRICKS': (99, 172, 158), 'DIAMOND_BLOCK': (98, 237, 228),
    'LAPIS_BLOCK': (31, 67, 140), 'AMETHYST_BLOCK': (134, 98, 191), 'OXIDIZED_COPPER': (82, 163, 133),
    'COPPER_BLOCK': (192, 108, 80), 'HONEYCOMB_BLOCK': (229, 148, 30), 'BLUE_ICE': (116, 168, 253),
    'PACKED_ICE': (142, 180, 250), 'RED_NETHER_BRICKS': (70, 7, 9), 'REDSTONE_BLOCK': (176, 25, 6),
    'SNOW_BLOCK': (249, 254, 254), 'PURPUR_BLOCK': (170, 126, 170), 'WARPED_WART_BLOCK': (22, 119, 121),
    'MOSS_BLOCK': (89, 110, 45), 'DEEPSLATE_TILES': (55, 55, 55), 'MUD_BRICKS': (137, 104, 79),
}
KEYS = 'abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ'
# Where the nearest colour is the wrong idea: these are what the artwork means.
MEANS = {
    (0xff, 0xf0, 0xa0): 'END_STONE_BRICKS', (0xff, 0xf6, 0xc0): 'SANDSTONE', (0xff, 0xe0, 0x8a): 'GOLD_BLOCK',
    (0xff, 0xd7, 0x6a): 'GOLD_BLOCK', (0xff, 0xf8, 0xe0): 'SMOOTH_QUARTZ', (0x35, 0xb2, 0x66): 'EMERALD_BLOCK',
    (0x7f, 0xe8, 0x9a): 'LIME_CONCRETE', (0xb8, 0x8a, 0xff): 'AMETHYST_BLOCK', (0xef, 0xe0, 0xff): 'SNOW_BLOCK',
    (0xff, 0x8a, 0x6a): 'COPPER_BLOCK', (0xff, 0x6a, 0x5a): 'PINK_TERRACOTTA', (0xd8, 0x48, 0x3a): 'RED_TERRACOTTA',
    (0xff, 0x3a, 0x4a): 'REDSTONE_BLOCK', (0x22, 0x16, 0x3c): 'BLUE_TERRACOTTA', (0x34, 0x24, 0x5a): 'PURPLE_CONCRETE',
    (0xc4, 0x30, 0x2a): 'REDSTONE_BLOCK', (0x17, 0x71, 0x3c): 'DARK_PRISMARINE', (0xd6, 0xf2, 0xff): 'SNOW_BLOCK',
}


def lab(c):
    def f(u):
        u /= 255
        return u / 12.92 if u <= .04045 else ((u + .055) / 1.055) ** 2.4
    r, g, b = map(f, c)
    x, y, z = (.4124 * r + .3576 * g + .1805 * b) / .9505, .2126 * r + .7152 * g + .0722 * b, \
              (.0193 * r + .1192 * g + .9505 * b) / 1.089
    g = lambda t: t ** (1 / 3) if t > .008856 else 7.787 * t + 16 / 116
    return 116 * g(y) - 16, 500 * (g(x) - g(y)), 200 * (g(y) - g(z))


LABS = {n: lab(c) for n, c in BLOCKS.items()}


def block(c):
    if c in MEANS:
        return MEANS[c]
    want = lab(c)
    return min(LABS, key=lambda n: sum((a - b) ** 2 for a, b in zip(LABS[n], want)))


def sun_stone():
    """The calendar stone: a face, a ring of twenty days, eight rays and a rim."""
    im = Image.new('RGBA', (SIZE, SIZE), (0, 0, 0, 0))
    gold, amber, ember, rust, night, bone, jade = (
        (255, 215, 106), (232, 128, 26), (168, 60, 8), (94, 28, 4), (10, 7, 13), (255, 248, 224), (53, 212, 194))
    c = (SIZE - 1) / 2
    for y in range(SIZE):
        for x in range(SIZE):
            dx, dy = x - c, y - c
            r, a = math.hypot(dx, dy), math.atan2(dy, dx)
            eighth = abs(((a / (math.pi / 4)) + .5) % 1 - .5) * math.pi / 4   # from the nearest ray
            sixteenth = abs(((a / (math.pi / 4))) % 1 - .5) * math.pi / 4     # from between two rays
            col = None
            if r <= 23.4:
                col = night if r > 22.4 else (gold if int((a + math.pi) / (2 * math.pi) * 40) % 2 else ember) \
                    if r > 20.6 else night if r > 19.7 else rust
                if 13.6 < r <= 19.7:
                    if eighth * r < (20.6 - r) * .62:
                        col = gold if eighth * r < (20.6 - r) * .62 - 1.15 else night
                    elif sixteenth * r < 1.3 and 15 < r < 18.6:
                        col = jade
                if 12.6 < r <= 13.6:
                    col = night
                if 9.2 < r <= 12.6:
                    day = (a + math.pi) / (2 * math.pi) * 20
                    col = night if abs(day % 1 - .5) > .36 else (bone if int(day) % 2 else amber)
                if 8.3 < r <= 9.2:
                    col = night
                if r <= 8.3:
                    col = amber if r > 7 else gold
            if col:
                im.putpixel((x, y), col + (255,))
    # The face, by hand, because a face drawn by formula looks like one.
    face = {
        'n': night, 'b': bone, 'r': (196, 48, 42), 'a': amber, 'e': ember,
    }
    rows = [
        '...eeeeee...',
        '..eeeaaeee..',
        '.nnn....nnn.',
        '.nbn....nbn.',
        '.nnn.aa.nnn.',
        '.....aa.....',
        'a...eeee...a',
        '..nnnnnnnn..',
        '..nbnrrnbn..',
        '..nnnrrnnn..',
        '....nrrn....',
        '....nrrn....',
        '.....nn.....',
    ]
    for j, row in enumerate(rows):
        for i, ch in enumerate(row):
            if ch != '.':
                im.putpixel((18 + i, 18 + j), face[ch] + (255,))
    return im


def main():
    art = [(n, Image.open(os.path.join(GODS, n + '.png')).convert('RGBA'))
           for n in ('sun', 'storm', 'wind', 'renewal', 'night', 'death')]
    art.append(('fifth_sun', sun_stone()))
    used, grids = {}, []
    for name, im in art:
        rows = []
        for y in range(SIZE):
            row = ''
            for x in range(SIZE):
                p = im.getpixel((x, y))
                if p[3] < 128:
                    row += '.'
                    continue
                b = block(p[:3])
                used.setdefault(b, KEYS[len(used)])
                row += used[b]
            rows.append(row)
        grids.append((name, rows))

    with open(OUT, 'w') as f:
        w = f.write
        w('package com.jrpetty.aztecabyss.worldgen;\n\n'
          'import net.minecraft.world.level.block.Block;\nimport net.minecraft.world.level.block.Blocks;\n\n'
          '/** The murals, a block to the letter. Written by {@code tools/art/murals.py}; change them there. */\n'
          'final class MuralArt {\n\n    static final int SIZE = %d;\n\n    private MuralArt() {\n    }\n\n' % SIZE)
        w('    /** The block a letter stands for, or null where the bare wall shows. */\n'
          '    static Block block(char letter) {\n        return switch (letter) {\n')
        for b, k in used.items():
            w("            case '%s' -> Blocks.%s;\n" % (k, b))
        w('            default -> null;\n        };\n    }\n')
        for name, rows in grids:
            w('\n    static final String[] %s = {\n' % name.upper())
            w(',\n'.join('            "%s"' % r for r in rows))
            w('\n    };\n')
        w('}\n')
    print(len(used), 'blocks:', ', '.join(used))

    if len(sys.argv) > 1:
        s, back = 7, {k: BLOCKS[b] for b, k in used.items()}
        sheet = Image.new('RGB', (SIZE * s * 4, SIZE * s * 2), (30, 26, 34))
        d = ImageDraw.Draw(sheet)
        for i, (_, rows) in enumerate(grids):
            for y, row in enumerate(rows):
                for x, ch in enumerate(row):
                    if ch != '.':
                        ox, oy = (i % 4 * SIZE + x) * s, (i // 4 * SIZE + y) * s
                        d.rectangle((ox, oy, ox + s - 1, oy + s - 1), fill=back[ch])
        sheet.save(sys.argv[1])


if __name__ == '__main__':
    main()

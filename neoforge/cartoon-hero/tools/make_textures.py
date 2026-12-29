"""Generates every Cartoon Hero texture as deliberate pixel art.

There is no image editor in the build environment, so the art is described
here as geometry + palette and rasterised with Pillow. Re-run after editing:

    python3 tools/make_textures.py            # writes into src/main/resources
    python3 tools/make_textures.py --preview DIR   # also writes 8x previews

Style rules shared by every texture: a bold dark outline, light from the top
left (highlight on upper/left edges, shade on lower/right), saturated colours.
"""
import math
import sys
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "src/main/resources/assets/cartoonhero"

# ---- palette -------------------------------------------------------------
INK = (34, 22, 40, 255)          # outline: warm near-black reads better than pure black
WHITE = (255, 255, 255, 255)
GOLD_HI = (255, 248, 190, 255)
GOLD_LT = (255, 226, 90, 255)
GOLD = (255, 190, 30, 255)
GOLD_SH = (226, 130, 10, 255)
RED_LT = (255, 112, 96, 255)
RED = (230, 46, 42, 255)
RED_SH = (168, 28, 36, 255)
RED_DK = (112, 16, 30, 255)
CYAN_LT = (120, 238, 232, 255)
CYAN = (52, 204, 208, 255)
CYAN_SH = (28, 142, 160, 255)
NAVY = (20, 44, 70, 255)
ORANGE = (255, 140, 26, 255)
SKY = (70, 150, 240, 255)
SKY_DK = (40, 100, 210, 255)
CLEAR = (0, 0, 0, 0)


def blank(w, h):
    return Image.new("RGBA", (w, h), CLEAR)


def star_polygon(cx, cy, outer, inner, points=5, rotation=-math.pi / 2):
    """Vertices of a regular star, first point straight up by default."""
    verts = []
    for i in range(points * 2):
        r = outer if i % 2 == 0 else inner
        a = rotation + i * math.pi / points
        verts.append((cx + r * math.cos(a), cy + r * math.sin(a)))
    return verts


def inside(poly, x, y):
    """Even-odd point-in-polygon test, sampled at pixel centres."""
    hit = False
    j = len(poly) - 1
    for i in range(len(poly)):
        xi, yi = poly[i]
        xj, yj = poly[j]
        if (yi > y) != (yj > y) and x < (xj - xi) * (y - yi) / (yj - yi) + xi:
            hit = not hit
        j = i
    return hit


def mask_from(w, h, test):
    return {(x, y) for y in range(h) for x in range(w) if test(x + 0.5, y + 0.5)}


def ring_of(mask, diagonal=True):
    """Pixels just outside a mask: the classic one-pixel cartoon outline."""
    steps = [(1, 0), (-1, 0), (0, 1), (0, -1)]
    if diagonal:
        steps += [(1, 1), (1, -1), (-1, 1), (-1, -1)]
    return {(x + dx, y + dy) for (x, y) in mask for dx, dy in steps} - mask


def edge_of(mask):
    """Pixels of a mask that touch its outside (4-neighbourhood)."""
    return {p for p in mask if any((p[0] + dx, p[1] + dy) not in mask
                                   for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)))}


def paint(img, pixels, colour):
    w, h = img.size
    for x, y in pixels:
        if 0 <= x < w and 0 <= y < h:
            img.putpixel((x, y), colour)


def shade_by_light(mask, light, mid, dark, cx, cy, bias=0.0):
    """Colour each pixel by how much it faces the top-left light."""
    out = {}
    for x, y in mask:
        d = ((x + 0.5 - cx) + (y + 0.5 - cy)) + bias
        out[(x, y)] = light if d < -2.5 else dark if d > 2.5 else mid
    return out


# ---- hero emblem: gold star on a red badge -------------------------------
def facet_star(img, mask, cx, cy, light, mid, dark):
    """Shade a five-point star as ten bevelled facets lit from the top left.

    Each spike is split along its axis; the half whose facet faces the light
    gets the light tone, the opposite half the dark tone. This is what makes
    a tiny star read as embossed metal rather than a flat sticker.
    """
    spoke = 2 * math.pi / 5
    for (x, y) in mask:
        a = math.atan2(y + 0.5 - cy, x + 0.5 - cx) + math.pi / 2
        k = int((a % (2 * math.pi)) // spoke)
        clockwise_half = (a % spoke) < spoke / 2
        tip = -math.pi / 2 + (k if clockwise_half else k + 1) * spoke
        facet = tip + (spoke / 4 if clockwise_half else -spoke / 4)
        lit = -(math.cos(facet) + math.sin(facet)) / math.sqrt(2)
        img.putpixel((x, y), light if lit > 0.35 else dark if lit < -0.35 else mid)


def emblem(size=16):
    img = blank(size, size)
    c = size / 2
    badge = mask_from(size, size, lambda x, y: (x - c) ** 2 + (y - c) ** 2 <= (c - 1.25) ** 2)
    paint(img, ring_of(badge, diagonal=False), INK)
    for p, col in shade_by_light(badge, RED_LT, RED, RED_SH, c, c, bias=0.5).items():
        paint(img, [p], col)
    # Darker inner rim on the lower right gives the badge a raised, coin-like edge.
    rim = edge_of(badge)
    paint(img, [p for p in rim if p[0] + p[1] > size - 1], RED_DK)
    paint(img, [p for p in rim if p[0] + p[1] < size - 3], RED_LT)

    star_cy = c + 0.5
    star = mask_from(size, size, lambda x, y: inside(star_polygon(c, star_cy, 5.8, 5.8 * 0.45), x, y))
    paint(img, ring_of(star, diagonal=False) & badge, INK)
    facet_star(img, star, c, star_cy, GOLD_LT, GOLD, GOLD_SH)
    # Specular glint on the badge sells "shiny" at a glance, even at 16 px.
    img.putpixel((3, 4), WHITE)
    img.putpixel((4, 3), WHITE)
    return img


# ---- cartoon bricks: running bond with ink mortar -------------------------
def bricks():
    img = blank(16, 16)
    for y in range(16):
        for x in range(16):
            img.putpixel((x, y), NAVY)
    accent = {(1, 0): GOLD}  # one warm brick per tile keeps a wall playful, not busy
    for row in range(4):
        top = row * 4
        offset = 0 if row % 2 == 0 else 4
        for b in range(2):
            left = (offset + b * 8) % 16
            hi, base, sh = CYAN_LT, CYAN, CYAN_SH
            if (row, b) in accent:
                hi, base, sh = GOLD_HI, accent[(row, b)], GOLD_SH
            for dx in range(7):
                for dy in range(3):
                    x, y = (left + dx) % 16, top + dy
                    col = base
                    if dy == 0 or dx == 0:
                        col = hi
                    if dy == 2 or dx == 6:
                        col = sh
                    if dy == 0 and dx == 6:
                        col = base
                    img.putpixel((x, y), col)
            # A tiny white shine on the highlight corner of each brick.
            img.putpixel(((left + 1) % 16, top), WHITE if (row + b) % 2 == 0 else hi)
    return img


# ---- status effect icon (18x18) -----------------------------------------
def effect_icon():
    img = blank(18, 18)
    star = mask_from(18, 18, lambda x, y: inside(star_polygon(9, 9.6, 8.2, 8.2 * 0.45), x, y))
    paint(img, ring_of(star, diagonal=False), INK)
    facet_star(img, star, 9, 9.6, GOLD_LT, GOLD, GOLD_SH)
    return img


# ---- comic impact words (32x32) ------------------------------------------
FONT = {
    "P": ["####.", "##.##", "##.##", "####.", "##...", "##...", "##..."],
    "O": [".###.", "##.##", "##.##", "##.##", "##.##", "##.##", ".###."],
    "W": ["##...##", "##...##", "##.#.##", "#######", "#######", "###.###", "##...##"],
    "B": ["####.", "##.##", "##.##", "####.", "##.##", "##.##", "####."],
    "A": [".###.", "##.##", "##.##", "#####", "##.##", "##.##", "##.##"],
    "M": ["##...##", "###.###", "#######", "#######", "##.#.##", "##...##", "##...##"],
    "H": ["##.##", "##.##", "##.##", "#####", "##.##", "##.##", "##.##"],
    "!": ["##", "##", "##", "##", "##", "..", "##"],
}


def word_mask(text, ox, oy):
    pixels = set()
    x = ox
    for ch in text:
        glyph = FONT[ch]
        for gy, row in enumerate(glyph):
            for gx, cell in enumerate(row):
                if cell == "#":
                    pixels.add((x + gx, oy + gy))
        x += len(glyph[0]) + 1
    return pixels


def word_width(text):
    return sum(len(FONT[c][0]) for c in text) + len(text) - 1


def burst(size, spikes, outer, inner, jitter_seed, rotation=0.0):
    c = (size - 1) / 2
    verts = []
    for i in range(spikes * 2):
        a = rotation + i * math.pi / spikes
        # Deterministic wobble so every word gets a hand-drawn, uneven burst.
        wobble = 1.0 + 0.13 * math.sin(jitter_seed * 7.3 + i * 2.1)
        r = (outer if i % 2 == 0 else inner) * wobble
        verts.append((c + 0.5 + r * math.cos(a), c + 0.5 + r * math.sin(a)))
    return mask_from(size, size, lambda x, y: inside(verts, x, y))


def comic_word(text, seed):
    size = 32
    img = blank(size, size)
    body = burst(size, 11, 15.4, 10.4, seed, rotation=seed * 0.4)
    core = burst(size, 11, 10.5, 7.0, seed + 3, rotation=seed * 0.4 + 0.15)
    paint(img, edge_of(body), INK)
    paint(img, body - edge_of(body), GOLD_LT)
    paint(img, core - edge_of(body), ORANGE)
    paint(img, edge_of(core) - edge_of(body), GOLD)

    w = word_width(text)
    letters = word_mask(text, (size - w) // 2, (size - 7) // 2)
    paint(img, ring_of(letters), INK)
    for (x, y) in letters:
        row = y - (size - 7) // 2
        img.putpixel((x, y), RED_LT if row == 0 else RED_SH if row >= 5 else RED)
    return img


# ---- hero sparkle frames (9x9, white so the particle can tint them) ------
SPARKLE_ARMS = [
    # Alpha of each arm pixel, centre outward, per frame: a twinkle that
    # grows from a pinpoint to a long four-point star and fades back.
    [200],
    [255, 150],
    [255, 220, 150, 80],
    [230, 150, 70],
]


def sparkle(frame):
    """A thin four-point star; an odd size gives it a true one-pixel centre."""
    img = blank(9, 9)
    c = 4
    img.putpixel((c, c), WHITE)
    for i, alpha in enumerate(SPARKLE_ARMS[frame], start=1):
        for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            img.putpixel((c + dx * i, c + dy * i), (255, 255, 255, alpha))
    if frame == 2:
        for dx, dy in ((1, 1), (1, -1), (-1, 1), (-1, -1)):
            img.putpixel((c + dx, c + dy), (255, 255, 255, 140))
    return img


# ---- shockwave ring (32x32, flat on the ground) --------------------------
def shockwave():
    size = 32
    img = blank(size, size)
    c = size / 2
    band = mask_from(size, size, lambda x, y: 11.6 <= math.hypot(x - c, y - c) <= 14.6)
    paint(img, ring_of(band, diagonal=False), INK)
    paint(img, band, WHITE)
    inner = {p for p in band if math.hypot(p[0] + 0.5 - c, p[1] + 0.5 - c) < 12.6}
    paint(img, inner, GOLD_LT)
    # Eight comic "impact ticks" inside the ring point at the centre of the slam.
    for i in range(8):
        a = i * math.pi / 4 + math.pi / 8
        for r in (7.5, 8.5, 9.5):
            x, y = int(c + r * math.cos(a)), int(c + r * math.sin(a))
            img.putpixel((x, y), WHITE)
    return img


# ---- hero cape (64x32, vanilla cape UV layout) ---------------------------
def cape():
    img = blank(64, 32)
    # Region of the cloak box (10x16x1 at texOffs 0,0): x 0..21, y 0..16.
    for y in range(17):
        for x in range(22):
            fold = (x % 3 == 0)
            img.putpixel((x, y), RED_SH if fold else RED)
    for x in range(22):
        img.putpixel((x, 16), GOLD)       # gold hem along the bottom
        img.putpixel((x, 15), GOLD_SH)
        img.putpixel((x, 0), RED_DK)      # top/bottom strips of the box
    for y in range(17):
        img.putpixel((0, y), RED_DK)
        img.putpixel((11, y), RED_DK)
    # The star sits on both large faces so it shows whichever way the cape
    # flutters (front face starts at x=1, back face at x=12).
    for ox in (1, 12):
        star = mask_from(10, 10, lambda x, y: inside(star_polygon(5, 5.3, 4.6, 2.0), x, y))
        star = {(x + ox, y + 3) for (x, y) in star}
        paint(img, ring_of(star, diagonal=False), INK)
        paint(img, star, GOLD)
        paint(img, [p for p in edge_of(star) if p[0] - ox + p[1] < 9], GOLD_LT)
    return img


# ---- mod icon (128x128) ---------------------------------------------------
def icon():
    size = 128
    img = blank(size, size)
    c = size / 2
    for y in range(size):
        for x in range(size):
            a = math.atan2(y - c, x - c)
            ray = int((a + math.pi) / (2 * math.pi) * 16) % 2
            img.putpixel((x, y), SKY if ray else SKY_DK)
    # Halftone dots that fade toward the centre: an instant comic-page cue.
    for y in range(4, size, 8):
        for x in range(4 if (y // 8) % 2 else 8, size, 8):
            d = math.hypot(x - c, y - c) / c
            r = max(0.0, (d - 0.55) * 3.2)
            for py in range(int(y - r) - 1, int(y + r) + 2):
                for px in range(int(x - r) - 1, int(x + r) + 2):
                    if 0 <= px < size and 0 <= py < size and math.hypot(px + 0.5 - x, py + 0.5 - y) <= r:
                        img.putpixel((px, py), (255, 255, 255, 70))
    badge = emblem(16).resize((96, 96), Image.NEAREST)
    shadow = Image.new("RGBA", badge.size, (20, 20, 60, 110))
    shadow.putalpha(badge.getchannel("A").point(lambda v: 110 if v else 0))
    img.alpha_composite(shadow, (20, 22))
    img.alpha_composite(badge, (16, 16))
    for (sx, sy, s) in [(14, 18, 3), (104, 24, 2), (110, 96, 3), (20, 104, 2)]:
        for i in range(-s, s + 1):
            for (x, y) in [(sx + i, sy), (sx, sy + i)]:
                img.putpixel((x, y), WHITE)
    return img


def save(img, rel):
    path = ASSETS / rel
    path.parent.mkdir(parents=True, exist_ok=True)
    img.save(path)
    return path


def main():
    preview = None
    if "--preview" in sys.argv:
        preview = Path(sys.argv[sys.argv.index("--preview") + 1])
        preview.mkdir(parents=True, exist_ok=True)
    outputs = {
        "textures/item/hero_emblem.png": emblem(),
        "textures/block/cartoon_bricks.png": bricks(),
        "textures/mob_effect/hero_mode.png": effect_icon(),
        "textures/particle/pow_0.png": comic_word("POW!", 1),
        "textures/particle/pow_1.png": comic_word("BAM!", 2),
        "textures/particle/pow_2.png": comic_word("WHAM!", 3),
        "textures/particle/pow_3.png": comic_word("BOOM!", 4),
        "textures/particle/shockwave.png": shockwave(),
        "textures/entity/hero_cape.png": cape(),
        "icon.png": icon(),
    }
    for f in range(4):
        outputs[f"textures/particle/sparkle_{f}.png"] = sparkle(f)
    for rel, img in outputs.items():
        save(img, rel)
        if preview:
            scale = max(1, 256 // img.size[0])
            big = img.resize((img.size[0] * scale, img.size[1] * scale), Image.NEAREST)
            bg = Image.new("RGBA", big.size, (96, 96, 96, 255))
            bg.alpha_composite(big)
            bg.save(preview / rel.replace("/", "_"))
    print(f"wrote {len(outputs)} textures")


if __name__ == "__main__":
    main()

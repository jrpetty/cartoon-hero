"""Cut the whole-map pictures into the little ones on the skirmish cards.

    Run the harness scenario `maps` first (tests/shots/harness.tscn -- maps),
    then: python3 tools/bake_maps.py

Writes assets/art/maps.webp: one 144 px square per battlefield in
MapGen.PRESETS order, then the patchwork for "Random".
"""
from PIL import Image, ImageEnhance

IDS = ["open_plains", "black_forest", "riverlands", "highlands", "islands", "crossroads", "gauntlet"]
N = 144
tiles = []
for i in IDS:
    im = Image.open(f"tests/shots/map_{i}.png").convert("RGB")
    k = im.height / 1080
    im = im.crop([int(v * k) for v in (482, 82, 1438, 1038)]).resize((N, N), Image.LANCZOS)
    tiles.append(ImageEnhance.Color(ImageEnhance.Contrast(im).enhance(1.25)).enhance(1.2))
h = N // 2
patch = Image.new("RGB", (N, N))
for k, (t, at) in enumerate(zip((tiles[2], tiles[6], tiles[1], tiles[4]), ((0, 0), (h, 0), (0, h), (h, h)))):
    patch.paste(t.crop((36, 36, 36 + h, 36 + h)), at)
tiles.append(patch)
out = Image.new("RGB", (N * len(tiles), N))
for k, t in enumerate(tiles):
    out.paste(t, (k * N, 0))
out.save("assets/art/maps.webp", quality=90)

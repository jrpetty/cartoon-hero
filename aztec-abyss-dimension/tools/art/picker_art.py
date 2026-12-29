"""Turns the client tour's photographs into the pictures on the portal's cards.

    python3 tools/art/picker_art.py ../tour/<label>     (needs pillow)

The pictures are of the places as they are, so take a new set whenever one of
the places changes. Each is named with the crop that shows it best, as shares of
the photograph's own width and height.
"""
import os
import sys
from PIL import Image, ImageEnhance

SRC = sys.argv[1]
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..',
                   'src/main/resources/assets/aztecabyss/textures/gui/art')
os.makedirs(OUT, exist_ok=True)
W, H = 660, 330

# name: (photograph, centre x, centre y, width of the crop, brightness, colour)
SHOTS = {
    'temple': ('a0_art_temple.jpg', .50, .45, .92, 1.25, 1.10),
    'bridge': ('a1_art_bridge.jpg', .50, .50, .92, 1.25, 1.10),
    'maze': ('42_maze_aerial.jpg', .50, .50, .80, 1.00, 1.05),
    'creator': ('a2_art_creator.jpg', .44, .50, .62, 1.00, 1.05),
    'player': ('a3_art_player.jpg', .42, .82, .44, 1.80, 1.15),
}

for name, (shot, cx, cy, share, light, colour) in SHOTS.items():
    im = Image.open(os.path.join(SRC, shot)).convert('RGB')
    w = im.width * share
    h = w * H / W
    x = min(max(im.width * cx - w / 2, 0), im.width - w)
    y = min(max(im.height * cy - h / 2, 0), im.height - h)
    im = im.crop((int(x), int(y), int(x + w), int(y + h))).resize((W, H), Image.LANCZOS)
    im = ImageEnhance.Color(ImageEnhance.Brightness(im).enhance(light)).enhance(colour)
    path = os.path.join(OUT, name + '.png')
    im.quantize(256, dither=Image.FLOYDSTEINBERG).save(path, optimize=True)
    # Smooth, not blocky, when the window shows it at some other size.
    with open(path + '.mcmeta', 'w') as f:
        f.write('{"texture": {"blur": true, "clamp": true}}\n')
    print(name, os.path.getsize(path) // 1024, 'KB')

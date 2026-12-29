"""Draws the six gods' emblems for the blessing cards.

    python3 tools/art/gods.py            (needs numpy, pillow)

48 by 48, drawn as mirrored halves the way the codices draw a face, in five
tones of the god's own colour with bone and black. Every shape is a mask; tone
comes from where on the shape a pixel is, lit from above.
"""
import os
import numpy as np
from PIL import Image

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..',
                   'src/main/resources/assets/aztecabyss/textures/gui/god')
os.makedirs(OUT, exist_ok=True)
N = 48
Y, X = np.mgrid[0:N, 0:N]
CX = (N - 1) / 2
U = np.abs(X - CX)                       # distance from the middle: everything is mirrored
R = lambda cy: np.hypot(X - CX, Y - cy)
T = lambda cy: np.arctan2(Y - cy, X - CX)
h = lambda s: np.array([int(s[i:i + 2], 16) for i in (0, 2, 4)], float)
BONE = [h('7a6a50'), h('b8a57e'), h('e6d8b0'), h('fff8e0')]
INK = [h('0a070d'), h('16101c'), h('241a2c'), h('3a2c44')]


class Glyph:
    def __init__(self, tones):
        self.tones = [h(t) for t in tones]
        self.img = np.zeros((N, N, 4))

    def add(self, mask, ramp=None, lo=0.0, hi=1.0, axis='y'):
        """Fills a mask with a ramp, light at the top (or the middle) of the shape."""
        ramp = self.tones if ramp is None else ramp
        if not mask.any():
            return
        key = Y if axis == 'y' else R(24) if axis == 'r' else U
        a, b = key[mask].min(), key[mask].max()
        t = 1 - (key - a) / max(1, b - a)
        k = np.clip(((lo + (hi - lo) * t) * len(ramp)).astype(int), 0, len(ramp) - 1)
        self.img[mask, :3] = np.array(ramp)[k][mask]
        self.img[mask, 3] = 255

    def flat(self, mask, col):
        self.img[mask, :3] = h(col) if isinstance(col, str) else col
        self.img[mask, 3] = 255

    def outline(self):
        a = self.img[..., 3] > 0
        grow = np.zeros_like(a)
        for dy, dx in ((0, 1), (1, 0), (0, -1), (-1, 0)):
            pad = np.pad(a, 1)
            grow |= pad[1 - dy:N + 1 - dy, 1 - dx:N + 1 - dx]
        edge = grow & ~a
        self.img[edge, :3] = INK[0]
        self.img[edge, 3] = 255

    def save(self, name):
        self.outline()
        Image.fromarray(self.img.astype(np.uint8), 'RGBA').save(os.path.join(OUT, name + '.png'), optimize=True)
        return self.img


def rays(cy, n, r0, r1, width, off=0.0):
    a = ((T(cy) / (2 * np.pi) * n + off) % 1) - .5
    r = R(cy)
    taper = width * (1 - (r - r0) / (r1 - r0))
    return (r >= r0) & (r <= r1) & (np.abs(a) < taper / 2)


def box(u0, u1, y0, y1):
    return (U >= u0) & (U <= u1) & (Y >= y0) & (Y <= y1)


def sun():
    g = Glyph(['5e1c04', 'a83c08', 'e8801a', 'ffb73a', 'fff0a0'])
    g.add(rays(23.5, 8, 12, 23.5, .62), hi=.95, axis='r')
    g.add(rays(23.5, 8, 12, 19.5, .50, .5), [h('7e1018'), h('c4302a'), h('ff6a4a')], axis='r')
    r = R(23.5)
    g.add(r < 16.2, lo=.10, hi=.75)
    g.flat((r > 13.2) & (r < 14.3), g.tones[0])
    dots = (r > 14.3) & (r < 16.2) & (((T(23.5) / (2 * np.pi) * 20) % 1) < .38)
    g.flat(dots, g.tones[4])
    g.add(r < 12.4, lo=.45, hi=1.0)
    g.flat(box(2.5, 7.5, 18, 22) & (r < 12), INK[1])
    g.flat(box(3.5, 5.5, 19, 21), 'fff8e0')
    g.flat(box(3.5, 4.5, 20, 21), 'c4302a')
    g.flat(box(2.5, 8.5, 15, 16) & (r < 12), g.tones[1])
    g.flat(box(0, 1.5, 19, 26), g.tones[2])
    g.flat(box(0, 2.5, 25, 26), g.tones[1])
    g.flat(box(0, 5.5, 28, 32) & (r < 11.5), INK[1])
    g.flat(box(0, 5.5, 28, 28) | box(1.5, 1.5, 28, 29) | box(4.5, 4.5, 28, 29), BONE[3])
    g.add(box(0, 1.5, 29, 37), [h('7e1018'), h('c4302a'), h('ff6a4a')])            # the flint tongue
    g.flat(box(9.5, 12.5, 23, 26), g.tones[4])
    return g.save('sun')


def storm():
    g = Glyph(['06223f', '0d4a86', '2b86d6', '66bcff', 'd6f2ff'])
    fan = (Y < 14) & (R(20) < 22) & (((T(20) / np.pi * 14) % 1) > .16)
    g.add(fan, lo=.05, hi=.75)
    g.flat((R(20) > 19.6) & (R(20) < 21) & fan, BONE[3])
    g.add(box(0, 14.5, 12, 34) & ~((U > 12.5) & (Y > 30)), lo=.15, hi=.70)
    g.add(box(0, 16.5, 10, 13), [h('8a5a10'), h('d69a2a'), h('ffe08a')])
    for r0, col in ((7.2, INK[0]), (6.4, g.tones[4]), (4.6, g.tones[1]), (3.4, BONE[3]), (1.7, INK[0])):
        g.flat(np.hypot(U - 7.5, Y - 20.5) < r0, col)
    g.add(box(0, 1.6, 15, 28), lo=.4, hi=1.0)
    lip = box(0, 12.5, 28, 31) | (np.hypot(U - 12, Y - 27.5) < 3.0)
    g.add(lip, [h('8a5a10'), h('d69a2a'), h('ffe08a')])
    g.flat(np.hypot(U - 12, Y - 27.0) < 1.2, INK[0])
    for u, l in ((1.5, 10), (5.5, 8), (9.5, 6)):
        g.add((np.abs(U - u) < 1.6 * (1 - (Y - 31) / (l + 1.0))) & (Y >= 31) & (Y <= 31 + l), BONE)
    for k in range(13):                    # rain, and what comes with it
        g.flat((Y == 30 + k) & (np.abs(U - (17.5 + (1.6 if (k // 3) % 2 else -1.0))) < 1.1), h('fff6c0') if k < 9 else g.tones[3])
    return g.save('storm')


def wind():
    g = Glyph(['0b3a22', '17713c', '35b266', '7fe89a', 'e2ffd8'])
    n = 17
    a = (T(26) + np.pi) / (2 * np.pi)
    top = Y < 31
    long_ = rays(26, n, 8, 25, .92) & top
    g.add(long_, lo=.0, hi=.85, axis='r')
    g.flat(long_ & (R(26) > 21.5) & (R(26) < 23.4), 'ffc94a')
    g.add(rays(26, n, 8, 17.5, .85, .5) & top, [h('7e1018'), h('c4302a'), h('ff6a4a')], axis='r')
    head = (U < 9.5 - np.clip(Y - 30, 0, 99) * .42) & (Y > 14) & (Y < 41)
    g.add(head, lo=.25, hi=.95)
    for y in range(17, 40, 4):
        g.flat(head & (np.abs(Y - y - U * .45) < .6) & (U > 1.5), g.tones[1])
    g.flat(box(3.5, 7.5, 21, 24), INK[0])
    g.flat(box(4.5, 6.5, 22, 23), 'ffe23a')
    g.flat(box(5.5, 5.5, 21, 24), INK[0])
    g.add((np.abs(Y - 19 + U * .5) < 1.3) & (U > 1.5) & (U < 9.5), [h('8a5a10'), h('ffc94a')])
    g.flat(box(1.5, 2.5, 33, 34), INK[0])
    g.flat(box(0, 5.5, 38, 39) & head, INK[0])
    g.add((np.abs(U - 4.5) < 1.4 * (1 - (Y - 37) / 7.0)) & (Y >= 37) & (Y < 44), BONE)
    g.flat(box(0, .6, 39, 43) | ((np.abs(U - (Y - 42) * .9) < .9) & (Y > 42) & (Y < 47)), 'ff3a4a')
    return g.save('wind')


def night():
    g = Glyph(['1d0b3a', '45218a', '7a46d0', 'b88aff', 'efe0ff'])
    for side, ph in ((-1, 0.0), (1, 1.4)):    # smoke, off two sides of the mirror
        for k in range(26):
            y = 23 - k
            x = CX + side * (10 + 3.2 * np.sin(k * .34 + ph) + k * .16)
            w = 3.4 * (1 - k / 28)
            m = (Y == y) & (np.abs(X - x) < w)
            g.flat(m, g.tones[2 if k < 9 else 3])
            g.flat((Y == y) & (np.abs(X - x + side * w * .4) < w * .3), g.tones[4 if k < 14 else 3])
    r = R(28)
    g.add(r < 17.6, [h('5a3206'), h('a8701a'), h('e8b03a'), h('fff0a0')])
    g.flat((r > 14.6) & (r < 15.4), h('5a3206'))
    g.flat((r > 15.4) & (r < 17.6) & (((T(28) / (2 * np.pi) * 16) % 1) < .30), h('7e1018'))
    g.add(r < 14.4, [h('08060e'), h('120c20'), h('22163c')])
    g.flat((np.abs(X - Y * .9 + 9) < 1.6) & (r < 13), h('34245a'))
    eye = np.hypot((X - CX) / 9.0, (Y - 28) / 5.0)       # what looks back
    g.add(eye < 1, lo=.35, hi=1.0)
    g.flat((eye < 1.12) & (eye >= 1), INK[0])
    g.flat((np.abs(X - CX) / 2.0 + np.abs(Y - 28) / 6.2) < .9, INK[0])
    g.flat((X == 21) & (Y == 26) | (X == 22) & (Y == 26), 'ffffff')
    g.add(box(0, 6.5, 42, 45), [h('5a3206'), h('e8b03a')])
    return g.save('night')


def death():
    g = Glyph(['0a4a48', '138a82', '35d4c2', '8ff5e4', 'e6fffa'])
    n = 13
    f = rays(22, n, 8, 23, .86) & (Y < 22)
    g.add(f, [h('1b2430'), h('2f4150'), h('52707c')], axis='r')
    g.flat(f & (R(22) > 19) & (R(22) < 21), g.tones[2])
    g.flat(f & (R(22) > 15.5) & (R(22) < 16.6), 'e8b03a')
    g.flat(np.hypot(U - 16.5, Y - 25) < 5.0, 'c8503a')
    g.flat(np.hypot(U - 16.5, Y - 25) < 3.2, 'ffe08a')
    g.flat(np.hypot(U - 16.5, Y - 25) < 1.5, INK[0])
    cran = (np.hypot(U / 12.6, (Y - 21) / 11.5) < 1) | box(0, 9.5, 24, 34)
    g.add(cran, BONE, lo=.12, hi=1.0)
    g.flat(np.hypot((U - 5.3) / 4.2, (Y - 22) / 4.2) < 1, INK[0])
    g.flat(np.hypot(U - 5.3, Y - 22) < 2.0, g.tones[2])
    g.flat(np.hypot(U - 5.3, Y - 22) < 1.0, g.tones[4])
    g.flat((U < 1.8 * (1 - (31 - Y) / 6.0) + .6) & (Y > 25) & (Y < 31), INK[0])
    g.flat(box(0, 8.5, 32, 32), INK[1])
    g.add(box(0, 8.5, 33, 35), BONE, .4, 1)
    g.add(box(0, 8.5, 37, 40) & ~((U > 7.5) & (Y > 39)), BONE, 0, .7)
    g.flat(box(0, 8.5, 36, 36), INK[0])
    for u in (1.5, 3.5, 5.5, 7.5):
        g.flat((np.abs(U - u) < .55) & (Y >= 33) & (Y <= 39), INK[2])
    g.flat((np.abs(X - 27 - (Y - 12) * .4) < .6) & (Y > 11) & (Y < 17), BONE[0])
    g.add(box(0, 11.5, 42, 45), [h('8a5a10'), h('ffd76a')])
    g.flat(box(0, 11.5, 43, 44) & ((X // 2) % 2 == 0), g.tones[1])
    return g.save('death')


def renewal():
    g = Glyph(['4a0a0c', '961e1e', 'd8483a', 'ff8a6a', 'ffd8c0'])
    for k in range(-3, 4):                 # maize, coming up out of the mask
        bend = k * .22
        cx = CX + k * 3.6 + (15 - Y) * bend
        leaf = (np.abs(X - cx) < 2.6 * np.clip((Y - (1 + abs(k) * 2.2)) / 9.0, 0, 1)) & (Y < 17)
        g.add(leaf, [h('0f4a1c'), h('2f8c2e'), h('86d64a'), h('e0ff9a')], .1, 1)
        g.flat(leaf & (np.abs(X - cx) < .6), h('0f4a1c'))
    for side in (-1, 1):
        cob = np.hypot((X - CX - side * 13.5) / 3.6, (Y - 11) / 8.0) < 1
        g.add(cob, [h('a86a08'), h('e8b02a'), h('ffe87a')])
        g.flat(cob & ((X + Y) % 3 == 0), h('b87a10'))
    face = np.hypot(U / 14.0, (Y - 28) / 15.5) < 1
    g.add(face, lo=.15, hi=.80)
    g.add(box(0, 14.5, 13, 16), [h('8a5a10'), h('ffd76a')])
    g.flat(box(0, 14.5, 14, 15) & ((X // 3) % 2 == 0), h('7e1018'))
    g.flat((np.abs(Y - 24 - ((U - 6.5) / 3.6) ** 2 * 1.6 + 1.6) < 1.0) & (np.abs(U - 6.5) < 4.2), INK[0])   # closed eyes
    g.flat((np.abs(Y - 19.5 + U * .10) < .9) & (U > 2.5) & (U < 10.5), g.tones[0])
    g.add(box(0, 1.6, 21, 30), lo=.6, hi=1.0)
    m1, m2 = np.hypot(U / 7.2, (Y - 35.5) / 4.0) < 1, np.hypot(U / 5.0, (Y - 35.5) / 2.3) < 1
    g.add(m1, [h('7e1018'), h('ff6a5a')])
    g.flat(m2, INK[0])                      # the mouth inside the mouth
    g.flat(np.hypot(U / 3.0, (Y - 36) / 1.0) < 1, 'ffd8c0')
    g.flat(face & (np.abs(U - 10.0) < .6) & (Y > 27) & (Y < 39), g.tones[4])
    g.flat(face & (np.abs(U - 12.0) < .6) & (Y > 28) & (Y < 36), g.tones[0])
    g.add(np.hypot(U - 15.5, Y - 29) < 2.8, [h('8a5a10'), h('ffd76a')])
    return g.save('renewal')


if __name__ == '__main__':
    import sys
    all_ = [f() for f in (sun, storm, wind, night, death, renewal)]
    if len(sys.argv) > 1:
        bg = np.array([23, 22, 34.])
        row = np.concatenate([im[..., :3] * (im[..., 3:] / 255) + bg * (1 - im[..., 3:] / 255) for im in all_], 1)
        Image.fromarray(row.astype(np.uint8)).resize((N * 6 * 5, N * 5), Image.NEAREST).save(sys.argv[1])

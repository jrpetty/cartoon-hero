"""The Abyss's own creatures: shapes, skins and pictures of both.

    python3 tools/art/creatures.py [preview.png]        (needs numpy, pillow)

Writes client/model/*Mesh.java and textures/entity/*.png. See rig.py for how.
"""
import math
import os
import sys
import numpy as np
from rig import Cube as C, Part as P, Material as M, mirrored, paint, save, java, render, sheet

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', 'src/main')
JAVA = os.path.join(ROOT, 'java/com/jrpetty/aztecabyss/client/model')
TEX = os.path.join(ROOT, 'resources/assets/aztecabyss/textures/entity')

h = lambda s: tuple(int(s[i:i + 2], 16) / 255 for i in (0, 2, 4))


# ------------------------------------------------------------------ decoration

def on(*faces):
    """Runs a decoration only on the faces named."""
    def wrap(fn):
        def deco(face, rgb, a, g, rng):
            if face in faces:
                fn(rgb, a, g, rng)
        return deco
    return wrap


def both(*fns):
    def deco(face, rgb, a, g, rng):
        for f in fns:
            if f:
                f(face, rgb, a, g, rng)
    return deco


def lit(rgb, g, y, x, col, k=1.0):
    H, W = rgb.shape[:2]
    if 0 <= y < H and 0 <= x < W:
        rgb[y, x] = col
        g[y, x] = (*[c * k for c in col], 1)


def rivets(col=h('9aa0ac')):
    def deco(face, rgb, a, g, rng):
        H, W = rgb.shape[:2]
        if H >= 4 and W >= 5:
            for y, x in ((1, 1), (1, W - 2), (H - 2, 1), (H - 2, W - 2)):
                rgb[y, x] = col
    return deco


def bands(every, col, off=0, k=.75):
    def deco(face, rgb, a, g, rng):
        rgb[off::every] = rgb[off::every] * (1 - k) + np.array(col) * k
    return deco


def saw_edge(face, rgb, a, g, rng):
    """Teeth cut out of both long edges of a flat blade."""
    H, W = rgb.shape[:2]
    if face in ('top', 'bottom') and W >= 2:
        for y in range(H):
            if y % 3 == 2:
                a[y, 0] = 0
                a[y, -1] = 0


def round_disc(face, rgb, a, g, rng):
    H, W = rgb.shape[:2]
    if min(H, W) < 5:
        a[:] = 0
        return
    yy, xx = np.mgrid[0:H, 0:W]
    r = np.hypot((yy + .5) / H * 2 - 1, (xx + .5) / W * 2 - 1)
    a[r > 1.02] = 0


def tattered(face, rgb, a, g, rng):
    H, W = rgb.shape[:2]
    if H < 6:
        return
    r = np.random.default_rng(H * 31 + W)
    for x in range(W):
        a[H - int(r.integers(0, max(2, H // 3))):, x] = 0


def fringe(face, rgb, a, g, rng):
    """Feather ends: each column its own length and shade."""
    H, W = rgb.shape[:2]
    if H < 4:
        return
    r = np.random.default_rng(W * 7 + H)
    for x in range(W):
        rgb[:, x] *= .75 + .4 * r.random()
        a[H - int(r.integers(0, 3)):, x] = 0


# ------------------------------------------------------------------ the Griever

GRIEVER = {
    'flesh': M(h('1b1319'), h('4a343c'), h('7d5a58'), .75, .16, (2, 2)),
    'belly': M(h('3a2326'), h('6e4640'), h('a57a62'), .8, .12, (1, 3)),
    'steel': M(h('16181d'), h('3d424c'), h('8a92a0'), .30, .55, (1, 4)),
    'blade': M(h('33373f'), h('8f97a5'), h('e4e9f2'), .22, .45, (1, 5)),
    'rust': M(h('24130c'), h('5e3018'), h('9c5a2a'), .7, .30),
    'venom': M(h('8a4a00'), h('e08a10'), h('ffe27a'), .5, .1, glow=1.0),
}


def griever():
    @on('front')
    def maw(rgb, a, g, rng):
        H, W = rgb.shape[:2]
        yy, xx = np.mgrid[0:H, 0:W]
        cy, cx = H * .62, W / 2
        r = np.hypot((yy + .5 - cy) / (H * .36), (xx + .5 - cx) / (W * .36))
        rgb[r < 1.18] = h('2a0d0e')
        rgb[r < .92] = h('0a0204')
        ang = np.arctan2(yy + .5 - cy, xx + .5 - cx)
        tooth = (r > .62) & (r < 1.10) & (((ang / (2 * np.pi) * 11) % 1) < .55)
        rgb[tooth] = h('cfc6ae')
        deep = r < .40
        rgb[deep] = h('c2300a')
        g[deep] = (*h('ff5a14'), 1)

    @on('front', 'top')
    def sensors(rgb, a, g, rng):
        H, W = rgb.shape[:2]
        for y, x in ((H // 2, 1), (H // 2, 3), (H // 2 - 1, W // 2), (H // 2, W - 4), (H // 2, W - 2)):
            lit(rgb, g, y, x, h('ffb02e'))

    @on('top', 'left', 'right')
    def vents(rgb, a, g, rng):
        H, W = rgb.shape[:2]
        for x in range(1, W - 1, 3):
            lit(rgb, g, H - 1, x, h('ff7a1c'))

    @on('left', 'right', 'back', 'top')
    def veins(rgb, a, g, rng):
        H, W = rgb.shape[:2]
        for _ in range(max(1, W * H // 45)):
            y, x = int(rng.integers(0, H)), int(rng.integers(0, W))
            for _ in range(6):
                if 0 <= y < H and 0 <= x < W:
                    rgb[y, x] = rgb[y, x] * .4 + np.array(h('7c1f2c')) * .6
                y += int(rng.integers(-1, 2)); x += 1

    plates = []
    for i, (z, w, hh) in enumerate(((-10.4, 13.2, 3.4), (-5.6, 14.6, 1.6), (-.6, 15.8, -.4), (4.4, 15.2, -.7), (9.4, 12.6, .6))):
        spikes = [C((s * (w / 2 - 3) - .5, -3.6 - (i % 2), 2.0), (1, 4 + (i % 2), 1), 'blade') for s in (-1, 1)]
        plates.append(P('plate%d' % i, (0, hh, z), (-.10 + i * .055, 0, 0),
                        [C((-w / 2, 0, 0), (w, 2, 6), 'steel', both(rivets(), vents))] + spikes +
                        [C((-w / 2 - .8, 1.2, .6), (1, 4, 4.6), 'steel', rivets()), C((w / 2 - .2, 1.2, .6), (1, 4, 4.6), 'steel', rivets())]))

    legs = []
    for i, (z, yaw) in enumerate(((-6, -.66), (1, .04), (8, .72))):
        tibia = P('tibiaR%d' % i, (-10.5, 0, 0), (0, 0, -1.80),
                  [C((-13, -1.2, -1.2), (13, 2.4, 2.4), 'steel', bands(5, h('5e3018'), 2, .5)),
                   C((-9, -2.2, -.5), (6, 1, 1), 'blade'), C((-20, -.6, -.6), (8, 1.2, 1.2), 'blade'),
                   C((-1.8, -1.9, -1.9), (3.6, 3.8, 3.8), 'rust', rivets())])
        legs.append(P('legR%d' % i, (-5.2, 12.5, z), (0, yaw, .62),
                      [C((-11, -1.7, -1.7), (12, 3.4, 3.4), 'steel', rivets()),
                       C((-8, -2.8, -.9), (6, 1.4, 1.8), 'rust')], [tibia]))
    legs += [mirrored(l, 'R', 'L') for l in legs]

    saw = P('foreR', (-1, 0, -8), (-.35, .35, 0),
            [C((-1.2, -1.2, -9), (2.4, 2.4, 10), 'steel', bands(4, h('9c5a2a'), 1, .6)), C((-1.6, -.8, -10.8), (3.2, 1.6, 2), 'rust')],
            [P('saw', (0, 0, -10.6), (0, 0, 0), [C((-.5, -5.5, -5.5), (1, 11, 11), 'blade', both(round_disc, on('left', 'right')(_saw_face)))])])
    claw = P('foreL', (1, 0, -8), (-.35, -.35, 0),
             [C((-1.2, -1.2, -9), (2.4, 2.4, 10), 'steel', bands(4, h('9c5a2a'), 1, .6)),
              C((-2.6, -.6, -17), (1.2, 1.2, 9), 'blade'), C((1.4, -.6, -17), (1.2, 1.2, 9), 'blade'),
              C((-.6, -2.6, -16), (1.2, 1.2, 8), 'blade')])
    armR = P('armR', (-5, 11, -8.5), (.35, .55, 0), [C((-2.2, -1.6, -8), (3, 3.2, 9), 'steel', rivets())], [saw])
    armL = P('armL', (5, 11, -8.5), (.35, -.55, 0), [C((-.8, -1.6, -8), (3, 3.2, 9), 'steel', rivets())], [claw])

    sting = P('tail4', (0, 0, 7.6), (.78, 0, 0),
              [C((-2.2, -2.2, -.4), (4.4, 4.4, 4.6), 'venom'), C((-2.6, -2.6, .2), (5.2, 1, 3), 'steel'),
               C((-.7, -.7, 4), (1.4, 1.4, 4), 'blade'), C((-.4, -.4, 7.6), (.8, .8, 4), 'blade')])
    t3 = P('tail3', (0, 0, 8), (.74, 0, 0), [C((-1.8, -1.8, -.6), (3.6, 3.6, 8.6), 'steel', bands(3, h('24130c'), 0, .7)), C((-.5, -3.2, 2), (1, 2, 3), 'blade')], [sting])
    t2 = P('tail2', (0, 0, 8.4), (.62, 0, 0), [C((-2.3, -2.3, -.8), (4.6, 4.6, 9), 'steel', bands(3, h('24130c'), 0, .7)), C((-.5, -3.8, 2), (1, 2, 4), 'blade')], [t3])
    tail = P('tail1', (0, 7, 13), (.42, 0, 0), [C((-3, -3, -1.5), (6, 6, 10), 'flesh', veins), C((-3.4, -3.5, 1.5), (6.8, 2, 5), 'steel', rivets())], [t2])

    mandR = P('mandR', (-3.6, 3.0, -6.5), (0, -.30, 0), [C((-.9, -.9, -6.5), (1.8, 1.8, 7), 'steel'), C((-.1, -.6, -10.5), (1.2, 1.2, 5), 'blade')])
    head = P('head', (0, 10.5, -9.0), (.10, 0, 0),
             [C((-4.6, -4.4, -6.5), (9.2, 9.4, 8), 'flesh', maw),
              C((-5.2, -5.4, -7.2), (10.4, 3.6, 8), 'steel', both(rivets(), sensors)),
              C((-5.3, -2, -5.8), (1, 5, 6), 'steel', rivets()), C((4.3, -2, -5.8), (1, 5, 6), 'steel', rivets())],
             [mandR, mirrored(mandR, 'R', 'L')])
    body = P('body', (0, 0, 0), (0, 0, 0),
             [C((-6.2, 5, -10), (12.4, 10, 11), 'flesh', veins), C((-7.4, 2.4, -.4), (14.8, 13, 14.4), 'flesh', veins),
              C((-5.4, 1, 1.6), (10.8, 2, 11), 'flesh', veins), C((-5, 15, -7), (10, 1.6, 18), 'belly')],
             plates + [tail])
    return P('root', kids=[body, head, armR, armL] + legs)


def _saw_face(rgb, a, g, rng):
    H, W = rgb.shape[:2]
    yy, xx = np.mgrid[0:H, 0:W]
    dy, dx = (yy + .5) / H * 2 - 1, (xx + .5) / W * 2 - 1
    r, t = np.hypot(dy, dx), np.arctan2(dy, dx)
    a[(r > .80) & (((t / (2 * np.pi) * 12) % 1) < .45)] = 0
    rgb[r < .34] = h('24130c')
    rgb[r < .14] = h('9aa0ac')


# ------------------------------------------------------------------ the Obsidian Warlord

WARLORD = {
    'skin': M(h('2a1a14'), h('5a3a28'), h('86583a'), .35, .22, (2, 2)),
    'obsidian': M(h('08070d'), h('1d1a2b'), h('5d5880'), .55, .50, (2, 3)),
    'gold': M(h('5a3206'), h('c98a1e'), h('ffe38a'), .45, .42),
    'fur': M(h('6b3a10'), h('c07a26'), h('ecb35a'), .55, .20),
    'cloth': M(h('2e0508'), h('7e1018'), h('c4302a'), .30, .22, (3, 1)),
    'wood': M(h('20120a'), h('54331a'), h('86582e'), .60, .25, (1, 4)),
    'glass': M(h('0b0912'), h('352f55'), h('b9b3e6'), .8, .35),
    'bone': M(h('6e6048'), h('c9bb98'), h('f5edd4'), .45, .30),
    'teal': M(h('04383a'), h('0f8c84'), h('62e0c4'), .30, .22, (4, 1)),
    'green': M(h('0a3a14'), h('1f8c36'), h('86dc62'), .30, .22, (4, 1)),
    'crimson': M(h('4a0608'), h('b01a1e'), h('ff6a4a'), .30, .22, (4, 1)),
}


def plume(name, ang, mat, length, width=3.0, tip='gold', lean=0.0):
    def eye(face, rgb, a, g, rng):
        H, W = rgb.shape[:2]
        if face in ('front', 'back') and H > 8 and W >= 3:
            a[0, 0] = a[0, -1] = 0
            rgb[1:4, W // 2] = h('ffe38a')
            rgb[2, W // 2] = h('1d1a2b')
            rgb[4:, W // 2] *= .62
            for y in range(6, H - 1, 4):
                a[y, 0 if (y // 4) % 2 else -1] = 0
    return P(name, (0, 0, 0), (lean, 0, ang),
             [C((-width / 2, -length, 0), (width, length, .8), mat, eye),
              C((-width / 2 - .3, -4.4, -.35), (width + .6, 4.4, 1.5), tip)])


def warlord():
    def spots(face, rgb, a, g, rng):
        H, W = rgb.shape[:2]
        r = np.random.default_rng(H * 13 + W * 7 + len(face))
        for _ in range(max(1, H * W // 14)):
            y, x = int(r.integers(0, H)), int(r.integers(0, W))
            for dy, dx in ((0, 0), (0, 1), (1, 0)):
                if y + dy < H and x + dx < W:
                    rgb[y + dy, x + dx] = np.array(h('2a1406'))

    @on('front')
    def face(rgb, a, g, rng):
        H, W = rgb.shape[:2]
        rgb[:H // 2 + 1] *= .35
        for x in (1, 2, W - 3, W - 2):
            lit(rgb, g, 3, x, h('ff4a14'))
        rgb[5:7, 1:W - 1] = np.array(h('7e1018'))       # war paint
        rgb[6, 2:W - 2:2] = h('f5edd4')

    @on('front')
    def sun(rgb, a, g, rng):
        H, W = rgb.shape[:2]
        yy, xx = np.mgrid[0:H, 0:W]
        dy, dx = (yy + .5) / H * 2 - 1, (xx + .5) / W * 2 - 1
        r, t = np.hypot(dy, dx), np.arctan2(dy, dx)
        a[r > 1.08] = 0
        ring = (r > .72) & (((t / (2 * np.pi) * 8) % 1) < .5)
        rgb[ring] = h('5a3206')
        core = r < .42
        rgb[core] = h('ff7a1c')
        g[core] = (*h('ff6a10'), 1)

    @on('front', 'back')
    def sigil(rgb, a, g, rng):
        H, W = rgb.shape[:2]
        for i, y in enumerate(range(2, H - 2, 4)):          # stepped fret
            rgb[y, 1:W - 1] = h('ffe38a')
            rgb[y + 1, 1 + (i % 2) * 2:W - 1:4] = h('ffe38a')
        rgb[-1] = h('c98a1e')

    @on('front', 'left', 'right')
    def cracks(rgb, a, g, rng):
        """Heat showing through the volcanic glass."""
        H, W = rgb.shape[:2]
        for _ in range(max(1, H * W // 70)):
            y, x = int(rng.integers(0, H)), int(rng.integers(0, W))
            for _ in range(int(rng.integers(3, 7))):
                if 0 <= y < H and 0 <= x < W:
                    lit(rgb, g, y, x, h('ff5a14'), .85)
                y += 1
                x += int(rng.integers(-1, 2))

    def fangs(face, rgb, a, g, rng):
        H, W = rgb.shape[:2]
        if face in ('front', 'left', 'right'):
            for x in range(W):
                if x % 2:
                    a[:, x] = 0
        else:
            a[:] = 0

    @on('left', 'right')
    def shield(rgb, a, g, rng):
        H, W = rgb.shape[:2]
        yy, xx = np.mgrid[0:H, 0:W]
        dy, dx = (yy + .5) / H * 2 - 1, (xx + .5) / W * 2 - 1
        r, t = np.hypot(dy, dx), np.arctan2(dy, dx)
        a[r > 1.02] = 0
        rgb[r > .84] = h('ffe38a')
        rgb[(r > .56) & (r <= .84)] = h('0f8c84')
        rgb[(r > .56) & (r <= .84) & (((t / (2 * np.pi) * 10) % 1) < .35)] = h('b01a1e')
        rgb[(r > .46) & (r <= .56)] = h('ffe38a')
        rgb[r <= .46] = h('1d1a2b')
        skull = (np.abs(dx) < .28) & (np.abs(dy) < .30)
        rgb[skull] = h('f5edd4')
        for sx in (-.14, .14):
            eye = np.hypot(dx - sx, dy + .04) < .09
            rgb[eye] = h('ff4a14')
            g[eye] = (*h('ff4a14'), 1)

    feathers = []
    n = 9
    for i in range(n):
        ang = -1.36 + 2.72 * i / (n - 1)
        feathers.append(plume('plume%d' % i, ang, ('teal', 'crimson', 'green')[i % 3], 17 - abs(i - 4) * 1.1, 3.4))
    inner = [plume('down%d' % i, -1.1 + 2.2 * i / 6, 'crimson' if i % 2 else 'green', 9.5, 3.0) for i in range(7)]
    for k in inner:
        k.pivot = (0, 0, -.9)
    crest = P('crest', (0, -9.5, 2.5), (.16, 0, 0), [C((-3, -3, -1.4), (6, 4, 2.6), 'gold')], feathers + inner)

    jaw = P('jaw', (0, -.6, -3), (.30, 0, 0), [C((-4.4, 0, -6), (8.8, 2, 7), 'fur', spots), C((-4, -1.4, -5.8), (8, 1.6, 6), 'bone', fangs)])
    head = P('head', (0, -19, -1), (0, 0, 0),
             [C((-4, -8, -4), (8, 8, 8), 'skin', face), C((-5.6, -12, -5), (11.2, 6, 10.6), 'fur', spots),
              C((-5.6, -7, -2), (1.6, 7, 7.6), 'fur', spots), C((4, -7, -2), (1.6, 7, 7.6), 'fur', spots),
              C((-5, -11, -10.5), (10, 4.4, 6), 'fur', spots), C((-1.8, -11.6, -11.2), (3.6, 2, 2), 'obsidian'),
              C((-4.6, -6.8, -10.2), (9.2, 2, 6), 'bone', fangs),
              C((-5.4, -14.4, -2), (3, 3, 2), 'fur'), C((2.4, -14.4, -2), (3, 3, 2), 'fur'),
              C((-4.4, -12.6, -9), (2, 1.6, 2), 'gold'), C((2.4, -12.6, -9), (2, 1.6, 2), 'gold')],
             [crest, jaw])

    teeth = [C((x, -.5, -33 + i * 4.4), (2.4, 1, 3.4), 'glass') for i in range(5) for x in (-5.2, 2.8)]
    weapon = P('weapon', (0, 11, -1), (-.15, 0, 0),
               [C((-1, -1, -14), (2, 2, 20), 'wood', bands(3, h('c98a1e'), 0, .5)), C((-3, -1.3, -34), (6, 2.6, 23), 'wood', both(sigil, None)),
                C((-1.8, -1.8, 5), (3.6, 3.6, 3), 'gold')] + teeth + [C((-2, -.6, -36.5), (4, 1.2, 3), 'glass')])
    foreR = P('foreR', (-1, 11, 0), (-.45, 0, 0),
              [C((-3.4, -1, -3.2), (6.4, 11, 6.4), 'skin'), C((-3.9, 1, -3.7), (7.4, 7, 7.4), 'gold', both(bands(3, h('5a3206'), 1, .6))), C((-3, 9.4, -3), (5.6, 3.6, 5.6), 'skin')], [weapon])
    armR = P('armR', (-11, -16, 0), (.10, 0, .12),
             [C((-4.4, -2, -3.6), (7.4, 13, 7.2), 'skin'), C((-6.4, -4.6, -5.4), (10, 6.4, 10.8), 'obsidian', cracks),
              C((-7, -2.4, -3), (2, 5, 6), 'bone', _skullface), C((-6, 1.8, -5), (9, 1.2, 10), 'gold')], [foreR])
    foreL = P('foreL', (1, 11, 0), (-.75, 0, 0),
              [C((-3, -1, -3.2), (6.4, 11, 6.4), 'skin'), C((-3.5, 1, -3.7), (7.4, 7, 7.4), 'gold', both(bands(3, h('5a3206'), 1, .6))), C((-2.6, 9.4, -3), (5.6, 3.6, 5.6), 'skin'),
               C((4.2, -4, -8), (1, 16, 16), 'obsidian', shield),
               C((4.4, 11, -6.5), (.8, 8, 13), 'crimson', fringe)])
    armL = P('armL', (11, -16, 0), (.10, 0, -.12),
             [C((-3, -2, -3.6), (7.4, 13, 7.2), 'skin'), C((-3.6, -4.6, -5.4), (10, 6.4, 10.8), 'obsidian', cracks),
              C((5, -2.4, -3), (2, 5, 6), 'bone', _skullface), C((-3, 1.8, -5), (9, 1.2, 10), 'gold')], [foreL])
    cape = P('cape', (0, -18, 5.4), (.10, 0, 0), [C((-9.5, 0, 0), (19, 30, 1), 'fur', both(spots, tattered)), C((-10, -1, -.6), (20, 3, 2), 'gold')])
    front = P('loin', (0, .5, -4.6), (0, 0, 0), [C((-4, 0, -.5), (8, 14, 1), 'cloth', sigil)])
    back = P('tail', (0, .5, 4), (0, 0, 0), [C((-5, 0, -.5), (10, 13, 1), 'cloth', sigil)])
    torso = P('torso', (0, 6, 0), (0, 0, 0),
              [C((-7.4, -4, -4.4), (14.8, 5, 8.8), 'gold', both(bands(2, h('5a3206'), 1, .5))), C((-6.4, -9.6, -3.8), (12.8, 6.4, 7.6), 'skin'),
               C((-9, -19.4, -5), (18, 10.6, 10), 'obsidian', cracks), C((-9.6, -20, -5.6), (19.2, 3, 11.2), 'gold', both(bands(2, h('5a3206'), 1, .5))),
               C((-4.5, -18.6, -6.3), (9, 9, 1.2), 'gold', sun)],
              [head, armR, armL, cape, front, back])
    shin = P('shinR', (0, 9, 0), (0, 0, 0),
             [C((-3.2, 0, -3.2), (6.4, 8, 6.4), 'skin'), C((-3.8, 1, -4), (7.6, 6, 6), 'obsidian', cracks), C((-3.9, .2, -4.1), (7.8, 1.4, 7.8), 'gold'),
              C((-4, 6, -7), (8, 3, 10.6), 'obsidian'), C((-4.2, 7, -8), (2, 2, 2), 'bone'), C((-1, 7, -8.2), (2, 2, 2), 'bone'), C((2.2, 7, -8), (2, 2, 2), 'bone')])
    legR = P('legR', (-4.6, 6, 0), (0, 0, 0), [C((-4, 0, -4), (8, 10, 8), 'skin'), C((-4.4, .5, -4.4), (8.8, 3, 8.8), 'cloth')], [shin])
    return P('root', kids=[torso, legR, mirrored(legR, 'R', 'L')])


@on('left', 'right')
def _skullface(rgb, a, g, rng):
    H, W = rgb.shape[:2]
    if H >= 5 and W >= 5:
        for x in (1, W - 2):
            rgb[1:3, x] = h('16060a')
            lit(rgb, g, 2, x, h('ff4a14'))
        rgb[3, W // 2] = h('16060a')
        rgb[-1, ::2] = h('16060a')


# ------------------------------------------------------------------ the Devourer

DEVOURER = {
    'bone': M(h('5d543f'), h('c4b893'), h('fbf4da'), .55, .32, (2, 1)),
    'old': M(h('3a3226'), h('8d8062'), h('cabd94'), .70, .30, (1, 2)),
    'robe': M(h('050409'), h('17121f'), h('3a2f4a'), .45, .20, (4, 1)),
    'gold': M(h('4a2c08'), h('b07a1c'), h('ffdf86'), .45, .42),
    'soul': M(h('0a8a86'), h('35e8d2'), h('d8fff4'), .45, .05, glow=1.0),
    'owl': M(h('0b0a10'), h('2b2733'), h('6a6170'), .35, .20, (4, 1)),
    'pale': M(h('4c5a5a'), h('9cb4ae'), h('e2f4ea'), .30, .22, (4, 1)),
    'claw': M(h('0f1214'), h('3a4548'), h('b8d6d0'), .30, .30, (1, 3)),
    'paper': M(h('6e2418'), h('c8503a'), h('ffb08a'), .30, .30),
}


def devourer():
    @on('front')
    def skull(rgb, a, g, rng):
        H, W = rgb.shape[:2]
        for x0 in (1, W - 5):
            rgb[4:8, x0:x0 + 4] = h('0a0608')
            lit(rgb, g, 5, x0 + 1, h('35e8d2'))
            lit(rgb, g, 5, x0 + 2, h('d8fff4'))
            lit(rgb, g, 6, x0 + 1, h('0fa8a0'))
            lit(rgb, g, 6, x0 + 2, h('35e8d2'))
        rgb[8:10, W // 2 - 1:W // 2 + 1] = h('0a0608')
        rgb[1, 2:W - 2:2] = h('8d8062')
        rgb[2:4, W // 2] = h('8d8062')

    def ribs(face, rgb, a, g, rng):
        H, W = rgb.shape[:2]
        if face in ('front', 'back', 'left', 'right'):
            for y in range(H):
                if y % 3 == 2 or (y % 3 == 1 and y > H - 3):
                    a[y] = 0
            if face == 'front':
                mid = slice(W // 2 - 1, W // 2 + 1)
                a[:, mid] = 1
                a[H - 4:, W // 2 - 3:W // 2 + 3] = 0
        elif face == 'bottom':
            a[:] = 0

    def teeth(face, rgb, a, g, rng):
        H, W = rgb.shape[:2]
        if face in ('front', 'left', 'right') and H >= 2:
            rgb[:, 1::2] *= .30

    @on('front', 'back')
    def glyphs(rgb, a, g, rng):
        H, W = rgb.shape[:2]
        for y in range(3, H - 6, 5):
            for x in range(1, W - 1, 3):
                if rng.random() < .55:
                    lit(rgb, g, y, x, h('1fbcb0'), .8)
                    lit(rgb, g, y + 1, x + (1 if rng.random() < .5 else 0), h('0f8a84'), .8)

    def rosette(face, rgb, a, g, rng):
        round_disc(face, rgb, a, g, rng)
        H, W = rgb.shape[:2]
        if min(H, W) >= 5:
            yy, xx = np.mgrid[0:H, 0:W]
            r = np.hypot((yy + .5) / H * 2 - 1, (xx + .5) / W * 2 - 1)
            rgb[r < .55] = h('ffdf86')
            rgb[r < .28] = h('17121f')

    crest = []
    n = 11
    for i in range(n):
        ang = -1.45 + 2.9 * i / (n - 1)
        crest.append(plume('plume%d' % i, ang, 'owl' if i % 2 else 'pale', 21 - abs(i - 5) * 1.0, 3.6, 'gold'))
    low = [plume('down%d' % i, -1.2 + 2.4 * i / 7, 'pale' if i % 2 else 'owl', 12, 3.2, 'gold') for i in range(8)]
    for k in low:
        k.pivot = (0, 0, -1)
    fan = P('crest', (0, -10, 2.5), (.10, 0, 0), [C((-4, -3, -1.6), (8, 4, 3), 'gold')], crest + low)
    jaw = P('jaw', (0, -.4, 1), (.22, 0, 0), [C((-4, 0, -7), (8, 2.6, 8), 'old'), C((-3.8, -1.6, -7), (7.6, 1.8, 6), 'bone', teeth)])
    head = P('head', (0, -26, -2), (0, 0, 0),
             [C((-5.5, -11.6, -6), (11, 10, 11), 'bone', skull), C((-4.4, -2, -6.6), (8.8, 2.4, 8), 'bone', teeth),
              C((-6, -12.4, -4.6), (12, 2.4, 10), 'gold', bands(2, h('4a2c08'), 1, .5)),
              C((-7.6, -8, -2.6), (1.6, 6, 6), 'paper', rosette), C((6, -8, -2.6), (1.6, 6, 6), 'paper', rosette)],
             [fan, jaw])

    fingers = [C((x, 2.4, z), (1.1, 9.5, 1.1), 'claw', _tips) for x, z in ((-2.2, -2.4), (-.6, -2.8), (1.0, -2.4))]
    hand = P('handR', (0, 15, 0), (-.25, 0, 0), [C((-2.4, 0, -2.4), (4.8, 3, 4.4), 'old')] + fingers + [C((-.6, 1.4, 1.6), (1.1, 6, 1.1), 'claw', _tips)])
    fore = P('foreR', (0, 15, 0), (-.55, 0, 0), [C((-1.6, -.6, -1.2), (1.4, 16, 2.4), 'bone'), C((.4, -.6, -1.2), (1.4, 16, 2.4), 'old'), C((-2.2, 10, -2), (4.4, 3, 4), 'gold')], [hand])
    armR = P('armR', (-10.5, -23, 0), (.12, 0, .20),
             [C((-1.8, 0, -1.8), (3.6, 16, 3.6), 'bone'), C((-4.4, -4, -4.6), (8, 5.4, 9.2), 'robe'), C((-4.8, -4.6, -5), (8.6, 2, 10), 'gold', bands(2, h('4a2c08'), 1, .5)),
              C((-4.2, 1, -4.2), (7.4, 12, 1), 'robe', tattered), C((-4.2, 1, 3.4), (7.4, 14, 1), 'robe', tattered)], [fore])
    heart = P('heart', (0, -18.5, 0), (0, 0, 0), [C((-2.6, -2.6, -2.6), (5.2, 5.2, 5.2), 'soul')])
    front = P('robeF', (0, -1, -4.4), (0, 0, 0), [C((-6.5, 0, -.5), (13, 25, 1), 'robe', both(glyphs, tattered)), C((-2.2, 0, -1.1), (4.4, 18, 1), 'paper', tattered)])
    backp = P('robeB', (0, -23, 5.6), (.06, 0, 0), [C((-10, 0, 0), (20, 46, 1), 'robe', both(glyphs, tattered))])
    side = P('robeSR', (-7, -1, 0), (0, 0, .05), [C((-.5, 0, -4.4), (1, 22, 9), 'robe', tattered)])
    torso = P('torso', (0, 3, 0), (0, 0, 0),
              [C((-6.6, -3, -4), (13.2, 4, 8), 'old'), C((-7, -2, -4.6), (14, 2.4, 9.2), 'gold', bands(2, h('4a2c08'), 1, .5)),
               C((-1.6, -13.4, -.8), (3.2, 11, 3.2), 'old', bands(2, h('3a3226'), 1, .6)),
               C((-7.6, -25, -5), (15.2, 13, 10), 'bone', ribs), C((-10, -27, -5.8), (20, 3.6, 11.6), 'robe'),
               C((-6.4, -26.4, -6.8), (12.8, 3, 1.4), 'gold', bands(3, h('35e8d2'), 1, .5)),
               ],
              [head, armR, mirrored(armR, 'R', 'L'), heart, front, backp, side, mirrored(side, 'R', 'L')])
    shin = P('shinR', (0, 11, 0), (0, 0, 0), [C((-1.5, 0, -1.5), (3, 9, 3), 'old'), C((-2.6, 8, -6), (5.2, 2, 8), 'bone')])
    leg = P('legR', (-3.8, 4, 0), (0, 0, 0), [C((-1.8, 0, -1.8), (3.6, 11.6, 3.6), 'bone')], [shin])
    return P('root', kids=[torso, leg, mirrored(leg, 'R', 'L')])


def _tips(face, rgb, a, g, rng):
    H = rgb.shape[0]
    if face not in ('top',) and H >= 5:
        rgb[-2:] = h('d8fff4')
        g[-2:, :, :3] = h('35e8d2')
        g[-2:, :, 3] = 1


CREATURES = (
    ('griever', 'GrieverMesh', griever, GRIEVER, 'The Griever: a wet, blind bulk in riveted plate, on six steel legs.', 5),
    ('warlord', 'WarlordMesh', warlord, WARLORD, 'The Obsidian Warlord: a jaguar knight the size of a house.', 9),
    ('devourer', 'DevourerMesh', devourer, DEVOURER, 'The Devourer: Mictlantecuhtli, who keeps the dead.', 12),
)

if __name__ == '__main__':
    os.makedirs(JAVA, exist_ok=True)
    views = {}
    for name, cls, make, mats, doc, seed in CREATURES:
        root = make()
        names = [p.name for p in root.walk()]
        assert len(names) == len(set(names)), name
        tex, glow = paint(root, 256, mats, seed)
        save(tex, os.path.join(TEX, name + '.png'))
        save(glow, os.path.join(TEX, name + '_glow.png'))
        with open(os.path.join(JAVA, cls + '.java'), 'w', encoding='utf-8') as f:
            f.write(java(root, cls, doc, tex.shape[1], tex.shape[0]))
        print(name, tex.shape, len(names), 'parts', sum(len(p.cubes) for p in root.walk()), 'cubes')
        views[name] = (root, tex, glow)
    if len(sys.argv) > 1:
        out = []
        r, t, g = views['griever']
        out.append(render(r, t, g, yaw=32, pitch=14, size=(560, 560), scale=8.6, centre=(0, 8, 2)))
        for n, c in (('warlord', (0, -4, 0)), ('devourer', (0, -8, 0))):
            r, t, g = views[n]
            out.append(render(r, t, g, yaw=26, pitch=4, size=(500, 560), scale=7.0, centre=c))
        sheet(out, sys.argv[1])

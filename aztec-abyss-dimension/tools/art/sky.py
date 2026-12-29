"""Paints the Abyss's sky: the eclipse, its rays, the nebula and the skyline.

    python3 tools/art/sky.py            (needs numpy, pillow, scipy)

Everything is drawn at a deliberately low resolution and shown unfiltered, so
the sky is made of the same chunky pixels as the world under it. AbyssSkyEffects
draws these additively over a gradient it computes itself, so every colour here
is light on black: black is "nothing there".
"""
import os
import numpy as np
from PIL import Image
from scipy.ndimage import gaussian_filter

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..',
                   'src/main/resources/assets/aztecabyss/textures/environment')
os.makedirs(OUT, exist_ok=True)
rng = np.random.default_rng(1521)


def wrap_noise(h, w, scales, seed):
    """Fractal value noise that tiles left to right, 0..1."""
    r = np.random.default_rng(seed)
    out = np.zeros((h, w))
    amp_total = 0
    for i, s in enumerate(scales):
        gh, gw = max(2, h // s + 2), max(2, w // s)
        g = r.random((gh, gw))
        # Sampled by hand and not with zoom(), which stops a cell short of the
        # full turn and left a hard edge down the sky where the ends met.
        yy, xx = np.arange(h) * (gh - 1) / h, np.arange(w) * gw / w
        y0, x0 = yy.astype(int), xx.astype(int)
        fy, fx = (yy - y0)[:, None], (xx - x0)[None, :]
        y1, x1 = np.minimum(y0 + 1, gh - 1), (x0 + 1) % gw
        z = (g[y0][:, x0] * (1 - fx) + g[y0][:, x1] * fx) * (1 - fy) \
            + (g[y1][:, x0] * (1 - fx) + g[y1][:, x1] * fx) * fy
        a = 0.55 ** i
        out += z * a
        amp_total += a
    out /= amp_total
    return (out - out.min()) / (out.max() - out.min())


def angular_noise(theta, freqs, seed):
    r = np.random.default_rng(seed)
    v = np.zeros_like(theta)
    for f in freqs:
        v += np.sin(theta * f + r.random() * 6.283) * r.random()
    v -= v.min()
    return v / v.max()


def save_rgba(rgb, a, name):
    img = np.dstack([np.clip(rgb, 0, 1), np.clip(a, 0, 1)])
    Image.fromarray((img * 255).astype(np.uint8), 'RGBA').save(os.path.join(OUT, name), optimize=True)


def eclipse():
    n = 256
    y, x = np.mgrid[0:n, 0:n]
    u, v = (x + .5) / n * 2 - 1, (y + .5) / n * 2 - 1
    r, t = np.hypot(u, v), np.arctan2(v, u)
    disc = 0.36
    d = np.clip(r - disc, 0, None)
    # Streamers: long tongues of corona, uneven round the edge.
    streams = angular_noise(t, [3, 5, 7, 11, 13, 19, 23], 4)
    fine = angular_noise(t, [31, 43, 57, 71, 89], 9)
    reach = 0.10 + 0.34 * streams ** 1.7 + 0.06 * fine
    corona = np.exp(-d / (reach * 0.55)) * (0.55 + 0.45 * fine)
    ring = np.exp(-(d / 0.012) ** 2) * 1.2 + np.exp(-d / 0.03) * 0.8
    edge = np.clip((1 - r) / 0.25, 0, 1) ** 1.5
    lum = (corona * 0.85) * edge
    rgb = np.zeros((n, n, 3))
    hot, mid, cool = np.array([1, .93, .72]), np.array([1, .52, .16]), np.array([.62, .08, .10])
    k = np.clip(lum * 1.35, 0, 1)[..., None]
    rgb = np.where(k > .5, mid + (hot - mid) * (k - .5) * 2, cool + (mid - cool) * k * 2) * np.clip(lum * 1.6, 0, 1)[..., None]
    rgb += ring[..., None] * np.array([1, .88, .62]) * edge[..., None]
    # The diamond: one bead of sun breaking past the rim.
    bx, by = np.cos(-0.9) * disc, np.sin(-0.9) * disc
    b = np.hypot(u - bx, v - by)
    rgb += (np.exp(-(b / .035) ** 2) * 1.6 + np.exp(-b / .07) * .5)[..., None] * np.array([1, .97, .88])
    rgb[r < disc - .004] = 0
    q = np.round(np.clip(rgb, 0, 1) * 22) / 22
    save_rgba(q, np.ones((n, n)), 'eclipse.png')
    # The dark disc itself, drawn normally over the corona, faintly carved.
    a = (r < disc - .002).astype(float)
    c = np.zeros((n, n, 3)) + np.array([.014, .006, .016])
    carve = np.zeros((n, n))
    for rr, w in ((.30, .006), (.225, .005), (.13, .005)):
        carve += np.abs(r - rr) < w
    seg = np.abs(((t / (np.pi * 2) * 20) % 1) - .5) < .04
    carve += seg & (r > .235) & (r < .30)
    seg = np.abs(((t / (np.pi * 2) * 8) % 1) - .5) < .10
    carve += seg & (r > .13) & (r < .225)
    # A face at the centre: Tonatiuh's, reduced to eyes and tongue.
    for ex in (-.05, .05):
        carve += np.hypot(u - ex, v + .025) < .022
    carve += (np.abs(u) < .020) & (v > .035) & (v < .095)
    c += np.clip(carve, 0, 1)[..., None] * np.array([.20, .045, .03])
    save_rgba(c, a, 'eclipse_disc.png')


def rays():
    n = 256
    y, x = np.mgrid[0:n, 0:n]
    u, v = (x + .5) / n * 2 - 1, (y + .5) / n * 2 - 1
    r, t = np.hypot(u, v), np.arctan2(v, u)
    s = angular_noise(t, [5, 8, 13, 17, 21], 33) ** 3
    fall = np.clip((r - .16) / .12, 0, 1) * np.clip(1 - r, 0, 1) ** 1.6
    lum = np.round(s * fall * 16) / 16
    save_rgba(lum[..., None] * np.array([1, .45, .18]), np.ones((n, n)), 'rays.png')


def nebula():
    h, w = 128, 512
    base = wrap_noise(h, w, [64, 32, 16, 8, 4], 7)
    dust = wrap_noise(h, w, [48, 24, 12, 6], 21)
    yy = (np.arange(h) + .5) / h
    wave = .5 + .10 * np.sin(np.arange(w) / w * 2 * np.pi * 2 + .6)
    band = np.exp(-((yy[:, None] - wave[None, :]) / .20) ** 2)
    lum = np.clip((base - .38) * 2.0, 0, 1) * band
    lum *= 1 - np.clip((dust - .52) * 3.2, 0, 1) * .8
    hue = wrap_noise(h, w, [128, 64], 3)[..., None]
    a, b = np.array([.62, .10, .30]), np.array([.16, .22, .62])
    rgb = (a * hue + b * (1 - hue)) * lum[..., None] * 1.15
    core = np.clip(lum - .5, 0, 1)[..., None] * np.array([.9, .55, .45])
    rgb = np.round(np.clip(rgb + core, 0, 1) * 26) / 26
    # Dust of tiny stars thick along the band.
    st = rng.random((h, w)) < .012 * band
    rgb[st] += rng.random((st.sum(), 1)) * .7 * np.array([1, .9, .85])
    save_rgba(rgb, np.ones((h, w)), 'nebula.png')


def skyline():
    """Two silhouettes as alpha: R holds the far range, G the near ruins."""
    h, w = 128, 1024
    far, near = np.zeros((h, w), bool), np.zeros((h, w), bool)
    yy = np.arange(h)[:, None]
    # Far: volcanoes and mesas.
    x = np.arange(w)
    prof = 20 + 12 * np.sin(x / w * 2 * np.pi * 3 + 1) + 7 * np.sin(x / w * 2 * np.pi * 7) + 4 * np.sin(x / w * 2 * np.pi * 17 + 2)
    for cx, hh, slope in ((170, 66, 1.05), (520, 52, .95), (830, 74, 1.15), (705, 44, 1.0)):
        dist = np.minimum(np.abs(x - cx), w - np.abs(x - cx))
        cone = hh - dist * slope * .62
        cone = np.where(dist < 7, hh - 7 * slope * .62 - 2 + dist * .4, cone)
        prof = np.maximum(prof, cone)
    prof = (prof // 2) * 2
    far |= yy >= (h - prof)[None, :]

    def rect(m, x0, x1, top):
        for xx in range(int(x0), int(x1)):
            m[h - int(top):, xx % w] = True

    def pyramid(cx, steps, stepw, steph, base, broken=False):
        halfw = steps * stepw + 5
        for i in range(steps):
            rect(near, cx - halfw + i * stepw, cx + halfw - i * stepw, base + (i + 1) * steph)
        top = base + steps * steph
        if not broken:
            rect(near, cx - 5, cx + 5, top + 6)
            rect(near, cx - 7, cx + 7, top + 2)
            rect(near, cx - 1, cx + 1, top + 11)
            near[h - top - 5:h - top - 1, (cx) % w] = False
        else:
            rect(near, cx - 5, cx - 1, top + 5)
            rect(near, cx + 2, cx + 4, top + 2)

    r = np.random.default_rng(88)
    prof2 = 9 + 3 * np.sin(x / w * 2 * np.pi * 5) + r.integers(0, 3, w)
    near |= yy >= (h - prof2)[None, :]
    pyramid(256, 7, 7, 7, 8)          # behind the arena, off to one side
    pyramid(88, 5, 6, 6, 8, True)
    pyramid(424, 5, 7, 5, 8)
    pyramid(640, 6, 6, 6, 8, True)
    pyramid(905, 8, 6, 6, 8)
    for cx in (20, 150, 178, 340, 372, 505, 560, 575, 730, 748, 800, 985):
        t = int(r.integers(16, 34))
        rect(near, cx, cx + 4, t)
        if r.random() < .6:
            rect(near, cx - 1, cx + 5, t - int(r.integers(0, 3)))
        if r.random() < .35:             # a lintel to its neighbour
            rect(near, cx, cx + 17, 0)
            near[h - t:h - t + 3, [(cx + k) % w for k in range(17)]] = True
            rect(near, cx + 14, cx + 18, t)
    # Fires in the far temples: single warm pixels, kept in the blue channel.
    fires = np.zeros((h, w), bool)
    for cx in (256, 424, 905, 340, 560, 748, 985):
        col = np.where(near[:, cx % w])[0]
        if len(col):
            fires[max(0, col[0] - 2):col[0], cx % w] = True
    img = np.zeros((h, w, 4), np.uint8)
    # Far layer: its own texture; near: its own. Plain white with alpha, tinted in code.
    for name, m in (('skyline_far.png', far), ('skyline_near.png', near), ('skyline_fires.png', fires)):
        img[..., :3] = 255
        img[..., 3] = m * 255
        Image.fromarray(img, 'RGBA').save(os.path.join(OUT, name), optimize=True)


eclipse(); rays(); nebula(); skyline()
print({f: os.path.getsize(os.path.join(OUT, f)) for f in sorted(os.listdir(OUT))})

"""Paints the Maze's sky: high cloud, the moon, the sun's glare and the night lights.

    python3 tools/art/maze_sky.py            (needs numpy, pillow, scipy)

From the bottom of a forty-block corridor the only sky there is is straight
overhead, so the cloud and the lights are flat sheets drawn on a plane above the
world and not a band round the horizon. Both tile on all four sides. White on
clear: MazeSkyEffects does the colour, because the colour is the time of day.
"""
import os
import numpy as np
from PIL import Image
from scipy.ndimage import gaussian_filter

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..',
                   'src/main/resources/assets/aztecabyss/textures/environment')


def tile_noise(n, freqs, seed, stretch=1):
    """Fractal value noise that tiles both ways, 0..1."""
    r = np.random.default_rng(seed)
    out = np.zeros((n, n))
    total = 0
    for i, f in enumerate(freqs):
        gx, gy = f, max(1, f * stretch)
        g = r.random((gy, gx))
        yy, xx = np.arange(n) * gy / n, np.arange(n) * gx / n
        y0, x0 = yy.astype(int), xx.astype(int)
        fy, fx = (yy - y0)[:, None], (xx - x0)[None, :]
        fy, fx = fy * fy * (3 - 2 * fy), fx * fx * (3 - 2 * fx)
        y1, x1 = (y0 + 1) % gy, (x0 + 1) % gx
        z = (g[y0][:, x0] * (1 - fx) + g[y0][:, x1] * fx) * (1 - fy) \
            + (g[y1][:, x0] * (1 - fx) + g[y1][:, x1] * fx) * fy
        a = 0.56 ** i
        out += z * a
        total += a
    out /= total
    return (out - out.min()) / (out.max() - out.min())


def warp(img, dx, dy):
    n = img.shape[0]
    y, x = np.mgrid[0:n, 0:n]
    return img[(y + dy).astype(int) % n, (x + dx).astype(int) % n]


def save(rgb, a, name):
    img = np.dstack([np.clip(rgb, 0, 1), np.clip(a, 0, 1)])
    Image.fromarray((img * 255).astype(np.uint8), 'RGBA').save(os.path.join(OUT, name), optimize=True)


def cloud():
    n = 256
    d = (tile_noise(n, [3, 6], 7) - .5) * 70
    e = (tile_noise(n, [3, 6], 8) - .5) * 70
    v = warp(tile_noise(n, [5, 10, 20, 40], 11), d, e)
    fine = warp(tile_noise(n, [8, 16, 32, 64], 12, 2), e, d)
    a = np.clip((v * .75 + fine * .25 - .46) / .34, 0, 1) ** 1.25
    # Lit from one side: the difference between the cloud and itself moved over.
    lit = np.clip(.80 + (a - np.roll(np.roll(gaussian_filter(a, 3, mode='wrap'), 5, 0), 5, 1)) * .55, .55, 1)
    # A few flat steps, so it is made of the same stuff as the ground.
    a = np.round(a * 10) / 10
    save(np.dstack([lit] * 3), a * .92, 'maze_cloud.png')


def lights():
    """Curtains of light seen from underneath: long soft folds with a hard lower edge."""
    n = 256
    y, x = np.mgrid[0:n, 0:n]
    out = np.zeros((n, n))
    for i, (f, amp, seed) in enumerate([(2, 34, 21), (3, 22, 22), (1, 46, 23)]):
        bend = (tile_noise(n, [2, 4, 8], seed) - .5) * amp * 2
        t = ((y + bend) / n * f + i * .37) % 1.0
        fold = np.where(t < .12, t / .12, np.exp(-(t - .12) * 5.2))
        rays = .45 + .55 * tile_noise(n, [32, 64], seed + 40, 1)
        patch = np.clip(tile_noise(n, [2, 4], seed + 80) * 1.9 - .62, 0, 1)
        out += fold * rays * patch * (1.0, .8, .7)[i]
    out = np.clip(out, 0, 1)
    save(np.ones((n, n, 3)), np.round(out * 14) / 14, 'maze_lights.png')


def moon():
    n = 128
    y, x = np.mgrid[0:n, 0:n]
    u, v = (x + .5) / n * 2 - 1, (y + .5) / n * 2 - 1
    r = np.hypot(u, v)
    disc = r < .46
    seas = tile_noise(n, [3, 6, 12, 24], 31)
    body = .93 - .26 * np.clip((seas - .52) / .16, 0, 1)
    g = np.random.default_rng(5)
    for _ in range(26):
        a, d, s = g.random() * 6.283, np.sqrt(g.random()) * .42, .015 + g.random() ** 3 * .07
        c = np.hypot(u - np.cos(a) * d, v - np.sin(a) * d) / s
        body = np.where(c < 1, body * .86, np.where(c < 1.25, body * 1.07, body))
    body *= 1 - .28 * np.clip(r / .46, 0, 1) ** 4
    halo = np.exp(-np.clip(r - .46, 0, None) / .11) * .42 * np.clip((1 - r) / .4, 0, 1)
    lum = np.where(disc, body, 1.0)
    rgb = np.dstack([lum * .96, lum * .98, lum])
    save(rgb, np.where(disc, 1.0, halo), 'maze_moon.png')


def glare():
    n = 128
    y, x = np.mgrid[0:n, 0:n]
    u, v = (x + .5) / n * 2 - 1, (y + .5) / n * 2 - 1
    r = np.hypot(u, v)
    core = np.clip((.17 - r) / .02, 0, 1)
    glow = np.exp(-r / .16) * 1.0 + np.exp(-r / .42) * .30
    a = np.clip(core + glow * np.clip((1 - r) / .35, 0, 1), 0, 1)
    white = np.clip(core + np.exp(-r / .10), 0, 1)[..., None]
    rgb = np.array([1, .86, .60]) * (1 - white) + np.array([1, .99, .94]) * white
    save(rgb, a, 'maze_sun.png')


if __name__ == '__main__':
    cloud()
    lights()
    moon()
    glare()

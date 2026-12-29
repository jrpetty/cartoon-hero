#!/usr/bin/env python3
"""Bakes every sound in the game into assets/audio/*.ogg.

  python3 tools/bake_audio.py [name ...]     (needs numpy, and ffmpeg with vorbis)

Nothing here is a recording: strings are summed partials that die away the way
a plucked or bowed string's do, metal and wood are banks of ringing modes,
drums are skins, voices and horns are formants over a buzzing source, and all
of it is played in a made-up hall. The music is written out below as notes. The
calm and battle layers of a tune are the same length and share its chords, so
the game can fade between them bar for bar.
"""
import os, subprocess, sys
from multiprocessing import Pool
import numpy as np

SR = 44100
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'assets', 'audio')
TAU = 2 * np.pi


# ------------------------------------------------------------------ helpers --

def rng(seed): return np.random.default_rng(seed)
def T(dur): return np.arange(int(dur * SR)) / SR
def db(x): return 10 ** (x / 20)


def note(n):
    """'D4', 'F#3', 'Bb2' -> Hz."""
    i = 2 if n[1] in '#b' else 1
    k = {'C': 0, 'D': 2, 'E': 4, 'F': 5, 'G': 7, 'A': 9, 'B': 11}[n[0]] + (n[1] == '#') - (n[1] == 'b' and i == 2)
    return 440.0 * 2 ** ((k + 12 * (int(n[i:]) + 1) - 69) / 12)


def eq(x, pts):
    """Shape a sound's spectrum: pts = [(Hz, dB), ...], straight lines between on a log scale."""
    n = len(x)
    X = np.fft.rfft(x, 2 * n)
    f = np.fft.rfftfreq(2 * n, 1 / SR)
    g = np.interp(np.log(np.maximum(f, 1)), np.log([p[0] for p in pts]), [p[1] for p in pts])
    return np.fft.irfft(X * 10 ** (g / 20), 2 * n)[:n]


def noise(dur, r): return r.standard_normal(int(dur * SR))


def loop_eq(x, pts):
    """eq for a loop: what rings past the end comes round."""
    X = np.fft.rfft(x)
    f = np.fft.rfftfreq(len(x), 1 / SR)
    return np.fft.irfft(X * 10 ** (np.interp(np.log(np.maximum(f, 1)), np.log([p[0] for p in pts]), [p[1] for p in pts]) / 20), len(x))


def band(x, lo, hi, steep=24):
    return eq(x, [(lo / 4, -steep * 2), (lo, 0), (hi, 0), (min(hi * 4, 21000), -steep * 2)])


def fade(x, a=0.002, b=0.01):
    n, m = int(a * SR), int(b * SR)
    x = x.copy()
    if n: x[:n] *= np.linspace(0, 1, n)
    if m: x[-m:] *= np.linspace(1, 0, m)
    return x


def adsr(n, a, r, curve=1.0):
    """Swell over a seconds, hold, let go over the last r."""
    e = np.ones(n)
    k, m = min(n, int(a * SR)), min(n, int(r * SR))
    if k: e[:k] = np.sin(np.linspace(0, np.pi / 2, k)) ** (2 * curve)
    if m: e[-m:] *= np.cos(np.linspace(0, np.pi / 2, m)) ** 2
    return e


def mix(*parts):
    """[(sound, start seconds, gain), ...] added up."""
    n = max(int(s * SR) + len(x) for x, s, _ in parts)
    out = np.zeros(n)
    for x, s, g in parts:
        i = int(s * SR)
        out[i:i + len(x)] += x * g
    return out


def modes(dur, fs, amps, decays, r=None):
    """Ringing modes: a struck object."""
    t = T(dur)
    out = np.zeros(len(t))
    for f, a, d in zip(fs, amps, decays):
        if f < 20000:
            out += a * np.sin(TAU * f * t + (r.uniform(0, TAU) if r else 0)) * np.exp(-t / d)
    return out


# -------------------------------------------------------------- instruments --

def pluck(f, dur, bright=1.0, pos=0.18, sustain=1.0, inharm=0.00012, r=None):
    """A plucked string: every partial dies at its own rate, high ones first."""
    t = T(dur)
    out = np.zeros(len(t))
    for k in range(1, 40):
        fk = f * k * np.sqrt(1 + inharm * k * k)
        if fk > 15000: break
        a = abs(np.sin(np.pi * k * pos)) / k ** (1.25 / bright)
        d = sustain * 1.6 * (220 / f) ** 0.45 / (1 + (k * 0.16) ** 1.5)
        out += a * np.sin(TAU * fk * t + k * 0.7) * np.exp(-t / d)
    n = int(0.012 * SR)
    pick = band((r or rng(int(f))).standard_normal(n), 1200, 6000) * np.linspace(1, 0, n) ** 2
    out[:n] += pick * 0.18 * bright
    return fade(eq(out, [(60, -8), (110, 1), (230, 4), (420, 0), (1100, 1), (2600, 1), (6000, -2), (14000, -11)]), 0.0015, 0.05)


def bowed(f, dur, voices=4, a=0.16, rel=0.28, dark=0.5, vib=0.0045, r=None):
    """A section of bowed strings: several players, none quite together."""
    r = r or rng(int(f * 7))
    n = int(dur * SR)
    t = np.arange(n) / SR
    out = np.zeros(n)
    for v in range(voices):
        det = 2 ** (r.normal(0, 4.5) / 1200)
        rate = r.uniform(4.8, 5.9)
        depth = vib * np.clip((t - 0.25) / 0.5, 0, 1)
        ph = TAU * np.cumsum(f * det * (1 + depth * np.sin(TAU * rate * t + r.uniform(0, 6)))) / SR + r.uniform(0, TAU)
        top = min(26, int(13000 / f))
        for k in range(1, top + 1):
            out += np.sin(k * ph + k * k * 0.31) / k ** (1.0 + dark) * (0.6 + 0.4 * np.cos(k * 1.9 + v))
    out += band(noise(dur, r), 1800, 6500)[:n] * 0.06
    out = eq(out, [(40, -12), (130, 0), (280, 3), (500, 0), (900, -2), (1500, 1), (2700, 3), (5000, -3), (12000, -15)])
    return out * adsr(n, a, rel) / voices


def flute(f, dur, r=None, breath=0.5, a=0.07):
    """A wooden flute, with the breath left in."""
    r = r or rng(int(f * 3))
    n = int(dur * SR)
    t = np.arange(n) / SR
    vib = 0.005 * np.clip((t - 0.3) / 0.4, 0, 1) * np.sin(TAU * 5.1 * t)
    ph = TAU * np.cumsum(f * (1 + vib - 0.018 * np.exp(-t / 0.03))) / SR
    trem = 1 + 0.12 * np.clip((t - 0.3) / 0.4, 0, 1) * np.sin(TAU * 5.1 * t + 0.6)
    x = np.sin(ph) + 0.30 * np.sin(2 * ph + 0.4) + 0.16 * np.sin(3 * ph) + 0.05 * np.sin(4 * ph) + 0.02 * np.sin(5 * ph)
    b = band(noise(dur, r), f * 0.9, f * 3.2)[:n] * 0.10 + band(noise(dur, r), 3000, 9000)[:n] * 0.03
    chiff = band(noise(dur, r), f * 1.5, f * 5)[:n] * np.exp(-t / 0.035) * 0.4
    return (x * trem + b * breath + chiff * breath) * adsr(n, a, min(0.12, dur * 0.3)) * 0.6


def brass(f, dur, power=0.8, voices=3, a=0.07, r=None):
    """Horns: the harder they are blown, the brighter they burn."""
    r = r or rng(int(f * 5))
    n = int(dur * SR)
    t = np.arange(n) / SR
    env = adsr(n, a, min(0.25, dur * 0.4)) * (0.86 + 0.14 * np.exp(-t / 0.25))
    out = np.zeros(n)
    for v in range(voices):
        det = 2 ** (r.normal(0, 3.5) / 1200)
        ph = TAU * np.cumsum(f * det * (1 - 0.02 * np.exp(-t / 0.035) + 0.0022 * np.sin(TAU * 4.7 * t + v))) / SR + r.uniform(0, 6)
        for k in range(1, min(24, int(12000 / f)) + 1):
            out += np.sin(k * ph + 0.2 * k) * env ** (1 + k * 0.16 / power) / k ** (1.35 - 0.55 * power)
    out = eq(out, [(50, -10), (120, 0), (350, 3), (800, 3), (1500, 2), (3000, -1), (8000, -12)])
    return fade(out, 0.004, 0.02) / voices


def choir(f, dur, vowel='ah', voices=7, a=0.5, rel=0.7, r=None):
    """A few voices on an open vowel, far down the hall."""
    r = r or rng(int(f * 11))
    n = int(dur * SR)
    t = np.arange(n) / SR
    out = np.zeros(n)
    for v in range(voices):
        det = 2 ** (r.normal(0, 7) / 1200)
        ph = TAU * np.cumsum(f * det * (1 + 0.006 * np.sin(TAU * r.uniform(4.6, 5.8) * t + r.uniform(0, 6)))) / SR + r.uniform(0, 6)
        for k in range(1, min(30, int(6000 / f)) + 1):
            out += np.sin(k * ph + k * v) / k ** 1.05
    fm = {'ah': [(700, 11, 130), (1150, 8, 150), (2650, 2, 250)], 'oh': [(430, 12, 100), (820, 7, 120), (2600, -4, 250)],
          'oo': [(330, 12, 90), (700, 2, 110), (2500, -10, 250)]}[vowel]
    X = np.fft.rfft(out, 2 * n)
    fr = np.fft.rfftfreq(2 * n, 1 / SR)
    g = 0.05 + sum(10 ** (p / 20) * np.exp(-0.5 * ((fr - c) / w) ** 2) for c, p, w in fm)
    out = np.fft.irfft(X * g * np.interp(fr, [0, 90, 200, 5000, 9000], [0, 0.4, 1, 0.5, 0.02]), 2 * n)[:n]
    out += band(noise(dur, r), 1500, 6000)[:n] * 0.03
    return out * adsr(n, a, rel) / voices


SKIN = [1, 1.593, 2.136, 2.296, 2.653, 2.918, 3.156, 3.5]


def drum(f, dur=1.2, hard=0.6, ring=1.0, r=None):
    """A skin over a shell: the pitch sags as it settles."""
    r = r or rng(int(f * 13))
    t = T(dur)
    ph = TAU * np.cumsum(f * (1 + 0.55 * np.exp(-t / 0.028) * hard + 0.06 * np.exp(-t / 0.2))) / SR
    out = np.sin(ph) * np.exp(-t / (0.34 * ring))
    for i, m in enumerate(SKIN[1:]):
        out += np.sin(ph * m + i) * np.exp(-t / (0.16 * ring / (1 + i * 0.35))) * 0.34 / (1 + i * 0.45) * (0.5 + hard)
    k = int(0.03 * SR)
    out[:k] += band(r.standard_normal(k), 500, 5000) * np.linspace(1, 0, k) ** 2 * 0.6 * hard
    return fade(out, 0.001, 0.05)


def tick_drum(r, bright=1.0):
    """The rim of a frame drum, with its jingles."""
    t = T(0.22)
    x = band(noise(0.22, r), 2500, 9000) * np.exp(-t / 0.028) * 0.35
    x += modes(0.22, [r.uniform(5000, 11000) for _ in range(9)], [0.1] * 9, [r.uniform(0.03, 0.08) for _ in range(9)], r) * bright
    return x + modes(0.22, [410, 730], [0.5, 0.3], [0.02, 0.015])


# ------------------------------------------------------------------ the hall --

_irs = {}


def hall(decay, seed=1, pre=0.018, bright=0.5):
    key = (decay, seed, pre, bright)
    if key not in _irs:
        chans = []
        for ch in (0, 1):
            r = rng(seed * 10 + ch)
            t = T(decay * 1.5)
            low = band(r.standard_normal(len(t)), 90, 900) * np.exp(-t * 6.9 / decay)
            mid = band(r.standard_normal(len(t)), 900, 3500) * np.exp(-t * 6.9 / (decay * 0.75))
            high = band(r.standard_normal(len(t)), 3500, 11000) * np.exp(-t * 6.9 / (decay * 0.38)) * bright
            x = (low * 0.8 + mid + high) * np.minimum(1, t / 0.02)
            for _ in range(10):  # walls
                x[int(r.uniform(0.004, 0.06) * SR)] += r.uniform(3, 9) * r.choice([-1, 1])
            x = np.concatenate([np.zeros(int(pre * SR)), x])
            chans.append(x / np.sqrt(np.sum(x ** 2)))
        _irs[key] = chans
    return _irs[key]


def reverb(x, wet, decay=1.8, loop=False, **k):
    """x (n,) or (n, 2) -> (m, 2). A loop's tail comes round to its start."""
    if x.ndim == 1: x = np.stack([x, x], 1)
    ir = hall(decay, **k)
    n = len(x) if loop else len(x) + len(ir[0])
    size = n if loop else int(2 ** np.ceil(np.log2(n)))
    out = np.zeros((n, 2))
    for c in (0, 1):
        h = ir[c]
        if loop and len(h) > n: h = h[:n]
        w = np.fft.irfft(np.fft.rfft(x[:, c], size) * np.fft.rfft(h, size), size)[:n]
        out[:len(x), c] += x[:, c]
        out[:, c] += w * wet
    return out


def loud(x, rms_db=-20.0, peak=0.94):
    """Set how loud it is, and round off anything that would clip."""
    x = x - np.mean(x, axis=0)
    act = np.abs(x).max(axis=-1) if x.ndim > 1 else np.abs(x)
    on = act > act.max() * 0.03
    x = x * db(rms_db) / (np.sqrt(np.mean((x[on]) ** 2)) + 1e-9)
    knee = 0.7
    a = np.abs(x)
    over = a > knee
    x[over] = np.sign(x[over]) * (knee + (peak - knee) * np.tanh((a[over] - knee) / (peak - knee)))
    return x


# ------------------------------------------------------------- sound effects --

def metal(r, base, dur=0.9, n=16, ring=0.22, bright=1.0):
    fs = [base * (1 + 0.93 * i ** 1.13) * r.uniform(0.97, 1.03) for i in range(n)]
    x = modes(dur, fs, [r.uniform(0.4, 1.0) / (1 + i * 0.12 / bright) for i in range(n)], [ring * r.uniform(0.5, 1.2) / (1 + i * 0.13) for i in range(n)], r)
    t = T(dur)
    return x * 0.2 + band(noise(dur, r), 3000, 12000)[:len(t)] * np.exp(-t / 0.012) * 0.8


def wood(r, base=260, dur=0.35, hard=1.0):
    fs = [base * m * r.uniform(0.97, 1.03) for m in (1, 1.72, 2.6, 3.9, 5.3)]
    x = modes(dur, fs, [1, 0.7, 0.5, 0.35 * hard, 0.2 * hard], [0.05, 0.035, 0.024, 0.015, 0.01], r)
    t = T(dur)
    return x * 0.7 + band(noise(dur, r), 700, 5000)[:len(t)] * np.exp(-t / 0.007) * 0.8 * hard


def thud(r, f=70, dur=0.4, body=0.09):
    t = T(dur)
    ph = TAU * np.cumsum(f * (1 + 1.3 * np.exp(-t / 0.02))) / SR
    return np.sin(ph) * np.exp(-t / body) + band(noise(dur, r), 80, 700)[:len(t)] * np.exp(-t / (body * 0.6)) * 0.7


def whoosh(r, dur, f0, f1, width=0.5):
    """Air: noise whose pitch slides, by fading between bands."""
    n = int(dur * SR)
    u = np.linspace(0, 1, n)
    out = np.zeros(n)
    steps = 7
    src = r.standard_normal(n)
    for i in range(steps):
        c = f0 * (f1 / f0) ** (i / (steps - 1))
        w = np.clip(1 - np.abs(u * (steps - 1) - i), 0, 1)
        out += band(src, c * (1 - width / 2), c * (1 + width)) * w
    return out * np.sin(np.pi * u ** 0.8) ** 2


def debris(r, dur, count, base=(180, 900), decay=0.5):
    parts = []
    for _ in range(count):
        s = min(dur - 0.3, r.exponential(dur * decay))
        k = r.random()
        x = wood(r, r.uniform(*base), 0.25) if k < 0.6 else modes(0.2, [r.uniform(900, 3800) for _ in range(4)], [0.5] * 4, [r.uniform(0.008, 0.03) for _ in range(4)], r)
        parts.append((x, s, r.uniform(0.15, 0.7) * np.exp(-s / dur)))
    return mix(*parts)


def fx_sword(r):
    a = metal(r, r.uniform(1050, 1700), 0.8, ring=r.uniform(0.1, 0.24))
    b = metal(r, r.uniform(700, 1100), 0.5, n=10, ring=0.07)
    return mix((whoosh(r, 0.12, 900, 3500), 0, 0.10), (a, 0.05, 1.0), (b, 0.05 + r.uniform(0.004, 0.02), 0.5), (thud(r, 110, 0.2, 0.03), 0.05, 0.5)), 0.12, 0.6


def fx_bow(r):
    s = pluck(r.uniform(95, 125), 0.35, 0.9, 0.4, 0.10, r=r)
    return mix((wood(r, 420, 0.15, 0.4), 0, 0.25), (s, 0.0, 0.45), (whoosh(r, 0.24, 1400, 4200, 0.7), 0.015, 0.8)), 0.10, 0.6


def fx_arrow(r):
    return mix((whoosh(r, 0.07, 4000, 2200), 0, 0.2), (wood(r, r.uniform(210, 330), 0.25), 0.06, 0.7), (thud(r, 120, 0.2, 0.03), 0.06, 0.6),
               (modes(0.25, [r.uniform(170, 230)], [0.3], [0.07]) * (1 + 0.6 * np.sin(TAU * 27 * T(0.25))), 0.07, 0.6)), 0.08, 0.5


def fx_siege(r):
    t = T(1.6)
    boom = np.sin(TAU * np.cumsum(34 + 95 * np.exp(-t / 0.06)) / SR) * np.exp(-t / 0.38)
    blast = band(noise(1.6, r), 60, 1600) * np.exp(-t / 0.16)
    crack = band(noise(1.6, r), 1200, 9000) * np.exp(-t / 0.025)
    return mix((boom, 0, 0.55), (thud(r, 88, 0.6, 0.16), 0, 0.7), (blast, 0, 1.0), (crack, 0, 0.8), (debris(r, 1.4, 34, (260, 1200), 0.28), 0.05, 0.8)), 0.28, 1.5


def fx_collapse(r):
    t = T(3.0)
    rumble = band(noise(3.0, r), 28, 240) * np.minimum(1, t / 0.12) * np.exp(-t / 0.75)
    grit = band(noise(3.0, r), 300, 3500) * np.minimum(1, t / 0.2) * np.exp(-t / 0.55)
    crack = mix(*[(wood(r, r.uniform(120, 260), 0.4), s, 1.0) for s in (0.0, 0.09, 0.21)])
    return mix((crack, 0, 1.0), (rumble, 0.1, 0.8), (grit, 0.12, 0.4), (thud(r, 58, 0.9, 0.22), 0.42, 0.9), (debris(r, 2.8, 90, (140, 900), 0.34), 0.15, 1.0)), 0.25, 1.6


def fx_death(r):
    return mix((thud(r, 105, 0.4, 0.05), 0.0, 0.7), (thud(r, 78, 0.45, 0.07), 0.13 + r.uniform(0, 0.05), 0.6), (wood(r, 240, 0.25, 0.7), 0.13, 0.4),
               (metal(r, r.uniform(500, 900), 0.4, 9, 0.07, 0.9), 0.1, 0.5), (metal(r, r.uniform(800, 1500), 0.3, 7, 0.06, 0.9), 0.2, 0.35),
               (band(noise(0.35, r), 400, 3000) * np.exp(-T(0.35) / 0.08), 0.0, 0.3)), 0.10, 0.6


def fx_build(r):
    return mix(*[(wood(r, r.uniform(300, 420), 0.3, 1.2), s, g) for s, g in ((0.0, 0.8), (0.16 + r.uniform(-0.01, 0.02), 1.0))],
               (metal(r, 2400, 0.25, 6, 0.03), 0.16, 0.12)), 0.10, 0.6


def fx_chop(r):
    return mix((wood(r, r.uniform(150, 200), 0.35, 0.9), 0, 1.0), (metal(r, 2100, 0.2, 5, 0.02), 0, 0.10), (thud(r, 95, 0.2, 0.04), 0, 0.5)), 0.12, 0.7


def fx_pick(r):
    ring = modes(0.5, [r.uniform(2300, 2900) * m for m in (1, 1.52, 2.31, 3.1)], [1, 0.6, 0.4, 0.2], [0.09, 0.06, 0.04, 0.03], r)
    return mix((ring, 0, 0.5), (wood(r, 520, 0.2, 1.4), 0, 0.6), (debris(r, 0.4, 5, (900, 1800), 0.2), 0.03, 0.25)), 0.12, 0.7


def fx_select(r):
    chain = mix(*[(metal(r, r.uniform(2800, 4600), 0.18, 6, 0.03, 0.7), s, r.uniform(0.2, 0.5)) for s in np.sort(r.uniform(0, 0.09, 5))])
    return mix((chain, 0, 0.5), (band(noise(0.12, r), 500, 2600) * np.sin(np.linspace(0, np.pi, int(0.12 * SR))) ** 2, 0, 0.20), (thud(r, 150, 0.12, 0.02), 0, 0.3)), 0.06, 0.5


def fx_command(r):
    x = drum(r.uniform(150, 165), 0.35, 0.7, 0.35, r)
    return mix((x, 0, 0.7), (band(noise(0.1, r), 700, 3000) * np.linspace(1, 0, int(0.1 * SR)) ** 2, 0, 0.12), (pluck(note('D4') * r.choice([1, 1, 1.5]), 0.4, 0.8, 0.25, 0.25, r=r), 0.01, 0.35)), 0.08, 0.6


def fx_ui(r):
    return mix((wood(r, r.uniform(560, 640), 0.12, 0.5), 0, 0.7), (band(noise(0.05, r), 2500, 7000) * np.linspace(1, 0, int(0.05 * SR)) ** 3, 0, 0.15)), 0.05, 0.4


def fx_tick(r): return wood(r, 900, 0.08, 0.6), 0.0, 0.3


def fx_coin(r):
    one = lambda b: modes(0.6, [b, b * 1.51, b * 2.28, b * 3.07, b * 4.4], [1, 0.8, 0.5, 0.35, 0.2], [0.16, 0.12, 0.08, 0.06, 0.04], r)
    b = r.uniform(3100, 3500)
    return mix((one(b), 0, 0.5), (one(b * 1.19), 0.055, 0.6), (one(b * 0.94), 0.12, 0.3)), 0.08, 0.6


def fx_complete(r):
    a = [(pluck(note(n), 1.6, 1.0, 0.2, 0.8, r=r), i * 0.075, 0.7) for i, n in enumerate(('D4', 'A4', 'D5', 'F#5'))]
    return mix((wood(r, 330, 0.3), 0, 0.4), *a, (bowed(note('D4'), 1.3, 3, 0.15, 0.7, r=r), 0.05, 0.12)), 0.25, 1.6


def fx_levelup(r):
    b = [(brass(note(n), d, 1.0, r=r), s, 0.36) for n, s, d in (('D4', 0, 0.2), ('D4', 0.2, 0.12), ('A4', 0.32, 0.4), ('G4', 0.66, 0.2), ('A4', 0.86, 1.3), ('F#4', 0.86, 1.3), ('D4', 0.86, 1.3))]
    d = [(drum(73, 1.2, 0.8), s, 0.8) for s in (0, 0.32, 0.86)] + [(drum(98, 0.4, 0.5, 0.5), 0.62 + i * 0.06, 0.25 + 0.06 * i) for i in range(4)]
    return mix(*b, *d, (choir(note('D4'), 1.7, a=0.3, r=r), 0.8, 0.3), (metal(r, 5200, 1.4, 14, 0.5), 0.86, 0.07)), 0.35, 2.2


def fx_alert(r):
    lo, hi = note('D3'), note('A3')
    b = [(brass(lo, 0.5, 1.15, 3, 0.05, r=r), 0, 0.6), (brass(hi, 1.15, 1.2, 3, 0.05, r=r), 0.46, 0.6), (brass(lo, 1.1, 1.0, 2, 0.08, r=r), 0.5, 0.3)]
    return mix(*b, (drum(65, 1.0, 0.7), 0.0, 0.6), (drum(65, 1.0, 0.8), 0.46, 0.7)), 0.30, 2.0


def fx_reveal(r):
    ns = ['D4', 'F4', 'A4', 'C5', 'D5', 'F5', 'A5', 'D6']
    h = [(pluck(note(n), 2.0, 1.1, 0.3, 1.0, r=r), i * 0.06, 0.5) for i, n in enumerate(ns)]
    return mix(*h, (choir(note('D4'), 2.2, 'oh', a=0.8, r=r), 0.1, 0.35), (choir(note('A4'), 2.0, 'ah', a=0.7, r=r), 0.3, 0.3), (metal(r, 6100, 1.8, 16, 0.7), 0.45, 0.08)), 0.45, 2.6


def fx_power(r):
    return mix((whoosh(r, 0.7, 260, 2600, 0.8), 0, 0.5), (choir(note('D4'), 0.9, 'oh', a=0.15, rel=0.6, r=r), 0.05, 0.35),
               (modes(1.4, [note(n) * 2 for n in ('D5', 'A5', 'E6')], [0.5, 0.4, 0.3], [0.5, 0.4, 0.3], r), 0.3, 0.3), (drum(82, 0.9, 0.9), 0.32, 0.6)), 0.35, 2.0


def fx_heal(r):
    return mix(*[(modes(1.2, [note(n) * 2, note(n) * 5.4], [1, 0.25], [0.45, 0.12], r), i * 0.09, 0.35) for i, n in enumerate(('A4', 'D5', 'E5'))]), 0.4, 1.8


def fx_victory(r):
    mel = [('D4', 0, .28), ('D4', .3, .13), ('D4', .45, .13), ('A4', .6, .85), ('G4', 1.5, .28), ('A4', 1.8, .28), ('B4', 2.1, .28), ('D5', 2.4, 2.6)]
    har = [('F#4', .6, .85), ('D4', 1.5, .85), ('A4', 2.4, 2.6), ('F#4', 2.4, 2.6)]
    parts = [(brass(note(n), d, 1.1, r=r), s, 0.4) for n, s, d in mel] + [(brass(note(n), d, 0.9, 2, r=r), s, 0.26) for n, s, d in har]
    parts += [(bowed(note(n), d, 5, 0.1, 0.6, r=r), s, 0.3) for n, s, d in (('D3', 0, 1.5), ('G3', 1.5, 0.95), ('D3', 2.4, 2.8), ('A3', 2.4, 2.8))]
    parts += [(choir(note(n), 2.9, 'ah', a=0.25, r=r), 2.35, 0.4) for n in ('D4', 'A4', 'D5')]
    parts += [(drum(65, 1.4, 0.9), s, 0.9) for s in (0, .6, 1.5, 2.1, 2.4)] + [(drum(110, .4, .6, .5), 1.95 + i * .075, .2 + .06 * i) for i in range(6)]
    parts += [(metal(r, 4800, 2.4, 18, 0.9), 2.4, 0.08)]
    return mix(*parts), 0.4, 2.8


def fx_defeat(r):
    parts = [(bowed(note(n), d, 5, 0.3, 0.8, 0.8, r=r), s, 0.4) for n, s, d in (('D4', 0, 1.4), ('C4', 1.3, 1.4), ('A3', 2.6, 3.2), ('F3', 0, 1.4), ('E3', 1.3, 1.4), ('D3', 2.6, 3.2), ('D2', 2.6, 3.2))]
    parts += [(choir(note(n), 3.0, 'oo', a=0.6, r=r), 2.5, 0.4) for n in ('D3', 'A3', 'F3')]
    parts += [(drum(55, 1.8, 0.4, 1.4), s, 0.7) for s in (0, 1.3, 2.6, 4.2)]
    parts += [(modes(4.0, [146.8, 293, 349, 440, 590, 880], [1, .7, .6, .4, .3, .2], [1.6, 1.2, .9, .7, .5, .3], r), 2.6, 0.10)]
    return mix(*parts), 0.45, 3.0


SFX = {  # name: (maker, takes, loudness dB)
    'select': (fx_select, 4, -25), 'command': (fx_command, 4, -23), 'build': (fx_build, 4, -22), 'complete': (fx_complete, 1, -20),
    'sword': (fx_sword, 7, -20), 'bow': (fx_bow, 5, -22), 'arrowHit': (fx_arrow, 5, -23), 'siege': (fx_siege, 4, -15), 'collapse': (fx_collapse, 3, -15),
    'death': (fx_death, 5, -20), 'alert': (fx_alert, 1, -18), 'ui': (fx_ui, 3, -26), 'coin': (fx_coin, 3, -23), 'tick': (fx_tick, 2, -27),
    'reveal': (fx_reveal, 1, -19), 'levelup': (fx_levelup, 1, -17), 'chop': (fx_chop, 4, -23), 'pick': (fx_pick, 4, -25), 'power': (fx_power, 2, -19),
    'heal': (fx_heal, 1, -23), 'victory': (fx_victory, 1, -16), 'defeat': (fx_defeat, 1, -18),
}


# ------------------------------------------------------------------- the air --

def wind(dur, r, lo=120, hi=700):
    """Loops, because its slow swells are whole cycles of the loop."""
    n = int(dur * SR)
    X = np.zeros(n // 2 + 1, complex)
    f = np.fft.rfftfreq(n, 1 / SR)
    g = np.exp(-0.5 * (np.log(np.maximum(f, 1) / np.sqrt(lo * hi)) / 0.75) ** 2)
    X[:] = g * (r.standard_normal(len(f)) + 1j * r.standard_normal(len(f)))
    x = np.fft.irfft(X, n)
    t = np.arange(n) / n
    swell = 0.62 + 0.22 * np.sin(TAU * 3 * t + r.uniform(0, 6)) + 0.16 * np.sin(TAU * 7 * t + r.uniform(0, 6))
    return x / np.std(x) * swell


def wrap(out, x, s):
    """Add x to a loop at s seconds, running round the end."""
    i = (int(s * SR) + np.arange(len(x))) % len(out)
    out[i] += x


def bird(r, kind):
    parts = []
    if kind == 0:  # a warble
        f = r.uniform(3200, 4400)
        for i in range(r.integers(5, 11)):
            t = T(r.uniform(0.04, 0.09))
            parts.append((np.sin(TAU * np.cumsum(f * (1 + r.uniform(-.18, .18) * t / t[-1] + 0.02 * np.sin(TAU * 45 * t))) / SR) * np.abs(np.sin(np.pi * t / t[-1])) ** 1.5, i * r.uniform(0.09, 0.12), r.uniform(.5, 1)))
    elif kind == 1:  # two falling notes
        f = r.uniform(2300, 2900)
        for i, m in enumerate((1.0, 0.8)):
            t = T(0.28)
            parts.append((np.sin(TAU * np.cumsum(f * m * (1 - 0.03 * t / t[-1])) / SR) * np.sin(np.pi * t / t[-1]), i * 0.34, .8))
    else:  # a chatter
        f = r.uniform(4200, 5600)
        for i in range(r.integers(6, 14)):
            t = T(0.03)
            parts.append((np.sin(TAU * np.cumsum(f * (1.2 - 0.4 * t / t[-1])) / SR) * np.sin(np.pi * t / t[-1]), i * 0.06, .5))
    return mix(*parts)


def air_day(r, dur=48):
    out = np.stack([wind(dur, r), wind(dur, r)], 1) * 0.055
    for _ in range(26):
        x = bird(r, int(r.integers(0, 3))) * r.uniform(0.012, 0.055)
        p, s = r.uniform(0.1, 0.9), r.uniform(0, dur)
        wrap(out[:, 0], x * np.cos(p * np.pi / 2), s); wrap(out[:, 1], x * np.sin(p * np.pi / 2), s)
    return reverb(out, 0.5, 1.6, loop=True), -34


def air_night(r, dur=48):
    out = np.stack([wind(dur, r, 80, 400), wind(dur, r, 80, 400)], 1) * 0.05
    n = len(out)
    t = np.arange(n) / SR
    for i in range(5):  # crickets, each on its own beat (whole beats to the loop)
        f, beat, p = r.uniform(3900, 4900), round(r.uniform(1.1, 2.0) * dur) / dur, r.uniform(0.1, 0.9)
        u = (t * beat + r.random()) % 1
        pulses = (u < 0.34) * np.sin(np.pi * np.clip(u / 0.34, 0, 1)) * np.abs(np.sin(np.pi * u / 0.34 * 4))
        x = np.sin(TAU * round(f * dur) / dur * t) * pulses * r.uniform(0.006, 0.014)
        out[:, 0] += x * np.cos(p * np.pi / 2); out[:, 1] += x * np.sin(p * np.pi / 2)
    for s in (9.0, 31.5):  # an owl
        for d, L in ((0, .22), (.42, .18), (.66, .5)):
            tt = T(L)
            x = np.sin(TAU * np.cumsum(372 * (1 - 0.05 * tt / L)) / SR) * np.sin(np.pi * tt / L) * 0.05
            wrap(out[:, 0], x * 0.8, s + d); wrap(out[:, 1], x * 0.5, s + d)
    return reverb(out, 0.6, 2.2, loop=True), -35


def air_rain(r, dur=24):
    out = np.stack([wind(dur, r, 900, 6000), wind(dur, r, 900, 6000)], 1) * 0.10
    for _ in range(1500):
        x = modes(0.03, [r.uniform(1800, 6500)], [1], [0.004]) * r.uniform(0.02, 0.10)
        p, s = r.random(), r.uniform(0, dur)
        wrap(out[:, 0], x * p, s); wrap(out[:, 1], x * (1 - p), s)
    return out, -30


AIR = {'air_day': air_day, 'air_night': air_night, 'air_rain': air_rain}


# ----------------------------------------------------------------- the music --

CH = {'Dm': 'D F A', 'D': 'D F# A', 'C': 'C E G', 'G': 'G B D', 'Gm': 'G Bb D', 'F': 'F A C', 'Am': 'A C E', 'A': 'A C# E', 'Bb': 'Bb D F', 'Em': 'E G B', 'D5': 'D A D'}


def tones(ch, lo, count):
    """The chord's notes upward from `lo` Hz."""
    names = CH[ch].split()
    out = []
    for o in range(1, 8):
        for n in names:
            f = note(n + str(o))
            if f >= lo: out.append(f)
    return sorted(set(out))[:count]


def root(ch, octave): return note(CH[ch].split()[0] + str(octave))


class Score:
    """A loop being written: each instrument has its place and its own send to the hall."""
    def __init__(s, bpm, bars, beats=4, seed=1):
        s.b = 60 / bpm
        s.beats = beats
        s.n = int(round(bars * beats * s.b * SR))
        s.dry = np.zeros((s.n, 2)); s.wet = np.zeros((s.n, 2))
        s.r = rng(seed)

    def put(s, x, beat, gain=1.0, pan=0.5, wet=0.4):
        i = int(beat * s.b * SR + s.r.normal(0, 0.004) * SR)
        idx = (i + np.arange(len(x))) % s.n
        for c, g in ((0, np.cos(pan * np.pi / 2)), (1, np.sin(pan * np.pi / 2))):
            np.add.at(s.dry[:, c], idx, x * g * gain) if len(x) > s.n else s.dry.__setitem__((idx, c), s.dry[idx, c] + x * g * gain)
            s.wet[idx, c] += x * g * gain * wet

    def line(s, text, inst, start=0, gain=1.0, pan=0.5, wet=0.4):
        """'D4:1 A4:.5 -:.5': notes and their beats; '-' rests."""
        b = start
        for tok in text.split():
            n, d = tok.split(':')
            d = float(d)
            if n != '-':
                s.put(inst(note(n), d * s.b), b, gain * s.r.uniform(0.88, 1.06), pan, wet)
            b += d

    def done(s, decay=2.6, level=-21):
        w = reverb(s.wet, 1.0, decay, loop=True)
        x = s.dry + (w - s.wet) * 0.9
        # The desk: a little less boxiness, more air.
        for c in (0, 1): x[:, c] = loop_eq(x[:, c], [(30, -9), (55, -1), (200, 0), (380, -2.5), (1000, 0.5), (2500, 4), (6000, 7), (12000, 8)])
        return loud(x, level)


# The tune the whole score is built from, first heard on the flute.
THEME_A = 'D4:1.5 E4:.5 F4:1 A4:1  G4:1.5 F4:.5 E4:1 C4:1  D4:1.5 E4:.5 F4:1 G4:1  A4:3 -:1 ' \
          'C5:1.5 B4:.5 A4:1 G4:1  A4:1.5 G4:.5 F4:1 E4:1  F4:1 E4:1 D4:1 C4:1  D4:3 -:1 '
THEME_B = 'A4:1.5 B4:.5 C5:1 D5:1  C5:1 B4:1 G4:2  A4:1.5 G4:.5 F4:1 A4:1  E4:3 -:1 ' \
          'F4:1.5 G4:.5 A4:1 C5:1  B4:1 A4:1 G4:1 E4:1  F4:1 G4:.5 F4:.5 E4:1 C4:1  D4:3 -:1 '
CH_A = 'Dm C Dm Am F Dm Bb Dm'.split()
CH_B = 'F G Dm Am Bb G C Dm'.split()


def low_oct(text): return ' '.join(t if t[0] == '-' else t.split(':')[0][:-1] + str(int(t.split(':')[0][-1]) - 1) + ':' + t.split(':')[1] for t in text.split())
def high_oct(text): return ' '.join(t if t[0] == '-' else t.split(':')[0][:-1] + str(int(t.split(':')[0][-1]) + 1) + ':' + t.split(':')[1] for t in text.split())


def lute(s, chords, pattern, start=0, gain=0.5, pan=0.35, lo=140, bright=0.9):
    """Broken chords: pattern = chord-note numbers, evenly across the bar."""
    for i, ch in enumerate(chords):
        fs = tones(ch, lo, 6)
        s.put(pluck(root(ch, 2), 2.6, 0.7, 0.2, 1.3, r=s.r), start + i * s.beats, gain * 1.1, 0.45, 0.3)
        for j, k in enumerate(pattern):
            if k is None: continue
            s.put(pluck(fs[k] * 2 ** (s.r.normal(0, 2) / 1200), 1.9, bright, 0.16, 0.9, r=s.r), start + i * s.beats + j * s.beats / len(pattern), gain * s.r.uniform(0.6, 0.95) * (1.15 if j == 0 else 1), pan, 0.35)


def pad(s, chords, start=0, gain=0.30, voices=4, dark=0.7, oct=3):
    for i, ch in enumerate(chords):
        d = s.beats * s.b + 0.7
        for f, p in zip([root(ch, oct - 1)] + tones(ch, 175, 3), (0.5, 0.25, 0.7, 0.4)):
            s.put(bowed(f, d, voices, 0.7, 0.9, dark, r=s.r), start + i * s.beats - 0.2, gain, p, 0.6)


def voices(s, chords, start=0, gain=0.3, vowel='oh'):
    for i, ch in enumerate(chords):
        for f, p in zip(tones(ch, 140, 3), (0.3, 0.7, 0.5)):
            s.put(choir(f, s.beats * s.b + 0.8, vowel, r=s.r), start + i * s.beats - 0.2, gain, p, 0.9)


def beatline(s, bars, hits, start=0, gain=0.5):
    """hits: [(beat, 'low'|'mid'|'tick', gain)], every bar."""
    for b in range(bars):
        for at, k, g in hits:
            x = {'low': lambda: drum(66, 1.3, 0.55, 1.0, s.r), 'big': lambda: drum(61, 1.6, 1.0, 1.1, s.r), 'mid': lambda: drum(118, 0.6, 0.6, 0.55, s.r), 'tick': lambda: tick_drum(s.r)}[k]()
            s.put(x, start + b * s.beats + at, gain * g * s.r.uniform(0.85, 1.05), {'low': 0.5, 'big': 0.5, 'mid': 0.62, 'tick': 0.72}[k], 0.35)


def m_hearth():
    """Calm: a lute by the fire, then the tune."""
    s = Score(80, 32, seed=11)
    whole = CH_A + CH_B + CH_A + CH_B
    lute(s, whole, [0, 2, 3, 1, 4, 3, 2, 1], gain=0.5)
    pad(s, whole[8:], 32, 0.17)
    s.line(THEME_A, lambda f, d: flute(f * 2, d, s.r), 32, 0.30, 0.6, 0.8)
    s.line(THEME_B, lambda f, d: bowed(f, d + 0.1, 2, 0.09, 0.2, 0.45, r=s.r), 64, 0.42, 0.42, 0.7)
    s.line(THEME_A, lambda f, d: pluck(f * 2, 1.8, 1.1, 0.12, 0.9, r=s.r), 96, 0.42, 0.68, 0.5)
    beatline(s, 16, [(0, 'low', .5), (2.5, 'mid', .22), (3, 'tick', .25)], 64, 0.55)
    return s.done()


def m_hearth_war():
    s = Score(80, 32, seed=12)
    whole = CH_A + CH_B + CH_A + CH_B
    war(s, whole)
    s.line(low_oct(THEME_A), lambda f, d: brass(f * 2, d, 0.95, r=s.r), 32, 0.34, 0.4, 0.6)
    s.line(low_oct(THEME_B), lambda f, d: brass(f * 2, d, 1.0, r=s.r), 96, 0.34, 0.4, 0.6)
    return s.done(2.0, -18)


def war(s, chords, sub=8):
    """What a battle adds to any tune: drums, driving low strings, horns on the turn."""
    beatline(s, len(chords), [(0, 'big', 1.0), (.75, 'mid', .4), (1.5, 'low', .7), (2, 'big', .75), (2.75, 'mid', .4), (3, 'mid', .55), (3.5, 'low', .6)] if s.beats == 4
             else [(0, 'big', 1.0), (1, 'mid', .45), (1.5, 'mid', .4), (2, 'low', .7), (2.5, 'mid', .5)], 0, 0.8)
    for b in range(0, len(chords), 4):  # a roll into every fourth bar's end
        for i in range(6):
            s.put(drum(95, 0.4, 0.6, 0.5, s.r), (b + 4) * s.beats - 1 + i / 6, 0.18 + 0.07 * i, 0.4, 0.3)
    for i, ch in enumerate(chords):
        lo = root(ch, 2)
        for j in range(sub):
            f = lo * (1.5 if j % 4 == 3 and ch not in ('Bb',) else (2 if j % 4 == 2 else 1))
            s.put(bowed(f, 0.21, 4, 0.012, 0.09, 0.15, 0, r=s.r), i * s.beats + j * s.beats / sub, 0.62 * (1.2 if j % 4 == 0 else 0.85), 0.42, 0.25)
        if i % 4 == 3:
            for f in tones(ch, 140, 3):
                s.put(brass(f, s.b * 1.8, 1.05, 2, 0.12, r=s.r), i * s.beats + s.beats - 2, 0.2, 0.55, 0.5)


ROAD_CH = 'D D C G D Am G D  G D C D G Am C D'.split()
ROAD = 'A4:1 B4:.5 A4:1 F#4:.5  A4:1 D5:.5 A4:1.5  G4:1 E4:.5 C4:1 E4:.5  D4:1 G4:.5 B4:1.5 ' \
       'A4:1 B4:.5 D5:1 B4:.5  C5:1 A4:.5 E4:1.5  G4:1 F#4:.5 E4:1 G4:.5  D4:2.5 -:.5 ' \
       'B4:1 D5:.5 B4:1 G4:.5  A4:1 F#4:.5 D4:1.5  E4:1 G4:.5 C5:1 G4:.5  F#4:1 A4:.5 D5:1.5 ' \
       'B4:1 A4:.5 G4:1 B4:.5  C5:1 A4:.5 E4:1 A4:.5  G4:1 E4:.5 C4:1 E4:.5  D4:2.5 -:.5 '


def m_road():
    """Calm: a dance in six, dulcimer and drum, for a fair day's march."""
    s = Score(72, 32, 3, seed=21)
    whole = ROAD_CH + ROAD_CH
    lute(s, whole, [0, 2, 1, 3, 2, 1], gain=0.42, pan=0.3)
    beatline(s, 32, [(0, 'low', .55), (1, 'tick', .22), (1.5, 'mid', .35), (2.5, 'tick', .3)], 0, 0.55)
    s.line(high_oct(ROAD), lambda f, d: pluck(f, 1.5, 1.25, 0.1, 0.75, 0.0003, r=s.r), 0, 0.42, 0.66, 0.5)
    s.line(high_oct(ROAD), lambda f, d: flute(f, d, s.r, 0.6, 0.04), 48, 0.27, 0.55, 0.7)
    pad(s, ROAD_CH, 48, 0.15)
    return s.done(2.2)


def m_road_war():
    s = Score(72, 32, 3, seed=22)
    whole = ROAD_CH + ROAD_CH
    war(s, whole, 6)
    s.line(ROAD, lambda f, d: brass(f, d, 0.9, 2, 0.04, r=s.r), 48, 0.30, 0.4, 0.6)
    return s.done(2.0, -18)


VIGIL_CH = 'Dm Bb F C Dm Bb Gm A  Dm C Bb F Gm Dm A Dm'.split()
VIGIL = 'A4:3 F4:1  Bb4:2 A4:1 G4:1  A4:3 C5:1  G4:4  F4:3 A4:1  D5:2 C5:1 Bb4:1  Bb4:2 G4:2  A4:4 ' \
        'D5:3 A4:1  C5:2 Bb4:1 G4:1  Bb4:3 F4:1  A4:4  G4:2 Bb4:1 D5:1  A4:2 F4:2  E4:2 C#4:2  D4:4 '


def m_vigil():
    """Calm: strings and voices, for the hour before."""
    s = Score(66, 24, seed=31)
    whole = VIGIL_CH + VIGIL_CH[8:]
    pad(s, whole, 0, 0.26, 5)
    voices(s, VIGIL_CH[8:], 32, 0.30)
    lute(s, whole, [0, None, 2, None, 3, None, 2, 1], gain=0.34, pan=0.62, lo=200)
    s.line(VIGIL, lambda f, d: bowed(f, d * 1.02, 3, 0.18, 0.3, 0.4, r=s.r), 0, 0.42, 0.4, 0.8)
    s.line(VIGIL[VIGIL.index('D5:3'):], lambda f, d: flute(f, d, s.r), 64, 0.34, 0.6, 0.9)
    return s.done(3.2)


def m_vigil_war():
    s = Score(66, 24, seed=32)
    whole = VIGIL_CH + VIGIL_CH[8:]
    war(s, whole)
    voices(s, whole, 0, 0.35, 'ah')
    s.line(VIGIL[VIGIL.index('D5:3'):], lambda f, d: brass(f, d, 1.0, r=s.r), 64, 0.34, 0.4, 0.6)
    return s.done(2.4, -18)


def m_title():
    """The title screen: the tune with banners up."""
    s = Score(76, 32, seed=41)
    lute(s, CH_A, [0, 2, 3, 1, 4, 3, 2, 1], 0, 0.5)
    s.line(THEME_A, lambda f, d: flute(f * 2, d, s.r), 0, 0.28, 0.6, 0.9)
    pad(s, CH_B + CH_A + CH_B, 32, 0.24, 5)
    lute(s, CH_B, [0, 2, 3, 1, 4, 3, 2, 1], 32, 0.4)
    s.line(THEME_B, lambda f, d: bowed(f, d * 1.03, 5, 0.12, 0.25, 0.3, r=s.r), 32, 0.5, 0.42, 0.7)
    s.line(THEME_A, lambda f, d: brass(f, d * 0.97, 0.85, 4, 0.07, r=s.r), 64, 0.42, 0.42, 0.7)
    s.line(high_oct(THEME_A), lambda f, d: bowed(f, d * 1.03, 5, 0.1, 0.25, 0.3, r=s.r), 64, 0.2, 0.6, 0.7)
    voices(s, CH_A + CH_B, 64, 0.40, 'ah')
    s.line(THEME_B, lambda f, d: brass(f, d * 0.97, 1.0, 4, 0.07, r=s.r), 96, 0.42, 0.42, 0.7)
    s.line(high_oct(THEME_B), lambda f, d: bowed(f, d * 1.03, 5, 0.1, 0.25, 0.3, r=s.r), 96, 0.24, 0.6, 0.7)
    beatline(s, 8, [(0, 'low', .6), (2, 'low', .4), (3, 'mid', .25)], 32, 0.6)
    beatline(s, 16, [(0, 'big', .9), (1.5, 'low', .45), (2, 'low', .7), (3, 'mid', .4), (3.5, 'mid', .35)], 64, 0.65)
    return s.done(3.0, -19)


MUSIC = {'music_hearth': m_hearth, 'music_hearth_war': m_hearth_war, 'music_road': m_road, 'music_road_war': m_road_war,
         'music_vigil': m_vigil, 'music_vigil_war': m_vigil_war, 'music_title': m_title}


# --------------------------------------------------------------------- output --

def write(name, x, q):
    x = np.asarray(x, np.float32)
    ch = 1 if x.ndim == 1 else 2
    path = os.path.join(OUT, name + '.ogg')
    subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-f', 'f32le', '-ar', str(SR), '-ac', str(ch), '-i', '-', '-map_metadata', '-1', '-fflags', '+bitexact',
                    '-flags:a', '+bitexact', '-c:a', 'libvorbis', '-q:a', str(q), path], input=x.tobytes(), check=True)
    return '%-18s %5.1f s  %4d KB  peak %.2f' % (name, len(x) / SR, os.path.getsize(path) // 1024, np.abs(x).max())


def job(name):
    if name in MUSIC: return write(name, MUSIC[name](), 3)
    if name in AIR:
        x, level = AIR[name](rng(77))
        return write(name, loud(x, level), 2)
    make, takes, level = SFX[name]
    out = []
    for k in range(takes):
        x, wet, decay = make(rng(hash_name(name) + k))
        y = reverb(x, wet, decay)[:, 0] if takes > 1 else reverb(x, wet, decay)
        y = loud(y, level)
        env = np.abs(y).max(axis=1) if y.ndim > 1 else np.abs(y)
        end = len(env) - np.argmax(env[::-1] > 0.0015)
        y = y[:end]
        k2 = min(len(y), int(0.03 * SR))
        ramp = np.linspace(1, 0, k2)
        y[-k2:] *= ramp if y.ndim == 1 else ramp[:, None]
        out.append(write(name if takes == 1 else '%s_%d' % (name, k + 1), y, 4))
    return '\n'.join(out)


def hash_name(s): return sum(ord(c) * 31 ** i for i, c in enumerate(s)) % 100003


if __name__ == '__main__':
    os.makedirs(OUT, exist_ok=True)
    names = sys.argv[1:] or list(SFX) + list(AIR) + list(MUSIC)
    with Pool(min(4, os.cpu_count() or 1)) as p:
        for line in p.imap_unordered(job, names): print(line, flush=True)

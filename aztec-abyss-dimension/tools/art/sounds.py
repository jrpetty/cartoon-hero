"""Synthesises every sound the mod owns: war drums, slit logs, conch shells, a
clay flute, a death whistle, and three layers of music that fit on top of each
other.

    python3 tools/art/sounds.py        (needs numpy, scipy, soundfile)

Nothing is sampled. The instruments are the ones the Mexica had - the huehuetl
(a standing skin drum), the teponaztli (a slit log with two tongues), shell
trumpets, clay flutes, and the skull-shaped whistle that is supposed to sound
like a person - modelled closely enough to be recognised and then put in a very
large room.

The music is three loops of exactly the same length. AbyssMusic plays all three
at once and only ever moves their volumes, so the drums come in on the beat of a
flute line that was already playing. The Maze has three of its own, built the
same way out of gears instead of drums.
"""
import json
import os
import sys
import numpy as np
import soundfile as sf
from scipy.signal import butter, sosfilt, fftconvolve

SR = 44100
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..',
                   'src/main/resources/assets/aztecabyss/sounds')
os.makedirs(OUT, exist_ok=True)
R = np.random.default_rng(1325)


# ---------------------------------------------------------------- tools

def t_(d):
    return np.arange(int(SR * d)) / SR


def noise(n):
    return R.standard_normal(n)


def bp(x, lo, hi, order=2):
    return sosfilt(butter(order, [lo, min(hi, SR / 2 - 100)], 'band', fs=SR, output='sos'), x)


def lp(x, f, order=2):
    return sosfilt(butter(order, f, 'low', fs=SR, output='sos'), x)


def hp(x, f, order=2):
    return sosfilt(butter(order, f, 'high', fs=SR, output='sos'), x)


def env(n, a, d, curve=1.0):
    """Attack in seconds, then exponential decay with time constant d."""
    t = np.arange(n) / SR
    e = np.exp(-np.maximum(0, t - a) / d) ** curve
    if a > 0:
        e *= np.minimum(1, t / a)
    return e


def phase(freq):
    return 2 * np.pi * np.cumsum(freq) / SR


def swell(n, up, down):
    e = np.ones(n)
    u, d = int(up * SR), int(down * SR)
    if u:
        e[:u] = np.sin(np.linspace(0, np.pi / 2, u)) ** 2
    if d:
        e[-d:] *= np.cos(np.linspace(0, np.pi / 2, d)) ** 2
    return e


def put(buf, x, at, g=1.0):
    i = int(round(at * SR))
    if i >= len(buf):
        return
    n = min(len(x), len(buf) - i)
    buf[i:i + n] += x[:n] * g


_IR = {}


def room(x, size=1.6, wet=.28, dark=3500, seed=0, pre=.012):
    key = (size, dark, seed)
    if key not in _IR:
        r = np.random.default_rng(900 + seed)
        n = int(SR * size)
        ir = r.standard_normal(n) * np.exp(-np.arange(n) / SR / (size / 5.0))
        ir = lp(ir, dark)
        ir = np.concatenate([np.zeros(int(pre * SR)), ir])
        _IR[key] = ir / np.sqrt(np.sum(ir ** 2))
    w = fftconvolve(x, _IR[key])
    out = np.zeros(len(w))
    out[:len(x)] += x
    return out + w * wet


def drive(x, k):
    return np.tanh(x * k) / np.tanh(k)


# ---------------------------------------------------------------- instruments

def huehuetl(pitch=58, d=.55, snap=.5, hard=1.0):
    n = int(SR * (d * 3.2))
    t = np.arange(n) / SR
    f = pitch * (1 + 1.5 * np.exp(-t / .028) + .10 * np.exp(-t / .16))
    x = np.sin(phase(f)) * env(n, .001, d * .55)
    x += .55 * np.sin(phase(f * 1.59)) * env(n, .001, d * .26)
    x += .36 * np.sin(phase(f * 2.14)) * env(n, .001, d * .17)
    x += .22 * np.sin(phase(f * 3.60)) * env(n, .001, d * .09)
    x += snap * bp(noise(n), 260, 1700) * env(n, .0006, .022)
    x += snap * .5 * hp(noise(n), 2500) * env(n, .0003, .006)
    return drive(x * (.9 + .5 * hard), 1.5)


def slit(pitch=330, d=.16, g=1.0):
    n = int(SR * .55)
    t = np.arange(n) / SR
    x = np.sin(2 * np.pi * pitch * t) * env(n, .0008, d)
    x += .32 * np.sin(2 * np.pi * pitch * 2.76 * t) * env(n, .0005, d * .32)
    x += .12 * np.sin(2 * np.pi * pitch * 5.4 * t) * env(n, .0004, d * .12)
    x += .22 * bp(noise(n), 700, 3200) * env(n, .0004, .009)
    return x * g


def rattle(d=.05, hard=1.0):
    n = int(SR * (d * 6))
    x = bp(noise(n), 4200, 11000) * env(n, .006, d)
    grains = np.zeros(n)
    for _ in range(16):
        put(grains, hp(noise(220), 3500) * env(220, .0002, .0012), R.random() * d * 2.2, .7)
    return (x * .55 + grains) * hard


def conch(pitch, d, bend=.90, vib=1.0, rough=.22):
    n = int(SR * d)
    t = np.arange(n) / SR
    f = pitch * (bend + (1 - bend) * (1 - np.exp(-t / .09)))
    f *= 1 + .006 * vib * np.sin(2 * np.pi * 4.6 * t) * np.minimum(1, t / .7)
    p = phase(f)
    x = np.zeros(n)
    opening = np.minimum(1, t / .22)
    for k in range(1, 15):
        lip = np.exp(-(k - 1) / (2.1 + 3.2 * opening))
        x += lip * np.sin(p * k + .3 * k)
    x += rough * bp(noise(n), pitch * 1.5, pitch * 7) * (.6 + .4 * np.sin(p))
    x = lp(x, 1900) + .5 * bp(x, 420, 900)
    return drive(x * swell(n, .07, min(.6, d * .4)) * .55, 1.8)


def flute(pitch, d, breath=.10, slide=0.0):
    n = int(SR * d)
    t = np.arange(n) / SR
    f = pitch * 2 ** (slide / 12 * np.exp(-t / .06))
    f *= 1 + .007 * np.sin(2 * np.pi * 5.1 * t) * np.clip((t - .18) / .5, 0, 1)
    p = phase(f)
    x = np.sin(p) + .20 * np.sin(2 * p) + .07 * np.sin(3 * p)
    x += breath * bp(noise(n), pitch * 1.6, pitch * 5) + breath * .5 * hp(noise(n), 3000) * env(n, .002, .05)
    return x * swell(n, .05, min(.30, d * .45)) * .5


def choir(pitches, d, dark=1500, vowel=(520, 980)):
    n = int(SR * d)
    t = np.arange(n) / SR
    x = np.zeros(n)
    for q in pitches:
        for v in range(5):
            f = q * 2 ** ((R.random() - .5) * .22 / 12)
            wob = 1 + .0045 * np.sin(2 * np.pi * (4.2 + R.random()) * t + R.random() * 6)
            p = phase(f * wob) + R.random() * 6
            x += 2 * ((p / (2 * np.pi)) % 1) - 1
    x = lp(x, dark) * .35 + bp(x, vowel[0] * .8, vowel[0] * 1.25) + .6 * bp(x, vowel[1] * .85, vowel[1] * 1.2)
    return x / (len(pitches) * 2.2) * swell(n, min(.9, d * .3), min(1.2, d * .35))


def death_whistle(d, lo=900, hi=1500, seed=0):
    """Two chambers fighting each other, blown much too hard."""
    r = np.random.default_rng(70 + seed)
    n = int(SR * d)
    t = np.arange(n) / SR
    k = t / d
    arc = np.sin(np.pi * np.clip(k * 1.06, 0, 1)) ** .6
    jitter = np.cumsum(r.standard_normal(n)) / SR ** .5
    jitter = hp(jitter, 2.5) * .05
    f = (lo + (hi - lo) * arc) * (1 + jitter)
    x = np.zeros(n)
    air = r.standard_normal(n)
    for mult, g in ((1.0, 1.0), (1.19, .8), (2.03, .45), (2.44, .35)):
        p = phase(f * mult)
        x += g * np.sin(p + 2.6 * lp(air, 900) + 1.4 * np.sin(p * .5))
    rasp = .5 + .5 * np.sign(np.sin(2 * np.pi * (58 + 26 * arc) * t + 3 * np.sin(2 * np.pi * 7 * t)))
    x = x * (.45 + .55 * lp(rasp, 400)) + .9 * bp(air, 1100, 5200)
    return drive(x * swell(n, d * .14, d * .42) * .5, 2.2)


def gong(pitch=62, d=3.2):
    n = int(SR * d)
    t = np.arange(n) / SR
    x = np.zeros(n)
    for m, g, k in ((1, 1, 1.4), (1.48, .7, 1.1), (2.09, .6, .9), (2.74, .5, .7), (3.61, .42, .55), (4.95, .3, .4), (6.7, .2, .28)):
        x += g * np.sin(2 * np.pi * pitch * m * t * (1 + .002 * np.sin(2 * np.pi * .9 * t + m))) * env(n, .004 + .05 * (m > 2), k)
    x += .35 * bp(noise(n), 300, 2600) * env(n, .02, .22)
    return x


def shimmer(freqs, d, spread=.05):
    n = int(SR * d)
    out = np.zeros(n)
    for i, f in enumerate(freqs):
        m = int(SR * (d - i * spread))
        t = np.arange(m) / SR
        x = (np.sin(2 * np.pi * f * t) + .35 * np.sin(2 * np.pi * f * 2.756 * t) * np.exp(-t / .12)
             + .18 * np.sin(2 * np.pi * f * 5.4 * t) * np.exp(-t / .05)) * env(m, .002, .55)
        put(out, x, i * spread)
    return out


# ---------------------------------------------------------------- writing

DB = {}


def write(name, x, peak=.90, tail=.02, quality=.45):
    x = np.asarray(x, float)
    if name in ('slam', 'round_start', 'omen', 'nova', 'downed'):
        x = x * .60 + hp(x, 170) * 2.2 + hp(x, 900) * 1.6      # so an impact is heard as well as felt
    n = int(tail * SR)
    if n:
        ramp = np.cos(np.linspace(0, np.pi / 2, n)) ** 2
        x[-n:] = (x[-n:].T * ramp).T
    x = x / (np.max(np.abs(x)) + 1e-9) * peak
    path = os.path.join(OUT, name + '.ogg')
    # In blocks: libsndfile's Vorbis encoder overruns its stack on one huge write.
    with sf.SoundFile(path, 'w', SR, 1 if x.ndim == 1 else x.shape[1], format='OGG', subtype='VORBIS',
                      compression_level=1 - quality) as f:
        for i in range(0, len(x), 8192):
            f.write(x[i:i + 8192].astype(np.float32))
    DB[name] = (len(x) / SR, float(np.sqrt(np.mean(x ** 2))), os.path.getsize(path))


def one_shots():
    # The war call: three drums closing in, and a shell over the last of them.
    b = np.zeros(int(SR * 3.6))
    for at, g, p in ((0, .8, 60), (.42, .85, 60), (.84, .9, 58), (1.05, .7, 66), (1.26, 1.25, 50)):
        put(b, huehuetl(p, .62, .6), at, g)
    for at in (.21, .63, 1.15):
        put(b, rattle(.05), at, .35)
    put(b, conch(146.8, 2.0, .80), 1.22, .75)
    put(b, conch(73.4, 2.1, .86), 1.24, .55)
    write('round_start', room(b, 2.4, .34, 3000), .92, .3)

    b = np.zeros(int(SR * 3.0))
    put(b, huehuetl(56, .7, .4), 0, 1.0)
    for i, f in enumerate((146.8, 220.0, 293.7)):
        put(b, conch(f, 1.9 - i * .15, .92, .8, .12), .05 + i * .16, .50 - i * .06)
    put(b, shimmer([587.3, 880, 1174.7], 1.6, .09), .40, .16)
    for i in range(6):
        put(b, rattle(.04), .1 + i * .11, .25)
    write('round_clear', room(b, 2.2, .32, 5000), .85, .3)

    b = np.zeros(int(SR * 3.2))
    put(b, death_whistle(2.7, 820, 1480, 1), 0, .9)
    put(b, death_whistle(2.3, 640, 1180, 2), .22, .6)
    put(b, death_whistle(2.0, 980, 1720, 3), .40, .4)
    write('death_whistle', room(b, 2.8, .38, 5200), .85, .4)

    n = int(SR * 2.0)
    t = np.arange(n) / SR
    b = np.zeros(int(SR * 2.4))
    put(b, np.sin(phase(34 + 74 * np.exp(-t / .05))) * env(n, .001, .42), 0, 1.4)
    put(b, bp(noise(n), 60, 520) * env(n, .001, .16), 0, 1.3)
    put(b, bp(noise(n), 700, 5000) * env(n, .001, .05), 0, .6)
    for _ in range(26):
        put(b, bp(noise(1600), 400 + R.random() * 1800, 3500 + R.random() * 3500) * env(1600, .0006, .007), .06 + R.random() ** 1.6 * 1.1, .25 * R.random())
    write('slam', room(drive(b, 1.7), 1.9, .30, 2200), .95, .2)

    n = int(SR * 2.6)
    b = np.zeros(int(SR * 3.4))
    r = noise(n)
    k = np.linspace(0, 1, n)
    rise = bp(r, 300, 5500) * k ** 3 * .35 + np.sin(phase(110 + 330 * k ** 2)) * k ** 2 * .22
    put(b, rise * swell(n, 0, .03), 0)
    put(b, gong(55, 1.2), 0, .5)
    put(b, shimmer([293.7, 440, 587.3, 880, 1174.7, 1760], 1.9, .055), .55, .30)
    put(b, choir([146.8, 220, 293.7], 2.6, 2600, (640, 1180)), .35, .55)
    write('blessing_offer', room(b, 2.6, .36, 6500), .80, .3)

    b = np.zeros(int(SR * 2.4))
    put(b, huehuetl(52, .8, .3), 0, .95)
    put(b, shimmer([440, 660, 880, 1320], 1.7, .035), .015, .42)
    put(b, choir([110, 220, 330], 1.7, 2600, (640, 1180)), 0, .45)
    write('blessing_take', room(b, 2.0, .34, 6000), .88, .3)

    b = np.zeros(int(SR * 3.6))
    put(b, huehuetl(44, 1.1, .5), 0, 1.2)
    put(b, gong(58, 3.0), 0, .55)
    put(b, shimmer([293.7, 440, 587.3, 880, 1174.7, 1760, 2349], 2.2, .06), .03, .36)
    put(b, choir([73.4, 146.8, 220, 293.7, 440], 3.0, 3000, (680, 1220)), 0, .85)
    put(b, conch(146.8, 2.4, .85), .08, .55)
    write('blessing_legend', room(b, 3.0, .38, 6500), .92, .4)

    b = np.zeros(int(SR * 4.2))
    n = int(SR * 1.3)
    back = gong(49, 1.3)[::-1] * np.linspace(0, 1, n) ** 2
    put(b, back, 0, .7)
    put(b, gong(46, 2.8), 1.3, 1.0)
    put(b, huehuetl(40, 1.2, .3), 1.3, 1.0)
    put(b, choir([55, 58.3, 82.4], 2.7, 900, (420, 760)), 1.2, .8)
    write('omen', room(b, 3.0, .36, 2600), .90, .4)

    n = int(SR * .075)
    write('hit', bp(noise(n), 1800, 5200) * env(n, .0004, .007) + .6 * np.sin(2 * np.pi * 1450 * t_(.075)) * env(n, .0004, .012), .55, .004)
    n = int(SR * .30)
    t = t_(.30)
    write('crit', sum(g * np.sin(2 * np.pi * f * t) * env(n, .0004, d) for f, g, d in ((1960, 1, .06), (2937, .7, .05), (4186, .4, .03)))
          + .7 * hp(noise(n), 3500) * env(n, .0003, .006), .60, .01)
    b = np.zeros(int(SR * .36))
    put(b, huehuetl(84, .12, .8), 0, .9)
    put(b, slit(494, .05), .004, .55)
    write('kill', b, .62, .01)
    b = np.zeros(int(SR * 1.1))
    put(b, huehuetl(62, .35, .6), 0, 1.0)
    put(b, conch(293.7, .55, .84, .3), .01, .50)
    put(b, slit(587, .12), .01, .7)
    put(b, rattle(.05), .02, .4)
    write('streak', room(b, 1.2, .26, 5000), .80, .1)

    b = np.zeros(int(SR * 1.0))
    put(b, lp(huehuetl(46, .20, .12), 240), 0, 1.0)
    put(b, lp(huehuetl(40, .24, .08), 200), .24, .75)
    write('heartbeat', b, .92, .05)

    b = np.zeros(int(SR * 3.4))
    put(b, huehuetl(38, 1.2, .3), 0, 1.1)
    n = int(SR * 2.4)
    k = np.linspace(0, 1, n)
    put(b, lp(sum(((phase(f * 2 ** (-k * .9)) / (2 * np.pi)) % 1) * 2 - 1 for f in (146.8, 155.6, 220)), 900) * env(n, .02, .8), 0, .30)
    put(b, choir([73.4, 77.8], 2.4, 700, (400, 700)), .1, .7)
    write('downed', room(b, 2.4, .32, 2400), .90, .3)

    b = np.zeros(int(SR * 2.6))
    put(b, conch(146.8, 1.6, .75), 0, .5)
    put(b, shimmer([293.7, 440, 587.3, 880, 1174.7], 1.6, .08), .05, .35)
    put(b, choir([146.8, 220, 293.7], 2.0, 2800, (640, 1180)), .05, .6)
    put(b, huehuetl(60, .5, .4), .42, .9)
    write('revived', room(b, 2.0, .32, 6000), .85, .3)

    b = np.zeros(int(SR * 6.0))
    put(b, choir([49, 51.9, 73.4], 5.2, 520, (330, 560)), 0, 1.0)
    put(b, death_whistle(2.2, 520, 760, 5), 1.7, .10)
    n = int(SR * 5.2)
    put(b, lp(noise(n), 260) * swell(n, 2.2, 2.4), 0, .55)
    write('dread', room(b, 3.2, .60, 1500), .75, .6)

    b = np.zeros(int(SR * 3.0))
    n = int(SR * .30)
    k = np.linspace(0, 1, n)
    put(b, bp(noise(n), 500, 6000) * k ** 3 + np.sin(phase(90 + 900 * k ** 3)) * k ** 2 * .6, 0, .6)
    n = int(SR * 2.0)
    t = np.arange(n) / SR
    put(b, np.sin(phase(30 + 150 * np.exp(-t / .07))) * env(n, .001, .5), .30, 1.5)
    put(b, bp(noise(n), 150, 3800) * env(n, .001, .22), .30, .9)
    put(b, shimmer([440, 659, 932, 1397], 1.5, .02), .31, .35)
    write('nova', room(drive(b, 1.4), 2.6, .36, 5200), .95, .3)

    # The Griever: a ratchet, a breath through something wet, and metal on stone.
    def ratchet(d, rate0, rate1):
        out = np.zeros(int(SR * (d + .2)))
        at = 0.0
        while at < d:
            put(out, slit(900 + 500 * R.random(), .012) * .6 + bp(noise(int(SR * .55)), 2200, 7000) * env(int(SR * .55), .0003, .006), at, .5 + .5 * R.random())
            at += 1 / (rate0 + (rate1 - rate0) * at / d) * (.8 + .4 * R.random())
        return out

    def growl(d, f0, seed):
        n = int(SR * d)
        r = np.random.default_rng(seed)
        t = np.arange(n) / SR
        f = f0 * (1 + .25 * np.sin(np.pi * t / d)) * (1 + .06 * lp(r.standard_normal(n), 14) * 12)
        p = phase(f)
        x = np.sign(np.sin(p)) * .5 + ((p / np.pi) % 2 - 1) * .6
        x *= .6 + .4 * np.sin(2 * np.pi * 27 * t + 2 * np.sin(2 * np.pi * 3 * t))
        x = bp(x, 90, 700) + .7 * bp(x, 900, 1700) + .25 * bp(r.standard_normal(n), 500, 2500)
        return drive(x * swell(n, .08, d * .45), 1.6)

    b = np.zeros(int(SR * 2.4))
    put(b, ratchet(1.1, 9, 22), .1, .55)
    put(b, growl(1.5, 52, 3), .35, .75)
    write('griever_idle', room(b, 1.8, .34, 3200), .72, .2)
    b = np.zeros(int(SR * 3.0))
    put(b, growl(2.2, 66, 8), 0, 1.0)
    put(b, death_whistle(1.7, 700, 1240, 6), .12, .42)
    put(b, ratchet(1.7, 30, 12), .05, .40)
    put(b, huehuetl(42, .7, .2), 0, .6)
    write('griever_roar', room(b, 2.4, .38, 3600), .92, .3)
    b = np.zeros(int(SR * 1.8))
    put(b, growl(1.2, 74, 11) * np.linspace(1, .2, int(SR * 1.2)), 0, .9)
    put(b, ratchet(1.1, 26, 3), 0, .7)
    write('griever_death', room(b, 1.8, .34, 3200), .85, .2)
    n = int(SR * .5)
    t = t_(.5)
    ring = sum(g * np.sin(2 * np.pi * f * t) * env(n, .0004, d) for f, g, d in ((742, 1, .05), (1190, .8, .06), (2310, .6, .045), (3745, .4, .03)))
    write('griever_step', room(ring * .6 + .9 * bp(noise(n), 900, 5000) * env(n, .0004, .010), .9, .22, 3500), .50, .05)


# ---------------------------------------------------------------- music

BPM = 96
BEAT = 60 / BPM
BAR = BEAT * 4
BARS = 16
LENGTH = BAR * BARS
NOTE = lambda s: 440 * 2 ** ((s - 69) / 12)        # MIDI


def wrap(buf, n):
    """Folds a tail back over the start, so the loop has no seam."""
    out = buf[:n].copy()
    rest = buf[n:]
    while len(rest):
        m = min(n, len(rest))
        out[:m] += rest[:m]
        rest = rest[m:]
    return out


def stereo(tracks, wet, size, dark):
    """tracks: (mono buffer, pan -1..1, send). Returns a seamless stereo loop."""
    n = int(round(LENGTH * SR))
    L, Rr = np.zeros(n * 2), np.zeros(n * 2)
    sL, sR = np.zeros(n * 2), np.zeros(n * 2)
    for x, pan, send in tracks:
        gl, gr = np.cos((pan + 1) * np.pi / 4), np.sin((pan + 1) * np.pi / 4)
        L[:len(x)] += x * gl
        Rr[:len(x)] += x * gr
        sL[:len(x)] += x * gl * send
        sR[:len(x)] += x * gr * send
    room(np.zeros(8), size, 1, dark, 1)
    room(np.zeros(8), size, 1, dark, 2)
    wl = fftconvolve(sL, _IR[(size, dark, 1)]) * wet
    wr = fftconvolve(sR, _IR[(size, dark, 2)]) * wet
    m = max(len(L), len(wl))
    out = np.zeros((m, 2))
    out[:len(L), 0] += L
    out[:len(Rr), 1] += Rr
    out[:len(wl), 0] += wl
    out[:len(wr), 1] += wr
    return np.stack([wrap(out[:, 0], n), wrap(out[:, 1], n)], 1)


def blank():
    return np.zeros(int(round(LENGTH * SR)) + SR * 6)


def at(bar, step=0):
    return (bar + step / 16) * BAR


def music():
    # -- calm: a drone, a flute a long way off, a log being struck by somebody patient
    drone = blank()
    n = int(round(LENGTH * SR))
    t = np.arange(n) / SR
    base = np.zeros(n)
    # Whole numbers of cycles in the loop, so the drone meets itself.
    for f, g in ((36.71, 1.0), (73.42, .7), (110.0, .32), (146.8, .16)):
        c = round(f * LENGTH) / LENGTH
        d = (round(f * LENGTH) + 7) / LENGTH
        base += g * (np.sin(2 * np.pi * c * t) + .8 * np.sin(2 * np.pi * d * t + 1))
    base *= .72 + .28 * np.sin(2 * np.pi * t / LENGTH * 4)
    air = lp(noise(n), 420) * (.5 + .5 * np.sin(2 * np.pi * t / LENGTH * 3 + 1)) * .5
    x = min(n, SR)
    fade = np.linspace(0, 1, x)
    air[:x] = air[:x] * fade + air[-x:] * 0
    air[-x:] *= fade[::-1]
    drone[:n] += (base * .42 + air) * .42
    pipe, log_, shake, voice = blank(), blank(), blank(), blank()
    # D  F  G  A  C - with an E flat leaned on where it hurts
    line = [(0, 4, 74, 1.5), (0, 12, 77, .5), (1, 0, 75, 1.0), (1, 8, 74, 2.4),
            (4, 4, 69, 1.0), (4, 10, 72, .6), (5, 0, 74, 1.2), (5, 8, 72, .6), (5, 12, 69, 2.2),
            (8, 4, 81, 1.4), (8, 12, 79, .5), (9, 0, 77, 1.0), (9, 8, 75, .8), (9, 14, 74, 2.6),
            (12, 4, 77, .8), (12, 8, 75, .8), (12, 12, 74, .8), (13, 0, 69, 3.2)]
    for bar, st, m, beats in line:
        put(pipe, flute(NOTE(m), beats * BEAT + .25, .12, -.8 if beats > 1 else 0), at(bar, st), .34)
        put(pipe, flute(NOTE(m), beats * BEAT + .25, .14), at(bar, st + 3), .09)
    for bar in range(BARS):
        for st, p, g in ((0, 220, .5), (6, 294, .26), (10, 220, .30), (13, 294, .18)):
            if (bar + st) % 5 != 3:
                put(log_, slit(p, .13), at(bar, st), g * .42)
        for st in range(0, 16, 4):
            put(shake, rattle(.035), at(bar, st + (2 if st == 8 else 0)), .07 if st else .12)
    for bar, ch in ((2, (50, 57, 62)), (6, (50, 58, 63)), (10, (48, 55, 63)), (14, (50, 57, 62))):
        put(voice, choir([NOTE(k) for k in ch], BAR * 1.9, 1100, (430, 800)), at(bar), .34)
    calm = stereo([(drone, 0, .12), (pipe, -.25, .95), (log_, .35, .45), (shake, .55, .30), (voice, 0, .8)], .62, 3.4, 3800)

    # -- drums: the war band
    low, mid, log_, shake, shell = blank(), blank(), blank(), blank(), blank()
    A = {'low': (0, 6, 8, 14), 'mid': (4, 11, 12)}
    B = {'low': (0, 3, 8, 11), 'mid': (4, 6, 12, 14, 15)}
    for bar in range(BARS):
        pat = B if bar % 4 == 2 else A
        fill = bar % 4 == 3
        for st in pat['low']:
            if not (fill and st >= 8):
                put(low, huehuetl(50 if st in (0, 8) else 56, .46, .5), at(bar, st), 1.0 if st == 0 else .74)
        for st in pat['mid']:
            if not (fill and st >= 8):
                put(mid, huehuetl(92, .20, .85), at(bar, st), .50 if st % 4 == 0 else .34)
        if fill:
            for i, st in enumerate((8, 9, 10, 11, 12, 13, 14, 15)):
                put(mid, huehuetl(104 - i * 6, .22, .8), at(bar, st), .30 + i * .055)
            put(low, huehuetl(48, .5, .6), at(bar, 12), .8)
        for st in range(16):
            if (st * 5 + bar) % 8 in (0, 3, 5):
                put(log_, slit(330 if (st + bar) % 3 else 440, .07), at(bar, st), .26 if st % 4 else .36)
            put(shake, rattle(.022), at(bar, st), (.26 if st % 4 == 0 else .16 if st % 2 == 0 else .09))
    for bar, m, beats in ((0, 50, 3.5), (4, 50, 3.5), (8, 53, 3.5), (12, 51, 3.0), (14, 50, 6.0)):
        put(shell, conch(NOTE(m), beats * BEAT, .84), at(bar), .30)
        put(shell, conch(NOTE(m + 7), beats * BEAT * .9, .88), at(bar, 1), .14)
    drums = stereo([(low, 0, .16), (mid, -.35, .30), (log_, .45, .35), (shake, .20, .18), (shell, -.10, .75)], .50, 2.2, 3600)

    # -- fury: only ever heard on top of the drums
    war, horn, voice, pipe = blank(), blank(), blank(), blank()
    for bar in range(BARS):
        for st in (0, 2, 3, 6, 8, 10, 11, 14):
            put(war, huehuetl(40 if st in (0, 8) else 47, .50, .35), at(bar, st), .95 if st in (0, 8) else .50)
        root = (38, 38, 39, 38, 38, 41, 39, 37)[bar % 8]
        for st, g in ((0, .5), (3, .32), (6, .42), (8, .34), (11, .40), (14, .34)):
            put(horn, conch(NOTE(root), BEAT * .62, .93, 0, .3), at(bar, st), g * .74)
    prog = ((50, 57, 62, 65), (50, 57, 62, 65), (51, 58, 63, 67), (50, 57, 62, 65),
            (48, 55, 63, 67), (53, 60, 65, 69), (51, 58, 63, 67), (49, 57, 61, 64))
    for i, ch in enumerate(prog * 2):
        put(voice, choir([NOTE(k) for k in ch] + [NOTE(ch[0] - 12)], BAR * 1.12, 2300, (600, 1120)), at(i), .74)
    for bar, seed in ((7, 21), (15, 22)):
        put(pipe, death_whistle(BAR * .95, 700, 1350, seed), at(bar), .16)
    fury = stereo([(war, 0, .18), (horn, .18, .40), (voice, 0, .60), (pipe, -.3, .9)], .50, 2.8, 4200)

    for name, x, pk in (('music_calm', calm, .62), ('music_drums', drums, .80), ('music_fury', fury, .80)):
        # Most of a drum is under 120 Hz and most speakers are not: lift what
        # sits above it until the band is there on a laptop as well as a sub.
        if name != 'music_calm':
            up = np.stack([hp(np.tile(x[:, c], 2), 190)[len(x):] for c in (0, 1)], 1)
            air = np.stack([hp(np.tile(x[:, c], 2), 1400)[len(x):] for c in (0, 1)], 1)
            x = x * .62 + up * 1.5 + air * 1.7
        x = np.tanh(x / np.percentile(np.abs(x), 99.7) * .9)
        write(name, x, pk, 0, .34)


def cog(pitch, d=.05):
    """A tooth of some very big wheel dropping into place, a few walls away."""
    n = int(SR * .5)
    t = np.arange(n) / SR
    x = sum(g * np.sin(2 * np.pi * pitch * m * t) * env(n, .0005, d * k)
            for m, g, k in ((1, 1, 1.0), (1.61, .8, 1.3), (3.12, .55, .7), (5.05, .35, .4)))
    return x + .7 * bp(noise(n), 500, 3800) * env(n, .0004, .012)


def pluck(pitch, d=.75):
    """A thumbed tongue of iron over a gourd: the one warm thing in the Glade."""
    n = int(SR * d * 4)
    t = np.arange(n) / SR
    x = np.sin(2 * np.pi * pitch * t) * env(n, .002, d)
    x += .30 * np.sin(2 * np.pi * pitch * 2 * t + .4) * env(n, .001, d * .4)
    x += .14 * np.sin(2 * np.pi * pitch * 5.43 * t) * env(n, .0005, d * .07)
    return x + .10 * bp(noise(n), 1200, 5000) * env(n, .0004, .006)


def maze_music():
    """The Glade by day, the walls by night, and the last thing you hear."""
    global R
    R = np.random.default_rng(2009)
    n = int(round(LENGTH * SR))
    t = np.arange(n) / SR

    def hum(parts, beat):
        """A drone that meets itself at the loop, beating against its own shadow."""
        out = np.zeros(n)
        for f, g in parts:
            k = round(f * LENGTH)
            out += g * (np.sin(2 * np.pi * k / LENGTH * t) + .8 * np.sin(2 * np.pi * (k + beat) / LENGTH * t + 1))
        return out

    def wind(cut, turns, off=0.0):
        x = lp(noise(n), cut) * (.5 + .5 * np.sin(2 * np.pi * t / LENGTH * turns + off))
        k = SR * 2
        ramp = np.sin(np.linspace(0, np.pi / 2, k)) ** 2
        x[:k] *= ramp
        x[-k:] *= ramp[::-1]
        return x

    # -- day: four chords going nowhere, and somebody passing the time
    pad, iron, air = blank(), blank(), blank()
    chords = ((52, 59, 64, 67), (48, 55, 64, 67), (55, 59, 62, 67), (50, 57, 62, 66))
    for i in range(8):
        ch = chords[i % 4]
        put(pad, choir([NOTE(k) for k in ch], BAR * 2.5, 900, (380, 700)), at(i * 2), .30)
    picks = ((0, 0, 0), (0, 6, 2), (0, 10, 3), (1, 2, 1), (1, 8, 2))
    for i in range(8):
        ch = chords[i % 4]
        for bar, st, k in picks:
            if (i * 3 + st) % 7 != 4:
                put(iron, pluck(NOTE(ch[k] + 12)), at(i * 2 + bar, st) + R.random() * .012, .30 - .05 * (st % 4 != 0))
    for bar, st, m in ((3, 8, 83), (3, 12, 79), (7, 8, 78), (7, 11, 79), (7, 14, 74), (11, 8, 83), (11, 12, 86), (15, 6, 78), (15, 10, 76)):
        put(iron, pluck(NOTE(m), .9), at(bar, st), .20)
    air[:n] += wind(900, 3) * .30
    day = stereo([(pad, 0, .7), (iron, .22, .60), (air, -.2, .1)], .55, 2.6, 4200)

    # -- night: the walls themselves
    low, cogs, groan, bell, breath = blank(), blank(), blank(), blank(), blank()
    low[:n] += hum(((41.2, 1.0), (82.4, .55), (87.3, .16), (123.5, .20)), 9) * (.70 + .30 * np.sin(2 * np.pi * t / LENGTH * 2)) * .30
    for bar in range(BARS):
        for st, p, g in ((0, 212, .5), (3, 168, .22), (8, 236, .36), (11, 168, .20)):
            if (bar * 5 + st) % 7 not in (2, 5):
                put(cogs, cog(p), at(bar, st), g * .6)
        if bar % 4 == 3:
            for i in range(7):                          # a door, or something that sounds like one
                put(cogs, cog(150 - i * 5, .09), at(bar, 4) + i * .17, .30 + i * .05)
    for bar, ch in ((1, (40, 47, 53)), (5, (39, 46, 52)), (9, (40, 47, 53)), (13, (38, 45, 53))):
        put(groan, choir([NOTE(k) for k in ch], BAR * 2.4, 620, (260, 520)), at(bar), .62)
    for bar, p in ((0, 58), (6, 52), (10, 61)):
        put(bell, gong(p, 4.5), at(bar), .30)
    breath[:n] += wind(520, 5, 2) * .8
    night = stereo([(low, 0, .10), (cogs, .45, .85), (groan, -.15, .75), (bell, -.45, .95), (breath, .1, .2)], .70, 3.8, 3000)

    # -- chase: a heart, and what is behind it
    heart, legs, dread, horn = blank(), blank(), blank(), blank()
    for bar in range(BARS):
        for beat in range(4):
            put(heart, huehuetl(46, .30, .22), at(bar, beat * 4), .95)
            put(heart, huehuetl(52, .22, .16), at(bar, beat * 4 + 1.4), .60)
        for st in range(16):
            # Eight legs, never quite together.
            slip = R.random() * .014
            put(legs, cog((560, 610, 520, 690)[(st * 3 + bar) % 4], .028), at(bar, st) + slip,
                .40 if st % 4 == 0 else .16 + .10 * ((st * 5 + bar) % 3 == 0))
    for i in range(8):
        root = (52, 52, 53, 52, 52, 55, 53, 51)[i]
        put(dread, choir([NOTE(root), NOTE(root + 1), NOTE(root + 7), NOTE(root + 13)], BAR * 2.2, 2100, (640, 1180)), at(i * 2), .60)
        put(horn, conch(NOTE(root - 12), BAR * .9, .80, 0, .35), at(i * 2), .42)
        put(horn, conch(NOTE(root - 11), BAR * .5, .86, 0, .35), at(i * 2 + 1, 8), .30)
    chase = stereo([(heart, 0, .12), (legs, .30, .35), (dread, -.10, .60), (horn, -.25, .55)], .50, 2.4, 3800)

    for name, x, pk in (('maze_day', day, .50), ('maze_night', night, .66), ('maze_chase', chase, .80)):
        if name != 'maze_day':
            up = np.stack([hp(np.tile(x[:, c], 2), 170)[len(x):] for c in (0, 1)], 1)
            x = x * .70 + up * 1.4
        x = np.tanh(x / np.percentile(np.abs(x), 99.7) * .9)
        write(name, x, pk, 0, .34)


def manifest():
    """sounds.json: every event the mod registers, all of them its own."""
    ev = {}

    def add(name, files, sub=True, **kw):
        ev[name] = {**({'subtitle': 'subtitles.aztecabyss.' + name} if sub else {}),
                    'sounds': [{'name': 'aztecabyss:' + f, **kw} for f in files]}
    add('round_start', ['round_start'], attenuation_distance=48)
    add('round_clear', ['round_clear'], attenuation_distance=48)
    add('ambient_dread', ['dread'], attenuation_distance=48)
    add('heartbeat', ['heartbeat'])
    add('player_downed', ['downed'], attenuation_distance=48)
    add('player_revived', ['revived'], attenuation_distance=48)
    ev['ritual_progress'] = {'subtitle': 'subtitles.aztecabyss.ritual_progress',
                             'sounds': [{'name': 'minecraft:block.beacon.power_select', 'type': 'event'}]}
    add('ritual_complete', ['blessing_legend'], attenuation_distance=48)
    for n in ('death_whistle', 'slam', 'omen', 'nova'):
        add(n, [n], attenuation_distance=64)
    for n in ('blessing_offer', 'blessing_take', 'blessing_legend'):
        add(n, [n], attenuation_distance=32)
    for n in ('hit', 'crit', 'kill', 'streak'):
        add(n, [n], sub=False)
    for n in ('griever_idle', 'griever_roar', 'griever_death', 'griever_step'):
        add(n, [n], attenuation_distance=32 if n == 'griever_roar' else 20)
    for n in ('music_calm', 'music_drums', 'music_fury', 'maze_day', 'maze_night', 'maze_chase'):
        # Preloaded, so all three are decoded and can start on the same tick.
        add(n, [n], sub=False, preload=True)
    with open(os.path.join(OUT, '..', 'sounds.json'), 'w') as f:
        json.dump(ev, f, indent=2)
        f.write('\n')


if __name__ == '__main__':
    # Name one to make only that: python3 tools/art/sounds.py maze_music
    for part in sys.argv[1:] or ('one_shots', 'music', 'maze_music'):
        globals()[part]()
    manifest()
    for k, (d, rms, size) in DB.items():
        print('%-16s %6.2fs  rms %.3f  %5.0f KB' % (k, d, rms, size / 1024))

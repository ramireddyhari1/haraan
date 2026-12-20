"""Synthesised sound effects for the ActionBoard reel, timed to reel.html's clock.

    python sfx.py            -> sfx.wav next to this file
    python sfx.py --mux IN.mp4 OUT.mp4   -> also muxes sfx.wav into the video

Every sound is made here from sines and filtered noise, so there is nothing to license.
Times are seconds on the video's clock (scenes after 15.3s run 5.4s late, see renderFrame).
"""
import os, sys, wave, subprocess
import numpy as np

SR = 48000
DUR = 38.0
HERE = os.path.dirname(os.path.abspath(__file__))
rng = np.random.default_rng(7)


def t_(d):
    return np.arange(int(d * SR)) / SR


def band(x, lo, hi):
    """Brick-ish band-pass in the frequency domain with soft edges."""
    X = np.fft.rfft(x)
    f = np.fft.rfftfreq(len(x), 1 / SR)
    m = 1 / (1 + (lo / np.maximum(f, 1)) ** 4) / (1 + (f / hi) ** 4)
    return np.fft.irfft(X * m, len(x))


def norm(x):
    p = np.max(np.abs(x)) or 1
    return x / p


def env(n, a, d, curve=4.0):
    """Attack a, then exponential decay over the rest (fractions of n)."""
    t = np.linspace(0, 1, n)
    e = np.where(t < a, t / max(a, 1e-6), np.exp(-curve * (t - a) / max(d, 1e-6)))
    return e


# ---------------------------------------------------------------- sounds --
def pop(f0=900, d=.09):
    t = t_(d)
    f = f0 * (1 + 1.2 * np.exp(-t * 60))
    return np.sin(2 * np.pi * np.cumsum(f) / SR) * np.exp(-t * 45)


def tick(f0=2400, d=.035):
    t = t_(d)
    return (np.sin(2 * np.pi * f0 * t) * .7 + band(rng.standard_normal(len(t)), 2000, 8000) * .3) * np.exp(-t * 140)


def whoosh(d=.6, lo=300, hi=3000, peak=.55):
    n = int(d * SR)
    x = rng.standard_normal(n)
    a = band(x, lo, hi * .5)
    b = band(x, lo * 2, hi * 1.6)
    t = np.linspace(0, 1, n)
    shape = np.sin(np.pi * np.clip(t / peak, 0, 1) / 2) ** 2 * np.where(t > peak, np.exp(-(t - peak) * 6), 1)
    return norm(a * (1 - t) + b * t) * shape


def swish(d=.28):
    return whoosh(d, 800, 6000, .45) * .8


def thud(f0=70, d=.35):
    t = t_(d)
    f = f0 * (1 + 2 * np.exp(-t * 30))
    body = np.sin(2 * np.pi * np.cumsum(f) / SR) * np.exp(-t * 14)
    click = band(rng.standard_normal(len(t)), 1000, 5000) * np.exp(-t * 300) * .4
    return body + click


def bat(big=False):
    """Leather on willow: a sharp transient plus the bat's wooden ring."""
    d = .35
    t = t_(d)
    crack = band(rng.standard_normal(len(t)), 1500, 9000) * np.exp(-t * 180)
    ring = sum(np.sin(2 * np.pi * f * t + i) * np.exp(-t * k) * g
               for i, (f, k, g) in enumerate([(1180, 38, .6), (2350, 55, .35), (3420, 70, .2), (640, 30, .4)]))
    knock = np.sin(2 * np.pi * 220 * t) * np.exp(-t * 40) * .5
    out = crack * 1.2 + ring + knock
    return out * (1.25 if big else .9)


def crowd(d=2.2, swell=.35, level=1.0):
    n = int(d * SR)
    t = np.linspace(0, 1, n)
    x = band(rng.standard_normal(n), 250, 3500)
    # many voices = noise whose loudness flutters a little
    mod = 1 + .25 * band(rng.standard_normal(n), .5, 9)
    e = np.clip(t / swell, 0, 1) ** 1.5 * np.where(t > swell, np.exp(-(t - swell) * 2.2), 1)
    roar = band(rng.standard_normal(n), 120, 900) * .6
    return norm((x + roar) * mod) * e * level


def stumps():
    out = np.zeros(int(.5 * SR))
    for off, f in [(0, 1450), (.03, 980), (.07, 1720), (.12, 760), (.2, 1300)]:
        t = t_(.25)
        s = (np.sin(2 * np.pi * f * t) + .5 * np.sin(2 * np.pi * f * 2.3 * t)) * np.exp(-t * 32)
        s += band(rng.standard_normal(len(t)), 1500, 7000) * np.exp(-t * 250) * .6
        i = int(off * SR)
        out[i:i + len(s)] += s[:len(out) - i] * (1 - off * 2)
    return out


def beep(f=1250, d=.09):
    t = t_(d)
    e = np.minimum(1, t / .005) * np.exp(-t * 25)
    return np.sin(2 * np.pi * f * t) * e


def chime(base=880, d=1.6):
    t = t_(d)
    return sum(np.sin(2 * np.pi * base * r * t) * np.exp(-t * k) * g
               for r, k, g in [(1, 3, .6), (1.5, 4, .35), (2, 5, .3), (3, 7, .15)])


def riser(d=1.0):
    n = int(d * SR)
    t = np.linspace(0, 1, n)
    f = 200 + 1400 * t ** 2
    tone = np.sin(2 * np.pi * np.cumsum(f) / SR) * .25
    hiss = norm(band(rng.standard_normal(n), 2000, 10000)) * .6
    return (tone + hiss) * t ** 2.2


def boom(d=1.8):
    t = t_(d)
    sub = np.sin(2 * np.pi * np.cumsum(42 * (1 + np.exp(-t * 8))) / SR) * np.exp(-t * 2.4)
    hit = band(rng.standard_normal(len(t)), 60, 2500) * np.exp(-t * 9) * .6
    return sub + hit


# ------------------------------------------------------------- cue sheet --
cues = []          # (time, sound, gain, pan -1..1)
def at(t, s, g=1.0, pan=0.0):
    cues.append((t, s, g, pan))


def ease_in_out(k):
    return 4 * k ** 3 if k < .5 else 1 - (-2 * k + 2) ** 3 / 2


# 0-3 hook: one soft tick per line, a whoosh as the ball skims through
for tt in (.15, .7, 1.25, 1.45):
    at(tt, pop(700), .35)
at(1.6, whoosh(1.0, 400, 5000, .55), .5, 0)
# 3-5.5 logo
at(2.95, whoosh(.45, 300, 3000), .35)
at(3.05, thud(65), .7)
at(3.1, chime(660, 1.4), .22)
for i in range(11):
    at(3.45 + i * .045, tick(2600 + i * 60), .12, -0.5 + i * .1)
at(4.2, beep(1760, .12), .12)

# 5.5-11.5 match centre
at(5.45, whoosh(.55), .45)
at(5.8, swish(), .3)
at(6.3, bat(False), .45, -.1)          # 1 run
at(6.3, pop(1000), .2)
at(6.8, bat(True), .75, -.1)           # FOUR
at(6.8, crowd(2.0, .3, .45), 1.0)
for k in range(3):                     # card flash blinks
    at(6.8 + k * .17, tick(1800), .15)
at(8.0, swish(), .45, .25)             # umpire comes up
for k in range(2):
    at(8.75 + k * .46, swish(.2), .25, .3)   # the wave
at(9.4, bat(True), .9, -.1)            # SIX
at(9.4, crowd(2.6, .4, .8), 1.0)
at(10.6, swish(), .45, .25)
at(11.3, whoosh(.3, 2000, 8000), .2)
# 11.5-15.2 umpire calls
at(11.45, whoosh(.55), .45)
at(11.7, stumps(), .7)                 # OUT
at(11.9, swish(), .5)
at(12.2, thud(90, .3), .5)
at(12.2, beep(880, .2), .18)
at(12.95, pop(600), .3)                # WIDE
at(13.15, swish(.35), .55)
at(13.45, thud(90, .3), .4)
at(14.2, bat(True), .7)                # SIX
at(14.4, swish(), .5)
at(14.7, crowd(1.6, .25, .7), 1.0)

# 15.3-24.4 ball tracking + 3D replay (lt = t - 15.4)
T0 = 15.4
at(15.2, whoosh(1.0, 120, 2500, .4), .7)
at(15.25, boom(1.2), .35)
at(T0 + .5, beep(1400), .3)            # REC
at(T0 + .62, beep(1400), .2)
# slow-motion delivery: run-up air, then the release
at(T0 + 1.2, whoosh(2.3, 200, 4000, .6), .5)
# bounce where the path reaches its bounce index (see DEL in reel.html)
k = 0
while ease_in_out(k) < 90 / 130:
    k += .001
at(T0 + 1.3 + 2.2 * k, thud(110, .3), .8)
at(T0 + 1.3 + 2.2 * k, band(rng.standard_normal(int(.15 * SR)), 300, 2000) * np.exp(-t_(.15) * 30), .4)
for tt, f in ((1.8, 1500), (2.1, 1650), (2.9, 1800)):   # data cards land
    at(T0 + tt, beep(f, .07), .22, .3)
for i in range(18):                    # speed counter
    at(T0 + 2.0 + i * .07, tick(3000 + i * 40, .02), .07)
at(T0 + 3.5, stumps(), .9)
at(T0 + 3.6, beep(980, .12), .3)       # LBW chip
at(T0 + 3.75, beep(980, .12), .3)
at(T0 + 5.3, whoosh(2.6, 150, 2500, .5), .6, -.3)   # camera orbit
for r in range(2):
    at(T0 + 5.6 + r * 1.6, whoosh(.9, 600, 5000, .6), .25, .3)
at(T0 + 8.5, whoosh(.7, 200, 2500, .35), .55)        # wipe back to light

# 24.6 insights: each shot zips out
S = 24.6
at(S, whoosh(.5), .35)
for i in range(16):
    at(S + .8 + i * .1, pop(500 + i * 45, .07), .22, np.sin(i) * .6)
at(S + 2.2, chime(1046, .8), .12)
# 27.9 sports: a tick each time a name crosses the selection rails
S = 27.9
at(S, whoosh(.5), .35)
last = 0
for i in range(1, 400):
    tt = .4 + i / 400 * (3.1 - .6 - .4)
    pos = ease_in_out(i / 400) * 7
    if int(pos + .5) != last:
        last = int(pos + .5)
        at(S + tt, tick(2000, .04), .3)
        at(S + tt, pop(420, .06), .15)
# 30.9 rankings
S = 30.9
at(S, whoosh(.5), .35)
at(S + .3, chime(784, 1.6), .35)
at(S + .32, pop(500), .3)
for i in range(4):
    at(S + .8 + i * .14, swish(.22), .3, .4)
for i in range(25):
    at(S + 1.0 + i * .05, tick(3200, .02), .05)
# 33.7 end card
at(32.7, riser(1.1), .55)
at(33.75, boom(2.2), .95)
at(33.75, whoosh(.8, 100, 2000, .3), .5)
at(34.2, chime(523, 2.4), .35)
at(35.0, whoosh(.5, 1500, 9000, .4), .2)
at(35.65, chime(784, 2.2), .3)
at(35.65, pop(1200), .2)
at(36.95, pop(900), .25)


# ------------------------------------------------------------------ mix --
def mix():
    n = int(DUR * SR)
    L = np.zeros(n); R = np.zeros(n)
    for tt, s, g, pan in cues:
        i = int(tt * SR)
        s = s[:max(0, n - i)] * g
        gl, gr = np.cos((pan + 1) * np.pi / 4), np.sin((pan + 1) * np.pi / 4)
        L[i:i + len(s)] += s * gl * 1.41
        R[i:i + len(s)] += s * gr * 1.41
    # a short room so the synth sounds don't feel bone dry
    ir_t = t_(.7)
    ir = rng.standard_normal(len(ir_t)) * np.exp(-ir_t * 7)
    ir[0] = 0
    def verb(x):
        m = len(x) + len(ir)
        y = np.fft.irfft(np.fft.rfft(x, m) * np.fft.rfft(ir, m), m)[:len(x)]
        return y / np.max(np.abs(y)) * np.max(np.abs(x)) * .25
    L, R = L + verb(L), R + verb(R)
    peak = max(np.max(np.abs(L)), np.max(np.abs(R)))
    L, R = np.tanh(L / peak * 2.6) * .89, np.tanh(R / peak * 2.6) * .89
    fade = np.minimum(1, (n - np.arange(n)) / (SR * .6))
    return L * fade, R * fade


L, R = mix()
out = os.path.join(HERE, 'sfx.wav')
with wave.open(out, 'wb') as w:
    w.setnchannels(2); w.setsampwidth(2); w.setframerate(SR)
    w.writeframes((np.stack([L, R], 1) * 32767).astype('<i2').tobytes())
print('wrote', out)

if len(sys.argv) > 3 and sys.argv[1] == '--mux':
    import imageio_ffmpeg
    ff = imageio_ffmpeg.get_ffmpeg_exe()
    subprocess.run([ff, '-y', '-v', 'error', '-i', sys.argv[2], '-i', out, '-map', '0:v', '-map', '1:a',
                    '-c:v', 'copy', '-c:a', 'aac', '-b:a', '192k', '-shortest', '-movflags', '+faststart', sys.argv[3]], check=True)
    print('wrote', sys.argv[3])

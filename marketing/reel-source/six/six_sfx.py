"""Sound effects for six.html (Six Hitting Challenge intro), timed to its clock.

    python six_sfx.py IN.mp4 OUT.mp4   -> writes six-sfx.wav and muxes it into OUT.mp4

Every sound is synthesised here (sines + filtered noise), so nothing needs licensing.
Scene starts in six.html: A=0, B=2.3, C=4.6, D(VS)=6.9, E(end)=9.7, DURATION=13.
"""
import os, sys, wave, subprocess
import numpy as np

SR = 48000
DUR = 13.0
HERE = os.path.dirname(os.path.abspath(__file__))
rng = np.random.default_rng(11)
T_A, T_B, T_C, T_D = 2.3, 4.6, 6.9, 9.7


def t_(d): return np.arange(int(d * SR)) / SR


def band(x, lo, hi):
    X = np.fft.rfft(x); f = np.fft.rfftfreq(len(x), 1 / SR)
    m = 1 / (1 + (lo / np.maximum(f, 1)) ** 4) / (1 + (f / hi) ** 4)
    return np.fft.irfft(X * m, len(x))


def norm(x): return x / (np.max(np.abs(x)) or 1)


def noise(d): return rng.standard_normal(int(d * SR))


# ---------------------------------------------------------------- sounds --
def sub_boom(d=1.4, f0=55):
    t = t_(d); f = f0 * (1 + 2.5 * np.exp(-t * 18))
    return np.sin(2 * np.pi * np.cumsum(f) / SR) * np.exp(-t * 3.2) * np.minimum(1, t * 400)


def crack(d=.25):
    """Bat on ball: hard transient with a woody ring."""
    t = t_(d)
    click = band(noise(d), 1500, 9000) * np.exp(-t * 90)
    wood = sum(np.sin(2 * np.pi * f * t) * a for f, a in ((780, .6), (1290, .4), (2100, .25))) * np.exp(-t * 38)
    return norm(click * 1.2 + wood)


def impact(d=1.6, big=1.0):
    t = t_(d)
    body = band(noise(d), 60, 900) * np.exp(-t * 7)
    snap = band(noise(d), 2000, 10000) * np.exp(-t * 40)
    tail = band(noise(d), 200, 4000) * np.exp(-t * 2.2) * .25
    return norm(sub_boom(d) * 1.1 * big + body * .6 + snap * .5 + tail)


def whoosh(d=.5, lo=250, hi=5000, peak=.55, up=True):
    n = int(d * SR); t = np.linspace(0, 1, n)
    x = noise(d)
    # sweep the band so it moves past the ear
    lo_part, hi_part = band(x, lo, hi * .35), band(x, lo * 3, hi)
    mix = t if up else 1 - t
    y = lo_part * (1 - mix) + hi_part * mix
    shape = np.sin(np.pi * np.clip(t / peak, 0, 1) / 2) ** 2 * np.where(t > peak, np.exp(-(t - peak) * 9), 1)
    return norm(y * shape)


def pop(f0=1100, d=.12):
    t = t_(d); f = f0 * (1 + 1.4 * np.exp(-t * 70))
    return np.sin(2 * np.pi * np.cumsum(f) / SR) * np.exp(-t * 40)


def tick(f0=3000, d=.04):
    t = t_(d)
    return (np.sin(2 * np.pi * f0 * t) * .6 + band(noise(d), 2500, 9000) * .4) * np.exp(-t * 150)


def riser(d=1.4):
    t = t_(d); p = t / d
    f = 180 * 2 ** (p * 3)
    tone = np.sin(2 * np.pi * np.cumsum(f) / SR) + .5 * np.sin(2 * np.pi * np.cumsum(f * 1.5) / SR)
    hiss = band(noise(d), 1500, 12000) * p
    return norm((tone * .6 + hiss * .5) * p ** 2.2)


def zap(d=.35):
    """Electric sweep for the yellow seam drawing across."""
    t = t_(d); f = 600 + 2400 * (t / d)
    s = np.sign(np.sin(2 * np.pi * np.cumsum(f) / SR)) * .3 + band(noise(d), 3000, 12000) * .6
    return norm(s * np.sin(np.pi * t / d))


def heartbeat(d=.5):
    t = t_(d)
    k = lambda t0: np.sin(2 * np.pi * 50 * (t - t0)) * np.exp(-np.maximum(t - t0, 0) * 22) * (t >= t0)
    return norm(k(0) + .7 * k(.22))


def chime(d=1.6):
    t = t_(d)
    return norm(sum(np.sin(2 * np.pi * f * t) * a * np.exp(-t * dk) for f, a, dk in ((1318.5, .6, 2.5), (1975.5, .4, 3.5), (2637, .2, 5))))


def crowd(d):
    """Floodlit-nets ambience: soft band-limited rumble with a slow wobble."""
    t = t_(d)
    x = band(noise(d), 250, 2200) * (.7 + .3 * np.sin(2 * np.pi * .35 * t)) + band(noise(d), 40, 160) * .5
    return norm(x)


# ---------------------------------------------------------------- mix ----
L = np.zeros(int(DUR * SR)); R = np.zeros_like(L)


def put(sig, at, gain=1.0, pan=0.0):
    i = int(at * SR); j = min(len(L), i + len(sig)); s = sig[: j - i] * gain
    L[i:j] += s * np.sqrt((1 - pan) / 2) * 1.414; R[i:j] += s * np.sqrt((1 + pan) / 2) * 1.414


# bed: ambience across the whole intro, swelling into the VS
amb = crowd(DUR); tt = t_(DUR)
swell = .18 + .25 * np.exp(-((tt - (T_C + .7)) / 1.1) ** 2) + .1 * np.clip((tt - T_D) / 1.5, 0, 1)
fade = np.clip(tt / .6, 0, 1) * np.clip((DUR - tt) / .6, 0, 1)
put(amb * swell * fade, 0, .35)

# A — title
put(riser(.38), 0.0, .35)
put(crack(), .36, .9)
put(impact(1.8, 1.2), .37, 1.0)
put(whoosh(.35, up=True), .52, .45, -.6)    # HITTING from the left
put(whoosh(.35, up=True), .68, .45, .6)     # CHALLENGE from the right
for i in range(6):
    put(pop(1000 + i * 90), 1.15 + i * .09 + .06, .32, -.5 + i * .2)

# wipes into each player, then the land
for T, pan in ((T_A, 1), (T_B, -1)):
    put(whoosh(.5, peak=.45), T - .25, .7, -.5 * pan)
    put(impact(1.2, .7), T + .42, .55)
    put(tick(), T + .38, .35)            # name plate bar
    put(whoosh(.25, 1500, 9000), T + .45, .25, -.3)  # name wipe
    for k in range(3):                    # tension pulse under the player
        put(heartbeat(), T + 1.0 + k * .45, .35)

# into the split
put(whoosh(.55, peak=.45), T_C - .3, .7, .4)
put(riser(1.0), T_C - .45, .3)
put(whoosh(.45, up=False), T_C + .02, .5, -.8)   # top panel from the left
put(whoosh(.45, up=False), T_C + .06, .5, .8)    # bottom panel from the right
put(zap(.32), T_C + .3, .3, -.4)
put(crack(), T_C + .6, .8)
put(impact(2.2, 1.4), T_C + .62, 1.0)           # VS slam
put(tick(2400), T_C + .9, .3, .6)
put(tick(2400), T_C + 1.02, .3, -.6)

# E — 1 OVER
put(whoosh(.4, peak=.6), T_D - .3, .5)
put(impact(1.8, 1.0), T_D + .1, .85)
for i in range(6):
    put(pop(1000 + i * 90), T_D + .3 + i * .09 + .06, .32, -.5 + i * .2)
put(whoosh(.35, 400, 7000), T_D + .85, .35)      # WHO HITS MORE SIXES?
put(tick(), T_D + 1.4, .3)
put(chime(), T_D + 1.9, .4)                      # HARAAN sign-off

mix = np.stack([L, R], 1)
mix = np.tanh(mix / (np.max(np.abs(mix)) * .55)) * .89   # gentle glue, avoid clipping
end = np.clip((DUR - tt) / .35, 0, 1)[:, None]
mix *= end

wav = os.path.join(HERE, 'six-sfx.wav')
with wave.open(wav, 'wb') as w:
    w.setnchannels(2); w.setsampwidth(2); w.setframerate(SR)
    w.writeframes((mix * 32767).astype('<i2').tobytes())
print('wrote', wav)

if len(sys.argv) == 3:
    import imageio_ffmpeg
    ff = imageio_ffmpeg.get_ffmpeg_exe()
    subprocess.run([ff, '-y', '-v', 'error', '-i', sys.argv[1], '-i', wav, '-map', '0:v', '-map', '1:a',
                    '-c:v', 'copy', '-af', 'loudnorm=I=-14:TP=-1:LRA=11', '-c:a', 'aac', '-b:a', '256k', '-ar', '48000',
                    '-shortest', '-movflags', '+faststart', sys.argv[2]], check=True)
    print('wrote', sys.argv[2])

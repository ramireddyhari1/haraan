"""Upbeat sports-anthem score for the ActionBoard reel, synthesised (nothing to license).

    python music.py                       -> music.wav
    python music.py --final SILENT.mp4 OUT.mp4
        -> music.wav, then mixes voice.wav + sfx.wav over it into OUT.mp4 (music ducks
           under the voice and under each effect)

120 BPM in D major (I-V-vi-IV), bars of 2s on a grid that starts at 1.75s so the end
card's hit (33.75s) lands on a downbeat. Sections follow the reel:
  0-5.75      intro: filtered chords, claps building, riser
  5.75-15.75  match centre + umpire: the anthem (four on the floor, stabs, hook)
  15.75-24.75 ball tracking + replay: breakdown, lighter drums under the voice
  24.75-33.75 insights -> rankings: the anthem again, roll into the hit
  33.75-38    end card: big D major hit, hook once more, left to ring
"""
import os, sys, wave, subprocess
import numpy as np

SR = 48000
DUR = 38.0
N = int(DUR * SR)
HERE = os.path.dirname(os.path.abspath(__file__))
rng = np.random.default_rng(11)
GRID, BAR, BEAT = 1.75, 2.0, 0.5


def mtof(m):
    return 440 * 2 ** ((m - 69) / 12)


def lowpass(x, fc, q=0.0):
    X = np.fft.rfft(x)
    f = np.fft.rfftfreq(len(x), 1 / SR)
    return np.fft.irfft(X / (1 + (f / fc) ** 4), len(x))


def band(x, lo, hi):
    X = np.fft.rfft(x)
    f = np.fft.rfftfreq(len(x), 1 / SR)
    return np.fft.irfft(X / (1 + (lo / np.maximum(f, 1)) ** 4) / (1 + (f / hi) ** 4), len(x))


def saw(freq, d, harm_cap=7000, detune=0.0):
    t = np.arange(int(d * SR)) / SR
    out = np.zeros_like(t)
    k = 1
    while k * freq < harm_cap and k < 60:
        out += np.sin(2 * np.pi * k * freq * (1 + detune) * t) / k
        k += 1
    return out * .6


def adsr(n, a, d, s, r):
    e = np.ones(n) * s
    A, D, R = int(a * SR), int(d * SR), int(r * SR)
    A = min(A, n); e[:A] = np.linspace(0, 1, A)
    D = min(D, n - A); e[A:A + D] = np.linspace(1, s, D)
    if R > 0 and R < n:
        e[n - R:] *= np.linspace(1, 0, R)
    return e


L = np.zeros(N); R = np.zeros(N)


def put(t, x, g=1.0, pan=0.0):
    i = int(t * SR)
    if i >= N or i + len(x) <= 0:
        return
    x = x[:N - i] * g
    gl, gr = np.cos((pan + 1) * np.pi / 4) * 1.41, np.sin((pan + 1) * np.pi / 4) * 1.41
    L[i:i + len(x)] += x * gl
    R[i:i + len(x)] += x * gr


def bar_t(b):
    return GRID + b * BAR


# --------------------------------------------------------------- voices --
def pad(notes, d, bright=1800, g=1.0):
    out = np.zeros(int(d * SR))
    for m in notes:
        for dt in (-.006, 0, .007):
            out += saw(mtof(m), d, 5000, dt)
    out = lowpass(out, bright) / (len(notes) * 3) * 3
    return out * adsr(len(out), .5, .3, .85, .6) * g


def pad_st(t, notes, d, bright=1800, g=1.0):
    # left/right get differently detuned stacks: wide, like strings
    for pan, seed in ((-.7, 0), (.7, 1)):
        out = np.zeros(int(d * SR))
        for m in notes:
            for dt in ((-.008, .004) if seed else (-.003, .009)):
                out += saw(mtof(m), d, 5000, dt)
        out = lowpass(out, bright) / (len(notes) * 2) * 3
        put(t, out * adsr(len(out), .45, .3, .85, .6), g, pan)


def bass(m, d, g=1.0):
    t = np.arange(int(d * SR)) / SR
    f = mtof(m)
    x = np.sin(2 * np.pi * f * t) + .35 * lowpass(saw(f, d, 1500), 600)
    return x * np.exp(-t * 4) * np.minimum(1, t / .004) * g


def pluck(m, d=.35, g=1.0):
    t = np.arange(int(d * SR)) / SR
    f = mtof(m)
    x = sum(np.sin(2 * np.pi * f * k * t) * np.exp(-t * (8 + 6 * k)) / k for k in range(1, 7))
    return x * np.minimum(1, t / .002) * g


def kick(g=1.0, d=.45):
    t = np.arange(int(d * SR)) / SR
    f = 48 * (1 + 3.5 * np.exp(-t * 35))
    x = np.sin(2 * np.pi * np.cumsum(f) / SR) * np.exp(-t * 7)
    x += band(rng.standard_normal(len(t)), 2000, 7000) * np.exp(-t * 400) * .3
    return np.tanh(x * 1.6) * g


def clap(g=1.0):
    d = .3
    t = np.arange(int(d * SR)) / SR
    n = band(rng.standard_normal(len(t)), 900, 6000)
    e = sum(np.exp(-np.maximum(t - o, 0) * 60) * (t >= o) for o in (0, .012, .024)) * np.exp(-t * 12)
    tone = np.sin(2 * np.pi * 190 * t) * np.exp(-t * 30) * .4
    return (n * e + tone) * g


def hat(g=1.0, open_=False):
    d = .25 if open_ else .05
    t = np.arange(int(d * SR)) / SR
    return band(rng.standard_normal(len(t)), 7000, 16000) * np.exp(-t * (14 if open_ else 90)) * g


def braam(notes, d=3.0, g=1.0):
    t = np.arange(int(d * SR)) / SR
    out = np.zeros(len(t))
    for m in notes:
        for dt in (-.01, 0, .012):
            out += saw(mtof(m), d, 3000, dt)
    # filter swell: blend a dark and a bright copy
    dark, bright = lowpass(out, 250), lowpass(out, 1600)
    sw = np.clip(t / .35, 0, 1) * np.exp(-np.maximum(t - .35, 0) * 1.3)
    x = dark * (1 - sw) + bright * sw
    return np.tanh(x / (len(notes) * 2) * 2.2) * np.exp(-t * .9) * np.minimum(1, t / .03) * g


def crash(g=1.0, d=2.5):
    t = np.arange(int(d * SR)) / SR
    return band(rng.standard_normal(len(t)), 3000, 15000) * np.exp(-t * 1.6) * np.minimum(1, t / .002) * g


def riser(d, g=1.0):
    t = np.arange(int(d * SR)) / SR
    k = t / d
    x = band(rng.standard_normal(len(t)), 1500, 12000) * k ** 2.5
    x += np.sin(2 * np.pi * np.cumsum(110 + 700 * k ** 2) / SR) * k ** 2 * .3
    return x * g


# --------------------------------------------------------------- chords --
# Upbeat sports anthem in D major: I-V-vi-IV, the stadium progression.
PROG = [  # (bass root, chord notes, hook notes)
    (38, [50, 54, 57, 62], [74, 76, 78, 81]),       # D
    (45, [49, 52, 57, 61], [73, 76, 78, 81]),       # A
    (47, [50, 54, 59, 62], [74, 78, 79, 83]),       # Bm
    (43, [50, 55, 59, 62], [74, 76, 79, 83]),       # G
]
# The hook: one bar of 16ths, an index into the chord's hook notes (None = rest)
HOOK = [0, None, 1, 2, None, 2, 3, None, 2, None, 1, None, 0, 1, None, None]


def stab(t, notes, g):
    """Short bright chord on the offbeat, pumping like the kick ducks it."""
    for pan, dts in ((-.6, (-.006, .004)), (.6, (-.002, .008))):
        out = np.zeros(int(.22 * SR))
        for m in notes:
            for dt in dts:
                out += saw(mtof(m), .22, 6000, dt)
        out = lowpass(out, 3200) / (len(notes) * 2) * 3
        tt = np.arange(len(out)) / SR
        put(t, out * np.minimum(1, tt / .01) * np.exp(-tt * 9), g, pan)


def lead(m, d, g):
    """A bright square-ish lead with a little vibrato."""
    t = np.arange(int(d * SR)) / SR
    f = mtof(m) * (1 + .004 * np.sin(2 * np.pi * 5.5 * t) * np.clip(t / .15, 0, 1))
    ph = 2 * np.pi * np.cumsum(f) / SR
    x = sum(np.sin(k * ph) / k for k in (1, 3, 5, 7, 9))
    return lowpass(x, 4500) * adsr(len(t), .01, .08, .7, .05) * g


def anthem_bar(b, chord, level=1.0, hook=True, full=True):
    t0 = bar_t(b)
    root, cn, hn = chord
    pad_st(t0, cn, BAR + .4, 1400 + 1400 * level, .18 * level)
    for beat in range(4):                                 # four on the floor
        put(t0 + beat * BEAT, kick(), .8 * level)
        put(t0 + beat * BEAT, bass(root, .2), .5 * level)                 # root on the beat
        put(t0 + beat * BEAT + .25, bass(root + 12, .2), .42 * level)     # octave on the off
        stab(t0 + beat * BEAT + .25, [n + 12 for n in cn[1:]], .16 * level)
        if beat in (1, 3):
            put(t0 + beat * BEAT, clap(), .5 * level, -.05)
            put(t0 + beat * BEAT + .015, clap(.8), .3 * level, .1)
        put(t0 + beat * BEAT + .25, hat(open_=True), .14 * level, .3)
    if full:
        for i in range(16):
            put(t0 + i * .125, hat(), (.1 if i % 2 else .06) * level, -.35)
            put(t0 + i * .125, pluck(cn[[0, 2, 1, 3][i % 4]] + 12, .25), .1 * level, (-.5, .5)[i % 2])
    if hook:
        for i, k in enumerate(HOOK):
            if k is not None:
                put(t0 + i * .125, lead(hn[k], .2, 1.0), .1 * level, .1)
    # a stomp-stomp on the bar's last beat for the stadium feel
    put(t0 + 1.5, kick(.7, .3), .35 * level)
    put(t0 + 1.625, kick(.7, .3), .35 * level)


def breakdown_bar(b, chord, pulse=1.0):
    """Ball tracking: drums thin out under the voice, chords open and airy, pulse kept."""
    t0 = bar_t(b)
    root, cn, hn = chord
    pad_st(t0, cn, BAR + .6, 1100, .3)
    put(t0, bass(root - 12, 1.4), .45)
    for beat in range(4):
        put(t0 + beat * BEAT, kick(.8, .35), .45 * pulse)
        put(t0 + beat * BEAT + .25, hat(), .07, .4)
    for i in range(8):
        put(t0 + i * .25, pluck(cn[[0, 1, 2, 3, 2, 1, 2, 3][i]] + 12, .4), .09, (-.5, .5)[i % 2])


# ----------------------------------------------------------- arrangement --
# Intro (0-5.75): filtered chords + claps building, a riser into the drop
for b in (-1, 0, 1):
    t0 = bar_t(b)
    pad_st(max(0, t0), PROG[(b + 1) % 4][1], BAR + .4, 700 + 400 * (b + 1), .2)
    for beat in range(4):
        tt = t0 + beat * BEAT
        if tt >= 0:
            put(tt, kick(.6, .3), .25 + .15 * (b + 1))
            if beat in (1, 3) and b >= 0:
                put(tt, clap(), .25 + .1 * b)
for i in range(16):                                        # clap build in the last bar
    put(bar_t(1) + i * .125, clap(.7), .08 + .3 * i / 16)
put(bar_t(2) - 1.8, riser(1.8), .3)
put(bar_t(2), crash(), .32)

# Match centre + umpire (5.75-15.75): the anthem
for i, b in enumerate(range(2, 7)):
    anthem_bar(b, PROG[i % 4], level=.9 if b == 2 else 1.0)

# Ball tracking + replay (15.75-24.75): breakdown, still bright, building back
put(15.25, crash(.7), .25)
for i, b in enumerate(range(7, 11)):
    breakdown_bar(b, PROG[i % 4], pulse=.5 + .15 * i)
for i in range(16):
    put(bar_t(10) + i * .125, clap(.7), .06 + .3 * i / 16)
put(bar_t(11) - 1.4, riser(1.4), .35)

# Insights -> rankings (24.75-33.75): the anthem again, then a roll into the hit
put(bar_t(11), crash(), .35)
for i, b in enumerate(range(11, 15)):
    anthem_bar(b, PROG[i % 4], level=1.0)
anthem_bar(15, PROG[3], level=1.0, hook=False)
for i in range(32):
    put(bar_t(15) + i * (BAR / 32), clap(), .08 + .3 * i / 32, .05)
put(bar_t(15), riser(BAR), .4)

# End card: a big D major hit, the hook once more over it, left to ring
HIT = bar_t(16)
put(HIT, kick(1.0, .8), 1.0)
put(HIT, crash(1.0, 3.5), .5)
pad_st(HIT, [50, 54, 57, 62, 66, 69], 4.25, 2600, .4)
put(HIT, bass(38, 2.5), .7)
for i, m in enumerate([74, 78, 81, 86]):
    put(HIT + .25 + i * .25, lead(m, .5 if i < 3 else 1.6, 1.0), .12)


# -------------------------------------------------------------- master --
def master():
    global L, R
    ir_t = np.arange(int(2.2 * SR)) / SR
    irL = rng.standard_normal(len(ir_t)) * np.exp(-ir_t * 2.6); irL[:int(.02 * SR)] = 0
    irR = rng.standard_normal(len(ir_t)) * np.exp(-ir_t * 2.6); irR[:int(.025 * SR)] = 0
    def verb(x, ir):
        m = len(x) + len(ir)
        y = np.fft.irfft(np.fft.rfft(x, m) * np.fft.rfft(ir, m), m)[:len(x)]
        return y / (np.max(np.abs(y)) or 1)
    pk = max(np.max(np.abs(L)), np.max(np.abs(R)))
    wl, wr = verb(L, irL) * pk * .35, verb(R, irR) * pk * .35
    L2, R2 = L + wl, R + wr
    pk = max(np.max(np.abs(L2)), np.max(np.abs(R2)))
    L2, R2 = np.tanh(L2 / pk * 2.0) * .9, np.tanh(R2 / pk * 2.0) * .9
    fade = np.minimum(1, (N - np.arange(N)) / (SR * 1.2)) * np.minimum(1, np.arange(N) / (SR * .05))
    return L2 * fade, R2 * fade


Lm, Rm = master()
out = os.path.join(HERE, 'music.wav')
with wave.open(out, 'wb') as w:
    w.setnchannels(2); w.setsampwidth(2); w.setframerate(SR)
    w.writeframes((np.stack([Lm, Rm], 1) * 32767).astype('<i2').tobytes())
print('wrote', out)

if len(sys.argv) > 3 and sys.argv[1] == '--final':
    import imageio_ffmpeg
    ff = imageio_ffmpeg.get_ffmpeg_exe()
    sfx = os.path.join(HERE, 'sfx.wav')
    # Music sits under the effects and ducks a little whenever one hits.
    voice = os.path.join(HERE, 'voice.wav')
    # Voice on top; music ducks under the voice and the effects; effects sit a touch lower.
    graph = ('[1:a]volume=0.3[m];'
             '[2:a]volume=0.75,asplit=2[s1][s2];'
             '[3:a]pan=stereo|c0=c0|c1=c0,highpass=f=90,acompressor=threshold=0.12:ratio=3:attack=5:release=120,'
             'volume=1.15,asplit=2[v1][v2];'
             '[s1][v1]amix=inputs=2:normalize=0[key];'
             '[m][key]sidechaincompress=threshold=0.03:ratio=6:attack=15:release=350[md];'
             '[md][s2][v2]amix=inputs=3:normalize=0,loudnorm=I=-14:TP=-1.5:LRA=11,aresample=48000[a]')
    subprocess.run([ff, '-y', '-v', 'error', '-i', sys.argv[2], '-i', out, '-i', sfx, '-i', voice,
                    '-filter_complex', graph, '-map', '0:v', '-map', '[a]',
                    '-c:v', 'copy', '-c:a', 'aac', '-b:a', '192k', '-shortest', '-movflags', '+faststart', sys.argv[3]], check=True)
    print('wrote', sys.argv[3])

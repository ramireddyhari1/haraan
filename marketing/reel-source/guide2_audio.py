"""Soundtrack for ActionBoard Guide 02: a quiet music bed ducked under the voice, plus a soft
click on every tap the video shows.

    python guide2_audio.py   (after guide2_voice.py and `node guide_render.js --taps`)
    -> guide2-mix.wav (48 kHz stereo); loudness is set to -14 LUFS when muxing.

The bed is synthesised here (no samples): an electric-piano voicing of D - Bm - G - A at
92 bpm, a round sub bass and a light shaker. Tutorials are listened to for the words, so
the bed sits low and dips further whenever the voice speaks.
"""
import json, os, wave
import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
SR = 48000


def read_wav(path):
    with wave.open(path) as w:
        x = np.frombuffer(w.readframes(w.getnframes()), '<i2').astype(np.float64) / 32768
    return x


voice = read_wav(os.path.join(HERE, 'guide2-voice.wav'))
N = len(voice)
taps = json.load(open(os.path.join(HERE, 'guide2_taps.json')))
rng = np.random.default_rng(7)

# ------------------------------------------------------------------ music --
BPM = 92
beat = 60 / BPM
bar = beat * 4
midi = lambda m: 440 * 2 ** ((m - 69) / 12)
# D major: D - Bm - G - A, voiced close around middle C
CHORDS = [[62, 66, 69, 74], [59, 62, 66, 71], [55, 62, 67, 71], [57, 61, 64, 69]]
ROOTS = [38, 35, 43, 45]

L = np.zeros(N); Rch = np.zeros(N)


def epiano(f, dur, vel):
    n = int(dur * SR); t = np.arange(n) / SR
    env = np.exp(-t * 2.2) * (1 - np.exp(-t * 300))
    tone = np.sin(2 * np.pi * f * t) + .28 * np.sin(2 * np.pi * 2 * f * t) * np.exp(-t * 5) + .08 * np.sin(2 * np.pi * 3 * f * t) * np.exp(-t * 9)
    return tone * env * vel


def add(buf, start, x):
    i = int(start * SR)
    if i >= N: return
    x = x[:N - i]; buf[i:i + len(x)] += x


t0 = 0.0
k = 0
while t0 < N / SR:
    ch, root = CHORDS[k % 4], ROOTS[k % 4]
    # chord on beat 1, a softer re-strike on the "and" of 3, arpeggio pluck on 2 and 4
    for j, m in enumerate(ch):
        pan = .35 + .1 * j
        x = epiano(midi(m), bar * .9, .11)
        add(L, t0 + j * .012, x * (1 - pan)); add(Rch, t0 + j * .012, x * pan)
        y = epiano(midi(m), bar * .4, .05)
        add(L, t0 + beat * 2.5, y * (1 - pan)); add(Rch, t0 + beat * 2.5, y * pan)
    for b, m in ((1, ch[2] + 12), (3, ch[3] + 12)):
        x = epiano(midi(m), beat * 1.5, .035)
        add(L, t0 + b * beat, x * .3); add(Rch, t0 + b * beat, x * .7)
    # sub bass
    n = int(bar * SR); t = np.arange(n) / SR
    bass = np.sin(2 * np.pi * midi(root) * t) * (1 - np.exp(-t * 60)) * np.exp(-t * .9) * .16
    add(L, t0, bass); add(Rch, t0, bass)
    # shaker on 8ths, quiet
    for e in range(8):
        n = int(.06 * SR); nz = rng.standard_normal(n); nz = np.diff(nz, prepend=0)  # brighten
        sh = nz * np.exp(-np.arange(n) / SR * 70) * (.012 if e % 2 else .02)
        add(L, t0 + e * beat / 2, sh * .6); add(Rch, t0 + e * beat / 2, sh)
    t0 += bar; k += 1

music = np.stack([L, Rch], 1)
# fade in, and out at the end
tt = np.arange(N) / SR
music *= np.clip(tt / 2.5, 0, 1)[:, None] * np.clip((N / SR - tt) / 3.0, 0, 1)[:, None]

# duck under the voice: envelope of the voice, smoothed, pulls the bed down ~9 dB
win = int(.05 * SR)
env = np.sqrt(np.convolve(voice ** 2, np.ones(win) / win, 'same'))
env = (env > .02).astype(float)
# attack 80 ms, release 450 ms
duck = np.zeros(N); v = 0.0
a, r = np.exp(-1 / (.08 * SR)), np.exp(-1 / (.45 * SR))
for i in range(0, N, 48):      # control rate 1 kHz
    target = env[i]
    c = a if target > v else r
    v = target + (v - target) * c ** 48
    duck[i:i + 48] = v
gain = 1 - .65 * duck
music *= gain[:, None]

# ------------------------------------------------------------------- taps --
sfx = np.zeros(N)
for tp in taps:
    n = int(.04 * SR); t = np.arange(n) / SR
    click = (np.sin(2 * np.pi * 1900 * t) * .5 + rng.standard_normal(n) * .25) * np.exp(-t * 160)
    add(sfx, tp, click * .09)

mix = music * .55 + np.stack([voice, voice], 1) * .95 + np.stack([sfx, sfx], 1)
mix /= max(1e-9, np.max(np.abs(mix))) / .89
with wave.open(os.path.join(HERE, 'guide2-mix.wav'), 'wb') as w:
    w.setnchannels(2); w.setsampwidth(2); w.setframerate(SR)
    w.writeframes((mix * 32767).astype('<i2').tobytes())
print('wrote guide2-mix.wav', round(N / SR, 2), 's')

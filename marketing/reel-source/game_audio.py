"""Sound for THE GAME IS YOURS (game.html, 30s): score and effects, no voice.

    python game_audio.py SILENT.mp4 OUT.mp4

Reuses the synths in music.py and sfx.py. Times are seconds on the film's clock and
follow game.html: silence 0-4, preparation 4-8, impact 8-13 (contact 9.55, frozen to
10.35), every game 13-18, the app 18-24, the brand 24-30. The groove is 120 BPM from 13.0.
"""
import os, sys, wave, subprocess
import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
DUR = 30.0
SR = 48000


def section(path, start, end):
    src = open(os.path.join(HERE, path), encoding='utf-8').read()
    a = src.index(start) if start else 0
    return src[a:src.index(end, a)]


M = {'__file__': os.path.join(HERE, 'music.py')}
exec(section('music.py', None, '# --------------------------------------------------------------- chords --').replace('DUR = 38.0', f'DUR = {DUR}'), M)
exec(section('music.py', '# --------------------------------------------------------------- chords --',
             '# ----------------------------------------------------------- arrangement --'), M)
exec(section('music.py', '# -------------------------------------------------------------- master --', 'Lm, Rm = master()'), M)
FX = {'__file__': os.path.join(HERE, 'sfx.py')}
exec(section('sfx.py', None, '# ------------------------------------------------------------- cue sheet --').replace('DUR = 38.0', f'DUR = {DUR}'), FX)

put, P = M['put'], M['PROG']
kick, clap, hat, pad_st, bass, braam, crash, mriser, stab, lead = (M[k] for k in
    'kick clap hat pad_st bass braam crash riser stab lead'.split())
HIT, FREEZE_END = 9.55, 10.35

# ----------------------------------------------------------------- music --
# 01: a low minor drone under the dark ground, opening up as the lights strike
pad_st(0.0, [38, 45, 50, 53], 4.2, 500, .16)
pad_st(2.0, [38, 45, 50, 57], 2.2, 900, .12)
# 02: the heartbeat is the beat; a held chord tightens toward the walk-out
pad_st(4.0, [38, 45, 50, 53], 4.0, 700, .12)
put(6.8, mriser(1.2), .28)
# 03: the drums come in for the shot, then everything stops dead on contact
for i in range(3):
    put(8.0 + i * .5, kick(.8, .35), .45)
put(8.0, braam([38, 45, 50], 1.6), .4)
put(8.0, crash(.6, 1.5), .2)
put(HIT, kick(1.0, .7), 1.0)
put(HIT, braam([38, 45, 50, 57], 1.0), .5)
# 04: the groove, I-V-vi-IV, 120 BPM
GROOVE = 13.0
for b in range(5):                        # 13 -> 23, bars of 2s
    t0 = GROOVE + b * 2
    root, cn, _ = P[b % 4]
    pad_st(t0, cn, 2.3, 1600 + 300 * b, .14)
    put(t0, bass(root, 1.9), .5)
    for beat in range(4):
        put(t0 + beat * .5, kick(.9, .35), .5)
        if beat % 2: put(t0 + beat * .5, clap(), .22, .1)
    for e in range(8):
        put(t0 + e * .25, hat(.7, e % 2 == 1), .07 + .03 * (e % 2), -.2 + .4 * (e % 2))
    if b >= 3:                             # the app: bright offbeat stabs, the digital pulse
        for beat in range(4):
            stab(t0 + beat * .5 + .25, [n + 12 for n in cn], .1)
put(GROOVE, crash(), .3)
put(16.6, crash(.8, 1.8), .25)
# into the brand: a riser across the last app beats, everything lands at 24.0
put(22.6, mriser(1.4), .32)
for i in range(16):
    put(23.0 + i * .0625, clap(.7), .05 + .2 * i / 16)
put(24.0, kick(1.0, .8), .9)
put(24.0, crash(1.0, 3.0), .4)
put(24.0, braam([38, 45, 50, 57], 2.4), .45)
# the sting: four rising notes on the title, then the chord held under the end card
for i, m in enumerate([74, 78, 81, 86]):
    put(25.85 + i * .18, lead(m, .45 if i < 3 else 1.8, 1.0), .13)
pad_st(25.8, [50, 54, 57, 62, 66, 69], 4.2, 2400, .3)
put(25.8, bass(38, 3.5), .55)
Lm, Rm = M['master']()
# the freeze is real silence in the score: cut the music out between contact and release
n = int(DUR * SR)
fz = np.ones(n)
a, b = int((HIT + .06) * SR), int(FREEZE_END * SR)
fz[a:b] = 0
ramp = int(.02 * SR); fz[a - ramp:a] = np.linspace(1, 0, ramp); fz[b:b + int(.15 * SR)] = np.linspace(0, 1, int(.15 * SR))
fz[int(10.35 * SR):int(11.0 * SR)] *= .25        # held low while the ball comes at us
Lm, Rm = Lm * fz, Rm * fz

# --------------------------------------------------------------- effects --
cues = []
def at(t, s, g=1.0, pan=0.0): cues.append((t, s, g, pan))
whoosh, swish, pop, tick, thud, bat, crowd, beep, chime, riser, boom = (FX[k] for k in
    'whoosh swish pop tick thud bat crowd beep chime riser boom'.split())
band, rng = FX['band'], FX['rng']


def room(d, lo=60, hi=500):
    """Stadium air: a low, slowly breathing wash."""
    m = int(d * SR)
    x = band(rng.standard_normal(m), lo, hi)
    x = x / np.max(np.abs(x))
    tt = np.linspace(0, 1, m)
    return x * (.7 + .3 * np.sin(tt * 6.28 * d / 3)) * np.minimum(1, tt * 4) * np.minimum(1, (1 - tt) * 6)


def clunk():
    """A floodlight bank striking: a heavy relay, then the lamps' hum."""
    h = np.arange(int(1.2 * SR)) / SR
    hum = (np.sin(2 * np.pi * 100 * h) * .5 + np.sin(2 * np.pi * 200 * h) * .25) * np.minimum(1, h * 8) * np.exp(-h * 2.2)
    out = hum * .35
    k = thud(48, .5); out[:len(k)] += k
    c = tick(1800, .03); out[:len(c)] += c * .6
    return out


def heartbeat():
    out = np.zeros(int(.6 * SR))
    for off, g in ((0, 1.0), (.17, .7)):
        s = thud(46, .3); i = int(off * SR); out[i:i + len(s)] += s * g
    return out


def step():
    s = thud(110, .12) * .6
    s[:int(.04 * SR)] += band(rng.standard_normal(int(.04 * SR)), 300, 3000) * .4
    return s


# 01 the silence
at(0.0, room(4.2), .5)
at(0.0, boom(3.5), .35)
for i, t0 in enumerate((.45, .95, 1.45, 1.95)):
    at(t0, clunk(), .9 if i < 3 else 1.0, (-.6, -.2, .2, .6)[i])
at(1.95, crowd(2.0, .6, .5), .25)
# 02 the preparation: the heart quickens under three cuts and the walk-out
for t0 in (4.0, 4.72, 5.4, 6.02, 6.6, 7.12, 7.6):
    at(t0, heartbeat(), .85)
at(4.15, whoosh(.7, 1500, 7000, .7), .25, -.3)           # laces pulled
at(4.55, swish(.2), .2, .3)
for t0 in (5.4, 5.62):                                     # gloves close on the grip
    at(t0, thud(150, .15), .45); at(t0, band(rng.standard_normal(int(.12 * SR)), 400, 2500) * np.exp(-np.arange(int(.12 * SR)) / SR * 30), .3)
for k in range(5):                                         # studs on the tunnel floor
    at(6.62 + k * .25, step(), .45 - k * .05, (-.2, .2)[k % 2])
at(6.6, room(1.5, 200, 2000), .3)
# 03 the impact
at(7.9, whoosh(.5, 150, 2500, .8), .45)                    # cut in
at(8.35, whoosh(.6, 300, 3000, .6), .35, -.3)              # backlift
at(8.95, whoosh(.6, 600, 6000, .85), .4, .6)               # ball in from the right
at(HIT, bat(True), 1.2); at(HIT, boom(2.2), .9); at(HIT, thud(55, .6), .8)
at(HIT + .02, chime(2093, 1.2), .12)                       # the hanging ring in the freeze
at(FREEZE_END - .05, whoosh(.7, 200, 8000, .9), .7)        # the ball comes at the lens
for t0 in (11.0, 11.45, 11.9):                              # FEEL / EVERY / MOMENT.
    at(t0, thud(60, .45), .8); at(t0, kick(1.0, .4), .5); at(t0, tick(3000, .02), .2)
at(12.6, riser(.45), .3)
# 04 every game
at(12.95, whoosh(.4, 300, 5000, .6), .45)
at(13.42, thud(95, .2), .7); at(13.42, tick(900, .04), .4)          # boot through the ball
for t0, pan in ((14.18, .5), (15.38, -.5), (16.55, .3)):
    at(t0, whoosh(.32, 600, 7000, .7), .45, pan)                     # blue wipes / cuts
at(14.65, bat(False) * .5 + np.pad(swish(.2), (0, int(.35 * SR) - int(.2 * SR))), .55)   # the smash
at(15.8, pop(520, .12), .6); at(15.8, tick(1400, .03), .4)          # paddle on ball
for i in range(4):
    at(16.6 + i * .07, swish(.25), .25, (-.6, -.2, .2, .6)[i])
at(16.95, thud(60, .45), .7); at(17.2, thud(60, .45), .7)           # ENDLESS / GAMES.
# 05 the app
at(17.9, whoosh(1.0, 120, 2500, .7), .5)                            # the phone rises
for t0, taps in ((18.3, [2.25 / 1.25]), (20.1, [1.55 / 1.2, 2.85 / 1.2]), (22.6, [.15])):
    at(t0 - .08, whoosh(.45, 300, 4000, .5), .25)
    for tt in taps:
        at(t0 + tt, tick(2200, .03), .35); at(t0 + tt, thud(140, .12), .3)
for t0 in (18.25, 20.05, 22.55):
    at(t0, beep(1250, .07), .1)
at(20.1 + .85 / 1.2, swish(.25), .25, .3)                           # someone takes 8:00
at(20.1 + 1.62 / 1.2, pop(1100), .3)                                # 7:00 picked
at(22.75, chime(880, 1.4), .3); at(22.95, chime(1175, 1.2), .2)     # booked
at(23.5, whoosh(.5, 600, 5000, .6), .3)                             # the stub lifts
# 06 the brand
at(24.0, boom(2.4), .9)
at(24.4, whoosh(.9, 200, 9000, .8), .4)                             # lights flare out
for j, tt in enumerate((25.0, 25.1, 25.2)):
    at(tt, swish(.35), .35, (-.6, 0, .6)[j])                        # the H's three pieces
at(25.75, thud(60, .5), .8); at(25.78, chime(587, 2.0), .22)
at(25.85, thud(70, .4), .5); at(26.2, thud(70, .4), .5)
at(27.4, pop(800), .3)
at(27.9, chime(784, 2.0), .18)

L = np.zeros(n); R = np.zeros(n)
for tt, s, g, pan in cues:
    i = int(tt * SR); s = s[:max(0, n - i)] * g
    gl, gr = np.cos((pan + 1) * np.pi / 4) * 1.41, np.sin((pan + 1) * np.pi / 4) * 1.41
    L[i:i + len(s)] += s * gl; R[i:i + len(s)] += s * gr
pk = max(np.max(np.abs(L)), np.max(np.abs(R)))
Ls, Rs = np.tanh(L / pk * 2.4) * .89, np.tanh(R / pk * 2.4) * .89
fade = np.minimum(1, (n - np.arange(n)) / (SR * .8))
Ls, Rs = Ls * fade, Rs * fade


def write(name, chans):
    with wave.open(os.path.join(HERE, name), 'wb') as w:
        w.setnchannels(len(chans)); w.setsampwidth(2); w.setframerate(SR)
        w.writeframes((np.stack(chans, 1) * 32767).astype('<i2').tobytes())


write('game-music.wav', [Lm, Rm]); write('game-sfx.wav', [Ls, Rs])

if len(sys.argv) > 2:
    import imageio_ffmpeg
    ff = imageio_ffmpeg.get_ffmpeg_exe()
    # music ducks a little under the effects; both mastered to -14 LUFS for Reels
    graph = ('[1:a]volume=0.42[m];[2:a]volume=0.8,asplit=2[s1][s2];'
             '[m][s1]sidechaincompress=threshold=0.05:ratio=4:attack=10:release=250[md];'
             '[md][s2]amix=inputs=2:normalize=0,loudnorm=I=-14:TP=-1.5:LRA=11,aresample=48000[a]')
    subprocess.run([ff, '-y', '-v', 'error', '-i', sys.argv[1], '-i', os.path.join(HERE, 'game-music.wav'),
                    '-i', os.path.join(HERE, 'game-sfx.wav'),
                    '-filter_complex', graph, '-map', '0:v', '-map', '[a]', '-c:v', 'copy', '-c:a', 'aac', '-b:a', '192k',
                    '-shortest', '-movflags', '+faststart', sys.argv[2]], check=True)
    print('wrote', sys.argv[2])

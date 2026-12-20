"""Sound for the ActionBoard brand film (brand.html, 60s): voice-over, anthem score, effects.

    python brand_audio.py SILENT.mp4 OUT.mp4

Reuses the synths in music.py and sfx.py and the voice in voice.py (Microsoft's online
en-IN-PrabhatNeural, so the lines below are sent to that service). Times are seconds on
the film's clock; chapters start where brand.html's CHAPTERS put them.
"""
import os, sys, asyncio, wave, subprocess
import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
DUR = 60.0
SR = 48000


def section(path, start, end):
    src = open(os.path.join(HERE, path), encoding='utf-8').read()
    a = src.index(start) if start else 0
    return src[a:src.index(end, a)]


# ---------------------------------------------------------------- synths --
M = {'__file__': os.path.join(HERE, 'music.py')}
head = section('music.py', None, '# --------------------------------------------------------------- chords --')
head = head.replace('DUR = 38.0', f'DUR = {DUR}').replace('GRID, BAR, BEAT = 1.75', 'GRID, BAR, BEAT = 1.05')
exec(head, M)
exec(section('music.py', '# --------------------------------------------------------------- chords --',
             '# ----------------------------------------------------------- arrangement --'), M)
exec(section('music.py', '# -------------------------------------------------------------- master --', 'Lm, Rm = master()'), M)
FX = {'__file__': os.path.join(HERE, 'sfx.py')}
exec(section('sfx.py', None, '# ------------------------------------------------------------- cue sheet --').replace('DUR = 38.0', f'DUR = {DUR}'), FX)

CH = {  # chapter starts (brand.html CHAPTERS)
    'CREATE': 6.5, 'SQUADS': 9.5, 'SCORE': 12.5, 'LIVE': 15.5, 'TOLD': 19.5, 'TRACK': 22.5, 'CAMERAS': 30.0,
    'INSIGHTS': 33.0, 'AWARDS': 36.0, 'VERIFIED': 39.0, 'RANKS': 42.0, 'CAREER': 45.0, 'FRIENDS': 48.0, 'HOST': 51.0,
}
END = 54.5
TAPS = {
    'CREATE': [(.5, 1), (1.75, .8), (2.6, .8)], 'SQUADS': [(2.45, .6)], 'SCORE': [(2.0, .6), (2.5, .6)],
    'TOLD': [], 'CAMERAS': [(1.3, .7)], 'RANKS': [(1.0, .5)], 'CAREER': [(1.0, .9)],
}

# ----------------------------------------------------------------- music --
put, bar_t, P = M['put'], M['bar_t'], M['PROG']
# intro: soft chords under the H, building through the hook
for b in range(-1, 3):
    t0 = max(0, bar_t(b))
    M['pad_st'](t0, P[(b + 1) % 4][1], M['BAR'] + .4, 600 + 300 * (b + 1), .14 + .04 * (b + 1))
for b in (1, 2):
    for beat in range(4):
        put(bar_t(b) + beat * .5, M['kick'](.6, .3), .2 + .12 * b)
for i in range(16):
    put(bar_t(2) + i * .125, M['clap'](.7), .06 + .26 * i / 16)
put(bar_t(3) - 1.8, M['riser'](1.8), .3)
put(bar_t(3), M['crash'](), .3)
# anthem through the app chapters (bars 3..10), breakdown for tracking + replay (11..14),
# anthem again (15..25), roll (26), hit (27 = 55.05s)
for i, b in enumerate(range(3, 11)):
    M['anthem_bar'](b, P[i % 4], level=.85 if b == 3 else 1.0, hook=b % 2 == 1)
put(22.4, M['braam']([38, 45, 50], 2.6), .55)
put(22.4, M['crash'](.7), .25)
for i, b in enumerate(range(11, 15)):
    M['breakdown_bar'](b, P[i % 4], pulse=.5 + .15 * i)
for i in range(16):
    put(bar_t(14) + i * .125, M['clap'](.7), .06 + .3 * i / 16)
put(bar_t(15) - 1.4, M['riser'](1.4), .35)
put(bar_t(15), M['crash'](), .35)
for i, b in enumerate(range(15, 26)):
    M['anthem_bar'](b, P[i % 4], level=1.0, hook=b % 2 == 1)
M['anthem_bar'](26, P[3], level=1.0, hook=False)
for i in range(32):
    put(bar_t(26) + i * (M['BAR'] / 32), M['clap'](), .08 + .3 * i / 32, .05)
put(bar_t(26), M['riser'](M['BAR']), .4)
HIT = bar_t(27)
put(HIT, M['kick'](1.0, .8), 1.0)
put(HIT, M['crash'](1.0, 3.5), .5)
M['pad_st'](HIT, [50, 54, 57, 62, 66, 69], DUR - HIT, 2600, .4)
put(HIT, M['bass'](38, 2.5), .7)
for i, m in enumerate([74, 78, 81, 86]):
    put(HIT + .25 + i * .25, M['lead'](m, .5 if i < 3 else 1.6, 1.0), .12)
Lm, Rm = M['master']()

# --------------------------------------------------------------- effects --
cues = []
def at(t, s, g=1.0, pan=0.0): cues.append((t, s, g, pan))
whoosh, swish, pop, tick, thud, bat, crowd, stumps, beep, chime, riser, boom = (FX[k] for k in
    'whoosh swish pop tick thud bat crowd stumps beep chime riser boom'.split())
rng = np.random.default_rng(5)

# open: three pieces of the H swish in and lock
for j, (tt, pan) in enumerate([(.25, 0), (.35, -.6), (.45, .6)]):
    at(tt, swish(.5), .45, pan)
at(1.45, thud(60, .5), .9); at(1.5, chime(587, 1.8), .25); at(1.5, boom(1.4), .25)
at(1.65, whoosh(.5, 1500, 8000), .15)
for tt in (4.0, 4.2, 4.4): at(tt, pop(650), .3)
at(5.3, whoosh(1.2, 120, 2500, .7), .55)                   # the phone rises
# each chapter turns the phone
for w, t0 in CH.items():
    if w != 'TRACK': at(t0 - .1, whoosh(.55, 300, 4000, .45), .3, (-.4, .4)[list(CH).index(w) % 2])
    for tt, g in TAPS.get(w, []):
        at(t0 + tt, tick(2200, .03), .35 * g); at(t0 + tt, thud(140, .12), .35 * g)
c = CH
at(c['CREATE'] + 1.85, whoosh(.4, 1500, 7000, .9), .35); at(c['CREATE'] + 2.25, thud(90, .3), .8)   # pin drop
for tt in (1.35, 1.75): at(c['SQUADS'] + tt, thud(110, .2), .7); at(c['SQUADS'] + tt, pop(900), .25)  # C, VC
at(c['SCORE'] + .62, bat(True), .7); at(c['SCORE'] + .7, whoosh(.4, 800, 6000, .6), .3)
at(c['SCORE'] + 1.52, stumps(), .8); at(c['SCORE'] + 1.52, thud(70, .4), .6)
at(c['LIVE'] + .35, bat(True), .7); at(c['LIVE'] + .35, crowd(2.0, .3, .5), 1.0)
at(c['LIVE'] + 1.3, whoosh(.5, 600, 5000, .6), .35)
at(c['LIVE'] + 1.55, swish(), .45, .3)
for k in range(2): at(c['LIVE'] + 2.25 + k * .46, swish(.2), .25, .3)
at(c['LIVE'] + 2.3, stumps(), .7); at(c['LIVE'] + 2.55, swish(), .45, .3); at(c['LIVE'] + 2.9, thud(90, .3), .4)
at(c['TOLD'] + 1.5, stumps(), .45); at(c['TOLD'] + 1.75, whoosh(.45, 600, 5000, .6), .35)
T = c['TRACK']
at(T - .15, whoosh(.9, 120, 2500, .4), .7); at(T - .05, boom(1.2), .4)
at(T + .3, beep(1400), .3); at(T + .42, beep(1400), .2)
at(T + .6, whoosh(2.2, 200, 4000, .6), .5)
k = 0
while (4 * k ** 3 if k < .5 else 1 - (-2 * k + 2) ** 3 / 2) < 90 / 130: k += .001
at(T + .7 + 2.0 * k, thud(110, .3), .8)
for tt, f in ((1.2, 1500), (1.5, 1650), (2.1, 1800)): at(T + tt, beep(f, .07), .22, .3)
for i in range(16): at(T + 1.3 + i * .07, tick(3000 + i * 40, .02), .07)
at(T + 2.7, stumps(), .9); at(T + 2.8, beep(980, .12), .3); at(T + 2.95, beep(980, .12), .3)
at(T + 4.3, whoosh(2.3, 150, 2500, .5), .6, -.3)
for r in range(2): at(T + 4.6 + r * 1.4, whoosh(.9, 600, 5000, .6), .25, .3)
at(T + 7.2, whoosh(.7, 200, 2500, .35), .55)
at(c['CAMERAS'] + 1.45, whoosh(.45, 600, 5000, .6), .35)
for i in range(14): at(c['INSIGHTS'] + .25 + i * .07, pop(520 + i * 45, .06), .2, np.sin(i) * .6)
at(c['AWARDS'] + .5, chime(784, 1.6), .3); at(c['AWARDS'] + .5, whoosh(.5, 600, 5000, .6), .3)
for t0 in (.3, 1.0):                                      # pen on paper
    n = int(.6 * SR); s = FX['band'](rng.standard_normal(n), 2500, 9000) * (.5 + .5 * np.abs(np.sin(np.linspace(0, 40, n))))
    at(c['VERIFIED'] + t0, s * .5, .35)
at(c['VERIFIED'] + 1.55, whoosh(.25, 300, 3000, .9), .4); at(c['VERIFIED'] + 1.8, thud(65, .5), 1.0); at(c['VERIFIED'] + 1.8, boom(.6), .3)
for i in range(16): at(c['VERIFIED'] + 1.6 + i * .05, tick(3200, .02), .05)
at(c['RANKS'] + 1.0, whoosh(.7, 500, 5000, .6), .35)
for i in range(3): at(c['RANKS'] + 1.0 + i * .25, pop(700 + i * 150), .2)
at(c['CAREER'] + 1.05, pop(1000), .3)
at(c['FRIENDS'] + .8, whoosh(.45, 600, 5000, .6), .35)
for i in range(8): at(c['HOST'] + .6 + i * .15, tick(1800 + i * 120, .03), .2)
at(c['HOST'] + 1.75, pop(1100), .3)
at(END - .1, whoosh(.8, 150, 3000, .4), .5)
for j, tt in enumerate((54.7, 54.78, 54.86)): at(tt, swish(.35), .35, (-.6, 0, .6)[j])
at(HIT, boom(2.4), .95); at(HIT + .1, chime(523, 2.4), .35)
at(56.3, chime(784, 2.2), .3); at(56.3, pop(1200), .2); at(57.6, pop(900), .25)

n = int(DUR * SR); Ls = np.zeros(n); Rs = np.zeros(n)
for tt, s, g, pan in cues:
    i = int(tt * SR); s = s[:max(0, n - i)] * g
    gl, gr = np.cos((pan + 1) * np.pi / 4) * 1.41, np.sin((pan + 1) * np.pi / 4) * 1.41
    Ls[i:i + len(s)] += s * gl; Rs[i:i + len(s)] += s * gr
pk = max(np.max(np.abs(Ls)), np.max(np.abs(Rs)))
Ls, Rs = np.tanh(Ls / pk * 2.6) * .89, np.tanh(Rs / pk * 2.6) * .89

# ----------------------------------------------------------------- voice --
sys.path.insert(0, HERE)
import voice as V
LINES = [
    (0.3, 3.85, 'This is ActionBoard, by Haraan.'),
    (4.0, 6.4, 'Every game deserves a broadcast.'),
    (6.7, 9.4, 'Create a match. Any sport.'),
    (9.7, 12.4, 'Pick your squads.'),
    (12.7, 15.4, 'Score every ball, in one tap.'),
    (15.7, 19.3, "Watch it live, with the umpire's call."),
    (19.7, 22.4, 'Every ball, told.'),
    (22.7, 26.7, 'Ball tracking from your phone. Speed, swing, turn.'),
    (27.0, 29.9, 'Then replay it in 3D.'),
    (30.2, 32.9, 'Add a second camera. Every wicket, clipped.'),
    (33.2, 35.9, 'Know your game.'),
    (36.2, 38.9, 'Win Player of the Match.'),
    (39.2, 41.9, 'Verified XP, signed by both captains.'),
    (42.2, 44.9, 'Climb the ranks.'),
    (45.2, 47.9, 'Build your career.'),
    (48.2, 50.9, 'See which friends are playing.'),
    (51.2, 54.3, 'Host your own tournaments.'),
    (55.4, 59.6, 'ActionBoard. Coming soon, only on Haraan.'),
]
vt = np.zeros(n)
os.makedirs(os.path.join(HERE, 'vo-brand'), exist_ok=True)
for i, (start, end, line) in enumerate(LINES):
    path = os.path.join(HERE, 'vo-brand', f'{i:02d}.mp3')
    for pct in (0, 5, 10, 15, 20):
        asyncio.run(V.speak(line, f'+{pct}%', path))
        x = V.decode(path)
        if start + len(x) / SR <= end: break
    print(f'{i:02d} {start:5.2f}-{start + len(x) / SR:5.2f} (max {end}) +{pct}%  {line}')
    a = int(start * SR); vt[a:a + len(x)] += x[:n - a]
vt = vt / np.max(np.abs(vt)) * .9


def write(name, chans):
    with wave.open(os.path.join(HERE, name), 'wb') as w:
        w.setnchannels(len(chans)); w.setsampwidth(2); w.setframerate(SR)
        w.writeframes((np.stack(chans, 1) * 32767).astype('<i2').tobytes())


write('brand-music.wav', [Lm, Rm]); write('brand-sfx.wav', [Ls, Rs]); write('brand-voice.wav', [vt])

if len(sys.argv) > 2:
    import imageio_ffmpeg
    ff = imageio_ffmpeg.get_ffmpeg_exe()
    graph = ('[1:a]volume=0.3[m];[2:a]volume=0.75,asplit=2[s1][s2];'
             '[3:a]pan=stereo|c0=c0|c1=c0,highpass=f=90,acompressor=threshold=0.12:ratio=3:attack=5:release=120,'
             'volume=1.15,asplit=2[v1][v2];[s1][v1]amix=inputs=2:normalize=0[key];'
             '[m][key]sidechaincompress=threshold=0.03:ratio=6:attack=15:release=350[md];'
             '[md][s2][v2]amix=inputs=3:normalize=0,loudnorm=I=-14:TP=-1.5:LRA=11,aresample=48000[a]')
    subprocess.run([ff, '-y', '-v', 'error', '-i', sys.argv[1], '-i', os.path.join(HERE, 'brand-music.wav'),
                    '-i', os.path.join(HERE, 'brand-sfx.wav'), '-i', os.path.join(HERE, 'brand-voice.wav'),
                    '-filter_complex', graph, '-map', '0:v', '-map', '[a]', '-c:v', 'copy', '-c:a', 'aac', '-b:a', '192k',
                    '-shortest', '-movflags', '+faststart', sys.argv[2]], check=True)
    print('wrote', sys.argv[2])

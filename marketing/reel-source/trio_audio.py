"""Sound for the Haraan explainer (trio.html, 38s): voice-over, anthem score, effects.

    python trio_audio.py SILENT.mp4 OUT.mp4

Reuses the synths in music.py and sfx.py and the voice in voice.py (Microsoft's online
en-IN-PrabhatNeural, so the lines below are sent to that service). Times are seconds on
the reel's clock; chapters start where trio.html's CHAPTERS put them.
"""
import os, sys, asyncio, wave, subprocess
import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
DUR = 38.0
SR = 48000


def section(path, start, end):
    src = open(os.path.join(HERE, path), encoding='utf-8').read()
    a = src.index(start) if start else 0
    return src[a:src.index(end, a)]


# ---------------------------------------------------------------- synths --
M = {'__file__': os.path.join(HERE, 'music.py')}
head = section('music.py', None, '# --------------------------------------------------------------- chords --')
# bars of 2s on a grid from 0.6s, so the end card (32.6s) lands on bar 16's downbeat
head = head.replace('DUR = 38.0', f'DUR = {DUR}').replace('GRID, BAR, BEAT = 1.75', 'GRID, BAR, BEAT = 0.6')
exec(head, M)
exec(section('music.py', '# --------------------------------------------------------------- chords --',
             '# ----------------------------------------------------------- arrangement --'), M)
exec(section('music.py', '# -------------------------------------------------------------- master --', 'Lm, Rm = master()'), M)
FX = {'__file__': os.path.join(HERE, 'sfx.py')}
exec(section('sfx.py', None, '# ------------------------------------------------------------- cue sheet --').replace('DUR = 38.0', f'DUR = {DUR}'), FX)

CH = {'EVENTS': 4.6, 'TICKETS': 7.6, 'PASS': 10.6, 'PULSE': 13.6, 'SLOTS': 16.6, 'BOOKED': 20.1,
      'SCORE': 22.6, 'LIVE': 25.6, 'RANKS': 29.6}
END = 32.6
TAPS = {'EVENTS': [(1.85, 1.1)], 'TICKETS': [(.65, .8), (1.15, .8), (2.2, 1.3)], 'PULSE': [(2.25, 1.1)],
        'SLOTS': [(1.55, 1.2), (2.85, 1.1)], 'BOOKED': [(.15, 1.0)], 'SCORE': [(2.0, .6), (2.5, .6)], 'RANKS': [(1.0, .5)]}

# ----------------------------------------------------------------- music --
put, bar_t, P = M['put'], M['bar_t'], M['PROG']
# intro: soft chords under the H, kicks and a clap roll into the first pillar
for b in range(-1, 2):
    t0 = max(0, bar_t(b))
    M['pad_st'](t0, P[(b + 1) % 4][1], M['BAR'] + .4, 600 + 350 * (b + 1), .14 + .05 * (b + 1))
for beat in range(4):
    put(bar_t(1) + beat * .5, M['kick'](.6, .3), .3)
for i in range(16):
    put(bar_t(1) + i * .125, M['clap'](.7), .06 + .26 * i / 16)
put(bar_t(2) - 1.6, M['riser'](1.6), .3)
put(bar_t(2), M['crash'](), .3)
# Events: the anthem; Pulse: a lighter breakdown, then the anthem back; ActionBoard: full, roll, hit
for i, b in enumerate(range(2, 6)):
    M['anthem_bar'](b, P[i % 4], level=.85 if b == 2 else .95, hook=b % 2 == 1)
put(CH['PULSE'] - .05, M['crash'](.6), .25)
for i, b in enumerate(range(6, 8)):
    M['breakdown_bar'](b, P[i % 4], pulse=.6 + .15 * i)
for i, b in enumerate(range(8, 11)):
    M['anthem_bar'](b, P[i % 4], level=.95, hook=b % 2 == 1)
put(bar_t(11) - 1.2, M['riser'](1.2), .3)
put(bar_t(11), M['braam']([38, 45, 50], 2.2), .45)
put(bar_t(11), M['crash'](), .35)
for i, b in enumerate(range(11, 15)):
    M['anthem_bar'](b, P[i % 4], level=1.0, hook=b % 2 == 1)
M['anthem_bar'](15, P[3], level=1.0, hook=False)
for i in range(32):
    put(bar_t(15) + i * (M['BAR'] / 32), M['clap'](), .08 + .3 * i / 32, .05)
put(bar_t(15), M['riser'](M['BAR']), .4)
HIT = bar_t(16)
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

# open: the H's three pieces swish in and lock, then the three pillar chips pop
for tt, pan in [(.2, 0), (.3, -.6), (.4, .6)]:
    at(tt, swish(.5), .45, pan)
at(1.25, thud(60, .5), .9); at(1.3, chime(587, 1.8), .25); at(1.3, boom(1.4), .25)
for j in range(3): at(2.3 + j * .2, pop(650 + j * 150), .35, (-.5, 0, .5)[j])
at(3.5, whoosh(1.2, 120, 2500, .7), .55)                     # the phone rises
for i, (w, t0) in enumerate(CH.items()):
    big = w in ('PULSE', 'SCORE')                             # a new pillar swings the phone right round
    at(t0 - .12, whoosh(.8 if big else .55, 200 if big else 300, 4000, .45), .5 if big else .3, (-.4, .4)[i % 2])
    for tt, g in TAPS.get(w, []):
        at(t0 + tt, tick(2200, .03), .35 * g); at(t0 + tt, thud(140, .12), .35 * g)
c = CH
at(c['TICKETS'] + 1.25, pop(900), .3)                        # quantity steps to 2
at(c['PASS'] + .7, whoosh(.5, 600, 5000, .6), .35); at(c['PASS'] + .75, chime(784, 1.4), .22)   # pass lifts
for k in range(3): at(c['PASS'] + 1.3 + k * .07, beep(1600 + k * 200, .05), .12)
at(c['SLOTS'] + .2, whoosh(.45, 500, 4000, .6), .3)          # sheet slides up
at(c['SLOTS'] + .85, swish(.25), .3, .3)                     # 8:00 flips to booked
at(c['SLOTS'] + 1.62, pop(1100), .35)                        # 7:00 picked
at(c['BOOKED'] + .2, boom(.9), .3); at(c['BOOKED'] + .35, chime(880, 1.6), .3); at(c['BOOKED'] + .55, chime(1175, 1.4), .2)
at(c['BOOKED'] + .9, whoosh(.5, 600, 5000, .6), .3)
at(c['SCORE'] + .62, bat(True), .7); at(c['SCORE'] + .7, whoosh(.4, 800, 6000, .6), .3)
at(c['SCORE'] + 1.52, stumps(), .8); at(c['SCORE'] + 1.52, thud(70, .4), .6)
at(c['LIVE'] + .35, bat(True), .7); at(c['LIVE'] + .35, crowd(2.0, .3, .5), 1.0)
at(c['LIVE'] + 1.3, whoosh(.5, 600, 5000, .6), .35)
at(c['LIVE'] + 2.3, stumps(), .7); at(c['LIVE'] + 2.9, thud(90, .3), .4)
for i in range(3): at(c['RANKS'] + 1.0 + i * .25, pop(700 + i * 150), .2)
at(END - .1, whoosh(.8, 150, 3000, .4), .5)
for j, tt in enumerate((END + .2, END + .28, END + .36)): at(tt, swish(.35), .35, (-.6, 0, .6)[j])
at(HIT, boom(2.4), .95); at(HIT + .1, chime(523, 2.4), .35)
for j in range(3): at(END + 1.3 + j * .25, pop(800 + j * 120), .25)
at(END + 2.4, chime(784, 2.2), .3)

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
    (0.4, 4.3, 'Haraan. One app, three ways to play.'),
    (4.8, 7.4, "Events. Find tonight's plan."),
    (7.8, 10.4, 'Pick your tickets in a tap.'),
    (10.8, 13.3, 'And walk right in.'),
    (13.8, 16.4, 'Pulse. Find a court near you.'),
    (16.8, 19.9, 'Pick an open slot, live. No phone calls.'),
    (20.3, 22.4, 'Booked, in seconds.'),
    (22.8, 25.4, 'ActionBoard. Score every ball.'),
    (25.8, 29.3, 'Your friends watch it live.'),
    (29.8, 32.3, 'Then climb the ranks.'),
    (33.3, 37.7, 'Haraan. Go out, and play. ActionBoard, coming soon.'),
]
vt = np.zeros(n)
os.makedirs(os.path.join(HERE, 'vo-trio'), exist_ok=True)
for i, (start, end, line) in enumerate(LINES):
    path = os.path.join(HERE, 'vo-trio', f'{i:02d}.mp3')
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


write('trio-music.wav', [Lm, Rm]); write('trio-sfx.wav', [Ls, Rs]); write('trio-voice.wav', [vt])

if len(sys.argv) > 2:
    import imageio_ffmpeg
    ff = imageio_ffmpeg.get_ffmpeg_exe()
    graph = ('[1:a]volume=0.3[m];[2:a]volume=0.75,asplit=2[s1][s2];'
             '[3:a]pan=stereo|c0=c0|c1=c0,highpass=f=90,acompressor=threshold=0.12:ratio=3:attack=5:release=120,'
             'volume=1.15,asplit=2[v1][v2];[s1][v1]amix=inputs=2:normalize=0[key];'
             '[m][key]sidechaincompress=threshold=0.03:ratio=6:attack=15:release=350[md];'
             '[md][s2][v2]amix=inputs=3:normalize=0,loudnorm=I=-14:TP=-1.5:LRA=11,aresample=48000[a]')
    subprocess.run([ff, '-y', '-v', 'error', '-i', sys.argv[1], '-i', os.path.join(HERE, 'trio-music.wav'),
                    '-i', os.path.join(HERE, 'trio-sfx.wav'), '-i', os.path.join(HERE, 'trio-voice.wav'),
                    '-filter_complex', graph, '-map', '0:v', '-map', '[a]', '-c:v', 'copy', '-c:a', 'aac', '-b:a', '192k',
                    '-shortest', '-movflags', '+faststart', sys.argv[2]], check=True)
    print('wrote', sys.argv[2])

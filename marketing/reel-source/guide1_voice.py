"""Voice-over for ActionBoard Guide 01 - "How to create a cricket match" (YouTube, 16:9).

    python guide1_voice.py  -> vo-guide1/NN.mp3, guide1-voice.wav, guide1_timeline.js

Unlike the reels, the voice sets the clock: each line is spoken, measured, and laid end to
end with a breath between lines and a longer pause between scenes. The timeline (scene and
line start/end in seconds) is written to guide1_timeline.js, which guide1.html loads, so
every tap on screen lands on the word that asks for it.

Uses Microsoft's online text-to-speech (edge-tts), so the lines below are sent to it.
"""
import asyncio, json, os, subprocess, wave
import numpy as np
import edge_tts, imageio_ffmpeg

HERE = os.path.dirname(os.path.abspath(__file__))
VOICE = 'en-IN-PrabhatNeural'
SR = 48000
FF = imageio_ffmpeg.get_ffmpeg_exe()
LINE_GAP, SCENE_GAP = 0.45, 0.9

# (scene, [(line id, text, extra hold after the line in seconds)])
SCENES = [
    ('intro', [('i1', 'ActionBoard guide, part one.', 0.2),
               ('i2', "Let's create a cricket match, step by step.", 0.6)]),
    ('open', [('o1', 'Open the Haraan app, and go to the ActionBoard tab.', 0),
              ('o2', 'At the top, tap the blue Create button.', 0.8)]),
    ('sport', [('s1', 'Step one. What are you playing?', 0),
               ('s2', 'Tap Cricket, then tap Continue.', 0.8)]),
    ('type', [('t1', 'Step two. Choose Public, or Private.', 0),
              ('t2', 'Public matches are ranked, and earn you XP. Private is just a scoreboard for your group.', 0),
              ('t3', "Keep it Public, and pick Casual, Gully. It's worth up to twenty five XP.", 0),
              ('t4', 'Tournaments have their own setup. For now, tap Continue.', 0.6)]),
    ('rules', [('r1', 'Step three. Format and rules.', 0),
               ('r2', 'Pick a preset. T20, T10, or a six over Gully game. Or tap Custom, to set your own overs.', 0),
               ('r3', 'Choose the ball, like tennis, tape or leather, and the ground you play on.', 0),
               ('r4', 'Set how many players are on each side.', 0),
               ('r5', 'Then tap Allow location, so players nearby can find your match. Only the area name is shown, never your exact address.', 0),
               ('r6', 'Correct the ground name if locals call it something else, and tap Continue.', 0.6)]),
    ('teams', [('m1', 'Step four. Teams and squads.', 0),
               ('m2', 'Give both teams a name.', 2.2),
               ('m3', 'Search your teammates by their username, and tap to add them. Registered players earn XP.', 0),
               ('m4', "Friend not on Haraan yet? Add them as a guest.", 0),
               ('m5', 'Tap C to make a captain, and V C for the vice captain. Then tap Continue.', 0.6)]),
    ('review', [('v1', 'Step five. Review, and create.', 0),
                ('v2', 'Check the details once. Choose Play now, or Schedule it for later.', 0),
                ('v3', 'Then tap Create Match.', 0.8)]),
    ('toss', [('x1', 'Now, the toss. Tap the coin to flip it.', 0),
              ('x2', 'Record who won the toss, and whether they chose to bat or bowl.', 0),
              ('x3', 'Pick the striker, the non striker, and the opening bowler. Then tap Start Match.', 0),
              ('x4', "That's it. Your match is live, and everyone can follow it, ball by ball.", 0.8)]),
    ('outro', [('e1', 'Next in the series: scoring your first over. Subscribe, so you never miss a guide.', 1.6)]),
]
LEAD_IN = 0.6


def decode(path):
    raw = subprocess.run([FF, '-v', 'error', '-i', path, '-f', 's16le', '-ac', '1', '-ar', str(SR), '-'],
                         capture_output=True, check=True).stdout
    x = np.frombuffer(raw, '<i2').astype(np.float64) / 32768
    idx = np.where(np.abs(x) > .01)[0]
    return x[max(0, idx[0] - 240):idx[-1] + 2400] if len(idx) else x


async def speak(text, path):
    await edge_tts.Communicate(text, VOICE, rate='+4%', pitch='-2Hz').save(path)


def main():
    os.makedirs(os.path.join(HERE, 'vo-guide1'), exist_ok=True)
    clips, t, scenes, lines, n = [], LEAD_IN, {}, {}, 0
    for si, (scene, items) in enumerate(SCENES):
        s0 = t if si else 0.0
        for lid, text, hold in items:
            path = os.path.join(HERE, 'vo-guide1', f'{n:02d}_{lid}.mp3')
            if not os.path.exists(path) or os.environ.get('FRESH'):
                asyncio.run(speak(text, path))
            x = decode(path)
            d = len(x) / SR
            lines[lid] = {'a': round(t, 3), 'b': round(t + d, 3), 'text': text}
            clips.append((t, x))
            print(f'{lid}  {t:6.2f}-{t + d:6.2f}  {text}')
            t += d + LINE_GAP + hold
            n += 1
        t += SCENE_GAP - LINE_GAP
        scenes[scene] = {'a': round(s0, 3), 'b': round(t, 3)}
    dur = round(t + 0.4, 2)
    track = np.zeros(int(dur * SR) + SR)
    for a, x in clips:
        i = int(a * SR); track[i:i + len(x)] += x
    track = track[:int(dur * SR)]
    track = track / np.max(np.abs(track)) * .9
    with wave.open(os.path.join(HERE, 'guide1-voice.wav'), 'wb') as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR)
        w.writeframes((track * 32767).astype('<i2').tobytes())
    with open(os.path.join(HERE, 'guide1_timeline.js'), 'w', encoding='utf-8') as f:
        f.write('window.TL = ' + json.dumps({'duration': dur, 'scenes': scenes, 'lines': lines}, indent=1) + ';\n')
    print('duration', dur)


if __name__ == '__main__':
    main()

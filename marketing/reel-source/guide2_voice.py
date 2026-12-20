"""Voice-over for ActionBoard Guide 02 - "Scoring your first over" (YouTube, 16:9).

    python guide2_voice.py  -> vo-guide2/NN.mp3, guide2-voice.wav, guide2_timeline.js

Unlike the reels, the voice sets the clock: each line is spoken, measured, and laid end to
end with a breath between lines and a longer pause between scenes. The timeline (scene and
line start/end in seconds) is written to guide2_timeline.js, which guide2.html loads, so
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
    ('intro', [('i1', 'ActionBoard guide, part two.', 0.2),
               ('i2', "Let's score your first over, ball by ball.", 0.6)]),
    ('open', [('o1', 'After you start the match, the scorer opens. You can come back to it any time, from the Score button on your match.', 0),
              ('o2', 'First, pick who bowls the opening over.', 0.3),
              ('o3', "Then say if they bowl pace or spin. It's asked only once per bowler.", 0.6)]),
    ('tour', [('u1', 'At the top, the score, the overs, and the run rate.', 0),
              ('u2', 'Below it, both batters. The blue plate shows who is on strike.', 0),
              ('u3', "Then the bowler's figures, and six empty circles. One for every ball of the over.", 0.6)]),
    ('ball', [('b1', 'Every delivery starts with one tap. As the bowler runs in, tap BALL.', 0),
              ('b2', 'Everyone following the match sees the ball being bowled, live.', 0),
              ('b3', 'Then tap what happened. One run. The batters cross, so the strike moves across too.', 0.3),
              ('b4', 'Next ball. Tap BALL, then zero, for a dot ball.', 0.6)]),
    ('extras', [('w1', "A wide? Tap BALL. The extras are in this row: wide, no ball, bye and leg bye. Tap W D.", 0.3),
                ('w2', "A wide adds one run, but the ball is bowled again, so it doesn't fill a circle.", 0.6)]),
    ('four', [('f1', "BALL. And that's a boundary! Four and six have their own keys. Tap four.", 0.6)]),
    ('undo', [('n1', 'Tapped the wrong key? Here we pressed six, but they only ran two.', 0.2),
              ('n2', 'UNDO shows the ball it will take back, so you never undo the wrong one. Tap it.', 0.2),
              ('n3', 'The keypad comes straight back. Tap two.', 0.6)]),
    ('wicket', [('k1', "BALL. And that's out! Tap OUT.", 0.2),
                ('k2', 'Choose how the batter got out. Caught.', 0.2),
                ('k3', 'Pick the fielder who took the catch. Not sure? You can skip it.', 0.2),
                ('k4', 'Then choose the new batter.', 0.6)]),
    ('over', [('v1', "Last ball. BALL, and one run. That's the over.", 0.2),
              ('v2', "Now pick the next bowler. The same bowler can't bowl two overs in a row.", 1.2),
              ('v3', 'Nine for one, after one over. Your first over is in the book.', 0.8)]),
    ('tips', [('e1', 'Rain, or bad light? The flag at the top lets you stop play, or end the match.', 0.4)]),
    ('outro', [('e2', 'Next in the series: joining a match with a code. Subscribe, so you never miss a guide.', 1.6)]),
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
    os.makedirs(os.path.join(HERE, 'vo-guide2'), exist_ok=True)
    clips, t, scenes, lines, n = [], LEAD_IN, {}, {}, 0
    for si, (scene, items) in enumerate(SCENES):
        s0 = t if si else 0.0
        for lid, text, hold in items:
            path = os.path.join(HERE, 'vo-guide2', f'{n:02d}_{lid}.mp3')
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
    with wave.open(os.path.join(HERE, 'guide2-voice.wav'), 'wb') as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR)
        w.writeframes((track * 32767).astype('<i2').tobytes())
    with open(os.path.join(HERE, 'guide2_timeline.js'), 'w', encoding='utf-8') as f:
        f.write('window.TL = ' + json.dumps({'duration': dur, 'scenes': scenes, 'lines': lines}, indent=1) + ';\n')
    print('duration', dur)


if __name__ == '__main__':
    main()

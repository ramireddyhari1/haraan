"""Voice-over for the ActionBoard reel: Indian English male (Microsoft en-IN-PrabhatNeural).

    python voice.py   -> vo/NN.mp3 per line and voice.wav placed on the reel's clock

Uses Microsoft's online text-to-speech (the edge-tts package), so the lines below are sent
to that service. Each line has a window; a line that runs long is re-spoken faster until it fits.
"""
import asyncio, os, subprocess, wave
import numpy as np
import edge_tts, imageio_ffmpeg

HERE = os.path.dirname(os.path.abspath(__file__))
VOICE = 'en-IN-PrabhatNeural'
SR, DUR = 48000, 38.0
FF = imageio_ffmpeg.get_ffmpeg_exe()

# (start, latest end, text) on the video's clock
LINES = [
    (0.15, 2.95, 'Your gully match. Now, broadcast live.'),
    (3.05, 5.45, 'Introducing ActionBoard, by Haraan.'),
    (5.65, 11.3, 'Every ball, live. Score it once, and everyone watches, like on TV.'),
    (11.55, 15.1, 'Every call, signalled. Just like the ground.'),
    (15.45, 20.6, 'Ball tracking from one phone. Speed, swing, turn, and LBW.'),
    (20.8, 24.3, 'Then watch it again in 3D, from any angle.'),
    (24.7, 27.8, 'Wagon wheels and insights show how you really play.'),
    (27.95, 30.8, 'Not just cricket. Eight sports.'),
    (30.95, 33.6, 'Earn XP. Climb the leaderboard.'),
    (34.0, 37.6, 'ActionBoard. Coming soon, on Haraan.'),
]


def decode(path):
    raw = subprocess.run([FF, '-v', 'error', '-i', path, '-f', 's16le', '-ac', '1', '-ar', str(SR), '-'],
                         capture_output=True, check=True).stdout
    x = np.frombuffer(raw, '<i2').astype(np.float64) / 32768
    # trim the silence the service pads around each line
    idx = np.where(np.abs(x) > .01)[0]
    return x[max(0, idx[0] - 240):idx[-1] + 2400] if len(idx) else x


async def speak(text, rate, path):
    await edge_tts.Communicate(text, VOICE, rate=rate, pitch='-2Hz').save(path)


def main():
    os.makedirs(os.path.join(HERE, 'vo'), exist_ok=True)
    track = np.zeros(int(DUR * SR))
    for i, (start, end, text) in enumerate(LINES):
        path = os.path.join(HERE, 'vo', f'{i:02d}.mp3')
        for pct in (0, 5, 10, 15, 20):
            asyncio.run(speak(text, f'+{pct}%', path))
            x = decode(path)
            if start + len(x) / SR <= end:
                break
        print(f'{i:02d}  {start:5.2f}-{start + len(x) / SR:5.2f} (window {end})  rate +{pct}%  {text}')
        a = int(start * SR)
        track[a:a + len(x)] += x[:len(track) - a]
    track = track / np.max(np.abs(track)) * .9
    with wave.open(os.path.join(HERE, 'voice.wav'), 'wb') as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR)
        w.writeframes((track * 32767).astype('<i2').tobytes())
    print('wrote voice.wav')


if __name__ == '__main__':
    main()

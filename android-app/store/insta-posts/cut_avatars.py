"""Cut the leaderboard avatars out of the real capture (white card background -> transparent).

Flood-fills only from the crop's edges, so whites inside the face (eyes, collar) stay opaque.
Usage: python cut_avatars.py  -> assets/lb-<name>.png
"""
import os
from PIL import Image, ImageDraw, ImageFilter

HERE = os.path.dirname(os.path.abspath(__file__))
SRC = os.path.join(HERE, '..', 'play-posters', 'screens', 'live-district.png')
# name: crop box in the 1272x2772 capture (head+shoulders, medal badge left out where possible)
BOXES = {
    'sai': (478, 1120, 800, 1410),
    'muni': (128, 1276, 384, 1514),
    'raya': (888, 1328, 1140, 1560),
    'rambabu': (176, 2030, 324, 2180),
}


def cut(box, scale):
    im = Image.open(SRC).convert('RGB').crop(box)
    w, h = im.size
    mask = Image.new('L', (w, h), 255)
    probe = im.copy()
    seeds = [(x, 0) for x in range(0, w, 6)] + [(0, y) for y in range(0, h, 6)] + [(w - 1, y) for y in range(0, h, 6)]
    for s in seeds:
        r, g, b = probe.getpixel(s)
        if r > 236 and g > 236 and b > 236:
            ImageDraw.floodfill(probe, s, (255, 0, 255), thresh=28)
    for y in range(h):
        for x in range(w):
            if probe.getpixel((x, y)) == (255, 0, 255):
                mask.putpixel((x, y), 0)
    mask = mask.filter(ImageFilter.MinFilter(3)).filter(ImageFilter.GaussianBlur(0.8))
    out = im.convert('RGBA')
    out.putalpha(mask)
    return out.resize((int(w * scale), int(h * scale)), Image.LANCZOS)


if __name__ == '__main__':
    os.makedirs(os.path.join(HERE, 'assets'), exist_ok=True)
    for n, b in BOXES.items():
        cut(b, 2).save(os.path.join(HERE, 'assets', f'lb-{n}.png'))
        print('cut', n)

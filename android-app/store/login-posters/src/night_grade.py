"""Night grade for the ON STRIKE poster: keeps real skin tone on the face,
pushes only the shadows and the shirt toward Haraan blue, adds a soft key light
on the face (face boxes listed in FACES) and a cool rim on the edges.
Writes <name>-night.png next to each input cutout.

Usage: python -I night_grade.py c-bat c-captain
"""
import sys
import numpy as np
from PIL import Image, ImageFilter


def blur(x, r):
    return np.asarray(Image.fromarray((np.clip(x, 0, 1) * 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(r)), np.float32) / 255


# face boxes (x, y, w, h) in each cutout's own pixels, measured from the photos
FACES = {'c-bat': (530, 59, 237, 312), 'c-captain': (352, 136, 330, 360), 'c-shoulder': (402, 18, 250, 330)}
NAT = '--natural' in sys.argv  # natural colour: no blue split, writes -nat.png

for name in [n for n in sys.argv[1:] if not n.startswith('--')]:
    im = Image.open(name + '.png')
    a = np.asarray(im.getchannel('A'), np.float32) / 255
    rgb = np.asarray(im.convert('RGB'), np.float32) / 255
    h, w = a.shape

    # face box -> soft key-light mask
    yy, xx = np.mgrid[0:h, 0:w].astype(np.float32)
    key = np.zeros_like(a)
    if name in FACES:
        x, y, fw, fh = FACES[name]
        cx, cy = x + fw / 2, y + fh * 0.52
        key = np.exp(-(((xx - cx) / (fw * 0.85)) ** 2 + ((yy - cy) / (fh * 0.95)) ** 2))

    L = rgb @ np.array([.30, .59, .11], np.float32)
    # gentle local contrast (skin texture without the harsh look)
    rgb = rgb + 0.30 * (rgb - np.dstack([blur(rgb[..., c], 22) for c in range(3)]))
    rgb = np.clip(rgb, 0, 1)
    # tone: lift face mids, keep blacks
    rgb = rgb * (1 + 0.28 * key[..., None])
    # split tone: shadows -> deep Haraan blue, highlights keep their own colour
    L = rgb @ np.array([.30, .59, .11], np.float32)
    sat = (0.9 + 0.1 * key) if NAT else (0.55 + 0.30 * key)                       # face keeps more colour
    grey = L[..., None]
    rgb = grey + (rgb - grey) * sat[..., None]
    shadow = np.clip(1 - L / 0.55, 0, 1)[..., None] * (1 - 0.6 * key[..., None])
    if not NAT:
        blue = np.array([0.07, 0.17, 0.52], np.float32)
        rgb = rgb * (1 - 0.62 * shadow) + blue * (L[..., None] * 1.7) * 0.62 * shadow
    # cool rim on the silhouette edge
    inner = blur(a, 10)
    edge = np.clip((a - inner) * 4, 0, 1)
    if not NAT:
        rgb = rgb + edge[..., None] * np.array([0.35, 0.5, 1.0]) * 0.45
    rgb = np.clip(rgb, 0, 1)
    # S-curve
    rgb = rgb * rgb * (3 - 2 * rgb) * 0.45 + rgb * 0.55
    a = a * np.clip((1 - yy / h) / 0.16, 0, 1)       # fade bottom crop edge
    Image.fromarray((np.dstack([rgb, a]) * 255).astype(np.uint8), 'RGBA').save(name + ('-nat.png' if NAT else '-night.png'))

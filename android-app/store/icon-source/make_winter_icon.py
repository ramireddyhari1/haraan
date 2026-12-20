"""WINTER seasonal launcher icon: the real Haraan wordmark ("Hara" white, "an" yellow) on brand
blue, with snow drifts in the top-right and bottom-left corners and a few crystals.

Same art as brand/wordmark-logo/haraan-logo-blue-winter-1024.png, minus the tagline (it would be
2-3 px tall on a home screen). Bitmap layers, not vectors: the drifts and the traced wordmark
are raster art.

Usage: python make_winter_icon.py --emit
  -> res/drawable-nodpi/ic_launcher_winter_{background,foreground}.png   (108dp adaptive layers)
     res/mipmap-anydpi-v26/ic_launcher_winter{,_round}.xml
     res/mipmap-*/ic_launcher_winter{,_round}.webp                       (legacy, pre-API 26)
     php-backend-laravel/public/images/app-icons/winter.png              (/control + picker preview)
     ../ic_launcher_playstore_winter.png                                 (Play listing, 512)
"""
import math, os, random, sys
import numpy as np
from PIL import Image, ImageDraw, ImageFilter

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.normpath(os.path.join(HERE, '..', '..', '..'))
RES = os.path.join(ROOT, 'android-app', 'app', 'src', 'main', 'res')
WORDMARK = os.path.join(ROOT, 'COMPANY LOGOS', 'haraan.png')
STORE_SRC = os.path.join(ROOT, 'brand', 'wordmark-logo', 'haraan-logo-blue-winter-1024.png')

BLUE = (37, 99, 235)
WHITE = (255, 255, 255)
YELLOW = (255, 212, 59)
CANVAS = 432          # 108dp at xxxhdpi
INNER = 288           # the 72dp the mask can show
SS = 4                # supersampling


def wordmark_mask():
    """Alpha of the traced wordmark (blue on white), cropped tight, plus the x where 'an' starts."""
    src = np.asarray(Image.open(WORDMARK).convert('RGB')).astype(float)
    a = np.clip((255 - src[..., 0]) / (255 - 51), 0, 1)
    a[a < 0.06] = 0
    ys, xs = np.where(a > 0.5)
    a = a[ys.min():ys.max() + 1, xs.min():xs.max() + 1]
    col = (a > 0.5).any(0)
    runs, start = [], None
    for x, v in enumerate(col):
        if v and start is None:
            start = x
        if not v and start is not None:
            runs.append((start, x)); start = None
    if start is not None:
        runs.append((start, len(col)))
    split = (runs[-3][1] + runs[-2][0]) // 2          # gap before the last "a"
    return Image.fromarray((a * 255).astype('uint8')), split


def bez(p0, p1, p2, p3, n=220):
    out = []
    for i in range(n + 1):
        t = i / n; u = 1 - t
        out.append((u**3 * p0[0] + 3*u*u*t * p1[0] + 3*u*t*t * p2[0] + t**3 * p3[0],
                    u**3 * p0[1] + 3*u*u*t * p1[1] + 3*u*t*t * p2[1] + t**3 * p3[1]))
    return out


def lumpy(curve, bumps, amp, phase):
    """Push the curve out along its normal in soft bumps: a snow bank's scalloped edge."""
    out, n = [], len(curve)
    for i, (x, y) in enumerate(curve):
        j, k = min(i + 1, n - 1), max(i - 1, 0)
        dx, dy = curve[j][0] - curve[k][0], curve[j][1] - curve[k][1]
        L = math.hypot(dx, dy) or 1
        t = i / (n - 1)
        b = amp * (0.55 * abs(math.sin(math.pi * bumps * t + phase))
                   + 0.45 * abs(math.sin(math.pi * bumps * 1.7 * t + phase * 2)))
        out.append((x - dy / L * b, y + dx / L * b))
    return out


def background(size):
    """Blue plate + drifts + crystals. The composition (designed on a 720 square) is fitted to
    the visible inner 2/3; the drifts run on out to the canvas corners."""
    W = size * SS
    off, f = W * 72 / 432, (W * INNER / CANVAS) / 720
    P = lambda x, y: (off + x * f, off + y * f)
    im = Image.new('RGBA', (W, W), BLUE + (255,))
    snow = Image.new('RGBA', (W, W), (0, 0, 0, 0))
    d = ImageDraw.Draw(snow)
    far = 900  # design units: well past the canvas edge
    # Pulled further in than the poster: a round mask only shows the middle of the corners.
    tr_back = bez(P(330, -60), P(430, 150), P(560, 200), P(far, 240))
    tr_front = bez(P(420, -60), P(500, 110), P(600, 160), P(far, 175))
    bl_back = bez(P(-far, 480), P(160, 500), P(290, 570), P(390, far))[::-1]
    bl_front = bez(P(-far, 545), P(120, 560), P(220, 620), P(300, far))[::-1]
    amp = 24 * f
    d.polygon(lumpy(tr_back, 5, amp, 0.3) + [P(far, -far), P(330, -far)], fill=(176, 204, 255, 150))
    d.polygon(lumpy(bl_back, 5, amp, 1.1) + [P(-far, far)], fill=(176, 204, 255, 150))
    d.polygon(lumpy(tr_front, 4, amp * 0.85, 1.7) + [P(far, -far), P(420, -far)], fill=(232, 240, 255, 255))
    d.polygon(lumpy(bl_front, 4, amp * 0.85, 0.6) + [P(-far, far)], fill=(232, 240, 255, 255))
    glow = snow.getchannel('A').filter(ImageFilter.GaussianBlur(8 * f)).point(lambda v: int(v * 0.35))
    im = Image.alpha_composite(im, Image.merge('RGBA', (*Image.new('RGB', (W, W), (10, 30, 110)).split(), glow)))
    im = Image.alpha_composite(im, snow)

    fl = Image.new('RGBA', (W, W), (0, 0, 0, 0))
    fd = ImageDraw.Draw(fl)

    def flake(cx, cy, r, a):
        col, w = (255, 255, 255, 235), max(2, int(r * 0.13))
        for k in range(6):
            ang = a + k * math.pi / 3
            fd.line((cx, cy, cx + r * math.cos(ang), cy + r * math.sin(ang)), fill=col, width=w)
            bx, by = cx + r * 0.55 * math.cos(ang), cy + r * 0.55 * math.sin(ang)
            for sg in (1, -1):
                b = ang + sg * math.pi / 4
                fd.line((bx, by, bx + r * 0.32 * math.cos(b), by + r * 0.32 * math.sin(b)), fill=col, width=w)

    rnd = random.Random(7)
    # Fewer, bigger crystals than the poster: at 48dp small ones turn to dust.
    for x, y, r in [(200, 175, 26), (110, 270, 14), (590, 460, 16), (470, 575, 22)]:
        flake(*P(x, y), r * f, rnd.random())
    im = Image.alpha_composite(im, fl)
    return im.resize((size, size), Image.LANCZOS)


def foreground(size):
    """The wordmark, centred, 80% of the visible width (fits inside the circle mask)."""
    W = size * SS
    m, split = wordmark_mask()
    tw = int(W * INNER / CANVAS * 0.80)
    th = int(m.height * tw / m.width)
    sx = int(split * tw / m.width)
    m = m.resize((tw, th), Image.LANCZOS)
    left = Image.new('L', (tw, th), 0); left.paste(m.crop((0, 0, sx, th)), (0, 0))
    right = Image.new('L', (tw, th), 0); right.paste(m.crop((sx, 0, tw, th)), (sx, 0))
    im = Image.new('RGBA', (W, W), (0, 0, 0, 0))
    x0, y0 = (W - tw) // 2, (W - th) // 2
    im.paste(Image.new('RGBA', (tw, th), WHITE + (255,)), (x0, y0), left)
    im.paste(Image.new('RGBA', (tw, th), YELLOW + (255,)), (x0, y0), right)
    return im.resize((size, size), Image.LANCZOS)


def squircle(size, r=0.2237):
    m = Image.new('L', (size * SS,) * 2, 0)
    ImageDraw.Draw(m).rounded_rectangle((0, 0, size * SS - 1, size * SS - 1), radius=int(size * SS * r), fill=255)
    return m.resize((size, size), Image.LANCZOS)


def circle(size):
    m = Image.new('L', (size * SS,) * 2, 0)
    ImageDraw.Draw(m).ellipse((0, 0, size * SS - 1, size * SS - 1), fill=255)
    return m.resize((size, size), Image.LANCZOS)


def visible(size):
    """The icon as a launcher shows it: the inner 72dp of both layers, at `size` px."""
    full = int(round(size * CANVAS / INNER))
    im = Image.alpha_composite(background(full), foreground(full))
    o = (full - size) // 2
    return im.crop((o, o, o + size, o + size))


def masked(size, mask):
    im = visible(size)
    out = Image.new('RGBA', (size, size), (0, 0, 0, 0))
    out.paste(im, (0, 0), mask(size))
    return out


ADAPTIVE = '''<?xml version="1.0" encoding="utf-8"?>
<!-- WINTER seasonal launcher icon. GENERATED by android-app/store/icon-source/make_winter_icon.py -->
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@drawable/ic_launcher_winter_background" />
    <foreground android:drawable="@drawable/ic_launcher_winter_foreground" />
    <monochrome android:drawable="@drawable/ic_launcher_monochrome" />
</adaptive-icon>
'''
DENSITIES = {'mdpi': 48, 'hdpi': 72, 'xhdpi': 96, 'xxhdpi': 144, 'xxxhdpi': 192}


def emit():
    nodpi = os.path.join(RES, 'drawable-nodpi')
    os.makedirs(nodpi, exist_ok=True)
    background(CANVAS).convert('RGB').save(os.path.join(nodpi, 'ic_launcher_winter_background.png'), optimize=True)
    foreground(CANVAS).save(os.path.join(nodpi, 'ic_launcher_winter_foreground.png'), optimize=True)
    for name in ('ic_launcher_winter', 'ic_launcher_winter_round'):
        with open(os.path.join(RES, 'mipmap-anydpi-v26', name + '.xml'), 'w', encoding='utf-8', newline='\n') as fh:
            fh.write(ADAPTIVE)
    for dens, px in DENSITIES.items():
        d = os.path.join(RES, 'mipmap-' + dens)
        masked(px, squircle).save(os.path.join(d, 'ic_launcher_winter.webp'), 'WEBP', lossless=True)
        masked(px, circle).save(os.path.join(d, 'ic_launcher_winter_round.webp'), 'WEBP', lossless=True)
    masked(192, squircle).save(os.path.join(ROOT, 'php-backend-laravel', 'public', 'images', 'app-icons', 'winter.png'))
    Image.open(STORE_SRC).convert('RGB').resize((512, 512), Image.LANCZOS).save(
        os.path.join(ROOT, 'android-app', 'store', 'ic_launcher_playstore_winter.png'))


if __name__ == '__main__':
    if '--emit' in sys.argv:
        emit(); print('emitted')
    else:
        out = os.path.join(HERE, 'winter_preview.png')
        sheet = Image.new('RGBA', (192 * 3 + 40, 212), (230, 230, 230, 255))
        sheet.alpha_composite(masked(192, squircle), (10, 10))
        sheet.alpha_composite(masked(192, circle), (212, 10))
        sheet.alpha_composite(masked(48, squircle), (430, 80))
        sheet.save(out); print(out)

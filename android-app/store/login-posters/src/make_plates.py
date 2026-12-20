"""Build the photo layers for the three player posters.

For each source photo: cut the player out (rembg), print the Haraan logo onto
the shirt so it follows the fabric, grade the photo, and place it on a
1080x1920 canvas. Writes <name>-bg.png (whole graded photo) and
<name>-fg.png (player only, same placement) for the .tpl.html to stack
big type between.

Usage: python -I make_plates.py   (sources are read from PHOTOS below)
"""
import json, os
import numpy as np
from PIL import Image, ImageDraw, ImageFont, ImageFilter, ImageEnhance

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.abspath(os.path.join(HERE, '..', '..', '..'))
FONT = os.path.join(ROOT, 'app', 'src', 'main', 'res', 'font', 'plusjakartasans_extrabold.ttf')
H = json.load(open(os.path.join(ROOT, 'store', 'icon-source', 'h_path.json')))
PHOTOS = os.environ.get('PHOTO_DIR', os.path.join(HERE, 'photos'))
W, HH = 1080, 1920

# name: source, chest print centre (x, y) + width in source px, horizontal squash,
#       rotation (deg), scale onto canvas, canvas offset of the photo's top-left
POSTERS = {
    'bat':     dict(src='5.jpg', chest=(786, 872), pw=150, squash=0.86, rot=-4, s=0.95, off=(10, 120)),
    'shoulder': dict(src='6.jpg', chest=(752, 1118), pw=230, squash=1.0, rot=1, s=0.95, off=(-163, -11)),
    'captain': dict(src='8.jpg', chest=(762, 1150), pw=270, squash=1.0, rot=0, s=0.82, off=(-83, 130)),
}


def logo(width):
    """White H mark + HARAAN wordmark lockup, RGBA, `width` px wide (rendered 4x)."""
    k = 4
    cap = 100 * k
    f = ImageFont.truetype(FONT, cap)
    word = 'HARAAN'
    track = int(cap * 0.10)
    ws = [f.getbbox(c)[2] - f.getbbox(c)[0] for c in word]
    ww = sum(ws) + track * (len(word) - 1)
    mh = int(cap * 1.0)          # H mark height = cap height
    mw = int(mh * 0.871)
    gap = int(cap * 0.32)
    im = Image.new('L', (mw + gap + ww + 8, cap + 40), 0)
    d = ImageDraw.Draw(im)
    top = 20
    for poly in H:
        d.polygon([(x * mh, top + y * mh) for x, y in poly], fill=255)
    x = mw + gap
    for c, cw in zip(word, ws):
        bb = f.getbbox(c)
        d.text((x - bb[0], top - bb[1]), c, font=f, fill=255)
        x += cw + track
    im = im.crop(im.getbbox())
    h = round(im.height * width / im.width)
    return im.resize((width, h), Image.LANCZOS)


def print_on_shirt(img, cfg):
    """Screen-print look: ink follows folds (displacement), takes the fabric's
    shading and knit texture, slightly soft edges."""
    rgb = np.asarray(img.convert('RGB')).astype(np.float32) / 255
    lum = rgb @ np.array([.299, .587, .114], np.float32)
    m = logo(cfg['pw'])
    m = m.resize((round(m.width * cfg['squash']), m.height), Image.LANCZOS)
    m = m.rotate(cfg['rot'], resample=Image.BICUBIC, expand=True)
    cx, cy = cfg['chest']
    x0, y0 = cx - m.width // 2, cy - m.height // 2
    mask = np.zeros_like(lum)
    mask[y0:y0 + m.height, x0:x0 + m.width] = np.asarray(m, np.float32) / 255

    # displace the print along the fabric's shading gradient (folds bend it)
    L = Image.fromarray((lum * 255).astype(np.uint8))
    sm = np.asarray(L.filter(ImageFilter.GaussianBlur(6)), np.float32) / 255
    gy, gx = np.gradient(sm)
    amt = 120.0
    yy, xx = np.mgrid[0:lum.shape[0], 0:lum.shape[1]].astype(np.float32)
    sx = np.clip(xx - gx * amt, 0, lum.shape[1] - 1).astype(int)
    sy = np.clip(yy - gy * amt, 0, lum.shape[0] - 1).astype(int)
    mask = mask[sy, sx]
    mask = np.asarray(Image.fromarray((mask * 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(0.7)), np.float32) / 255

    # shading relative to the local average -> folds darken the ink
    local = np.asarray(L.filter(ImageFilter.GaussianBlur(40)), np.float32) / 255
    shade = np.clip(lum / np.maximum(local, 1e-3), 0.55, 1.35)
    # knit texture: high-pass of the fabric
    fine = np.asarray(L.filter(ImageFilter.GaussianBlur(1.5)), np.float32) / 255
    knit = 1 + (lum - fine) * 2.2
    # ink brightness tied to how lit the shirt is here (white ink on a shaded shirt is not paper-white)
    base = np.clip(local / 0.30, 0.55, 1.0)
    ink = np.array([0.93, 0.94, 0.91], np.float32)[None, None, :] * (0.86 * base * shade * knit)[..., None]
    a = (mask * 0.93)[..., None]
    out = rgb * (1 - a) + np.clip(ink, 0, 1) * a
    return Image.fromarray((out * 255).astype(np.uint8))


def cutout(img):
    from rembg import remove, new_session
    s = new_session('isnet-general-use')
    a = remove(img, session=s, only_mask=True)
    return a.point(lambda v: 0 if v < 40 else v)


def film(x):
    """One shared print-film look: S-curve, matte blacks, cool shadows / warm
    highlights, saturation pulled back so skin and the shirt carry the colour."""
    x = np.clip(x, 0, 1)
    x = x * x * (3 - 2 * x) * 0.55 + x * 0.45          # soft S-curve
    l = (x @ np.array([.299, .587, .114]))[..., None]
    x = l + (x - l) * 0.82                              # desaturate
    sh = np.clip(1 - l / 0.45, 0, 1)
    hi = np.clip((l - 0.55) / 0.45, 0, 1)
    x = x + sh * np.array([-0.012, 0.004, 0.022]) + hi * np.array([0.03, 0.012, -0.02])
    x = 0.035 + x * 0.955                               # matte toe
    return np.clip(x, 0, 1)


def grade(img, alpha):
    rgb = np.asarray(img).astype(np.float32) / 255
    a = np.asarray(alpha, np.float32)[..., None] / 255
    h, w = a.shape[:2]
    # background: blur the scene WITHOUT smearing the player into it
    bgw = 1 - a
    def blur(x, r):
        return np.asarray(Image.fromarray((np.clip(x, 0, 1) * 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(r)), np.float32) / 255
    num = np.dstack([blur(rgb[..., c] * bgw[..., 0], 5) for c in range(3)])
    den = blur(bgw[..., 0], 5)[..., None]
    bg = np.where(den > 0.05, num / np.maximum(den, 1e-3), rgb)
    yy = np.mgrid[0:h, 0:w][0].astype(np.float32) / h
    # sky deeper & moodier at the top, ground a touch darker, warm low sun
    sky = np.clip(1 - yy / 0.45, 0, 1)[..., None]
    bg = bg * (0.70 - 0.16 * sky)
    bg = bg * np.array([1.06, 1.0, 0.93]) * (1 - sky) + bg * np.array([0.82, 0.95, 1.12]) * sky
    # player: gentle contrast + warmth, stays truthful
    pl = np.clip((rgb - 0.5) * 1.08 + 0.5 + 0.01, 0, 1) * np.array([1.03, 1.0, 0.97])
    out = bg * (1 - a) + pl * a
    # vignette
    yy, xx = np.mgrid[0:h, 0:w].astype(np.float32)
    r = np.sqrt(((xx - w * .55) / w) ** 2 + ((yy - h * .45) / h) ** 2)
    out = out * np.clip(1.08 - r * 0.7, 0.55, 1)[..., None]
    vig = np.clip(1.08 - r * 0.7, 0.55, 1)[..., None]
    out, pl_only = film(out), film(pl * vig)
    return (Image.fromarray((out * 255).astype(np.uint8)),
            Image.fromarray((pl_only * 255).astype(np.uint8)))


def place(im, cfg, fill=(5, 10, 18)):
    s = cfg['s']
    im = im.resize((round(im.width * s), round(im.height * s)), Image.LANCZOS)
    mode = im.mode
    canvas = Image.new(mode, (W, HH), fill if mode == 'RGB' else 0)
    canvas.paste(im, cfg['off'])
    return canvas


for name, cfg in POSTERS.items():
    src = Image.open(os.path.join(PHOTOS, cfg['src'])).convert('RGB')
    printed = print_on_shirt(src, cfg)
    printed.save(os.path.join(HERE, f'{name}-printed.jpg'), quality=92)
    alpha = cutout(src).filter(ImageFilter.MinFilter(5)).filter(ImageFilter.GaussianBlur(1.2))  # pull the edge in: no bright sky fringe
    full, player = grade(printed, alpha)
    bg = place(full, cfg)
    # extend the sky upward if the photo starts below y=0 (sample the top row)
    oy = cfg['off'][1]
    if oy > 0:
        arr = np.asarray(bg).copy()
        row = arr[oy + 2:oy + 3].astype(np.float32)
        for y in range(oy + 2):
            arr[y] = row * (0.86 + 0.14 * y / max(oy, 1))
        bg = Image.fromarray(arr.astype(np.uint8))
    bg.save(os.path.join(HERE, f'{name}-bg.jpg'), quality=93)
    fg = place(player, cfg).convert('RGBA')
    fg.putalpha(place(alpha, cfg))
    fg.save(os.path.join(HERE, f'{name}-fg.png'))
    print('plates', name)

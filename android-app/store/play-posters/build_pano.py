"""Play Store phone screenshots, v3 — one continuous panorama cut into 8 frames.

Why a panorama: on the store page the frames sit side by side, so a background, a ball's
flight line and phones/cards that cross the cut make the set read as one designed piece
instead of eight copies of one template (the v2 navy+glow set read as "AI / cheap").

Rules kept from earlier rounds (see memory): real phone captures only, real player cutout,
no glows, no emoji / 3D clip-art, no invented numbers (every number on the art is in a capture).

Usage: python build_pano.py        -> ./out-v3/01..08-*.png (1080x1920 RGB) + strip.png
Needs Edge + Pillow. Captures: ./screens/live-*.png (2026-12-18, haraan.app) + keep-*.png (1272x2772, Motorola edge 70 pro).
"""
import json, os, subprocess
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.abspath(os.path.join(HERE, '..', '..'))
U = lambda p: 'file:///' + p.replace('\\', '/')
FONTS = U(os.path.join(ROOT, 'app', 'src', 'main', 'res', 'font'))
LP = U(os.path.join(ROOT, 'store', 'login-posters'))
SCREENS = U(os.path.join(HERE, 'screens'))
H = json.load(open(os.path.join(ROOT, 'store', 'icon-source', 'h_path.json')))
H_D = ' '.join('M' + ' L'.join(f'{x*100:.2f},{y*100:.2f}' for x, y in poly) + ' Z' for poly in H)
# Edge headless stopped writing screenshots (2026-12-18); Chrome headless works.
EDGE = r'C:\Program Files\Google\Chrome\Application\chrome.exe'
PROFILE = r'E:\haraan-build\tmp\chrome-render'
OUT = os.path.join(HERE, 'out-v3')
SW, SH = 1272, 2772
FW, FH, N = 1080, 1920, 8
W = FW * N
INK = '#0B1B4D'
ACC = '#FFD43B'          # one warm accent line per frame (ball-yellow)
BZ = 15                  # bezel

# --- frames: name, headline lines (2nd line = accent), big background mark -------------------
FRAMES = [
    ('01-gully-cricket-live', ['GULLY CRICKET,', 'SCORED LIVE.'], ''),
    ('02-matches-near-you', ['EVERY MATCH', 'NEAR YOU.'], ''),
    ('03-ball-tracking', ['TRACK EVERY BALL', 'WITH ONE PHONE.'], ''),
    ('04-scorecard', ['EVERY RUN', 'ON THE CARD.'], ''),
    ('05-player-profile', ['BUILD YOUR', 'CRICKET CV.'], ''),
    ('06-leaderboard', ['CLIMB YOUR', 'DISTRICT RANK.'], ''),
    ('07-book-a-turf', ['BOOK A TURF.', 'PICK A SLOT.'], ''),
    ('08-events', ['GO OUT', 'THIS WEEKEND.'], ''),
]


def phone(x, y, w, scr, rz=0, ry=0, z=5):
    h = int((w - 2 * BZ) * SH / SW + 2 * BZ)
    return (f'<div class="ph" style="left:{x}px;top:{y}px;width:{w}px;height:{h}px;z-index:{z};'
            f'transform:perspective(2600px) rotateY({ry}deg) rotateZ({rz}deg)">'
            f'<i class="b1"></i><i class="b2"></i><i class="b3"></i>'
            f'<div class="scr"><img src="{SCREENS}/{scr}.png"></div><div class="isl"></div></div>')


def card(x, y, w, scr, crop, rz=0, z=8, r=30):
    cx, cy, cw, ch = crop
    k = w / cw
    return (f'<div class="cd" style="left:{x}px;top:{y}px;width:{w}px;height:{int(ch*k)}px;z-index:{z};'
            f'border-radius:{r}px;transform:rotate({rz}deg);background-image:url({SCREENS}/{scr}.png);'
            f'background-size:{SW*k:.1f}px auto;background-position:{-cx*k:.1f}px {-cy*k:.1f}px"></div>')


def head(i, lines, mark):
    ox = i * FW
    t = ''.join(f'<span class="{"a" if j == 1 else ""}">{l}</span>' for j, l in enumerate(lines))
    big = f'<div class="mk" style="left:{ox}px">{mark}</div>' if mark else ''
    return f'<h1 style="left:{ox+84}px">{t}</h1>{big}'


def flight():
    """The ball's flight: dashed arcs bouncing once per frame, crossing every cut."""
    d, x0, y0 = [], -200, 560
    d.append(f'M{x0},{y0}')
    pts = []
    for i in range(N + 1):
        bx = i * FW + 520 + (90 if i % 2 else -60)
        by = 640 + (40 if i % 2 else 0)
        pts.append((bx, by))
    px, py = x0, y0
    for bx, by in pts:
        mx = (px + bx) / 2
        d.append(f'Q{mx:.0f},{min(py, by) - 260} {bx},{by}')
        px, py = bx, by
    rings = ''.join(f'<ellipse cx="{bx}" cy="{by}" rx="30" ry="9" fill="none" stroke="#fff" stroke-opacity=".55" stroke-width="3"/>'
                    f'<ellipse cx="{bx}" cy="{by}" rx="56" ry="17" fill="none" stroke="#fff" stroke-opacity=".22" stroke-width="2"/>'
                    for bx, by in pts)
    return (f'<svg class="fl" width="{W}" height="{FH}"><path d="{" ".join(d)}" fill="none" stroke="#fff" '
            f'stroke-opacity=".7" stroke-width="5" stroke-dasharray="1 18" stroke-linecap="round"/>{rings}</svg>')


def pitch():
    """A pitch strip seen from above, snaking through the whole set: lighter turf band, edge lines,
    popping/bowling creases. Only background crosses a cut, never UI."""
    pts = [(-300, 1500), (700, 900), (1700, 1300), (2700, 800), (3800, 1250), (4800, 850),
           (5900, 1300), (6900, 850), (8000, 1250), (9000, 900)]
    d = 'M' + ' '.join(f'{x},{y}' for x, y in pts)
    cre = ''
    for x, y in pts[1:-1]:
        cre += (f'<g transform="translate({x},{y})"><line x1="-150" y1="-60" x2="150" y2="60" stroke="#fff" '
                f'stroke-opacity=".3" stroke-width="5"/></g>')
    return (f'<svg class="band" width="{W}" height="{FH}"><path d="{d}" fill="none" stroke="#fff" stroke-opacity=".09" '
            f'stroke-width="440" stroke-linejoin="round"/><path d="{d}" fill="none" stroke="#fff" stroke-opacity=".2" '
            f'stroke-width="3" stroke-linejoin="round" transform="translate(0,-205)"/><path d="{d}" fill="none" stroke="#fff" '
            f'stroke-opacity=".2" stroke-width="3" stroke-linejoin="round" transform="translate(0,205)"/></svg>')


def body():
    c = []
    for i, (_, lines, mark) in enumerate(FRAMES):
        c.append(head(i, lines, mark))
    o = lambda i: i * FW
    cut = lambda f, x, y, w, z=3, m=88: (f'<img class="pl" src="{LP}/src/{f}" style="left:{x}px;top:{y}px;width:{w}px;z-index:{z};'
                                       f'-webkit-mask-image:linear-gradient(180deg,#000 {m-26}%,transparent {m}%)">')
    # 1 - hero: real player + the match screen + its scorebug
    c.append(cut('c-captain-nat.png', -40, 600, 760))
    c.append(phone(490, 560, 560, 'live-commentary', rz=6, z=4))
    c.append(card(60, 1440, 800, 'live-commentary', (30, 345, 1212, 365), rz=-3, z=9))
    c.append(card(150, 1700, 780, 'live-commentary', (40, 2190, 1200, 215), rz=2, z=9, r=26))
    # 2 - ActionBoard: the matches played near you
    c.append(phone(o(1) + 360, 560, 650, 'live-finished', rz=-5, ry=10))
    c.append(card(o(1) + 50, 1140, 800, 'live-finished', (42, 860, 1188, 580), rz=2.5))
    # 3 - ball tracking: the batter, the phone that filmed him, the speed readout
    c.append(cut('c-bat-nat.png', o(2) + 10, 650, 570, 3, 92))
    c.append(phone(o(2) + 420, 540, 620, 'keep-balltrack', rz=7, ry=-6))
    c.append(card(o(2) + 60, 1500, 940, 'keep-balltrack', (42, 1860, 1188, 320), rz=-2, r=26))
    # 4 - scorecard: commentary + scorecard fanned, batting card on top
    c.append(phone(o(3) + 90, 640, 560, 'live-commentary', rz=-9, z=4))
    c.append(phone(o(3) + 440, 560, 600, 'live-scorecard', rz=6, z=5))
    c.append(card(o(3) + 70, 1180, 760, 'live-scorecard', (42, 1250, 1188, 790), rz=-2))
    # 5 - player profile: showcase + recent form
    c.append(phone(o(4) + 330, 560, 660, 'live-sai', rz=5))
    c.append(card(o(4) + 50, 1600, 860, 'live-sai', (42, 2290, 1188, 420), rz=-2.5))
    # 6 - leaderboard
    c.append(phone(o(5) + 80, 600, 620, 'live-district', rz=-5, ry=6))
    c.append(card(o(5) + 200, 1120, 820, 'live-district', (45, 990, 1182, 975), rz=2))
    # 7 - turf + slot: slot grid and the booking it makes
    c.append(phone(o(6) + 120, 580, 660, 'live-slots', rz=-5, ry=-6))
    c.append(card(o(6) + 120, 1390, 900, 'live-slots', (40, 1730, 1192, 330), rz=2.5, r=26))
    c.append(card(o(6) + 190, 1690, 840, 'live-slots', (40, 2230, 1192, 245), rz=-2, r=24))
    # 8 - events (2 Dec demo capture: live events are third-party posters)
    c.append(phone(o(7) + 380, 560, 640, 'keep-eventdetail', rz=6))
    c.append(card(o(7) + 50, 900, 560, 'keep-events', (108, 1155, 1014, 1350), rz=-4))
    return ''.join(c)


CSS = r'''
@font-face{font-family:BCN;src:url(__LP__/fonts/BarlowCondensed-Black.ttf);font-weight:900}
@font-face{font-family:BCN;src:url(__LP__/fonts/BarlowCondensed-SemiBold.ttf);font-weight:600}
@font-face{font-family:J;src:url(__F__/plusjakartasans_bold.ttf);font-weight:700}
html,body{margin:0;width:__W__px;height:1920px;overflow:hidden}
body{position:relative;font-family:J,sans-serif;color:#fff;
 background:linear-gradient(100deg,#1640C8 0%,#1F52E6 22%,#1A47D4 45%,#2457EE 70%,#1B49D8 100%)}
.band{position:absolute;left:0;top:0}
.fl{position:absolute;left:0;top:0;z-index:2}
.mk{position:absolute;top:760px;width:1080px;text-align:center;font-family:BCN;font-weight:900;font-size:560px;line-height:1;
 color:transparent;-webkit-text-stroke:3px rgba(255,255,255,.16);letter-spacing:-.02em;z-index:1}
h1{position:absolute;top:118px;margin:0;font-family:BCN;font-weight:900;font-size:128px;line-height:.9;
 text-transform:uppercase;letter-spacing:-.005em;z-index:10;max-width:940px}
h1 span{display:block}
h1 .a{color:__ACC__}
.ph{position:absolute;box-sizing:border-box;padding:__BZ__px;border-radius:92px;
 background:linear-gradient(150deg,#4b515d,#1b1e24 30%,#0d0f13 70%,#343944);
 box-shadow:inset 0 0 0 2px #5a606d,inset 0 0 0 5px #0d0f13,-30px 60px 90px rgba(6,16,60,.45),0 20px 40px rgba(6,16,60,.35)}
.ph .scr{width:100%;height:100%;border-radius:78px;overflow:hidden;background:#fff}
.ph .scr img{width:100%;display:block}
.ph .isl{position:absolute;top:30px;left:50%;width:30px;height:30px;margin-left:-15px;border-radius:50%;background:#05070d}
.ph i{position:absolute;right:-5px;width:6px;border-radius:3px;background:#2a2e36}
.ph .b1{top:250px;height:120px}.ph .b2{top:420px;height:190px}.ph .b3{display:none}
.cd{position:absolute;background-repeat:no-repeat;background-color:#fff;
 box-shadow:0 0 0 1.5px rgba(255,255,255,.9),0 40px 80px rgba(6,16,60,.45),0 8px 20px rgba(6,16,60,.25)}
.pl{position:absolute;z-index:3;-webkit-mask-image:linear-gradient(180deg,#000 62%,transparent 88%)}
.grain{position:absolute;inset:0;opacity:.09;mix-blend-mode:overlay;z-index:20;pointer-events:none}
'''


def html():
    css = (CSS.replace('__LP__', LP).replace('__F__', FONTS).replace('__W__', str(W))
           .replace('__ACC__', ACC).replace('__BZ__', str(BZ)))
    grain = (f'<svg class="grain" width="{W}" height="{FH}"><filter id="n"><feTurbulence type="fractalNoise" baseFrequency=".85" '
             'numOctaves="2" stitchTiles="stitch"/><feColorMatrix values="0 0 0 0 .5 0 0 0 0 .5 0 0 0 0 .5 0 0 0 1 0"/></filter>'
             '<rect width="100%" height="100%" filter="url(#n)"/></svg>')
    return f'<!doctype html><html><head><meta charset="utf-8"><style>{css}</style></head><body>{pitch()}{flight()}{body()}{grain}</body></html>'


def main():
    os.makedirs(OUT, exist_ok=True)
    tmp = os.path.join(HERE, '_r-pano.html')
    open(tmp, 'w', encoding='utf-8').write(html())
    png = os.path.join(OUT, '_pano.png')
    subprocess.run([EDGE, '--headless=new', '--disable-gpu', '--user-data-dir=' + PROFILE, '--hide-scrollbars', '--force-device-scale-factor=1',
                    f'--window-size={W},{FH}', '--virtual-time-budget=6000', '--allow-file-access-from-files',
                    f'--screenshot={png}', U(tmp)], capture_output=True)
    os.remove(tmp)
    pano = Image.open(png).convert('RGB')
    assert pano.size == (W, FH), pano.size
    for i, (name, *_) in enumerate(FRAMES):
        pano.crop((i * FW, 0, (i + 1) * FW, FH)).save(os.path.join(OUT, f'{name}.png'))
        print('wrote', name)
    # preview strip with store-like gaps
    s = 0.25
    strip = Image.new('RGB', (int(W * s) + 12 * (N - 1), int(FH * s)), 'white')
    for i in range(N):
        f = pano.crop((i * FW, 0, (i + 1) * FW, FH)).resize((int(FW * s), int(FH * s)), Image.LANCZOS)
        strip.paste(f, (i * (int(FW * s) + 12), 0))
    strip.save(os.path.join(OUT, 'strip.png'))
    os.remove(png)


if __name__ == '__main__':
    main()

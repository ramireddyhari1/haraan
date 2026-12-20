"""YouTube thumbnails for the Haraan "How to" series — 1280x720.

Usage: python build.py            # all five
       python build.py 01 04      # some
Needs Microsoft Edge (headless) and Pillow. Output: ./out/ep0N-<name>.png

Same visual language as the Play Store frames in ../../../android-app/store/play-posters:
Barlow Condensed Black headline, Haraan blue, one real phone, one enlarged crop of the
part that matters, film grain. No glows, no 3D tilt, no icon tiles.

Drop a cut-out photo of the host at ./src/host.png and every frame re-lays itself with
the host on the left — that matches the host-beside-phone format of the videos. Without
it you get the clean phone-only layout.
"""
import json, os, subprocess, sys
from PIL import Image, ImageEnhance

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.abspath(os.path.join(HERE, '..', '..', '..'))
APP = os.path.join(ROOT, 'android-app')
U = lambda p: 'file:///' + os.path.abspath(p).replace('\\', '/')
FONTS = U(os.path.join(APP, 'app', 'src', 'main', 'res', 'font'))
LPF = U(os.path.join(APP, 'store', 'login-posters', 'fonts'))
H = json.load(open(os.path.join(APP, 'store', 'icon-source', 'h_path.json')))
H_D = ' '.join('M' + ' L'.join(f'{x*100:.2f},{y*100:.2f}' for x, y in poly) + ' Z' for poly in H)
EDGE = r'C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe'
OUT = os.path.join(HERE, 'out')
CACHE = os.path.join(HERE, '_screens')
HOST = os.path.join(HERE, 'src', 'host.png')

W, HGT = 1280, 720
SW, SH = 1272, 2772              # the bundled captures are Motorola edge 70 pro frames;
                                 # a fresh capture from any phone is measured instead
BLUE = '#5B8CFF'

SCREENS = {
    'actionboard': os.path.join(APP, 'store', 'play-posters', 'screens', 'keep-actionboard.png'),
    'profile':     os.path.join(ROOT, '.claude-shots', 'career-v2', '1-profile.png'),
    # No capture of the scorer KEYPAD exists yet. Take one mid-over (keypad visible,
    # a few balls in the over strip) and save it as ./src/scorer.png — the override
    # below picks it up and this falls away.
    'scorer':      os.path.join(APP, 'store', 'play-posters', 'screens', 'keep-live.png'),
    'balltrack':   os.path.join(APP, 'store', 'play-posters', 'screens', 'keep-balltrack.png'),
}
# paused.png was captured with a bottom sheet open, so the screen behind it is scrimmed.
# Lift it back so the scorebug reads at thumbnail size.
BRIGHTEN = {}

# id, screen, EP, [headline lines], blue line index, sub-line, crop (x,y,w,h) in capture px
FRAMES = [
    ('ep01-actionboard',  'actionboard', '01', ['WHERE IS THE', 'ACTIONBOARD?'], 1,
     'TWO TAPS FROM THE HOME SCREEN', (42, 220, 1188, 380)),
    ('ep02-profile',      'profile',     '02', ['MAKE YOUR', 'PLAYER PROFILE'],  1,
     'THREE STEPS · TWO MINUTES', (0, 180, 1272, 580)),
    ('ep03-create-match', 'actionboard', '03', ['CREATE A', 'GULLY MATCH'],      1,
     'SIX OVERS · TENNIS BALL · LIVE', (790, 212, 436, 118)),
    ('ep04-scoring',      'scorer',      '04', ['SCORE EVERY', 'SITUATION'],     1,
     'WIDES · NO-BALLS · WD+1 · RUN OUTS', (24, 1236, 1224, 214)),
    ('ep05-ball-tracking','balltrack',   '05', ['BALL TRACKING', 'ON A PHONE'],  0,
     'SPEED · PITCH MAP · 3D REPLAY', (60, 1840, 1150, 250)),
]

HEAD = '''<!doctype html><html><head><meta charset="utf-8"><style>
@font-face{font-family:BCN;src:url(__LPF__/BarlowCondensed-Black.ttf);font-weight:900}
@font-face{font-family:BCN;src:url(__LPF__/BarlowCondensed-Medium.ttf);font-weight:500}
@font-face{font-family:J;src:url(__F__/plusjakartasans_bold.ttf);font-weight:700}
@font-face{font-family:J;src:url(__F__/plusjakartasans_medium.ttf);font-weight:500}
*{margin:0;padding:0;box-sizing:border-box}
html,body{width:1280px;height:720px;overflow:hidden;font-family:J,sans-serif;color:#F2F5FF;
 background:radial-gradient(760px 560px at 300px 120px,rgba(37,99,235,.34),transparent 72%),
            radial-gradient(620px 460px at 1080px 640px,rgba(37,99,235,.14),transparent 70%),#05070D}
.grain{position:absolute;inset:0;opacity:.10;mix-blend-mode:overlay;pointer-events:none}
.kick{position:absolute;left:__L__px;top:54px;display:flex;align-items:center;gap:14px;
 font-family:BCN;font-weight:500;font-size:23px;letter-spacing:.42em;color:rgba(230,236,255,.72)}
.kick svg{width:20px;height:24px}
.kick i{display:inline-block;width:38px;height:2px;background:__BLUE__}
h1{position:absolute;left:__L__px;top:148px;width:__TW__px;font-family:BCN;font-weight:900;
 font-size:__FS__px;line-height:.88;letter-spacing:-.005em;text-transform:uppercase;
 text-shadow:0 18px 44px rgba(0,0,0,.6)}
h1 span{display:block}
h1 .b{color:__BLUE__}
.sub{position:absolute;left:__L__px;width:__TW__px;font-family:BCN;font-weight:500;font-size:30px;
 letter-spacing:.22em;text-transform:uppercase;color:rgba(230,236,255,.70)}
.ep{position:absolute;left:__L__px;bottom:52px;width:__TW__px;border-top:2px solid rgba(242,245,255,.30);
 padding-top:16px;display:flex;align-items:baseline;gap:18px;
 font-family:BCN;font-weight:500;font-size:27px;letter-spacing:.34em;color:rgba(230,236,255,.74)}
.ep b{font-family:BCN;font-weight:900;font-size:40px;letter-spacing:.02em;color:__BLUE__}
.phone{position:absolute;border-radius:__PR__px;padding:__BZ__px;
 background:linear-gradient(145deg,#3a3f4a,#15181e 35%,#0c0e12 70%,#2a2e36);
 box-shadow:inset 0 0 0 2px #4a505c,0 40px 90px rgba(0,0,0,.75)}
.phone .scr{width:100%;height:100%;border-radius:__SR__px;overflow:hidden;position:relative;background:#fff}
.phone .scr img{width:100%;display:block}
.phone .isl{position:absolute;top:12px;left:50%;width:14px;height:14px;margin-left:-7px;border-radius:7px;background:#05070D}
.dim{position:absolute;inset:0;background:rgba(5,7,13,.18)}
.bo{position:absolute;border-radius:20px;background-repeat:no-repeat;
 box-shadow:0 2px 0 rgba(255,255,255,.55) inset,0 34px 64px rgba(0,0,0,.6),0 8px 20px rgba(0,0,0,.4)}
.host{position:absolute;left:-30px;bottom:0;height:720px;
 -webkit-mask-image:linear-gradient(180deg,#000 72%,transparent 97%)}
</style></head><body>'''

GRAIN = ('<svg class="grain" width="1280" height="720"><filter id="n"><feTurbulence type="fractalNoise" '
         'baseFrequency=".8" numOctaves="2" stitchTiles="stitch"/><feColorMatrix values="0 0 0 0 .5 0 0 0 0 .5 '
         '0 0 0 0 .5 0 0 0 1 0"/></filter><rect width="100%" height="100%" filter="url(#n)"/></svg>')
HMARK = f'<svg viewBox="0 0 87.1 100"><path fill="#fff" d="{H_D}"/></svg>'

PW, BZ = 318, 7                  # phone width / bezel
S = (PW - 2 * BZ) / SW           # screen scale inside the phone
PX = W - PW - 52                 # phone x
PTOP = 44                        # phone bleeds off the bottom edge
WARN = []                        # stale-capture notes collected while rendering


# The bundled captures and the day the screen they show last changed in git. A capture
# older than its screen is showing UI the app no longer has, so build.py says so.
STALE = {
    'actionboard': ('2026-12-02', '2026-12-08', 'subtle corners instead of pills and big radii'),
    'profile':     ('2026-12-05', '2026-12-08', 'Recent form, match history and photo changes'),
    'scorer':      ('2026-12-02', '2026-12-07', 'no keypad capture exists; this is the match screen'),
}


def screen_url(key):
    """Cache a (possibly brightened) copy of the capture next to this script.

    A fresh capture dropped at ./src/<key>.png always wins over the default above, so
    swapping in a better screen is one file, no code change.
    """
    os.makedirs(CACHE, exist_ok=True)
    dst = os.path.join(CACHE, key + '.png')
    override = os.path.join(HERE, 'src', key + '.png')
    src = override if os.path.exists(override) else SCREENS[key]
    if override != src and key in STALE:
        shot, changed, what = STALE[key]
        WARN.append(f'  {key:<12} capture {shot} < screen changed {changed} - {what}')
    if not os.path.exists(dst) or os.path.getmtime(dst) < os.path.getmtime(src):
        im = Image.open(src).convert('RGB')
        if key in BRIGHTEN:
            im = ImageEnhance.Brightness(im).enhance(BRIGHTEN[key])
        im.save(dst)
    return U(dst)


def head(left, textw, fontsize):
    return (HEAD.replace('__LPF__', LPF).replace('__F__', FONTS).replace('__BLUE__', BLUE)
            .replace('__L__', str(left)).replace('__TW__', str(textw)).replace('__FS__', str(fontsize))
            .replace('__BZ__', str(BZ)).replace('__PR__', '30').replace('__SR__', '24'))


def frame(fid, key, ep, lines, blue, sub, crop):
    url = screen_url(key)
    sw, sh = Image.open(os.path.join(CACHE, key + '.png')).size
    s = (PW - 2 * BZ) / sw
    has_host = os.path.exists(HOST)
    left, textw, fs = (396, 452, 82) if has_host else (64, 648, 100)

    ph_h = int(sh * s + 2 * BZ)
    phone = (f'<div class="phone" style="left:{PX}px;top:{PTOP}px;width:{PW}px;height:{ph_h}px">'
             f'<div class="scr"><img src="{url}"><div class="dim"></div></div><div class="isl"></div></div>')

    x, y, w, h = crop
    bw = 430
    k = bw / w
    bh = int(h * k)
    bx, by = PX - bw + 104, HGT - bh - 92
    bo = (f'<div class="bo" style="left:{bx}px;top:{by}px;width:{bw}px;height:{bh}px;'
          f'background-image:url({url});background-size:{sw*k:.1f}px auto;'
          f'background-position:{-x*k:.1f}px {-y*k:.1f}px"></div>')

    host = f'<img class="host" src="{U(HOST)}">' if has_host else ''
    title = ''.join(f'<span class="{"b" if i == blue else ""}">{l}</span>' for i, l in enumerate(lines))
    subtop = 148 + int(len(lines) * fs * 0.88) + 34
    body = (host
            + f'<div class="kick">{HMARK}<span>HARAAN</span><i></i><span>HOW TO</span></div>'
            + f'<h1>{title}</h1>'
            + f'<div class="sub" style="top:{subtop}px">{sub}</div>'
            + f'<div class="ep"><b>EP {ep}</b><span>HARAAN.APP</span></div>'
            + phone + bo + GRAIN)
    return head(left, textw, fs) + body + '</body></html>'


def render(fid, html):
    tmp = os.path.join(HERE, f'_r-{fid}.html')
    open(tmp, 'w', encoding='utf-8').write(html)
    os.makedirs(OUT, exist_ok=True)
    png = os.path.join(OUT, f'{fid}.png')
    subprocess.run([EDGE, '--headless=new', '--disable-gpu', '--hide-scrollbars',
                    '--force-device-scale-factor=1', f'--window-size={W},{HGT}',
                    '--virtual-time-budget=4000', '--allow-file-access-from-files',
                    f'--screenshot={png}', U(tmp)], capture_output=True)
    os.remove(tmp)
    Image.open(png).convert('RGB').save(png)
    print('wrote', os.path.relpath(png, HERE))


if __name__ == '__main__':
    want = sys.argv[1:]
    for f in FRAMES:
        if not want or f[0][2:4] in want:
            render(f[0], frame(*f))
    if WARN:
        print(chr(10) + 'STALE CAPTURES - these thumbnails show UI the app no longer has:')
        for line in sorted(set(WARN)):
            print(line)
        print(chr(10) + 'Fix: put the phone on that screen and run  .' + chr(92) + 'capture.ps1 <key>  then build.py again.')
        print('     .' + chr(92) + 'capture.ps1  with no argument lists what each screen should show.')

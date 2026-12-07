"""Play Store phone screenshots in the Gully Series poster language (see ../login-posters).

Usage: python build.py            # all
       python build.py 01 03      # some
Screens in ./screens are real captures from a Motorola edge 70 pro (1272x2772).
Each frame = kicker + condensed headline + a real phone + the key part of the same
screen enlarged ("breakout") so it is readable at store-thumbnail size. No glows,
no icon tiles. Output: ./out/NN-name.png, 1080x1920 RGB. Needs Edge + Pillow.
"""
import json, os, subprocess, sys
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.abspath(os.path.join(HERE, '..', '..'))
U = lambda p: 'file:///' + p.replace('\\', '/')
FONTS = U(os.path.join(ROOT, 'app', 'src', 'main', 'res', 'font'))
LP = U(os.path.join(ROOT, 'store', 'login-posters'))
SCREENS = U(os.path.join(HERE, 'screens'))
H = json.load(open(os.path.join(ROOT, 'store', 'icon-source', 'h_path.json')))
H_D = ' '.join('M' + ' L'.join(f'{x*100:.2f},{y*100:.2f}' for x, y in poly) + ' Z' for poly in H)
EDGE = r'C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe'
OUT = os.path.join(HERE, 'out')
SW, SH = 1272, 2772            # capture size
BLUE = '#5B8CFF'

# phone geometry
PW, BZ = 840, 16
PX = (1080 - PW) // 2
S = (PW - 2 * BZ) / SW         # screen scale inside phone

# id, screen, kicker, [line1, line2], blue word index (line, word), sub, breakout crop (x,y,w,h in capture px) | None, phone top
FRAMES = [
    ('02-ball-tracking', 'balltrack', 'BALL TRACKING', ['ONE PHONE.', 'EVERY BALL.'], 1, 'Speed, pitch and a 3D replay of every delivery.', (42, 1860, 1188, 320), 610, 1645),
    ('02-actionboard', 'actionboard', 'ACTIONBOARD', ['EVERY MATCH', 'NEAR YOU'], 1, 'Cricket, football, badminton and more, live from local grounds.', (48, 864, 1176, 540), 610),
    ('03-live-match', 'live', 'LIVE SCORES', ['BALL BY BALL.', 'AS IT HAPPENS.'], 1, 'Live commentary and the scorebug, straight from the scorer.', (42, 354, 1188, 732), 610),
    ('04-scorecard', 'scorecard', 'SCORECARD', ['THE FULL', 'SCORECARD.'], 1, 'Batting, bowling and extras for every innings.', (42, 1296, 1188, 860), 610, 1130),
    ('05-leaderboard', 'leaderboard', 'LEADERBOARDS', ['TOP YOUR', 'DISTRICT.'], 1, 'Every scored match counts towards your district and state rank.', (42, 765, 1188, 750), 610, 1020),
    ('06-venues', 'pulse2', 'TURFS · COURTS', ['BOOK THE TURF', 'TONIGHT.'], 1, 'Turfs, nets and courts near you, with real prices.', (42, 1905, 1230, 830), 610, 1060),
    ('07-slots', 'slots', 'SLOT BOOKING', ['PICK A SLOT.', 'PLAY.'], 1, 'See open times for every court and book in a tap.', (42, 1665, 1188, 330), 610, 1330),
    ('08-events', 'events', 'EVENTS', ['GO OUT', 'THIS WEEKEND.'], 1, 'Concerts, comedy, workshops and sports events in your city.', (108, 1155, 1014, 1350), 610, 900, 760),
]

HEAD = r'''<!doctype html><html><head><meta charset="utf-8"><style>
@font-face{font-family:BCN;src:url(__LP__/fonts/BarlowCondensed-Black.ttf);font-weight:900}
@font-face{font-family:BCN;src:url(__LP__/fonts/BarlowCondensed-Medium.ttf);font-weight:500}
@font-face{font-family:J;src:url(__F__/plusjakartasans_medium.ttf);font-weight:500}
@font-face{font-family:J;src:url(__F__/plusjakartasans_bold.ttf);font-weight:700}
html,body{margin:0;width:1080px;height:1920px;overflow:hidden;background:#05070D}
body{position:relative;color:#F2F5FF;font-family:J,sans-serif;
 background:radial-gradient(900px 640px at 540px 300px,rgba(37,99,235,.30),transparent 70%),
            radial-gradient(700px 500px at 540px 1500px,rgba(37,99,235,.10),transparent 70%),#05070D}
.grain{position:absolute;inset:0;opacity:.10;mix-blend-mode:overlay;pointer-events:none}
.kick{position:absolute;left:0;right:0;top:92px;display:flex;justify-content:center;align-items:center;gap:16px;
 font-family:BCN;font-weight:500;font-size:28px;letter-spacing:.42em;color:rgba(230,236,255,.72)}
.kick svg{width:24px;height:28px}
.kick i{display:inline-block;width:44px;height:2px;background:BLUE}
h1{position:absolute;left:0;right:0;top:150px;margin:0;text-align:center;font-family:BCN;font-weight:900;
 font-size:150px;line-height:.92;letter-spacing:-.005em;text-transform:uppercase}
h1 span{display:block}
h1 .b{color:BLUE}
.sub{position:absolute;left:120px;right:120px;top:452px;text-align:center;font-size:31px;line-height:1.35;font-weight:500;color:rgba(230,236,255,.66)}
.phone{position:absolute;border-radius:96px;padding:__BZ__px;box-sizing:border-box;
 background:linear-gradient(145deg,#3a3f4a,#15181e 35%,#0c0e12 70%,#2a2e36);
 box-shadow:inset 0 0 0 2px #4a505c,0 60px 120px rgba(0,0,0,.7)}
.phone .scr{width:100%;height:100%;border-radius:80px;overflow:hidden;position:relative;background:#fff}
.phone .scr img{width:100%;display:block}
.phone .isl{position:absolute;top:30px;left:50%;width:34px;height:34px;margin-left:-17px;border-radius:17px;background:#05070D}
.dim{position:absolute;inset:0;background:rgba(5,7,13,.28)}
.bo{position:absolute;border-radius:34px;background-repeat:no-repeat;
 box-shadow:0 2px 0 rgba(255,255,255,.6) inset,0 50px 90px rgba(0,0,0,.55),0 10px 30px rgba(0,0,0,.35)}
</style></head><body>'''

GRAIN = ('<svg class="grain" width="1080" height="1920"><filter id="n"><feTurbulence type="fractalNoise" baseFrequency=".8" '
         'numOctaves="2" stitchTiles="stitch"/><feColorMatrix values="0 0 0 0 .5 0 0 0 0 .5 0 0 0 0 .5 0 0 0 1 0"/></filter>'
         '<rect width="100%" height="100%" filter="url(#n)"/></svg>')
HMARK = f'<svg viewBox="0 0 87.1 100"><path fill="#fff" d="{H_D}"/></svg>'


def head():
    return (HEAD.replace('__LP__', LP).replace('__F__', FONTS).replace('BLUE', BLUE).replace('__BZ__', str(BZ)))


def phone(scr, top, dim):
    h = int(SH * S + 2 * BZ)
    return (f'<div class="phone" style="left:{PX}px;top:{top}px;width:{PW}px;height:{h}px">'
            f'<div class="scr"><img src="{SCREENS}/keep-{scr}.png">{"<div class=dim></div>" if dim else ""}</div><div class="isl"></div></div>')


def breakout(scr, crop, top, bt=None, width=980):
    x, y, w, h = crop
    k = width / w
    # vertical: centre the enlarged crop on where that region sits inside the phone, unless pinned
    if bt is None:
        bt = int(top + BZ + (y + h / 2) * S - h * k / 2)
    left = (1080 - width) // 2
    return (f'<div class="bo" style="left:{left}px;top:{bt}px;width:{width}px;height:{int(h*k)}px;'
            f'background-image:url({SCREENS}/keep-{scr}.png);background-size:{SW*k:.1f}px auto;'
            f'background-position:{-x*k:.1f}px {-y*k:.1f}px"></div>')


def frame(f):
    pid, scr, kick, lines, blue, sub, crop, top, *rest = f
    t = ''.join(f'<span class="{"b" if i == blue else ""}">{l}</span>' for i, l in enumerate(lines))
    body = (f'<div class="kick">{HMARK}<span>{kick}</span></div><h1>{t}</h1><div class="sub">{sub}</div>'
            + phone(scr, top, crop is not None) + (breakout(scr, crop, top, *rest) if crop else '') + GRAIN)
    return head() + body + '</body></html>'


def hero():
    x, y, w, h = (42, 354, 1188, 732)      # live scorebug
    k = 900 / w
    card = (f'<div class="bo" style="left:90px;top:1170px;width:900px;height:{int(h*k)}px;'
            f'background-image:url({SCREENS}/keep-live.png);background-size:{SW*k:.1f}px auto;background-position:{-x*k:.1f}px {-y*k:.1f}px"></div>')
    body = f'''
<style>
.pl{{position:absolute;left:150px;top:150px;width:780px;-webkit-mask-image:linear-gradient(180deg,#000 50%,transparent 76%)}}
.word{{position:absolute;left:0;right:0;top:150px;text-align:center;display:flex;justify-content:center;align-items:center;gap:22px;
 font-family:BCN;font-weight:500;font-size:30px;letter-spacing:.5em;color:rgba(230,236,255,.75)}}
.word svg{{width:30px;height:34px}}
.top{{position:absolute;left:0;right:0;top:86px;text-align:center;font-family:BCN;font-weight:500;font-size:26px;letter-spacing:.5em;color:rgba(230,236,255,.55)}}
.big{{position:absolute;left:0;right:0;top:790px;text-align:center;font-family:BCN;font-weight:900;font-size:160px;line-height:.9;
 text-transform:uppercase;text-shadow:0 20px 50px rgba(0,0,0,.6)}}
.big span{{display:block}} .big .b{{color:{BLUE}}}
.foot{{position:absolute;left:0;right:0;top:1800px;display:flex;justify-content:center;gap:34px;font-family:BCN;font-weight:500;font-size:28px;letter-spacing:.32em;color:rgba(230,236,255,.75)}}
.foot b{{color:{BLUE};font-weight:500}}
</style>
<div class="top">THE GULLY SERIES</div>
<img class="pl" src="{LP}/src/c-captain-night.png">
<div class="big"><span>GULLY CRICKET,</span><span class="b">SCORED LIVE.</span></div>
{card}
<div class="foot"><span>LIVE SCORES</span><b>·</b><span>TURFS</span><b>·</b><span>EVENTS</span></div>
<div class="word" style="top:auto;bottom:40px;display:none"></div>
{GRAIN}'''
    return head() + body + '</body></html>'


def player():
    """Second hero: real player cutout (src/nagi-cutout.png) + leaderboard breakout."""
    x, y, w, h = (42, 765, 1188, 750)      # leaderboard top rows
    k = 900 / w
    card = (f'<div class="bo" style="left:90px;top:1190px;width:900px;height:{int(h*k)}px;'
            f'background-image:url({SCREENS}/keep-leaderboard.png);background-size:{SW*k:.1f}px auto;background-position:{-x*k:.1f}px {-y*k:.1f}px"></div>')
    src = U(os.path.join(HERE, 'src', 'nagi-cutout.png'))
    body = f'''
<style>
.pl{{position:absolute;left:30px;top:140px;width:820px;-webkit-mask-image:linear-gradient(180deg,#000 46%,transparent 66%)}}
.top{{position:absolute;left:0;right:0;top:86px;display:flex;justify-content:center;align-items:center;gap:18px;
 font-family:BCN;font-weight:500;font-size:26px;letter-spacing:.5em;color:rgba(230,236,255,.6)}}
.top svg{{width:22px;height:26px}}
.big{{position:absolute;left:0;right:0;top:820px;text-align:center;font-family:BCN;font-weight:900;font-size:168px;line-height:.9;
 text-transform:uppercase;text-shadow:0 20px 50px rgba(0,0,0,.6)}}
.big span{{display:block}} .big .b{{color:{BLUE}}}
.foot{{position:absolute;left:0;right:0;top:1810px;display:flex;justify-content:center;gap:34px;font-family:BCN;font-weight:500;font-size:28px;letter-spacing:.32em;color:rgba(230,236,255,.75)}}
.foot b{{color:{BLUE};font-weight:500}}
</style>
<div class="top">{HMARK}<span>THE GULLY SERIES</span></div>
<img class="pl" src="{src}">
<div class="big"><span>PLAY GULLY.</span><span class="b">GET RANKED.</span></div>
{card}
<div class="foot"><span>DISTRICT</span><b>·</b><span>STATE</span><b>·</b><span>INDIA</span></div>
{GRAIN}'''
    return head() + body + '</body></html>'


def render(pid, html):
    tmp = os.path.join(HERE, f'_r-{pid}.html')
    open(tmp, 'w', encoding='utf-8').write(html)
    os.makedirs(OUT, exist_ok=True)
    png = os.path.join(OUT, f'{pid}.png')
    subprocess.run([EDGE, '--headless=new', '--disable-gpu', '--hide-scrollbars', '--force-device-scale-factor=1',
                    '--window-size=1080,1920', '--virtual-time-budget=4000', '--allow-file-access-from-files',
                    f'--screenshot={png}', U(tmp)], capture_output=True)
    os.remove(tmp)
    Image.open(png).convert('RGB').save(png)
    print('wrote', pid)


if __name__ == '__main__':
    want = sys.argv[1:]
    for old in os.listdir(OUT) if os.path.isdir(OUT) else []:
        if not want:
            os.remove(os.path.join(OUT, old))
    if not want or '01' in want:
        render('01-gully-cricket-live', hero())
    if not want or '09' in want:
        render('09-player-ranked', player())
    for f in FRAMES:
        if not want or f[0][:2] in want:
            render(f[0], frame(f))

"""Instagram feed poster (1080x1350): creator-voice explainer for Haraan.

Usage: python build.py   -> out/haraan-ap-answer.png
Real screens only (../.claude-shots + play-posters/screens), real player cutout
from login-posters. Rendered with headless Edge, same as play-posters/build.py.
"""
import json, os, subprocess
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
STORE = os.path.abspath(os.path.join(HERE, '..'))
REPO = os.path.abspath(os.path.join(STORE, '..', '..'))
U = lambda p: 'file:///' + p.replace('\\', '/')
FONTS = U(os.path.join(STORE, '..', 'app', 'src', 'main', 'res', 'font'))
LP = U(os.path.join(STORE, 'login-posters'))
SHOTS = U(os.path.join(REPO, '.claude-shots'))
PSCR = U(os.path.join(STORE, 'play-posters', 'screens'))
H = json.load(open(os.path.join(STORE, 'icon-source', 'h_path.json')))
H_D = ' '.join('M' + ' L'.join(f'{x*100:.2f},{y*100:.2f}' for x, y in poly) + ' Z' for poly in H)
HMARK = f'<svg viewBox="0 0 87.1 100"><path fill="currentColor" d="{H_D}"/></svg>'
EDGE = r'C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe'
W, HT = 1080, 1350
BLUE = '#5B8CFF'
SW, SH = 1272, 2772


def phone(src, left, top, width, rot, crop_top=0, crop_h=None, z=1, extra=''):
    """A graphite phone showing `src` from capture row crop_top, crop_h rows tall."""
    bz = 10
    k = (width - 2 * bz) / SW
    crop_h = crop_h or SH - crop_top
    h = int(crop_h * k + 2 * bz)
    return (f'<div class="phone" style="left:{left}px;top:{top}px;width:{width}px;height:{h}px;'
            f'transform:rotate({rot}deg);z-index:{z}"><div class="scr" style="background-image:url({src});'
            f'background-size:{SW*k:.1f}px auto;background-position:0 {-crop_top*k:.1f}px"></div>{extra}</div>')


def html():
    css = f'''
@font-face{{font-family:BCN;src:url({LP}/fonts/BarlowCondensed-Black.ttf);font-weight:900}}
@font-face{{font-family:BCN;src:url({LP}/fonts/BarlowCondensed-Bold.ttf);font-weight:700}}
@font-face{{font-family:BCN;src:url({LP}/fonts/BarlowCondensed-Medium.ttf);font-weight:500}}
@font-face{{font-family:J;src:url({FONTS}/plusjakartasans_medium.ttf);font-weight:500}}
@font-face{{font-family:J;src:url({FONTS}/plusjakartasans_bold.ttf);font-weight:700}}
@font-face{{font-family:J;src:url({FONTS}/plusjakartasans_extrabold.ttf);font-weight:800}}
html,body{{margin:0;width:{W}px;height:{HT}px;overflow:hidden}}
body{{position:relative;color:#F2F5FF;font-family:J,sans-serif;
 background:radial-gradient(760px 520px at 820px 760px,rgba(37,99,235,.30),transparent 70%),
            radial-gradient(600px 500px at 160px 1150px,rgba(37,99,235,.14),transparent 70%),#05070D}}
.grain{{position:absolute;inset:0;opacity:.10;mix-blend-mode:overlay;pointer-events:none;z-index:50}}
.kick{{position:absolute;left:64px;top:58px;display:flex;align-items:center;gap:14px;font-family:BCN;font-weight:500;
 font-size:25px;letter-spacing:.36em;color:rgba(230,236,255,.70)}}
.kick svg{{width:20px;height:23px;color:#fff}} .kick i{{width:40px;height:2px;background:{BLUE}}}
h1{{position:absolute;left:60px;right:60px;top:100px;margin:0;font-family:BCN;font-weight:900;font-size:86px;
 line-height:.92;white-space:nowrap;text-transform:uppercase;letter-spacing:-.005em}}
h1 span{{display:block}} h1 .b{{color:{BLUE}}}
.sub{{position:absolute;left:64px;top:296px;width:900px;font-size:30px;line-height:1.36;font-weight:500;color:rgba(230,236,255,.74)}}
.sub b{{color:#fff;font-weight:800}}
.pl{{position:absolute;left:-70px;top:640px;width:560px;z-index:4;
 -webkit-mask-image:linear-gradient(180deg,#000 72%,transparent 97%)}}
.quote{{position:absolute;left:52px;top:448px;width:410px;z-index:6;background:#F4F6FB;color:#0B1020;border-radius:26px 26px 26px 6px;
 padding:22px 26px 20px;font-size:25px;line-height:1.36;font-weight:700;box-shadow:0 24px 50px rgba(0,0,0,.45)}}
.quote small{{display:block;margin-top:10px;font-size:17px;font-weight:700;letter-spacing:.18em;color:#5b6478;text-transform:uppercase}}
.phone{{position:absolute;border-radius:46px;padding:10px;box-sizing:border-box;
 background:linear-gradient(145deg,#3a3f4a,#15181e 35%,#0c0e12 70%,#2a2e36);
 box-shadow:inset 0 0 0 2px #4a505c,0 40px 80px rgba(0,0,0,.65)}}
.phone .scr{{width:100%;height:100%;border-radius:37px;background-repeat:no-repeat;background-color:#fff}}
.tag{{position:absolute;z-index:8;display:flex;align-items:center;gap:12px;background:#0B1020;border:1.5px solid rgba(91,140,255,.55);
 border-radius:999px;padding:11px 20px 11px 12px;font-family:BCN;font-weight:700;font-size:27px;letter-spacing:.04em;text-transform:uppercase;
 box-shadow:0 16px 34px rgba(0,0,0,.5)}}
.tag em{{font-style:normal;width:34px;height:34px;border-radius:50%;background:{BLUE};color:#05070D;display:grid;place-items:center;font-size:21px}}
.bt{{position:absolute;z-index:7;border-radius:26px;background-repeat:no-repeat;transform:rotate(2deg);box-shadow:0 2px 0 rgba(255,255,255,.35) inset,0 34px 70px rgba(0,0,0,.6)}}
.btl{{position:absolute;left:14px;bottom:14px;display:flex;align-items:center;gap:10px;background:rgba(11,16,32,.9);border-radius:999px;padding:8px 18px 8px 8px;font-family:BCN;font-weight:700;font-size:24px;letter-spacing:.03em;text-transform:uppercase;white-space:nowrap}}
.btl em{{font-style:normal;width:30px;height:30px;border-radius:50%;background:{BLUE};color:#05070D;display:grid;place-items:center;font-size:19px}}
.soon{{position:absolute;right:-12px;top:-18px;z-index:3;transform:rotate(4deg);border-radius:8px;background:#FFD23F;color:#0B1020;
 text-align:center;font-family:BCN;font-weight:900;font-size:30px;letter-spacing:.14em;padding:6px 18px;box-shadow:0 12px 26px rgba(0,0,0,.45)}}
.foot{{position:absolute;left:0;right:0;bottom:0;height:118px;z-index:9;display:flex;align-items:center;justify-content:space-between;
 padding:0 60px;box-sizing:border-box;background:linear-gradient(180deg,rgba(5,7,13,0),rgba(5,7,13,.92) 40%)}}
.foot .made{{font-family:BCN;font-weight:700;font-size:30px;letter-spacing:.14em;text-transform:uppercase}}
.foot .made span{{color:{BLUE}}}
.foot .get{{display:flex;align-items:center;gap:12px;font-family:BCN;font-weight:700;font-size:28px;letter-spacing:.08em;text-transform:uppercase;
 background:#fff;color:#05070D;border-radius:14px;padding:12px 20px}}
.foot .get svg{{width:22px;height:25px;color:#2563EB}}
'''
    grain = ('<svg class="grain" width="1080" height="1350"><filter id="n"><feTurbulence type="fractalNoise" baseFrequency=".8" '
             'numOctaves="2" stitchTiles="stitch"/><feColorMatrix values="0 0 0 0 .5 0 0 0 0 .5 0 0 0 0 .5 0 0 0 1 0"/></filter>'
             '<rect width="100%" height="100%" filter="url(#n)"/></svg>')
    bt = 470 / SW
    phones = (
        # advanced insights: AI read of your game — behind, tilted
        phone(f'{SHOTS}/insights-ai-read.png', 445, 525, 270, -6, crop_top=180, crop_h=1800, z=2)
        # Andhra Pradesh state leaderboard — hero, front
        + phone(f'{SHOTS}/state-avatars.png', 610, 462, 320, 0, crop_top=330, crop_h=1700, z=5)
        # ball tracking — real 3D view, coming soon
        + f'<div class="bt" style="left:560px;top:962px;width:470px;height:{int(700*bt)}px;'
          f'background-image:url({PSCR}/keep-balltrack.png);background-size:{SW*bt:.1f}px auto;background-position:0 {-560*bt:.1f}px">'
          f'<div class="soon">COMING SOON</div><div class="btl"><em>3</em>Ball tracking · speed + 3D replay</div></div>'
    )
    tags = (
        f'<div class="tag" style="left:585px;top:404px"><em>1</em>District &amp; State boards</div>'
        f'<div class="tag" style="left:392px;top:886px"><em>2</em>Advanced insights + AI read</div>'
    )
    body = f'''
<div class="kick">{HMARK}<i></i><span>GULLY CRICKET · ANDHRA PRADESH</span></div>
<h1><span>Sunday 6 wickets teesava?</span><span class="b">Full AP ki telusthundi.</span></h1>
<div class="sub">Mana Andhra Pradesh lo build chesina cricket app <b>Haraan</b> —
score matrame kaadu, nee <b>district &amp; state rank</b>, nee game insights anni okka chota.</div>
<div class="quote">“Nenu use chesi chepthunna bro — idi mana AP nunchi CricHeroes ki answer.”<small>Gully cricketer · Kadapa</small></div>
<img class="pl" src="{LP}/src/c-captain-night.png">
{phones}{tags}
<div class="foot"><div class="made">Made in <span>Andhra Pradesh</span></div>
<div class="get">{HMARK}Haraan · Play Store</div></div>
{grain}'''
    return f'<!doctype html><html><head><meta charset="utf-8"><style>{css}</style></head><body>{body}</body></html>'


def render(name='haraan-ap-answer'):
    os.makedirs(os.path.join(HERE, 'out'), exist_ok=True)
    tmp = os.path.join(HERE, f'_r-{name}.html')
    open(tmp, 'w', encoding='utf-8').write(html())
    png = os.path.join(HERE, 'out', f'{name}.png')
    subprocess.run([EDGE, '--headless=new', '--disable-gpu', '--hide-scrollbars', '--force-device-scale-factor=1',
                    f'--window-size={W},{HT}', '--virtual-time-budget=4000', '--allow-file-access-from-files',
                    f'--screenshot={png}', U(tmp)], capture_output=True)
    Image.open(png).convert('RGB').save(png)
    print('wrote', png)


if __name__ == '__main__':
    render()

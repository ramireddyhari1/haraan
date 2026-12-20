"""Instagram feed post (1080x1350): "Track every ball with one phone" — broadcast-style callouts on a real 3D replay.
(Built from leaderboard_post.py; replay = keep-balltrack.png, HUD values 97 km/h · 0.4 m yorker · hitting.)

Same language as the v3 Play Store set (play-posters/build_pano.py): flat Haraan blue, one yellow
line, dotted ball flight with a bounce ring, real player cutout, real phone captures with the key
part enlarged as a card. Everything on it is from the app (15 Dec 2026, Seethapuram vs Vontimitta).
Official Google Play badge from play-posters/brand (never redraw it).

Usage: python leaderboard_post.py   -> out/haraan-ball-tracking.png
Podium = live-district.png captured from haraan.app 2026-12-18 (players agreed to appear).
"""
import json, os, subprocess
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
STORE = os.path.abspath(os.path.join(HERE, '..'))
U = lambda p: 'file:///' + p.replace('\\', '/')
FONTS = U(os.path.join(STORE, '..', 'app', 'src', 'main', 'res', 'font'))
LP = U(os.path.join(STORE, 'login-posters'))
SCR = U(os.path.join(STORE, 'play-posters', 'screens'))
BADGE = U(os.path.join(STORE, 'play-posters', 'brand', 'en_badge_web_generic.png'))
H = json.load(open(os.path.join(STORE, 'icon-source', 'h_path.json')))
H_D = ' '.join('M' + ' L'.join(f'{x*100:.2f},{y*100:.2f}' for x, y in poly) + ' Z' for poly in H)
# Edge headless stopped writing screenshots (2026-12-18); Chrome headless works.
EDGE = r'C:\Program Files\Google\Chrome\Application\chrome.exe'
PROFILE = r'E:\haraan-build\tmp\chrome-render'
W, HT = 1080, 1350
SW, SH = 1272, 2772
BZ = 13


def phone(x, y, w, scr, rz=0, z=5):
    h = int((w - 2 * BZ) * SH / SW + 2 * BZ)
    return (f'<div class="ph" style="left:{x}px;top:{y}px;width:{w}px;height:{h}px;z-index:{z};transform:rotate({rz}deg)">'
            f'<i></i><div class="scr"><img src="{SCR}/{scr}.png"></div><div class="isl"></div></div>')


def card(x, y, w, scr, crop, rz=0, z=8, r=24):
    cx, cy, cw, ch = crop
    k = w / cw
    return (f'<div class="cd" style="left:{x}px;top:{y}px;width:{w}px;height:{int(ch*k)}px;z-index:{z};border-radius:{r}px;'
            f'transform:rotate({rz}deg);background-image:url({SCR}/{scr}.png);background-size:{SW*k:.1f}px auto;'
            f'background-position:{-cx*k:.1f}px {-cy*k:.1f}px"></div>')


def html():
    css = f'''
@font-face{{font-family:BCN;src:url({LP}/fonts/BarlowCondensed-Black.ttf);font-weight:900}}
@font-face{{font-family:BCN;src:url({LP}/fonts/BarlowCondensed-SemiBold.ttf);font-weight:600}}
@font-face{{font-family:J;src:url({FONTS}/plusjakartasans_semibold.ttf);font-weight:600}}
@font-face{{font-family:J;src:url({FONTS}/plusjakartasans_bold.ttf);font-weight:700}}
html,body{{margin:0;width:{W}px;height:{HT}px;overflow:hidden}}
body{{position:relative;color:#fff;font-family:J,sans-serif;background:linear-gradient(160deg,#2457EE 0%,#1D4ED8 55%,#1840C2 100%)}}
.kick{{position:absolute;left:72px;top:64px;display:flex;align-items:center;gap:14px;font-family:BCN;font-weight:600;
 font-size:27px;letter-spacing:.34em;color:rgba(255,255,255,.82);z-index:10}}
.kick svg{{width:24px;height:28px}}
h1{{position:absolute;left:68px;top:112px;margin:0;font-family:BCN;font-weight:900;font-size:124px;line-height:.9;
 text-transform:uppercase;z-index:10}}
h1 span{{display:block}} h1 .a{{color:#FFD43B}}
.sub{{position:absolute;left:72px;top:345px;font-size:31px;font-weight:600;color:rgba(255,255,255,.86);z-index:10}}
.ph{{position:absolute;box-sizing:border-box;padding:{BZ}px;border-radius:78px;
 background:linear-gradient(150deg,#4b515d,#1b1e24 30%,#0d0f13 70%,#343944);
 box-shadow:inset 0 0 0 2px #5a606d,inset 0 0 0 5px #0d0f13,-24px 50px 80px rgba(6,16,60,.45)}}
.ph .scr{{width:100%;height:100%;border-radius:66px;overflow:hidden;background:#fff}}
.ph .scr img{{width:100%;display:block}}
.ph .isl{{position:absolute;top:26px;left:50%;width:26px;height:26px;margin-left:-13px;border-radius:50%;background:#05070d}}
.ph i{{position:absolute;right:-5px;top:220px;width:6px;height:150px;border-radius:3px;background:#2a2e36}}
.cd{{position:absolute;background-repeat:no-repeat;background-color:#fff;
 box-shadow:0 0 0 1.5px rgba(255,255,255,.9),0 36px 70px rgba(6,16,60,.5),0 8px 18px rgba(6,16,60,.25)}}
.pl{{position:absolute;z-index:3;-webkit-mask-image:linear-gradient(180deg,#000 66%,transparent 90%)}}
.fl{{position:absolute;left:0;top:0;z-index:2}}
.bar{{position:absolute;left:44px;right:44px;bottom:36px;height:128px;z-index:12;display:flex;align-items:center;gap:22px;
 padding:0 22px 0 22px;box-sizing:border-box;background:#fff;border-radius:30px;
 box-shadow:0 30px 60px rgba(6,16,60,.45),0 6px 14px rgba(6,16,60,.25)}}
.bar .ic{{width:84px;height:84px;border-radius:20px;flex:none;box-shadow:0 0 0 1px rgba(11,27,77,.08)}}
.bar .t{{flex:1;min-width:0;color:#0B1B4D}}
.bar .t b{{display:block;font-size:29px;font-weight:700;line-height:1.15;white-space:nowrap}}
.bar .t span{{display:block;margin-top:6px;font-size:22px;font-weight:600;color:#5B6478;white-space:nowrap}}
.bar .t span i{{font-style:normal;color:#1D4ED8;margin:0 8px}}
.bar .badge{{height:78px;display:block;flex:none;margin-right:-6px}}
.fade{{position:absolute;left:0;right:0;bottom:0;height:300px;z-index:7;background:linear-gradient(180deg,rgba(24,64,194,0),#1840C2 62%)}}
.grain{{position:absolute;inset:0;opacity:.08;mix-blend-mode:overlay;z-index:20;pointer-events:none}}
'''
    hmark = f'<svg viewBox="0 0 87.1 100"><path fill="#fff" d="{H_D}"/></svg>'
    flight = ('<svg class="fl" width="1080" height="1350"><path d="M-40,430 Q260,330 470,470 Q640,330 1120,420" fill="none" '
              'stroke="#fff" stroke-opacity=".7" stroke-width="5" stroke-dasharray="1 17" stroke-linecap="round"/>'
              '<ellipse cx="470" cy="470" rx="28" ry="8" fill="none" stroke="#fff" stroke-opacity=".6" stroke-width="3"/>'
              '<ellipse cx="470" cy="470" rx="52" ry="15" fill="none" stroke="#fff" stroke-opacity=".25" stroke-width="2"/></svg>')
    grain = ('<svg class="grain" width="1080" height="1350"><filter id="n"><feTurbulence type="fractalNoise" baseFrequency=".85" '
             'numOctaves="2" stitchTiles="stitch"/><feColorMatrix values="0 0 0 0 .5 0 0 0 0 .5 0 0 0 0 .5 0 0 0 1 0"/></filter>'
             '<rect width="100%" height="100%" filter="url(#n)"/></svg>')
    css2 = f'''
body{{background:#07101F}}
.bg{{position:absolute;inset:0;z-index:1;background:url({SCR}/keep-balltrack.png) no-repeat;background-size:1300px auto;background-position:-110px -300px}}
.top{{position:absolute;left:0;right:0;top:0;height:560px;z-index:2;background:linear-gradient(180deg,#07101F 0%,rgba(7,16,31,.92) 45%,rgba(7,16,31,0) 100%)}}
.bot{{position:absolute;left:0;right:0;bottom:0;height:520px;z-index:2;background:linear-gradient(180deg,rgba(7,16,31,0) 0%,rgba(7,16,31,.85) 45%,#07101F 80%)}}
.ln{{position:absolute;left:0;top:0;z-index:4}}
.tag{{position:absolute;z-index:5;font-family:BCN;font-weight:900;text-transform:uppercase;line-height:1}}
.tag .k{{display:block;font-weight:600;font-size:24px;letter-spacing:.26em;color:#fff;margin-bottom:10px;text-shadow:0 2px 10px rgba(0,0,0,.9),0 0 3px rgba(0,0,0,.8)}}
.lbl{{display:inline-block;background:#fff;color:#0B1B4D;padding:12px 20px 10px;border-radius:14px;font-size:44px;box-shadow:0 18px 40px rgba(0,0,0,.45)}}
.hit{{background:#D7263D;color:#fff;padding:12px 22px 10px;border-radius:14px;font-size:44px;letter-spacing:.06em;box-shadow:0 18px 40px rgba(0,0,0,.45)}}
.spd{{display:block;font-size:220px;color:#FFD43B;letter-spacing:-.01em}}
.spd small{{font-size:64px;color:#fff;margin-left:12px;letter-spacing:0}}
'''
    lines = ('<svg class="ln" width="1080" height="1350" fill="none" stroke="#fff" stroke-width="3">'
             '<path d="M760,505 L700,505 L572,612"/><circle cx="572" cy="612" r="7" fill="#fff"/>'
             '<path d="M350,725 L400,725 L470,822"/><circle cx="470" cy="822" r="7" fill="#fff"/></svg>')
    body = (f'<style>{css2}</style><div class="bg"></div><div class="top"></div><div class="bot"></div>'
            f'<div class="kick">{hmark}<span>HARAAN · BALL TRACKING</span></div>'
            '<h1 style="font-size:112px"><span>TRACK EVERY BALL</span><span class="a">WITH ONE PHONE.</span></h1>'
            '<div class="sub" style="top:330px">Speed, length and line from your phone camera.</div>'
            + lines
            + '<div class="tag" style="left:770px;top:470px"><span class="hit">HITTING</span></div>'
            + '<div class="tag" style="left:60px;top:650px"><span class="k">Pitched</span><span class="lbl">0.4 M · YORKER</span></div>'
            + '<div class="tag" style="left:60px;top:900px"><span class="k">Speed</span><span class="spd">97<small>KM/H</small></span></div>'
            + f'<div class="bar"><img class="ic" src="{U(os.path.join(STORE, 'ic_launcher_playstore_v2.png'))}"><div class="t"><b>Haraan: Ball Tracking &amp; Events</b>'
            + '<span>Speed<i>·</i>Pitch map<i>·</i>3D replay</span></div>'
            + f'<img class="badge" src="{BADGE}"></div>' + grain)
    return f'<!doctype html><html><head><meta charset="utf-8"><style>{css}</style></head><body>{body}</body></html>'


if __name__ == '__main__':
    os.makedirs(os.path.join(HERE, 'out'), exist_ok=True)
    tmp = os.path.join(HERE, '_r-bt-post.html')
    open(tmp, 'w', encoding='utf-8').write(html())
    png = os.path.join(HERE, 'out', 'haraan-ball-tracking.png')
    subprocess.run([EDGE, '--headless=new', '--disable-gpu', '--user-data-dir=' + PROFILE, '--hide-scrollbars', '--force-device-scale-factor=1',
                    f'--window-size={W},{HT}', '--virtual-time-budget=5000', '--allow-file-access-from-files',
                    f'--screenshot={png}', U(tmp)], capture_output=True)
    os.remove(tmp)
    Image.open(png).convert('RGB').save(png)
    Image.open(png).convert('RGB').save(png[:-4] + '.jpg', quality=95)
    print('wrote', png)

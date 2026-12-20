"""Instagram feed post (1080x1350): "Who's #1 in Andhra Pradesh?" — the live district leaderboard.

Same language as the v3 Play Store set (play-posters/build_pano.py): flat Haraan blue, one yellow
line, dotted ball flight with a bounce ring, real player cutout, real phone captures with the key
part enlarged as a card. Everything on it is from the app (15 Dec 2026, Seethapuram vs Vontimitta).
Official Google Play badge from play-posters/brand (never redraw it).

Usage: python leaderboard_post.py   -> out/haraan-leaderboard.png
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
    A = lambda n: U(os.path.join(HERE, 'assets', f'lb-{n}.png'))
    css2 = '''
.hero{position:absolute;left:44px;top:385px;width:992px;height:420px;border-radius:36px;z-index:6;overflow:hidden;
 background:radial-gradient(520px 420px at 260px 420px,#1E3A9A 0%,#0B1B4D 70%)}
.hero .one{position:absolute;left:96px;top:-70px;font-family:BCN;font-weight:900;font-size:600px;line-height:1;color:transparent;
 -webkit-text-stroke:4px rgba(255,212,59,.55)}
.av1{position:absolute;left:50px;top:350px;height:455px;z-index:7;clip-path:inset(0 0 0 0)}
.hi{position:absolute;left:590px;top:418px;z-index:8;color:#fff}
.hi .k{font-family:BCN;font-weight:600;font-size:25px;letter-spacing:.28em;color:#FFD43B}
.hi .n{font-family:BCN;font-weight:900;font-size:66px;line-height:.92;margin-top:14px;text-transform:uppercase}
.hi .x{font-family:BCN;font-weight:900;font-size:160px;line-height:.85;color:#FFD43B;margin-top:18px}
.hi .x small{font-size:48px;margin-left:10px;color:#fff}
.hi .m{font-size:26px;font-weight:600;color:rgba(255,255,255,.75);margin-top:12px}
.rows{position:absolute;left:44px;top:830px;width:992px;z-index:6;background:#fff;border-radius:30px;padding:6px 34px;box-sizing:border-box;
 box-shadow:0 30px 60px rgba(6,16,60,.35)}
.r{display:flex;align-items:center;height:104px;border-bottom:1.5px solid #E3E8F3;color:#0B1B4D}
.r:last-child{border-bottom:0}
.r .rk{width:58px;font-family:BCN;font-weight:900;font-size:54px;color:#9AA6C2}
.r .ph{width:80px;height:80px;border-radius:20px;background:#E6EDFF;overflow:hidden;position:relative;flex:none;margin-right:24px}
.r .ph img{position:absolute;left:50%;bottom:0;height:88px;transform:translateX(-50%)}
.r .nm{flex:1}
.r .nm b{display:block;font-size:33px;font-weight:700}
.r .nm span{display:block;font-size:22px;font-weight:600;color:#6B7590;margin-top:3px}
.r .xp{font-family:BCN;font-weight:900;font-size:58px}
.r .xp small{font-size:24px;color:#6B7590;margin-left:6px}
'''
    row = lambda rk, av, nm, sub, xp: (f'<div class="r"><div class="rk">{rk}</div><div class="ph"><img src="{A(av)}"></div>'
                                       f'<div class="nm"><b>{nm}</b><span>{sub}</span></div><div class="xp">{xp}<small>XP</small></div></div>')
    body = (f'<style>{css2}</style><div class="kick">{hmark}<span>HARAAN · CRICKET LEADERBOARD</span></div>'
            '<h1 style="font-size:104px"><span>WHO\'S #1 IN</span><span class="a">ANDHRA PRADESH?</span></h1>'
            '<div class="sub" style="top:305px">Score your matches. Every one counts towards your rank.</div>'
            '<div class="hero"></div>'
            f'<img class="av1" src="{A("sai")}">'
            '<div class="hi"><div class="k">RANK 1 · ANDHRA PRADESH</div><div class="n">Sai<br>Kumarreddy</div>'
            '<div class="x">687<small>XP</small></div><div class="m">26 matches</div></div>'
            '<div class="rows">'
            + row(2, 'muni', 'Muniprathap', '26 matches', 655)
            + row(3, 'raya', 'rayapatishareef', '23 matches', 534)
            + row(4, 'rambabu', 'V Rambabu', '20 matches · YSR Kadapa', 472)
            + '</div>'
            + f'<div class="bar"><img class="ic" src="{U(os.path.join(STORE, 'ic_launcher_playstore_v2.png'))}"><div class="t"><b>Haraan: Ball Tracking &amp; Events</b>'
            + '<span>District<i>·</i>State<i>·</i>Every sport</span></div>'
            + f'<img class="badge" src="{BADGE}"></div>' + grain)
    return f'<!doctype html><html><head><meta charset="utf-8"><style>{css}</style></head><body>{body}</body></html>'


if __name__ == '__main__':
    os.makedirs(os.path.join(HERE, 'out'), exist_ok=True)
    tmp = os.path.join(HERE, '_r-lb-post.html')
    open(tmp, 'w', encoding='utf-8').write(html())
    png = os.path.join(HERE, 'out', 'haraan-leaderboard.png')
    subprocess.run([EDGE, '--headless=new', '--disable-gpu', '--user-data-dir=' + PROFILE, '--hide-scrollbars', '--force-device-scale-factor=1',
                    f'--window-size={W},{HT}', '--virtual-time-budget=5000', '--allow-file-access-from-files',
                    f'--screenshot={png}', U(tmp)], capture_output=True)
    os.remove(tmp)
    Image.open(png).convert('RGB').save(png)
    Image.open(png).convert('RGB').save(png[:-4] + '.jpg', quality=95)
    print('wrote', png)

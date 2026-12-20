"""Launch poster: "Now available on Play Store", 1080x1350 (4:5).

Usage: python launch.py
Writes ./out-launch/available-on-play-store.png.
Bright blue field, wide headline, the real onyx launcher icon floating over a
draped pedestal (drawn in SVG), circled "Stay tuned", Instagram pill, faded H
mark top-left, white arcs at the foot. Needs Edge + Pillow.
"""
import math, os, subprocess
from PIL import Image
import build as B

OUT = os.path.join(B.HERE, 'out-launch')
STORE = B.U(os.path.join(B.ROOT, 'store'))
W, H = 1080, 1350

IG = ('<svg viewBox="0 0 24 24"><path fill="#111" d="M12 2.2c3.2 0 3.6 0 4.8.1 3.3.1 4.8 1.7 4.9 4.9.1 1.3.1 1.6.1 4.8s0 3.6-.1 4.8c-.1 3.2-1.7 4.8-4.9 4.9-1.3.1-1.6.1-4.8.1s-3.6 0-4.8-.1c-3.3-.1-4.8-1.7-4.9-4.9C2.2 15.6 2.2 15.2 2.2 12s0-3.6.1-4.8C2.4 4 3.9 2.4 7.2 2.3 8.4 2.2 8.8 2.2 12 2.2zM12 0C8.7 0 8.3 0 7.1.1 2.7.3.3 2.7.1 7.1 0 8.3 0 8.7 0 12s0 3.7.1 4.9c.2 4.4 2.6 6.8 7 7C8.3 24 8.7 24 12 24s3.7 0 4.9-.1c4.4-.2 6.8-2.6 7-7 .1-1.2.1-1.6.1-4.9s0-3.7-.1-4.9c-.2-4.4-2.6-6.8-7-7C15.7 0 15.3 0 12 0zm0 5.8a6.2 6.2 0 100 12.4 6.2 6.2 0 000-12.4zM12 16a4 4 0 110-8 4 4 0 010 8zm6.4-11.8a1.4 1.4 0 100 2.9 1.4 1.4 0 000-2.9z"/></svg>')

# Satin cloth over a table: top plane, two side falls, folds by gradient bands, wavy hem.
CLOTH = '''<svg class="cloth" viewBox="0 0 1080 1350" width="1080" height="1350">
<defs>
 <linearGradient id="folds" x1="250" x2="830" y1="0" y2="0" gradientUnits="userSpaceOnUse">
  <stop offset="0" stop-color="#0B2E9E"/><stop offset=".07" stop-color="#1F55E6"/><stop offset=".13" stop-color="#0F35B0"/>
  <stop offset=".2" stop-color="#2D6BFF"/><stop offset=".27" stop-color="#1645D0"/><stop offset=".36" stop-color="#3A78FF"/>
  <stop offset=".45" stop-color="#1B4FDC"/><stop offset=".53" stop-color="#4A86FF"/><stop offset=".6" stop-color="#1A4BD6"/>
  <stop offset=".68" stop-color="#3270FF"/><stop offset=".76" stop-color="#1240C4"/><stop offset=".84" stop-color="#2A63F5"/>
  <stop offset=".92" stop-color="#0E33A8"/><stop offset="1" stop-color="#08268A"/>
 </linearGradient>
 <linearGradient id="fall" x1="0" x2="0" y1="880" y2="1300" gradientUnits="userSpaceOnUse">
  <stop offset="0" stop-color="#fff" stop-opacity=".16"/><stop offset=".25" stop-color="#fff" stop-opacity="0"/>
  <stop offset="1" stop-color="#001060" stop-opacity=".35"/>
 </linearGradient>
 <linearGradient id="top" x1="0" x2="0" y1="845" y2="895" gradientUnits="userSpaceOnUse">
  <stop offset="0" stop-color="#2F6BFF"/><stop offset="1" stop-color="#4C88FF"/>
 </linearGradient>
 <radialGradient id="sheen" cx="540" cy="870" r="230" gradientUnits="userSpaceOnUse">
  <stop offset="0" stop-color="#fff" stop-opacity=".30"/><stop offset="1" stop-color="#fff" stop-opacity="0"/>
 </radialGradient>
 <radialGradient id="cast" cx="0" cy="0" r="1"><stop offset="0" stop-color="#001050" stop-opacity=".55"/><stop offset="1" stop-color="#001050" stop-opacity="0"/></radialGradient>
 <linearGradient id="base" x1="0" x2="1"><stop offset="0" stop-color="#0A2C9A"/><stop offset=".45" stop-color="#2B66F0"/><stop offset="1" stop-color="#0A2C9A"/></linearGradient>
</defs>
<rect x="380" y="1230" width="320" height="140" fill="url(#base)"/>
<path fill="url(#folds)" d="M352 870 L728 870
 C752 930 770 1040 790 1160 C800 1215 812 1255 828 1290
 C800 1278 782 1300 760 1286 C736 1272 722 1302 696 1290 C672 1278 650 1304 624 1292
 C598 1280 578 1306 552 1294 C526 1282 504 1306 478 1292 C452 1278 432 1304 406 1290
 C382 1276 360 1300 336 1286 C312 1272 284 1294 252 1290
 C268 1255 280 1215 290 1160 C310 1040 328 930 352 870 Z"/>
<path fill="url(#fall)" d="M352 870 L728 870 C752 930 770 1040 790 1160 C800 1215 812 1255 828 1290 L252 1290 C268 1255 280 1215 290 1160 C310 1040 328 930 352 870 Z"/>
<path d="M344 862 Q540 846 736 862 L744 888 Q540 902 336 888 Z" fill="url(#top)"/>
<path d="M344 862 Q540 846 736 862 L744 888 Q540 902 336 888 Z" fill="url(#sheen)"/>
<ellipse cx="540" cy="874" rx="120" ry="12" fill="url(#cast)"/>
</svg>'''

CSS = '''<style>
@font-face{font-family:AB;src:url(__F__/archivo_black.ttf)}
@font-face{font-family:J;src:url(__F__/plusjakartasans_medium.ttf);font-weight:500}
@font-face{font-family:J;src:url(__F__/plusjakartasans_semibold.ttf);font-weight:600}
@font-face{font-family:P;src:url(__F__/poppins_medium.ttf);font-weight:500}
html,body{margin:0;width:1080px;height:1350px;overflow:hidden}
body{position:relative;font-family:J,sans-serif;color:#fff;
 background:radial-gradient(700px 500px at 540px 760px,rgba(255,255,255,.16),transparent 70%),
            linear-gradient(180deg,#1A56DB 0%,#2A74EE 40%,#4C9BFA 72%,#79C1FF 100%)}
.brand{position:absolute;left:0;right:0;top:78px;display:flex;justify-content:center;align-items:center;gap:16px;
 font-family:AB;font-size:30px;letter-spacing:.32em;text-indent:.32em}
.brand svg{width:30px;height:34px}
.badge{position:absolute;left:50%;top:__SUBTOP__px;width:420px;margin-left:-210px;filter:drop-shadow(0 18px 30px rgba(0,20,80,.35))}
@font-face{font-family:PF;src:url(__LP__/fonts/PlayfairDisplay-Italic.ttf)}
.cert{position:absolute;left:0;top:0}
.tag{position:absolute;left:0;right:0;top:386px;text-align:center;font-family:PF;font-style:italic;font-size:30px;color:rgba(255,255,255,.92)}
.serial{position:absolute;left:0;right:0;top:588px;display:flex;justify-content:center;gap:22px;font-size:17px;font-weight:600;
 letter-spacing:.26em;color:rgba(255,255,255,.82);font-variant-numeric:tabular-nums}
.serial i{font-style:normal;opacity:.45}
.serial b{color:#FFD98A;font-weight:600}
.seal{position:absolute;left:58px;top:700px;width:210px;height:210px;transform:rotate(-12deg);
 filter:drop-shadow(0 14px 22px rgba(0,20,80,.35))}
h1{position:absolute;left:0;right:0;top:150px;margin:0;text-align:center;font-family:AB;font-weight:400;
 font-size:112px;line-height:1;letter-spacing:.01em;text-shadow:0 10px 30px rgba(0,20,90,.25);text-transform:uppercase}
h1 span{display:block}
.arcs{position:absolute;inset:0}
.cloth{position:absolute;left:0;top:92px}
.tile{position:absolute;left:425px;top:700px;width:230px;height:230px;border-radius:54px;overflow:hidden;
 transform:rotate(-17deg) perspective(900px) rotateX(10deg) rotateY(-14deg);
 box-shadow:2px 3px 0 #2a2a2a,4px 6px 0 #1d1d1d,6px 9px 0 #141414,8px 12px 0 #0c0c0c,10px 15px 0 #060606,
            0 50px 60px rgba(0,20,80,.45)}
.tile img{width:100%;height:100%;display:block}
.tile::after{content:"";position:absolute;inset:0;border-radius:54px;
 background:linear-gradient(135deg,rgba(255,255,255,.22),transparent 38%);box-shadow:inset 0 0 0 2px rgba(255,255,255,.10)}
.float{position:absolute;left:480px;top:956px;width:120px;height:20px;border-radius:50%;background:rgba(0,16,80,.45);filter:blur(8px)}
.tuned{position:absolute;left:70px;top:720px;width:220px;height:140px;transform:rotate(-28deg)}
.tuned svg{position:absolute;inset:0}
.tuned b{position:absolute;inset:0;display:flex;flex-direction:column;justify-content:center;align-items:center;
 font-family:P;font-weight:500;font-size:34px;line-height:1.05;color:#fff}
.pill{position:absolute;left:150px;right:150px;top:1104px;height:68px;border-radius:34px;
 background:rgba(28,30,36,.82);display:flex;align-items:center;padding:0 30px 0 18px;gap:14px;
 box-shadow:0 16px 40px rgba(0,20,80,.35);font-size:24px;font-weight:600}
.pill .ic{width:42px;height:42px;border-radius:21px;background:#fff;display:flex;align-items:center;justify-content:center}
.pill .ic svg{width:22px;height:22px}
.pill .r{margin-left:auto;font-style:italic;font-weight:500;color:rgba(255,255,255,.85)}
</style>'''


def arcs():
    # thick white rings rising from the foot, behind the pedestal
    rings = ''
    for cx, cy, r in [(-40, 1430, 300), (1120, 1430, 300), (210, 1500, 210), (870, 1500, 210)]:
        rings += f'<circle cx="{cx}" cy="{cy}" r="{r}" fill="none" stroke="#fff" stroke-opacity=".9" stroke-width="58"/>'
    return f'<svg class="arcs" viewBox="0 0 1080 1350" width="1080" height="1350">{rings}</svg>'


def tuned(word1, word2):
    return (f'<div class="tuned"><svg viewBox="0 0 220 140"><path d="M196 34 C224 70 178 128 102 132 C34 136 -2 104 10 66'
            f' C22 26 92 6 150 14 C176 18 194 26 204 40" fill="none" stroke="#fff" stroke-width="3.5" stroke-linecap="round"/></svg>'
            f'<b><span>{word1}</span><span>{word2}</span></b></div>')


GOLD = ('<linearGradient id="gold" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#FBE6A6"/>'
        '<stop offset=".35" stop-color="#D9A845"/><stop offset=".6" stop-color="#F6D98A"/><stop offset="1" stop-color="#A8771F"/></linearGradient>')
MICRO = 'HARAAN \u00b7 BALL TRACKING \u00b7 LIVE SCORES \u00b7 TURFS \u00b7 EVENTS \u00b7 OFFICIAL RELEASE \u00b7 COM.HARAAN.APP \u00b7 '
VERSION, PACKAGE, DATE = '1.0.86', 'com.haraan.app', '04 \u00b7 12 \u00b7 2026'
SERIAL = (f'<span>N\u00ba <b>HRN-{VERSION}</b></span><i>/</i><span>{PACKAGE.upper()}</span><i>/</i><span>{DATE}</span>')


def rose(cx, cy, R, A, Bm, k1, k2, n, sx=1.0, sy=1.0, steps=720):
    """Banknote guilloche: n phase-shifted epitrochoid loops."""
    out = []
    for j in range(n):
        ph = 2 * math.pi * j / n
        pts = []
        for i in range(steps + 1):
            t = 2 * math.pi * i / steps
            r = R + A * math.sin(k1 * t + ph) + Bm * math.sin(k2 * t - 2 * ph)
            pts.append(f'{cx + r * math.cos(t) * sx:.1f},{cy + r * math.sin(t) * sy:.1f}')
        out.append('M' + ' L'.join(pts) + 'Z')
    return ' '.join(out)


def waves(x0, x1, y, n, amp, per, gap):
    out = []
    for j in range(n):
        ph = j * 0.35
        pts = [f'{x:.0f},{y + j * gap + amp * math.sin(x / per + ph):.1f}' for x in range(x0, x1 + 1, 6)]
        out.append('M' + ' L'.join(pts))
    return ' '.join(out)


def cert():
    x0, y0, x1, y1 = 40, 34, 1040, 642
    d = f'M{x0+9},{y1-9} V{y0+9} H{x1-9} V{y1-9}'
    d2 = f'M{x0+9},{y1-9} H{x1-9}'
    corners = ''.join(f'<path d="{rose(cx, cy, 26, 7, 3, 9, 4, 14)}" stroke="#fff" stroke-opacity=".5" stroke-width=".7" fill="none"/>'
                      f'<circle cx="{cx}" cy="{cy}" r="4" fill="#fff" fill-opacity=".7"/>'
                      for cx, cy in [(x0 + 52, y0 + 52), (x1 - 52, y0 + 52), (x0 + 52, y1 - 52), (x1 - 52, y1 - 52)])
    return f"""<svg class="cert" viewBox="0 0 1080 1350" width="1080" height="1350">
<defs><clipPath id="pan"><rect x="{x0}" y="{y0}" width="{x1-x0}" height="{y1-y0}"/></clipPath><path id="mt" d="{d}"/><path id="mb" d="{d2}"/></defs>
<g clip-path="url(#pan)" fill="none" stroke="#fff">
 <path d="{rose(540, 300, 240, 34, 16, 7, 3, 54, 1.62, .9)}" stroke-opacity=".085" stroke-width=".8"/>
 <path d="{rose(540, 300, 150, 18, 9, 11, 5, 40, 1.62, .9)}" stroke-opacity=".07" stroke-width=".7"/>
 <path d="{waves(x0, x1, 560, 14, 9, 46, 4.2)}" stroke-opacity=".10" stroke-width=".7"/>
</g>
<rect x="{x0}" y="{y0}" width="{x1-x0}" height="{y1-y0}" fill="none" stroke="#fff" stroke-opacity=".6" stroke-width="1.6"/>
<rect x="{x0+18}" y="{y0+18}" width="{x1-x0-36}" height="{y1-y0-36}" fill="none" stroke="#fff" stroke-opacity=".38" stroke-width=".8"/>
<text font-family="J" font-weight="600" font-size="8.6" letter-spacing="1.4" fill="#fff" fill-opacity=".55" dy="3">
 <textPath href="#mt">{MICRO * 14}</textPath></text>
<text font-family="J" font-weight="600" font-size="8.6" letter-spacing="1.4" fill="#fff" fill-opacity=".55" dy="3">
 <textPath href="#mb" startOffset="22">{MICRO * 5}</textPath></text>
{corners}
</svg>"""


def seal():
    pts = []
    for i in range(96):
        a = 2 * math.pi * i / 96
        r = 100 if i % 2 == 0 else 92
        pts.append(f'{105 + r * math.cos(a):.1f},{105 + r * math.sin(a):.1f}')
    ring = 'OFFICIAL RELEASE \u00b7 GOOGLE PLAY \u00b7 2026 \u00b7 '
    return f"""<svg class="seal" viewBox="0 0 210 210"><defs>{GOLD}
<path id="sr" d="M105,105 m-66,0 a66,66 0 1,1 132,0 a66,66 0 1,1 -132,0"/></defs>
<polygon points="{' '.join(pts)}" fill="url(#gold)"/>
<circle cx="105" cy="105" r="86" fill="none" stroke="#7A5512" stroke-opacity=".55" stroke-width="1.2"/>
<circle cx="105" cy="105" r="80" fill="none" stroke="#7A5512" stroke-opacity=".4" stroke-width=".7"/>
<path d="{rose(105, 105, 36, 6, 3, 12, 5, 26)}" fill="none" stroke="#7A5512" stroke-opacity=".38" stroke-width=".5"/>
<text font-family="AB" font-size="13.2" letter-spacing="2.2" fill="#5C3F0C"><textPath href="#sr">{ring}</textPath></text>
<circle cx="105" cy="105" r="50" fill="none" stroke="#7A5512" stroke-opacity=".55" stroke-width="1"/>
<g transform="translate(84 80) scale(.48)"><path fill="#4A3209" d="{B.H_D}"/></g>
</svg>"""


def page(lines, sub, sub_top, circle, pill_right):
    h_white = f'<svg viewBox="0 0 87.1 100"><path fill="#fff" d="{B.H_D}"/></svg>'
    css = CSS.replace('__LP__', B.LP).replace('__F__', B.FONTS).replace('__SUBTOP__', str(sub_top))
    head = ''.join(f'<span>{l}</span>' for l in lines)
    body = f'''
<div class="brand">{h_white}<span>HARAAN</span></div>
{cert()}
<h1>{head}</h1>
<div class="tag">{sub}</div>
<img class="badge" src="{B.U(os.path.join(B.HERE, 'brand', 'en_badge_web_generic.png'))}" alt="Get it on Google Play">
<div class="serial">{SERIAL}</div>
{arcs()}
{seal()}
<div class="float"></div>
{CLOTH}
<div class="tile"><img src="{STORE}/ic_launcher_onyx_512.png"></div>
<div class="pill"><div class="ic">{IG}</div><span>haraan_official</span><span class="r">{pill_right}</span></div>
'''
    return f'<!doctype html><html><head><meta charset="utf-8">{css}</head><body>{body}</body></html>'


POSTERS = {
    'available-on-play-store': (['NOW', 'AVAILABLE'], 'Ball tracking, live scores, turfs &amp; events', 428, ('Out', 'Now'), 'Download now'),
}


def render(name, html):
    os.makedirs(OUT, exist_ok=True)
    tmp = os.path.join(B.HERE, f'_r-{name}.html')
    open(tmp, 'w', encoding='utf-8').write(html)
    png = os.path.join(OUT, f'{name}.png')
    subprocess.run([B.EDGE, '--headless=new', '--disable-gpu', '--hide-scrollbars', '--force-device-scale-factor=1',
                    f'--window-size={W},{H}', '--virtual-time-budget=4000', '--allow-file-access-from-files',
                    f'--screenshot={png}', B.U(tmp)], capture_output=True)
    os.remove(tmp)
    Image.open(png).convert('RGB').save(png)
    print('wrote', png)


if __name__ == '__main__':
    for old in os.listdir(OUT) if os.path.isdir(OUT) else []:
        os.remove(os.path.join(OUT, old))
    for name, args in POSTERS.items():
        render(name, page(*args))

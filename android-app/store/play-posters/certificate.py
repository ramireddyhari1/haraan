"""Second launch poster: a "Certificate of Release" in banknote / security-print style, 1080x1350.

Usage: python certificate.py  ->  ./out-launch/certificate-of-release.png
Ivory paper, navy intaglio-style ink, gold foil seal. Every number on it is real:
version + package from app/build.gradle.kts, the release date, and a QR code that
opens the actual Play listing. Reuses the guilloche/seal helpers in launch.py.
"""
import math, os
import qrcode
import build as B
import launch as L

PLAY_URL = f'https://play.google.com/store/apps/details?id={L.PACKAGE}'
NAVY, INK2, RED = '#0B2470', '#1E40AF', '#B42332'
W, H = 1080, 1350


def qr_svg(size):
    q = qrcode.QRCode(border=0, error_correction=qrcode.constants.ERROR_CORRECT_M)
    q.add_data(PLAY_URL)
    q.make(fit=True)
    m = q.get_matrix()
    n = len(m)
    d = ''.join(f'M{x},{y}h1v1h-1z' for y, row in enumerate(m) for x, v in enumerate(row) if v)
    return f'<svg viewBox="0 0 {n} {n}" width="{size}" height="{size}" shape-rendering="crispEdges"><path fill="{NAVY}" d="{d}"/></svg>'


def rope(x0, y0, x1, y1, band=26, n=7):
    """Guilloche rope border: interleaved sine strands running round the rectangle."""
    paths = []
    for j in range(n):
        ph = j * math.pi / n
        for (ax, ay, bx, by, nx, ny) in [(x0, y0, x1, y0, 0, 1), (x1, y0, x1, y1, -1, 0),
                                         (x1, y1, x0, y1, 0, -1), (x0, y1, x0, y0, 1, 0)]:
            L_ = math.hypot(bx - ax, by - ay)
            steps = int(L_ / 4)
            pts = []
            for i in range(steps + 1):
                t = i / steps
                off = band / 2 + band / 2 * math.sin(t * L_ / 11 + ph) * math.cos(t * L_ / 97)
                pts.append(f'{ax + (bx - ax) * t + nx * off:.1f},{ay + (by - ay) * t + ny * off:.1f}')
            paths.append('M' + ' L'.join(pts))
    return ' '.join(paths)


def corner(cx, cy):
    return (f'<path d="{L.rose(cx, cy, 44, 9, 4, 10, 4, 22)}" fill="none" stroke="{INK2}" stroke-opacity=".55" stroke-width=".6"/>'
            f'<circle cx="{cx}" cy="{cy}" r="30" fill="#F6F1E4"/><circle cx="{cx}" cy="{cy}" r="30" fill="none" stroke="{NAVY}" stroke-width="1"/>'
            f'<text x="{cx}" y="{cy + 10}" text-anchor="middle" font-family="AB" font-size="28" fill="{NAVY}">1.0</text>')


def page():
    lp, f = B.LP, B.FONTS
    serial = f'HRN {L.VERSION.replace(".", "")} {L.DATE.replace(" · ", "")[-4:]}'   # HRN 1086 2026
    micro = (L.MICRO * 20)
    medal = (f'<path d="{L.rose(540, 742, 196, 22, 10, 13, 5, 64)}" stroke="{INK2}" stroke-opacity=".42" stroke-width=".55"/>'
             f'<path d="{L.rose(540, 742, 150, 14, 7, 17, 6, 48)}" stroke="{NAVY}" stroke-opacity=".35" stroke-width=".5"/>')
    return f'''<!doctype html><html><head><meta charset="utf-8"><style>
@font-face{{font-family:AB;src:url({f}/archivo_black.ttf)}}
@font-face{{font-family:J;src:url({f}/plusjakartasans_semibold.ttf);font-weight:600}}
@font-face{{font-family:J;src:url({f}/plusjakartasans_medium.ttf);font-weight:500}}
@font-face{{font-family:PF;src:url({lp}/fonts/PlayfairDisplay.ttf)}}
@font-face{{font-family:PFI;src:url({lp}/fonts/PlayfairDisplay-Italic.ttf)}}
html,body{{margin:0;width:{W}px;height:{H}px;overflow:hidden}}
body{{position:relative;font-family:J,sans-serif;color:{NAVY};
 background:radial-gradient(800px 700px at 540px 640px,#FBF8F0,#F1EADA 75%,#E9E0CB)}}
svg.layer{{position:absolute;left:0;top:0}}
.c{{position:absolute;left:0;right:0;text-align:center}}
.brand{{top:132px;display:flex;justify-content:center;align-items:center;gap:14px;font-family:AB;font-size:26px;letter-spacing:.34em;text-indent:.34em}}
.brand svg{{width:26px;height:30px}}
.kick{{top:184px;display:flex;justify-content:center;align-items:center;gap:22px;font-family:PF;font-size:25px;letter-spacing:.42em;text-indent:.42em}}
.kick i{{display:block;width:90px;height:1px;background:{NAVY};opacity:.5}}
h1{{position:absolute;left:0;right:0;top:232px;margin:0;text-align:center;font-family:PF;font-weight:400;font-size:112px;line-height:1;letter-spacing:-.01em}}
.on{{top:362px;font-family:PFI;font-size:34px;color:{INK2}}}
.tile{{position:absolute;left:440px;top:642px;width:200px;height:200px;border-radius:46px;overflow:hidden;
 box-shadow:0 0 0 6px #F6F1E4,0 0 0 7.5px {NAVY},0 24px 40px rgba(11,36,112,.30)}}
.tile img{{width:100%;height:100%;display:block}}
.ser{{position:absolute;font-family:AB;font-size:27px;letter-spacing:.14em;color:{RED}}}
.ser small{{font-size:17px;letter-spacing:.2em;margin-right:8px;color:{NAVY};opacity:.7;font-family:J;font-weight:600}}
.qr{{position:absolute;left:128px;top:996px;padding:12px;background:#FBF8F0;border:1.5px solid {NAVY}}}
.qrl{{position:absolute;left:128px;width:174px;top:1192px;text-align:center;font-size:14px;letter-spacing:.24em;font-weight:600}}
.badge{{position:absolute;left:50%;top:1000px;width:360px;margin-left:-180px}}
.sig{{position:absolute;left:340px;right:340px;top:1146px;text-align:center;border-top:1px solid rgba(11,36,112,.55);padding-top:10px;
 font-size:14px;letter-spacing:.24em;font-weight:600}}
.sig b{{display:block;margin-top:6px;font-family:PFI;font-weight:400;font-size:20px;letter-spacing:.02em;color:{INK2}}}
.seal{{position:absolute;left:776px;top:990px;width:190px;height:190px;transform:rotate(-10deg);filter:drop-shadow(0 12px 18px rgba(90,60,10,.30))}}
.foot{{top:1226px;font-size:13px;letter-spacing:.3em;font-weight:600;opacity:.7}}
</style></head><body>
<svg class="layer" viewBox="0 0 {W} {H}" width="{W}" height="{H}">
 <defs><filter id="paper"><feTurbulence type="fractalNoise" baseFrequency=".9" numOctaves="2" seed="4"/>
  <feColorMatrix values="0 0 0 0 .45 0 0 0 0 .38 0 0 0 0 .25 0 0 0 .10 0"/></filter>
  <path id="mt" d="M84,1266 V84 H996 V1266"/><path id="mb" d="M84,1266 H996"/></defs>
 <rect width="{W}" height="{H}" filter="url(#paper)"/>
 <g fill="none" stroke="{INK2}" stroke-opacity=".10" stroke-width=".7">
  <path d="{L.rose(540, 520, 300, 40, 18, 7, 3, 60, 1.35, 1.25)}"/>
 </g>
 <rect x="30" y="30" width="1020" height="1290" fill="none" stroke="{NAVY}" stroke-width="2.2"/>
 <path d="{rope(44, 44, 1036, 1306)}" fill="none" stroke="{INK2}" stroke-opacity=".55" stroke-width=".7"/>
 <rect x="76" y="76" width="928" height="1198" fill="none" stroke="{NAVY}" stroke-width="1.2"/>
 <rect x="92" y="92" width="896" height="1166" fill="none" stroke="{NAVY}" stroke-opacity=".5" stroke-width=".6"/>
 <text font-family="J" font-weight="600" font-size="7.6" letter-spacing="1.3" fill="{NAVY}" fill-opacity=".6" dy="2.6">
  <textPath href="#mt">{micro}</textPath></text>
 <text font-family="J" font-weight="600" font-size="7.6" letter-spacing="1.3" fill="{NAVY}" fill-opacity=".6" dy="2.6">
  <textPath href="#mb" startOffset="14">{L.MICRO * 6}</textPath></text>
 {corner(150, 150)}{corner(930, 150)}
 <g fill="none">{medal}</g>
 <circle cx="540" cy="742" r="128" fill="none" stroke="{NAVY}" stroke-width="1.2"/>
 <circle cx="540" cy="742" r="122" fill="none" stroke="{NAVY}" stroke-opacity=".45" stroke-width=".6"/>
</svg>
<div class="c brand"><svg viewBox="0 0 87.1 100"><path fill="{NAVY}" d="{B.H_D}"/></svg><span>HARAAN</span></div>
<div class="c kick"><i></i><span>CERTIFICATE OF RELEASE</span><i></i></div>
<h1>Now Available</h1>
<div class="c on">on Google Play, for every Android phone</div>
<div class="c" style="top:432px;font-size:17px;letter-spacing:.3em;font-weight:600;opacity:.8">BALL TRACKING &nbsp;·&nbsp; LIVE SCORES &nbsp;·&nbsp; TURFS &nbsp;·&nbsp; EVENTS</div>
<div class="tile"><img src="{L.STORE}/ic_launcher_onyx_512.png"></div>
<div class="ser" style="left:128px;top:236px;transform:rotate(-90deg);transform-origin:0 0;top:520px"><small>Nº</small>{serial}</div>
<div class="ser" style="right:128px;top:548px;transform:rotate(90deg);transform-origin:100% 0;right:128px"><small>Nº</small>{serial}</div>
<div class="qr">{qr_svg(146)}</div>
<div class="qrl">SCAN TO INSTALL</div>
<img class="badge" src="{B.U(os.path.join(B.HERE, 'brand', 'en_badge_web_generic.png'))}" alt="Get it on Google Play">
<div class="sig">ISSUED {L.DATE.replace(' · ', ' . ')}<b>Andhra Pradesh, India</b></div>
{L.seal().replace('class="seal"', 'class="seal"')}
<div class="c foot">{L.PACKAGE.upper()} &nbsp;/&nbsp; VERSION {L.VERSION} &nbsp;/&nbsp; @HARAAN_OFFICIAL</div>
</body></html>'''


if __name__ == '__main__':
    L.render('certificate-of-release', page())

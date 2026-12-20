"""Instagram poster in the Telugu news-page format: light background, big black
quote-headline with one red phrase, a source line, a real person in front of three
gold-ringed circles. The circles hold crops of REAL app screens.

Usage: python news.py   -> out/haraan-news.png (1080x1350)
"""
import os, subprocess
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
STORE = os.path.abspath(os.path.join(HERE, '..'))
REPO = os.path.abspath(os.path.join(STORE, '..', '..'))
U = lambda p: 'file:///' + p.replace('\\', '/')
FONTS = U(os.path.join(STORE, '..', 'app', 'src', 'main', 'res', 'font'))
LP = U(os.path.join(STORE, 'login-posters'))
SHOTS = U(os.path.join(REPO, '.claude-shots'))
PSCR = U(os.path.join(STORE, 'play-posters', 'screens'))
EDGE = r'C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe'
W, HT = 1080, 1350
SW = 1272

HEADLINE = ('Move over CricHeroes? <r>Andhra&#8209;made Haraan ranks gully cricketers '
            'district by district</r>, with AI insights and ball tracking next.')
SOURCE = 'Gully cricketers on Haraan'
A = U(os.path.join(HERE, 'assets'))
CH_LOGO = os.path.join(HERE, 'assets', 'cricheroes-logo.png')   # drop the real logo here if you use it
# real rows from https://haraan.app/api/leaderboards/state?location=Andhra Pradesh&board=bowling (Dec 2026)
PODIUM = [  # (rank, name, line, avatar cut-out)
    (2, 'Sai Kumarreddy', '10 wkts · YSR Kadapa', 'HRN00176-20261206083948-gosyvh-cut.png'),
    (1, 'Muniprathap', '17 wkts · YSR Kadapa', 'HRN00179-20261205173709-dqlh8i-cut.png'),
    (3, 'M Siva', '7 wkts · YSR Kadapa', 'HRN00218-20261208150157-waac5v-cut.png'),
]


def medal(src, cx, cy, span, left, top, d, label):
    """Circle of diameter d showing `span` source px across, centred on source (cx, cy)."""
    k = d / span
    return (f'<div class="m" style="position:relative;width:{d}px;height:{d}px;flex:none">'
            f'<div class="in" style="background-image:url({src});background-size:{SW*k:.1f}px auto;'
            f'background-position:{d/2 - cx*k:.1f}px {d/2 - cy*k:.1f}px"></div>'
            f'<div class="lb">{label}</div></div>')


def html():
    css = f"""
@font-face{{font-family:J;src:url({FONTS}/plusjakartasans_extrabold.ttf);font-weight:800}}
@font-face{{font-family:J;src:url({FONTS}/plusjakartasans_bold.ttf);font-weight:700}}
@font-face{{font-family:J;src:url({FONTS}/plusjakartasans_medium.ttf);font-weight:500}}
@font-face{{font-family:PF;src:url({LP}/fonts/PlayfairDisplay.ttf)}}
html,body{{margin:0;width:{W}px;height:{HT}px;overflow:hidden}}
body{{position:relative;font-family:J,sans-serif;color:#111;
 background:radial-gradient(560px 380px at 540px 700px,rgba(255,196,80,.50),rgba(255,214,140,.16) 55%,transparent 78%),#FBF8F2}}
.logos{{position:absolute;left:0;right:0;top:30px;display:flex;justify-content:center;align-items:center;gap:26px}}
.logos .ch{{font-weight:800;font-size:34px;color:#8a8f99;letter-spacing:-.02em}}
.logos .ch img{{height:58px;display:block}}
.logos .vs{{font-family:PF;font-weight:700;font-style:italic;font-size:30px;color:#E3121B}}
.logos .hr{{display:flex;align-items:center;gap:12px;font-weight:800;font-size:34px;letter-spacing:.06em}}
.logos .hr img{{width:58px;height:58px;border-radius:14px;display:block}}
h1{{position:absolute;left:30px;right:30px;top:110px;margin:0;text-align:center;font-weight:800;font-size:49px;
 line-height:1.12;letter-spacing:-.025em;text-wrap:balance}}
h1 r{{color:#E3121B}}
.src{{position:absolute;right:58px;top:340px;font-family:PF;font-weight:700;font-size:24px;color:#222}}
.board{{position:absolute;left:0;right:0;top:388px;text-align:center;font-weight:800;font-size:22px;letter-spacing:.14em;
 text-transform:uppercase;color:#7a5a10}}
.pd{{position:absolute;text-align:center}}
.pd img{{display:block;margin:0 auto;filter:drop-shadow(0 16px 22px rgba(80,50,0,.28))}}
.pd .base{{margin-top:-6px;border-radius:14px 14px 0 0;padding:14px 10px 12px;color:#111;
 background:linear-gradient(180deg,#FFF6D6,#F2D38A)}}
.pd .base{{padding-top:10px}}
.pd .rk{{font-weight:800;font-size:40px;line-height:1;color:#B98320}}
.pd .nm{{font-weight:800;font-size:25px;letter-spacing:-.02em;margin-top:4px}}
.pd .ln{{font-weight:700;font-size:18px;color:#5c4a1c;margin-top:4px}}
.pd.one .base{{background:linear-gradient(180deg,#FFE9A3,#E2A93A);box-shadow:0 0 50px rgba(255,190,60,.6)}}
.pd.one .rk{{color:#6B4500;font-size:46px}}
.feat{{position:absolute;top:862px;display:flex;align-items:center;gap:18px;width:470px}}
.feat .m{{position:relative;flex:none}}
.feat h3{{margin:0;font-weight:800;font-size:27px;letter-spacing:-.02em}}
.feat p{{margin:4px 0 0;font-weight:500;font-size:18px;line-height:1.3;color:#444}}
.feat .soon{{display:inline-block;background:#FFD23F;color:#111;font-weight:800;font-size:17px;letter-spacing:.1em;padding:4px 10px;border-radius:6px;margin-top:8px}}
.m{{border-radius:50%;padding:7px;box-sizing:border-box;
 background:linear-gradient(150deg,#FFF3C4,#E2A93A 30%,#F9DA86 55%,#B98320 80%,#F3CC6A);
 box-shadow:0 0 40px rgba(255,190,60,.5),0 12px 26px rgba(120,80,0,.18)}}
.m .in{{width:100%;height:100%;border-radius:50%;background-repeat:no-repeat;background-color:#fff}}
.lb{{display:none}}
.oh{{position:absolute;left:40px;right:40px;top:1030px;display:flex;align-items:center;gap:14px;font-weight:800;font-size:22px;
 letter-spacing:.14em;text-transform:uppercase;color:#111}}
.oh i{{flex:1;height:2px;background:linear-gradient(90deg,#E2A93A,transparent)}}
.oh span{{color:#E3121B}}
.cards{{position:absolute;left:40px;right:40px;top:1072px;display:flex;gap:20px}}
.card{{flex:1;height:246px;border-radius:22px;background:#fff;overflow:hidden;
 box-shadow:0 0 0 1px rgba(17,17,17,.06),0 16px 34px rgba(80,50,0,.16)}}
.card .sh{{height:172px;background-repeat:no-repeat;border-bottom:1px solid #eee}}
.card .t{{padding:12px 16px 0;display:flex;align-items:baseline;gap:8px;white-space:nowrap}}
.card .t b{{font-weight:800;font-size:25px;letter-spacing:-.02em}}
.card .t span{{font-weight:700;font-size:17px;color:#6b7280}}
"""
    ch = (f'<img src="{U(CH_LOGO)}">' if os.path.exists(CH_LOGO) else 'CricHeroes')
    logos = (f'<div class="logos"><div class="ch">{ch}</div><div class="vs">vs</div>'
             f'<div class="hr"><img src="{U(os.path.join(STORE, "ic_launcher_playstore_v2.png"))}">HARAAN</div></div>')
    pos = {1: (395, 418, 290), 2: (95, 470, 245), 3: (740, 470, 245)}
    pod = ''
    for rk, nm, ln, img in PODIUM:
        x, y, w = pos[rk]
        base_h = 140 if rk == 1 else 115
        pod += (f'<div class="pd{" one" if rk == 1 else ""}" style="left:{x}px;top:{y}px;width:{w}px">'
                f'<img src="{A}/{img}" style="width:{w}px;height:{w}px">'
                f'<div class="base" style="height:{base_h}px;box-sizing:border-box"><div class="rk">{rk}</div>'
                f'<div class="nm">{nm}</div><div class="ln">{ln}</div></div></div>')
    feats = (
        '<div class="feat" style="left:50px">'
        + medal(f'{SHOTS}/insights-ai-read.png', 636, 760, 1080, 0, 0, 140, '')
        + '<div><h3>Advanced insights</h3><p>How you got out, where your runs go, an AI read of your game.</p></div></div>'
        '<div class="feat" style="left:560px">'
        + medal(f'{PSCR}/keep-balltrack.png', 640, 1000, 1000, 0, 0, 140, '')
        + '<div><h3>Ball tracking</h3><p>Speed, pitch and a 3D replay from one phone.</p><span class="soon">COMING SOON</span></div></div>'
    )
    def card(src, x0, y0, srcw, name, sub):
        k = 320 / srcw
        return (f'<div class="card"><div class="sh" style="background-image:url({src});background-size:{SW*k:.1f}px auto;'
                f'background-position:{-x0*k:.1f}px {-y0*k:.1f}px"></div><div class="t"><b>{name}</b><span>{sub}</span></div></div>')
    one = ('<div class="oh">One app <span>·</span> three things<i></i></div><div class="cards">'
           + card(f'{PSCR}/keep-actionboard.png', 0, 1000, 1272, 'ActionBoard', 'live scores')
           + card(f'{PSCR}/keep-pulse.png', 0, 1390, 1272, 'Pulse', 'turf booking')
           + card(f'{PSCR}/keep-events.png', 100, 1910, 1080, 'Events', 'tickets')
           + '</div>')
    body = (logos + f'<h1>{HEADLINE}</h1><div class="src">{SOURCE}</div>'
            + '<div class="board">Andhra Pradesh · top wicket-takers · Dec</div>' + pod + feats + one)
    return f'<!doctype html><html><head><meta charset="utf-8"><style>{css}</style></head><body>{body}</body></html>'


def render(name='haraan-news'):
    os.makedirs(os.path.join(HERE, 'out'), exist_ok=True)
    tmp = os.path.join(HERE, f'_r-{name}.html')
    open(tmp, 'w', encoding='utf-8').write(html())
    png = os.path.join(HERE, 'out', f'{name}.png')
    subprocess.run([EDGE, '--headless=new', '--disable-gpu', '--hide-scrollbars', '--force-device-scale-factor=1',
                    f'--window-size={W},{HT}', '--virtual-time-budget=4000', '--allow-file-access-from-files',
                    f'--screenshot={png}', U(tmp)], capture_output=True)
    os.remove(tmp)
    Image.open(png).convert('RGB').save(png)
    print('wrote', png)


if __name__ == '__main__':
    render()

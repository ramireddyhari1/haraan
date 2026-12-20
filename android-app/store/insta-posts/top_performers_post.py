"""Instagram carousel (2 slides, 1080x1350): Top run scorers + Top wicket-takers, Andhra Pradesh.

Format: stacked colour bars, one per player -- big figure + vertical unit on the left, the player's
Haraan AI avatar standing in the bar (head breaking out of the top edge), name set big on the right.
Every figure comes from the live state board API; every face is the player's own AI avatar cut-out.

Usage: python top_performers_post.py [--month 2026-12] [--state "Andhra Pradesh"]
  -> out/haraan-top-batters.png / .jpg  and  out/haraan-top-bowlers.png / .jpg
"""
import argparse, calendar, json, os, subprocess, urllib.parse, urllib.request
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
STORE = os.path.abspath(os.path.join(HERE, '..'))
U = lambda p: 'file:///' + p.replace('\\', '/')
LP = U(os.path.join(STORE, 'login-posters'))
FONTS = U(os.path.join(STORE, '..', 'app', 'src', 'main', 'res', 'font'))
H = json.load(open(os.path.join(STORE, 'icon-source', 'h_path.json')))
H_D = ' '.join('M' + ' L'.join(f'{x*100:.2f},{y*100:.2f}' for x, y in poly) + ' Z' for poly in H)
ICON = U(os.path.join(STORE, 'ic_launcher_playstore_v2.png'))
CHROME = r'C:\Program Files\Google\Chrome\Application\chrome.exe'
PROFILE = r'E:\haraan-build\tmp\chrome-render'
API = 'https://haraan.app/api/leaderboards/state'
AV_DIR = os.path.join(HERE, 'assets', 'avatars')
W, HT = 1080, 1350
N = 6

# bar fill, text colour, figure colour (rank 1 first)
BARS = [
    ('#FFD43B', '#0B1B4D', '#0B1B4D'),
    ('#1D4ED8', '#FFFFFF', '#FFFFFF'),
    ('#F4F6FB', '#0B1B4D', '#0B1B4D'),
    ('#0F9D58', '#FFFFFF', '#FFFFFF'),
    ('#38BDF8', '#0B1B4D', '#0B1B4D'),
    ('#F76707', '#FFFFFF', '#FFFFFF'),
]


def board(state, kind, month):
    q = {'location': state, 'board': kind}
    if month:
        q['month'] = month
    with urllib.request.urlopen(f'{API}?{urllib.parse.urlencode(q)}', timeout=30) as r:
        return json.load(r)


def avatar(row):
    """Local path of the player's AI avatar cut-out (downloaded once)."""
    rel = row.get('player_avatar_cut') or row.get('player_avatar')
    if not rel:
        return None
    os.makedirs(AV_DIR, exist_ok=True)
    path = os.path.join(AV_DIR, os.path.basename(rel))
    if not os.path.exists(path):
        urllib.request.urlretrieve('https://haraan.app' + rel, path)
    return path


def display_name(n):
    n = n.lstrip('@').strip()
    return ' '.join(w[:1].upper() + w[1:] for w in n.split())


def overs(balls):
    return f'{balls // 6}.{balls % 6}' if balls % 6 else str(balls // 6)


def bat_line(r):
    sr = r['runs'] * 100 / r['balls'] if r['balls'] else 0
    return f"{r['runs']} off {r['balls']} &middot; SR {sr:.0f} &middot; {r['matches']} matches"


def bowl_line(r):
    return f"{overs(r['balls_bowled'])} ov &middot; Econ {r['economy']:.2f} &middot; {r['matches']} matches"


def html(title, unit, rows, figure, line, month_label, state, year):
    css = f'''
@font-face{{font-family:BCN;src:url({LP}/fonts/BarlowCondensed-Black.ttf);font-weight:900}}
@font-face{{font-family:BCN;src:url({LP}/fonts/BarlowCondensed-BlackItalic.ttf);font-weight:900;font-style:italic}}
@font-face{{font-family:BCN;src:url({LP}/fonts/BarlowCondensed-SemiBold.ttf);font-weight:600}}
@font-face{{font-family:J;src:url({FONTS}/plusjakartasans_semibold.ttf);font-weight:600}}
@font-face{{font-family:J;src:url({FONTS}/plusjakartasans_bold.ttf);font-weight:700}}
html,body{{margin:0;width:{W}px;height:{HT}px;overflow:hidden}}
body{{position:relative;font-family:J,sans-serif;color:#fff;background:#0B1B4D}}
.field{{position:absolute;inset:0;z-index:0}}
.corner{{position:absolute;right:0;bottom:0;width:0;height:0;border-style:solid;border-width:0 0 330px 330px;
 border-color:transparent transparent #FFD43B transparent;z-index:1}}
.brand{{position:absolute;left:66px;top:60px;display:flex;align-items:center;gap:22px;z-index:5}}
.brand img{{width:112px;height:112px;border-radius:26px;display:block;
 box-shadow:0 0 0 2px rgba(255,255,255,.16),0 14px 28px rgba(3,10,35,.5)}}
.brand .lk{{font-family:BCN;text-transform:uppercase;padding-left:22px;border-left:2px solid rgba(255,255,255,.22)}}
.brand .lk span{{display:block;font-weight:600;font-size:20px;letter-spacing:.32em;color:#FFD43B}}
.brand .lk b{{display:block;font-weight:900;font-style:italic;font-size:50px;line-height:.9;letter-spacing:.01em;margin-top:6px}}
.brand .lk b em{{font-style:italic;color:#FFD43B}}
.ttl{{position:absolute;right:70px;top:50px;text-align:right;z-index:5;font-family:BCN;text-transform:uppercase}}
.ttl h1{{margin:0;font-weight:900;font-style:italic;font-size:92px;line-height:.86;letter-spacing:-.005em}}
.ttl p{{margin:8px 4px 0 0;font-weight:900;font-style:italic;font-size:30px;letter-spacing:.06em;color:#FFD43B}}
.list{{position:absolute;left:96px;right:96px;top:262px;z-index:3}}
.bar{{position:relative;height:148px;margin-bottom:14px;border-radius:4px;overflow:visible}}
.bar .bg{{position:absolute;inset:0;border-radius:4px;overflow:hidden;box-shadow:0 14px 30px rgba(3,10,35,.45)}}
.bar .wm{{position:absolute;right:-30px;top:-30px;width:190px;height:218px;opacity:.13;transform:rotate(-12deg)}}
.bar.r1 .bg::before{{content:"";position:absolute;left:0;top:0;bottom:0;width:12px;background:#0B1B4D;opacity:.85}}
.fig{{position:absolute;left:28px;top:0;bottom:0;width:230px;display:flex;align-items:center;justify-content:center;gap:4px}}
.fig b{{font-family:BCN;font-weight:900;font-size:112px;line-height:1;letter-spacing:-.02em}}
.fig i{{font-family:BCN;font-style:normal;font-weight:600;font-size:27px;letter-spacing:.14em;writing-mode:vertical-rl;
 transform:rotate(180deg);line-height:1;margin-left:2px}}
.av{{position:absolute;left:236px;bottom:0;width:210px;height:198px;overflow:hidden;z-index:4}}
.av img{{position:absolute;left:50%;bottom:-6px;width:222px;transform:translateX(-50%);
 filter:drop-shadow(0 6px 10px rgba(3,10,35,.35))}}
.nm{{position:absolute;left:466px;right:26px;top:0;bottom:0;display:flex;flex-direction:column;justify-content:center;z-index:5}}
.nm b{{font-family:BCN;font-weight:900;text-transform:uppercase;font-size:76px;line-height:.9;white-space:nowrap;letter-spacing:-.005em}}
.nm span{{font-size:20px;font-weight:600;margin-top:8px;opacity:.78;white-space:nowrap}}
.foot{{position:absolute;left:0;right:0;bottom:44px;z-index:5;display:flex;align-items:center;justify-content:center;gap:18px;
 font-family:BCN;font-weight:600;font-size:23px;letter-spacing:.3em;color:rgba(255,255,255,.8);text-transform:uppercase}}
.foot i{{display:block;width:40px;height:2px;background:rgba(255,255,255,.6)}}
'''
    # thin cricket-ground lines in the background: boundary, 30-yard circle, pitch + creases
    field = ('<svg class="field" width="1080" height="1350" fill="none" stroke="#fff" stroke-opacity=".07" stroke-width="2">'
             '<ellipse cx="540" cy="760" rx="760" ry="900"/><ellipse cx="540" cy="760" rx="380" ry="450"/>'
             '<rect x="508" y="560" width="64" height="400"/><path d="M478 600 H602 M478 920 H602"/>'
             '<circle cx="540" cy="760" r="6" fill="#fff" fill-opacity=".07"/></svg>')
    hmark = lambda fill: f'<svg viewBox="0 0 87.1 100"><path fill="{fill}" d="{H_D}"/></svg>'
    bars = []
    for i, r in enumerate(rows):
        fill, ink, figc = BARS[i]
        img = f'<img src="{U(r["_av"])}">' if r.get('_av') else ''
        bars.append(
            f'<div class="bar r{i+1}" style="color:{ink};z-index:{10+i}"><div class="bg" style="background:{fill}">'
            f'<div class="wm">{hmark(ink)}</div></div>'
            f'<div class="fig" style="color:{figc}"><b>{figure(r)}</b><i>{unit}</i></div>'
            f'<div class="av">{img}</div>'
            f'<div class="nm"><b>{display_name(r["name"])}</b><span>{line(r)}</span></div></div>')
    fit = '''<script>
document.fonts.ready.then(()=>{document.querySelectorAll('.nm b').forEach(b=>{let s=76;const w=b.parentElement.clientWidth;
 while(b.scrollWidth>w&&s>36){s-=2;b.style.fontSize=s+'px'}});document.body.dataset.done=1});</script>'''
    body = (field + '<div class="corner"></div>'
            f'<div class="brand"><img src="{ICON}"><div class="lk"><span>Haraan Cricket</span>'
            f'<b>{state.replace(" ", "<br>", 1)} <em>&rsquo;{year % 100:02d}</em></b></div></div>'
            f'<div class="ttl"><h1>{title}</h1><p>{month_label} &middot; State board</p></div>'
            '<div class="list">' + ''.join(bars) + '</div>'
            '<div class="foot"><i></i><span>Scored ball by ball on Haraan</span><i></i></div>')
    return f'<!doctype html><html><head><meta charset="utf-8"><style>{css}</style></head><body>{body}{fit}</body></html>'


def render(doc, name):
    os.makedirs(os.path.join(HERE, 'out'), exist_ok=True)
    tmp = os.path.join(HERE, f'_r-{name}.html')
    open(tmp, 'w', encoding='utf-8').write(doc)
    png = os.path.join(HERE, 'out', f'{name}.png')
    subprocess.run([CHROME, '--headless=new', '--disable-gpu', '--user-data-dir=' + PROFILE, '--hide-scrollbars',
                    '--force-device-scale-factor=1', f'--window-size={W},{HT}', '--virtual-time-budget=6000',
                    '--allow-file-access-from-files', f'--screenshot={png}', U(tmp)], capture_output=True)
    os.remove(tmp)
    im = Image.open(png).convert('RGB')
    im.save(png)
    im.save(png[:-4] + '.jpg', quality=95)
    print('wrote', png)


if __name__ == '__main__':
    ap = argparse.ArgumentParser()
    ap.add_argument('--month', default='')
    ap.add_argument('--state', default='Andhra Pradesh')
    a = ap.parse_args()

    bat = board(a.state, 'batting', a.month)
    bowl = board(a.state, 'bowling', a.month)
    y, m = map(int, bat['month'].split('-'))
    month_label = f'{calendar.month_name[m]} {y}'

    batters = sorted((r for r in bat['data'] if r['runs'] > 0),
                     key=lambda r: (-r['runs'], r['balls']))[:N]
    bowlers = sorted((r for r in bowl['data'] if r['wickets'] > 0),
                     key=lambda r: (-r['wickets'], r['economy']))[:N]
    for r in batters + bowlers:
        r['_av'] = avatar(r)

    render(html('Top run<br>scorers', 'RUNS', batters, lambda r: r['runs'], bat_line, month_label, a.state, y),
           'haraan-top-batters')
    render(html('Top wicket<br>takers', 'WKTS', bowlers, lambda r: r['wickets'], bowl_line, month_label, a.state, y),
           'haraan-top-bowlers')

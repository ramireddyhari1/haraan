# Turns the cricket partner banner (banner.html) into the badminton version (badminton.html).
import re, segno, sys
s = open('banner.html', encoding='utf8').read()

# ---------- QR ----------
URL = sys.argv[1] if len(sys.argv) > 1 else 'https://haraan.app/gamehub'
q = segno.make(URL, error='h'); m = list(q.matrix); n = len(m); d = []
for y, row in enumerate(m):
    x = 0
    while x < n:
        if row[x]:
            st = x
            while x < n and row[x]: x += 1
            d.append(f'M{st} {y}h{x-st}v1h-{x-st}z')
        else:
            x += 1
qr = f'<svg class="qrsvg" viewBox="0 0 {n} {n}" shape-rendering="crispEdges"><path d="{"".join(d)}" fill="#0A1E3F"/></svg>'
s = re.sub(r'<svg class="qrsvg".*?</svg>', lambda _: qr, s, flags=re.S)

# ---------- court diagram: regulation 13.40 x 6.10 m, singles lines ----------
k = 236 / 6.1; X0, Y0 = round((790 - 13.4 * 236 / 6.1) / 2), 176
X = lambda v: round(X0 + v * k, 1)
Y = lambda v: round(Y0 + v * k, 1)
L, W = 13.4, 6.1
c = []
c.append(f'<rect x="{X(-0.9)}" y="{Y(-0.5)}" width="{round((L+1.8)*k,1)}" height="{round((W+1.0)*k,1)}" fill="#0E2B5C"/>')
c.append(f'<rect x="{X(0)}" y="{Y(0)}" width="{round(L*k,1)}" height="{round(W*k,1)}" fill="#1557B4"/>')
# server (left half) on an even score serves from the right service court = lower half when facing the net
c.append(f'<rect x="{X(0)}" y="{Y(3.05)}" width="{round(4.72*k,1)}" height="{round((5.64-3.05)*k,1)}" fill="#3E8BEA"/>')
c.append(f'<rect x="{X(8.68)}" y="{Y(0.46)}" width="{round((L-8.68)*k,1)}" height="{round((3.05-0.46)*k,1)}" fill="#1F64C2"/>')
lines = [(0,0,L,0),(0,W,L,W),(0,0,0,W),(L,0,L,W),(0,.46,L,.46),(0,5.64,L,5.64),
         (4.72,0,4.72,W),(8.68,0,8.68,W),(.76,0,.76,W),(12.64,0,12.64,W),(0,3.05,4.72,3.05),(8.68,3.05,L,3.05)]
for a, b, e, f in lines:
    c.append(f'<line x1="{X(a)}" y1="{Y(b)}" x2="{X(e)}" y2="{Y(f)}" stroke="#FFFFFF" stroke-width="2"/>')
c.append(f'<rect x="{X(8.68)}" y="{Y(0.46)}" width="{round((L-8.68)*k,1)}" height="{round((3.05-0.46)*k,1)}" fill="none" stroke="#F2A93B" stroke-width="2.5" stroke-dasharray="8 6"/>')
c.append(f'<rect x="{X(0)}" y="{Y(3.05)}" width="{round(4.72*k,1)}" height="{round((5.64-3.05)*k,1)}" fill="none" stroke="#F2A93B" stroke-width="3.5"/>')
c.append(f'<line x1="{X(6.7)}" y1="{Y(-0.25)}" x2="{X(6.7)}" y2="{Y(W+0.25)}" stroke="#EAF2FF" stroke-width="5"/>')
c.append(f'<line x1="{X(6.7)}" y1="{Y(-0.25)}" x2="{X(6.7)}" y2="{Y(W+0.25)}" stroke="#0A1E3F" stroke-width="1.5" stroke-dasharray="2 3"/>')
for yy in (-0.3, W + 0.3):
    c.append(f'<circle cx="{X(6.7)}" cy="{Y(yy)}" r="6" fill="#EAF2FF"/>')
sx, sy = X(3.3), Y(4.35); rx, ry = X(10.6), Y(1.75)
c.append(f'<path d="M{sx} {sy} Q {X(7.0)} {Y(1.2)} {rx-14} {ry+4}" fill="none" stroke="#F2A93B" stroke-width="3.5" stroke-dasharray="10 7" stroke-linecap="round"/>')
c.append(f'<path d="M{rx-26} {ry-6} L {rx-12} {ry+4} L {rx-28} {ry+10}" fill="none" stroke="#F2A93B" stroke-width="3.5" stroke-linecap="round" stroke-linejoin="round"/>')
c.append(f'<circle cx="{sx}" cy="{sy}" r="15" fill="#F2A93B" stroke="#0A1E3F" stroke-width="3"/><text x="{sx}" y="{sy+6}" text-anchor="middle" font-family="PJS" font-weight="800" font-size="16" fill="#0A1E3F">S</text>')
c.append(f'<circle cx="{rx}" cy="{ry}" r="15" fill="#FFFFFF" stroke="#0A1E3F" stroke-width="3"/><text x="{rx}" y="{ry+6}" text-anchor="middle" font-family="PJS" font-weight="800" font-size="16" fill="#0A1E3F">R</text>')
c.append(f'<text x="{X(0.25)}" y="{Y(W+0.36)}" font-family="PJS" font-weight="800" font-size="13" letter-spacing="2" fill="#FFFFFF">A. SHARMA · SERVING</text>')
c.append(f'<text x="{X(13.15)}" y="{Y(-0.12)}" text-anchor="end" font-family="PJS" font-weight="800" font-size="13" letter-spacing="2" fill="#FFFFFF">K. RAO · RECEIVING</text>')
c.append(f'<text x="{X(13.15)}" y="{Y(W+0.36)}" text-anchor="end" font-family="PJS" font-weight="700" font-size="12" letter-spacing="2" fill="#9DBBE8">13.40 × 6.10 m</text>')
court_svg = '<svg viewBox="0 0 790 432">' + ''.join(c) + '</svg>'

card1 = f'''<section class="abs card c1">
  <div class="media court">
    {court_svg}
    <div class="bug">
      <div class="bh"><span><i></i>LIVE · GAME 2</span><em>GAME POINT</em></div>
      <div class="br srv"><span>A. SHARMA</span><b>20</b></div>
      <div class="br"><span>K. RAO</span><b>18</b></div>
    </div>
    <div class="rule">SERVER ON 20 · EVEN SCORE <span>&rarr;</span> RIGHT COURT</div>
  </div>
  <div class="capt"><div class="n">01</div><div>
    <h2>LIVE RALLY SCORING</h2>
    <p>Score every rally live. Haraan's <b>Actionboard</b> shows the server, service court and game point.</p></div></div>
</section>'''
s = re.sub(r'<!-- 01 -->\s*<section class="abs card c1">.*?</section>', lambda _: '<!-- 01 -->\n' + card1, s, flags=re.S)

card2 = '''<section class="abs card c2">
  <div class="media">
    <div class="board ins">
      <small><i></i>GAME 1 · A. SHARMA 21–17</small>
      <div class="st"><b>11–8</b><span>Lead at the interval</span></div>
      <div class="st"><b>12</b><span>Points won on serve</span></div>
      <div class="st"><b>1/1</b><span>Game points converted</span></div>
    </div>
    <div class="phonewrap"><div class="phone"><div class="screen">
      <div class="notch"></div>
      <div class="sb"><span>7:42</span><span>●●● 5G</span></div>
      <div class="apphead"><b>Actionboard</b><span class="livepill"><i></i>LIVE</span></div>
      <div class="scorecard">
        <div class="meta">BADMINTON · SINGLES · GAME 2</div>
        <div class="team"><span class="n">A. Sharma <span class="sv"></span></span><span class="s">20</span></div>
        <div class="team dim"><span class="n">K. Rao</span><span class="s">18</span></div>
        <div class="rr"><span><b>GAME POINT</b></span><span>Serving · <b>right court</b></span></div>
      </div>
      <div class="sec">INSIGHTS · GAME 1</div>
      <div class="ibar"><span>Points on serve</span><div><i style="width:63%"></i><em style="width:37%"></em></div><span class="v"><b>12</b> · 7</span></div>
      <div class="ibar"><span>At the interval</span><div><i style="width:58%"></i><em style="width:42%"></em></div><span class="v"><b>11</b> · 8</span></div>
      <div class="sec">GAMES</div>
      <div class="bat">
        <div class="row"><span>Game 1</span><span><b>21–17</b> <span class="st">Sharma</span></span></div>
        <div class="row"><span>Game 2 <span class="on"></span></span><span><b>20–18</b> <span class="st">live</span></span></div>
      </div>
      <div class="event"><span class="tag">GP</span><p>Game point, Sharma 20–18.<br><span>Rally 38 · updated just now</span></p></div>
    </div></div></div>
  </div>
  <div class="capt"><div class="n">02</div><div>
    <h2>RALLY-BY-RALLY INSIGHTS</h2>
    <p>After every game, see points won on serve, the score at the interval and how each game point was played.</p></div></div>
</section>'''
s = re.sub(r'<!-- 02 -->\s*<section class="abs card c2">.*?</section>', lambda _: '<!-- 02 -->\n' + card2, s, flags=re.S)

css = '''
/* badminton: court card */
.media.court{background:#0A1E3F}
.bug{position:absolute;left:22px;top:20px;width:262px;background:rgba(10,30,63,.96);border:1px solid rgba(234,242,255,.16);color:#fff}
.bug .bh{display:flex;justify-content:space-between;align-items:center;padding:8px 12px;border-bottom:1px solid rgba(234,242,255,.14);font-weight:800;font-size:12px;letter-spacing:.16em;color:#9DBBE8}
.bug .bh span{display:flex;align-items:center;gap:7px}
.bug .bh i{width:8px;height:8px;border-radius:50%;background:var(--amber)}
.bug .bh em{font-style:normal;background:var(--amber);color:var(--navy);padding:3px 7px;font-size:11px;letter-spacing:.12em}
.bug .br{display:flex;justify-content:space-between;align-items:center;padding:5px 12px 6px;font-weight:700;font-size:17px;letter-spacing:.04em}
.bug .br b{font-family:Bahn;font-variation-settings:"wdth" 75,"wght" 700;font-size:38px;line-height:1}
.bug .br.srv span:after{content:"";display:inline-block;width:9px;height:9px;border-radius:50%;background:var(--amber);margin-left:9px;vertical-align:2px}
.bug .br+.br{border-top:1px solid rgba(234,242,255,.1)}
.bug .br:not(.srv){color:#BFD3F2}
.rule{position:absolute;right:22px;top:24px;background:var(--white);color:var(--navy);padding:9px 14px;font-weight:800;font-size:14px;letter-spacing:.14em}
.rule span{color:var(--cobalt)}
/* badminton: insights board */
.board.ins small{margin-bottom:8px}
.board.ins .st{margin-top:18px;padding-top:14px;border-top:1px solid rgba(234,242,255,.16)}
.board.ins small + .st{border-top:0;padding-top:0}
.board.ins .st b{display:block;font-family:Bahn;font-variation-settings:"wdth" 75,"wght" 700;font-size:72px;line-height:.9;color:#fff}
.board.ins .st span{display:block;margin-top:4px;font-weight:700;font-size:18px;letter-spacing:.06em;color:#9DBBE8}
.sv{display:inline-block;width:7px;height:7px;border-radius:50%;background:var(--amber);margin-left:6px;vertical-align:1px}
.ibar{display:grid;grid-template-columns:86px 1fr 46px;align-items:center;gap:8px;padding:9px 16px 0;font-size:11px;font-weight:600;color:var(--navy)}
.ibar div{display:flex;height:8px;border-radius:4px;overflow:hidden;background:#E6EDF8}
.ibar i{background:var(--cobalt)}.ibar em{background:#C9DAF3}
.ibar .v{text-align:right;color:#6E85A8}.ibar .v b{color:var(--navy)}
'''
s = s.replace('</style>', css + '</style>')

venue = sys.argv[2] if len(sys.argv) > 2 else 'YOUR VENUE NAME'
mgr = sys.argv[3] if len(sys.argv) > 3 else 'NAME'
phone = sys.argv[4] if len(sys.argv) > 4 else 'XXXXX XXXXX'
rep = [
    ('<span class="side l">BALL TRACKING</span>', '<span class="side l">COURT BOOKING</span>'),
    ('<div class="abs eyebrow">OFFICIAL <b>HARAAN</b></div>', '<div class="abs eyebrow">OFFICIAL HARAAN <b>BADMINTON</b></div>'),
    ('<span>CLASSIC SPORTS ARENA</span>', f'<span>{venue}</span>'),
    ('YOUR GAME. YOUR SCORES.<i></i><b>TRACKED LIVE.</b>', 'YOUR GAME. YOUR SCORES.<i></i><b>EVERY RALLY LIVE.</b>'),
    ('<div><small>01</small>ADVANCED BALL TRACKING EXPERIENCE</div>', '<div><small>01</small>BOOK COURTS ONLINE</div>'),
    ('<div><small>02</small>REAL-TIME SCORE UPDATES</div>', '<div><small>02</small>LIVE RALLY SCORING</div>'),
    ('<div><small>03</small>DIGITAL MATCH EXPERIENCE</div>', '<div><small>03</small>RALLY-BY-RALLY INSIGHTS</div>'),
    ('<div><small>04</small>SMART SPORTS TECHNOLOGY</div>', '<div><small>04</small>DIGITAL MATCH EXPERIENCE</div>'),
    ('<h3>PLAY HERE. <span>TRACK EVERY BALL.</span><br>FOLLOW EVERY SCORE.</h3>', '<h3>PLAY HERE. <span>SCORE EVERY RALLY.</span><br>FOLLOW EVERY GAME.</h3>'),
    ('<small>VENUE MANAGER · <em>SAI</em></small><span class="ph"><span>+91</span>63053 50744</span>',
     f'<small>VENUE MANAGER · <em>{mgr}</em></small><span class="ph"><span>+91</span>{phone}</span>'),
    ('<title>Haraan Partner Venue Banner</title>', '<title>Haraan Badminton Venue Banner</title>'),
]
for a, b in rep:
    assert a in s, a[:50]
    s = s.replace(a, b)
open('badminton.html', 'w', encoding='utf8').write(s)
print('ok, qr modules', n, 'url', URL)

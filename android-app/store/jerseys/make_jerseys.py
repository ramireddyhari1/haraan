"""Haraan player jerseys: flat sublimation print artwork.

Writes one SVG sheet per kit (all pattern pieces, adult M, units = mm) plus a
PNG preview of each, rendered with headless Edge so the Google fonts load.

    python make_jerseys.py            # SVG sheets + HTML wrappers
    python make_jerseys.py --png      # also render PNG previews (needs Edge)

The H mark comes from ../icon-source/h_path.json (the traced app-icon vector;
three separate pieces, never redraw it as one H).
"""
import json, math, os, subprocess, sys

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, 'out')
H_LOOPS = json.load(open(os.path.join(HERE, '..', 'icon-source', 'h_path.json')))
H_D = ' '.join('M' + ' L'.join('%.2f %.2f' % (x * 100, y * 100) for x, y in loop) + 'Z' for loop in H_LOOPS)

NAME, NUMBER = 'YOUR NAME', '7'   # placeholder: the buyer types these at checkout

KITS = {
    'home':  dict(title='HOME · ROYAL', body='#2563EB', sleeve='#2563EB', panel='#FFFFFF', arc='#FFFFFF',
                  collar='#0A2A93', dots='#0A2A93', mark='#FFFFFF', name='#FFFFFF', num='#FFFFFF'),
    'away':  dict(title='AWAY · CHALK', body='#F7F8FB', sleeve='#F7F8FB', panel='#2563EB', arc='#2563EB',
                  collar='#2563EB', dots='#6E97F2', mark='#2563EB', name='#0A2A93', num='#2563EB'),
    'night': dict(title='THIRD · FLOODLIGHT', body='#111A2B', sleeve='#111A2B', panel='#00C853', arc='#00C853',
                  collar='#111A2B', dots='#0E7A3C', mark='#00C853', name='#FFFFFF', num='#00C853'),
}

# ---- pattern pieces (mm, adult M, seam allowance NOT included) ----
FRONT = ('M190 0 L40 45 C50 140 40 235 0 250 L10 740 Q280 752 550 740 L560 250 '
         'C520 235 510 140 520 45 L370 0 C365 60 320 95 280 95 C240 95 195 60 190 0 Z')
BACK = ('M190 0 L40 45 C50 140 40 235 0 250 L10 740 Q280 752 550 740 L560 250 '
        'C520 235 510 140 520 45 L370 0 C360 20 320 28 280 28 C240 28 200 20 190 0 Z')
SLEEVE = 'M0 170 C60 160 160 0 260 0 C360 0 460 160 520 170 L410 600 L110 600 Z'
COLLAR = 'M0 0 L440 0 L425 90 L15 90 Z'
CUFF = 'M0 0 L230 0 L230 70 L0 70 Z'
PLACKET = 'M0 0 L36 0 L36 160 L0 160 Z'


def halftone(x0, x1, y_start, y_end, color, step=14, rmax=6.6, side_c=None, side_w=None):
    """Dots that grow from y_start (none) to y_end (rmax), bigger toward the sides."""
    out = []
    row = 0
    y = y_start
    while y <= y_end + step:
        off = step / 2 if row % 2 else 0
        x = x0 + off
        t = max(0.0, min(1.0, (y - y_start) / (y_end - y_start)))
        while x <= x1:
            side = 1.0
            if side_c is not None:
                side = 0.55 + 0.45 * min(1.0, abs(x - side_c) / side_w)
            r = rmax * (t ** 1.25) * side
            if r > 0.6:
                out.append('<circle cx="%.1f" cy="%.1f" r="%.2f"/>' % (x, y, r))
            x += step
        y += step
        row += 1
    return '<g fill="%s">%s</g>' % (color, ''.join(out))


def h_mark(x, y, height, color):
    s = height / 100.0
    return '<path transform="translate(%.1f %.1f) scale(%.4f)" d="%s" fill="%s"/>' % (x, y, s, H_D, color)


def piece(pid, outline, x, y, w, h, label, art):
    return ('<g transform="translate(%d %d)">'
            '<clipPath id="c-%s"><path d="%s"/></clipPath>'
            '<g clip-path="url(#c-%s)">%s</g>'
            '<path d="%s" fill="none" stroke="#111" stroke-width="0.8" stroke-dasharray="6 4"/>'
            '<text x="%.1f" y="%d" text-anchor="middle" font-family="Plus Jakarta Sans" font-size="16" '
            'font-weight="700" fill="#3B4556" letter-spacing="1.5">%s</text></g>'
            % (x, y, pid, outline, pid, art, outline, w / 2, h + 34, label))


def sheet(kid, k):
    W, H = 2340, 1060
    body_front = (
        '<rect x="-20" y="-20" width="600" height="800" fill="%(body)s"/>'
        '<path d="M0 250 C40 400 70 600 82 760 L-20 760 L-20 250 Z" fill="%(panel)s"/>'
        '<path d="M560 250 C520 400 490 600 478 760 L580 760 L580 250 Z" fill="%(panel)s"/>' % k
        + halftone(0, 560, 330, 740, k['dots'], side_c=280, side_w=200)
        + '<path d="M30 150 C110 118 200 108 262 110" fill="none" stroke="%(arc)s" stroke-width="12"/>'
          '<path d="M298 110 C360 108 450 118 530 150" fill="none" stroke="%(arc)s" stroke-width="12"/>' % k
        + h_mark(372, 168, 70, k['mark'])
        + '<text x="402" y="270" text-anchor="middle" font-family="Plus Jakarta Sans" font-weight="800" '
          'font-size="20" letter-spacing="5" fill="%s">HARAAN</text>' % k['name']
        + '<path d="M262 95 L262 245 L298 245 L298 95" fill="none" stroke="#111" stroke-width="0.8" stroke-dasharray="2 3"/>'
    )
    body_back = (
        '<rect x="-20" y="-20" width="600" height="800" fill="%(body)s"/>'
        '<path d="M0 250 C40 400 70 600 82 760 L-20 760 L-20 250 Z" fill="%(panel)s"/>'
        '<path d="M560 250 C520 400 490 600 478 760 L580 760 L580 250 Z" fill="%(panel)s"/>' % k
        + halftone(0, 560, 360, 740, k['dots'], side_c=280, side_w=200)
        + '<path d="M30 140 C150 92 410 92 530 140" fill="none" stroke="%(arc)s" stroke-width="12"/>' % k
        + h_mark(263, 44, 36, k['mark'])
        + '<text x="280" y="232" text-anchor="middle" font-family="Barlow Condensed" font-weight="800" '
          'font-size="84" letter-spacing="2" fill="%s">%s</text>' % (k['name'], NAME)
        + '<text x="280" y="560" text-anchor="middle" font-family="Barlow Condensed" font-weight="800" '
          'font-size="330" fill="%s">%s</text>' % (k['num'], NUMBER)
    )
    sleeve = (
        '<rect x="-20" y="-20" width="560" height="640" fill="%(sleeve)s"/>'
        '<path d="M253 -20 L267 -20 L267 620 L253 620 Z" fill="%(panel)s"/>' % k
        + halftone(0, 520, 380, 600, k['dots'], step=12, rmax=5.6)
    )
    trims = lambda d: '<rect x="-10" y="-10" width="460" height="110" fill="%s"/>' % k['collar']
    cuff = '<rect x="-10" y="-10" width="250" height="90" fill="%s"/>' % k['collar'] \
           + '<rect x="-10" y="52" width="250" height="6" fill="%s"/>' % k['panel']
    placket = '<rect x="-10" y="-10" width="60" height="180" fill="%s"/>' % k['body'] \
              + '<circle cx="18" cy="60" r="5" fill="%s"/><circle cx="18" cy="115" r="5" fill="%s"/>' % (k['collar'], k['collar'])
    collar = trims(None) + '<rect x="-10" y="70" width="460" height="6" fill="%s"/>' % k['panel']

    parts = [
        piece('f', FRONT, 20, 70, 560, 752, 'FRONT · 1 pc', body_front),
        piece('b', BACK, 620, 70, 560, 752, 'BACK · 1 pc', body_back),
        piece('sl', SLEEVE, 1220, 70, 520, 600, 'LEFT SLEEVE · 1 pc', sleeve),
        piece('sr', SLEEVE, 1790, 70, 520, 600, 'RIGHT SLEEVE · 1 pc', sleeve),
        piece('co', COLLAR, 1220, 760, 440, 90, 'COLLAR · 2 pc (outer + under)', collar),
        piece('cu1', CUFF, 1700, 760, 230, 70, 'CUFF · 2 pc', cuff),
        piece('pl', PLACKET, 1990, 760, 36, 160, 'PLACKET · 2 pc', placket),
    ]
    head = ('<text x="20" y="40" font-family="Plus Jakarta Sans" font-weight="800" font-size="28" fill="#0B1220">'
            'HARAAN PLAYER JERSEY — %s</text>'
            '<text x="2320" y="40" text-anchor="end" font-family="Plus Jakarta Sans" font-weight="600" font-size="16" fill="#3B4556">'
            'Adult M · mm · sublimation · add seam allowance + 10 mm bleed · dashed = cut line, dotted = placket slit</text>'
            % k['title'])
    return ('<svg xmlns="http://www.w3.org/2000/svg" width="%dmm" height="%dmm" viewBox="0 0 %d %d">'
            '<rect width="%d" height="%d" fill="#FFFFFF"/>%s%s</svg>' % (W, H, W, H, W, H, head, ''.join(parts)))


def main():
    os.makedirs(OUT, exist_ok=True)
    fonts = ('<link href="https://fonts.googleapis.com/css2?family=Plus+Jakarta+Sans:wght@600;700;800'
             '&family=Barlow+Condensed:wght@800&display=swap" rel="stylesheet">')
    for kid, k in KITS.items():
        svg = sheet(kid, k)
        open(os.path.join(OUT, 'jersey-%s-print.svg' % kid), 'w', encoding='utf8', newline='\n').write(svg)
        html = ('<html><head>%s<style>body{margin:0}svg{display:block;width:2340px;height:1060px}</style></head>'
                '<body>%s</body></html>' % (fonts, svg))
        hp = os.path.join(OUT, 'jersey-%s-print.html' % kid)
        open(hp, 'w', encoding='utf8', newline='\n').write(html)
        if '--png' in sys.argv:
            edge = r'C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe'
            subprocess.run([edge, '--headless=new', '--disable-gpu', '--virtual-time-budget=5000',
                            '--window-size=2340,1060', '--screenshot=' + os.path.join(OUT, 'jersey-%s-print.png' % kid),
                            'file:///' + hp.replace('\\', '/')], capture_output=True)
    print('wrote', OUT)


if __name__ == '__main__':
    main()

"""Render login posters (1080x1920) from <name>.tpl.html to <name>.png / .jpg.

Usage: python build.py                 # every *.tpl.html in this folder
       python build.py events-poster   # just one
Needs Microsoft Edge (headless) and Pillow.

Placeholders a template may use:
  __F__     file URL of the app's font folder (Plus Jakarta Sans)
  __H__     SVG path data of the Haraan H mark, in a 0 0 87.1 100 box
  __BASE__  the shared CSS in _base.css
  __NET__   the net-mesh lines used by commerce-poster

Phone-safe area: tall phones crop ~100px off each side and the login sheet
covers everything below ~y=1200, so keep content inside x 120-960, y < 1200.
"""
import glob, json, os, subprocess, sys
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.abspath(os.path.join(HERE, '..', '..'))
FONTS = 'file:///' + os.path.join(ROOT, 'app', 'src', 'main', 'res', 'font').replace('\\', '/')
H = json.load(open(os.path.join(ROOT, 'store', 'icon-source', 'h_path.json')))
H_D = ' '.join('M' + ' L'.join(f'{x*100:.2f},{y*100:.2f}' for x, y in poly) + ' Z' for poly in H)
BASE = open(os.path.join(HERE, '_base.css'), encoding='utf-8').read()
EDGE = r'C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe'


def render(name):
    t = open(os.path.join(HERE, f'{name}.tpl.html'), encoding='utf-8').read()
    t = t.replace('__BASE__', BASE).replace('__F__', FONTS).replace('__H__', H_D)
    t = t.replace('__NET__', ''.join(f'<line x1="{x}" y1="470" x2="{x}" y2="560"/>' for x in range(280, 830, 30)))
    html = os.path.join(HERE, f'_render-{name}.html')
    open(html, 'w', encoding='utf-8').write(t)
    png = os.path.join(HERE, f'{name}.png')
    subprocess.run([EDGE, '--headless=new', '--disable-gpu', '--hide-scrollbars',
                    '--force-device-scale-factor=1', '--window-size=1080,1920',
                    '--virtual-time-budget=3000', '--allow-file-access-from-files',
                    f'--screenshot={png}', 'file:///' + html.replace('\\', '/')], capture_output=True)
    os.remove(html)
    Image.open(png).convert('RGB').save(os.path.join(HERE, f'{name}.jpg'), quality=88, optimize=True)
    print('wrote', name)


names = sys.argv[1:] or [os.path.basename(p)[:-len('.tpl.html')] for p in glob.glob(os.path.join(HERE, '*.tpl.html'))]
for n in names:
    render(n)

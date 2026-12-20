"""Play Store 512x512 icon: white three-piece H over the royal-blue ramp, with a giant
cropped, tilted H echo in the background (not a plain plate). Renders with headless Edge.

Usage: python make_play_icon.py  -> ../ic_launcher_playstore_v2.png (+ preview sizes)
"""
import json, os, subprocess
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
H = json.load(open(os.path.join(HERE, 'h_path.json')))
D = ' '.join('M' + ' L'.join(f'{x*100:.2f},{y*100:.2f}' for x, y in poly) + ' Z' for poly in H)
EDGE = r'C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe'
OUT = os.path.join(HERE, '..', 'ic_launcher_playstore_v2.png')

SVG = f'''<svg xmlns="http://www.w3.org/2000/svg" width="512" height="512" viewBox="0 0 512 512">
<defs>
 <linearGradient id="ramp" x1="0" y1="0" x2="1" y2="1">
  <stop offset="0" stop-color="#4D8BFF"/><stop offset=".55" stop-color="#2563EB"/><stop offset="1" stop-color="#0A2A93"/>
 </linearGradient>
 <radialGradient id="light" cx=".18" cy=".12" r=".7">
  <stop offset="0" stop-color="#fff" stop-opacity=".28"/><stop offset="1" stop-color="#fff" stop-opacity="0"/>
 </radialGradient>
 <radialGradient id="shade" cx=".95" cy="1" r=".75">
  <stop offset="0" stop-color="#04144B" stop-opacity=".55"/><stop offset="1" stop-color="#04144B" stop-opacity="0"/>
 </radialGradient>
 <linearGradient id="echo" x1="0" y1="0" x2="1" y2="1">
  <stop offset="0" stop-color="#A9C4FF" stop-opacity=".26"/><stop offset="1" stop-color="#6E98FF" stop-opacity=".16"/>
 </linearGradient>
 <filter id="sh" x="-20%" y="-20%" width="140%" height="140%">
  <feDropShadow dx="0" dy="10" stdDeviation="12" flood-color="#04144B" flood-opacity=".45"/>
 </filter>
</defs>
<rect width="512" height="512" fill="url(#ramp)"/>
<!-- giant echo of the mark, cropped off the canvas -->
<g transform="translate(-60 -150) rotate(-16 256 256) scale(6.6)">
 <path d="{D}" fill="url(#echo)"/>
</g>
<rect width="512" height="512" fill="url(#light)"/>
<rect width="512" height="512" fill="url(#shade)"/>
<!-- the mark -->
<g filter="url(#sh)" transform="translate({256 - 87.1*2.3/2:.1f} {256 - 100*2.3/2:.1f}) scale(2.3)">
 <path d="{D}" fill="#FFFFFF"/>
</g>
</svg>'''

html = os.path.join(HERE, '_icon.html')
open(html, 'w', encoding='utf-8').write('<!doctype html><html><body style="margin:0;background:#000">' + SVG + '</body></html>')
subprocess.run([EDGE, '--headless=new', '--disable-gpu', '--hide-scrollbars', '--force-device-scale-factor=1',
                '--window-size=512,512', f'--screenshot={OUT}', 'file:///' + html.replace('\\', '/')], capture_output=True)
os.remove(html)
Image.open(OUT).convert('RGB').save(OUT)
print('wrote', os.path.abspath(OUT))

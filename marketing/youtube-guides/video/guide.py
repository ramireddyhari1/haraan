"""Haraan "How to" videos: real phone recordings beside an explainer panel, 1920x1080.

    python epNN.py voice     # speak every line (edge-tts), write the timeline
    python epNN.py record    # drive the phone over adb and screen-record each scene
    python epNN.py render    # explainer cards + phone video + tap marks + voice + music
    python epNN.py all       # the three in order

The voice sets the clock. Every line is spoken first and measured; a scene lasts as long as
its lines. While a scene is recorded the phone is driven over adb at the moment each line
asks for it, so the tap on screen lands on the word. The recorder tells us when it really
starts (its "Content area" line), so the clip is trimmed to the instant the scene began.

Needs: a phone on USB with Haraan open, Edge, Python with edge-tts, imageio-ffmpeg, numpy,
Pillow. Voice lines go to Microsoft's online text-to-speech (edge-tts).
"""
import asyncio, json, math, os, subprocess, sys, time, wave
import numpy as np
from PIL import Image, ImageDraw

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.abspath(os.path.join(HERE, '..', '..', '..'))
APP = os.path.join(ROOT, 'android-app')
ADB = os.path.join(os.environ.get('LOCALAPPDATA', ''), 'Android', 'Sdk', 'platform-tools', 'adb.exe')
EDGE = r'C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe'
VOICE = 'en-IN-PrabhatNeural'
SR = 48000
FPS = 30
W, H = 1920, 1080
PH_W, PH_H = 1272, 2772                  # phone screen in tap coordinates
REC_W, REC_H = 720, 1570                 # what screenrecord writes
SCR_W, SCR_H = 468, 1020                 # phone screen inside the frame
SCR_X, SCR_Y = 1170, 30
SCR_R = 40                               # screen corner radius
LINE_GAP, LEAD_IN, TAIL = 0.42, 0.5, 0.7
U = lambda p: 'file:///' + os.path.abspath(p).replace('\\', '/')


def ffmpeg():
    import imageio_ffmpeg
    return imageio_ffmpeg.get_ffmpeg_exe()


# ---------------------------------------------------------------- phone --
def adb(*args, capture=False):
    env = dict(os.environ, MSYS_NO_PATHCONV='1')
    r = subprocess.run([ADB, *args], capture_output=True, text=True, env=env)
    return r.stdout if capture else None


def act(a):
    """Run one phone action. Returns tap marks for the video: (kind, args)."""
    k = a[0]
    if k == 'tap':
        adb('shell', 'input', 'tap', str(a[1]), str(a[2]))
    elif k in ('swipe', 'drag'):
        x1, y1, x2, y2, ms = a[1:6]
        adb('shell', 'input', 'swipe', str(x1), str(y1), str(x2), str(y2), str(ms))
    elif k == 'text':
        adb('shell', 'input', 'text', a[1].replace(' ', '%s'))
    elif k == 'key':
        adb('shell', 'input', 'keyevent', a[1])
    elif k == 'wait':
        time.sleep(a[1])
    elif k == 'launch':                       # cold start on the Events lane
        adb('shell', 'am', 'force-stop', 'com.haraan.app')
        time.sleep(0.8)
        adb('shell', 'monkey', '-p', 'com.haraan.app', '-c', 'android.intent.category.LAUNCHER', '1')
        time.sleep(a[1] if len(a) > 1 else 7)
    elif k == 'board':
        goto_board(*a[1:])
    elif k == 'tap_text':                     # in setup: tap it if present
        at_xy = find_text(a[1])
        if at_xy:
            adb('shell', 'input', 'tap', str(at_xy[0]), str(at_xy[1]))
    else:
        raise ValueError(a)


def find_text(text):
    """Centre of the first on-screen element whose text is `text`, or None (about 3 s)."""
    import re
    adb('shell', 'uiautomator', 'dump', '/sdcard/_u.xml')
    x = adb('shell', 'cat', '/sdcard/_u.xml', capture=True) or ''
    for m in re.finditer(r'text="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', x):
        import html as _h
        if _h.unescape(m.group(1)).strip() == text:
            x1, y1, x2, y2 = map(int, m.groups()[1:])
            return (x1 + x2) // 2, (y1 + y2) // 2
    return None


def screen_texts():
    """Every text / content-description on screen, with its centre (about 3 s)."""
    import re
    adb('shell', 'uiautomator', 'dump', '/sdcard/_u.xml')
    x = adb('shell', 'cat', '/sdcard/_u.xml', capture=True) or ''
    out = []
    for m in re.finditer(r'<node [^>]*?text="([^"]*)"[^>]*?content-desc="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', x):
        import html as _h
        t, cd = _h.unescape(m.group(1)).strip(), _h.unescape(m.group(2)).strip()
        x1, y1, x2, y2 = map(int, m.groups()[2:])
        for label in (t, cd):
            if label:
                out.append((label, (x1 + x2) // 2, (y1 + y2) // 2))
    return out


def wait_for(label, timeout=25):
    end = time.time() + timeout
    while time.time() < end:
        for t, x, y in screen_texts():
            if t == label:
                return x, y
        time.sleep(0.5)
    return None


def goto_board(tab='Finished'):
    """Cold-start the app and land on the ActionBoard's `tab`, getting past the Hero offer and
    any full-screen ad on the way. Off camera; it checks the screen at every step."""
    act(('launch', 4))
    xy = wait_for('Pulse', 30)
    if not xy:
        raise RuntimeError('app did not reach the lanes')
    adb('shell', 'input', 'tap', str(xy[0]), str(xy[1]))
    for attempt in range(4):
        card = wait_for('ActionBoard', 15)
        if not card:
            raise RuntimeError('no ActionBoard card on Pulse')
        adb('shell', 'input', 'tap', str(card[0]), str(card[1] + 40))
        end = time.time() + 40
        while time.time() < end:
            texts = {t: (x, y) for t, x, y in screen_texts()}
            if 'Dismiss' in texts:
                adb('shell', 'input', 'tap', *map(str, texts['Dismiss'])); time.sleep(2); continue
            if tab in texts and 'Create' in ' '.join(texts):
                adb('shell', 'input', 'tap', *map(str, texts[tab])); time.sleep(2.5)
                return
            if 'Pulse' in texts and 'ActionBoard' in texts:
                break                       # an ad's back press took us out; open the card again
            if any(k in texts for k in ('Close', 'Close ad', 'Interstitial close button', 'Skip')):
                k = next(k for k in ('Close', 'Close ad', 'Interstitial close button', 'Skip') if k in texts)
                adb('shell', 'input', 'tap', *map(str, texts[k])); time.sleep(2); continue
            time.sleep(1.5)
        else:
            adb('shell', 'input', 'keyevent', 'KEYCODE_BACK'); time.sleep(2)
    raise RuntimeError('could not settle on the ActionBoard')


def screenshot(path):
    adb('shell', 'screencap', '-p', '/sdcard/_g.png')
    adb('pull', '/sdcard/_g.png', path)
    adb('shell', 'rm', '-f', '/sdcard/_g.png')


# ---------------------------------------------------------------- voice --
def _decode(path):
    raw = subprocess.run([ffmpeg(), '-v', 'error', '-i', path, '-f', 's16le', '-ac', '1', '-ar', str(SR), '-'],
                         capture_output=True, check=True).stdout
    x = np.frombuffer(raw, '<i2').astype(np.float64) / 32768
    # trim the synthesiser's leading/trailing silence so gaps are ours
    nz = np.where(np.abs(x) > 0.004)[0]
    return x[max(0, nz[0] - 240): nz[-1] + 960] if len(nz) else x


async def _speak(text, path, rate):
    import edge_tts
    for attempt in range(5):               # the online service drops the odd request
        try:
            await edge_tts.Communicate(text, VOICE, rate=rate).save(path)
            return
        except Exception as e:
            if attempt == 4:
                raise
            print(f'   voice retry {attempt + 1}: {type(e).__name__}')
            await asyncio.sleep(2 + 3 * attempt)


def write_wav(path, x, ch=1):
    x = np.clip(x, -1, 1)
    with wave.open(path, 'wb') as w:
        w.setnchannels(ch); w.setsampwidth(2); w.setframerate(SR)
        w.writeframes((x * 32767).astype('<i2').tobytes())


def read_wav(path):
    with wave.open(path) as w:
        ch = w.getnchannels()
        x = np.frombuffer(w.readframes(w.getnframes()), '<i2').astype(np.float64) / 32768
    return x.reshape(-1, ch) if ch > 1 else x


# ---------------------------------------------------------------- episode --
class Episode:
    def __init__(self, ep):
        self.ep = ep
        self.id = ep['id']
        self.dir = os.path.join(HERE, 'build', self.id)
        os.makedirs(self.dir, exist_ok=True)
        self.tl_path = os.path.join(self.dir, 'timeline.json')

    # ---- 1. voice
    def voice(self):
        vo = os.path.join(self.dir, 'vo'); os.makedirs(vo, exist_ok=True)
        rate = self.ep.get('rate', '+4%')
        t = 0.0
        tl = {'scenes': []}
        track = []
        for si, sc in enumerate(self.ep['scenes']):
            s0 = t
            t += LEAD_IN
            lines = []
            for li, ln in enumerate(sc['lines']):
                mp3 = os.path.join(vo, f'{si:02d}-{li:02d}.mp3')
                key = os.path.join(vo, f'{si:02d}-{li:02d}.txt')
                if not (os.path.exists(mp3) and os.path.exists(key) and open(key, encoding='utf-8').read() == ln['say'] + rate):
                    asyncio.run(_speak(ln['say'], mp3, rate))
                    open(key, 'w', encoding='utf-8').write(ln['say'] + rate)
                x = _decode(mp3)
                d = len(x) / SR
                lines.append({'start': round(t - s0, 3), 'end': round(t - s0 + d, 3)})
                track.append((t, x))
                t += d + LINE_GAP + ln.get('hold', 0)
            t += TAIL + sc.get('tail', 0)
            tl['scenes'].append({'start': round(s0, 3), 'dur': round(t - s0, 3), 'lines': lines})
        tl['duration'] = round(t, 3)
        out = np.zeros(int(t * SR) + SR)
        for st, x in track:
            i = int(st * SR); out[i:i + len(x)] += x
        write_wav(os.path.join(self.dir, 'voice.wav'), out * 0.95)
        json.dump(tl, open(self.tl_path, 'w'), indent=1)
        print(f'{self.id}: voice {t:.1f}s, {sum(len(s["lines"]) for s in self.ep["scenes"])} lines')

    # ---- 2. record
    def record(self, only=None):
        tl = json.load(open(self.tl_path))
        clips = os.path.join(self.dir, 'clips'); os.makedirs(clips, exist_ok=True)
        for si, sc in enumerate(self.ep['scenes']):
            if only is not None and si not in only:
                continue
            for a in sc.get('setup', []):           # unrecorded preparation
                act(a); time.sleep(0.6)
            time.sleep(sc.get('settle', 0.8))
            # Safety: never drive the phone from the wrong screen. If the screen this scene
            # starts on isn't showing, stop the whole run before recording a thing.
            if sc.get('expect_px'):                # for screens the text reader can't see
                (px, py), rgb, tol = sc['expect_px']
                shot = os.path.join(self.dir, '_expect.png'); screenshot(shot)
                got = Image.open(shot).convert('RGB').getpixel((px, py))
                if max(abs(a - b) for a, b in zip(got, rgb)) > tol:
                    raise RuntimeError(f"{self.id} scene {si}: pixel {px},{py} is {got}, expected ~{rgb}; stopped before recording")
            if sc.get('expect'):
                texts = {t for t, _, _ in screen_texts()}
                if sc['expect'] not in texts:
                    raise RuntimeError(f"{self.id} scene {si}: expected {sc['expect']!r} on screen; stopped before recording")
            dur = tl['scenes'][si]['dur']
            lines = tl['scenes'][si]['lines']
            plan = []
            for li, ln in enumerate(sc['lines']):
                for off, a in ln.get('do', []):
                    plan.append((lines[li]['start'] + off, a))
            plan.sort(key=lambda p: p[0])
            limit = int(math.ceil(dur + 2.5))
            env = dict(os.environ, MSYS_NO_PATHCONV='1')
            p = subprocess.Popen([ADB, 'shell', 'screenrecord', '--verbose', '--size', f'{REC_W}x{REC_H}',
                                  '--bit-rate', '10000000', '--time-limit', str(limit), '/sdcard/_scene.mp4'],
                                 stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, env=env)
            t_rec = None
            for line in p.stdout:
                if 'Content area' in line:
                    t_rec = time.time(); break
            if t_rec is None:
                raise RuntimeError('screenrecord did not start')
            time.sleep(0.4)
            t0 = time.time()
            marks = []
            # Safety: while the scene runs, keep checking we're still on a screen it expects.
            # The moment we aren't, no further action is sent.
            import threading
            abort, done = threading.Event(), threading.Event()
            stay = sc.get('stay')
            def guard():
                while stay and not done.is_set():
                    texts = {t for t, _, _ in screen_texts()}
                    if not any(x in texts for x in stay):
                        abort.set(); return
                    time.sleep(0.3)
            threading.Thread(target=guard, daemon=True).start()
            for at, a in plan:
                while time.time() - t0 < at and not abort.is_set():
                    time.sleep(0.005)
                if abort.is_set():
                    break
                issued = time.time() - t0
                if a[0] == 'point':                 # show where, don't touch
                    marks.append({'t': issued, 'x': a[1], 'y': a[2], 'hold': a[3] if len(a) > 3 else 0.9})
                    continue
                if a[0] == 'tap_row':               # ('tap_row', label, x): tap at x on the row showing label
                    at_xy = find_text(a[1])
                    if at_xy:
                        at_xy = (a[2] if len(a) > 2 and a[2] else at_xy[0], at_xy[1])
                        marks.append({'t': time.time() - t0 + 0.06, 'x': at_xy[0], 'y': at_xy[1]})
                        act(('tap', *at_xy))
                    print(f'   tap_row {a[1]!r}:', 'tapped' if at_xy else 'not on screen')
                    continue
                if a[0] == 'tap_text':              # tap it only if it is on screen
                    at_xy = find_text(a[1])
                    if at_xy:
                        marks.append({'t': time.time() - t0 + 0.06, 'x': at_xy[0], 'y': at_xy[1]})
                        act(('tap', *at_xy))
                    print(f'   tap_text {a[1]!r}:', 'tapped' if at_xy else 'not on screen')
                    continue
                if a[0] == 'tap':
                    marks.append({'t': issued + 0.06, 'x': a[1], 'y': a[2]})
                elif a[0] == 'drag':
                    marks.append({'t': issued + 0.06, 'x': a[1], 'y': a[2], 'x2': a[3], 'y2': a[4], 'ms': a[5]})
                act(a)
            done.set()
            for _ in p.stdout:
                pass
            p.wait()
            if abort.is_set():
                raise RuntimeError(f'{self.id} scene {si}: left the expected screens ({stay}); stopped sending taps')
            out = os.path.join(clips, f'{si:02d}.mp4')
            adb('pull', '/sdcard/_scene.mp4', out)
            adb('shell', 'rm', '-f', '/sdcard/_scene.mp4')
            json.dump({'offset': round(t0 - t_rec, 3), 'marks': marks}, open(out[:-4] + '.json', 'w'), indent=1)
            print(f'{self.id}: scene {si} recorded ({dur:.1f}s, {len(plan)} actions, offset {t0 - t_rec:.2f}s)')

    # ---- 3. render
    def render(self):
        tl = json.load(open(self.tl_path))
        cards = os.path.join(self.dir, 'cards'); os.makedirs(cards, exist_ok=True)
        parts = os.path.join(self.dir, 'parts'); os.makedirs(parts, exist_ok=True)
        assets = _assets(self.dir)
        n_sc = len(self.ep['scenes'])
        listing = []
        for si, sc in enumerate(self.ep['scenes']):
            s = tl['scenes'][si]
            # one card per line (the caption follows the voice)
            seq = []
            for li, ln in enumerate(sc['lines']):
                png = os.path.join(cards, f'{si:02d}-{li:02d}.png')
                _card(self.ep, si, li, png)
                a = 0 if li == 0 else s['lines'][li]['start'] - 0.15
                b = s['dur'] if li == len(sc['lines']) - 1 else s['lines'][li + 1]['start'] - 0.15
                seq.append((png, b - a))
            clip = os.path.join(self.dir, 'clips', f'{si:02d}.mp4')
            meta = json.load(open(clip[:-4] + '.json'))
            part = os.path.join(parts, f'{si:02d}.mp4')
            # REUSE=1 keeps a scene already rendered from a newer clip
            if not (os.environ.get('REUSE') and os.path.exists(part) and os.path.getmtime(part) > os.path.getmtime(clip)):
                _compose(seq, clip, meta, s['dur'], assets, part, freeze=sc.get('freeze_after'), blur=sc.get('blur'))
            listing.append(part)
            print(f'{self.id}: scene {si + 1}/{n_sc} rendered')
        lst = os.path.join(self.dir, 'parts.txt')
        open(lst, 'w').write(''.join(f"file '{p.replace(os.sep, '/')}'\n" for p in listing))
        silent = os.path.join(self.dir, 'silent.mp4')
        subprocess.run([ffmpeg(), '-v', 'error', '-y', '-f', 'concat', '-safe', '0', '-i', lst, '-c', 'copy', silent], check=True)
        mix = os.path.join(self.dir, 'mix.wav')
        _music_mix(os.path.join(self.dir, 'voice.wav'), tl['duration'], mix)
        final = os.path.join(HERE, 'out', f"{self.id}-{self.ep['slug']}.mp4")
        os.makedirs(os.path.dirname(final), exist_ok=True)
        subprocess.run([ffmpeg(), '-v', 'error', '-y', '-i', silent, '-i', mix,
                        '-af', 'loudnorm=I=-14:TP=-1.5:LRA=11', '-c:v', 'copy', '-c:a', 'aac', '-b:a', '192k',
                        '-ar', '48000', '-shortest', '-movflags', '+faststart', final], check=True)
        print('wrote', final, f"({tl['duration']:.0f}s)")


# ---------------------------------------------------------------- cards --
CARD_CSS = '''
@font-face{font-family:J;src:url(__F__/plusjakartasans_medium.ttf);font-weight:500}
@font-face{font-family:J;src:url(__F__/plusjakartasans_semibold.ttf);font-weight:600}
@font-face{font-family:J;src:url(__F__/plusjakartasans_bold.ttf);font-weight:700}
@font-face{font-family:J;src:url(__F__/plusjakartasans_extrabold.ttf);font-weight:800}
*{margin:0;padding:0;box-sizing:border-box}
html,body{width:1920px;height:1080px;overflow:hidden;font-family:J,sans-serif;color:#0B1324;
 background:radial-gradient(1100px 760px at 1400px 540px,#E3EBFB 0%,rgba(227,235,251,0) 70%),
            linear-gradient(180deg,#F7F9FD,#EEF2F9)}
.head{position:absolute;left:120px;top:84px;display:flex;align-items:center;gap:18px;
 font-size:21px;font-weight:700;letter-spacing:.26em;color:#0B1324}
.head svg{width:22px;height:26px}
.head i{display:block;width:46px;height:2px;background:#B6C2D9}
.head span.s{color:#6B778C;font-weight:600;letter-spacing:.2em;font-size:18px}
.main{position:absolute;left:120px;top:236px;width:920px}
.step{font-size:24px;font-weight:800;letter-spacing:.18em;color:#2563EB;margin-bottom:18px}
h1{font-size:74px;line-height:1.06;font-weight:800;letter-spacing:-.025em}
ul{margin-top:52px;width:880px;list-style:none}
li{display:flex;align-items:flex-start;gap:18px;font-size:31px;line-height:1.32;font-weight:600;color:#1C2638;margin-bottom:16px}
li b{color:#0B1324;font-weight:800}
li svg{flex:none;width:34px;height:34px;margin-top:4px}
.cap{position:absolute;left:120px;top:806px;width:880px;font-size:30px;line-height:1.38;font-weight:500;color:#33405A}
.prog{position:absolute;left:120px;top:968px;display:flex;gap:16px}
.prog div{width:150px}
.prog div i{display:block;height:5px;border-radius:3px;background:#D5DCE8}
.prog div.on i{background:#2563EB}
.prog div span{display:block;margin-top:12px;font-size:19px;font-weight:600;color:#8A95A8}
.prog div.cur span{color:#0B1324;font-weight:800}
.phone{position:absolute;left:__PX__px;top:__PY__px;width:__PW__px;height:__PH__px;border-radius:__PR__px;
 background:linear-gradient(145deg,#2b3039,#101318 40%,#0a0c10 70%,#232831);
 box-shadow:inset 0 0 0 2px #3c424d,0 50px 110px rgba(17,30,60,.28),0 12px 30px rgba(17,30,60,.18)}
.big{position:absolute;left:120px;top:300px;width:920px;font-size:96px;line-height:1.0;font-weight:800;letter-spacing:-.03em}
.big em{font-style:normal;color:#2563EB}
.bigsub{position:absolute;left:120px;top:640px;width:860px;font-size:34px;line-height:1.35;font-weight:600;color:#33405A}
'''
CHECK = ('<svg viewBox="0 0 34 34"><circle cx="17" cy="17" r="17" fill="#2563EB"/>'
         '<path d="M10 17.5l4.6 4.6L24.5 12" stroke="#fff" stroke-width="3.2" fill="none" stroke-linecap="round" stroke-linejoin="round"/></svg>')


def _hmark():
    H = json.load(open(os.path.join(APP, 'store', 'icon-source', 'h_path.json')))
    d = ' '.join('M' + ' L'.join(f'{x*100:.2f},{y*100:.2f}' for x, y in poly) + ' Z' for poly in H)
    return f'<svg viewBox="0 0 87.1 100"><path fill="#2563EB" d="{d}"/></svg>'


def _esc(s):
    return s.replace('&', '&amp;').replace('<', '&lt;').replace('>', '&gt;')


def _rich(s):
    """**bold** -> <b>."""
    out, on = '', False
    for i, part in enumerate(_esc(s).split('**')):
        out += (f'<b>{part}</b>' if i % 2 else part)
    return out.replace('&lt;br&gt;', '<br>')


def _card(ep, si, li, png):
    sc = ep['scenes'][si]
    ln = sc['lines'][li]
    bz = 14
    css = (CARD_CSS.replace('__F__', U(os.path.join(APP, 'app', 'src', 'main', 'res', 'font')))
           .replace('__PX__', str(SCR_X - bz)).replace('__PY__', str(SCR_Y - bz))
           .replace('__PW__', str(SCR_W + 2 * bz)).replace('__PH__', str(SCR_H + 2 * bz))
           .replace('__PR__', str(SCR_R + bz)))
    body = f'<div class="head">{_hmark()}<span>HARAAN</span><i></i><span class="s">{_esc(ep["kicker"])}</span></div>'
    if sc.get('kind') == 'title':
        body += f'<div class="big">{sc["title_html"]}</div>'
        if sc.get('sub'):
            body += f'<div class="bigsub">{_rich(sc["sub"])}</div>'
    else:
        body += '<div class="main">'
        if sc.get('step'):
            body += f'<div class="step">{_esc(sc["step"])}</div>'
        body += f'<h1>{_esc(sc["title"])}</h1>'
        shown = sc.get('bullets', [])
        # bullets build up line by line when the scene asks for it
        if sc.get('reveal'):
            shown = shown[:sc['reveal'][li]]
        if shown:
            body += '<ul>' + ''.join(f'<li>{CHECK}<span>{_rich(b)}</span></li>' for b in shown) + '</ul>'
        body += '</div>'
        cap = ln.get('cap', ln['say'])
        body += f'<div class="cap">{_rich(cap)}</div>'
    steps = ep.get('steps', [])
    if steps and sc.get('prog') is not None:
        cur = sc['prog']
        seg = min(150, int((880 - 16 * (len(steps) - 1)) / len(steps)))
        body += '<div class="prog">' + ''.join(
            f'<div style="width:{seg}px" class="{"on" if i <= cur else ""} {"cur" if i == cur else ""}"><i></i><span>{_esc(n)}</span></div>'
            for i, n in enumerate(steps)) + '</div>'
    body += '<div class="phone"></div>'
    html = f'<!doctype html><html><head><meta charset="utf-8"><style>{css}</style></head><body>{body}</body></html>'
    tmp = png[:-4] + '.html'
    open(tmp, 'w', encoding='utf-8').write(html)
    subprocess.run([EDGE, '--headless=new', '--disable-gpu', '--hide-scrollbars', '--force-device-scale-factor=1',
                    f'--window-size={W},{H}', '--virtual-time-budget=2500', '--allow-file-access-from-files',
                    f'--screenshot={png}', U(tmp)], capture_output=True)
    os.remove(tmp)


# ---------------------------------------------------------------- compose --
def _assets(d):
    a = os.path.join(d, 'assets'); os.makedirs(a, exist_ok=True)
    mask = os.path.join(a, 'mask.png')
    if not os.path.exists(mask):
        m = Image.new('L', (SCR_W * 4, SCR_H * 4), 0)
        ImageDraw.Draw(m).rounded_rectangle([0, 0, SCR_W * 4 - 1, SCR_H * 4 - 1], SCR_R * 4, fill=255)
        m.resize((SCR_W, SCR_H), Image.LANCZOS).save(mask)
    tap = os.path.join(a, 'tap.png')
    if not os.path.exists(tap):
        s = 4; R = 34
        im = Image.new('RGBA', (2 * R * s, 2 * R * s), (0, 0, 0, 0))
        dr = ImageDraw.Draw(im)
        dr.ellipse([0, 0, 2 * R * s - 1, 2 * R * s - 1], fill=(37, 99, 235, 70), outline=(37, 99, 235, 235), width=4 * s)
        dr.ellipse([R * s - 9 * s, R * s - 9 * s, R * s + 9 * s, R * s + 9 * s], fill=(255, 255, 255, 235), outline=(37, 99, 235, 255), width=3 * s)
        im.resize((2 * R, 2 * R), Image.LANCZOS).save(tap)
    return {'mask': mask, 'tap': tap, 'tap_r': 34}


def _px(x, y):
    return SCR_X + x * SCR_W / PH_W, SCR_Y + y * SCR_H / PH_H


def _compose(seq, clip, meta, dur, assets, out, freeze=None, blur=None):
    """freeze: hold the phone's frame from this scene time on (hides e.g. a notification)."""
    ff = ffmpeg()
    d = os.path.dirname(out)
    lst = out[:-4] + '-cards.txt'
    with open(lst, 'w') as f:
        for png, t in seq:
            f.write(f"file '{png.replace(os.sep, '/')}'\nduration {max(t, 0.05):.3f}\n")
        f.write(f"file '{seq[-1][0].replace(os.sep, '/')}'\n")
    off = meta['offset']
    R = assets['tap_r']
    fg = [f'[0:v]fps={FPS},format=yuv420p,trim=duration={dur:.3f},setpts=PTS-STARTPTS[bg]',
          f'[1:v]setpts=PTS-STARTPTS,fps={FPS},trim=start={off:.3f}' + (f':end={off + freeze:.3f}' if freeze else '') + ',setpts=PTS-STARTPTS,'
          f'tpad=stop_mode=clone:stop_duration=30,trim=duration={dur:.3f},'
          f'scale={SCR_W}:{SCR_H}:flags=lanczos,format=yuva420p[ph]',
          '[2:v]format=gray,loop=-1:1:0,trim=duration=%.3f[m]' % dur]
    # blur: [(t0, t1, (x, y, w, h))] in scene seconds and phone coordinates — hides the debug
    # build's Google "Test Ad" boxes, which the Play build doesn't show
    ph = 'ph'
    for i, (b0, b1, (bx, by, bw, bh)) in enumerate(blur or []):
        k = SCR_W / PH_W
        x, y, w, h = int(bx * k), int(by * SCR_H / PH_H), int(bw * k) // 2 * 2, int(bh * SCR_H / PH_H) // 2 * 2
        fg.append(f"[{ph}]split[pa{i}][pb{i}]")
        fg.append(f"[pb{i}]crop={w}:{h}:{x}:{y},boxblur=22:3[bl{i}]")
        fg.append(f"[pa{i}][bl{i}]overlay={x}:{y}:enable='between(t,{b0:.2f},{b1:.2f})'[phb{i}]")
        ph = f'phb{i}'
    fg += [f'[{ph}][m]alphamerge[phm]',
          f'[bg][phm]overlay={SCR_X}:{SCR_Y}:shortest=0[v0]']
    cur = 'v0'
    for i, mk in enumerate(meta['marks']):
        t = mk['t']
        if 'x2' in mk:
            dd = max(mk['ms'] / 1000, 0.1)
            x1, y1 = _px(mk['x'], mk['y']); x2, y2 = _px(mk['x2'], mk['y2'])
            xe = f"{x1 - R:.1f}+({x2 - x1:.1f})*min(max((t-{t:.3f})/{dd:.3f},0),1)"
            ye = f"{y1 - R:.1f}+({y2 - y1:.1f})*min(max((t-{t:.3f})/{dd:.3f},0),1)"
            fg.append(f"[{cur}][3:v]overlay=x='{xe}':y='{ye}':enable='between(t,{t:.3f},{t + dd + 0.25:.3f})'[v{i + 1}]")
        else:
            x, y = _px(mk['x'], mk['y'])
            hold = mk.get('hold', 0.42)
            fg.append(f"[{cur}][3:v]overlay={x - R:.1f}:{y - R:.1f}:enable='between(t,{t:.3f},{t + hold:.3f})'[v{i + 1}]")
        cur = f'v{i + 1}'
    cmd = [ff, '-v', 'error', '-y', '-f', 'concat', '-safe', '0', '-i', lst, '-i', clip, '-i', assets['mask'],
           '-loop', '1', '-i', assets['tap'], '-filter_complex', ';'.join(fg), '-map', f'[{cur}]',
           '-t', f'{dur:.3f}', '-r', str(FPS), '-c:v', 'libx264', '-preset', 'medium', '-crf', '17',
           '-pix_fmt', 'yuv420p', '-profile:v', 'high', out]
    r = subprocess.run(cmd, capture_output=True, text=True)
    if r.returncode:
        raise RuntimeError(r.stderr[-2000:])


# ---------------------------------------------------------------- music --
def _music_mix(voice_path, dur, out):
    v = read_wav(voice_path)
    N = max(len(v), int(dur * SR))
    v = np.pad(v, (0, N - len(v)))
    t = np.arange(N) / SR
    bpm = 84; bar = 60 / bpm * 4
    chords = [[62, 66, 69], [59, 62, 66], [55, 59, 62], [57, 61, 64]]     # D Bm G A
    f = lambda m: 440 * 2 ** ((m - 69) / 12)
    L = np.zeros(N); Rr = np.zeros(N)
    for b in range(int(dur / bar) + 2):
        ch = chords[b % 4]
        a, z = int(b * bar * SR), min(N, int((b + 1) * bar * SR))
        if a >= N: break
        tt = t[a:z] - b * bar
        env = np.minimum(tt / 0.6, 1) * np.exp(-tt * 0.35)
        for k, m in enumerate(ch):
            tone = np.sin(2 * np.pi * f(m) * tt) + 0.25 * np.sin(2 * np.pi * 2 * f(m) * tt)
            L[a:z] += tone * env * (0.8 if k % 2 else 1.0)
            Rr[a:z] += tone * env * (1.0 if k % 2 else 0.8)
        sub = np.sin(2 * np.pi * f(ch[0] - 24) * tt) * np.minimum(tt / 0.05, 1) * np.exp(-tt * 0.9)
        L[a:z] += 0.8 * sub; Rr[a:z] += 0.8 * sub
    bed = np.stack([L, Rr], 1)
    bed /= np.abs(bed).max() + 1e-9
    # duck under the voice
    def smooth(x, k):                      # centred moving average via cumulative sum (fast)
        c = np.cumsum(np.concatenate([[0.0], x]))
        i = np.arange(len(x)); a = np.clip(i - k // 2, 0, len(x)); b = np.clip(i + k // 2 + 1, 0, len(x))
        return (c[b] - c[a]) / (b - a)
    lvl = smooth(np.abs(v), int(0.25 * SR))
    duck = smooth(np.where(lvl > 0.01, 0.35, 1.0), int(0.3 * SR))
    fade = np.minimum(1, np.minimum(t / 2.0, (dur - t) / 2.5).clip(0))
    bed = bed * (0.075 * duck * fade)[:, None]
    mix = bed + np.stack([v, v], 1)
    write_wav(out, mix.reshape(-1), ch=2)


def main(ep):
    e = Episode(ep)
    cmd = sys.argv[1] if len(sys.argv) > 1 else 'all'
    only = [int(x) for x in sys.argv[2].split(',')] if len(sys.argv) > 2 else None
    if cmd in ('voice', 'all'): e.voice()
    if cmd in ('record', 'all'): e.record(only)
    if cmd in ('render', 'all'): e.render()
    if cmd == 'cards':
        for si, sc in enumerate(ep['scenes']):
            for li in range(len(sc['lines'])):
                p = os.path.join(e.dir, 'cards', f'{si:02d}-{li:02d}.png'); os.makedirs(os.path.dirname(p), exist_ok=True)
                _card(ep, si, li, p)
        print('cards written')

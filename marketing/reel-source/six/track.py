"""Ball candidates + flight tracks from the tone-mapped iPhone proxy (1080x1920, 100 fps).

    python track.py scan  PROXY            -> cands.npz   (every moving tennis-ball-coloured blob, all frames)
    python track.py sheet PROXY F0 F1 OUT  -> contact sheet of frames F0..F1 with candidates circled
    python track.py link                   -> tracks.json (constant-velocity+gravity linked tracks)

The tennis ball is yellow-green; the stumps are yellow but don't move (camera on a tripod), so a
colour mask AND a motion mask together leave little but the ball.
"""
import sys, os, json
import numpy as np, cv2

HERE = os.path.dirname(os.path.abspath(__file__))
S = 2  # scan at half resolution (540x960); coordinates are stored in full 1080x1920 pixels


def ball_mask(hsv):
    h, s, v = hsv[..., 0], hsv[..., 1], hsv[..., 2]
    return ((h >= 22) & (h <= 48) & (s >= 70) & (v >= 110)).astype(np.uint8)


def scan(proxy):
    cap = cv2.VideoCapture(proxy)
    prev2 = prev1 = None
    out = []  # (frame, x, y, area, score)
    i = 0
    while True:
        ok, fr = cap.read()
        if not ok: break
        sm = cv2.resize(fr, (1080 // S, 1920 // S), interpolation=cv2.INTER_AREA)
        g = cv2.cvtColor(sm, cv2.COLOR_BGR2GRAY)
        if prev2 is not None:
            # moving vs both of the two previous frames (kills the static stumps and flicker)
            d = np.minimum(cv2.absdiff(g, prev1), cv2.absdiff(g, prev2))
            mov = (d > 14).astype(np.uint8)
            col = ball_mask(cv2.cvtColor(sm, cv2.COLOR_BGR2HSV))
            m = cv2.dilate(mov & col, np.ones((2, 2), np.uint8))
            n, lab, st, cen = cv2.connectedComponentsWithStats(m)
            for k in range(1, n):
                a = st[k, 4]; w, hh = st[k, 2], st[k, 3]
                if 2 <= a <= 220 and max(w, hh) <= 3.2 * min(w, hh) + 3:
                    out.append((i, cen[k][0] * S, cen[k][1] * S, a * S * S, float(d[lab == k].mean())))
        prev2, prev1 = prev1, g
        i += 1
        if i % 1000 == 0: print('frame', i, len(out))
    np.savez(os.path.join(HERE, 'cands.npz'), c=np.array(out, dtype=np.float64), n=i)
    print('frames', i, 'candidates', len(out))


def link(max_gap=3):
    c = np.load(os.path.join(HERE, 'cands.npz'))['c']
    by = {}
    for f, x, y, a, s in c: by.setdefault(int(f), []).append((x, y, a))
    tracks = []
    active = []  # each: dict pts=[(f,x,y)], vx, vy
    for f in sorted(by):
        pts = by[f]; used = set()
        for tr in sorted(active, key=lambda t: -len(t['pts'])):
            lf, lx, ly = tr['pts'][-1]; dt = f - lf
            if dt > max_gap: continue
            if len(tr['pts']) >= 2:
                px, py = lx + tr['vx'] * dt, ly + tr['vy'] * dt; R = 26 + 6 * dt
            else:
                px, py = lx, ly; R = 70 * dt
            best = None
            for j, (x, y, a) in enumerate(pts):
                if j in used: continue
                d = np.hypot(x - px, y - py)
                if d < R and (best is None or d < best[0]): best = (d, j)
            if best:
                j = best[1]; used.add(j); x, y, _ = pts[j]
                nvx, nvy = (x - lx) / dt, (y - ly) / dt
                if len(tr['pts']) >= 2: tr['vx'] = .5 * tr['vx'] + .5 * nvx; tr['vy'] = .5 * tr['vy'] + .5 * nvy
                else: tr['vx'], tr['vy'] = nvx, nvy
                tr['pts'].append((f, x, y))
        for j, (x, y, a) in enumerate(pts):
            if j not in used: active.append({'pts': [(f, x, y)], 'vx': 0, 'vy': 0})
        keep = []
        for tr in active:
            if f - tr['pts'][-1][0] > max_gap:
                if len(tr['pts']) >= 6: tracks.append(tr['pts'])
            else: keep.append(tr)
        active = keep
    tracks += [t['pts'] for t in active if len(t['pts']) >= 6]
    res = []
    for t in tracks:
        a = np.array(t); travel = np.hypot(*(a[-1, 1:] - a[0, 1:]))
        if travel < 60: continue
        res.append({'f0': int(a[0, 0]), 'f1': int(a[-1, 0]), 'n': len(a), 'travel': round(float(travel)),
                    'pts': [[int(f), round(x, 1), round(y, 1)] for f, x, y in a]})
    res.sort(key=lambda r: r['f0'])
    json.dump(res, open(os.path.join(HERE, 'tracks.json'), 'w'))
    for r in res: print(f"{r['f0']/100:7.2f}s-{r['f1']/100:6.2f}s n={r['n']:3d} travel={r['travel']:5d}  start=({r['pts'][0][1]:.0f},{r['pts'][0][2]:.0f}) end=({r['pts'][-1][1]:.0f},{r['pts'][-1][2]:.0f})")


def sheet(proxy, f0, f1, out, step=2, cols=10, w=216):
    c = np.load(os.path.join(HERE, 'cands.npz'))['c']
    tr = json.load(open(os.path.join(HERE, 'tracks.json'))) if os.path.exists(os.path.join(HERE, 'tracks.json')) else []
    cap = cv2.VideoCapture(proxy); cap.set(cv2.CAP_PROP_POS_FRAMES, f0)
    tiles = []
    for f in range(f0, f1 + 1):
        ok, fr = cap.read()
        if not ok: break
        if (f - f0) % step: continue
        for _, x, y, a, s in c[c[:, 0] == f]: cv2.circle(fr, (int(x), int(y)), 22, (0, 0, 255), 3)
        for t in tr:
            for pf, x, y in t['pts']:
                if pf == f: cv2.circle(fr, (int(x), int(y)), 34, (255, 255, 0), 4)
        cv2.putText(fr, f'{f/100:.2f}', (20, 90), cv2.FONT_HERSHEY_SIMPLEX, 3, (0, 255, 255), 6)
        tiles.append(cv2.resize(fr, (w, int(w * 1920 / 1080))))
    while len(tiles) % cols: tiles.append(np.zeros_like(tiles[0]))
    rows = [np.hstack(tiles[i:i + cols]) for i in range(0, len(tiles), cols)]
    cv2.imwrite(out, np.vstack(rows), [cv2.IMWRITE_JPEG_QUALITY, 85])


if __name__ == '__main__':
    cmd = sys.argv[1]
    if cmd == 'scan': scan(sys.argv[2])
    elif cmd == 'link': link()
    elif cmd == 'sheet': sheet(sys.argv[2], int(sys.argv[3]), int(sys.argv[4]), sys.argv[5], *(int(v) for v in sys.argv[6:]))

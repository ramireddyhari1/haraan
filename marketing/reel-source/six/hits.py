"""Per-hit ball tracks: link candidates only inside [contact, contact+1.5s] and keep the longest
track that starts near the batter and travels away. Writes hits.json; draws hit_<n>.jpg sheets."""
import json, sys, numpy as np, cv2
C = np.load('cands.npz')['c']
CONTACTS = [7.35, 16.82, 30.89, 40.0, 47.13, 62.12, 71.58, 91.66]

def tracks_in(f0, f1, max_gap=4):
    sel = C[(C[:, 0] >= f0) & (C[:, 0] <= f1)]
    by = {}
    for f, x, y, a, s in sel: by.setdefault(int(f), []).append((x, y))
    done, act = [], []
    for f in range(f0, f1 + 1):
        pts = by.get(f, []); used = set()
        for tr in sorted(act, key=lambda t: -len(t['p'])):
            lf, lx, ly = tr['p'][-1]; dt = f - lf
            if dt > max_gap: continue
            if len(tr['p']) >= 2: px, py, R = lx + tr['v'][0] * dt, ly + tr['v'][1] * dt, 18 + 5 * dt
            else: px, py, R = lx, ly, 45 * dt
            best = None
            for j, (x, y) in enumerate(pts):
                if j in used: continue
                d = np.hypot(x - px, y - py)
                if d < R and (best is None or d < best[0]): best = (d, j)
            if best:
                x, y = pts[best[1]]; used.add(best[1]); v = ((x - lx) / dt, (y - ly) / dt)
                tr['v'] = v if len(tr['p']) < 2 else (.6 * tr['v'][0] + .4 * v[0], .6 * tr['v'][1] + .4 * v[1])
                tr['p'].append((f, x, y))
        for j, (x, y) in enumerate(pts):
            if j not in used: act.append({'p': [(f, x, y)], 'v': (0, 0)})
        keep = []
        for tr in act:
            (done if f - tr['p'][-1][0] > max_gap else keep).append(tr)
        act = keep
    out = []
    for tr in done + act:
        p = np.array(tr['p'])
        if len(p) < 8: continue
        step = np.hypot(*np.diff(p[:, 1:], axis=0).T)
        if np.median(step) < 4: continue          # ball moves; jitter on bodies doesn't
        out.append(p)
    return out

res = []
for n, c in enumerate(CONTACTS, 1):
    f0 = int(c * 100) - 5
    ts = tracks_in(f0, f0 + 150)
    ts.sort(key=lambda p: -np.hypot(*(p[-1, 1:] - p[0, 1:])))
    print(f'hit {n} @ {c}s:')
    for p in ts[:4]:
        print(f'   {p[0,0]/100:.2f}-{p[-1,0]/100:.2f}s n={len(p)} ({p[0,1]:.0f},{p[0,2]:.0f})->({p[-1,1]:.0f},{p[-1,2]:.0f})')
    res.append({'hit': n, 'contact': c, 'cands': [[[int(f), round(x, 1), round(y, 1)] for f, x, y in p] for p in ts[:4]]})
json.dump(res, open('hits.json', 'w'))

"""python hsheet.py N F0 F1 STEP OUT [track_idx]  -> frames F0..F1 (crop top 1400px), track points circled, grid every 100px"""
import sys, json, numpy as np, cv2
n, f0, f1, step, out = int(sys.argv[1]), int(sys.argv[2]), int(sys.argv[3]), int(sys.argv[4]), sys.argv[5]
k = int(sys.argv[6]) if len(sys.argv) > 6 else -1
H = json.load(open('hits.json'))[n - 1]
tr = {p[0]: (p[1], p[2]) for p in H['cands'][k]} if k >= 0 else {}
cap = cv2.VideoCapture('D:/haraan-clips/iphone-1203/proxy1639.mp4'); cap.set(cv2.CAP_PROP_POS_FRAMES, f0)
tiles = []
for f in range(f0, f1 + 1):
    ok, fr = cap.read()
    if not ok: break
    if (f - f0) % step: continue
    fr = fr[:1400].copy()
    for gx in range(0, 1080, 100): cv2.line(fr, (gx, 0), (gx, 1400), (80, 80, 80), 1)
    for gy in range(0, 1400, 100): cv2.line(fr, (0, gy), (1080, gy), (80, 80, 80), 1)
    if f in tr: cv2.circle(fr, (int(tr[f][0]), int(tr[f][1])), 26, (0, 0, 255), 3)
    cv2.putText(fr, str(f), (10, 60), cv2.FONT_HERSHEY_SIMPLEX, 2, (0, 255, 255), 4)
    tiles.append(cv2.resize(fr, (270, 350)))
cols = 10
while len(tiles) % cols: tiles.append(np.zeros_like(tiles[0]))
cv2.imwrite(out, np.vstack([np.hstack(tiles[i:i + cols]) for i in range(0, len(tiles), cols)]))

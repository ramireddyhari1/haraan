"""
STAGE 2: ONE PATH FOR THE WHOLE DELIVERY, CHOSEN BY PHYSICS.

The frame-by-frame tracker decides frame by frame and can never take a decision back: a bat
next to the ball takes the track, a dark gap ends it, a ball becomes two. Here every ball spot
the AI saw in every frame (scan.py) is weighed at once, and the single path through them that
best fits a ball in flight is kept:

  * steps between frames of a plausible speed (no standing lights, no jumps across the frame);
  * each step continues the one before it (a ball does not zig-zag) — checked on three points,
    with the tolerance growing with speed;
  * ONE bounce allowed: one sharp change of direction anywhere along the path;
  * missed frames are bridged (up to MAX_GAP) at a cost, so a dark stretch does not end it;
  * every point is worth its AI confidence, so a long, sure path beats a short noisy one.

It is a Viterbi search over pairs of points (the state is the last step and whether the
bounce is used), exact for this score, a few thousand states a frame.

Scored against the hand labels: recall (labelled balls the path found within MATCH_PX) and
precision (path points in labelled frames that are on the ball).

usage: python solve.py <scan dir>
"""
import sys
from pathlib import Path

import numpy as np

MAX_GAP = 4            # frames a path may skip
VMIN, VMAX = 0.3, 70.0  # px per frame (upright 720 wide, 60 fps): a far night ball moves 1-7
MIN_TRAVEL = 40.0      # px the whole path must cover: a standing light does not
PER_FRAME = 12         # best AI spots kept per frame
GAP_COST = 0.3        # per skipped frame
TOL_BASE, TOL_SPEED = 14.0, 0.15
HARD, BOUNCE_HARD = 3.0, 9.0
BOUNCE_COST = 1.0
SMOOTH = 0.15          # cost per (error / tolerance)^2 of a step that does not continue the last
WORTH_OFF = 0.4       # a point is worth its AI confidence minus this
MIN_POINTS = 8
MATCH_PX = 15.0
MIN_FLIGHT_MS = 400.0   # a delivery in the picture lasts at least this (real: 530 ms and more)
MIN_DROP = 30.0         # px it moves down the picture, toward the batter's stumps
END_NEAR_STUMPS = 180.0  # px from the stumps' foot it ends
ABOVE_STUMPS = 20.0     # px above the stumps' foot it must rise somewhere
HOLDOUT = {"m1203c_796", "m1203c_2297", "m1031_402", "m1203b_1751"}


def worth(p):
    return float(p) - WORTH_OFF


def is_delivery(det, path, target, frame_ms=16.667):
    """
    A DELIVERY, NOT ANY BALL. In the nets balls are thrown back, rolled and held all the time;
    a delivery comes from the bowler's end toward the batter's stumps ([target], upright px):
    it starts above them in the picture, closes on them, ends near them, and lasts as long as a
    ball takes to cover a pitch. A path moving up the screen (thrown back), starting below the
    stumps (rolling by the camera) or over in a quarter of a second is not one.
    """
    if target is None:
        return True
    pts = det[path]
    s, e = pts[0, 1:3], pts[-1, 1:3]
    tx, ty = target
    lasted = (pts[-1, 0] - pts[0, 0]) * frame_ms
    # "Above the stumps" anywhere in the flight, not at its first point: a few stray spots
    # before release can lead a real delivery (m1203a_1574 began below them, and was lost).
    return (lasted >= MIN_FLIGHT_MS and pts[:, 2].min() < ty - ABOVE_STUMPS and e[1] - s[1] >= MIN_DROP
            and np.hypot(e[0] - tx, e[1] - ty) <= END_NEAR_STUMPS)


def solve(det, target=None, frame_ms=16.667):
    """det: rows (frame, x, y, p). Returns the best path that is a delivery, as row indices."""
    if len(det) == 0:
        return []
    by_frame = {}
    for i, (f, x, y, p) in enumerate(det):
        by_frame.setdefault(int(f), []).append(i)
    for f in by_frame:
        by_frame[f] = sorted(by_frame[f], key=lambda i: -det[i, 3])[:PER_FRAME]
    frames = sorted(by_frame)
    F, X, Y, P = det[:, 0].astype(int), det[:, 1], det[:, 2], det[:, 3]

    # best[(i, j, b)] = (score, back) — a path whose last step is i -> j, bounce used = b
    best = {}
    by_end = {}  # j -> list of (i, b) keys ending at j

    def push(key, score, back):
        old = best.get(key)
        if old is None or score > old[0]:
            if old is None:
                by_end.setdefault(key[1], []).append((key[0], key[2]))
            best[key] = (score, back)

    for f in frames:
        for k in by_frame[f]:
            for g in range(1, MAX_GAP + 1):
                for j in by_frame.get(f - g, ()):
                    d = np.hypot(X[k] - X[j], Y[k] - Y[j]) / g
                    if not VMIN <= d <= VMAX:
                        continue
                    step_cost = GAP_COST * (g - 1)
                    # a new path starting with j -> k
                    push((j, k, 0), worth(P[j]) + worth(P[k]) - step_cost, None)
                    # or j -> k continuing a path that ended i -> j
                    for i, b in by_end.get(j, ()):
                        s, _ = best[(i, j, b)]
                        gi = F[j] - F[i]
                        vx, vy = (X[j] - X[i]) / gi, (Y[j] - Y[i]) / gi
                        ex, ey = X[j] + vx * g - X[k], Y[j] + vy * g - Y[k]
                        err = np.hypot(ex, ey)
                        tol = TOL_BASE + TOL_SPEED * np.hypot(vx, vy) * g
                        r = err / tol
                        if r <= HARD:
                            push((j, k, b), s + worth(P[k]) - step_cost - SMOOTH * r * r, (i, j, b))
                        elif b == 0 and r <= BOUNCE_HARD:
                            push((j, k, 1), s + worth(P[k]) - step_cost - BOUNCE_COST, (i, j, b))
    if not best:
        return []
    # the best path long enough to be a delivery
    order = sorted(best.items(), key=lambda kv: -kv[1][0])
    for key, (score, _) in order:
        path, cur = [], key
        while cur is not None:
            path.append(cur[1])
            back = best[cur][1]
            if back is None:
                path.append(cur[0])
            cur = back
        path.reverse()
        if len(path) >= MIN_POINTS and np.hypot(X[path[-1]] - X[path[0]], Y[path[-1]] - Y[path[0]]) >= MIN_TRAVEL \
                and is_delivery(det, path, target, frame_ms):
            return path
    return []


def score(det, truth, path):
    t = {int(f): (x, y) for f, x, y in truth}
    got = {int(det[i, 0]): (det[i, 1], det[i, 2]) for i in path}
    hit = sum(1 for f, (x, y) in t.items() if f in got and np.hypot(got[f][0] - x, got[f][1] - y) <= MATCH_PX)
    lo, hi = min(t), max(t)
    inside = [f for f in got if lo <= f <= hi and f in t]
    good = sum(1 for f in inside if np.hypot(got[f][0] - t[f][0], got[f][1] - t[f][1]) <= MATCH_PX)
    return hit / len(t), (good / len(inside) if inside else 0.0), len(path)


def best_per_frame(det):
    """Baseline: the AI's most confident spot in every frame, no physics."""
    out = {}
    for i, (f, x, y, p) in enumerate(det):
        if int(f) not in out or p > det[out[int(f)], 3]:
            out[int(f)] = i
    return list(out.values())


def stumps_of(scan_dir):
    """Where each session's batter's stumps stand (upright px): the median end of its labelled
    deliveries — a stand-in for the app's stumps lock, which the solver will be given there."""
    ends = {}
    for npz in Path(scan_dir).glob("m*.npz"):
        t = np.load(npz)["truth"]
        ends.setdefault(npz.stem.split("_")[0], []).append(t[np.argsort(t[:, 0])][-1, 1:3])
    return {k: np.median(v, axis=0) for k, v in ends.items()}


def main(scan_dir):
    rows = []
    stumps = stumps_of(scan_dir)
    invented = 0
    negs = sorted(Path(scan_dir).glob("neg_*.npz"))
    for npz in negs:
        d = np.load(npz)
        path = solve(d["det"], stumps[npz.stem.split("_")[1]], float(d["frame_ms"]))
        invented += bool(path)
        print(f"no ball {npz.stem[4:]:14s} -> {'INVENTED a delivery (%d pts)' % len(path) if path else 'nothing, correct'}")
    for npz in sorted(Path(scan_dir).glob("m*.npz")):
        d = np.load(npz)
        det, truth = d["det"], d["truth"]
        r0, p0, _ = score(det, truth, best_per_frame(det))
        path = solve(det, stumps[npz.stem.split("_")[0]], float(d["frame_ms"]))
        r1, p1, n = score(det, truth, path)
        ok = r1 >= 0.6 and p1 >= 0.8
        tag = " (held out)" if npz.stem in HOLDOUT else ""
        rows.append((npz.stem, ok, r1, p1))
        print(f"{npz.stem:14s}{tag:11s} AI alone: found {r0:4.0%} right {p0:4.0%} | AI + physics: found {r1:4.0%} right {p1:4.0%} ({n} pts) {'OK' if ok else 'MISS'}")
    good = sum(1 for r in rows if r[1])
    if negs:
        print(f"\nno-ball stretches where a delivery was invented: {invented} of {len(negs)}")
    print(f"\ndeliveries tracked (>=60% of the ball found, >=80% of points right): {good} of {len(rows)}")
    print(f"mean found {np.mean([r[2] for r in rows]):.0%}, mean right {np.mean([r[3] for r in rows]):.0%}")


if __name__ == "__main__":
    main(sys.argv[1])

"""
STAGE 1 OF THE WHOLE-FLIGHT PROTOTYPE: the AI looks at EVERY part of EVERY frame.

For each hand-labelled delivery (truth-phone.txt), every frame from a little before the first
labelled ball to a little after the last is cut into overlapping 96 px crops (stride 64) and
scored by the ball detector (the same model the app runs). Each crop that says "ball" gives a
position (the detector's own offset inside the crop); near-duplicates are merged. The result,
every ball the AI sees in every frame, is saved per delivery for stage 2 (solve.py).

usage: python scan.py <truth.txt> <raw dir> <keras model> <out dir>
"""
import os
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "ball-detector"))
from make_dataset import Raw, parse_truth, CROP, HALF, W, H  # noqa: E402

STRIDE = 64
LEAD = 20          # frames scanned before the first labelled ball
TAIL = 20          # and after the last
MIN_P = 0.5        # kept for the solver; it decides what is the ball
MERGE_PX = 14
REFINE = 2         # centred second looks at each spot
MOTION_MIN = int(os.environ.get("MOTION_MIN", 40))  # a tile is looked at when something in it changed this much
looked = [0, 0]


def tiles():
    xs = list(range(HALF, W - HALF + 1, STRIDE))
    ys = list(range(HALF, H - HALF + 1, STRIDE))
    if xs[-1] != W - HALF:
        xs.append(W - HALF)
    if ys[-1] != H - HALF:
        ys.append(H - HALF)
    return [(x, y) for y in ys for x in xs]


def scan_span(model, raw, grid, f0, f1):
    """Every AI ball spot in frames f0..f1: rows (frame, x, y, p), upright px."""
    rows = []  # frame, x, y, p
    gx = np.array(sorted({x for x, _ in grid}))
    gy = np.array(sorted({y for _, y in grid}))
    for f in range(f0, f1 + 1):
        trio = [raw.grey(f - 1), raw.grey(f), raw.grey(f + 1)]
        if any(t is None for t in trio):
            continue
        batch = np.stack([np.stack([t[y - HALF:y + HALF, x - HALF:x + HALF] for t in trio], axis=-1) for x, y in grid])
        # NOTHING MOVED, NOTHING TO LOOK AT. A ball in flight differs between t-1 and t+1;
        # a tile where nothing does (most of the picture) is skipped, as the phone will.
        # In and out: changed from t-1 to t AND from t to t+1 (a ball is there at t only), by
        # 16 px blocks; each such block sends only its nearest tile, so no area is scored twice.
        g = [t.astype(np.int16) for t in trio]
        bl = lambda d: d[::2, ::2].reshape(H // 16, 8, W // 16, 8).max(axis=(1, 3))
        both = np.minimum(bl(np.abs(g[1] - g[0])), bl(np.abs(g[2] - g[1])))
        want = set()
        for j, i in zip(*np.nonzero(both >= MOTION_MIN)):
            want.add((int(gx[np.abs(gx - (i * 16 + 8)).argmin()]), int(gy[np.abs(gy - (j * 16 + 8)).argmin()])))
        motion = [(x, y) in want for x, y in grid]
        looked[0] += sum(motion)
        looked[1] += len(motion)
        pred = model.predict(batch.astype(np.float32) / 255.0, batch_size=256, verbose=0)
        keep = []
        for (cx, cy), (p, ox, oy), moved in zip(grid, pred, motion):
            if not moved:
                continue
            if p < MIN_P:
                continue
            keep.append((float(p), cx + float(ox) * HALF, cy + float(oy) * HALF))
        keep.sort(reverse=True)
        merged = []
        for p, x, y in keep:
            if all(np.hypot(x - mx, y - my) > MERGE_PX for _, mx, my in merged):
                merged.append((p, x, y))
        # A SECOND LOOK, CENTRED. The detector places the ball best when it is near the
        # middle of the crop (it was trained within 24 px of it); seen from a tile's edge
        # it was 10-25 px out. Each spot is looked at again from a crop centred on it.
        for _ in range(REFINE):
            if not merged:
                break
            cuts, used = [], []
            for p, x, y in merged:
                x0 = int(np.clip(round(x) - HALF, 0, W - CROP))
                y0 = int(np.clip(round(y) - HALF, 0, H - CROP))
                cuts.append(np.stack([t[y0:y0 + CROP, x0:x0 + CROP] for t in trio], axis=-1))
                used.append((x0 + HALF, y0 + HALF))
            again = model.predict(np.stack(cuts).astype(np.float32) / 255.0, batch_size=256, verbose=0)
            merged = [(float(q), cx + float(ox) * HALF, cy + float(oy) * HALF)
                      for (cx, cy), (q, ox, oy) in zip(used, again) if q >= MIN_P]
        merged.sort(reverse=True)
        final = []
        for p, x, y in merged:
            if all(np.hypot(x - mx, y - my) > MERGE_PX for _, mx, my in final):
                final.append((p, x, y))
        merged = final
        rows += [(f, x, y, p) for p, x, y in merged]
    return rows


def main(truth, raw_dir, model_path, out_dir):
    import tensorflow as tf
    from train_detector import loss
    model = tf.keras.models.load_model(model_path, custom_objects={"loss": loss}, compile=False)
    out = Path(out_dir)
    out.mkdir(parents=True, exist_ok=True)
    grid = tiles()
    raws = {}
    for clip in parse_truth(truth):
        dest = out / f"{clip['id']}.npz"
        if dest.exists():
            continue
        raw = raws.setdefault(clip["raw"], Raw(Path(raw_dir) / clip["raw"]))
        frames = sorted(clip["balls"])
        f0, f1 = frames[0] - LEAD, frames[-1] + TAIL
        rows = scan_span(model, raw, grid, f0, f1)
        np.savez(dest, det=np.array(rows, dtype=np.float32).reshape(-1, 4),
                 truth=np.array([(f, x, y) for f, (x, y) in clip["balls"].items()], dtype=np.float32),
                 span=np.array([f0, f1]), frame_ms=np.array(raw.frame_ms))
        per = len(rows) / max(1, f1 - f0 + 1)
        print(f"{clip['id']}: frames {f0}..{f1}, {len(rows)} AI ball spots ({per:.1f} a frame), tiles looked at so far {looked[0]} of {looked[1]}", flush=True)
    # NO BALL: stretches between deliveries (NEG="m1203c.raw:1000:1100,..."), saved with no truth,
    # to see whether the solver invents a delivery out of people, bats and lights.
    for spec in [s for s in os.environ.get("NEG", "").split(",") if s]:
        name, a, b = spec.split(":")
        dest = out / f"neg_{Path(name).stem}_{a}.npz"
        if dest.exists():
            continue
        raw = raws.setdefault(name, Raw(Path(raw_dir) / name))
        rows = scan_span(model, raw, grid, int(a), int(b))
        np.savez(dest, det=np.array(rows, dtype=np.float32).reshape(-1, 4), truth=np.zeros((0, 3), np.float32),
                 span=np.array([int(a), int(b)]), frame_ms=np.array(raw.frame_ms))
        print(f"no-ball {name} {a}..{b}: {len(rows)} AI ball spots", flush=True)


if __name__ == "__main__":
    main(*sys.argv[1:5])

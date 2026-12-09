"""Hand-checked ball labels -> a training set for the ball detector (Kaggle / any GPU).

Reads truth.txt (the same truth the tracking scoreboard uses) and the bench raws, and cuts
96x96 crops from the upright 720x1280 analysis frame - the exact picture the phone's tracker
sees. Each crop has 3 channels: grey frames t-1, t, t+1, so the network sees both motion and
the ball's look (the "temporal" detector from haraan-ai-design.md 2.2).

  positive  a labelled ball, crop centre jittered up to JITTER px; target = ball offset from
            the crop centre, in units of half a crop (-1..1)
  negative  a crop in a REVIEWED frame whose centre is > NEG_CLEAR px from the ball:
            - random spots (sky, grass, net, pitch)
            - "hard" spots: the strongest motion in the frame (bowler's arm, batter, shadows),
              which is exactly what the motion-only detector confuses with the ball today
            Frames inside the delivery that have no label are never used as negatives (the
            ball may be there, just not marked).

Clips are kept apart: the output has a `clip` per sample so training can hold one clip out
and report an honest score on footage it never saw.

usage: python make_dataset.py <truth.txt> <bench raw dir> <out.npz>
       (run plain `python`, not -I: cv2 lives in the user site-packages)
"""
import re
import sys
from pathlib import Path

import numpy as np

CROP = 96
HALF = CROP // 2
W, H = 720, 1280                    # upright analysis frame
SENSOR = 1280 * 720 + 640 * 360     # bytes per raw frame: Y then Cb
JITTER = 24                         # px the ball may sit off the crop centre
POS_PER_LABEL = 12
NEG_RANDOM_PER_FRAME = 6
NEG_HARD_PER_FRAME = 4
NEG_CLEAR = 40                      # px a negative's centre keeps from the ball
rng = np.random.default_rng(7)


def parse_truth(path):
    clips, cur = [], None
    for line in Path(path).read_text(encoding="utf-8").splitlines():
        line = line.split("#", 1)[0].strip() if line.lstrip().startswith("#") else line.strip()
        if not line:
            continue
        tok = line.split()
        if tok[0] == "clip":
            kv = dict(t.split("=", 1) for t in tok[2:] if "=" in t and not t.startswith("("))
            cur = {"id": tok[1], "raw": kv.get("raw"), "balls": {}, "release": None,
                   "stumps": None, "quiet": [], "cut": None}
            clips.append(cur)
        elif cur is None:
            continue
        elif tok[0] == "delivery" and "release=" in line:
            cur["release"] = int(re.search(r"release=(\d+)", line).group(1))
            cur["stumps"] = int(re.search(r"stumps=(\d+)", line).group(1))
        elif tok[0] == "ball":
            cur["balls"][int(tok[1])] = (float(tok[2]) * W, float(tok[3]) * H)
        elif tok[0] == "quiet":
            cur["quiet"].append((int(tok[1]), int(tok[2])))
        elif tok[0] == "cut":
            cur["cut"] = int(tok[1])
    return [c for c in clips if c["balls"]]


class Raw:
    """Bench raw -> upright grey frames, looked up by the video's own frame index."""

    def __init__(self, path):
        self.mm = np.memmap(path, dtype=np.uint8, mode="r")
        idx = [int(l.split()[0]) for l in Path(str(path) + ".idx").read_text().splitlines() if l.strip()]
        self.pos = {f: i for i, f in enumerate(idx)}

    def grey(self, frame):
        i = self.pos.get(frame)
        if i is None:
            return None
        y = self.mm[i * SENSOR: i * SENSOR + 1280 * 720].reshape(720, 1280)
        # sensor (sx = uy, sy = 719 - ux) -> upright: undo the CCW turn
        return np.rot90(y, -1)


def crop3(frames, cx, cy):
    """3-channel crop centred on (cx, cy), slid inside the frame; returns (crop, centre used)."""
    x0 = int(np.clip(round(cx) - HALF, 0, W - CROP))
    y0 = int(np.clip(round(cy) - HALF, 0, H - CROP))
    out = np.stack([f[y0:y0 + CROP, x0:x0 + CROP] for f in frames], axis=-1)
    return np.ascontiguousarray(out), (x0 + HALF, y0 + HALF)


def main(truth, raw_dir, out):
    X, Y, clip_of, frame_of = [], [], [], []
    for clip in parse_truth(truth):
        rp = Path(raw_dir) / clip["raw"]
        if not rp.exists():
            print(f"skip {clip['id']}: {rp} missing")
            continue
        raw = Raw(rp)
        balls = clip["balls"]
        lo, hi = clip["release"] or min(balls), clip["stumps"] or max(balls)
        reviewed = set(balls)
        for a, b in clip["quiet"]:
            reviewed.update(range(a, b + 1))
        npos = nneg = 0
        for f in sorted(reviewed):
            if clip["cut"] is not None and f >= clip["cut"]:
                continue
            trio = [raw.grey(f - 1), raw.grey(f), raw.grey(f + 1)]
            if any(t is None for t in trio):
                continue
            ball = balls.get(f)
            if ball is None and lo <= f <= hi:
                continue  # inside the flight but unmarked: the ball may be there
            if ball is not None:
                for _ in range(POS_PER_LABEL):
                    jx, jy = rng.uniform(-JITTER, JITTER, 2)
                    img, (ux, uy) = crop3(trio, ball[0] - jx, ball[1] - jy)
                    X.append(img)
                    Y.append((1.0, (ball[0] - ux) / HALF, (ball[1] - uy) / HALF))
                    clip_of.append(clip["id"]); frame_of.append(f); npos += 1

            def far(x, y):
                return ball is None or np.hypot(x - ball[0], y - ball[1]) > NEG_CLEAR

            for _ in range(NEG_RANDOM_PER_FRAME):
                x, y = rng.uniform(HALF, W - HALF), rng.uniform(HALF, H - HALF)
                if far(x, y):
                    X.append(crop3(trio, x, y)[0]); Y.append((0.0, 0.0, 0.0))
                    clip_of.append(clip["id"]); frame_of.append(f); nneg += 1
            motion = np.abs(trio[2].astype(np.int16) - trio[0].astype(np.int16)).astype(np.float32)
            motion = motion[::8, ::8]
            for k in np.argsort(motion, axis=None)[::-1][:200:20][:NEG_HARD_PER_FRAME]:
                y, x = np.unravel_index(k, motion.shape)
                x, y = x * 8 + rng.uniform(-6, 6), y * 8 + rng.uniform(-6, 6)
                if motion.flat[k] > 12 and far(x, y):
                    X.append(crop3(trio, x, y)[0]); Y.append((0.0, 0.0, 0.0))
                    clip_of.append(clip["id"]); frame_of.append(f); nneg += 1
        print(f"{clip['id']}: {len(balls)} labelled balls -> {npos} positive, {nneg} negative crops")

    if not X:
        sys.exit("no samples: check the raw dir")
    np.savez_compressed(out, x=np.stack(X), y=np.array(Y, np.float32),
                        clip=np.array(clip_of), frame=np.array(frame_of, np.int32))
    print(f"{out}: {len(X)} crops of {CROP}x{CROP}x3")


if __name__ == "__main__":
    if len(sys.argv) != 4:
        sys.exit(__doc__)
    main(*sys.argv[1:])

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

v2 additions (2026-12-11), all from the SAME labelled footage - no new video:
  frame gaps  t-1/t+1 are taken GAPS_MS apart (default 16.7 and 33.3 ms), found from the raw's
              own timestamps, so one 60 fps label also teaches the 30 fps picture the live
              camera often gets. (v1 took the next frame whatever the rate: 8.3 ms on iPhone 120.)
  streaks     STREAKS copies of each ball crop with the ball smeared along its own flight, the
              long yellow streak a floodlit 30 fps frame shows (net test 2026-12-09). The same
              smear is put on some empty crops, so "blurred" never means "ball" by itself.
  hard        HARD_MODEL=<model.keras>: the strongest-motion spots of every labelled frame
              are scored by that model, and the ones it wrongly likes (p >= HARD_MIN) are kept
              as negatives - its own mistakes. Never on HOLDOUT clips, so scores stay fair.
Each sample has a `kind`: gap in ms (17 / 33), plus "s" for a streak, "h" for a mined mistake.

usage: python make_dataset.py <truth.txt> <bench raw dir> <out.npz>
       (run plain `python`, not -I: cv2 lives in the user site-packages)
"""
import os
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
GAPS_MS = [float(g) for g in os.environ.get("GAPS_MS", "16.667,33.333").split(",")]
STREAKS = int(os.environ.get("STREAKS", 4))               # streaked copies per labelled ball
STREAK_NEG_PER_FRAME = int(os.environ.get("STREAK_NEG", 2))
HARD_MODEL = os.environ.get("HARD_MODEL")
HARD_MIN = float(os.environ.get("HARD_MIN", 0.3))
HARD_PER_FRAME = 3
HOLDOUT = [h for h in os.environ.get("HOLDOUT", "").split(",") if h]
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
        rows = [l.split() for l in Path(str(path) + ".idx").read_text().splitlines() if l.strip()]
        self.pos = {int(r[0]): i for i, r in enumerate(rows)}
        ms = [float(r[1]) for r in rows if len(r) > 1]
        steps = np.diff(ms) if len(ms) > 1 else np.array([16.667])
        self.frame_ms = float(np.median(steps)) if len(steps) else 16.667

    def gap(self, ms):
        """Frames apart that come nearest [ms] (at least one)."""
        return max(1, int(round(ms / self.frame_ms)))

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


def streak(img, centres, ux, uy, length, gain):
    """Smear what moves in [img] (3 frames) along (ux, uy) by [length] px, trailing behind.

    The still scene is the per-pixel median of the three frames; what differs from it (the
    ball, an arm) is spread over the path it covered while the shutter was open, as a long
    exposure under floodlights does, and [gain] keeps a saturated streak bright. Each frame is
    smeared only in a band behind ITS OWN [centres][c], so the rest stays sharp like a tripod shot.
    """
    f = img.astype(np.float32)
    bg = np.median(f, axis=-1, keepdims=True)
    layer = f - bg
    steps = max(2, int(length // 2))
    acc = np.zeros_like(layer)
    for k in range(steps + 1):
        dx, dy = -ux * length * k / steps, -uy * length * k / steps
        acc += np.roll(np.roll(layer, int(round(dy)), axis=0), int(round(dx)), axis=1)
    acc /= steps + 1
    yy, xx = np.mgrid[0:CROP, 0:CROP].astype(np.float32)
    out = np.empty_like(f)
    for c, (cx, cy) in enumerate(centres):
        # distance from the segment (cx,cy) -> (cx,cy) - u*length
        px, py = xx - cx, yy - cy
        t = np.clip(-(px * ux + py * uy) / max(length, 1e-3), 0.0, 1.0)
        d = np.hypot(px + ux * length * t, py + uy * length * t)
        band = np.clip((14.0 - d) / 6.0, 0.0, 1.0)
        out[..., c] = bg[..., 0] + layer[..., c] * (1 - band) + acc[..., c] * gain * band
    return np.clip(out, 0, 255).astype(np.uint8)


def streak_gain(length):
    """A floodlit ball saturates: its streak stays near full brightness however long it is."""
    return rng.uniform(0.7, 1.0) * float(np.clip(length / 12.0, 1.0, 3.5))


def load_hard_model():
    if not HARD_MODEL:
        return None
    import tensorflow as tf
    sys.path.insert(0, str(Path(__file__).parent))
    from train_detector import loss  # the custom loss the model was saved with
    return tf.keras.models.load_model(HARD_MODEL, custom_objects={"loss": loss}, compile=False)


def main(truth, raw_dir, out):
    X, Y, clip_of, frame_of, kind_of = [], [], [], [], []
    hard_model = load_hard_model()
    nhard = 0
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
        held = clip["id"] in HOLDOUT

        def add(img, y, f, kind):
            X.append(img); Y.append(y); clip_of.append(clip["id"]); frame_of.append(f); kind_of.append(kind)

        for gap_ms in GAPS_MS:
            g = raw.gap(gap_ms)
            tag = str(int(round(g * raw.frame_ms)))
            for f in sorted(reviewed):
                if clip["cut"] is not None and f >= clip["cut"]:
                    continue
                trio = [raw.grey(f - g), raw.grey(f), raw.grey(f + g)]
                if any(t is None for t in trio):
                    continue
                ball = balls.get(f)
                if ball is None and lo <= f <= hi:
                    continue  # inside the flight but unmarked: the ball may be there
                if ball is not None:
                    for _ in range(POS_PER_LABEL):
                        jx, jy = rng.uniform(-JITTER, JITTER, 2)
                        img, (ux, uy) = crop3(trio, ball[0] - jx, ball[1] - jy)
                        add(img, (1.0, (ball[0] - ux) / HALF, (ball[1] - uy) / HALF), f, tag); npos += 1
                    # the flight's own direction, from the labels either side
                    a, b = balls.get(f - 1) or ball, balls.get(f + 1) or ball
                    vx, vy = b[0] - a[0], b[1] - a[1]
                    step = np.hypot(vx, vy) / max(1, (f + 1 if f + 1 in balls else f) - (f - 1 if f - 1 in balls else f))
                    if np.hypot(vx, vy) > 0.5:
                        vx, vy = vx / np.hypot(vx, vy), vy / np.hypot(vx, vy)
                        # where the ball is in the frames either side: labelled, else carried on
                        side = [balls.get(f - g) or (ball[0] - vx * step * g, ball[1] - vy * step * g), ball,
                                balls.get(f + g) or (ball[0] + vx * step * g, ball[1] + vy * step * g)]
                        for _ in range(STREAKS):
                            jx, jy = rng.uniform(-JITTER / 2, JITTER / 2, 2)
                            img, (ux, uy) = crop3(trio, ball[0] - jx, ball[1] - jy)
                            cs = [(p[0] - ux + HALF, p[1] - uy + HALF) for p in side]
                            bx, by = cs[1]
                            length = rng.uniform(8, 40)
                            img = streak(img, cs, vx, vy, length, streak_gain(length))
                            # the blob's middle is where a tracker would put it
                            mx, my = bx - vx * length / 2, by - vy * length / 2
                            add(img, (1.0, float(np.clip((mx - HALF) / HALF, -1, 1)), float(np.clip((my - HALF) / HALF, -1, 1))), f, tag + "s")
                            npos += 1

                def far(x, y):
                    return ball is None or np.hypot(x - ball[0], y - ball[1]) > NEG_CLEAR

                for _ in range(NEG_RANDOM_PER_FRAME):
                    x, y = rng.uniform(HALF, W - HALF), rng.uniform(HALF, H - HALF)
                    if far(x, y):
                        add(crop3(trio, x, y)[0], (0.0, 0.0, 0.0), f, tag); nneg += 1
                motion = np.abs(trio[2].astype(np.int16) - trio[0].astype(np.int16)).astype(np.float32)
                motion = motion[::8, ::8]
                order = np.argsort(motion, axis=None)[::-1]
                spots = []
                for k in order[:200:20][:NEG_HARD_PER_FRAME]:
                    y, x = np.unravel_index(k, motion.shape)
                    x, y = x * 8 + rng.uniform(-6, 6), y * 8 + rng.uniform(-6, 6)
                    if motion.flat[k] > 12 and far(x, y):
                        img = crop3(trio, x, y)[0]
                        add(img, (0.0, 0.0, 0.0), f, tag); nneg += 1
                        spots.append(img)
                # smeared empties: an arm or a shadow streaked like a ball is still not one
                for img in spots[:STREAK_NEG_PER_FRAME]:
                    ang = rng.uniform(0, 2 * np.pi)
                    ln = rng.uniform(8, 40)
                    add(streak(img, [(HALF, HALF)] * 3, np.cos(ang), np.sin(ang), ln, streak_gain(ln)),
                        (0.0, 0.0, 0.0), f, tag + "s"); nneg += 1
                # the model's own mistakes among many more moving spots
                if hard_model is not None and not held:
                    cands = []
                    for k in order[:600:12]:
                        if motion.flat[k] <= 8:
                            break
                        y, x = np.unravel_index(k, motion.shape)
                        x, y = x * 8 + 4, y * 8 + 4
                        if far(x, y):
                            cands.append(crop3(trio, x, y)[0])
                    if cands:
                        p = hard_model.predict(np.stack(cands).astype(np.float32) / 255.0, verbose=0)[:, 0]
                        for i in np.argsort(p)[::-1][:HARD_PER_FRAME]:
                            if p[i] >= HARD_MIN:
                                add(cands[i], (0.0, 0.0, 0.0), f, tag + "h"); nneg += 1; nhard += 1
        print(f"{clip['id']}: {len(balls)} labelled balls, frame {raw.frame_ms:.1f} ms -> {npos} positive, {nneg} negative crops", flush=True)

    if not X:
        sys.exit("no samples: check the raw dir")
    np.savez_compressed(out, x=np.stack(X), y=np.array(Y, np.float32),
                        clip=np.array(clip_of), frame=np.array(frame_of, np.int32), kind=np.array(kind_of))
    print(f"{out}: {len(X)} crops of {CROP}x{CROP}x3 ({nhard} mined mistakes)")


if __name__ == "__main__":
    if len(sys.argv) != 4:
        sys.exit(__doc__)
    main(*sys.argv[1:])

"""Build the tracking debug viewer from a scoreboard run.

Reads the scoreboard's frame log (app/build/reports/vision-bench/frames.json), cuts every
analysed frame out of the bench raws as a small upright JPEG, and writes a self-contained
folder you open in a browser (no server needed):

    OUT/viewer.html   the viewer (copied from this folder)
    OUT/data.js       the frame log as `window.BENCH = [...]`
    OUT/img/<raw>/<frame>.jpg

usage: python make_viewer.py FRAMES_JSON BENCH_DIR OUT
"""
import json
import os
import shutil
import sys

import cv2
import numpy as np

SENSOR_W, SENSOR_H = 1280, 720
FRAME_BYTES = SENSOR_W * SENSOR_H + (SENSOR_W // 2) * (SENSOR_H // 2)
HERE = os.path.dirname(os.path.abspath(__file__))
TRUTH = os.path.join(HERE, "..", "..", "app", "src", "test", "resources", "vision-bench", "truth.txt")

frames_json, bench, out = sys.argv[1], sys.argv[2], sys.argv[3]
runs = json.load(open(frames_json, encoding="utf-8"))

raw_of = {}
for line in open(TRUTH, encoding="utf-8"):
    w = line.split()
    if w and w[0] == "clip":
        raw_of[w[1]] = next(x.split("=", 1)[1] for x in w[2:] if x.startswith("raw="))

wanted = {}
for r in runs:
    r["raw"] = raw_of[r["clip"]]
    wanted.setdefault(r["raw"], set()).update(f["f"] for f in r["frames"])

os.makedirs(os.path.join(out, "img"), exist_ok=True)
for raw, frames in wanted.items():
    line_of = {}
    for k, l in enumerate(open(os.path.join(bench, raw + ".idx"))):
        p = l.split()
        if p:
            line_of[int(p[0])] = k
    d = os.path.join(out, "img", raw)
    os.makedirs(d, exist_ok=True)
    with open(os.path.join(bench, raw), "rb") as f:
        for fr in sorted(frames):
            dst = os.path.join(d, f"{fr}.jpg")
            if os.path.exists(dst) or fr not in line_of:
                continue
            f.seek(line_of[fr] * FRAME_BYTES)
            y = np.frombuffer(f.read(SENSOR_W * SENSOR_H), np.uint8).reshape(SENSOR_H, SENSOR_W)
            up = np.rot90(y, -1)  # sensor is the upright frame turned CCW (to_bench_raw.py)
            small = cv2.resize(np.ascontiguousarray(up), (360, 640), interpolation=cv2.INTER_AREA)
            cv2.imwrite(dst, small, [cv2.IMWRITE_JPEG_QUALITY, 72])
    print(f"{raw}: {len(frames)} frames")

with open(os.path.join(out, "data.js"), "w", encoding="utf-8") as f:
    f.write("window.BENCH = ")
    json.dump(runs, f, separators=(",", ":"))
    f.write(";\n")
shutil.copy(os.path.join(HERE, "viewer.html"), os.path.join(out, "viewer.html"))
print("open", os.path.join(out, "viewer.html"))

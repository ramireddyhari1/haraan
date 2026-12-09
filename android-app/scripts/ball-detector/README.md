# Ball detector (AI) — train on Kaggle, run on the phone

Step 2.2 of `android-app/docs/haraan-ai-design.md`. A tiny CNN that looks at 96×96 crops
(grey frames t-1, t, t+1) and answers "ball here?" plus the ball's exact centre. Trained on a
free cloud GPU, shipped as int8 TFLite, scored on the same bench as today's tracker.

Where things run (decided 2026-12-03):

| Job | Where | Cost |
|---|---|---|
| Build the training set | This PC (`make_dataset.py`) | ₹0 |
| Train | **Kaggle Notebooks**, GPU T4 ×2 or P100, ~30 h/week free | ₹0 |
| Longer/faster training if Kaggle runs out | **E2E Networks** L4 by the hour (~₹49/h) — delete the node after | ~₹1–2k per round |
| Clips, bench, review | Z400 + `C:/Users/harih/haraan-vision-bench` | ₹0 |
| Off-site backup / watchdog | Oracle Cloud Always Free (Mumbai) | ₹0 |
| Live detection | On the phone (TFLite) | ₹0 |

## 1. Build the data set (this PC)

```
cd android-app/scripts/ball-detector
python make_dataset.py ../../app/src/test/resources/vision-bench/truth.txt C:/Users/harih/haraan-vision-bench/raw C:/Users/harih/haraan-vision-bench/detector/balls-v0.npz
```

Run plain `python` (cv2 is in user site-packages). v0 (2026-12-03): 158 labelled balls from
img6056 + img6053 → 5,113 crops (1,896 ball, 3,217 empty; "hard" empties are the strongest
motion in the frame — the bowler's arm, the batter, shadows). Checked on a contact sheet:
circles on the ball, no ball in the empty crops.

## 2a. Train on this PC (v0-sized sets: ~10 min on CPU)

TensorFlow 2.22 lives in a venv on **D:** (C: is full — keep pip's temp and cache on D: too):
```
cd D:/haraan-ml
export TEMP=D:/haraan-ml/tmp TMP=D:/haraan-ml/tmp PIP_CACHE_DIR=D:/haraan-ml/pipcache
./tfenv/Scripts/python <repo>/android-app/scripts/ball-detector/train_detector.py C:/Users/harih/haraan-vision-bench/detector/balls-v0.npz D:/haraan-ml/v0
```
Landmine (fixed 12-03): BatchNorm's default momentum 0.99 never settles on a small set
(~19 steps/epoch) — the model output one constant for every crop. Now momentum 0.9.

**v0 result (12-03, held out img6053, trained on img6056 only):** recall 93.4% / precision
98.9% at 0.5 (89.2 / 99.3 at 0.7), centre error median 5.0 px, p90 11.9 px. Both clips are the
same iPhone 4K day session — this does NOT yet say how it does on nets, gully, night or other
phones, and it scores crops near the ball, not a whole-frame scan. Model: 59 KB int8 TFLite,
copied to `<bench>/detector/v0/`.

## 2b. Train on Kaggle (when sets grow; one-time setup ~10 min)

1. Sign up at kaggle.com and **verify your phone number** (Settings → Phone verification) —
   without it the GPU option stays greyed out.
2. Datasets → New Dataset → upload `balls-v0.npz` (81 MB) and `train_detector.py`.
   Keep it **Private** (it's our footage).
3. Code → New Notebook → Add Input → your dataset. Right panel: Accelerator → **GPU T4 x2**.
4. One cell:
   ```
   !python /kaggle/input/<your-dataset>/train_detector.py /kaggle/input/<your-dataset>/balls-v0.npz /kaggle/working
   ```
5. When it ends, download from Output: `ball_detector_int8.tflite`, `ball_detector.keras`,
   `report.txt`. Put them in `C:/Users/harih/haraan-vision-bench/detector/v0/`.

`report.txt` is scored on a clip the model never trained on (held-out clip). `EPOCHS=5`
in the environment gives a quick dry run.

## 3. What v0 is and isn't

158 balls from two clips is far too little to beat the motion detector — v0 proves the pipeline
(data → GPU → TFLite) end to end. The real gain is **data**: target 3,000–10,000 labelled balls
across red / white / pink leather and tennis, nets / gully / turf, day / floodlights, 30/60/120 fps.
Gully and turf footage is where we can beat Fulltrack (theirs is mostly standard nets).

To add data: film, convert with `../vision-bench/to_bench_raw.py`, label with
`../vision-bench/propose_labels.py` + `contact_sheet.py` into `truth.txt` (every position
checked by eye), re-run step 1 (bump the file name: `balls-v1.npz`), re-train.

## 4. Next (not built yet)
- Load the TFLite in the app behind a switch (debug only), run it on the tracker's proposals +
  the whole-flight fit's prediction, and score it on the bench against today's board.
- Stump keypoints model (design 2.3), same route.

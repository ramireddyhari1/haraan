# Haraan AI — ball tracking design for the hardware we have (2026-11-30)

Goal: Fulltrack-class tracking (learned ball detector + whole-flight physics fit + learned stump
keypoints) without buying servers. Background: `ball-tracking-audit-2026-11-27.md` and memory
`fulltrack-ai-how-it-works`.

## 1. What the hardware can do (measured 2026-11-30)

| Machine | Facts | Use it for |
|---|---|---|
| Home server HP Z400 | Xeon E5620 (2010), 4 cores, Hyper-Threading **off** in BIOS (CPU has it), **no AVX** (SSE4.2 only), 16 GB RAM (13 GB free), SSD 212 GB free + 433 GB HDD, load ~0.2, GPU GeForce GTS 450 (Fermi, no modern CUDA) | Clip storage, queue jobs, classic OpenCV, the physics fit, the labelling/review tool, dataset store. **Not** neural-network training; NN inference only after a benchmark (many prebuilt AI runtimes need AVX). |
| Dev laptop | i5-1135G7, 8 GB, Iris Xe | Labelling, bench runs, exporting models. Training only tiny models, slowly. |
| Phones (Motorola Edge 70 Pro etc.) | Modern ARM CPU + GPU + NPU, TFLite delegates | **Running the neural networks**, live, in the camera screen. |
| Rented GPU (Colab / Kaggle free tier, or a paid hour) | NVIDIA GPU by the hour | **Training** the detector and the stump-keypoint model, a few hours per version. |

Fulltrack's patent allows processing on a server, on the device, or both. For us the answer is clear:
**AI runs on the phone, the server does the bookkeeping and the second opinion, training is rented.**

## 2. The pipeline

```
PHONE (live, per frame)                            PHONE (after the ball, ~0.3 s)          SERVER (queue, minutes)
camera 60 fps ─► FrameDeflicker ─► proposals ─┐
                 (night bands)    motion diff  ├─► tiny CNN on 96 px crops ─► all candidates ─► WHOLE-FLIGHT FIT ─► result card / replay
                                  + colour     ┘   (TFLite, GPU/NNAPI)         for 3 s          RANSAC + QuadSpeed   │
stumps: CNN keypoints (both sets, once at Setup) ─► camera solve (reprojection fit) ─────────────────┘                   │
                                                                                                                         ▼
                                                                    clip + candidates + result uploaded ─► queue job: full-res re-run,
                                                                                                           store for review/labels,
                                                                                                           /control correction screen
```

### 2.1 Whole-flight fit (no AI — build first)
- Keep the per-frame candidates (already exposed: `DeliveryChain.ballCandidatesAt`).
- After the delivery, RANSAC: sample 3–4 candidates from different frames, fit the 3D flight
  through the camera (`QuadSpeed` model: gravity, one bounce, drag), count candidates within a few
  pixels of the projected path, keep the best; refit on all inliers.
- Constraints: release region (near the bowler's stumps, above them), speed 40–160 km/h, bounce
  inside the pitch, ball must head for the batter's end.
- Replaces the frame-by-frame confirmed-track rules as the source of the delivery; the old tracker
  stays as a proposal source. Cost: milliseconds on the phone.
- Fixes the failures found this week by construction: a missed frame, a size jump or a junk blob
  can't break a path that is chosen from the whole flight.

### 2.2 Ball detector (AI)
- Tiny CNN classifier/regressor on 96×96 crops around motion/colour proposals and the fit's
  prediction; input = 2–3 stacked frames so it sees motion and appearance (the patent's temporal
  variant). Output: ball / not ball + sub-pixel centre + confidence.
- Size target: under 1 M parameters, int8 TFLite, under 3 ms per crop on the phone's GPU/NPU,
  10–20 crops per frame.
- Data: 3,000–10,000 labelled crops to start (red, white and pink leather, tennis; day, floodlights;
  30 and 60 fps; nets and grounds). Labels come from the existing tools (`propose_labels.py`,
  contact sheets, the bench viewer), the correction screen (§2.4), and every ball the fit
  accepts with high confidence (checked by a person before it enters the training set).
- Train on a rented GPU, export TFLite (phone) and ONNX (bench), so the scoreboard scores the
  shipped model.

### 2.3 Stump keypoints (AI)
- Small CNN (U-Net style, as in the patent) predicting the top and foot of each stump, both sets,
  on a downscaled frame, run at Setup and every few seconds after.
- Camera solved by minimising reprojection error over all 12 points with outlier rejection —
  replaces the comb/contour finder and the lens guessing found this week.
- Data: a few thousand frames; the guided Setup's hand-placed boxes already produce labels.

### 2.4 Server's job (fits the Z400)
- Queue job per uploaded clip (the queue workers exist): store clip + candidates + result; re-run
  the whole-flight fit at full resolution with classic OpenCV (SSE4.2 is enough). Not real-time:
  a few seconds per ball on one core is fine.
- `/control` review screen: play the clip, drag release / bounce / stumps frames and the path's
  points, save the correction **next to** the automatic result. Corrections become training labels.
- Dataset store on the HDD (`/backup` has 433 GB free).
- Before any neural network runs on the server: a 10-minute benchmark of OpenCV DNN / NCNN on
  this CPU (no AVX). Install numpy/OpenCV/ffmpeg only with approval — it's the production box.

## 3. Cheap upgrades, in order of value
1. **Turn Hyper-Threading on in the Z400 BIOS** (already on the open list): 4 → 8 threads, free.
2. A used low-profile NVIDIA card with no extra power plug (GTX 1650 class, 75 W) would give the
   server real CUDA inference; it fits the Z400's PCIe slot and PSU. Only worth it if §2.4 grows
   beyond what the phones can do.
3. A radar gun (or Pocket Radar) for one validation session — the only way to put a measured
   accuracy number next to Fulltrack's published one (+2.6 km/h vs radar).

## 4. Order of work
1. Whole-flight fit on the bench (no AI, no new hardware). Measure against today's board.
2. Upload candidates + result with each clip; review/correction screen in `/control`.
3. Collect and label: target 40 deliveries / 4,000 frames across conditions (audit §5).
4. Ball detector v1 (rented GPU) → TFLite in the camera behind a switch → bench + field compare.
5. Stump keypoints v1 → camera solve → compare.
6. Radar session; publish our own measured accuracy.

Patent note: US11615540B2 (Maiden AI / Fulltrack) covers single-camera 3D tracking with a neural
detector and a physics-constrained fit with inlier selection. Have the claims read before shipping
something close to it.

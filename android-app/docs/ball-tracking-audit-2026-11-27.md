# Ball tracking — audit and upgrade plan (2026-11-27)

Scope: the Android vision package `app/src/main/java/com/haraan/app/vision/` (~22,600 lines, 61 files)
and the scoreboard bench (`TrackingScoreboardTest`, `scripts/vision-bench/`, `truth.txt`).
Nothing was changed in code for this audit.

## 1. What exists today

| Stage | Where | How it works |
|---|---|---|
| Camera input | `camera/CameraDeviceScreen.kt` | CameraX, 60 fps where the phone gives it (Motorola Edge 70 Pro: 1080p60, measured), else 30. Live analysis throttled to ~30/s. |
| Ball detection | `OpenCvBallTracker.detect()` | Grey frame **difference** vs a frame ≥25 ms old → Otsu threshold (floor 12, cap 22 while following) → 3×3 open → contours → size / circularity ≥0.45 / aspect ≤3.2 / not-inside-a-body / not-a-ghost (learned background). Whole frame at **480 px wide**; inside a "corridor" (stumps-to-stumps box) at up to 300k px. |
| Tracking | `OpenCvBallTracker.updateTracking()` | One confirmed track + up to 5–14 tentative tracks; constant-velocity prediction, hand-tuned gates; coast 2 frames (whole frame) / 200 ms (corridor). **No Kalman filter, no covariance.** |
| Stumps / calibration | `WicketTracker`, `StumpProfile`, `FarWicketSearch`, `PitchGround`, `PitchCamera`, `StumpAlignGuide` | Comb fit on full-res luma + Cb plane; two-tap or guided manual setup; camera pose from the two wickets (or one wicket + gravity tilt). |
| Trajectory / bounce / speed | `FlightTrim`, `QuadSpeed`, `BouncePoint`, `BallDrag`, `BallSizer`, `FlightMetrics` | 3D ballistic fit (in-leg, bounce place/time scanned, out-leg), drag per ball type, optional swing/turn (F-test gated), LBW projection. |
| Clip re-analysis | `ClipFlightAnalyzer`, `DeliveryChain` | After each ball the saved clip is re-tracked at full rate and replaces the live result if longer. |
| Validation | `TrackingScoreboardTest` + `truth.txt` | Per-delivery found/shown, recall at 1.5 px on labelled frames, speed vs geometry-free timing, bounce frame. |

**One engine behind three features.** Bowling sessions and live match tracking both run inside
`CameraDeviceScreen`, which creates `OpenCvBallTracker` directly. Track-a-clip and the after-ball
re-analysis run `ClipDeliveryAnalyzer` / `ClipFlightAnalyzer` → `DeliveryChain` → the same
`OpenCvBallTracker`. All three end in `FlightMetrics` → `QuadSpeed`. So one fix to the detector or
tracker improves all three, and one regression breaks all three. The bench must score that shared
chain, and it does (`TrackingScoreboardTest` drives `DeliveryChain`), but the live screen still has its
own per-frame glue outside `DeliveryChain`.

## 2. What the numbers actually are

The "~40%" could not be reproduced, because the bench cannot run right now and the truth set is tiny:

- **Truth set:** 177 hand-checked ball centres in **3 clips** (2 × iPhone 4K 120 fps, 1 × Motorola 1080p30 tennis ball). 10 more net windows say only "a ball was bowled here" (464 px WhatsApp re-encode). No red leather, white or pink ball clip; no spin/swing clip; no side-on camera; no night/floodlight clip; no real venue camera.
- **Bench raws are gone** — they lived in session scratchpads, which were cleared. They must be re-converted from `Downloads/IMG_605x.MOV` and the WhatsApp net video before anything can be measured.
- **Last recorded board (memories, Oct–Nov):** 120 fps 6/12 deliveries shown, 30 fps 6/12; recall ~84–85 % at 60/120 fps on the labelled clips; 0 false deliveries shown; 4K speeds −2 % and −11 % vs timing; Motorola tennis ball 48 km/h vs ~67 truth (3D depth, not 2D tracking).

So the honest status is: **2D tracking is good on clean 120 fps iPhone footage, weak at 30 fps and on low-res footage, and the 3D/speed stage has its own depth error from behind the arm.** Any accuracy claim beyond that needs a bigger truth set first.

### Measured baseline (bench rebuilt 2026-11-27)

Full board: `C:/Users/harih/haraan-vision-bench/baselines/2026-11-27-scoreboard.md`. The bowling-session
clip (s1119b6) is missing because its raw file was lost, so these are 12 deliveries, not 13.

| | 120 fps | 60 fps | 30 fps |
|---|---|---|---|
| Deliveries shown (all 12) | 6/12 | 6/12 | 6/12 |
| — clean 4K clips (2) | 2/2 | 2/2 | 2/2 |
| — net session, 464 px (10) | 4/10 | 4/10 | 4/10 |
| Detector recall, 4K clips | 92% / 91% | 93% / 88% | 95% / 80% |
| Track recall, 4K clips | 85% / 84% | 88% / 85% | 90% / 80% |
| Track precision, 4K clips | 97% / 97% | 100% / 97% | 100% / 100% |
| Median / p90 error | 1.6 / 2.0 px | 1.6 / 2.0 px | 1.6 / 2.0 px |
| Speed vs timing truth | −4.5 / −12.1 % | −4.8 / −12.9 % | −7.1 / −15.9 % |
| False deliveries shown | 0 | 0 | 0 |
| Ball tracker time | ~3–5 ms/frame on this PC (JVM), not phone time | | |

What it says:
- **Deliveries shown: 50 % overall**, close to the "~40 %" reported from the field. The failures are
  almost all on the low-resolution net footage, where the **stumps are never locked** in 6 of the 10
  windows ("Live camera from cold" table: no lock for net04 and net06–10). With no lock there is no
  corridor and no 3D fit, so nothing is shown. This is cause 4 below, and it outweighs the ball detector.
- On clean footage the **detector** limits recall, not the tracker: detector recall is 88–95 %, and
  the tracker keeps nearly all of it (track recall 80–90 %) at 97–100 % precision. So most of the
  gain must come from better detection (resolution, colour, a learned detector), not cleverer association.
- Net windows have no ball labels, so their recall cannot be measured. They carry 1.2–6.9 false
  candidates per frame (bowler's arm, fielders), against about 1–2 on the 4K clips.
- Speed is still 5–16 % low on the 4K clips. That is the 3D stage (cause 9), already documented.

## 3. Top 10 causes of tracking failure (ranked by expected impact)

1. **Detection is motion-only.** A candidate exists only if the grey difference against an older frame passes a threshold. There is no appearance model — no colour, no learned "this is a ball". Consequences: a ball against a background of similar brightness disappears (red leather on a brown pitch has almost the same luma); anything round that moves (hand, shoe, a ball in the next net) is a candidate; a ball that is slow in the picture (head-on, near the bounce) leaves almost no difference.
2. **Resolution throws the far ball away.** The whole-frame pass is 480 px wide plus a 5×5 blur and a 3×3 opening. Past ~12 m the ball is 1–3 px and the opening erases it (memory: "far ball >12 m invisible at 480 px"). Corridor mode recovers detail, but only once stumps are locked.
3. **Frame rate and motion blur.** At 30 fps a 120 km/h ball moves ~1.1 m between frames and becomes a streak; the shape filters (circularity ≥0.45, aspect ≤3.2) reject long streaks. Bench history: 30 fps was 0/2, now 6/12 after time-based rules. Most Android phones only give apps 30 (Motorola gives 60 unlisted).
4. **Everything good depends on a stumps lock.** The corridor, funnel, target heading, slower speed floor, longer coast and lower area floor all switch on only with a steady wicket. Without it the tracker runs the strictest rules (coast 2 frames). Batter in front, coloured or plastic stumps, a far wicket at 22 m+ all delay or block the lock.
5. **Association is hand-tuned, not a proper filter.** Constant-velocity prediction with gate floors expressed as fractions of the frame; no Kalman state covariance, no gravity term, no measurement noise model. 56 tuned constants in the tracker alone (48 in `QuadSpeed`, 17 in `FlightTrim`), many tuned on one clip — an over-fitting risk the comments themselves record ("tuned on the 120 fps net clip").
6. **First confirmed track wins.** Once a track confirms (bowler's hand at release, a fielder, a passer-by) the real ball is kept out until it dies; the code comments record this happening more than once. There is no second-pass "which of these tracks is the delivery" over the whole clip during live tracking.
7. **Whole-frame drop on camera motion.** If more than 12 % of pixels change, the frame is discarded. A hand-held phone, a player close to the lens, or auto-exposure steps lose frames exactly when the ball is in flight. `CameraMotion` (LK flow + similarity fit) exists but is used only for the wicket, not to stabilise the ball difference.
8. **Bounce is inferred, rarely seen.** From behind the arm the 2D kink is a few pixels; `BouncePoint` needs the pitch quad, and `QuadSpeed` scans bounce time inside the 3D fit. When the bounce frame is missed (30 fps, far end) the fit is degenerate — pull, bounce time and speed trade off (38–99 km/h on one clip). There is no multi-bounce model.
9. **Single-camera depth near lens height.** Behind the bowler the far flight is level with the lens: 8 cm of height error = 4 m of depth. Lens focal and camera height are assumed (1.4 frame widths, 1.3–1.4 m) whenever Camera2 or the two-wicket solve does not give them. This is the cause of the 48 vs 67 km/h session reading — not the 2D tracker.
10. **The bench is too small and not durable.** 3 labelled clips, raws deleted, no per-frame false-positive count, no ID-switch count, no trajectory error in metres, no per-condition breakdown (ball colour, light, fps, camera position). Every fix so far was tuned against what it could see, which is why "40 %" in the field and "85 %" on the bench can both be true.

### Night / floodlights (reported by the user 2026-11-27; causes read from code, NOT yet confirmed on a night clip)

`camera/ShutterControl.kt` switches the camera to manual exposure whenever auto-exposure picks a
shutter longer than ~1/800 s — in daylight it often stays automatic, **at night it always goes
manual**. Manual mode then does four things that hurt tracking only at night:

- **N1. Forces 30 fps.** It sets `SENSOR_FRAME_DURATION` to a hard-coded 33.3 ms. With auto-exposure
  off, that frame duration *is* the frame rate, so a camera bound at 60 fps drops to 30 about
  1.5 s after binding. `FrameRateMeter` times the first frames, likely before this happens, so
  the "60 fps measured" readout would not show it. 30 fps is the worst rate on the bench.
- **N2. No flicker handling.** In India, floodlights, tube lights and most LEDs pulse at 100 Hz
  (50 Hz mains). A 1/1000 s shutter catches each frame at a different point of that pulse, so the
  whole picture brightens and dims frame to frame, or shows rolling bands. The detector works on
  frame differences, so it sees the whole frame as "moving": above 12 % the frame is thrown away
  as camera shake, and below it the bands become false candidates. Auto-exposure's anti-banding
  is switched off along with auto-exposure, and `STATISTICS_SCENE_FLICKER` is never read.
- **N3. Slow shutter or heavy noise.** ISO is capped at 1600; when the scene needs more light, the
  shutter lengthens up to 33 ms. At night that turns the ball into a long streak, which the shape
  filters reject (circularity ≥ 0.45, aspect ≤ 3.2). Below the cap, high gain lifts the noise toward
  the fixed motion floor (`MIN_MOTION_DIFF` 12).
- **N4. Brightness held with only gentle steps.** The brightness loop moves at most ×0.7–×1.4
  every 500 ms. Lights switching on, or the camera turning toward a floodlight, leave the picture
  over- or under-exposed for seconds.

To confirm: film 5–10 deliveries under lights with the Haraan camera, note the admin panel's
`shutter=` line and the frame rate, and add the clips to the bench (a "night" condition in §5).
Likely fixes: frame duration from the bound rate, not a constant; read
`STATISTICS_SCENE_FLICKER` and, under 50 Hz light, either snap the shutter to whole 10 ms
periods or normalise each frame's brightness (per row, for rolling bands) before differencing;
make the noise floor adaptive (measured on still areas) instead of a fixed 12.

#### Night fix, first pass (2026-11-27)

- **N1 fixed** — `ShutterControl.attach(camera, fps)`: the manual frame duration is one frame at the
  bound rate (`frameDurationFor`), and the shutter is never longer than 95 % of it
  (`longestShutterNs`). `ShutterTimingTest`. The admin readout now shows `… · 60 fps`.
- **N2 handled in the tracker** — `vision/BandFlicker.kt`: per readout line, the median ratio to
  the older frame gives a gain profile; it is applied only when it removes at least half the
  pixels that differ (`correct()`), so a bowler near the lens is never "corrected"
  (`RealThrowTest` caught that on the first try). The corrected frame is what the tracker compares,
  learns the empty scene from and keeps as the next reference. The camera's own flicker reading
  (`STATISTICS_SCENE_FLICKER`) is kept and shown in the readout (`· 50 Hz lights`). `BandFlickerTest`.
- **N3 (noise) handled in the tracker** — the motion floor is `max(12, 5 × median difference)`, capped
  at 30, and is used for the threshold, the ghost check and background learning. On daylight frames
  the median difference is 0–2, so the floor stays 12.
- Tracker switch `OpenCvBallTracker.nightHandling` (bench: `BENCH_OLD_NIGHT=1`) for before/after.
- Bench: `BENCH_NIGHT=level=…,flicker=…,noise=…,readout=…` turns the daylight clips into simulated
  floodlight footage (100 Hz rolling bands, lower light, sensor noise; no motion blur).
  Script: `C:/Users/harih/haraan-vision-bench/run-night.sh`.
- Not done: N4 (brightness loop speed), motion blur from long shutters, real night clips.

#### Night fix, second pass (2026-11-28): correct the frame where it comes in

The first pass only fixed the ball tracker's own copy of the frame. A trace of img6053 under
flicker showed the **stumps** never locked during the delivery (first lock at frame 156, ball
released at 45): in a portrait picture the bands are vertical stripes, and the stumps finder looks
for vertical bars. So `FrameDeflicker` (in `BandFlicker.kt`) now cleans each full-resolution frame
(brightness plus the colour plane the stumps finder reads) before anything sees it, in
`DeliveryChain` (bench, saved clips, Track-a-clip) and in the live camera analyser
(`CameraDeviceScreen`, admin row "flicker fixed").

The first frame-level version matched each frame to the previous corrected one, which only froze
the first frame's bands in place (they stopped moving but stayed; checked on a dumped frame). It
now matches each frame to a running average of recent raw frames. At 30, 60 or 120 fps the 100 Hz
pulse lands at a different point on every frame, so that average is flat (`FrameDeflickerTest`).

Results, 12 deliveries, simulated night (`<bench>/night/{old,new,new3}`):

| | daylight | flicker only | flicker + dark + noise |
|---|---|---|---|
| Old tracker, shown (120/60/30 fps) | 6/6/6 | **0/0/0** | **0/0/0** |
| First pass (tracker only) | 6/6/6 | 3/2/2 | 4/3/1 |
| Second pass (frame level) | 6/6/6 | **6/6/5** | **7/7/6** |
| Second pass, ball recall | 84–86 % | 68–69 % | 39–48 % |
| False deliveries shown | 0 | 0 | 1 (60 fps) |

Daylight: both 4K clips are identical to before; the net clips moved by under 1 km/h.

Still wrong: under flicker and night the **speed reads 10–33 % low** (img6056 70–86 km/h against
102.5), against 5–16 % by day; the night board shows one false delivery at 60 fps; recall at night
is about half the daylight figure. The simulation has no motion blur. **None of this has been seen
on a real night clip or a phone yet.**

#### Night speed investigation (2026-11-28)

1. **Far end fixed.** Under flicker, img6056's track stopped 34 ms short of the stumps, a hair
   (0.4 px) wide of their outline; with no arrival pin the fit pitched it 4.6 m up at 70 km/h
   (day: 97.9). `FlightMetrics.arrivingAt` now also carries a ball that is level with the stumps
   and closing in from the side (`StumpsArrivalTest`, built from that real tail). Daylight
   board: identical. Flicker, 120 fps: 70 → 86 km/h.
2. **The rest is not flicker.** The same clips merely 25 % darker, with no flicker at all, give the
   same low speeds (img6056 84.9 / 69.8 km/h). The corrected flicker frame is flat (0.73–0.78
   of daylight across the picture); it is just darker, because the simulation does not raise the
   gain the way a camera would.
3. **The cause is the bowler's-stumps measurement, by day as well.** Darker frames move the
   bowler's middle stump from x = 0.4245 to 0.418. On a single daylight frame the finder already
   reads 0.4171 (comb) where the board's median says 0.4245 (contour). Measured by eye at its
   base, the stump is about 0.421: these stand-mounted stumps lean in the picture, and each
   method measures at a different height. A 3–4 px error at the bowler's stumps moves the
   speed by more than 10 %, and darkness only changes which method wins.
   Holding the stumps finder until the flicker corrector was ready was tried and **reverted**:
   it moved daylight img6056 from 98 to 85 km/h and lost a net delivery, which shows the same
   sensitivity.

**Correction (same day): point 3 was wrong.** A sensitivity scan (`BENCH_NEAR_DX`, which moves
the bowler's stumps before the fit) showed that moving them ±4 px does **not change the speed
at all**. The scans that found the real causes:

- **Batter's-stumps width ×0.985 (`BENCH_FAR_SPAN`) dropped img6056 from 97.9 to 86.4 km/h, and
  img6053 was no longer shown. A cliff, not a slope.** `PitchGround.fromTwoWickets` tried the given
  lens first and fell back to the lens measured from the two stump widths only when that failed.
  On these clips no lens is known, so it was given a guessed 1.4 (the stump widths say ~1.65).
  The guess could not solve them, until the far stumps read 1.5 % narrower (a darker picture),
  when it suddenly could, at a contrived camera height. **Fix:** `CameraIntrinsics.assumed`;
  with both wickets in view, a measured lens beats an assumed one (a lens the camera reported
  still comes first). After the fix, ±3 % width gives ±1.3 % speed, smoothly.
- **Arrival from the side at 30 fps:** the line fitted through the last four points was already
  inside the stumps outline while the ball itself was still outside, so the arrival came out
  "in the past" and was refused. The sideways crossing is now carried from the last real
  point at the fitted speed.
- **Arrival at 120 fps:** four points span only 25 ms there, too short to read a sideways speed
  from. The carry now uses the last 100 ms of flight (at least four points), with a pixel of
  vertical jitter allowed. `StumpsArrivalTest` covers 120 fps, 30 fps, moving away, wide, and inside.
- `BENCH_NEAR_DX`, `BENCH_NEAR_SPAN`, `BENCH_FAR_SPAN` and `BENCH_DROP_TAIL_MS` stay in the bench
  for this kind of sensitivity scan.

**img6056 / img6053 speed, km/h at 120 / 60 / 30 fps** (truth 102.5 / 111; `<bench>/night/new8`):

| | img6056 | img6053 |
|---|---|---|
| Daylight | 97.9 / 97.5 / 95.2 | 97.5 / 96.7 / 93.4 |
| Flicker, before speed fixes | 70.1 / 86.1 / 68.8 | 99.7 / 95.9 / 95.8 |
| Flicker, now | 95.9 / 97.5 / 94.9 | 99.7 / 95.9 / 95.8 |
| 25 % darker, before | 84.9 / – / 69.8 | 99.6 / – / 97.1 |
| 25 % darker, now | 96.6 / 95.9 / 94.7 | 99.6 / 98.9 / 97.1 |
| Flicker + dark + noise, now | 100.0 / 88.4 / 82.7 | 100.6 / 97.2 / 98.7 |

Daylight boards are identical to before all of these changes. **Still open:** with sensor noise
added, the yorker at 60 / 30 fps (88 / 83), and one false delivery shown at 60 fps.

#### Noisy night case (2026-11-29): cause found, fix kept OFF

The cause is darkness, not noise: with the noise removed but the picture 40 % darker, the 30 fps
track still ended at 1667 ms, 270 ms before the stumps. Two separate losses:

1. **The far ball falls below the threshold.** While following a flight the tracker caps its
   threshold at 22 grey levels (set by day). A ball 40 % dimmer makes no blob at all, not even a
   3-pixel one (checked with `BENCH_SMALL`).
2. **The size check throws the ball away after one missed frame.** A dim far ball reappears as a
   blob of 2 units after 8 (ratio 4 > 3.2), so a new track starts and the first four points are lost.

The fix: scale the floor and the following cap with the frame's brightness (reference 130 grey,
never below half), and allow 2 units of rounding in the confirmed track's size check in dark
frames. On the 4K clips it works: yorker at night **88 → 97 km/h at 60 fps, 83 → 94 at 30 fps**,
night recall ~45 % → ~80 %, the night false delivery gone. But on the 464 px WhatsApp net clips it
let compression noise in: net03 137 km/h and net08 130 in the dark, 1–2 net deliveries lost, and
a daylight net01 turned "+8.9°" until the size rule was limited to dark frames.

It is therefore in the code but **off** (`OpenCvBallTracker.darkBoost = false`; bench
`BENCH_DARK_BOOST=1`). With it off, the daylight and night boards are identical to before. Turning
it on, or tuning it, needs real night clips from the Haraan camera under floodlights, labelled
into `truth.txt`. The net clips are not a fair test (noted in October: "don't tune on them").

Secondary: the live per-frame path and the clip path were different code until `DeliveryChain`; the live `CameraMode` composable runs interpreted (exceeds ART's compiler limit), costing CPU; the debug harness `ReplayController` still holds raw stumps.

## 4. Proposed architecture (keeps the existing app; replaces stages, not the product)

```
frames ─► [A] proposals ─► [B] detector ─► [C] tracker ─► [D] flight model ─► [E] metrics/API
          motion diff +       small CNN on      Kalman (gravity-  piecewise ballistic   FlightMetrics,
          colour, full-res    ROI crops,        aware) + ByteTrack in/out legs, bounce  scoreboard,
          corridor crops      ball/no-ball +    two-stage assoc., set, drag, RTS        replay, review
                              confidence        camera-motion     smoother; gaps
                                                compensation      flagged, never filled
```

- **A — Proposals (cheap, existing code reused).** Keep frame differencing but as a *proposal* source, with the camera-motion warp from `CameraMotion` applied first. Add a colour cue per ball type (red: Cr high; white/pink: high luma + low chroma) on the U/V planes the camera already delivers. Always analyse the corridor crop at full sensor resolution once stumps are placed; whole frame stays at low res only to find the release.
- **B — Learned detector (new).** A small single-class detector (YOLO-nano class, 2–3 M params, input = 2-frame stack so it sees motion and appearance) run only on ~96–160 px crops around proposals and the Kalman prediction. Exported to TFLite (GPU/NNAPI delegate) for the phone and ONNX for the JVM bench, so the scoreboard scores the shipped model. Output: box + confidence; the threshold is chosen from the precision/recall curve on held-out clips, never raised to hide misses.
- **C — Tracker.** Replace hand gates with a Kalman filter (state x, y, vx, vy, ay; process noise from frame gap) and ByteTrack-style association: high-confidence detections first, then low-confidence ones only against existing tracks — which is exactly how a fading far ball should be kept. Track identity persists through gaps up to a time limit; predicted positions during gaps are marked `predicted` and never written as observations.
- **D — Flight model.** Keep `QuadSpeed`/`BallDrag`/`FlightTrim`; feed them observation-only points with per-point confidence. Bounce = the segment break of a piecewise fit chosen by likelihood ratio, plus (side-on cameras) the sign change of vertical velocity; report bounce confidence and refuse below it. Multiple bounces (yorker into the pads, beamer bounce-free) by allowing 0–2 breaks with BIC. RTS smoothing for the drawn path only.
- **E — Integration.** `FlightMetrics` gains `confidence`, `observedPoints`, `predictedPoints`, `bounceConfidence`, `modelVersion`. Server keeps the existing payload and adds these as optional fields, so current scoreboards keep working. A reviewer can correct release/bounce/stumps frames in `/control` (follows the "admin controls everything" rule) and the correction is stored next to the auto result, never over it — corrections also become new training labels.
- **Calibration.** Per-camera profiles: phone (Camera2 intrinsics + guided stump setup, as now) and **fixed venue cameras** (one-time pitch-corner calibration stored per court in `/control`, which removes cause 9 at partner venues).

## 5. Validation pipeline (built before any detector work)

Metrics, per clip and per condition (fps, ball colour, light, camera position):
detection precision / recall at 1.5 px and 3 px · false detections per delivery · missed-frame runs · track success (delivery found and identity kept release→stumps) · ID switches · trajectory RMSE (px, and metres where the pitch is calibrated) · bounce frame error and bounce position error · speed vs geometry-free timing (and radar where available) · processing ms/frame on the Motorola.

Dataset target for a first honest number: **≥40 deliveries, ≥4,000 labelled frames**, split by venue so the test set is never seen in training: red leather day, white leather, pink/floodlit, tennis/tape; 30 and 60 fps; behind-the-arm and side-on; at least 5 with a speed gun or radar app alongside. The existing `propose_labels.py` + contact sheets make labelling ~10 minutes per delivery.

## 6. Debug dashboard

The bench will write one JSON per clip (per frame: proposals, detections + confidence, track id, Kalman prediction, observed/predicted flag, bounce, ms/frame). A single HTML page plays the clip frames with the overlay, a timeline of misses, and the metrics table. The on-phone admin panel (`VisionDiagnosticsActivity`, NetReplayActivity) keeps showing live FPS and lock state.

## 7. Incremental order

1. Re-convert bench raws to a durable folder (not a scratchpad); add the missing metrics + JSON output; record today's baseline. **← no accuracy claim before this exists.**
2. Collect and label the dataset in §5 (needs filming at real nets/grounds).
3. Camera-motion compensation + colour proposals + full-res corridor (no ML; measurable on the bench alone).
4. Kalman + ByteTrack association behind a flag; compare old vs new on the same board.
5. Train/export the crop detector; add as stage B behind a flag; compare.
6. Bounce segmentation + confidence; review/correct flow in `/control`; API fields.
7. Performance pass on the Motorola (ms/frame, thermal); ship old/new side by side until the board says new wins in every condition.

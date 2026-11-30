# Tracking scoreboard bench

`TrackingScoreboardTest` runs the shipped per-frame chain (`DeliveryChain`) over real clips
and scores it against hand-checked truth in `app/src/test/resources/vision-bench/truth.txt`.
The same chain backs live match tracking, bowling sessions and Track-a-clip, so this board
scores all three.

**Durable bench folder: `C:/Users/harih/haraan-vision-bench`** — `sources/` holds the original
videos, `raw/` the converted clips. Never keep raws in a session scratchpad: they were lost that
way once (2026-11) and had to be rebuilt.

1. Convert each clip named in `truth.txt` into one folder:
   `python to_bench_raw.py IMG_6056.MOV <bench>/img6056.raw`
   For a long session with several windows, convert only the windows (the .idx keeps the
   video's own frame numbers, which is all the board reads):
   `python to_bench_raw.py net.mp4 <bench>/net120.raw --ranges 1300-1499,2150-2349`
2. Run (Gradle caches results, so `--rerun`):
   `VISION_BENCH_DIR=<bench> ./gradlew :app:testDebugUnitTest --tests "*TrackingScoreboardTest" --rerun`
   Optional: `BENCH_ONLY=img6056,net02` and `BENCH_LOG=1` (the chain's reasoning per call,
   including why a fit was refused); add `BENCH_TRACK=1` for every sighting of each call.
   `BENCH_RATES=120,60,30` for a quick look (skips cold-start and batter sections),
   `BENCH_NOLIVE=1` to skip the live-screen rows.
3. Read `app/build/reports/vision-bench/scoreboard.md`. Besides the delivery table it has
   **Detector vs tracker**: detector recall (any candidate on the ball before tracking), false
   candidates per in-flight frame, track recall / precision, longest run of missed labelled
   frames, median / p90 error, tracks per delivery (1 = identity held) and ball-tracker ms per
   frame (JVM on this PC, not the phone).
4. Debug viewer:
   `python make_viewer.py app/build/reports/vision-bench/frames.json <bench>/raw <bench>/viewer`
   then serve the bench folder (`vision-bench-viewer` in `.claude/launch.json`, port 8765) and
   open `http://localhost:8765/viewer/viewer.html`. Per frame: truth, detector candidates,
   live tracker head, delivery track and trajectory, bounce (truth vs fit), false calls, and a
   timeline coloured tracked / detector-only / missed. Space plays, arrow keys step.

Adding truth for a new clip:
- `contact_sheet.py` — numbered, gridded crops of a frame range, to find release / bounce /
  at-the-stumps frames by eye.
- `propose_labels.py` — proposes ball centres by background-and-motion difference (not the
  app's tracker) and draws them circled on a sheet. Check every tile; re-seed or shrink the
  search (`R0=22`) where a circle is off the ball. Only verified positions go in `truth.txt`.

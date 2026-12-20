# Haraan — "How to" YouTube series

Five episodes, shot on a phone, in the **host-beside-phone** format: you are on the
left of the frame talking to camera, the live phone screen sits on the right, and you
point at it as you go.

This replaces the old upload (`youtu.be/ifY4TVUls6s`, 2:32, voice-over over a screen
recording). Every step, label and button below was read off the **current** code on
2026-12-09 — app version 1.0.101 (102) — so what you say matches what the viewer sees.
Unpublish or re-title the old one once Ep. 03 is up; they cover the same ground.

| Ep | Topic | Script | Length |
|----|-------|--------|--------|
| 01 | Get to the ActionBoard | [ep01-actionboard.md](ep01-actionboard.md) | 1:40 |
| 02 | Create your player profile | [ep02-player-profile.md](ep02-player-profile.md) | 2:30 |
| 03 | Create a gully cricket match | [ep03-create-match.md](ep03-create-match.md) | 3:10 |
| 04 | Score a match — every situation | [ep04-scoring.md](ep04-scoring.md) | 4:30 |
| 05 | Live ball tracking — set it up | [ep05-ball-tracking.md](ep05-ball-tracking.md) | 4:00 |

Thumbnails: `thumbs/build.py` → `thumbs/out/ep0N-*.png`, 1280×720.

### Thumbnail captures
`thumbs/src/` holds the screens the thumbnails use, captured **9 Dec 2026** on the
Motorola edge 70 pro (build 1.0.100, which already has every 8 Dec change):

| File | Shows |
|------|-------|
| `actionboard.png` | ActionBoard, **Finished** tab — nothing was live at the time |
| `profile.png` | The current profile header (account **AGENT CAT**, with its Haraan avatar) |
| `scorer.png` | The scorer mid-over: `1 · 4 · wd2`, Extra + run box, keypad up (a private test match) |

Ep. 05 still uses `android-app/store/play-posters/screens/keep-balltrack.png` (12-04): it
is the 3D replay screen, and nothing on that screen has changed since.

To re-shoot one (for example once there are live matches, or from your own profile):

```powershell
cd marketing\youtube-guides\thumbs
.\capture.ps1 profile
python build.py
```

---

## 1. The frame

1920×1080, 16:9.

```
┌──────────────────────────────────────────────┬───────────────┐
│                                              │  ┌─────────┐  │
│   HOST — medium shot, waist up, looking at    │  │         │  │
│   camera, body angled ~15° toward the phone   │  │  PHONE  │  │
│                                              │  │ SCREEN  │  │
│   lower third: HARAAN · EP 01                 │  │  9:19.5 │  │
│                                              │  └─────────┘  │
└──────────────────────────────────────────────┴───────────────┘
      left 0–1180px (62%)                          1180–1920
```

- The phone panel is **not a filmed phone** — it is the Android screen recording,
  dropped into a flat device frame. A filmed screen moirés and goes unreadable on a
  phone-sized viewer. Film your hand/finger separately only if you want a pointing
  shot; otherwise let the tap highlights do it.
- Phone panel: width ~600px, centred in the right column, 24px corner radius, a soft
  drop shadow, sitting on the background — **no glossy reflections, no glow, no 3D tilt**.
- Background behind the host: a real wall, a turf net, or the ground. Not a gradient,
  not a blurred stock photo.
- When a step needs detail (the WD+1 combo, the pairing QR), **push the phone panel to
  full-frame for 3–6 seconds** and come back. That is the only zoom move in the series.

### Lower third
Plus Jakarta Sans. One line, bottom-left, safe margin 60px:
`HARAAN` (bold) · `EP 01 — ACTIONBOARD` (medium, 0.2em tracking, 70% white).
In the app's blue `#2563EB`. Up for the first 6 seconds, then gone.

### Step chips
Each step gets a chip, top-right of the **left** column (never over the phone):
`STEP 2 / 6 — PICK THE GROUND`. Hold for the whole step. White text on a
`#05070D` 80% pill, 1px white 18% border.

---

## 2. Shooting kit (all phone)

| Thing | Setting |
|-------|---------|
| Host camera | Second phone, **rear** camera, 1080p 60fps, locked AE/AF (tap-and-hold), horizontal |
| Distance | ~1.5 m, lens at chest height, host framed waist-up on the LEFT third |
| Light | Face a window, or shoot outdoors in the hour after sunrise / before sunset. Never a ceiling light directly overhead |
| Audio | Wired earphone mic clipped at the collar, or a ₹600 lav. **Never** the phone's own mic at 1.5 m |
| Phone screen | The app phone, Android built-in screen recorder, 1080p, 60fps, **internal audio off**, mic off |
| Taps visible | Settings → Developer options → **Show taps** ON for the whole shoot, OFF after |
| Phone prep | Do Not Disturb ON, battery > 60%, brightness ~80% fixed (auto-brightness OFF), notifications cleared |
| Tripod | Any ₹400 phone tripod. Hand-held reads as amateur the moment the text is on screen |

### Before you hit record on the app phone
- Film on the **Play Store build**. A debug build shows Google's grey **"Test Ad"**
  banners (seen on the 9 Dec walk-through) — on camera that reads as unfinished.
- Opening the ActionBoard on a free account shows the **Hero offer** every time (the
  frequency is the offer's setting in /control), sometimes followed by a full-screen ad.
  Film on a **Hero or Pro** account for a clean run, or turn the offer's frequency down in
  /control for the shoot.
- Sign in as a **real test account** with a filled profile, not a blank one.
- Make sure there are live matches near you on the ActionBoard, otherwise the board
  looks empty. If there aren't, start a match on a second account first.
- Location permission granted — every "near me" list depends on it.

---

## 3. Edit recipe (CapCut, on the phone)

1. New project, 16:9, 1080p 60fps.
2. Track 1: host video, scaled so you occupy the left 62%. Crop out dead space on the right.
3. Track 2: screen recording, scaled to ~600px wide, placed in the right column.
   `Overlay → Mask → Rounded rectangle` if the recorder captured the whole screen.
4. Cut every pause out of the host track. Target: no silence longer than 0.4s.
5. The screen recording runs at its own pace — **speed it up to match your sentence**,
   don't slow your sentence to match it. 1.5×–2× on anything typed.
6. Captions: CapCut auto-captions, then fix the proper nouns (Haraan, ActionBoard,
   Pulse, Kadapa). Bottom-centre, over the host side only.
7. Music: one bed, instrumental, −26 dB under the voice. Drop it entirely while you
   are reading numbers off the screen.
8. Export 1080p 60fps, "Higher" bitrate.

---

## 4. Series-wide script rules

- **Open on the result, not on yourself.** First 3 seconds are the finished thing —
  the live scorebug, the 3D replay, the ranked profile — then cut to you.
- No "hi guys, welcome back to my channel". Say what this video does, then do it.
- Say real names and real places: "Kadapa", "Vontimitta", "6-over tennis ball".
  Generic demo data is the single fastest way to look fake.
- Never say a feature exists that isn't shipped. If something is members-only or needs
  a booked slot, say so in the same breath.
- End every episode with the next episode's title, said out loud, and an end card.

---

## 5. Upload checklist

- [ ] Title under 60 characters, the verb first ("Score a cricket match …")
- [ ] Thumbnail from `thumbs/out/`
- [ ] Description: one-line summary, then the chapters, then the Play Store link
      `https://play.google.com/store/apps/details?id=com.haraan.app`, then the site
      `https://haraan.app`
- [ ] Chapters pasted as `0:00 Title` lines (needs a `0:00` first line to work)
- [ ] Tags: `haraan, gully cricket, cricket scoring app, ball tracking, cricket app india, local cricket, kadapa cricket, andhra cricket, live cricket score app`
- [ ] Playlist: **Haraan — How to**
- [ ] End screen: next episode + Subscribe
- [ ] Pinned comment: the one question people will ask about that episode
- [ ] A 45-second vertical cut as a Short, same day, linking to the long video

# YouTube Live for matches — build plan

Decided 2026-11-30: **Option A** — every user streams to **their own YouTube channel**.
Video never touches the Haraan server; the server only creates/ends broadcasts and sends score data.

**Default:** "Stream from this phone" (one tap). **Optional:** "Stream with OBS" (advanced).

---

## What already exists (reuse, don't rebuild)

| Piece | Where | Use for |
|---|---|---|
| Google sign-in (Credential Manager, Cloud project `767913061038`) | `data/GoogleSignInHelper`, `GoogleIdTokenVerifier` | Same Google project; add the YouTube permission on top |
| Live commentary over LiveKit | `commentary/*`, `App\Services\MatchCommentary` | Camera phone subscribes and mixes voice into the stream |
| Live scoring + `LiveMatch` | `LiveMatch` model, scorer screens | Source of scorebug + animation events |
| Reverb/Pusher realtime client | `RealtimeClient`, `public/js/realtime.js` | Push ball events to camera phone + OBS overlay |
| Lottie | `libs.lottie.compose` already in app | FOUR / SIX / WICKET animations |
| Camera (CameraX) | `camera/CameraDeviceScreen.kt` (ball tracking) | **Not reused in phase 1** — streaming gets its own screen (see risks) |

---

## Phase 0 — Google Cloud setup (user, ~1 hour + 1–4 weeks Google review)

Start this **first**, because Google's review runs in the background while we build.

1. Cloud project `767913061038` → enable **YouTube Data API v3**.
2. OAuth consent screen → add scope `https://www.googleapis.com/auth/youtube.force-ssl` (sensitive → needs verification).
3. Submit for verification: privacy policy URL, a demo video of the "Connect YouTube → Go Live" flow, why we need the scope.
4. Until approved: up to 100 test users can use it (add their Gmail as test users).

Cost: ₹0.

## Phase 1 — Connect YouTube + go live from the phone (~1.5 weeks)

**Backend (Laravel)**
- Table `youtube_connections` (user_id, channel_id, channel_title, encrypted refresh_token, live_enabled, connected_at).
- Table `match_streams` (live_match_id, user_id, source `phone|obs`, youtube broadcast_id, stream_id, video_id, status `created|live|ended|failed`, started_at, ended_at).
- `POST /api/youtube/connect {auth_code}` → exchange code with web client secret → store refresh token → fetch channel → check live is enabled.
- `POST /api/matches/{id}/stream` → creates broadcast (title = match name, thumbnail = match poster, latency = ultra-low, privacy = public/unlisted) + stream + bind → returns RTMP URL + key.
- `POST /api/matches/{id}/stream/end` → transition to complete. Also ended automatically by `MatchCompletion`.
- Match detail API + web return `stream { video_id, status }`.
- Quota guard: count units per day; refuse new broadcasts politely near 10,000.

**Android**
- "Connect YouTube" using `Identity.getAuthorizationClient()` with the YouTube scope → server auth code → backend.
- Friendly states: not connected / channel not live-enabled ("YouTube needs 24 hours to turn on live for new channels") / ready.
- **Go Live** button on the match (scorer or a paired camera phone) → sheet: 📱 This phone / 🖥 OBS.
- New `stream/LiveStreamActivity` using **RootEncoder** (Apache-2.0): camera → RTMP to YouTube; 720p30 default, adaptive bitrate on weak networks; foreground service (camera + mic); keep screen on; battery/heat warning.
- Viewer: match detail shows the YouTube player (android-youtube-player, IFrame-based) when `stream.status = live`.

**Web**
- Match page embeds the YouTube player above the scorecard when live.

## Phase 2 — Scorebug in the video (~1 week)

- Add a per-match realtime event `match.{id}` → `ball.added { score, overs, batters, bowler, event }` (small payload). Fallback: poll every 3 s if the socket drops.
- Camera phone draws the scorebug into the video using a RootEncoder image overlay (redrawn only when the score changes).
- Scorebug style follows the app's current match scorebug (one design, not a new invented look).

## Phase 3 — Animations (~4–5 days)

- Lottie animations for FOUR, SIX, WICKET, FIFTY, HUNDRED, HAT-TRICK, MATCH WON → rendered on the phone into the overlay for 2–3 s on the matching ball event.
- Other sports: GOAL, POINT, SET WON (reuse the multi-sport event types).

## Phase 4 — Commentary into the stream (~3–4 days)

- Commentator = camera phone → phone mic goes straight into the stream.
- Commentator = scorer on another phone → camera phone joins the LiveKit room as the **only listener** and mixes the voice in.
- Ducking: ground sound drops to ~30% while the commentator speaks.
- In the app: when the match has a live YouTube stream, hide the commentary speaker icon (voice is already in the video). Without a stream, the speaker works as today.
- Still Hero-only for the commentator; listening stays free.

## Phase 5 — OBS option (~1 week)

- Overlay pages (transparent background, live via Reverb, CSS animations):
  `/overlay/{match}/scorebug`, `/scorecard`, `/batters`, `/sponsor`.
  Each protected by a per-match secret token in the URL.
- Overlay page also plays the LiveKit commentary (OBS captures browser-source audio).
- App "Stream with OBS" screen: RTMP URL + key + overlay links, each with Copy.
- Server detects the stream going live (`liveBroadcasts.list` poll every 30 s while waiting) and attaches it to the match.

## Phase 6 — `/control` settings (~3 days, built alongside each phase)

- Master switch for YouTube Live; phone streaming on/off; OBS on/off (or only for chosen users/tournaments).
- Default quality (480p / 720p / 1080p) and max bitrate.
- Overlay theme: logo, colours, sponsor slots and images, which animations are on.
- Commentary volume, ground volume, ducking strength.
- Live streams page: every live stream with "End stream" and viewer reports.
- Daily YouTube API quota usage.

---

## Total

About **5–6 weeks** of build. Fees: **₹0** (YouTube, API, RootEncoder, Lottie all free).

## Risks and decisions to watch

- **Ball tracking and live streaming are separate features (decided).** Streaming has its own screen and never shares the camera with the ball-tracking camera.
- **New channels need 24 h** after YouTube live is enabled — users must do this once before their first match.
- **Google review** can ask for changes; start Phase 0 now.
- **APK size** is already ~313 MB; RootEncoder adds only a few MB.
- **Kids / private matches:** private matches should default to **unlisted** YouTube videos.
- **Home server upload:** unaffected — no video passes through it.

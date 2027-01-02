# Progress report (target: stable release 1 January 2027)

## 2 January 2027, languages, admin studio, new logo (v0.4.0-test.15)

**Stable release readiness: not ready.** Physical-phone verification of this build: **pending**.

- Owner's logo is the app icon; new opening animation around it (filmed on the emulator).
- 24 languages in Settings; English, Hinglish and Hindi cover the whole app, the others the main texts.
- Processor shown by its sales name (not checked on a Snapdragon device). No recording time limit on
  Android 11+; no heat warning of the app's own.
- PSR Admin is the app itself with a movable floating button: tap-to-edit, Undo, Redo, Save, Publish,
  themes, name/logo, AI and manual coding.
- Update popup and release notes no longer mention the admin app (its APK is still a public release asset).
- Release run passed: 44 checks on Android 14 and 16 emulators, no known failure in that run. The pull
  request run had a 0.1 s audio gap (C); the sync problem is intermittent and still open.
- Found and fixed by testing: floating button at the screen edge (back gesture), a saved note covering
  the admin Back button, a square edge around the logo in the animation.
- Not tested: a physical phone; publishing and name/logo change with the owner's token; AI with a real key.

## 31 December 2026, long recordings (v0.4.0-test.14)

**Stable release readiness: not ready.** Physical-phone verification of this build: **pending**.

- Owner's phone test of the previous build: no game lag at high quality, but recording stopped by
  itself at 20 minutes. Matching cause: the 3.8 GB file cap (about 21 minutes at 24 Mbps).
- Cap removed on Android 11 and later; only free storage ends a recording. Android 10 keeps the cap.
- Android 16 emulator: a 5.4 GB file (89 minutes of made-up frames) was written, read back frame by
  frame and moved to the Gallery. Hours of real recording are not tested.
- Known failure in the release run: audio and video out of sync for part of a recording (portrait1080, B).
- One release run published nothing: the first video frame came 1.3 s late in one session.

## 31 December 2026, admin name/logo, AI helper, Undo/Redo (v0.4.0-test.13)

**Stable release readiness: not ready.** Physical-phone verification of this build: **pending**.

- PSR Admin: Undo, Redo, Save; app name and launcher logo (applied by a new build); AI Helper using the
  owner's free Gemini key (proposal, owner approval, tests on a branch, then release).
- Release run passed, including install over test.12. The pull request run of the same code recorded
  audio/video sync failures (sessions B, C) and a 0.1 s gap (D), so the problem is intermittent.
- Not tested: the AI helper with a real key; name/logo change and publishing with a real token.
- Owner report: test.12 admin APK gave "package appears to be invalid" on his phone. The published APK
  checks out (checksum, signature, version code). Cause not found.

## 29 December 2026, release polish and admin dashboard (v0.4.0-test.12)

**Stable release readiness: not ready.** Physical-phone verification of this build: **pending**.

- Name screen is the first thing shown; testing links and the experimental switch removed from the app.
- Update popup with "Update now" / "Update later"; Settings > New version; "what is new" popup.
- Remote settings (`remote/config.json`): themes, header and card text, banner, links, message, what's new.
- PSR Admin: dashboard, tap-to-edit preview, Theme Studio with test preview, links, message, releases.
- Full emulator suite and Android 16 checks passed, including install over test.11. Known failure:
  audio and video out of sync for part of a recording (sessions A and B).
- Not tested: publishing from the admin with a real token; a physical phone.
- Two release runs published nothing: a lost Back press in the admin test, then a secret-scan false
  positive (public kernel certificate ID in the emulator log; narrow allowlist in `.gitleaks.toml`).
- Blocks a stable release: no permanent signing key, phone verification, the sync failure.

## 28 December 2026, theme, name, update popup (v0.4.0-test.11)

**Stable release readiness: not ready.** Physical-phone verification of this build: **pending**.

- Soft Black & White default theme from the owner's reference video; sun/moon circular reveal.
- Name on first start (skippable), shown on Home. No account or Google sign-in.
- Update popup on opening; reopens after an in-app update (from test.11 onwards).
- Admin app no longer blocks screenshots and screen recording.
- Full suite and the Android 16 checks passed. Known failure: audio and video out of sync for part of
  a recording (session B). An earlier release run published nothing because the test screen was not
  in portrait before an Auto-shape check; the test setup was corrected.

## 27 December 2026, floating button fixes (v0.4.0-test.10)

**Stable release readiness: not ready.** Physical-phone verification of this build: **pending**.

- Owner's report on test.9: Screenshot unusable without recording; Home and Settings in the floating
  menu do nothing; Record sometimes does nothing; selected brush colour not visible.
- Screenshot now works without recording (one-time Android permission, short foreground service).
  Colour button shows the selected colour. A stale permission screen can no longer swallow Record.
- Home/Settings could **not** be reproduced: test.9 passes on an Android 16 emulator too. Likely the
  phone's own block on opening screens from the background (not confirmed). The app now says what to
  allow when no screen appears, and the Record tab links to App info.
- New CI check of the floating button on Android 16. Full suite passed.
- Admin app: not extended yet; scope to be agreed (launcher name/icon need a new APK; an offline
  phone model that rewrites and builds the app is not feasible).

## 27 December 2026, panels, tools sheet, themes (v0.4.0-test.9)

**Stable release readiness: not ready.** Physical-phone verification of this build: **pending**.

- Brush panel and colour box drag from anywhere and stay where dropped.
- "Tools" in the floating button opens a sheet over the screen (Screenshot, Brush, Videos, Device and
  recording settings). Screenshot works only while recording.
- Videos: "Unsave" moves an app-saved video back to the Gallery; nothing is deleted.
- Mode is System, Dark or Light. Dark is one plain look; themes apply in light mode only. Removed Sunset
  Ember, Royal Gold, Neon Hex, Neon Edge, Soft Cloud, Soft Night; added Soft Neon.
- Floating button is about 65-70% transparent while recording. Home cleaned up; phone drawn in 3D.
- Recorder encoding and audio code unchanged.
- Checks added to CI: gitleaks over the whole history (no leaks found) and a jscpd duplicate report
  (9 small clones, 0.95% of Kotlin lines, left as they are). knip, madge, vite-bundle-visualizer,
  react-scan, lighthouse and autocannon are JavaScript/web tools and do not apply to this Android app.
- Release run 52065529223 passed. Known failure in it: portrait720, audio and video out of sync for part
  of the recording (two of 14 sync marks off).

## 27 December 2026, floating button and brush (v0.4.0-test.8)

**Stable release readiness: not ready.** Physical-phone verification: **pending**.

- Built from the owner's three reference videos: round floating button with radial menus (before and
  while recording), rest at the edge, drag to close; brush panel (pen, fading pen, rectangle, circle,
  arrow, mosaic, colour and thickness, eraser, undo, screenshot).
- The button is now visible while recording by default, so it appears in full-screen videos. The owner
  can switch on "Hide button while recording".
- Recorder encoding and audio unchanged; the only addition is a one-frame grab for brush screenshots.


## 26 December 2026, updates, admin app, sharp gaming (v0.4.0-test.7)

**Stable release readiness: not ready.** Physical-phone verification of this build: **pending**.

- test.6 (built with Antigravity): floating button, library search/filter/sort.
- In-app updates from GitHub releases (checksum, package, signing certificate and version checks; Android
  asks the user). Separate PSR Admin app (notes, rollout, withdraw, stable/experimental, start a build).
- Sharp gaming (square) shape and a per-phone recommendation. The emulator encoder stops near 1440x1440;
  a phone may go higher (not yet checked).
- Floating button: vector icons; hidden while recording, so not in the video (optional faint mode, which
  is in full-screen videos). Fixed: recording from it could bring the app in front of the game.
- Soft themes, light/dark/follow phone, turning phone on Home, device name and advertised RAM.
- Full emulator suite passed on the branch (run 51966160879). Known failure: one 0.3 s audio gap in
  rotation session D.
- Open: permanent signing key (updates currently depend on the cached test key; the publish step refuses a
  different key), long recordings, crash reports, accounts and cloud backup.
- Admin token: fine-grained, this repository only, Contents and Actions read/write; typed by the owner,
  encrypted with Android Keystore, never in an APK.


## 26 December 2026, v0.4.0-test.5

**Latest experimental pre-release:**
[v0.4.0-test.5](https://github.com/killeryt723/PRO-SCREEN-RECORDER/releases/tag/v0.4.0-test.5).
**Stable release readiness: not ready.**

- test.4: opening animation, four neon themes, elastic scrolling, transitions.
- test.5: Auto shape waits for the screen to turn landscape (fix for a game recorded as a thin strip).
  Run 51912716748 passed, including a rotation 15 s after Start and the video library checks.
- Known failures in that run: short 0.2 s audio gaps (portrait720, session D); audio and video out of
  step for part of the recording (rotation sessions B and C).
- A rotation during a recording is still letterboxed. Physical-phone verification: **pending**.
- Development is moving to Antigravity (owner's decision).

## 26 December 2026, v0.4.0-test.3

**Latest experimental pre-release:**
[v0.4.0-test.3](https://github.com/killeryt723/PRO-SCREEN-RECORDER/releases/tag/v0.4.0-test.3).
**Stable release readiness: not ready.**

- Videos library: rename, play, share, Save in App (green when saved), confirmed delete.
- One recording is one file: Gallery after recording; "Save in App" moves it to app-private storage
  (copy, SHA-256 verify, delete source); it can be moved back. Uninstalling deletes app-saved videos.
- Run 51878187400: passed. Emulator checks cover install over the previous build, save, move back,
  rename, cancelled and confirmed delete. **Play and Share are not automatically tested.**
  Known failure: rotation session C, one 0.1 s audio gap.
- Physical-phone verification of the Auto shape and the library: **pending**.
- Next: motion design and themes (reference files not received), then admin app, updates, backend.

## 26 December 2026, v0.4.0-test.2

**Latest experimental pre-release:**
[v0.4.0-test.2](https://github.com/killeryt723/PRO-SCREEN-RECORDER/releases/tag/v0.4.0-test.2).
**Stable release readiness: not ready.**

- Repository made public by the owner; CI runs again. Audit: `docs/SECURITY_AUDIT.md`
  (no secrets found in history, run logs or released APKs; some settings could not be read).
- Portrait report: reproduced on the emulator as a landscape screen recorded with the Portrait shape.
  Not confirmed against the owner's video (not received). Fix: Auto shape with a 5 second countdown.
- Run 51848396670: passed, including Auto portrait and landscape, forced Portrait at 720p and 1080p,
  and install over the previous build. Known failure: rotation session A, one 0.1 s audio gap.
- Physical-phone verification of the fix: **pending**.
- Next: Videos library (rename, play, share, Save in App, delete).

## 26 December 2026, later

**Real phone (owner's test of v0.4.0-test.1):** landscape, audio, one file across rotations and the
stop cutoff work. **Portrait recording shows the screen tiny inside black: open, top priority.**

**Blocker:** GitHub did not start CI run 51843265923: "recent account payments have failed or your
spending limit needs to be increased". No build, test or release is possible until this is fixed.

The Portrait video shape was never tested on the emulator before. A test for it is committed but
**has not run**. No app code has changed since v0.4.0-test.1.

**Not received:** 47794.mp4, 47795.mp4, the two prototype ZIP files and the Videos screen reference.

## 26 December 2026

**Latest experimental pre-release:**
[v0.4.0-test.1](https://github.com/killeryt723/PRO-SCREEN-RECORDER/releases/tag/v0.4.0-test.1)
(APK about 24 MB). **Stable release readiness: not ready.**

### Emulator results for that build (automated, not a physical phone)

| Test | Result |
|---|---|
| Installs over 0.3.0-test.17 | pass |
| One file, correct shape, matching track lengths (sessions A-E, up to 2.5 min) | pass |
| 40 s without rotation: gaps and sync | pass |
| No-audio, microphone, system+mic: file saved and decodes | pass (sound content not checked) |
| Auto stop and save at a size limit (tested with a tiny limit) | pass |
| Rotation: A | pass |
| Rotation: B, D | short silent gaps (0.2 s, 0.4 s) |
| Rotation: C (with pause) | **fail**: 1.0 s of gaps; audio about 0.5 s behind for much of the second half |

The release notes understate C: the offset can last for the rest of a recording, not only a while.

### Development layers
Partly done: UI/themes, project setup, device information, screen recording, audio recording,
library, player, build and test release. Not started or missing: gaming performance tuning,
floating controls, rename/sort, recovery, update checker, permanent signing, backend (post-launch).

### Long recordings
Longest run: 2.5 minutes. 30 min to 3 h: **not tested**. A recording is capped at 3.8 GB
(about 60 min of fast-moving video at 8 Mbps), so the 3-hour target is not met.

### Next
1. Stop inserting silence for delays that are not real losses (cause of the C failure).
2. Verify files beyond 4 GB, or move to a writer that supports them and survives an app kill.
3. Thermal and storage monitoring during long recordings.

### Waiting on the owner
Real-phone test (2 minutes with 4-5 rotations, then 30 minutes), and later the permanent signing
key.

## Cloud plan: limits found (Supabase free plan, checked 25 December 2026)

- 1 GB file storage, **50 MB per file**, 5 GB egress, 500 MB database.
- Projects pause after a week of inactivity.
- The built-in email sender only reaches the project's own team, at 2 per hour:
  email OTP for the public needs a separate SMTP provider.
- A two-minute 1080p recording at 8 Mbps is about 120 MB, so free-plan video backup is not
  practical for most recordings.

Proposal for 1 January: ship the recorder offline, with no account. Add accounts and cloud
backup afterwards as clearly labelled future features.

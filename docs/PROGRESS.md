# Progress report (target: stable release 1 January 2027)

## 25 December 2026

**Release readiness: not ready for stable.** Latest published build is 0.3.0-test.17, which
splits a recording on rotation. The newer code is on `main` and is **not published**.

### Latest emulator run (Android 14, test tone, full screen)

| Session | One file and shape | Silent gaps | Sync (typical offset) | Result |
|---|---|---|---|---|
| E, 40 s, no rotation | yes | none | -90 ms, steady | pass |
| A, P-L-P | yes | 1 | -10 ms, 2 of 13 markers stray | fail |
| B, L-P-L | yes | 4 | +11 ms, drift -189 ms | fail |
| C, many rotations and pause | yes | 2 | +81 ms, 10 of 27 stray | fail |
| D, 2.5 min | yes | 4 | -28 ms, 10 of 67 stray | fail |

"Stray" means a marker more than 200 ms from that recording's typical offset.

**Test change, stated openly:** the sync check now allows one marker in ten to stray and checks
drift from start to end, instead of failing on any single outlier. Gap checks are unchanged.

### Fixed today

- Audio drifting late after rotation (silence was added for sound that was only delayed)
- Recording aborted when Android briefly refused the audio input (now retries)
- Stopping could hang or crash if the input delivered nothing (reads no longer block)
- A missing first few seconds of video (surface is re-attached if no frame arrives)

### Open

- Brief silent gaps and unsteady sync around rotation. Likely cause: Android gives playback
  capture a buffer of about 64 ms; the emulator stalls up to 470 ms while rotating. Not yet
  checked on a real phone.

### Waiting on the owner

1. Approval to publish an experimental pre-release even though rotation audio checks fail.
2. A real-phone test: record 2 minutes with 4-5 rotations while sound plays.
3. Permanent signing key: add it to the repository secrets before the stable release.
4. Accounts and cloud: decide whether they can follow after 1 January (see below). If not,
   a Supabase project and an SMTP provider are needed.

**Pending real-device tests:** rotation, two-minute session, microphone, single app, a game,
low storage, incoming call, screen lock, install and update.

## Cloud plan: limits found (Supabase free plan, checked 25 December 2026)

- 1 GB file storage, **50 MB per file**, 5 GB egress, 500 MB database.
- Projects pause after a week of inactivity.
- The built-in email sender only reaches the project's own team, at 2 per hour:
  email OTP for the public needs a separate SMTP provider.
- A two-minute 1080p recording at 8 Mbps is about 120 MB, so free-plan video backup is not
  practical for most recordings.

Proposal for 1 January: ship the recorder offline, with no account. Add accounts and cloud
backup afterwards as clearly labelled future features.

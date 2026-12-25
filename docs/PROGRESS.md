# Progress report (target: stable release 1 January 2027)

## 25 December 2026

**Release readiness: not ready.** Latest published build is 0.3.0-test.17, which splits a
recording on rotation.

| Area | State |
|---|---|
| One video per session across rotations | Works on emulator; not published |
| System audio without rotation | Clean on emulator (40 s control run) |
| System audio around rotation | Failing: brief gaps; drift fix in test |
| Microphone, single app capture, real phone | Not tested |
| Permanent signing key | Not created (needs owner) |
| Accounts and cloud | Not started (needs owner decisions, see below) |

**Fixed:** per-rotation files, audio pipeline dropping chunks, late first video frame,
runaway silence padding.

**Cause found:** Android builds the playback capture buffer from its own minimum and ignores the
size the app asks for (about 64 ms on the emulator), so a longer stall can lose sound.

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

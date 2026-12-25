# Progress report (target: stable release 1 January 2027)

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

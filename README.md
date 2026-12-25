# Pro Screen Recorder

Offline-first Android screen recorder (Kotlin, Jetpack Compose). Android 10+.

## Build

Every push to `main` runs tests, lint and an emulator recording test. To publish a test
APK under **Releases** as a pre-release, open **Actions > Android build > Run workflow**.
It publishes only if all checks pass. Screenshots from that
run are in the `ci-shots` branch.

## In this version (0.4.0)

- Start, pause, resume, stop; notification controls
- H.264 through MediaCodec; 720p to 1440p, 30/60 FPS, limited by the encoder
- System audio, microphone, both, or none; AAC 48 kHz
- App-private library plus separate Gallery export; play, share, delete
- Eight theme presets with preview
- Home with detected device specs; Videos, Record, Tools and Settings tabs
- Single app capture through the Android 14+ system prompt
- One video per session across rotations; landscape, portrait or square canvas
- Grouped settings and a device dashboard

## Not done yet

- Floating controls, rename, sort/filter, recovery of interrupted recordings
- Device profiles, automatic audio recommendation, storage manager
- Update checker, release signing, privacy policy
- **No testing on a physical device**: audio sync, drift and performance are unverified
- Screens shaped unlike the chosen canvas are fitted with black bars
- Single app capture and microphone are untested

Progress and release readiness: [docs/PROGRESS.md](docs/PROGRESS.md)

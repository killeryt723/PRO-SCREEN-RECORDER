# Pro Screen Recorder

Offline-first Android screen recorder (Kotlin, Jetpack Compose). Android 10+.

## Build

Every push runs GitHub Actions: unit tests, lint and a debug APK.
Download it from **Actions > latest run > Artifacts**.
Locally: JDK 17, Android SDK 36, Gradle 8.14.3, then `gradle assembleDebug`.

Debug APKs from different CI runs are signed with different keys, so uninstall
the old one before installing a new one (this removes the app's private recordings).

## In this version (0.1.0)

- Start, pause, resume, stop; notification controls
- H.264 through MediaCodec; 720p to 1440p, 30/60 FPS, limited by the encoder
- System audio, microphone, both, or none; AAC 48 kHz
- App-private library plus separate Gallery export; play, share, delete
- Eight theme presets with preview

## Not done yet

- Floating controls, rename, sort/filter, recovery of interrupted recordings
- Device profiles, automatic audio recommendation, storage manager
- Update checker, release signing, privacy policy
- **No testing on a physical device**: audio sync, drift and performance are unverified
- Orientation is fixed when recording starts

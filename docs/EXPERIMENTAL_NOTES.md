**EXPERIMENTAL build for testing and feedback. Not a stable release.**

**New in this build**
- In-app updates: the app checks GitHub once a day (can be turned off), verifies the download and Android asks you to confirm.
- Sharp gaming (square) video shape: full sharpness in portrait and landscape; crop to 16:9 when editing. A "Recommended for your phone" card sets it.
- Floating button: icons instead of emoji; hidden while recording (or faint, if you switch that on).
- Soft Cloud and Soft Night themes, light/dark/follow-phone, slowly turning phone on Home.
- Separate PSR Admin app (second APK) for release notes, rollout, withdraw and new builds.

**Known problems**
- App sound can drop for a moment, or be out of step (seen: about 0.5 s, lasting to the end of a recording), around screen rotation.
- One recording is capped at 3.8 GB (about 60 minutes of fast-moving video at 8 Mbps, about
  2 hours at 4 Mbps). **The 3-hour target is not met or tested.**
- If Android kills the app or the battery dies while recording, that recording is lost.
- Sound content of microphone modes, single app capture, games, calls and screen lock are untested.
- Play and Share in the Videos screen are not covered by automated tests.
- After reinstalling the app, older Gallery recordings are not listed in the app (they stay in the Gallery).
- Right after Stop, moving a very large video to the Gallery needs as much free space again; without
  it the video stays in the app.
- Screen shapes that differ from the chosen video shape get black bars.

**Still being built:** long recordings beyond 3.8 GB, recovery, accounts and cloud backup.

**Installing:** update over the last test build directly. The stable release will use a new permanent
key, so you will have to uninstall then: first move videos saved in the app back to the Gallery.

**Please test:** tap "Use recommended", record from portrait into a game and zoom the video; check the floating button is not in the video.

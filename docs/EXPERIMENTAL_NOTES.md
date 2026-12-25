**EXPERIMENTAL build for testing and feedback. Not a stable release.**

**Changes since 0.4.0-test.1**
- New "Auto" video shape (the default): 5 seconds after Start the video takes the shape of the screen
  you are on. This addresses portrait videos showing the screen tiny inside black.
- If you had chosen Portrait, Landscape or Square before, choose Auto once on the Record screen.

**Known problems**
- App sound can drop for a moment, or be out of step (seen: about 0.5 s, lasting to the end of a recording), around screen rotation.
- One recording is capped at 3.8 GB (about 60 minutes of fast-moving video at 8 Mbps, about
  2 hours at 4 Mbps). **The 3-hour target is not met or tested.**
- If Android kills the app or the battery dies while recording, that recording is lost.
- Sound content of microphone modes, single app capture, games, calls and screen lock are untested.
- Screen shapes that differ from the chosen video shape get black bars.

**Still being built:** long recordings beyond 3.8 GB, recovery, floating controls, update checker.

**Installing:** update over the last test build directly. The stable release will use a new permanent
key, so you will have to uninstall then: check first that your recordings are in the Gallery.

**Please test:** choose Auto. (1) Record a portrait app. (2) Press Start, open a landscape game during
the countdown. Send any video whose picture does not fill the frame.

**EXPERIMENTAL build for testing and feedback. Not a stable release.**

**Changes since 0.4.0-test.2**
- Videos: rename (pencil beside the name), Play, Share, Save in App, Delete with confirmation.
- A new recording is now one file, in the Gallery (Movies/ProScreenRecorder), not two copies.
- Save in App **moves** it into the app's private storage (button turns green). It then leaves the
  Gallery: one file cannot be in both places. **Uninstalling the app or clearing its data deletes
  videos saved in the app.** Tap the green button to move one back.
- Recordings made with earlier test builds show as "Saved in App" and still have their Gallery copy.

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

**Still being built:** long recordings beyond 3.8 GB, recovery, floating controls, update checker.

**Installing:** update over the last test build directly. The stable release will use a new permanent
key, so you will have to uninstall then: first move videos saved in the app back to the Gallery.

**Please test:** record, then in Videos: rename, Save in App (check the Gallery), move it back, delete.

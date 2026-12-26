**EXPERIMENTAL build for testing and feedback. Not a stable release.**

**New in this build**
- Floating button rebuilt: round, rests half hidden at the edge, drag it onto the cross to close. Before recording: Record, Tools, Home, Settings. While recording: Pause, Stop, Brush, Tools.
- Brush: pen, fading pen, rectangle, circle, arrow, mosaic, colours and thickness, eraser, undo, screenshot (saved to Pictures/ProScreenRecorder).
- The button is now visible while recording, so it is in full-screen videos. Turn on "Hide button while recording" (Record tab) for a clean video.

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

**Please test:** open a game, tap the round button, Record; try Brush and Screenshot, then Pause and Stop from the button.

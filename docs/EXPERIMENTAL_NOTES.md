**EXPERIMENTAL build for testing and feedback. Not a stable release.**

**New in this build**
- Screenshot in the Tools panel (and in Brush) now works without recording; Android asks permission each time.
- The colour button shows the colour you have picked.
- Record, Home and Settings in the floating button: a stuck permission screen can no longer swallow Record, and if your phone blocks the screen from opening you now get a message saying what to allow. On some phones you must allow "pop-up windows from the background" in App info (button on the Record tab). Not confirmed on a physical phone.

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

**Installing:** update from inside the app, or install over the last test build. The stable release will use a new permanent
key, so you will have to uninstall then: first move videos saved in the app back to the Gallery.

**Please test:** with recording off, tap Home, Settings, Record and Tools > Screenshot from the floating button; if one does nothing, note the message and allow the permission it names.

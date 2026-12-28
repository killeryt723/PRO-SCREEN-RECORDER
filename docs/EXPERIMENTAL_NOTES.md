**EXPERIMENTAL build for testing and feedback. Not a stable release.**

**New in this build**
- New default theme "Soft Black & White": white in light, black in dark, with a light running round the cards. Other themes are still in Settings.
- Sun / moon button (top of Home, and Settings > Appearance): the new colours spread in a circle from it.
- First start asks your name (or Skip); it is shown at the top of Home and stays on the phone. No account.
- "New update available" popup when the app opens. Android still asks you to confirm the install. Reopening by itself starts with updates made *from* this build and needs "display over other apps" (otherwise a notification is shown, if allowed).
- Admin app: screenshots and screen recording are now allowed. Do not show your token in them.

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

**Please test:** the sun / moon animation, the name screen, and the screenshot button in the admin app.

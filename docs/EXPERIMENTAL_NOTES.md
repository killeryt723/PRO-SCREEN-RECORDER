**EXPERIMENTAL build for testing and feedback. Not a stable release.**

**New in this build**
<!--new-->
• Admin app se app ka naam aur logo badal sakte ho.
• Admin app mein AI Helper: Hindi mein batao, AI badlav banayega, aapki manzoori ke baad release hoga.
• Admin app mein Undo, Redo aur Save button.
<!--/new-->

Admin app (for the owner): dashboard with a live preview, Theme Studio, links, messages, releases, app name
and logo, and an AI helper (needs the owner's own free Gemini key; not yet tried with a real key).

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

**Please test:** first start, updating from the popup, and publishing a theme from the admin app.

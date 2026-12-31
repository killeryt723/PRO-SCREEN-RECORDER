**EXPERIMENTAL build for testing and feedback. Not a stable release.**

**New in this build**
<!--new-->
• Lambi recording: 20 minute par apne aap band hone wali dikkat theek ki (Android 11 aur upar). Ab storage bharne tak record hota hai.
<!--/new-->

Admin app (for the owner): dashboard with a live preview, Theme Studio, links, messages, releases, app name
and logo, and an AI helper (needs the owner's own free Gemini key; not yet tried with a real key).

**Known problems**
- App sound can drop for a moment, or be out of step (seen: about 0.5 s, lasting to the end of a recording), around screen rotation.
- Now and then the first second of a recording has no picture (seen once on the emulator, 1.3 s).
- On Android 10 one recording stops at 3.8 GB. On Android 11 and later it runs until storage is nearly
  full. A file over 4 GB is checked on an emulator with made-up frames; **hours of real gameplay are not tested.**
- If Android kills the app or the battery dies while recording, that recording is lost.
- Sound content of microphone modes, single app capture, games, calls and screen lock are untested.
- Play and Share in the Videos screen are not covered by automated tests.
- After reinstalling the app, older Gallery recordings are not listed in the app (they stay in the Gallery).
- After Stop, moving a very large video to the Gallery takes a while and needs as much free space again;
  without it the video stays in the app (uninstalling the app would delete it).
- Screen shapes that differ from the chosen video shape get black bars.

**Still being built:** recovery of an interrupted recording, accounts and cloud backup.

**Installing:** update from inside the app, or install over the last test build. The stable release will use a new permanent
key, so you will have to uninstall then: first move videos saved in the app back to the Gallery.

**Please test:** first start, updating from the popup, and publishing a theme from the admin app.

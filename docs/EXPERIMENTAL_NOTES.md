**EXPERIMENTAL build for testing and feedback. Not a stable release.**

**New in this build**
<!--new-->
• A new app logo and a new opening animation.
• Choose your language in Settings (English, Hinglish, Hindi and many more).
• Your phone's processor is now shown by its real name.
• No recording time limit (Android 11 and later).
• A cleaner update message.
<!--/new-->
<!--new-hi-->
• Naya app logo aur nayi opening animation.
• Settings mein apni bhasha chuno (English, Hinglish, Hindi aur bahut saari).
• Phone ke processor ka sahi naam ab dikhta hai.
• Recording ka koi time limit nahi (Android 11 aur upar).
• Update ka message ab saaf aur chhota hai.
<!--/new-hi-->

**Known problems**
- App sound can drop for a moment, or be out of step (seen: about 0.5 s, lasting to the end of a recording), around screen rotation.
- Now and then the first second of a recording has no picture (seen once on the emulator, 1.3 s).
- On Android 15 and later the phone itself can end a screen recording when the screen is locked.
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

**Please test:** first start, choosing a language, the processor name, and updating from the popup.

**EXPERIMENTAL build for testing and feedback. Not a stable release.**

**Changes and fixes since 0.3.0-test.17**
- One recording is one video file, also when the phone rotates.
- Audio no longer drifts late after rotating; a refused audio input is retried.
- Stopping no longer risks hanging when no sound arrives; late first video frame fixed.
- The last moment of sound is no longer cut off when you press Stop.
- Recording stops and saves by itself before 3.8 GB or when storage is almost full.
- The Record screen shows how long a recording can be.

**Known problems**
- App sound can drop for a moment, or be out of step (seen: about 0.5 s, lasting to the end of a recording), around screen rotation.
- One recording is capped at 3.8 GB (about 60 minutes of fast-moving video at 8 Mbps, about
  2 hours at 4 Mbps). **The 3-hour target is not met or tested.**
- If Android kills the app or the battery dies while recording, that recording is lost.
- Sound content of microphone modes, single app capture, games, calls and screen lock are untested.
- Screen shapes that differ from the chosen video shape get black bars.

**Still being built:** long recordings beyond 3.8 GB, recovery, floating controls, update checker.

**Installing:** update over 0.3.0 directly. The stable release will use a new permanent key, so
you will have to uninstall then: check first that your recordings are in the Gallery.

**Please test (2 minutes):** choose "Landscape", record while a video with sound plays, rotate
4-5 times, stop. Send the file, your phone model and Android version.

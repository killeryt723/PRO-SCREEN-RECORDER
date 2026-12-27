**EXPERIMENTAL build for testing and feedback. Not a stable release.**

**New in this build**
- Brush panel and colour box can be dragged from anywhere and stay where you drop them.
- Tools in the floating button opens a panel over the screen: Screenshot, Brush, Videos, Device and the recording settings.
- Videos: "Unsave" moves a video saved in the app back to the Gallery. Nothing is deleted.
- Mode is now System, Dark or Light. Dark is one plain dark look. Themes apply in light mode (the dark-coloured themes are shown in light colours).
- Removed themes: Sunset Ember, Royal Gold, Neon Hex, Neon Edge (both versions), Soft Cloud, Soft Night. New: Soft Neon.
- While recording, the floating button is about 65-70% see-through.
- Home: cleaned up, new My Device layout with a 3D phone.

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

**Please test:** drag the brush panel and colour box; open Tools from the button; try System, Dark and Light; check how faint the button looks in a recording.

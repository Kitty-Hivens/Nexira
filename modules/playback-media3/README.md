# playback-media3

Answers `playback-api` on a phone with Media3's ExoPlayer. Add `nexira.playback.media3` to the build. `PlaybackEngine.found` finds it, and the application hands it nothing.

## Things to know

- **It takes audio focus.** A call or another player pauses it, and it goes on by itself where the focus was lost for a moment. Two playbacks of the launcher hold the focus in turn, not together.
- **It pauses when the headphones go.**
- **A live stream is not paused by `pause()`.** The system still quiets it for a call.

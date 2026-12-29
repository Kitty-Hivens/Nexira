# audio-android

Answers `audio-api` on a phone through `AudioTrack`.

Put it on the runtime class path of an assembly. `AudioOutput.found` finds it, nothing else names it.

## Things to know

- **Only the interface's sounds and the notices' get a stream.** Music and video are answered with null, since Media3 opens its own line and holds the audio focus with it.
- **The phone's modes apply.** An interface sound is a system sound to the phone, so it is as loud as those and silent while the phone is.
- **It never calls `onLost`.** Media3 pauses the music itself when the headphones go.

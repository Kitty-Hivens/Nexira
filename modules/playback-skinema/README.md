# playback-skinema

Answers `playback-api` with skinema. Put it on the runtime class path of an assembly, with skinema's natives for the platform. `PlaybackEngine.found` finds it, and nothing else names it.

The sound leaves through `audio-api`. Without a provider of that, skinema opens a line of its own.

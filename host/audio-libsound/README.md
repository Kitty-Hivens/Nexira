# audio-libsound

Answers `audio-api` through libsound: PipeWire, PulseAudio, WASAPI or CoreAudio.

Put it on the runtime class path of an assembly. `AudioOutput.found` finds it, nothing else names it. Replace it by registering another `AudioOutput` service that answers `nexira.audio`.

The connection to the sound server opens with the first stream. A stream that played says once in the log, on its close, the latency it got and how often it ran dry.

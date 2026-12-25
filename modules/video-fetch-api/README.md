# video-fetch-api

The address of a video as a file on this machine.

## Use

```kotlin
val fetch = rememberScopedCommand(VideoFetchKeys.Fetch)
val state = rememberScopedSource(VideoFetchKeys.Fetches).valueOrNull()?.get(url)

LaunchedEffect(url) { fetch?.invoke(url) }
when (state) {
    is VideoFetch.Ready -> play(state.file)
    is VideoFetch.Running -> Progress(state.fraction)
    VideoFetch.Elsewhere -> openInBrowser(url)
    ...
}
```

`videoAddress(url)` tells a video from anything else by the address alone.

To fetch from a place nobody here knows, contribute a `VideoFetcher`. Write the video into the `VideoTarget` it is given, under its name and one extension, and report the steps.

## Things to know

- **An address is fetched once** however many ask, and goes on after whoever asked has left. `Stop` ends it for everybody.
- **Asking is cheap.** One that is there answers at once, and one that stopped or failed starts again.
- **A failure is a state**, `VideoFetch.Failed` with its cause.
- **`Elsewhere` is no failure.** Nothing in this build fetches from there, a page of a video service on a phone for one.

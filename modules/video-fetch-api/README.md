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

`VideoFetchKeys.About` says what is at an address: its name, who it is by, its picture, and the qualities it can be had in, 1080 for 1080p. `VideoFetchKeys.SetQuality` asks for another of them.

`videoAddress(url)` tells a video from anything else by the address alone.

To fetch from a place nobody here knows, contribute a `VideoFetcher`. Its `about` says what is at an address, and `fetch` writes the video into the `VideoTarget` it is given, under its name and one extension. Both report their steps. Where the answer of `about` depends on the machine as well, a program that is there or not, say on what in `dependsOn`, and the page is asked again once it changes.

## Things to know

- **An address is fetched once** however many ask, and goes on after whoever asked has left. `Stop` ends it for everybody.
- **Asking is cheap.** One that is there answers at once, and one that stopped or failed starts again.
- **Hold what you show.** `Hold` keeps the file of an address from being deleted to make room, and one `Release` takes it back. Fire them as the place that shows it comes and goes.
- **Another quality takes the place of the one there** when it has come. Until then `Ready.next` says how far it is, and where it does not come the one there stays.
- **A failure is a state**, `VideoFetch.Failed` with its cause.
- **`Elsewhere` is no failure.** Nothing in this build fetches from there, a page of a video service on a phone for one.

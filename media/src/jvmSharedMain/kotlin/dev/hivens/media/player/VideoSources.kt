package dev.hivens.media.player

import androidx.compose.runtime.Stable
import dev.hivens.transfer.TransferEngine
import dev.hivens.media.MediaResolver
import kotlinx.coroutines.CoroutineScope
import java.nio.file.Path

/**
 * What a video is fetched with before it plays: [resolverFor] answers the resolver an address goes through, a direct file
 * or a service's page, and [closeScope] is where a player is closed off the thread that draws, after what held it went.
 */
internal class VideoSources(
    private val resolve: (url: String) -> MediaResolver,
    val closeScope: CoroutineScope,
) {
    fun resolverFor(url: String): MediaResolver = resolve(url)
}

/** The resolvers this platform fetches with, under [dataDir], their work in [scope]. Made the first time one is asked. */
internal expect fun videoSources(dataDir: Path, transfers: TransferEngine, scope: CoroutineScope): VideoSources

/**
 * What survives one player being replaced by another over the same file: the position on screen, the volume, and
 * whether it was running. Held per address by [Handoffs], so a player in place and the same video opened over the
 * window see the same one.
 *
 * Deliberately not observable state: the fields are read when a player opens and written as it runs, and nothing
 * composes off them. Making them snapshot state would recompose the transport at the write rate for no gain.
 */
@Stable
class VideoHandoff {
    var positionNanos: Long = 0L
        internal set
    var volume: Float = 1f
        internal set
    var muted: Boolean = false
        internal set
    var playing: Boolean = true
        internal set
}

/**
 * The handoffs of the players in place that carry controls, by the address they play. A player with no controls, a
 * banner's silent loop, keeps none, so the same video opened over the window starts with sound from its beginning.
 */
internal class Handoffs {
    private val byUrl = HashMap<String, VideoHandoff>()

    /** The handoff of the controlled player in place over [url], made where there is none. */
    @Synchronized
    fun of(url: String): VideoHandoff = byUrl.getOrPut(url) { VideoHandoff() }

    /** The handoff a controlled player in place left for [url], or null where none plays it. */
    @Synchronized
    fun find(url: String): VideoHandoff? = byUrl[url]
}

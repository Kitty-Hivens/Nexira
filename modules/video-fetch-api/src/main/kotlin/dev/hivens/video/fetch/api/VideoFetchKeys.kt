package dev.hivens.video.fetch.api

import dev.hivens.scope.CommandKey
import dev.hivens.scope.SourceKey
import dev.hivens.services.ScopeLevel

/** The keys of the fetched videos. An address is fetched once for everybody, and goes on when whoever asked has left. */
object VideoFetchKeys {
    /** Every address asked for since the start, by address. */
    val Fetches: SourceKey<Map<String, VideoFetch>> = SourceKey("video.fetches", ScopeLevel.App)

    /** Asks for an address: [Fetches] answers at once for one that is there, and one that stopped or failed starts again. */
    val Fetch: CommandKey<String> = CommandKey("video.fetch", ScopeLevel.App)

    /** Stops fetching an address, whoever asked for it. */
    val Stop: CommandKey<String> = CommandKey("video.fetch.stop", ScopeLevel.App)
}

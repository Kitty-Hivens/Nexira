package dev.hivens.video.fetch.api

import dev.hivens.scope.CommandKey
import dev.hivens.scope.SourceKey
import dev.hivens.services.ScopeLevel

/** The keys of the fetched videos. An address is fetched once for everybody, and goes on when whoever asked has left. */
object VideoFetchKeys {
    /** Every address asked for since the start, by address. */
    val Fetches: SourceKey<Map<String, VideoFetch>> = SourceKey("video.fetches", ScopeLevel.App)

    /** What is known of the addresses asked for, as soon as it is, and kept with their files. */
    val About: SourceKey<Map<String, VideoAbout>> = SourceKey("video.about", ScopeLevel.App)

    /** Asks for an address: [Fetches] answers at once for one that is there, and one that stopped or failed starts again. */
    val Fetch: CommandKey<String> = CommandKey("video.fetch", ScopeLevel.App)

    /**
     * Holds the file of an address for as long as it is shown, so it is not deleted to make room for another. Each is taken
     * back by one [Release], also where the file never came.
     */
    val Hold: CommandKey<String> = CommandKey("video.fetch.hold", ScopeLevel.App)

    /** Takes one [Hold] of an address back. */
    val Release: CommandKey<String> = CommandKey("video.fetch.release", ScopeLevel.App)

    /** Asks for an address in another quality, which the ones after it come in as well where they have it. */
    val SetQuality: CommandKey<VideoQuality> = CommandKey("video.fetch.quality", ScopeLevel.App)

    /** Stops fetching an address, whoever asked for it. */
    val Stop: CommandKey<String> = CommandKey("video.fetch.stop", ScopeLevel.App)
}

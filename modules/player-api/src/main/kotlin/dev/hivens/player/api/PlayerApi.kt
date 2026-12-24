package dev.hivens.player.api

import dev.hivens.module.ApiVersion
import dev.hivens.scope.CommandKey
import dev.hivens.scope.SourceKey
import dev.hivens.services.ScopeLevel

/**
 * The player API: what plays now and the commands that drive it ([PlayerKeys]), and what a module implements to be
 * one of the things that play ([PlayerContribution]).
 *
 * There is one channel, and one player holds it. The controls, the desktop's media keys and the phone's notification
 * drive whichever that is.
 */
object PlayerApi {
    const val ID: String = "nexira.player"

    /** A minor step only adds, a major step removes or changes. Equal to the `nexira.playerApi` Gradle property. */
    val VERSION: ApiVersion = ApiVersion(1, 0)
}

object PlayerKeys {
    const val NOW_ID: String = "player.now"
    const val DO_ID: String = "player.do"

    /**
     * What the channel plays. It changes when something happens, not as time passes: read the position off
     * [NowPlaying.playhead] when you draw it.
     */
    val Now: SourceKey<NowPlaying> = SourceKey(NOW_ID, ScopeLevel.App)

    /** Drives whatever holds the channel. A command it cannot carry out does nothing. */
    val Do: CommandKey<PlayerCommand> = CommandKey(DO_ID, ScopeLevel.App)
}

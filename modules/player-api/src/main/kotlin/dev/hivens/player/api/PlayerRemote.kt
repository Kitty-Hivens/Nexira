package dev.hivens.player.api

import dev.hivens.module.api.ModuleContribution
import dev.hivens.services.LevelServices
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow

/**
 * Somewhere outside the interface that shows what plays and has buttons for it: the desktop's media controls, a phone's
 * notification. A kind of contribution the player module takes. A widget needs none, it reads [PlayerKeys].
 */
interface PlayerRemote : ModuleContribution {
    /**
     * Follows [now] and hands what is pressed to [run], with [services], its own module's. Called once, on a thread of its
     * own, and [scope] is cancelled when the module goes or the launcher closes.
     */
    fun follow(now: StateFlow<NowPlaying>, run: (PlayerCommand) -> Unit, services: LevelServices, scope: CoroutineScope)
}

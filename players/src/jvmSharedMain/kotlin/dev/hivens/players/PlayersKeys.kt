package dev.hivens.players

import dev.hivens.launcher.platform.PlatformPaths
import dev.hivens.widget.api.PickedCopies
import dev.hivens.services.get
import dev.hivens.widget.api.KeyContribution
import dev.hivens.widget.api.ModuleKeys
import dev.hivens.widget.api.flowSource
import dev.hivens.widget.model.ScopeLevel
import dev.hivens.widget.model.SourceKey
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Where the tracks a player picked with no path of their own are copied, for as long as its queue holds them. The
 * players' own key: this module declares and answers it, and no API names it.
 */
internal val PickedAudioSource: SourceKey<PickedCopies> = SourceKey("players.picked.audio", ScopeLevel.App)

/** Declares [PickedAudioSource], made under the launcher's data directory, which the host offers this module with the engine. */
internal object PlayersKeys : KeyContribution {
    override val id: String = "players.keys"
    override val label: String = "Players"

    override fun declare(keys: ModuleKeys) {
        keys.source(PickedAudioSource) { app -> flowSource(MutableStateFlow(PickedCopies.audio(app.services.get<PlatformPaths>().dataDir))) }
    }
}

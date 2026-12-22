package dev.hivens.home.page

import dev.hivens.scope.CommandKey
import dev.hivens.scope.KeyContribution
import dev.hivens.scope.ModuleKeys
import dev.hivens.scope.SourceKey
import dev.hivens.scope.command
import dev.hivens.scope.flowSource
import dev.hivens.scope.service
import dev.hivens.services.ScopeLevel
import dev.hivens.services.get
import kotlinx.coroutines.flow.MutableStateFlow

/** Which pack the home is about in one window, which its widgets share. In no API: another home would share something else. */
internal object HomeKeys {
    const val PICKED_ID: String = "home.picked"
    const val PICK_ID: String = "home.pick"

    /** The pack picked on the shelf, null while nobody picked one. */
    val Picked: SourceKey<String?> = SourceKey(PICKED_ID, ScopeLevel.Window)

    val Pick: CommandKey<String> = CommandKey(PICK_ID, ScopeLevel.Window)
}

private class PickedPack {
    val id = MutableStateFlow<String?>(null)
}

internal object HomeKeysContribution : KeyContribution {
    override val id: String = "home.keys"
    override val label: String = "Home"

    override fun declare(keys: ModuleKeys) {
        keys.service(ScopeLevel.Window) { PickedPack() }
        keys.source(HomeKeys.Picked, sample = { null }) { window -> flowSource(window.services.get<PickedPack>().id) }
        keys.command(HomeKeys.Pick) { window -> command { id -> window.services.get<PickedPack>().id.value = id } }
    }
}

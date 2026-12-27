package dev.hivens.pack.page.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import dev.hivens.i18n.api.strings
import dev.hivens.pack.page.PackPageModule
import dev.hivens.packs.api.PackInstance
import dev.hivens.packs.api.PackKeys
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.ui.nx.NxSelect
import dev.hivens.ui.nx.NxSettingBlock
import dev.hivens.ui.nx.NxSettingGroup
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxType
import dev.hivens.worlds.api.Server
import dev.hivens.worlds.api.Shelf
import dev.hivens.worlds.api.WorldsKeys

/** A server a pack can always go to, called [name], or none where [address] is null. */
internal data class ServerChoice(val address: String?, val name: String)

/**
 * What [chosen] can be changed to: nothing, called [none], and each server of the pack's list once. One chosen before and
 * gone from the list since is still where Play goes, so it stays here by its address.
 */
internal fun serverChoices(servers: List<Server>, chosen: String?, none: String): List<ServerChoice> {
    val listed = servers.filter { it.address.isNotBlank() }.distinctBy { it.address }.map { ServerChoice(it.address, it.name) }
    val gone = chosen?.takeIf { address -> listed.none { it.address == address } }?.let { ServerChoice(it, it) }
    return listOf(ServerChoice(null, none)) + listOfNotNull(gone) + listed
}

/**
 * The server the pack always goes to, picked out of its own list. Not there for a version of the game that cannot be
 * started into one, nor in a build where nothing reads the list and none was chosen.
 */
@Composable
internal fun PackServerSection(pack: PackInstance, save: (PackEdit) -> Unit) {
    val s = strings(PackPageModule.ID)
    val read = rememberScopedCommand(WorldsKeys.Read)
    LaunchedEffect(pack.id, read) { read?.invoke(pack.id) }
    val chosen = pack.runtime.server
    val held = rememberScopedSource(WorldsKeys.Packs).valueOrNull()?.get(pack.id)
    val into = rememberScopedSource(PackKeys.LaunchTargets).valueOrNull()?.get(pack.id)
    if (into?.server != true || (held == null && chosen == null)) return

    val shelf = held?.servers
    val none = s.text("packSettingsServerNone")
    val choices = remember(shelf, chosen, none) { serverChoices((shelf as? Shelf.Read)?.items.orEmpty(), chosen, none) }
    val empty = shelf is Shelf.Read && choices.size == 1
    NxSettingGroup(s.text("packSettingsServerGroup")) {
        // Under its name and not beside it: a sheet as wide as a phone has no room for both.
        NxSettingBlock {
            FieldLabel(s.text("packSettingsServer"))
            NxSelect(
                options = choices,
                selected = choices.first { it.address == chosen },
                onSelect = { choice -> save { it.copy(runtime = it.runtime.copy(server = choice.address)) } },
                label = { it.name },
                hint = { choice -> choice.address.takeIf { it != choice.name } },
                enabled = choices.size > 1,
                modifier = Modifier.fillMaxWidth(),
            )
            NxText(s.text(if (empty) "packSettingsServerEmpty" else "packSettingsServerDesc"), style = NxType.bodySmall, color = NxInk.quiet)
        }
    }
}

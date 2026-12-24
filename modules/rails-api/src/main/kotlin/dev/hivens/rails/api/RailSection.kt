package dev.hivens.rails.api

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull

/**
 * Whether the person is in the section the entry [id] opens, [page] by the id a page goes under in the history. Tells the
 * rails of the entry for as long as this is composed. Where no rails module answers, the entry is active while [shown],
 * the page on screen, is its own.
 */
@Composable
fun rememberRailSection(id: String, page: String, shown: String?): Boolean {
    val tell = rememberScopedCommand(RailsKeys.Entry)
    DisposableEffect(tell, id, page) {
        tell?.invoke(RailEntry(id, page))
        onDispose { tell?.invoke(RailEntry(id, null)) }
    }
    if (tell == null) return shown == page
    return rememberScopedSource(RailsKeys.Section).valueOrNull() == page
}

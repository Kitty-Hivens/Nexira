package dev.hivens.ui.nx

import androidx.compose.foundation.ContextMenuArea
import androidx.compose.foundation.ContextMenuItem
import androidx.compose.runtime.Composable
import dev.hivens.ui.theme.ThemedContextMenu

/**
 * [content] with a menu of [items] a right click opens, drawn as the kit's own menu at the pointer rather than as the
 * platform's, with nothing set around it.
 */
@Composable
fun NxContextMenuArea(items: () -> List<ContextMenuItem>, content: @Composable () -> Unit) {
    ThemedContextMenu { ContextMenuArea(items = items, content = content) }
}

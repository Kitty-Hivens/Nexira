// A widget publishing to its level is the kernel's own offer, so it reaches the level the way the host does.
@file:OptIn(HostApi::class)

package hivens.widget.api

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import hivens.widget.model.CommandKey

/**
 * Puts [block] on the level of [key]'s kind nearest this widget as the answer to [key], for as long as this is composed,
 * so any widget of that level fires it, not only the ones this widget draws: what a widget can be asked to do, where
 * whoever asks stands anywhere. The rail folding itself, the editor opening, fired from an input widget beside them.
 *
 * [key] is one its module declares as owned, at a level other than the app's. A second widget publishing the same key
 * replaces the first, and the first going leaves the second. Nothing is published where no level of the kind stands
 * above this widget, a palette preview say. [block] is read as it is when fired.
 */
@Composable
fun <P> PublishCommand(key: CommandKey<P>, block: (P) -> Unit) {
    val level = LocalScope.current?.nearest(key.level) ?: return
    val latest by rememberUpdatedState(block)
    val command = remember { command<P> { latest(it) } }
    DisposableEffect(level, key, command) {
        val handle = level.provideCommand(key, command)
        onDispose { handle.close() }
    }
}

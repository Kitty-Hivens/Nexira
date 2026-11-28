// A widget publishing to its level is the kernel's own offer, so it reaches the level the way the host does.
@file:OptIn(HostApi::class)

package hivens.widget.api

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import hivens.widget.model.SourceKey
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Puts [value] on the level of [key]'s kind nearest this widget as the answer to [key], for as long as this is composed,
 * so any widget of that level reads it, not only the ones this widget draws: what a widget knows that others arrange
 * themselves by. A backdrop saying what it shows, read by the planes drawn over it.
 *
 * [key] is one its module declares as owned, at a level other than the app's. A second widget publishing the same key
 * replaces the first, and the first going leaves the second. Nothing is published where no level of the kind stands
 * above this widget, a palette preview say.
 */
@Composable
fun <T> PublishSource(key: SourceKey<T>, value: T) {
    val level = LocalScope.current?.nearest(key.level) ?: return
    val state = remember { MutableStateFlow(value) }
    SideEffect { state.value = value }
    DisposableEffect(level, key, state) {
        val handle = level.provideSource(key, flowSource(state))
        onDispose { handle.close() }
    }
}

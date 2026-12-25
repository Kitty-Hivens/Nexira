package dev.hivens.media.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.hivens.platform.api.WindowVisibility
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.system.api.HostSystemKeys
import dev.hivens.window.api.Window
import dev.hivens.window.api.WindowChrome
import kotlinx.coroutines.flow.map

/**
 * The full screen of [window], which is given back as it was found. [on] and [entered] are states to read where they are
 * drawn, and never to hand into a layer: a value a layer is given in the frame it first appears in is lost.
 */
@Stable
internal class FullScreen(private val window: Window, private val visibility: State<WindowVisibility>) {
    private var before: WindowVisibility? by mutableStateOf(null)
    val on: Boolean get() = visibility.value == WindowVisibility.Fullscreen

    /** Whether the video brought the window there. One that was there before the video is not the video's to take back. */
    val entered: Boolean get() = on && before != null

    fun enter() {
        val now = window.state.value.visibility
        if (now == WindowVisibility.Fullscreen) return
        before = now
        window.show(WindowVisibility.Fullscreen)
    }

    fun leave() {
        val back = before ?: WindowVisibility.Normal
        before = null
        // The person may have left it by the desktop's own means already.
        if (window.state.value.visibility == WindowVisibility.Fullscreen) window.show(back)
    }

    /** Leaves it where this entered it. A window that was on the full screen before the video stays there. */
    fun giveBack() {
        if (before != null) leave()
    }
}

/**
 * The full screen of the window this is in, entered [atOnce] and given back when it goes. Null where the window is not one to
 * do that, a phone's.
 */
@Composable
internal fun rememberFullScreen(atOnce: Boolean): FullScreen? {
    val window = rememberScopedSource(HostSystemKeys.Window).valueOrNull() ?: return null
    if (window.state.value.chrome == WindowChrome.Absent) return null
    val visibility = remember(window) { window.state.map { it.visibility } }.collectAsState(window.state.value.visibility)
    val full = remember(window, visibility) { FullScreen(window, visibility) }
    DisposableEffect(full) {
        if (atOnce) full.enter()
        onDispose { full.giveBack() }
    }
    return full
}

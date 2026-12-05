package dev.hivens.ui.chrome

import dev.hivens.widget.api.WindowCapabilities
import dev.hivens.widget.api.WindowKeys
import dev.hivens.widget.api.WindowState
import dev.hivens.widget.api.rememberScopedSource
import dev.hivens.widget.api.valueOrNull
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import dev.hivens.window.FrameRegions
import dev.hivens.window.toggleMaximize
import dev.hivens.window.api.Window

/**
 * The frame of a window that wears none of the system's: the caption buttons are drawn here, and where the bar is
 * gets told to the window manager. Each piece stands down where the window does not allow its action, see
 * [WindowState.allowed].
 *
 * Nothing here moves or resizes the window. The drag lane only SAYS where it is, through [regions], and the window
 * manager does the rest: its own snapping, its own layout, and no lag behind the cursor. What is left to do by hand
 * is the double press that fills the screen, which is a gesture rather than a place.
 */
class DesktopWindowFrame(
    private val window: Window,
    private val regions: FrameRegions?,
    private val capabilities: State<WindowCapabilities>,
    private val onClose: () -> Unit,
) : WindowFrame {

    override fun toggleMaximize() {
        if (capabilities.value.maximize) window.toggleMaximize()
    }

    @Composable
    override fun Controls() = WindowControls(window, capabilities.value, onClose)

    override fun Modifier.dragArea(): Modifier {
        val allowed = capabilities.value
        val tapped = if (!allowed.maximize) this else {
            pointerInput(window) { detectTapGestures(onDoubleTap = { window.toggleMaximize() }) }
        }
        return if (allowed.move) tapped.captionRegion(regions) else tapped
    }

    override fun Modifier.dragExclusion(): Modifier = captionExclusion(regions)
}

/**
 * Draws [content] with the [DesktopWindowFrame] of [window] as its [LocalWindowFrame], offering what the window
 * allows as its level publishes it. Drawn inside the window's level. Whether the window wears its own frame at all,
 * which decides whether anything puts these pieces up, is the level's [WindowState.ownFrame]. Here the window's
 * state is read alone, so the state changing with every step of a resize recomposes this and not [content].
 */
@Composable
fun ProvideDesktopWindowFrame(
    window: Window?,
    regions: FrameRegions?,
    onClose: () -> Unit,
    content: @Composable () -> Unit,
) {
    // No window level above, a preview say: everything allowed, as a frame with nothing to gate it.
    val allowed = rememberUpdatedState(rememberScopedSource(WindowKeys.State).valueOrNull()?.allowed ?: WindowCapabilities.Everything)
    val frame = remember(window, regions, onClose) { window?.let { DesktopWindowFrame(it, regions, allowed, onClose) } }
    CompositionLocalProvider(LocalWindowFrame provides frame, content = content)
}

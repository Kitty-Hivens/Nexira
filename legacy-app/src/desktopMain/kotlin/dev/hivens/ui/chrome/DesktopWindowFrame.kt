package dev.hivens.ui.chrome

import dev.hivens.widget.api.WindowCapabilities
import dev.hivens.widget.api.WindowKeys
import dev.hivens.widget.api.WindowState
import dev.hivens.widget.api.rememberScopedSource
import dev.hivens.widget.api.valueOrNull
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeWindow
import dev.hivens.window.WindowHost

/**
 * The frame of an undecorated desktop window: caption buttons and drag are drawn and handled here.
 * Each of them stands down where the window does not allow its action, see [WindowState.allowed].
 *
 * Where the system's own frame moves the window ([WindowHost.nativeFrame]) the drag area only tells it
 * where the caption is, and the elements inside it that keep their own clicks.
 */
class DesktopWindowFrame(
    private val window: ComposeWindow?,
    private val host: WindowHost,
    private val capabilities: State<WindowCapabilities>,
    private val onClose: () -> Unit,
) : WindowFrame {

    override fun toggleMaximize() {
        if (capabilities.value.maximize) host.toggleMaximize()
    }

    @Composable
    override fun Controls() = WindowControls(host, capabilities.value, onClose)

    override fun Modifier.dragArea(): Modifier {
        if (host.nativeFrame) return captionRegion(host.captions)
        val allowed = capabilities.value
        return windowDragArea(
            window = window,
            host = host,
            canMove = allowed.move,
            onDoubleClick = if (allowed.maximize) host::toggleMaximize else null,
        )
    }

    override fun Modifier.dragExclusion(): Modifier = if (host.nativeFrame) captionExclusion(host.captions) else this
}

/**
 * Draws [content] with the [DesktopWindowFrame] of [window] as its [LocalWindowFrame], offering what the window
 * allows as its level publishes it, and none until the window has a [host]. Drawn inside the window's level. Whether
 * the window wears its own frame, which decides whether anything puts these pieces up, is the level's
 * [WindowState.ownFrame]. Here the window's state is read alone, so the state changing with every step of a resize
 * recomposes this and not [content].
 */
@Composable
fun ProvideDesktopWindowFrame(window: ComposeWindow?, host: WindowHost?, onClose: () -> Unit, content: @Composable () -> Unit) {
    // No window level above, a preview say: everything allowed, as a frame with nothing to gate it.
    val allowed = rememberUpdatedState(rememberScopedSource(WindowKeys.State).valueOrNull()?.allowed ?: WindowCapabilities.Everything)
    val frame = remember(window, host, onClose) { host?.let { DesktopWindowFrame(window, it, allowed, onClose) } }
    CompositionLocalProvider(LocalWindowFrame provides frame, content = content)
}

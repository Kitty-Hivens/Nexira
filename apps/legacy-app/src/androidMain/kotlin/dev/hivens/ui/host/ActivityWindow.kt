package dev.hivens.ui.host

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import dev.hivens.platform.api.WindowHandle
import dev.hivens.platform.api.WindowVisibility
import dev.hivens.window.api.FramePart
import dev.hivens.window.api.PressTest
import dev.hivens.window.api.Window
import dev.hivens.window.api.WindowAllows
import dev.hivens.window.api.WindowChrome
import dev.hivens.window.api.WindowIcon
import dev.hivens.window.api.WindowState
import dev.hivens.window.input.api.WindowInputs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The phone's one window, the Activity, with its size and focus as Compose reads them. */
@Composable
fun rememberActivityWindow(): ActivityWindow {
    val info = LocalWindowInfo.current
    val density = LocalDensity.current.density
    // Read once here as well as followed below, so the first frame already has the
    // window's own size and focus rather than an empty one.
    val window = remember { ActivityWindow(stateOf(info, density)) }
    LaunchedEffect(info, density) { snapshotFlow { stateOf(info, density) }.collect(window::update) }
    return window
}

private fun stateOf(info: WindowInfo, density: Float) = WindowState(
    width = info.containerSize.width,
    height = info.containerSize.height,
    visibility = WindowVisibility.Maximized,
    focused = info.isWindowFocused,
    scale = density,
    allows = WindowAllows(resizable = false, maximizable = false, minimizable = false, movable = false),
    chrome = WindowChrome.Absent,
)

/** The Activity's window. Its frame, its place and its lifetime are the system's, so everything asked of it is refused. */
class ActivityWindow internal constructor(initial: WindowState) : WindowBackend, Window {
    private val _state = MutableStateFlow(initial)
    override val state: StateFlow<WindowState> = _state.asStateFlow()
    override val handle: WindowHandle = WindowHandle(0)
    override val window: Window get() = this
    override val input: WindowInputs = WindowInputs()

    internal fun update(next: WindowState) {
        _state.value = next
    }

    override fun raise() = Unit
    override fun close() = Unit
    override fun requestClose() = Unit
    override fun resize(width: Int, height: Int) = Unit
    override fun move(x: Int, y: Int) = Unit
    override fun icon(icon: WindowIcon?) = Unit
    override fun allow(allows: WindowAllows) = Unit
    override fun minimumSize(width: Int, height: Int) = Unit
    override fun show(visibility: WindowVisibility) = Unit
    override fun visible(visible: Boolean) = Unit
    override fun title(title: String) = Unit
    override fun frame(part: FramePart) = Unit
    override fun takesPress(test: PressTest?) = Unit
}

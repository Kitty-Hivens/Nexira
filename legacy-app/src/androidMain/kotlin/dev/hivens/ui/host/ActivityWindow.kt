package dev.hivens.ui.host

import dev.hivens.widget.api.WindowState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import dev.hivens.widget.api.WindowCapabilities
import dev.hivens.widget.api.WindowInputs
import dev.hivens.widget.model.Frame
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.roundToInt

/**
 * The phone's one window, the Activity, as the host sees it. Its size and focus
 * are what Compose reads off the Activity's window, its frame and its lifetime are
 * the system's, so it takes no commands: nothing here can maximise, minimise,
 * raise or close it.
 *
 * [frame] is the window's config. The system keeps the Activity maximised and
 * lets the app do none of what a window manager would, so whatever the config
 * allows is cut down to nothing, and the frame is never the app's to draw.
 */
@Composable
fun rememberActivityWindow(frame: Frame): ActivityWindow {
    val info = LocalWindowInfo.current
    val density = LocalDensity.current
    // Read once here as well as followed below, so the first frame already has the
    // window's own size and focus rather than an empty one.
    val backend = remember { ActivityWindow(stateOf(info, density.density, frame)) }
    LaunchedEffect(info, density, frame) {
        snapshotFlow { stateOf(info, density.density, frame) }.collect { backend.update(it) }
    }
    return backend
}

private fun stateOf(info: WindowInfo, density: Float, frame: Frame) = WindowState(
    width = (info.containerSize.width / density).roundToInt(),
    height = (info.containerSize.height / density).roundToInt(),
    maximized = true,
    minimized = false,
    focused = info.isWindowFocused,
    allowed = allowedBy(frame, WindowCapabilities.Nothing),
    ownFrame = ownFrameAllowedBy(frame, wmLeavesFrame = false),
    ownFrameAllowed = false,
)

/** The Activity's window, see [rememberActivityWindow], with the input the shell feeds it. */
class ActivityWindow internal constructor(initial: WindowState) : WindowBackend {
    private val _state = MutableStateFlow(initial)
    override val state: StateFlow<WindowState> = _state.asStateFlow()
    override val commands: Set<WindowCommand> = emptySet()
    override val input: WindowInputs = WindowInputs()

    internal fun update(next: WindowState) {
        _state.value = next
    }

    override fun run(command: WindowCommand) = Unit

    override fun raise() = Unit

    override fun close() = Unit
}

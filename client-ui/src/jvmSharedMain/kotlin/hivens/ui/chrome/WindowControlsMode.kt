package hivens.ui.chrome

import hivens.widget.api.WindowCapabilities
import kotlinx.serialization.Serializable

/**
 * Whether the caption buttons (minimize / maximize / close) should show. By
 * default they show wherever the window allows any of its actions to its own
 * frame (see [hivens.widget.api.WindowState.allowed], what its config allows cut
 * down to the window manager), and stay hidden where it allows none, since an
 * in-app copy there is clutter. [WindowControlsMode] lets the user force either
 * way. Forced on, each button still needs the window to allow its action, except
 * close, which is always the app's own.
 */
@Serializable
enum class WindowControlsMode { Auto, Show, Hide }

fun WindowControlsMode.resolved(capabilities: WindowCapabilities): Boolean = when (this) {
    WindowControlsMode.Show -> true
    WindowControlsMode.Hide -> false
    WindowControlsMode.Auto -> capabilities.any
}

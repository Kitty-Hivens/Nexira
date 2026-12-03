package dev.hivens.ui.chrome

import dev.hivens.widget.api.WindowCapabilities
import kotlinx.serialization.Serializable

/**
 * Whether the caption buttons (minimize / maximize / close) should show. By
 * default they show where the window wears its own frame and allows any of its
 * actions to it (see [dev.hivens.widget.api.WindowState]), and stay hidden otherwise,
 * since a copy beside the system's buttons, or one with nothing to do, is clutter.
 * [WindowControlsMode] lets the person force either way, whatever the frame:
 * forced on under a window manager that draws no title bar, close is still there.
 * Each button still needs the window to allow its action, except close, which is
 * always the app's own.
 */
@Serializable
enum class WindowControlsMode { Auto, Show, Hide }

fun WindowControlsMode.resolved(capabilities: WindowCapabilities, ownFrame: Boolean): Boolean = when (this) {
    WindowControlsMode.Show -> true
    WindowControlsMode.Hide -> false
    WindowControlsMode.Auto -> ownFrame && capabilities.any
}

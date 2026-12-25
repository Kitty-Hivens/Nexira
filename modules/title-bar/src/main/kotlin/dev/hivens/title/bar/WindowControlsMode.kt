package dev.hivens.title.bar

import dev.hivens.window.api.WindowAllows
import kotlinx.serialization.Serializable

/**
 * Whether the caption buttons (minimize / maximize / close) should show. By
 * default they show where the window wears its own frame and allows any of its
 * actions to it (see [dev.hivens.window.api.WindowState]), and stay hidden otherwise,
 * since a copy beside the system's buttons, or one with nothing to do, is clutter.
 * [WindowControlsMode] lets the person force either way, whatever the frame:
 * forced on under a window manager that draws no title bar, close is still there.
 * Each button still needs the window to allow its action, except close, which is
 * always the app's own. In full screen none of them shows, forced or not: there is no
 * frame to manage, and the system has its own way out.
 */
@Serializable
enum class WindowControlsMode { Auto, Show, Hide }

fun WindowControlsMode.resolved(allows: WindowAllows, ownFrame: Boolean, fullscreen: Boolean): Boolean = !fullscreen && when (this) {
    WindowControlsMode.Show -> true
    WindowControlsMode.Hide -> false
    WindowControlsMode.Auto -> ownFrame && allows.run { movable || resizable || maximizable || minimizable }
}

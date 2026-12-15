package dev.hivens.miniapp

import androidx.compose.runtime.Composable
import dev.hivens.app.windows.AppWindows
import dev.hivens.clipboard.api.Clipboard
import dev.hivens.cursor.api.Cursors
import dev.hivens.draw.api.DrawTargets
import dev.hivens.draw.api.DrawsWith
import dev.hivens.platform.api.Platform
import dev.hivens.platform.api.WindowVisibility
import dev.hivens.textinput.api.TextInput
import dev.hivens.toolkit.compose.ComposeToolkit
import dev.hivens.toolkit.compose.ComposeUi
import dev.hivens.window.api.WindowChrome
import dev.hivens.window.api.WindowSpec
import dev.hivens.window.api.WindowSurface
import dev.hivens.window.api.Windows

/**
 * Opens a window with [content] in it and returns once it is closed.
 *
 * ```
 * fun main() = miniApp("A bench") { Text("hello") }
 * ```
 *
 * On the thread the process started on, which is the only one a windowing system may be called from. No provider is
 * named here: each contract finds its own among what the build brought.
 */
fun miniApp(title: String, minWidth: Int = 760, minHeight: Int = 560, content: @Composable () -> Unit) {
    // First, since it starts the windowing system as it is made and everything else stands on that.
    val platform = Platform.found
    val targets = DrawTargets.found()
    AppWindows(
        platform = platform,
        windows = Windows.found,
        targets = targets,
        toolkit = ComposeToolkit(platform, Cursors.found, Clipboard.found),
        typing = TextInput.found,
    ).run {
        open(
            WindowSpec(
                title = title,
                width = 1600,
                height = 900,
                minWidth = minWidth,
                minHeight = minHeight,
                chrome = WindowChrome.System,
                surface = targets.drawsWith.surface,
                visibility = WindowVisibility.Maximized,
            ),
            ComposeUi(content),
        )
    }
}

private val DrawsWith.surface: WindowSurface
    get() = when (this) {
        DrawsWith.Processor -> WindowSurface.None
        DrawsWith.OpenGL -> WindowSurface.OpenGL
        DrawsWith.Vulkan -> WindowSurface.Vulkan
        DrawsWith.Metal -> WindowSurface.Metal
    }

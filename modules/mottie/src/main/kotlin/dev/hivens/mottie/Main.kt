package dev.hivens.mottie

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
 * Mottie: the launcher in Material 3 Expressive, one piece, over the same modules as the others.
 *
 * It is a module that is the application. An assembly (`apps/mottie-desktop`) names it and brings what answers the contracts it
 * reads, and nothing here names a provider. On the thread the process started on, the only one a windowing system may
 * be called from.
 *
 * The skins, the capes and the accounts are the launcher's own on this machine, and what is done to them here is done:
 * "put on" reaches the server. `NEXIRA_DATA_DIR` names another folder to try things on. The packs of the catalogue are
 * made up so far. `--light` starts in the light scheme and `--open=browse` on the catalogue.
 */
fun main(args: Array<String>) {
    val open = args.firstOrNull { it.startsWith("--open=") }?.substringAfter('=') ?: "wardrobe"
    backend().use { modules ->
        // First, since it starts the windowing system as it is made and everything else stands on that.
        val platform = Platform.found
        val targets = DrawTargets.found()
        AppWindows(platform, Windows.found, targets, ComposeToolkit(platform, Cursors.found, Clipboard.found), TextInput.found).run {
            open(
                WindowSpec(
                    title = "Mottie", width = 1600, height = 900, minWidth = 760, minHeight = 560,
                    chrome = WindowChrome.System, surface = targets.drawsWith.surface, visibility = WindowVisibility.Maximized,
                ),
                ComposeUi { modules.Provide { MottieTheme(startLight = "--light" in args) { Shell(start = open) } } },
            )
        }
    }
}

private val DrawsWith.surface: WindowSurface
    get() = when (this) {
        DrawsWith.Processor -> WindowSurface.None
        DrawsWith.OpenGL -> WindowSurface.OpenGL
        DrawsWith.Vulkan -> WindowSurface.Vulkan
        DrawsWith.Metal -> WindowSurface.Metal
    }

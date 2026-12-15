package dev.hivens.bench.wardrobe

import dev.hivens.app.windows.AppWindows
import dev.hivens.cursor.sdl.SdlCursors
import dev.hivens.draw.gl.GlDrawTargets
import dev.hivens.platform.api.WindowVisibility
import dev.hivens.platform.sdl.SdlPlatform
import dev.hivens.textinput.sdl.SdlTextInput
import dev.hivens.toolkit.compose.ComposeToolkit
import dev.hivens.toolkit.compose.ComposeUi
import dev.hivens.window.api.WindowChrome
import dev.hivens.window.api.WindowSpec
import dev.hivens.window.api.WindowSurface
import dev.hivens.window.sdl.SdlWindows
import java.nio.file.Path
import kotlin.io.path.Path

/**
 * The wardrobe as it could be on a large window, in Material 3 Expressive whole, with the profile as a card over it.
 *
 * ```
 * ./gradlew :dev-tools:wardrobe-bench:run
 * ```
 *
 * It shows the skins of the launcher on this machine and only reads them. `--data=<folder>` names another data
 * folder, `--light` starts in the light scheme. Who is signed in and the balance are made up.
 */
fun main(args: Array<String>) {
    fun given(name: String) = args.firstOrNull { it.startsWith("--$name=") }?.substringAfter('=')
    val data: Path = Path(given("data") ?: System.getenv("NEXIRA_DATA_DIR") ?: "${System.getProperty("user.home")}/.local/share/nexira")
    val looks = readLooks(data)
    val platform = SdlPlatform.start()
    AppWindows(
        platform = platform,
        windows = SdlWindows(platform),
        targets = GlDrawTargets(),
        toolkit = ComposeToolkit(platform, SdlCursors(platform)),
        typing = SdlTextInput(platform),
    ).run {
        open(
            WindowSpec(
                title = "Nexira wardrobe bench",
                width = 1600,
                height = 900,
                minWidth = 760,
                minHeight = 560,
                chrome = WindowChrome.System,
                surface = WindowSurface.OpenGL,
                visibility = WindowVisibility.Maximized,
            ),
            ComposeUi { BenchTheme(startLight = "--light" in args) { WardrobeScreen(looks, openProfile = "--profile" in args) } },
        )
    }
}

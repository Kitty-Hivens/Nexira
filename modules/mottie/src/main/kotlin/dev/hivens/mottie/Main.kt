package dev.hivens.mottie

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import coil3.SingletonImageLoader
import dev.hivens.diagnostics.api.CrashReports
import dev.hivens.app.windows.AppWindows
import dev.hivens.clipboard.api.Clipboard
import dev.hivens.cursor.api.Cursors
import dev.hivens.draw.api.DrawTargets
import dev.hivens.draw.api.DrawsWith
import dev.hivens.launch.JavaRuntimes
import dev.hivens.launcher.bootstrap.LogDirectory
import dev.hivens.launcher.modrinth.ModrinthClient
import dev.hivens.launcher.platform.PlatformPaths
import dev.hivens.app.instance.SingleInstance
import dev.hivens.launcher.smrt.SmrtPackClient
import dev.hivens.platform.api.Platform
import dev.hivens.platform.api.WindowVisibility
import dev.hivens.textinput.api.TextInput
import dev.hivens.toolkit.compose.ComposeToolkit
import dev.hivens.toolkit.compose.ComposeUi
import dev.hivens.window.api.WindowChrome
import dev.hivens.window.api.WindowIcon
import dev.hivens.window.api.WindowSpec
import dev.hivens.window.api.WindowSurface
import dev.hivens.window.api.Windows
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Image
import java.nio.file.Files
import kotlin.system.exitProcess

/**
 * Mottie: the launcher in Material 3 Expressive, one piece, over the same modules as the others.
 *
 * It is a module that is the application. An assembly (`apps/mottie-desktop`) names it and brings what answers the contracts it
 * reads, and nothing here names a provider. On the thread the process started on, the only one a windowing system may
 * be called from.
 *
 * The skins, the capes and the accounts are the launcher's own on this machine, and what is done to them here is done:
 * "put on" reaches the server. `NEXIRA_DATA_DIR` names another folder to try things on. The catalogue is real
 * and installs nothing yet. `--light` starts in the light scheme whatever was set and `--open=browse` on the catalogue.
 */
fun main(args: Array<String>) {
    // Before anything that could ask for a logger: where the log goes is read once, with the first of them.
    LogDirectory.claim()
    val paths = PlatformPaths.system()
    // One launcher over one data folder, whichever of them it is: the one that runs comes to the front, and this one goes.
    Files.createDirectories(paths.dataDir)
    if (!SingleInstance.acquire(paths.dataDir)) return
    val falls = Falls(CrashReports.found).apply { watch() }
    val asked = args.firstOrNull { it.startsWith("--open=") }?.substringAfter('=')
    backend().use { modules ->
        SingletonImageLoader.setSafe { modules.own(Pictures::class).loader }
        modules.makeAhead(Pictures::class, SmrtPackClient::class, ModrinthClient::class)
        // First, since it starts the windowing system as it is made and everything else stands on that.
        val platform = Platform.found
        val targets = DrawTargets.found()
        val application = AppWindows(platform, Windows.found, targets, ComposeToolkit(platform, Cursors.found, Clipboard.found), TextInput.found)
        val kept = Kept(modules.own(PlatformPaths::class).dataDir.resolve("mottie.json"))
        val open = asked ?: kept.opensOn ?: kept.leftOn ?: "wardrobe"
        Desk(application, platform, kept, paths.dataDir).use { desk ->
            // Known only once the window is open, and what is drawn in it begins before that.
            val stands = mutableStateOf<Desk?>(null)
            application.run {
                val content = {
                    ComposeUi {
                        CompositionLocalProvider(LocalDesk provides stands.value) {
                            modules.Provide {
                                MottieTheme(startLight = kept.light || "--light" in args, onLight = kept::light, black = kept.black, scale = kept.scale / 100f) {
                                    Shell(start = open, kept, modules.own(JavaRuntimes::class), modules.own(PlatformPaths::class).dataDir)
                                }
                            }
                        }
                    }
                }
                val window = open(
                    WindowSpec(
                        title = "Mottie", width = 1600, height = 900, minWidth = 760, minHeight = 560,
                        chrome = WindowChrome.System, surface = targets.drawsWith.surface, visibility = WindowVisibility.Maximized, icon = icon(),
                    ),
                    content(),
                    onCloseRequest = { desk.closed() },
                    onCrash = { window, crash -> falls.drawAnew(window, crash, content) },
                )
                desk.stands(window)
                stands.value = desk
            }
        }
    }
    // A client of the network keeps its threads for a minute in case it is asked again, and the process with them.
    exitProcess(0)
}

/** The logo for the window itself, for a desktop that asks the window and not an entry. Drawn from `mottie.svg`. */
internal fun icon(): WindowIcon {
    val logo = Bitmap.makeFromImage(Image.makeFromEncoded(checkNotNull(Words::class.java.getResourceAsStream("/mottie/icon.png")).use { it.readBytes() }))
    return WindowIcon(logo.width, logo.height, IntArray(logo.width * logo.height) { logo.getColor(it % logo.width, it / logo.width) })
}

private val DrawsWith.surface: WindowSurface
    get() = when (this) {
        DrawsWith.Processor -> WindowSurface.None
        DrawsWith.OpenGL -> WindowSurface.OpenGL
        DrawsWith.Vulkan -> WindowSurface.Vulkan
        DrawsWith.Metal -> WindowSurface.Metal
    }

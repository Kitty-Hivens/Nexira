package hivens.ui

import android.content.Context
import hivens.core.io.IconProcessor
import hivens.ui.background.CopiedWallpaperIntake
import hivens.ui.background.WallpaperIntake
import hivens.ui.host.WindowPolicy
import hivens.ui.platform.AndroidIconProcessor
import hivens.ui.widgets.modules.NoWidgetModuleHost
import hivens.ui.widgets.services.MusicPlayerService
import hivens.widget.generated.GeneratedWidgetRegistry
import hivens.launcher.di.LauncherGraph
import hivens.services.Declarations
import java.nio.file.Path

/**
 * What the phone adds to the interface's services, declared into [graph]: its own player behind the widgets, the
 * icon downscaler, a module host that lists nothing until widget modules ship as dex, and
 * a window registry that holds the Activity and refuses a second window.
 */
fun Declarations.androidUi(graph: LauncherGraph, music: MusicPlayerService) {
    uiCore(
        graph = graph,
        builtIn = GeneratedWidgetRegistry,
        moduleHost = { _, _ -> NoWidgetModuleHost },
        windowPolicy = WindowPolicy.Single(ONE_WINDOW),
        // The application's context, which a module reads the system's configuration from.
        platformOffers = listOf(Context::class),
    )
    single<IconProcessor> { AndroidIconProcessor() }
    single<MusicPlayerService> { music }
    // Where a picked wallpaper is taken in: copied, since the document provider's handle is good only for the moment.
    single<WallpaperIntake> { CopiedWallpaperIntake(get<Path>().resolve("background-cache"), get(), get()) }
}

/** What a request for a second window is told on a phone. */
internal const val ONE_WINDOW = "the launcher on a phone is drawn in its one Activity window, and a second window cannot open"

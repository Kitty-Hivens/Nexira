package dev.hivens.ui

import android.content.Context
import dev.hivens.core.io.IconProcessor
import dev.hivens.ui.background.CopiedWallpaperIntake
import dev.hivens.background.api.WallpaperIntake
import dev.hivens.ui.host.WindowPolicy
import dev.hivens.ui.platform.AndroidIconProcessor
import dev.hivens.ui.update.LauncherUpdateHost
import dev.hivens.update.module.UpdateHost
import dev.hivens.launcher.di.DirectChannel
import dev.hivens.ui.widgets.modules.NoWidgetModuleHost
import dev.hivens.ui.widgets.services.MusicPlayerService
import dev.hivens.widget.generated.GeneratedWidgetRegistry
import dev.hivens.launcher.di.LauncherGraph
import dev.hivens.services.Declarations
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
    // The phone is updated through its package until the app starts the launcher from its data directory as well.
    single<UpdateHost> {
        LauncherUpdateHost(
            dataDir = get<Path>(),
            transfers = get(),
            http = get<DirectChannel>().provider,
            platform = ANDROID_PLATFORM,
            platformReason = "the app is updated through its package",
        )
    }
}

/** The platform a release index names a phone's build by: the launcher runs on 64-bit ARM phones only. */
private const val ANDROID_PLATFORM = "android-arm64"

/** What a request for a second window is told on a phone. */
internal const val ONE_WINDOW = "the launcher on a phone is drawn in its one Activity window, and a second window cannot open"

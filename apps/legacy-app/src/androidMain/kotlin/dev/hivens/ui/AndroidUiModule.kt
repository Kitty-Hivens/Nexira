package dev.hivens.ui

import android.content.Context
import dev.hivens.ui.host.WindowPolicy
import dev.hivens.ui.widgets.modules.NoWidgetModuleHost
import dev.hivens.widget.generated.GeneratedWidgetRegistry
import dev.hivens.launcher.di.LauncherGraph
import dev.hivens.services.Declarations

/**
 * What the phone adds to the interface's services, declared into [graph]: a module host that lists nothing until widget modules ship as dex, and
 * a window registry that holds the Activity and refuses a second window.
 */
fun Declarations.androidUi(graph: LauncherGraph) {
    uiCore(
        graph = graph,
        builtIn = GeneratedWidgetRegistry,
        moduleHost = { _, _ -> NoWidgetModuleHost },
        windowPolicy = WindowPolicy.Single(ONE_WINDOW),
        // The application's context, which a module reads the system's configuration from.
        platformOffers = listOf(Context::class),
    )
}

/** What a request for a second window is told on a phone. */
internal const val ONE_WINDOW = "the launcher on a phone is drawn in its one Activity window, and a second window cannot open"

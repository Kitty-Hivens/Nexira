package hivens.ui.screens

import hivens.ui.widgets.Sources
import hivens.widget.api.WidgetDataRegistry
import hivens.widget.api.flowSource
import kotlinx.coroutines.flow.MutableStateFlow
import hivens.launcher.di.LauncherGraph

/**
 * [into] answering the screens of packs made from [application], a test's own graph of what the screen it draws takes,
 * the way the host answers them: through [Sources.PackScreens].
 */
internal fun packScreensFrom(application: LauncherGraph, into: WidgetDataRegistry = WidgetDataRegistry()): WidgetDataRegistry =
    into.apply {
        // A registry a test shares across its scenes answers the screens of the first.
        if (declarationOf(Sources.PackScreens.id) == null) register(Sources.PackScreens, flowSource(MutableStateFlow(PackScreens { application.app.hostServices.get(it) })))
    }

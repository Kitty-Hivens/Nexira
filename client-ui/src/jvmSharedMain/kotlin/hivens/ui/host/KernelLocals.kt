package hivens.ui.host

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import hivens.ui.widgets.NxMapControls
import hivens.ui.widgets.NxViewportScrollbar
import hivens.ui.widgets.PlayedWidgetEntrance
import hivens.ui.widgets.WidgetSurfaces
import hivens.ui.host.previews.HostWidgetPreviewer
import hivens.ui.widgets.modules.WidgetModules
import hivens.ui.widgets.state.WidgetStateStore
import hivens.widget.api.LocalMapControls
import hivens.widget.api.LocalScope
import hivens.widget.api.LocalViewportScrollbar
import hivens.widget.api.LocalWidgetCommandRegistry
import hivens.widget.api.LocalWidgetDataRegistry
import hivens.widget.api.LocalWidgetEntrance
import hivens.widget.api.LocalWidgetPreviewer
import hivens.widget.api.LocalWidgetRegistry
import hivens.widget.api.LocalWidgetServiceRegistry
import hivens.widget.api.LocalWidgetStateHost
import hivens.widget.api.LocalWidgetSurfaceRenderer
import hivens.widget.api.WidgetCommandRegistry
import hivens.widget.api.WidgetDataRegistry
import hivens.widget.api.WidgetScope
import hivens.widget.api.WidgetServiceRegistry
import org.koin.compose.koinInject
import hivens.widget.api.LocalLevelHost
import hivens.widget.api.LevelHostDecorator
import hivens.ui.widgets.LevelHost

/**
 * What every window of the launcher hands the widgets it draws, whatever it shows: the widgets that exist, the
 * registries of the keys, the app level, the state a widget keeps, and how a widget's plane, its arrival, a scrollbar,
 * a map's controls and a gallery's pictures are drawn. The arrangement is the document's, which the composition drawn provides. Read from the launcher's graph, so a window drawn inside it
 * needs nothing else to draw a widget. One place, so a window that draws widgets cannot leave one of them out.
 */
@Composable
fun KernelLocals(content: @Composable () -> Unit) {
    val widgetModules: WidgetModules = koinInject()
    val services: WidgetServiceRegistry = koinInject()
    val data: WidgetDataRegistry = koinInject()
    val commands: WidgetCommandRegistry = koinInject()
    val app: WidgetScope = koinInject()
    val state: WidgetStateStore = koinInject()
    // The registry as it is now. A module switched on or off, or the folder read again,
    // is a new value here and a whole-tree recomposition, which is what a change to the
    // set of widgets that exist is.
    val modules by widgetModules.state.collectAsState()
    CompositionLocalProvider(
        LocalWidgetRegistry        provides modules.registry,
        LocalWidgetServiceRegistry provides services,
        LocalWidgetDataRegistry    provides data,
        LocalScope                 provides app,
        LocalWidgetCommandRegistry provides commands,
        LocalWidgetStateHost       provides state,
        LocalWidgetSurfaceRenderer provides WidgetSurfaces,
        LocalWidgetEntrance        provides PlayedWidgetEntrance,
        LocalViewportScrollbar     provides NxViewportScrollbar,
        LocalMapControls           provides NxMapControls,
        LocalWidgetPreviewer       provides HostWidgetPreviewer,
        // A level a widget opens is drawn with its Koin scope around it, as every level the host opens is.
        LocalLevelHost             provides LauncherLevelHost,
        content = content,
    )
}

/** The host's [LocalLevelHost]: a level with what the launcher keeps per level, its Koin scope, around it. */
private val LauncherLevelHost: LevelHostDecorator = { level, content -> LevelHost(level, content) }

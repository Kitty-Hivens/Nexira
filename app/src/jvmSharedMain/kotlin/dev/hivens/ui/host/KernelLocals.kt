package dev.hivens.ui.host

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import dev.hivens.ui.widgets.NxMapControls
import dev.hivens.ui.widgets.NxViewportScrollbar
import dev.hivens.ui.widgets.PlayedWidgetEntrance
import dev.hivens.ui.widgets.WidgetSurfaces
import dev.hivens.ui.host.previews.HostWidgetPreviewer
import dev.hivens.ui.widgets.modules.WidgetModules
import dev.hivens.ui.widgets.state.WidgetStateStore
import dev.hivens.widget.api.LocalMapControls
import dev.hivens.widget.api.LocalScope
import dev.hivens.widget.api.LocalViewportScrollbar
import dev.hivens.widget.api.LocalWidgetCommandRegistry
import dev.hivens.widget.api.LocalWidgetDataRegistry
import dev.hivens.widget.api.LocalWidgetEntrance
import dev.hivens.widget.api.LocalWidgetPreviewer
import dev.hivens.widget.api.LocalWidgetRegistry
import dev.hivens.widget.api.LocalWidgetServiceRegistry
import dev.hivens.widget.api.LocalWidgetStateHost
import dev.hivens.widget.api.LocalWidgetSurfaceRenderer
import dev.hivens.widget.api.WidgetCommandRegistry
import dev.hivens.widget.api.WidgetDataRegistry
import dev.hivens.widget.api.WidgetScope
import dev.hivens.widget.api.WidgetServiceRegistry
import dev.hivens.widget.api.LocalLevelHost
import dev.hivens.widget.api.LevelHostDecorator
import dev.hivens.ui.widgets.LevelHost

/**
 * What every window of the launcher hands the widgets it draws, whatever it shows: the widgets that exist, the
 * registries of the keys, the app level, the state a widget keeps, and how a widget's plane, its arrival, a scrollbar,
 * a map's controls and a gallery's pictures are drawn. The arrangement is the document's, which the composition drawn provides. Read from the launcher's graph, so a window drawn inside it
 * needs nothing else to draw a widget. One place, so a window that draws widgets cannot leave one of them out.
 */
@Composable
fun KernelLocals(content: @Composable () -> Unit) {
    val widgetModules: WidgetModules = hostService()
    val services: WidgetServiceRegistry = hostService()
    val data: WidgetDataRegistry = hostService()
    val commands: WidgetCommandRegistry = hostService()
    val app: WidgetScope = hostService()
    val state: WidgetStateStore = hostService()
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
        // A level a widget opens is drawn as every level the host opens is.
        LocalLevelHost             provides LauncherLevelHost,
        content = content,
    )
}

/** The host's [LocalLevelHost]: a level drawn as the launcher draws its own. */
private val LauncherLevelHost: LevelHostDecorator = { level, content -> LevelHost(level, content) }

package hivens.ui.platform

import androidx.compose.runtime.Composable
import hivens.system.api.HostActions
import hivens.system.api.HostSystemKeys
import hivens.system.api.NoHostActions
import hivens.widget.api.rememberScopedSource
import hivens.widget.api.valueOrNull

/** The host's actions, or [NoHostActions] where the host offers none or nothing answers [HostSystemKeys.Actions]. */
@Composable
fun rememberHostActions(): HostActions = rememberScopedSource(HostSystemKeys.Actions).valueOrNull() ?: NoHostActions

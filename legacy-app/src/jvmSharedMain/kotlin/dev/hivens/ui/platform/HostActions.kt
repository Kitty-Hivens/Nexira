package dev.hivens.ui.platform

import androidx.compose.runtime.Composable
import dev.hivens.system.api.HostActions
import dev.hivens.system.api.HostSystemKeys
import dev.hivens.system.api.NoHostActions
import dev.hivens.widget.api.rememberScopedSource
import dev.hivens.widget.api.valueOrNull

/** The host's actions, or [NoHostActions] where the host offers none or nothing answers [HostSystemKeys.Actions]. */
@Composable
fun rememberHostActions(): HostActions = rememberScopedSource(HostSystemKeys.Actions).valueOrNull() ?: NoHostActions

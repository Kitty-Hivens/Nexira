package dev.hivens.notices.nx

import androidx.compose.runtime.Composable
import dev.hivens.notices.api.NoticesKeys
import dev.hivens.scope.LocalScope
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.widget.model.Widget

/** The notices posted, stacked over the window and aged out. */
@Widget(id = "notifications.stack", displayName = "widget.notifications.stack", enter = "none")
@Composable
fun NotificationStackWidget() {
    val notices = rememberScopedSource(NoticesKeys.Board).valueOrNull() ?: return
    val settings = rememberScopedSource(NoticesNxKeys.Settings).valueOrNull()
    val here = LocalScope.current
    NotificationStack(notices, muted = settings?.doNotDisturb == true, run = { call -> here?.runCall(call) })
}

package dev.hivens.notices.nx

import androidx.compose.runtime.Composable
import dev.hivens.notices.api.NoticesKeys
import dev.hivens.widget.api.rememberScopedSource
import dev.hivens.widget.api.valueOrNull
import dev.hivens.widget.model.Widget

/** The notices posted, stacked over the window and aged out. */
@Widget(id = "notifications.stack", displayName = "widget.notifications.stack", enter = "none")
@Composable
fun NotificationStackWidget() {
    val notices = rememberScopedSource(NoticesKeys.Board).valueOrNull() ?: return
    NotificationStack(notices)
}

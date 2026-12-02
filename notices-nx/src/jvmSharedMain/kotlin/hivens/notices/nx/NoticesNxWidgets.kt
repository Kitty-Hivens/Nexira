package hivens.notices.nx

import androidx.compose.runtime.Composable
import hivens.notices.api.NoticesKeys
import hivens.widget.api.rememberScopedSource
import hivens.widget.api.valueOrNull
import hivens.widget.model.Widget

/** The notices posted, stacked over the window and aged out. */
@Widget(id = "notifications.stack", displayName = "widget.notifications.stack", enter = "none")
@Composable
fun NotificationStackWidget() {
    val notices = rememberScopedSource(NoticesKeys.Board).valueOrNull() ?: return
    NotificationStack(notices)
}

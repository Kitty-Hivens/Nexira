package hivens.ui.widgets.residents

import androidx.compose.runtime.Composable
import hivens.ui.components.UpdateManager
import hivens.ui.legacy.RetiredClientsHost
import hivens.widget.model.Widget

/** The launcher's own update: the check on the way up and while it runs, and the dialog that offers it. */
@Widget(id = "update.manager", displayName = "widget.update.manager", enter = "none")
@Composable
fun UpdateManagerWidget() = UpdateManager()

/** What the retired server path left on disk, when the person asks the reminder to show it. */
@Widget(id = "legacy.retired.clients", displayName = "widget.legacy.retired.clients", enter = "none")
@Composable
fun RetiredClientsWidget() = RetiredClientsHost()

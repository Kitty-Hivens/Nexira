package dev.hivens.ui.widgets.residents

import androidx.compose.runtime.Composable
import dev.hivens.ui.legacy.RetiredClientsHost
import dev.hivens.widget.model.Widget

/** What the retired server path left on disk, when the person asks the reminder to show it. */
@Widget(id = "legacy.retired.clients", displayName = "widget.legacy.retired.clients", enter = "none")
@Composable
fun RetiredClientsWidget() = RetiredClientsHost()

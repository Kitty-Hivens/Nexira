package dev.hivens.console.page

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import dev.hivens.console.api.ConsoleKeys
import dev.hivens.scope.rememberCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.rememberSource
import dev.hivens.scope.valueOrNull
import dev.hivens.widget.model.Widget

// The console's own config. What it is drawn on is its window's, or its layer's on a phone, neither of which leaves room at
// the sides.
@Widget(id = "screen.console", enter = "none", removable = false)
@Composable
fun ConsoleScreenWidget() {
    val settings by rememberSource(ConsoleKeys.Settings)
    val update = rememberCommand(ConsoleKeys.UpdateSettings)
    val console = rememberScopedSource(ConsoleKeys.Console).valueOrNull() ?: return
    ConsoleContent(settings = settings, onSettingsChange = update, gameConsole = console, side = 12.dp)
}

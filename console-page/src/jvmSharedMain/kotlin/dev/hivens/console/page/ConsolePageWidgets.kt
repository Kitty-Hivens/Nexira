package dev.hivens.console.page

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import dev.hivens.console.api.ConsoleKeys
import dev.hivens.widget.api.rememberCommand
import dev.hivens.widget.api.rememberScopedSource
import dev.hivens.widget.api.rememberSource
import dev.hivens.widget.api.valueOrNull
import dev.hivens.widget.model.Widget

// The console's own config. What it is drawn on is its window's, or its layer's on a phone.
@Widget(id = "screen.console", enter = "none", removable = false)
@Composable
fun ConsoleScreenWidget() {
    val settings by rememberSource(ConsoleKeys.Settings)
    val update = rememberCommand(ConsoleKeys.UpdateSettings)
    val console = rememberScopedSource(ConsoleKeys.Console).valueOrNull() ?: return
    ConsoleContent(settings = settings, onSettingsChange = update, gameConsole = console)
}

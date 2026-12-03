package dev.hivens.ui.widgets

import dev.hivens.widget.model.CommandKey

/**
 * The host's own commands, the write side of [Sources]: what only the host's own surfaces fire. Every command a module
 * may fire is in an API, see [Sources].
 */
internal object Commands {
    /** Shows or hides the developer overlay. Answered only on a build that has one. */
    val ToggleDebugOverlay = CommandKey<Unit>("debug.overlay.toggle")
}

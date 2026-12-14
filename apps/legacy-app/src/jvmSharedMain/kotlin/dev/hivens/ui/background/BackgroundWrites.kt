package dev.hivens.ui.background

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.time.Duration.Companion.milliseconds

/**
 * Writes the background settings a moment after they settle, off the interface's thread, for the whole run of the
 * process whatever the interface draws. A slider fires per tick, and a write per tick both janks the drag and multiplies
 * the writes. The manager flushes whatever is still unwritten at shutdown, so a quit or a crash inside the wait keeps
 * the last value.
 */
class BackgroundWrites(private val manager: BackgroundManager) {
    @OptIn(FlowPreview::class)
    fun start(scope: CoroutineScope) {
        scope.launch {
            manager.settings.drop(1).debounce(SETTLE).collect { withContext(Dispatchers.IO) { manager.flush() } }
        }
    }

    private companion object {
        val SETTLE = 300.milliseconds
    }
}

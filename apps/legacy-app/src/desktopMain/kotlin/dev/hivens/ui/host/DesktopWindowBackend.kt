package dev.hivens.ui.host

import dev.hivens.platform.api.Platform
import dev.hivens.window.api.Window
import dev.hivens.window.input.api.WindowInputs
import kotlin.coroutines.EmptyCoroutineContext

/**
 * A desktop window as the host sees it. [onRaise] and [onClose] are what each means to this window: the main one comes back
 * from the tray and may hide instead of going. Both run on the platform's thread, whoever asks.
 */
class DesktopWindowBackend(
    override val window: Window,
    private val platform: Platform,
    private val onClose: () -> Unit,
    private val onRaise: () -> Unit = { window.raise() },
    override val input: WindowInputs? = null,
) : WindowBackend {

    override fun raise() = onPlatform(onRaise)

    override fun close() = onPlatform(onClose)

    private fun onPlatform(block: () -> Unit) {
        if (platform.onMain()) block() else platform.main.dispatch(EmptyCoroutineContext) { block() }
    }
}

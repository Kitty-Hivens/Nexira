package dev.hivens.tray

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import java.io.InputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds

/** A window put away into a tray is never left where nothing on the desktop can bring it back. */
@OptIn(ExperimentalCoroutinesApi::class)
class BringBackTest {

    private class Panel : TrayController {
        val icon = MutableStateFlow(true)
        override val shown: StateFlow<Boolean> = icon
        override val canBeReady: Boolean get() = isSupported
        override var onShowWindow: (() -> Unit)? = null
        override var onShowConsole: (() -> Unit)? = null
        override var onExit: (() -> Unit)? = null
        override fun init(iconStream: InputStream, strings: TrayStrings, appName: String) = Unit
        override fun updateStrings(strings: TrayStrings) = Unit
        override fun setGameStatus(running: Boolean, serverName: String?) = Unit
        override fun shutdown() = Unit
    }

    private val panel = Panel()
    private val away = MutableStateFlow(false)
    private var backs = 0

    private fun TestScope.watch() {
        backgroundScope.launch { panel.bringBack(away, grace = 10.seconds) { backs++; away.value = false } }
        runCurrent()
    }

    @Test
    fun `a window put away comes back once the panel has been gone for longer than a restart`() = runTest {
        watch()
        away.value = true
        advanceTimeBy(60.seconds)
        assertEquals(0, backs, "the icon is there to bring it back by")
        panel.icon.value = false
        advanceTimeBy(9.seconds)
        assertEquals(0, backs)
        advanceTimeBy(2.seconds)
        assertEquals(1, backs)
        advanceTimeBy(60.seconds)
        assertEquals(1, backs, "once")
    }

    @Test
    fun `a panel that restarts leaves the window where it was put`() = runTest {
        watch()
        away.value = true
        panel.icon.value = false
        advanceTimeBy(5.seconds)
        panel.icon.value = true
        advanceTimeBy(60.seconds)
        assertEquals(0, backs)
    }

    @Test
    fun `a window on the desktop is left alone by a panel that goes`() = runTest {
        watch()
        panel.icon.value = false
        advanceTimeBy(60.seconds)
        assertEquals(0, backs)
    }
}

package dev.hivens.window.sdl

import dev.hivens.platform.api.Display
import dev.hivens.platform.api.FrameListener
import dev.hivens.platform.api.Platform
import dev.hivens.platform.api.PlatformListener
import dev.hivens.platform.api.PlatformSubscription
import kotlinx.coroutines.CoroutineDispatcher
import kotlin.coroutines.CoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals

/** When a command on a window reaches the windowing system, checked without one. */
class WindowCommandTest {

    private val platform = QueuedPlatform()
    private var closed = false
    private var ran = 0

    private fun command() = platform.command({ closed }) { ran++ }

    @Test
    fun `a command from the platform's own thread runs at once`() {
        platform.here = true
        command()
        assertEquals(1, ran)
    }

    @Test
    fun `a command from another thread runs on the next pass`() {
        command()
        assertEquals(0, ran)
        platform.pass()
        assertEquals(1, ran)
    }

    @Test
    fun `a command handed over before the window closed does not touch it afterwards`() {
        command()
        closed = true
        platform.pass()
        assertEquals(0, ran)
    }
}

private class QueuedPlatform : Platform {

    private val queued = ArrayDeque<Runnable>()

    var here = false

    fun pass() {
        while (queued.isNotEmpty()) queued.removeFirst().run()
    }

    override val main: CoroutineDispatcher = object : CoroutineDispatcher() {
        override fun dispatch(context: CoroutineContext, block: Runnable) {
            queued += block
        }
    }

    override fun onMain(): Boolean = here
    override fun displays(): List<Display> = emptyList()
    override fun listen(listener: PlatformListener) = PlatformSubscription {}
    override fun onFrame(listener: FrameListener) = PlatformSubscription {}
    override fun invalidate() = Unit
    override fun run() = Unit
    override fun stop() = Unit
}

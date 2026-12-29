package dev.hivens.main.dispatcher

import dev.hivens.platform.api.Display
import dev.hivens.platform.api.FrameListener
import dev.hivens.platform.api.Platform
import dev.hivens.platform.api.PlatformListener
import dev.hivens.platform.api.PlatformSubscription
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

class PlatformMainDispatcherTest {

    private val executor = Executors.newSingleThreadExecutor { Thread(it, "platform-main") }

    /** A platform whose main thread is one executor thread. */
    private inner class OneThread : Platform {
        override val main: CoroutineDispatcher = executor.asCoroutineDispatcher()
        override fun onMain(): Boolean = Thread.currentThread().name.startsWith("platform-main")
        override fun displays(): List<Display> = emptyList()
        override fun listen(listener: PlatformListener) = PlatformSubscription {}
        override fun onFrame(listener: FrameListener) = PlatformSubscription {}
        override fun invalidate() = Unit
        override fun run() = Unit
        override fun stop() = Unit
    }

    @AfterTest
    fun stop() {
        executor.shutdownNow()
    }

    @Test
    fun `kotlinx takes this factory for Dispatchers Main`() {
        assertEquals("Dispatchers.Main (Platform.main)", Dispatchers.Main.toString())
    }

    @Test
    fun `work sent to the dispatcher runs on the platform's thread`() = runBlocking {
        val dispatcher = PlatformMainDispatcher({ OneThread() })
        assertTrue(withContext(dispatcher) { Thread.currentThread().name }.startsWith("platform-main"))
    }

    @Test
    fun `the immediate dispatcher runs in place on the platform's thread and dispatches from anywhere else`() = runBlocking {
        val platform = OneThread()
        val immediate = PlatformMainDispatcher({ platform }).immediate
        assertTrue(immediate.isDispatchNeeded(coroutineContext))
        assertFalse(withContext(platform.main) { immediate.isDispatchNeeded(coroutineContext) })
        assertSame(immediate, immediate.immediate)
    }

    @Test
    fun `the platform is not asked for until the first dispatch`() {
        var asked = 0
        val dispatcher = PlatformMainDispatcher({ asked++; OneThread() })
        dispatcher.immediate
        dispatcher.toString()
        assertEquals(0, asked)
        runBlocking { withContext(dispatcher) { } }
        assertEquals(1, asked)
    }
}

package dev.hivens.platform.sdl

import java.util.concurrent.CountDownLatch
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.Tag

/**
 * A loop with nothing to draw sleeps on the event queue, and work handed to it from another thread has to end that
 * sleep. Where it does not, everything still works and arrives late: the loop looks round on its own four times a
 * second, so an animation fed from another thread draws at two or three frames a second, and moving the pointer
 * hides it, since every move is an event of its own.
 */
@Tag("integration")
class WakeTest {

    @Test
    fun `work from another thread ends the sleep instead of waiting it out`() {
        val made = SynchronousQueue<SdlPlatform>()
        val loop = thread(name = "sdl-loop") {
            // Made and run on one thread, which is the system's rule.
            val platform = SdlPlatform()
            made.put(platform)
            platform.run()
        }
        val platform = assertNotNull(made.poll(30, TimeUnit.SECONDS), "the windowing system did not start")
        try {
            val waits = (1..9).map {
                // Long enough for the loop to be asleep again, and far short of the sleep itself.
                Thread.sleep(40)
                val ran = CountDownLatch(1)
                val asked = System.nanoTime()
                platform.main.dispatch(EmptyCoroutineContext) { ran.countDown() }
                assertTrue(ran.await(5, TimeUnit.SECONDS), "the work never ran")
                (System.nanoTime() - asked) / 1_000_000
            }.sorted()
            assertTrue(waits[4] < 100, "work waited $waits ms, which is the loop sleeping through it")
        } finally {
            platform.stop()
            loop.join(5_000)
        }
    }
}

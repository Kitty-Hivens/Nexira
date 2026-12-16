package dev.hivens.toolkit.compose

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onLayoutRectChanged
import androidx.compose.ui.unit.dp
import dev.hivens.platform.api.Platform
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.coroutines.CoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.jupiter.api.Tag

/**
 * Compose has work of its own that it puts off, and on a desktop it puts it off onto the AWT event thread. Here the
 * tree is laid out on the platform's thread, so that work has to be brought back to it: what it does is sort out the
 * list of where every node is, and a layout under way is writing into the same list.
 */
@Tag("integration")
class OneThreadTest {

    @Test
    fun `what compose puts off is run on the platform's thread`() = onLoop { platform, loop ->
        val ranOn = CompletableFuture<Thread>()
        val root = loop.run {
            ComposeToolkit(platform).open(
                FakeWindow(width = 40, height = 20),
                RasterTarget(40, 20),
                ComposeUi {
                    Box(
                        Modifier.fillMaxSize().onLayoutRectChanged(throttleMillis = 0, debounceMillis = 40) {
                            ranOn.complete(Thread.currentThread())
                        },
                    )
                },
            ).also { it.draw(0L) }
        }
        try {
            assertEquals(loop.thread, ranOn.get(5, TimeUnit.SECONDS), "compose ran what it had put off beside the thread that lays out")
        } finally {
            loop.run { root.close() }
        }
    }

    /** The fault itself: a layout longer than the sixteen milliseconds the work is put off by, with nodes coming and going. */
    @Test
    fun `a layout that takes long keeps track of every node`() = onLoop { platform, loop ->
        var round by mutableIntStateOf(0)
        val root = loop.run {
            ComposeToolkit(platform).open(
                FakeWindow(width = 400, height = 4000),
                RasterTarget(400, 4000),
                ComposeUi {
                    Column(Modifier.fillMaxSize()) {
                        repeat(GROUPS) { group ->
                            // Half of them new in every round, so the list has both gaps to close and entries to take.
                            key(if (group % 2 == 0) group else group + round * GROUPS) {
                                Column(Modifier.slowToPlace(round)) { repeat(NODES) { Box(Modifier.size(1.dp)) } }
                            }
                        }
                    }
                },
            )
        }
        try {
            repeat(ROUNDS) { at ->
                loop.run {
                    round = at
                    root.draw(at * 16_000_000L)
                }
            }
        } finally {
            loop.run { root.close() }
        }
    }

    /** An answer off the network, which is all that happens: no pointer moves and nothing on the screen is animated. */
    @Test
    fun `what another thread wrote is asked a frame for`() {
        val stand = FakePlatform()
        val answer = MutableStateFlow("asking")
        var drawn = ""
        Loop().use { loop ->
            val root = loop.run {
                ComposeToolkit(LoopPlatform(loop, stand)).open(FakeWindow(width = 40, height = 20), RasterTarget(40, 20), ComposeUi { drawn = answer.collectAsState().value })
            }
            try {
                repeat(5) { at -> loop.run { root.draw(at * 16_000_000L) }; Thread.sleep(20) }
                assertEquals("asking", drawn)
                val before = stand.invalidations
                Thread.sleep(100)
                assertEquals(before, stand.invalidations, "a tree nothing happens in asks for frames")

                answer.value = "answered"
                val until = System.nanoTime() + 2_000_000_000L
                while (stand.invalidations == before && System.nanoTime() < until) Thread.sleep(5)
                assertTrue(stand.invalidations > before, "nobody asked for the frame that shows it")
                loop.run { root.draw(200_000_000L) }
                assertEquals("answered", drawn)
            } finally {
                loop.run { root.close() }
            }
        }
    }

    /** Whoever runs the window has to hear of it, or the window keeps a picture that answers nothing. */
    @Test
    fun `what a recomposition or an effect throws comes out of a frame`() = onLoop { platform, loop ->
        for (inEffect in listOf(false, true)) {
            var broken by mutableStateOf(false)
            val root = loop.run {
                ComposeToolkit(platform).open(FakeWindow(width = 40, height = 20), RasterTarget(40, 20), ComposeUi {
                    if (inEffect) LaunchedEffect(broken) { if (broken) error("in an effect") } else if (broken) error("in a recomposition")
                })
            }
            try {
                loop.run { root.draw(0L) }
                loop.run { broken = true }
                val thrown = (1..50).firstNotNullOfOrNull { at ->
                    Thread.sleep(5)
                    runCatching { loop.run { root.draw(at * 16_000_000L) } }.exceptionOrNull()
                }
                assertEquals(if (inEffect) "in an effect" else "in a recomposition", thrown?.message)
            } finally {
                loop.run { root.close() }
            }
        }
    }

    private fun Modifier.slowToPlace(round: Int): Modifier = layout { measurable, constraints ->
        val placed = measurable.measure(constraints)
        layout(placed.width, placed.height) {
            val until = System.nanoTime() + SLOW_NANOS
            while (System.nanoTime() < until) Thread.onSpinWait()
            placed.place(round % 2, 0)
        }
    }

    private fun onLoop(body: (Platform, Loop) -> Unit) {
        Loop().use { body(LoopPlatform(it), it) }
    }

    private companion object {
        const val GROUPS = 40
        const val NODES = 40
        const val ROUNDS = 60
        const val SLOW_NANOS = 1_000_000L
    }
}

/** One thread with a queue, which is what a platform's pump is to everything that hands it work. */
private class Loop : AutoCloseable {
    lateinit var thread: Thread
        private set

    private val queue = Executors.newSingleThreadExecutor { work -> Thread(work, "platform-loop").also { thread = it } }

    fun post(block: Runnable) = queue.execute(block)

    fun <T> run(block: () -> T): T = try {
        queue.submit(block).get(60, TimeUnit.SECONDS)
    } catch (failed: ExecutionException) {
        throw failed.cause ?: failed
    }

    override fun close() {
        queue.shutdownNow()
    }
}

private class LoopPlatform(private val loop: Loop, private val stand: FakePlatform = FakePlatform()) : Platform by stand {
    override val main: CoroutineDispatcher = object : CoroutineDispatcher() {
        override fun isDispatchNeeded(context: CoroutineContext): Boolean = !onMain()
        override fun dispatch(context: CoroutineContext, block: Runnable) = loop.post(block)
    }

    override fun onMain(): Boolean = Thread.currentThread() === loop.thread
}

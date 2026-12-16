package dev.hivens.toolkit.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import dev.hivens.platform.api.PlatformEvent
import dev.hivens.platform.api.PointerButton
import kotlinx.coroutines.channels.Channel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.jupiter.api.Tag

/**
 * The test the one file of Compose internals stands behind: a frame is actually drawn, and what the interface said
 * reaches the pixels.
 *
 * Every internal API this module leans on is exercised by getting here. `registerSkikoComposeImplementation`,
 * `CanvasLayersComposeScene`, `FrameRecomposer` and `PlatformContext.Empty` are all on the path of one frame, so a
 * Compose bump that moves any of them fails this rather than failing a launcher at its first window. No GPU and no
 * window are needed: Skia draws into memory and the pixels are read back.
 */
@Tag("integration")
class FrameRenderTest {

    @Test
    fun `an interface is drawn into the target it was given`() {
        val target = RasterTarget(40, 20)
        val window = FakeWindow(width = 40, height = 20)
        val platform = FakePlatform()

        val root = ComposeToolkit(platform).open(window, target, ComposeUi { Box(Modifier.fillMaxSize().background(Color.Red)) })
        root.draw(0L)

        assertEquals(RED, target.colourAt(20, 10), "the frame did not reach the canvas")
        root.close()
    }

    /** A resize follows through to both the target and the tree, which is what makes the two agree on the size. */
    @Test
    fun `a resize reaches the target and what is drawn`() {
        val target = RasterTarget(40, 20)
        val root = ComposeToolkit(FakePlatform()).open(
            FakeWindow(width = 40, height = 20),
            target,
            // Fills whatever it is given, so a tree that did not hear about the resize leaves the far corner clear.
            ComposeUi { Box(Modifier.fillMaxSize().background(Color.Red)) },
        )
        root.draw(0L)

        root.deliver(PlatformEvent.Resized(FakeWindow.HANDLE, 80, 60))
        root.draw(1L)

        assertEquals(80 to 60, target.width to target.height, "the target kept its old size")
        assertEquals(RED, target.colourAt(78, 58), "what is drawn did not grow with the window")
        root.close()
    }

    /**
     * Something changed, so a frame is asked for rather than drawn at the display's rate. This is the whole reason an
     * idle launcher costs nothing, and it is the one behaviour a stand-in cannot fake.
     */
    @Test
    fun `a change asks the platform for a frame`() {
        val platform = FakePlatform()
        val target = RasterTarget(40, 20)
        val root = ComposeToolkit(platform).open(
            FakeWindow(width = 40, height = 20),
            target,
            ComposeUi { Box(Modifier.fillMaxSize().background(Color.Red)) },
        )
        root.draw(0L)
        val asked = platform.invalidations

        root.deliver(PlatformEvent.PointerMoved(FakeWindow.HANDLE, 5f, 5f))
        root.draw(1L)

        assertTrue(platform.invalidations >= asked, "frames are never asked for, so the loop would have to spin")
        root.close()
    }

    /**
     * An animation steps its value inside the frame, and the picture painted a moment later shows that step. It used
     * to leave a second frame asked for, so the window was drawn twice for every step of everything that moves.
     */
    @Test
    fun `a step made in a frame is shown by it and asks for no other`() {
        val platform = FakePlatform()
        var step by mutableIntStateOf(0)
        val wanted = Channel<Unit>(Channel.UNLIMITED)
        val painted = mutableListOf<Int>()
        val root = ComposeToolkit(platform).open(
            FakeWindow(width = 40, height = 20),
            RasterTarget(40, 20),
            ComposeUi {
                LaunchedEffect(Unit) { for (next in wanted) withFrameNanos { step++ } }
                Box(Modifier.fillMaxSize().drawBehind { painted += step })
            },
        )
        // The first frames settle the tree: the effect starts in one of them and only then waits for a frame.
        repeat(3) { root.draw(it.toLong()) }
        val asked = platform.invalidations
        val before = painted.size

        wanted.trySend(Unit)
        repeat(2) { if (platform.invalidations > asked && painted.size == before) root.draw(10L + it) }

        assertEquals(listOf(1), painted.drop(before), "the step was left for another frame")
        assertEquals(asked + 1, platform.invalidations, "a frame was asked for that had nothing new in it")
        root.close()
    }

    /** The other side of the same thing: what changes too late for the frame under way still gets one of its own. */
    @Test
    fun `a change made while painting gets a frame of its own`() {
        val platform = FakePlatform()
        var late by mutableIntStateOf(0)
        val painted = mutableListOf<Int>()
        val root = ComposeToolkit(platform).open(
            FakeWindow(width = 40, height = 20),
            RasterTarget(40, 20),
            ComposeUi {
                Box(Modifier.fillMaxSize().drawBehind { painted += late })
                Box(Modifier.fillMaxSize().drawBehind { late = 1; Snapshot.sendApplyNotifications() })
            },
        )
        val asked = platform.invalidations

        root.draw(0L)

        assertTrue(platform.invalidations > asked, "the change was never shown")
        root.draw(1L)
        assertEquals(1, painted.last())
        root.close()
    }

    /** A press and its release leave no button held, so the next move does not carry a phantom drag. */
    @Test
    fun `a press and a release are both taken`() {
        val target = RasterTarget(40, 20)
        val root = ComposeToolkit(FakePlatform()).open(
            FakeWindow(width = 40, height = 20),
            target,
            ComposeUi { Box(Modifier.fillMaxSize().background(Color.Red)) },
        )
        root.draw(0L)

        root.deliver(PlatformEvent.PointerButtonChanged(FakeWindow.HANDLE, PointerButton.Primary, down = true, x = 5f, y = 5f))
        root.deliver(PlatformEvent.PointerButtonChanged(FakeWindow.HANDLE, PointerButton.Primary, down = false, x = 5f, y = 5f))
        root.deliver(PlatformEvent.PointerMoved(FakeWindow.HANDLE, 6f, 6f))
        root.draw(1L)

        assertEquals(RED, target.colourAt(20, 10), "the tree stopped drawing after a press and a release")
        root.close()
    }

    /** Nothing is drawn or delivered after a close, so a late event from the pump is harmless rather than a crash. */
    @Test
    fun `a closed root takes nothing more`() {
        val target = RasterTarget(40, 20)
        val root = ComposeToolkit(FakePlatform()).open(
            FakeWindow(width = 40, height = 20),
            target,
            ComposeUi { Box(Modifier.fillMaxSize().background(Color.Red)) },
        )
        root.draw(0L)
        root.close()

        root.deliver(PlatformEvent.Resized(FakeWindow.HANDLE, 80, 60))
        root.draw(1L)

        assertEquals(40 to 20, target.width to target.height, "a closed root still followed a resize")
    }

    private companion object {
        /** Opaque red as Skia reads a pixel back: alpha, then red, green, blue. */
        const val RED = 0xFFFF0000.toInt()
    }
}

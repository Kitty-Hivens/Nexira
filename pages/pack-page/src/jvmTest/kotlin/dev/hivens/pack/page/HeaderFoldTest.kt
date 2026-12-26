package dev.hivens.pack.page

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Tag

@OptIn(ExperimentalCoroutinesApi::class)
class HeaderFoldTest {

    private val wheel = NestedScrollSource.UserInput

    private fun HeaderFold.before(y: Float) = onPreScroll(Offset(0f, y), wheel).y
    private fun HeaderFold.after(left: Float) = onPostScroll(Offset.Zero, Offset(0f, left), wheel).y

    @Test
    fun `scrolling down folds the header first and leaves the list the rest`() {
        val fold = HeaderFold().apply { range = 100f }
        assertEquals(-60f, fold.before(-60f))
        assertEquals(-40f, fold.before(-60f), "only what was left to fold is taken")
        assertEquals(0f, fold.before(-60f))
        assertEquals(1f, fold.share)
    }

    @Test
    fun `one that is held stays folded over a list at its top, until it is let go`() {
        val fold = HeaderFold().apply { range = 100f }
        fold.before(-100f)
        fold.held = true
        assertEquals(0f, fold.after(30f))
        assertEquals(1f, fold.share)
        fold.held = false
        assertEquals(30f, fold.after(30f))
    }

    @Test
    fun `scrolling up is the list's until it is at its top`() {
        val fold = HeaderFold().apply { range = 100f }
        fold.before(-100f)
        assertEquals(0f, fold.before(30f))
        assertEquals(1f, fold.share)
        assertEquals(30f, fold.after(30f))
        assertEquals(70f, fold.pixels)
        assertEquals(70f, fold.after(500f), "it takes no more than it needs to stand open")
        assertEquals(0f, fold.share)
    }

    @Test
    fun `a window that leaves less to fold does not keep the header folded further`() {
        val fold = HeaderFold().apply { range = 100f }
        fold.before(-100f)
        fold.range = 40f
        assertEquals(40f, fold.pixels)
        assertEquals(40f, fold.after(90f), "and it opens from where it stands")
    }

    /** The log takes its scrolling itself, so the page folds the header for it. */
    @Test
    fun `folded for a section it stands folded, and opens again`() = runTest {
        val frames = BroadcastFrameClock()
        val fold = HeaderFold().apply { range = 100f }
        val asked = CoroutineScope(coroutineContext + frames + Job())
        fun run(change: suspend () -> Unit) {
            val _ = asked.launch { change() }
            for (ms in 0L..320L step 16) {
                runCurrent()
                frames.sendFrame(ms * 1_000_000)
            }
            runCurrent()
        }
        run { fold.fold(tween(200, easing = LinearEasing)) }
        assertEquals(1f, fold.share)
        run { fold.open(tween(200, easing = LinearEasing)) }
        assertEquals(0f, fold.share)
        asked.cancel()
    }

    /** A touchpad sends a turn a frame, and each asks to open. */
    @Test
    fun `asked again while it opens it goes on opening, and scrolling down stops it`() = runTest {
        val frames = BroadcastFrameClock()
        val fold = HeaderFold().apply { range = 100f }
        fold.before(-100f)
        val asked = CoroutineScope(coroutineContext + frames + Job())
        fun frame(ms: Long) {
            val _ = asked.launch { fold.open(tween(200, easing = LinearEasing)) }
            runCurrent()
            frames.sendFrame(ms * 1_000_000)
            runCurrent()
        }
        for (ms in 0L..96L step 16) frame(ms)
        assertTrue(fold.pixels in 40f..60f, "half of the time is half of the way, at ${fold.pixels}")

        fold.before(-10f)
        val held = fold.pixels
        runCurrent()
        frames.sendFrame(112_000_000)
        runCurrent()
        assertEquals(held, fold.pixels)
        asked.cancel()
    }

    @OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
    @Tag("integration")
    @Test
    fun `a turn of the wheel up opens the header once the list is at its top, which tells the fold nothing of it`() {
        val fold = HeaderFold().apply { range = 100f }
        val list = ScrollState(0)
        var opened = 0
        val scene = ImageComposeScene(200, 200, Density(1f)) {
            Column(Modifier.fillMaxSize().unfoldsByWheel(fold) { opened++ }.nestedScroll(fold)) {
                Box(Modifier.fillMaxSize().verticalScroll(list)) { Spacer(Modifier.height(1000.dp)) }
            }
        }
        var now = 0L
        fun turn(by: Float) {
            scene.sendPointerEvent(PointerEventType.Scroll, Offset(100f, 100f), scrollDelta = Offset(0f, by))
            repeat(60) { scene.render(now).close(); now += 16_000_000L }
        }
        try {
            scene.render(now).close()
            turn(-1f)
            assertEquals(0, opened, "an open header has nothing to open")
            turn(20f)
            assertEquals(1f, fold.share)
            check(list.value > 0)
            turn(-1f)
            assertEquals(0, opened, "the list is not at its top yet")
            while (list.value > 0) turn(-20f)
            val before = opened
            fold.before(-100f)
            turn(-1f)
            assertEquals(before + 1, opened)
        } finally {
            scene.close()
        }
    }
}

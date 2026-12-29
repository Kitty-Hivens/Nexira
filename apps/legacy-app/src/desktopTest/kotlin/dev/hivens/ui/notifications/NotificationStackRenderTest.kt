package dev.hivens.ui.notifications

import dev.hivens.notices.NoticeBoard
import dev.hivens.notices.api.Severity
import dev.hivens.notices.api.Kind
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import dev.hivens.toolkit.compose.TestScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import dev.hivens.themes.Themes
import dev.hivens.notices.nx.NotificationStack
import dev.hivens.ui.theme.NxThemed
import org.jetbrains.skia.Bitmap
import kotlin.test.Test
import kotlin.test.assertTrue
import org.junit.jupiter.api.Tag
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalPlatformWindowInsets
import androidx.compose.ui.platform.PlatformInsets
import androidx.compose.ui.platform.PlatformWindowInsets

/**
 * Off-screen behavioural check of the toast stack. The point is the DISMISSAL:
 * a card must fade out rather than blink away, which is only true because the
 * stack is a keyed lazy list running `animateItem` -- the previous scrolling
 * Column could not animate a removal at all, since a dismissed group is gone
 * from the center and its node left composition on the same frame.
 *
 * Measured as ink (pixels differing from the flat backdrop): two cards paint
 * more than one, and a just-dismissed card is still painting while its exit
 * runs. No display is involved, so this is safe on any session.
 */
@Tag("integration")
class NotificationStackRenderTest {

    private fun push(center: NoticeBoard, key: String, title: String) {
        center.push(
            sourceKey = key,
            sender    = key,
            iconUrl   = null,
            severity  = Severity.Info,
            // Sticky never auto-dismisses, so the stack's age-out effect cannot
            // race the frames this test drives.
            kind      = Kind.Sticky,
            title     = title,
        )
    }

    private fun ink(scene: TestScene, atNanos: Long): Int {
        val bmp = Bitmap.makeFromImage(scene.render(atNanos))
        var n = 0
        var y = 0
        while (y < bmp.height) {
            var x = 0
            while (x < bmp.width) {
                if (bmp.getColor(x, y) != BACKDROP) n++
                x += 2
            }
            y += 2
        }
        return n
    }

    @Test
    fun `a dismissed toast fades out instead of vanishing on the same frame`() {
        val center = NoticeBoard()
        push(center, "a", "first")
        push(center, "b", "second")

        val scene = TestScene(width = 900, height = 700, density = Density(1f)) {
            NxThemed(Themes.default, dark = true) {
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    NotificationStack(center = center, muted = false, run = {})
                }
            }
        }
        try {
            var t = 0L
            fun step(frames: Int) { repeat(frames) { scene.render(t).close(); t += FRAME } }

            step(20)
            val inkTwoCards = ink(scene, t)

            center.dismiss("a")
            // One frame for the removal to reach composition, then sample while
            // the exit transition is still on screen.
            step(1)
            val inkMidExit = ink(scene, t)

            step(60)
            val inkOneCard = ink(scene, t)

            assertTrue(inkTwoCards > inkOneCard, "two cards must paint more than one: $inkTwoCards vs $inkOneCard")
            assertTrue(
                inkMidExit > inkOneCard,
                "the dismissed card must still be painting mid-exit: $inkMidExit should exceed the settled $inkOneCard",
            )
        } finally {
            scene.close()
        }
    }

    @Test
    fun `an empty backlog paints nothing and still composes`() {
        val center = NoticeBoard()
        val scene = TestScene(width = 900, height = 700, density = Density(1f)) {
            NxThemed(Themes.default, dark = true) {
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    NotificationStack(center = center, muted = false, run = {})
                }
            }
        }
        try {
            var t = 0L
            repeat(10) { scene.render(t).close(); t += FRAME }
            // Mounted-but-empty is deliberate (it is what gives the first toast its
            // fade-in), so it must cost nothing on screen.
            assertTrue(ink(scene, t) == 0, "an empty stack must paint no ink")
        } finally {
            scene.close()
        }
    }

    // A phone: the status bar along the top, where a card stood with its first line under the clock.
    @OptIn(InternalComposeUiApi::class)
    @Test
    fun `a toast stands clear of the system's bar`() {
        val center = NoticeBoard()
        push(center, "a", "first")
        val phone = object : PlatformWindowInsets {
            override val systemBars = PlatformInsets(top = BAR)
        }
        val scene = TestScene(width = 400, height = 700, density = Density(1f)) {
            NxThemed(Themes.default, dark = true) {
                CompositionLocalProvider(LocalPlatformWindowInsets provides phone) {
                    Box(Modifier.fillMaxSize().background(Color.Black)) {
                        NotificationStack(center = center, muted = false, run = {})
                    }
                }
            }
        }
        try {
            var t = 0L
            repeat(40) { scene.render(t).close(); t += FRAME }
            val shot = Bitmap.makeFromImage(scene.render(t))
            val inked = (0 until shot.height).filter { y -> (0 until shot.width).any { x -> shot.getColor(x, y) != BACKDROP } }
            assertTrue(inked.isNotEmpty(), "the toast is up")
            assertTrue(inked.first() >= BAR, "the toast begins at ${inked.first()}, under a bar of $BAR")
        } finally {
            scene.close()
        }
    }

    private companion object {
        const val BAR = 48
        const val FRAME = 16_000_000L
        /** Opaque black, the scene backdrop, as skia's ARGB int. */
        const val BACKDROP = 0xFF000000.toInt()
    }
}

package dev.hivens.media.player

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.PointerEventType
import dev.hivens.media.api.VideoShow
import dev.hivens.platform.api.WindowVisibility
import dev.hivens.raster.api.RasterSize
import dev.hivens.video.fetch.api.VideoFetch
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat
import org.junit.jupiter.api.Tag
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The player as it is drawn and pressed, over a video that is pretended. Every shot lands under build/render. */
@Tag("integration")
class PlayerSceneTest {

    private fun Stand.save(name: String): Bitmap = shot().use { image ->
        val out = File("build/render").apply { mkdirs() }
        File(out, "$name.png").writeBytes(assertNotNull(image.encodeToData(EncodedImageFormat.PNG)).bytes)
        Bitmap.makeFromImage(image)
    }

    private fun Bitmap.brightness(x: Int, y: Int): Int = getColor(x, y).let { maxOf(it shr 16 and 0xFF, it shr 8 and 0xFF, it and 0xFF) }

    @Composable
    private fun OnPage() = PagePlayer(Showing(Stand.URL), Modifier.fillMaxSize())

    private fun overWindow(ground: Ground = Ground.Black, width: Int = 1280, height: Int = 720, shape: RasterSize = RasterSize(1920, 1080), expanded: Boolean = false, test: Stand.() -> Unit) =
        Stand(width, height, PretendedEngine(ground, shape)) { }.use {
            if (expanded) it.shown.expand(VideoShow(Stand.URL)) else it.shown.show(VideoShow(Stand.URL))
            it.settle()
            it.test()
        }

    @Test
    fun `the controls are read on white, on black and on anything`() {
        for (ground in Ground.entries) for ((width, height) in listOf(1280 to 720, 2560 to 1440, 900 to 1100, 640 to 360)) overWindow(ground, width, height) {
            scene.sendPointerEvent(PointerEventType.Move, Offset(width / 2f, height / 3f))
            settle()
            val shot = save("player-window-${ground.name.lowercase()}-${width}x$height")
            // White on this is 4.5 to 1 or better, which small digits want.
            if (ground == Ground.White && height == 720) {
                assertTrue(shot.brightness(width / 2, height - 43) <= 118, "behind the row: ${shot.brightness(width / 2, height - 43)}")
                assertTrue(shot.brightness(width / 2, height - 95) <= 150, "over the timeline: ${shot.brightness(width / 2, height - 95)}")
                assertEquals(255, shot.brightness(width / 2, height / 3), "the picture itself is left alone")
            }
        }
    }

    @Test
    fun `what the picture leaves bare is lit by it, and stays dark where it covers everything`() {
        overWindow(shape = RasterSize(1080, 1920)) {
            settle(60)
            val shot = save("player-window-upright")
            val bare = shot.getColor(100, 200)
            assertTrue((bare shr 16 and 0xFF) > 60 && (bare shr 16 and 0xFF) > (bare shr 8 and 0xFF) * 2, "lit by nothing: ${bare.toString(16)}")
        }
    }

    @Test
    fun `on a page there is the picture alone until a pointer comes`() {
        for (ground in Ground.entries) Stand(480, 270, PretendedEngine(ground)) { OnPage() }.use { stand ->
            stand.settle()
            assertNull(stand.placeOf("Fullscreen"))
            stand.save("player-page-idle-${ground.name.lowercase()}")
            stand.scene.sendPointerEvent(PointerEventType.Move, Offset(240f, 100f))
            stand.settle()
            assertNotNull(stand.placeOf("Fullscreen"))
            stand.save("player-page-hover-${ground.name.lowercase()}")
        }
    }

    @Test
    fun `a press on the picture pauses it and another plays it on`() = overWindow {
        scene.click(Offset(400f, 300f))
        assertEquals(listOf("pause"), playback.told)
        Thread.sleep(350)
        scene.click(Offset(400f, 300f))
        assertEquals(listOf("pause", "play"), playback.told)
    }

    @Test
    fun `a press on the timeline goes there and pauses nothing`() = overWindow {
        scene.sendPointerEvent(PointerEventType.Move, Offset(400f, 300f))
        settle()
        val line = assertNotNull(placeOf("Timeline"))
        scene.click(Offset(line.left + line.width / 4, line.center.y))
        assertEquals("seek", playback.told.single().substringBefore(' '))
        assertEquals(25_000.0, playback.told.single().substringAfter(' ').toDouble(), 200.0)
        settle()
        // The pointer still rests there, so the picture of that place stands over it.
        save("player-window-preview")
    }

    @Test
    fun `the picture follows a drag along the timeline`() = overWindow {
        scene.sendPointerEvent(PointerEventType.Move, Offset(400f, 300f))
        settle()
        val line = assertNotNull(placeOf("Timeline"))
        scene.sendPointerEvent(PointerEventType.Press, Offset(line.left + line.width * 0.2f, line.center.y))
        for (part in listOf(0.4f, 0.6f)) scene.sendPointerEvent(PointerEventType.Move, Offset(line.left + line.width * part, line.center.y))
        scene.sendPointerEvent(PointerEventType.Release, Offset(line.left + line.width * 0.6f, line.center.y))
        assertEquals(listOf(20L, 40L, 60L), playback.told.map { (it.substringAfter(' ').toLong() + 500) / 1000 }, "one for each place and none for letting go")
    }

    @Test
    fun `the volume reaches the video, by its sign and by the wheel`() = overWindow {
        scene.sendPointerEvent(PointerEventType.Move, Offset(400f, 300f))
        settle()
        val sign = middleOf("Mute")
        scene.click(sign)
        assertEquals(0f, playback.volume)
        settle()
        save("player-window-volume")
        scene.click(middleOf("Unmute"))
        assertEquals(1f, playback.volume)
        scene.sendPointerEvent(PointerEventType.Scroll, sign, scrollDelta = Offset(0f, 2f))
        assertEquals(0.9f, playback.volume, 0.001f)
        assertTrue(playback.told.isEmpty(), "none of it is a press on the picture: ${playback.told}")
    }

    @Test
    fun `the keys of every player`() = overWindow {
        scene.press(Key.DirectionRight)
        scene.press(Key.K)
        scene.press(Key.M)
        assertEquals(listOf("seek 10000", "pause"), playback.told)
        assertEquals(0f, playback.volume)
        scene.press(Key.F)
        assertEquals(WindowVisibility.Fullscreen, window.value.visibility)
    }

    @Test
    fun `leaving the full screen from over the window keeps the video, and leaving that closes it`() = overWindow {
        window.value = window.value.copy(visibility = WindowVisibility.Maximized)
        scene.press(Key.F)
        settle()
        back()
        settle()
        assertEquals(WindowVisibility.Maximized, window.value.visibility, "the window is given back as it was")
        assertNotNull(shown.shown.value)
        back()
        settle()
        assertNull(shown.shown.value)
        assertEquals("close", playback.told.last())
    }

    @Test
    fun `from the page to the full screen and back it is one video that never stops`() = Stand(1280, 720) { OnPage() }.use { stand ->
        stand.settle()
        stand.scene.sendPointerEvent(PointerEventType.Move, Offset(400f, 300f))
        stand.settle()
        stand.scene.click(stand.middleOf("Fullscreen"))
        stand.settle()
        assertEquals(WindowVisibility.Fullscreen, stand.window.value.visibility)
        stand.scene.sendPointerEvent(PointerEventType.Move, Offset(420f, 300f))
        stand.settle()
        assertNotNull(stand.placeOf("Exit fullscreen"), "the control shows the way back")
        stand.save("player-window-expanded")
        stand.back()
        stand.settle()
        assertEquals(WindowVisibility.Normal, stand.window.value.visibility)
        assertNull(stand.shown.shown.value)
        assertEquals(1, stand.engine.opened.size)
        assertTrue(stand.playback.told.isEmpty(), "it was told ${stand.playback.told}")
    }

    /** As in the launcher: the widgets are composed apart from the layers, and the window gets there within a frame. */
    @Test
    fun `the sign of the full screen follows the window, whenever it gets there`() {
        for (frames in 0..3) Stand(1280, 720, late = frames, apart = true) { }.use { stand ->
            stand.shown.expand(VideoShow(Stand.URL))
            stand.settle()
            stand.scene.sendPointerEvent(PointerEventType.Move, Offset(420f, 300f))
            stand.settle()
            assertEquals(WindowVisibility.Fullscreen, stand.window.value.visibility)
            assertNotNull(stand.placeOf("Exit fullscreen"), "the window got there after $frames frames")
        }
    }

    @Test
    fun `a video nothing here fetches is opened where it lives`() = Stand(640, 360, fetch = VideoFetch.Elsewhere) { }.use { stand ->
        stand.shown.show(VideoShow(Stand.URL))
        stand.settle()
        assertEquals(listOf(Stand.URL), stand.opened)
        assertNull(stand.shown.shown.value)
    }

    @Test
    fun `a fetch that is stopped over the window closes it`() = Stand(640, 360, fetch = VideoFetch.Downloading(1, 4)) { }.use { stand ->
        stand.shown.show(VideoShow(Stand.URL))
        stand.settle()
        stand.save("player-window-fetching")
        stand.fetches.value = mapOf(Stand.URL to VideoFetch.Stopped)
        stand.settle()
        assertNull(stand.shown.shown.value)
    }
}

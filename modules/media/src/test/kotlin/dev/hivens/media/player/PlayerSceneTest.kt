package dev.hivens.media.player

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.PointerEventType
import dev.hivens.media.api.VideoShow
import dev.hivens.platform.api.WindowVisibility
import dev.hivens.playback.api.PlaybackPhase
import dev.hivens.raster.api.RasterSize
import dev.hivens.video.fetch.api.VideoAbout
import dev.hivens.video.fetch.api.VideoFetch
import dev.hivens.video.fetch.api.VideoQuality
import dev.hivens.widget.model.WidgetInstance
import dev.hivens.widget.model.WidgetKind
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat
import org.junit.jupiter.api.Tag
import java.io.File
import java.nio.file.Paths
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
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
    private fun OnPage() = PagePlayer(Showing(VideoShow(Stand.URL)), Modifier.fillMaxSize())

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
    fun `a finger pauses a video on a page by the sign in its middle, and the mouse has none there while it plays`() = Stand(480, 270) { OnPage() }.use { stand ->
        stand.settle()
        stand.scene.sendPointerEvent(PointerEventType.Move, Offset(240f, 60f))
        stand.settle()
        assertNull(stand.placeOf("Pause"))
        stand.scene.sendPointerEvent(PointerEventType.Exit, Offset.Zero)
        stand.settle()
        stand.tap(Offset(240f, 60f))
        assertTrue(stand.playback.told.isEmpty(), "the first press asks for the controls: ${stand.playback.told}")
        stand.save("player-page-finger")
        stand.tap(stand.middleOf("Pause"))
        assertEquals(listOf("pause"), stand.playback.told)
        stand.tap(stand.middleOf("Play"))
        assertEquals(listOf("pause", "play"), stand.playback.told)
    }

    /** [content] on a page that saves what is on it, as the host of the pages does, while [there] is true. */
    private fun onSavedPage(there: () -> Boolean, content: @Composable () -> Unit) = Stand(480, 270) {
        val pages = rememberSaveableStateHolder()
        if (there()) pages.SaveableStateProvider("page") { content() }
    }

    @Test
    fun `a page that is come back to shows its video as it was left, and one press plays it`() {
        var there by mutableStateOf(true)
        onSavedPage({ there }) { OnPage() }.use { stand ->
            stand.settle()
            stand.playback.seek(42_000)
            stand.scene.click(Offset(240f, 60f))
            assertEquals("pause", stand.playback.told.last())
            there = false
            stand.settle()
            there = true
            stand.settle()
            assertEquals(2, stand.engine.opened.size)
            assertEquals(42_000L to true, stand.playback.want.let { it.startMs to it.paused })
            assertNotNull(stand.placeOf("Play"))
            stand.scene.click(stand.middleOf("Play"))
            assertEquals(listOf("play"), stand.playback.told)
            // Played to its end, it stands at its start on the way back and makes no sound of its own accord.
            stand.playback.end()
            there = false
            stand.settle()
            there = true
            stand.settle()
            assertEquals(0L to true, stand.playback.want.let { it.startMs to it.paused })
        }
    }

    @Test
    fun `a video that is started again plays, though it was paused when its place was left`() {
        var there by mutableStateOf(true)
        Stand(480, 270) { if (there) OnPage() }.use { stand ->
            stand.settle()
            stand.playback.apply { seek(42_000); pause() }
            there = false
            stand.settle()
            there = true
            stand.settle()
            assertEquals(42_000L to false, stand.playback.want.let { it.startMs to it.paused })
        }
    }

    @Test
    fun `a placed player that was started is a player on the way back to its page`() {
        var there by mutableStateOf(true)
        val placed = WidgetInstance(WidgetKind("home.new.video"), "placed", props = Json.encodeToJsonElement(VideoPlayerProps.serializer(), VideoPlayerProps(Stand.URL)).jsonObject)
        onSavedPage({ there }) { VideoPlayerWidget(placed) }.use { stand ->
            stand.settle()
            assertTrue(stand.engine.opened.isEmpty())
            stand.scene.click(stand.middleOf("Play"))
            stand.settle()
            stand.playback.pause()
            there = false
            stand.settle()
            there = true
            stand.settle()
            assertEquals(2, stand.engine.opened.size)
            assertTrue(stand.playback.want.paused)
        }
    }

    /** The narrowest is a phone's, and a video of an hour and more has the longest time. */
    @Test
    fun `the time stands clear of its neighbours at every width`() {
        for (width in listOf(370, 411, 480, 560, 640, 800, 1000, 1280)) for (length in listOf(250_000L, 4_350_000L)) Stand(width, 640, PretendedEngine(durationMs = length)) { }.use { stand ->
            stand.shown.show(VideoShow(Stand.URL, title = TITLE))
            stand.settle()
            stand.playback.seek(length - 10_000)
            stand.scene.sendPointerEvent(PointerEventType.Move, Offset(width / 2f, 200f))
            stand.settle()
            stand.save("player-window-time-$width-${length / 1000}")
            val time = stand.placeOfText { " / " in it }
            assertTrue(time.left >= 0f && time.right <= width, "$width: $time")
            for (name in listOf("Back 10 seconds", "Pause", "Forward 10 seconds", "Mute", "More", "Fullscreen", "Timeline")) {
                val sign = assertNotNull(stand.placeOf(name), "$name at $width")
                assertFalse(time.overlaps(sign), "at $width the time $time runs into $name, $sign")
            }
            if (TITLE in stand.texts()) stand.placeOfText { it == TITLE }.let { assertFalse(time.overlaps(it), "at $width the time $time runs into the name, $it") }
        }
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
    fun `a full screen that was there before the video stays there, and leaving closes the video`() {
        for (leaving in listOf<Stand.() -> Unit>({ back() }, { scene.press(Key.F) }, { scene.click(middleOf("Close the video")) })) for (expanded in listOf(false, true)) Stand(1280, 720) { }.use { stand ->
            stand.window.value = stand.window.value.copy(visibility = WindowVisibility.Fullscreen)
            if (expanded) stand.shown.expand(VideoShow(Stand.URL)) else stand.shown.show(VideoShow(Stand.URL))
            stand.settle()
            stand.scene.sendPointerEvent(PointerEventType.Move, Offset(400f, 300f))
            stand.settle()
            stand.leaving()
            stand.settle()
            assertNull(stand.shown.shown.value)
            assertEquals(WindowVisibility.Fullscreen, stand.window.value.visibility)
        }
    }

    @Test
    fun `the sign that closes is there until the video takes the full screen`() = overWindow {
        scene.sendPointerEvent(PointerEventType.Move, Offset(400f, 300f))
        settle()
        assertNotNull(placeOf("Close the video"))
        scene.press(Key.F)
        settle()
        assertNull(placeOf("Close the video"))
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

    /**
     * The row as it stands in the shot it was drawn after, 2558 by 1438: the middle of each sign from its own edge and from
     * the foot. At the right there are three of them, spaced as the five there. The pause stands on the line with the rest, which it does not there.
     */
    @Test
    fun `the row stands on its line, the pause in the middle of its two`() {
        val engine = PretendedEngine(durationMs = 250_000)
        Stand(2558, 1438, engine) { }.use { stand ->
            stand.playlist.value = listOf("a", "b", "c").map { VideoShow("https://example.com/$it.mp4", title = "Foreground Eclipse - You May Not Want To Hear This But", by = "Anime Token Music") }.let { listOf(it[1], it[0].copy(url = Stand.URL), it[2]) }
            stand.window.value = stand.window.value.copy(visibility = WindowVisibility.Fullscreen)
            stand.shown.show(VideoShow(Stand.URL))
            stand.settle()
            stand.playback.pause()
            stand.playback.seek(11_000)
            stand.settle()
            stand.save("player-window-model")
            for ((name, x) in mapOf("Previous video" to 34.5f, "Play" to 93f, "Next video" to 151.5f, "Mute" to 2374.5f, "Repeat" to 2442.5f, "Exit fullscreen" to 2510.5f)) {
                val at = stand.middleOf(name)
                assertEquals(x, at.x, 3f, "$name stands at $at")
                assertEquals(1438 - 43f, at.y, 2f, "$name stands at $at")
            }
            assertEquals(1438 - 85f, stand.middleOf("Timeline").y, 2f)
        }
    }

    @Test
    fun `it says what it is while it is still on its way`(): Unit = Stand(1280, 720, fetch = VideoFetch.Downloading(12, 48), abouts = mapOf(Stand.URL to VideoAbout("Me at the zoo", "jawed"))) { }.use { stand ->
        stand.shown.show(VideoShow(Stand.URL))
        stand.settle()
        stand.save("player-window-coming")
        assertTrue("Me at the zoo" in stand.texts(), "${stand.texts()}")
        assertNotNull(stand.placeOf("Stop the download"))
    }

    @Test
    fun `one of several leads on, stays on the full screen, and its end leads on too`() = Stand(1280, 720) { }.use { stand ->
        val b = "https://example.com/b.mp4"
        stand.fetches.value += (b to VideoFetch.Ready(Paths.get("b.mp4")))
        stand.playlist.value = listOf(VideoShow(Stand.URL, title = "First"), VideoShow(b, title = "Second"))
        stand.shown.expand(VideoShow(Stand.URL))
        stand.settle()
        stand.scene.press(Key.N)
        stand.settle()
        assertEquals("Second", stand.shown.shown.value?.title)
        assertEquals(WindowVisibility.Fullscreen, stand.window.value.visibility)
        assertEquals(listOf("pause", "close"), stand.engine.opened.first().playback.told, "the one that was left stands and goes")
        stand.scene.press(Key.P)
        stand.settle()
        assertEquals("First", stand.shown.shown.value?.title)
        stand.playback.end()
        stand.settle()
        assertEquals("Second", stand.shown.shown.value?.title)
    }

    /** The first of two videos, which the page shows as well where [onPage] says so. */
    private fun several(onPage: Boolean, test: Stand.() -> Unit) = Stand(1280, 720) { if (onPage) OnPage() }.use { stand ->
        val b = "https://example.com/b.mp4"
        stand.fetches.value += (b to VideoFetch.Ready(Paths.get("b.mp4")))
        stand.playlist.value = listOf(VideoShow(Stand.URL, title = "First"), VideoShow(b, title = "Second"))
        stand.settle()
        stand.test()
    }

    @Test
    fun `one that has ended on the page is shown on the full screen, and leads on once it ends there`() = several(onPage = true) {
        playback.end()
        settle()
        shown.expand(VideoShow(Stand.URL))
        settle()
        assertEquals(Stand.URL, shown.shown.value?.url)
        scene.press(Key.K)
        settle()
        assertEquals("play", playback.told.last())
        playback.end()
        settle()
        assertEquals("Second", shown.shown.value?.title)
    }

    @Test
    fun `turned back to, a video plays unless the person paused it`() {
        for (paused in listOf(false, true)) for (onPage in listOf(false, true)) several(onPage) {
            shown.expand(VideoShow(Stand.URL))
            settle()
            if (paused) scene.press(Key.K)
            settle()
            scene.press(Key.N)
            settle()
            assertEquals("Second", shown.shown.value?.title)
            val first = engine.opened.first().playback
            assertEquals(PlaybackPhase.Paused, first.state.value.phase, "it stands meanwhile")
            scene.press(Key.P)
            settle()
            val again = if (onPage) first else playback
            assertEquals(if (paused) PlaybackPhase.Paused else PlaybackPhase.Playing, again.state.value.phase, "paused by the person: $paused, on the page: $onPage")
        }
    }

    @Test
    fun `asked for by its address a video plays, though it was paused, and one quality of it goes on as the other`() {
        for (onPage in listOf(false, true)) several(onPage) {
            shown.show(VideoShow(Stand.URL))
            settle()
            playback.seek(42_000)
            scene.press(Key.K)
            settle()
            back()
            settle()
            assertNull(shown.shown.value)
            shown.show(VideoShow(Stand.URL))
            settle()
            assertEquals(if (onPage) 1 else 2, engine.opened.size, "on the page: $onPage")
            assertEquals(PlaybackPhase.Playing, playback.state.value.phase, "on the page: $onPage")
            assertEquals(42_000L, playback.state.value.playhead.positionMs)
            scene.press(Key.K)
            fetches.value += (Stand.URL to VideoFetch.Ready(Paths.get("a-2160.webm"), quality = 2160))
            settle()
            assertTrue(playback.want.paused, "nobody asked for the other file")
            assertEquals(PlaybackPhase.Paused, playback.state.value.phase)
        }
    }

    @Test
    fun `back leads to the start of a video that has gone on for a while`() = overWindow {
        playlist.value = listOf(VideoShow("https://example.com/b.mp4"), VideoShow(Stand.URL))
        settle()
        playback.seek(30_000)
        scene.press(Key.P)
        assertEquals("seek 0", playback.told.last())
        assertEquals(Stand.URL, shown.shown.value?.url)
    }

    @Test
    fun `repeat is the video's own, and its end leads nowhere then`() = overWindow {
        playlist.value = listOf(VideoShow(Stand.URL), VideoShow("https://example.com/b.mp4"))
        scene.press(Key.R)
        assertEquals("loop true", playback.told.last())
        playback.end()
        settle()
        assertEquals(Stand.URL, shown.shown.value?.url)
    }

    private fun Stand.pick(row: String) {
        scene.click(middleOfText(row))
        settle()
    }

    private fun Stand.more() {
        scene.click(middleOf("More"))
        settle()
    }

    @Test
    fun `behind the dots are its quality, its speed and what else can be done with it`() {
        val about = VideoAbout("Me at the zoo", "jawed", qualities = listOf(2160, 1080, 360))
        Stand(1280, 720, fetch = VideoFetch.Ready(Paths.get("a.mp4"), quality = 1080), abouts = mapOf(Stand.URL to about)) { }.use { stand ->
            stand.shown.show(VideoShow(Stand.URL))
            stand.settle()
            stand.scene.sendPointerEvent(PointerEventType.Move, Offset(400f, 300f))
            stand.settle()
            stand.more()
            stand.save("player-window-more")
            for (word in listOf("Quality", "1080p", "Speed", "Normal", "Repeat", "Open in browser", "Copy link", "Stats for nerds")) assertTrue(word in stand.texts(), "no $word among ${stand.texts()}")
            stand.pick("Quality")
            stand.save("player-window-quality")
            stand.pick("2160p")
            assertEquals(listOf(VideoQuality(Stand.URL, 2160)), stand.chosen)
            stand.more()
            stand.pick("Speed")
            stand.pick("1.5×")
            assertEquals("rate 1.5", stand.playback.told.last())
            stand.more()
            assertTrue("1.5×" in stand.texts())
            stand.pick("Copy link")
            assertEquals(listOf(Stand.URL), stand.copied)
            stand.more()
            stand.pick("Repeat")
            stand.pick("Stats for nerds")
            stand.save("player-window-facts")
            assertTrue("Copy link" in stand.texts(), "a switch closed the menu")
            assertTrue(stand.playback.told.last().startsWith("loop"), "${stand.playback.told}")
            assertTrue(listOf("1920×1080", "1280×720", "1080p / 2160p", "Hardware").all { it in stand.texts() }, "${stand.texts()}")
            assertTrue(stand.playback.told.none { it == "play" || it == "pause" }, "none of it is a press on the picture: ${stand.playback.told}")
        }
    }

    @Test
    fun `the quicker drawing is a switch among them, and the video goes on with it from where it is`() = overWindow {
        playback.seek(42_000)
        playback.setRate(1.5f)
        scene.sendPointerEvent(PointerEventType.Move, Offset(400f, 300f))
        settle()
        more()
        pick("Experimental drawing")
        assertTrue(quick.value)
        assertEquals(listOf(false, true), engine.opened.map { it.quick })
        assertEquals(listOf(42_000L, false, 1.5f), playback.want.let { listOf(it.startMs, it.paused, it.rate) })
        assertEquals("close", engine.opened.first().playback.told.last())
        pick("Stats for nerds")
        assertTrue("Experimental" in texts(), "${texts()}")
        pick("Experimental drawing")
        assertEquals(listOf(false, true, false), engine.opened.map { it.quick })
    }

    @Test
    fun `another quality takes over from where the video is, and says how far it has come`() {
        val first = VideoFetch.Ready(Paths.get("a.mp4"), quality = 1080)
        Stand(1280, 720, fetch = first) { }.use { stand ->
            stand.shown.show(VideoShow(Stand.URL))
            stand.settle()
            stand.playback.seek(42_000)
            stand.fetches.value = mapOf(Stand.URL to first.copy(next = VideoFetch.Downloading(1 shl 20, 4 shl 20)))
            stand.scene.sendPointerEvent(PointerEventType.Move, Offset(400f, 300f))
            stand.settle()
            assertTrue(stand.texts().any { "1.0 MB / 4.0 MB" in it }, "${stand.texts()}")
            assertEquals(1, stand.engine.opened.size, "until then it goes on")
            stand.fetches.value = mapOf(Stand.URL to VideoFetch.Ready(Paths.get("b.webm"), quality = 2160))
            stand.settle()
            assertEquals(42_000L, stand.playback.want.startMs)
            assertEquals("close", stand.engine.opened.first().playback.told.last())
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
    fun `a video is held for as long as it is shown`() = Stand(640, 360) { }.use { stand ->
        stand.shown.show(VideoShow(Stand.URL))
        stand.settle()
        assertEquals(setOf(Stand.URL), stand.held.toSet())
        stand.shown.close()
        stand.settle()
        assertEquals(emptyList(), stand.held)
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

    private companion object {
        const val TITLE = "A name long enough to take all the room that it is given in the middle of the row"
    }
}

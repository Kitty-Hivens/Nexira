package dev.hivens.ui.threshold

import androidx.compose.foundation.background
import dev.hivens.ui.press.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import dev.hivens.toolkit.compose.TestScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import dev.hivens.launcher.bootstrap.LauncherBootstrap
import dev.hivens.launcher.platform.PlatformPaths
import dev.hivens.look.motion.api.Motion
import dev.hivens.look.motion.nx.nxMotionAnswers
import dev.hivens.themes.Themes
import dev.hivens.ui.i18n.NexiraStrings
import dev.hivens.ui.testGraph
import dev.hivens.boot.screen.LauncherBootScreen
import dev.hivens.recovery.RecoveryDesktopSurface
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxThemed
import dev.hivens.update.api.LinkQuality
import dev.hivens.update.api.LinkView
import dev.hivens.update.api.UpdatePhase
import dev.hivens.update.api.UpdateView
import kotlinx.coroutines.flow.MutableStateFlow
import org.jetbrains.skia.EncodedImageFormat
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.nio.file.Files
import java.nio.file.Path
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.jupiter.api.Tag

/**
 * The boot screen drawn off screen on the frame clock, which drives the whole beat (no
 * wall-clock delay), so `scene.render(t)` addresses exact moments: the screen is up from
 * the first frames, nothing of it is left at the end, and the failure and the update at
 * start each draw what they say. Every frame is written to `build/render` to be looked at.
 * Probes count pixels that differ from the page, never what text exactly rasterises to.
 */
@Tag("integration")
class ThresholdOverlayRenderTest {

    private val backdrop = Color(0xFF336699)
    private val width = 1280
    private val height = 800

    private fun readyOutcome(tmp: Path): BootOutcome.Ready {
        val paths = PlatformPaths(tmp)
        // The screen reads only whether the boot is ready, so an empty graph stands in for the launcher's.
        return BootOutcome.Ready(LauncherBootstrap.Result(paths, testGraph()))
    }

    /** A frame and the page colour of the look it was drawn in. */
    private class Shot(val image: BufferedImage, val page: Color)


    /** Renders the screen walking the clock in frames, and captures it at each of [at], named [name]. */
    private fun walk(
        name: String,
        dark: Boolean,
        outcome: (Path) -> BootOutcome?,
        update: UpdateView? = null,
        at: List<Long>,
    ): List<Shot> = run {
        val tmp = Files.createTempDirectory("threshold-render")
        val decided = outcome(tmp)
        var page = Color.Unspecified
        val scene = TestScene(width, height, density = Density(1f)) {
            CompositionLocalProvider(Motion.local provides nxMotionAnswers(reduceMotion = false)) {
                NxThemed(Themes.default, dark = dark) {
                    page = NxColor.page
                    Box(Modifier.fillMaxSize().background(backdrop)) {
                        ThresholdOverlay(
                            stageFlow = MutableStateFlow(BootStage.Modules),
                            outcome   = decided,
                            strings   = NexiraStrings.shipped("ru"),
                            dataDir   = tmp,
                            logsDir   = tmp,
                            onQuit    = {},
                            onDone    = {},
                            update    = MutableStateFlow(update),
                            screen    = LauncherBootScreen,
                            // The same surface the application carries, so what a failed boot draws is covered here
                            // rather than only where it is declared.
                            recovery  = RecoveryDesktopSurface,
                        )
                    }
                }
            }
        }
        try {
            val shots = ArrayList<Shot>()
            var t = 0L
            for (moment in at) {
                while (t < moment) { scene.render(t * 1_000_000L).close(); t += 16 }
                val png = scene.render(moment * 1_000_000L).encodeToData(EncodedImageFormat.PNG) ?: error("PNG encode failed")
                Files.createDirectories(Path.of("build/render"))
                Files.write(Path.of("build/render", "threshold-$name-$moment.png"), png.bytes)
                shots += Shot(ImageIO.read(ByteArrayInputStream(png.bytes)), page)
            }
            shots
        } finally {
            scene.close()
            tmp.toFile().deleteRecursively()
        }
    }

    private fun BufferedImage.colorAt(x: Int, y: Int): Color = Color(getRGB(x, y))

    private fun close(a: Color, b: Color, tolerance: Float = 0.04f): Boolean =
        abs(a.red - b.red) < tolerance && abs(a.green - b.green) < tolerance && abs(a.blue - b.blue) < tolerance

    /** How many pixels of rows [rows] differ from [colour]. */
    private fun Shot.paintedIn(rows: IntRange, colour: Color = page): Int {
        var painted = 0
        for (y in rows) for (x in 0 until width) if (!close(image.colorAt(x, y), colour)) painted++
        return painted
    }

    private fun beat(dark: Boolean) {
        val (entry, end) = walk(if (dark) "dark" else "light", dark, ::readyOutcome, at = listOf(200, 1200))
        assertTrue(close(entry.image.colorAt(10, 10), entry.page), "the screen is the page of the look the boot opens in")
        assertTrue(entry.paintedIn(0 until height) > 0, "the screen shows the mark and the line from the first frames")
        assertEquals(0, end.paintedIn(0 until height, backdrop), "nothing of the screen is left once it is done")
    }

    @Test
    fun `a press on the boot screen does not reach the interface under it`() {
        val tmp = Files.createTempDirectory("threshold-press")
        for (covered in listOf(false, true)) {
            var pressed = 0
            TestScene(width, height, density = Density(1f)) {
                NxThemed(Themes.default, dark = true) {
                    Box(Modifier.fillMaxSize().clickable { pressed++ }) {}
                    if (covered) ThresholdOverlay(MutableStateFlow(BootStage.Modules), outcome = null, NexiraStrings.shipped("en"), tmp, tmp, onQuit = {}, onDone = {}, screen = LauncherBootScreen)
                }
            }.use { scene ->
                repeat(4) { scene.render(it * 16_000_000L).close() }
                scene.click(Offset(200f, 600f))
                assertEquals(if (covered) 0 else 1, pressed)
            }
        }
        tmp.toFile().deleteRecursively()
    }

    @Test
    fun `the dark look walks the whole beat`() = beat(dark = true)

    @Test
    fun `the light look walks the whole beat`() = beat(dark = false)

    @Test
    fun `a failed boot says what went wrong and stays`() {
        val failed: (Path) -> BootOutcome = { logs ->
            Files.writeString(
                logs.resolve("launcher.log"),
                (1..14).joinToString("\n") { "02:14:${10 + it}.512 INFO  dev.hivens.launcher.bootstrap.LauncherBootstrap - boot step $it" } +
                    "\n02:14:25.004 ERROR dev.hivens.ui.Main - Boot failed before the shell could start",
            )
            BootOutcome.Failed(IllegalStateException("no definition found for a thing"))
        }
        // Past the moment the log is read, which comes in off the drawing thread.
        val (early, late) = walk("failed", dark = true, outcome = failed, at = listOf(1000, 2000))
        assertTrue(early.paintedIn(height / 2 until height) > 0, "nothing is drawn where the failure belongs")
        assertEquals(early.paintedIn(0 until height), late.paintedIn(0 until height), "a failed boot is a still screen, not one that leaves")
    }

    @Test
    fun `waiting at start for an update shows its download and a way to start now`() {
        val coming = UpdateView(
            running = "2.5.0",
            phase = UpdatePhase.Fetching(48L * 1024 * 1024, 96L * 1024 * 1024),
            target = "2.5.1",
            link = LinkView(900_000, 850_000, LinkQuality.Good, drops = 0, etaSeconds = 59),
        )
        val (shot) = walk("update", dark = true, outcome = { null }, update = coming, at = listOf(1500))
        assertTrue(shot.paintedIn(height * 55 / 100 until height * 75 / 100) > 0, "nothing is drawn beneath the line while the update comes in")
    }

    /** The first row from the top with anything drawn in the middle tenth: where the mark begins, clear of the windows around it. */
    private fun Shot.markTop(): Int = checkNotNull(markTopOrNull()) { "nothing is drawn down the middle of the screen" }

    /** [markTop], or null in a frame faded in too far to read, which the entry's first frames are. */
    private fun Shot.markTopOrNull(): Int? =
        (0 until height).firstOrNull { y -> (width * 45 / 100 until width * 55 / 100).any { x -> !close(image.colorAt(x, y), page) } }

    @Test
    fun `the mark stands in one place whatever is drawn beneath it`() {
        val coming = UpdateView(running = "2.5.0", phase = UpdatePhase.Fetching(1, 100), target = "2.5.1")
        val failed: (Path) -> BootOutcome = { BootOutcome.Failed(IllegalStateException("no definition found for a thing")) }
        val (booting) = walk("still-boot", dark = true, outcome = { null }, at = listOf(1500))
        val (updating) = walk("still-update", dark = true, outcome = { null }, update = coming, at = listOf(1500))
        val (failing) = walk("still-failed", dark = true, outcome = failed, at = listOf(1500))
        assertEquals(booting.markTop(), updating.markTop(), "the download beneath the line moved the mark")
        assertEquals(booting.markTop(), failing.markTop(), "the failure panel moved the mark")
    }

    @Test
    fun `the mark is where it will be in every frame of the entry`() {
        val shots = walk("entry", dark = true, outcome = { null }, at = listOf(16, 48, 96, 1500))
        val settled = shots.last().markTop()
        val entering = shots.dropLast(1).mapNotNull { it.markTopOrNull() }
        assertTrue(entering.isNotEmpty(), "the entry drew nothing to measure in any of its frames")
        entering.forEach { assertEquals(settled, it, "the screen slid into place as it came up") }
    }
}

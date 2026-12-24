package dev.hivens.backgrounds

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.painter.Painter
import dev.hivens.background.api.BackgroundSettings
import dev.hivens.background.api.WallpaperMedia
import dev.hivens.background.api.WallpaperScene
import dev.hivens.filepicker.api.PickedFile
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.deleteRecursively
import kotlin.io.path.name
import kotlin.io.path.readText
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What becomes of a file a person picked as the wallpaper. */
@OptIn(ExperimentalCoroutinesApi::class)
class PickedWallpaperTest {
    private val tmp = Files.createTempDirectory("picked-wallpaper")
    private val folder = tmp.resolve("background-cache")
    private var settings = BackgroundSettings()

    /** Makes a smaller file, once it is let. */
    private val media = object : WallpaperMedia {
        override val id = "media"
        override val label = "media"
        val asked = mutableListOf<Int>()
        var made: CompletableDeferred<Unit> = CompletableDeferred(Unit)
        var fails = false
        override fun reads(file: Path) = true

        @Composable
        override fun rememberPainter(scene: WallpaperScene): Painter? = null

        override suspend fun fitted(file: Path, maxHeight: Int, folder: Path): Path {
            asked += maxHeight
            made.await()
            if (fails) error("no encoder")
            Files.createDirectories(folder)
            return Files.writeString(folder.resolve("${file.name}.small"), "small")
        }
    }

    private fun intake(test: suspend TestScope.(PickedWallpaper) -> Unit) = runTest {
        val io = StandardTestDispatcher(testScheduler)
        test(PickedWallpaper(folder, WallpaperReader(folder, { listOf(media) }), { 1440 }, { change -> settings = change.apply(settings) }, backgroundScope, io))
    }

    @OptIn(kotlin.io.path.ExperimentalPathApi::class)
    @AfterTest
    fun cleanup() = tmp.deleteRecursively()

    private fun file(name: String): Path = Files.writeString(tmp.resolve(name), name)

    private fun copies(): Set<String> =
        if (Files.isDirectory(folder)) Files.list(folder).use { all -> all.map { it.name }.toList().toSet() } else emptySet()

    private class Picked(override val path: String?, private val content: String = "") : PickedFile {
        override val extension: String get() = name.substringAfterLast('.')
        override val name: String get() = path?.substringAfterLast('/') ?: "picked.mp4"
        override fun openStream(): InputStream = content.byteInputStream()
    }

    @Test
    fun `a file is made to fit the tallest screen and set, and the copies before it go`() = intake { intake ->
        Files.createDirectories(folder)
        listOf("older.mp4", "wallpaper-1.png", "half.part.mp4", "img-abc-def.png").forEach { Files.writeString(folder.resolve(it), "x") }
        intake.take(Picked(file("sea.mp4").toString()))
        assertTrue(intake.busy.value)
        runCurrent()
        assertFalse(intake.busy.value)
        assertEquals(listOf(1440), media.asked)
        assertEquals(folder.resolve("sea.mp4.small").toString(), settings.imagePath)
        assertTrue(settings.enabled)
        assertEquals(setOf("sea.mp4.small", "img-abc-def.png"), copies(), "the scaled pictures are the reader's")
    }

    @Test
    fun `a file with no path of its own is copied`() = intake { intake ->
        media.fails = true
        intake.take(Picked(null, "the video"))
        runCurrent()
        val copy = Path.of(checkNotNull(settings.imagePath))
        assertEquals("the video", copy.readText())
        assertEquals(setOf(copy.name), copies())
    }

    @Test
    fun `one that cannot be made smaller is set as it is`() = intake { intake ->
        media.fails = true
        val sea = file("sea.mp4")
        intake.take(Picked(sea.toString()))
        runCurrent()
        assertEquals(sea.toString(), settings.imagePath)
        assertTrue(Files.exists(sea), "the person's own file is not the launcher's to clear")
    }

    @Test
    fun `stopped, the wallpaper stays as it was`() = intake { intake ->
        settings = BackgroundSettings(enabled = true, imagePath = "/before.png")
        media.made = CompletableDeferred()
        intake.take(Picked(file("sea.mp4").toString()))
        runCurrent()
        assertTrue(intake.busy.value)
        intake.cancel()
        runCurrent()
        assertFalse(intake.busy.value)
        assertEquals("/before.png", settings.imagePath)
    }

    @Test
    fun `the last one picked is the one set`() = intake { intake ->
        media.made = CompletableDeferred()
        intake.take(Picked(file("first.mp4").toString()))
        runCurrent()
        media.made = CompletableDeferred(Unit)
        intake.take(Picked(file("second.mp4").toString()))
        runCurrent()
        assertFalse(intake.busy.value)
        assertEquals("second.mp4.small", Path.of(checkNotNull(settings.imagePath)).name)
    }

    @Test
    fun `none picked takes the wallpaper away and its copies`() = intake { intake ->
        intake.take(Picked(file("sea.mp4").toString()))
        intake.take(null)
        runCurrent()
        assertEquals(null, settings.imagePath)
        assertFalse(settings.enabled)
        assertEquals(emptySet(), copies())
    }
}

package dev.hivens.backgrounds

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.Painter
import dev.hivens.background.api.WallpaperMedia
import dev.hivens.background.api.WallpaperScene
import dev.hivens.background.api.WallpaperTrouble
import dev.hivens.raster.api.Raster
import dev.hivens.raster.api.Rasters
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.FileTime
import java.util.Base64
import kotlin.io.path.deleteRecursively
import kotlin.io.path.name
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Tag

/** What a wallpaper file is read as, and the copy kept of a picture taller than the screen. */
@Tag("integration")
class WallpaperReaderTest {
    private val tmp = Files.createTempDirectory("wallpaper-reader")
    private val folder = tmp.resolve("background-cache")
    private val video = Media { true }
    private var media: List<WallpaperMedia> = emptyList()
    private val reader = WallpaperReader(folder, { media })

    private class Media(override val id: String = "media", val takes: (Path) -> Boolean) : WallpaperMedia {
        override val label: String = id
        override fun reads(file: Path): Boolean = takes(file)

        @Composable
        override fun rememberPainter(scene: WallpaperScene): Painter? = null
    }

    @OptIn(kotlin.io.path.ExperimentalPathApi::class)
    @AfterTest
    fun cleanup() = tmp.deleteRecursively()

    private fun copies(): List<String> =
        if (Files.isDirectory(folder)) Files.list(folder).use { all -> all.map { it.name }.toList() } else emptyList()

    private fun png(name: String, width: Int, height: Int): Path {
        val pixels = ByteArray(width * height * 4) { if (it % 4 == 3) -1 else 0x40 }
        return Files.write(tmp.resolve(name), checkNotNull(checkNotNull(Rasters.found).encodePng(Raster(width, height, pixels))))
    }

    private fun bytes(name: String, base64: String): Path = Files.write(tmp.resolve(name), Base64.getDecoder().decode(base64))

    private fun still(file: Path, maxHeight: Int): ImageBitmap = assertIs<WallpaperFile.Still>(reader.read(file, maxHeight)).image

    @Test
    fun `a picture taller than the screen is scaled down once and kept`() {
        val picture = png("tall.png", 40, 2000)
        val image = still(picture, 1000)
        assertEquals(20 to 1000, image.width to image.height)
        val kept = copies()
        assertEquals(1, kept.size)
        assertEquals(1000, still(picture, 1000).height)
        assertEquals(kept, copies(), "the second time reads the copy and makes no other")
    }

    @Test
    fun `a picture that fits is read as it is, and so is any while the screens are not known`() {
        assertEquals(800, still(png("small.png", 40, 800), 1000).height)
        assertEquals(2000, still(png("tall.png", 40, 2000), 0).height)
        assertEquals(emptyList(), copies())
    }

    @Test
    fun `a picture edited in place is read again, and its older copy goes`() {
        val picture = png("tall.png", 40, 2000)
        val _ = still(picture, 1000)
        val first = copies().single()
        val _ = Files.setLastModifiedTime(picture, FileTime.fromMillis(Files.getLastModifiedTime(picture).toMillis() + 10_000))
        val _ = still(picture, 1000)
        assertNotEquals(first, copies().single())
    }

    @Test
    fun `an animation is the media's, whatever its name, and its first frame without any`() {
        val animated = bytes("moves.jpg", ANIMATED_GIF)
        assertIs<WallpaperFile.Still>(reader.read(animated, 1000))
        media = listOf(video)
        assertSame(video, assertIs<WallpaperFile.Brought>(reader.read(animated, 1000)).media)
        assertNull(reader.mediaFor(bytes("stands.mp4", STILL_GIF)), "a picture that stands asks no media")
    }

    @Test
    fun `what the codec does not read goes to the first media that takes it`() {
        val clip = Files.write(tmp.resolve("clip.mp4"), "no picture".toByteArray())
        assertEquals(WallpaperFile.Refused(WallpaperTrouble.Unknown), reader.read(clip, 1000))
        media = listOf(Media("broken") { error("broken") }, Media("other") { false }, video)
        assertSame(video, assertIs<WallpaperFile.Brought>(reader.read(clip, 1000)).media)
    }

    /** The failure went through the interface, which fell at every start. */
    @Test
    fun `a file that is there and cannot be read is refused for that`() {
        val picture = png("held.png", 40, 800)
        assumeTrue(Files.getFileStore(picture).supportsFileAttributeView("posix"))
        Files.setPosixFilePermissions(picture, emptySet())
        assumeTrue(!Files.isReadable(picture), "the superuser reads everything")
        assertEquals(WallpaperFile.Refused(WallpaperTrouble.Unreadable), reader.read(picture, 1000))
    }

    @Test
    fun `a file that is gone is nothing any media reads`() = assertEquals(WallpaperFile.Refused(WallpaperTrouble.Unknown), reader.read(tmp.resolve("gone.png"), 1000))

    private companion object {
        /** 1x1, one frame. */
        const val STILL_GIF = "R0lGODdhAQABAIEAAAAAAP///wAAAAAAACwAAAAAAQABAAAIBAABBAQAOw=="

        /** 1x1, two frames. */
        const val ANIMATED_GIF =
            "R0lGODlhAQABAIEAAAAAAP///wAAAAAAACH/C05FVFNDQVBFMi4wAwEAAAAh+QQACgAAACwAAAAAAQABAAAIBAABBAQAIf" +
                "kEAQoAAQAsAAAAAAEAAQCB////AAAAAAAAAAAACAQAAQQEADs="
    }
}

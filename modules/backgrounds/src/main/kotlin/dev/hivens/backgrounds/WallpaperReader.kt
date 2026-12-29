package dev.hivens.backgrounds

import androidx.compose.ui.graphics.ImageBitmap
import dev.hivens.background.api.WallpaperMedia
import dev.hivens.background.api.WallpaperTrouble
import dev.hivens.raster.api.Raster
import dev.hivens.raster.api.RasterLimits
import dev.hivens.raster.api.Rasters
import dev.hivens.raster.image.toImageBitmap
import org.slf4j.LoggerFactory
import java.io.DataInputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import kotlin.io.path.extension
import kotlin.io.path.name

/** What a wallpaper file turned out to be. */
internal sealed interface WallpaperFile {
    /** A picture, decoded. */
    class Still(val image: ImageBitmap) : WallpaperFile

    /** Drawn by [media]: it moves, or the picture codec does not read it. */
    class Brought(val media: WallpaperMedia) : WallpaperFile

    /** Not drawn, for [trouble]. */
    data class Refused(val trouble: WallpaperTrouble) : WallpaperFile
}

/**
 * Reads wallpaper files. The bytes decide what a file is and not its name. Everything here blocks.
 *
 * A picture taller than the screen is scaled down once and the copy kept in [folder], since the wallpaper is decoded at every
 * start. The name of a copy carries where the picture was, when it was changed and the height, so a picture edited in place
 * is read again.
 */
internal class WallpaperReader(
    private val folder: Path?,
    private val media: () -> List<WallpaperMedia>,
    private val codec: Rasters? = Rasters.found,
) {
    /** What [file] is. A file in a cloud with no network, or one another program holds, is [WallpaperTrouble.Unreadable]. */
    fun read(file: Path, maxHeight: Int): WallpaperFile = try {
        readIt(file, maxHeight)
    } catch (e: IOException) {
        log.warn("The wallpaper {} could not be read", file, e)
        WallpaperFile.Refused(WallpaperTrouble.Unreadable)
    }

    private fun readIt(file: Path, maxHeight: Int): WallpaperFile {
        val copy = copyOf(file, maxHeight)
        copy?.let(::decodeCopy)?.let { return WallpaperFile.Still(it) }
        val picture = pictureIn(file)
        mediaFor(file, picture)?.let { return WallpaperFile.Brought(it) }
        val raster = picture?.let { decode(it, maxHeight, copy) }
        if (raster == null) {
            log.warn("Nothing in this build draws the wallpaper {}", file)
            return WallpaperFile.Refused(WallpaperTrouble.Unknown)
        }
        return WallpaperFile.Still(raster.toImageBitmap())
    }

    /** What draws [file] in place of the picture codec, or null for a picture that stands. */
    fun mediaFor(file: Path): WallpaperMedia? = mediaFor(file, pictureIn(file))

    private fun mediaFor(file: Path, picture: ByteArray?): WallpaperMedia? {
        if (picture != null && codec?.isAnimated(picture) != true) return null
        return media().firstOrNull { brought ->
            try {
                brought.reads(file)
            } catch (e: Exception) {
                log.warn("{} failed on {}", brought.id, file, e)
                false
            }
        }
    }

    /**
     * The bytes of [file] where the codec reads it. A video is not read whole to learn that it is no picture: the start of a
     * large file is asked about first.
     */
    private fun pictureIn(file: Path): ByteArray? {
        val codec = codec ?: return null
        val size = try {
            Files.size(file)
        } catch (_: IOException) {
            return null
        }
        if (size > OWN.maxSourceBytes) return null
        if (size > READ_WHOLE) {
            val start = Files.newInputStream(file).use { DataInputStream(it).run { ByteArray(START).also(::readFully) } }
            if (codec.measure(start) == null) return null
        }
        return Files.readAllBytes(file).takeIf { codec.measure(it) != null }
    }

    /** The picture no taller than [maxHeight], and kept as [copy] where it was taller. */
    private fun decode(picture: ByteArray, maxHeight: Int, copy: Path?): Raster? {
        val codec = codec ?: return null
        val size = codec.measure(picture) ?: return null
        if (maxHeight <= 0 || size.height <= maxHeight) return codec.decode(picture, limits = OWN)
        val width = (size.width.toLong() * maxHeight / size.height).toInt().coerceAtLeast(1)
        val scaled = codec.decode(picture, maxEdge = maxOf(width, maxHeight), limits = OWN) ?: return null
        copy?.let { keep(scaled, it) }
        return scaled
    }

    private fun decodeCopy(copy: Path): ImageBitmap? {
        if (runCatching { Files.size(copy) }.getOrDefault(0L) == 0L) return null
        return codec?.decode(Files.readAllBytes(copy), limits = OWN)?.toImageBitmap()
    }

    private fun copyOf(file: Path, maxHeight: Int): Path? {
        if (folder == null || maxHeight <= 0) return null
        val changed = runCatching { Files.getLastModifiedTime(file).toMillis() }.getOrNull() ?: return null
        return folder.resolve("${prefixOf(file)}${sha("$changed:h$maxHeight").take(HASH)}.png")
    }

    private fun prefixOf(file: Path) = "$COPY_PREFIX${sha(file.toAbsolutePath().toString()).take(HASH)}-"

    /** Written beside and moved over, so two windows at it never read half a file. The older copies of the same picture go. */
    private fun keep(raster: Raster, copy: Path) {
        try {
            val png = codec?.encodePng(raster) ?: return
            Files.createDirectories(copy.parent)
            val part = Files.createTempFile(copy.parent, "${copy.name}.", ".part")
            Files.write(part, png)
            Files.move(part, copy, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            val same = copy.name.substringBeforeLast('-')
            Files.newDirectoryStream(copy.parent) { it.name.startsWith(same) && it.extension == "png" && it.name != copy.name }.use { older ->
                older.forEach { val _ = Files.deleteIfExists(it) }
            }
        } catch (e: IOException) {
            log.warn("The wallpaper's copy could not be kept", e)
        }
    }

    internal companion object {
        /** The start of the name of a scaled copy. */
        const val COPY_PREFIX: String = "img-"

        private val log = LoggerFactory.getLogger(WallpaperReader::class.java)
        private const val HASH = 16

        /** The person's own picture, which may be as large as a camera makes them. */
        private val OWN = RasterLimits(maxPixels = 200_000_000L, maxSourceBytes = 256L * 1024 * 1024)
        private const val READ_WHOLE = 32L * 1024 * 1024
        private const val START = 1024 * 1024

        private fun sha(text: String): String =
            MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
    }
}

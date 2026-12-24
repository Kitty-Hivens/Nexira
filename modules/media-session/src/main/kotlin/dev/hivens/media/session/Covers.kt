package dev.hivens.media.session

import dev.hivens.playback.api.Picture
import org.slf4j.LoggerFactory
import java.nio.file.Files
import java.nio.file.Path

/**
 * Covers as files in [folder], since the desktop takes an address and no picture. Each gets a name of its own: a widget that
 * has read an address does not read it again. The one before stays, as a widget may still be reading it.
 */
internal class Covers(private val folder: Path) {
    private val written = ArrayDeque<Path>()
    private var serial = 0

    fun urlOf(picture: Picture): String? = try {
        if (serial == 0) clear()
        Files.createDirectories(folder)
        val file = folder.resolve("cover-${serial++}")
        Files.write(file, picture.bytes)
        written.addLast(file)
        while (written.size > KEPT) {
            val _ = Files.deleteIfExists(written.removeFirst())
        }
        file.toUri().toString()
    } catch (e: Exception) {
        log.warn("The cover could not be written for the desktop", e)
        null
    }

    /** What the last run left. */
    private fun clear() {
        if (!Files.isDirectory(folder)) return
        Files.newDirectoryStream(folder, "cover-*").use { left -> left.forEach { val _ = Files.deleteIfExists(it) } }
    }

    private companion object {
        const val KEPT = 2
        val log = LoggerFactory.getLogger(Covers::class.java)
    }
}

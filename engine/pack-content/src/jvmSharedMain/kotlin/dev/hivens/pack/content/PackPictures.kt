package dev.hivens.pack.content

import java.io.IOException
import java.io.InputStream
import java.net.URI
import java.net.URISyntaxException
import java.nio.file.Files
import java.nio.file.Path

/**
 * The pictures a pack carries in its own folder, which is all there is of a pack that came
 * as a file: no source publishes any for it.
 *
 * [icon] is the `icon.png` an exported pack has at its root. [banner] is the address of the
 * picture the pack's readme opens with, and only one on Modrinth's own host: a readme can
 * name any address, and showing a pack must not tell a stranger's server that it was shown.
 */
data class PackPictures(val icon: Path?, val banner: String?) {
    companion object {
        val NONE = PackPictures(null, null)

        /** What the folder [clientDir] carries. Reads the disk. */
        fun of(clientDir: Path): PackPictures = PackPictures(
            icon = clientDir.resolve(ICON).takeIf(Files::isRegularFile),
            banner = opening(clientDir.resolve(README))?.let(::firstPicture),
        )

        /** The first [HEAD_BYTES] of [file], or null where it does not read. */
        private fun opening(file: Path): String? = try {
            if (!Files.isRegularFile(file)) null
            else Files.newInputStream(file).use { it.head().decodeToString() }
        } catch (_: IOException) {
            null
        }

        /** `InputStream.readNBytes`, which Android 31 does not have. */
        private fun InputStream.head(): ByteArray {
            val buffer = ByteArray(HEAD_BYTES)
            var length = 0
            while (length < buffer.size) {
                val read = read(buffer, length, buffer.size - length)
                if (read < 0) break
                length += read
            }
            return buffer.copyOf(length)
        }

        private fun firstPicture(readme: String): String? =
            PICTURE.findAll(readme)
                .map { it.groupValues[1].ifEmpty { it.groupValues[2] } }
                .firstOrNull(::isModrinths)

        private fun isModrinths(address: String): Boolean = try {
            val uri = URI(address)
            uri.scheme == "https" && uri.host == MODRINTH_HOST && uri.userInfo == null
        } catch (_: URISyntaxException) {
            false
        }

        private const val ICON = "icon.png"
        private const val README = "README.md"
        private const val HEAD_BYTES = 16 * 1024
        private const val MODRINTH_HOST = "cdn.modrinth.com"

        /** A picture in Markdown or in the HTML a readme may hold. */
        private val PICTURE = Regex("""!\[[^\]]*]\(\s*<?([^\s)>]+)|<img\b[^>]*?\bsrc\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    }
}

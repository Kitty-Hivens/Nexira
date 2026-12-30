package dev.hivens.packs.api

import java.io.IOException
import java.io.InputStream

/**
 * A pack to make from nothing. [key] is what its progress is found by in [PackKeys.Installs], chosen by whoever asks: a
 * request whose key is still running does nothing.
 */
data class CreatePackRequest(
    val key: String,
    val name: String,
    val gameVersion: String,
    /** The loader as a pack's record names it, or null for none. */
    val loader: String? = null,
    /** The build of the loader, or blank for its latest. */
    val loaderVersion: String = "",
)

/** A pack to install out of [archive]. [key] is as in [CreatePackRequest]. */
class ImportPackRequest(val key: String, val archive: PackArchive)

/** A file with a pack in it, of any format a module brings ([PackFormatContribution]). */
interface PackArchive {
    val name: String

    /** Null where the platform gives no path, as with a document provider on Android. [openStream] reads the file in both cases. */
    val path: String?

    /** Opens the content. The caller closes the stream. Blocking. */
    fun openStream(): InputStream
}

/** Why a file is no pack to import. */
enum class ArchiveFault {
    /** It does not read as an archive: cut short, still being written, or damaged. */
    Damaged,

    /** It reads, and holds no pack. */
    NotAPack,
}

/** An import refused for the file itself. */
class PackArchiveRefused(val fault: ArchiveFault, message: String, cause: Throwable? = null) : IOException(message, cause)

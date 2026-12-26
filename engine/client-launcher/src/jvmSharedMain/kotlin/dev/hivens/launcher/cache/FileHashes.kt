package dev.hivens.launcher.cache

import dev.hivens.cache.Cache
import dev.hivens.transfer.DigestAlgorithm
import dev.hivens.transfer.of
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.BasicFileAttributes

/**
 * The digests of files, remembered on disk. Hashing reads the whole file, and a folder of a hundred and fifty mods is a
 * hundred and fifty full reads, which used to be made again on every launch. A file is the same file for as long as its
 * path, size and modification time are.
 */
class FileHashes(private val kept: Cache<String>) {
    /** The file's sha1, read from disk only when the file is new or has changed. Null when it cannot be read. */
    suspend fun sha1(file: Path): String? = withContext(Dispatchers.IO) {
        val attrs = runCatching { Files.readAttributes(file, BasicFileAttributes::class.java) }.getOrNull()
            ?: return@withContext null
        val key = "${file.toAbsolutePath().normalize()}|${attrs.size()}|${attrs.lastModifiedTime().toMillis()}"
        runCatching { kept.get(key) { DigestAlgorithm.SHA1.of(file) } }.getOrNull()
    }
}

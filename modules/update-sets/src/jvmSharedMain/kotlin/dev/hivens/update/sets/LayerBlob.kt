package dev.hivens.update.sets

import dev.hivens.files.resolveWithinRoot
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import java.security.MessageDigest
import java.util.zip.GZIPInputStream

/** The [size] bytes of a layer's archive from [offset] on, which are the contents of [file]. */
class HeldFile(val offset: Long, val size: Long, val file: Path)

/**
 * The archive of a [Layer]: the contents of its files one after another, in the order of their paths, with no header,
 * no name and no padding. What a file is called, how long it is and whether it is run are all in the index.
 *
 * So where each file starts in it is known from the index alone. Unpacking is cutting the stream at the sizes the index
 * gives, and an update fetches only the ranges of the files the running set lacks ([held]).
 */
object LayerBlob {

    /** The archive of [layer] from its fetched asset [asset], unpacked from what [Layer.packed] says it was packed as. The caller closes it. */
    fun open(layer: Layer, asset: Path): InputStream {
        val raw = Files.newInputStream(asset)
        return when (layer.packed?.encoding) {
            null -> raw
            Packed.GZIP -> GZIPInputStream(raw, 1 shl 16)
            else -> {
                raw.close()
                throw IOException("the layer '${layer.id}' is packed as '${layer.packed.encoding}', which this launcher does not read")
            }
        }
    }

    /** The paths of [layer] in the order their contents follow each other in its archive. */
    fun order(layer: Layer): List<String> = layer.files.keys.sorted()

    /**
     * The files of [layer] that [set] holds, whichever layer and path they are at there, each with where its contents
     * start in the archive of [layer]. Empty for a packed layer, whose asset is not its archive.
     */
    fun held(layer: Layer, set: InstalledSet): List<HeldFile> {
        if (layer.packed != null || layer.files.values.sumOf { it.size } != layer.size) return emptyList()
        val there = HashMap<String, Path>()
        for (other in set.index.layers) for ((path, file) in other.files) there.putIfAbsent(file.sha256, resolveWithinRoot(set.files, path))
        val held = ArrayList<HeldFile>()
        var offset = 0L
        for (path in order(layer)) {
            val file = layer.files.getValue(path)
            val source = there[file.sha256]?.takeIf { runCatching { Files.size(it) == file.size }.getOrDefault(false) }
            if (source != null && file.size > 0L) held += HeldFile(offset, file.size, source)
            offset += file.size
        }
        return held
    }

    /**
     * Unpacks the archive [archive] of [layer] into [root]: each file cut at the size the index gives, checked against
     * its SHA-256 before the next is read, and made executable where the index says so. Throws on the first file that
     * does not check or an archive longer or shorter than the files, leaving what was written for the caller to drop.
     */
    fun unpack(layer: Layer, archive: InputStream, root: Path) {
        val buffer = ByteArray(1 shl 16)
        for (path in order(layer)) {
            val file = layer.files.getValue(path)
            val target = resolveWithinRoot(root, path)
            target.parent?.let { Files.createDirectories(it) }
            val digest = MessageDigest.getInstance("SHA-256")
            Files.newOutputStream(target, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE).use { out ->
                var left = file.size
                while (left > 0) {
                    val n = archive.read(buffer, 0, minOf(buffer.size.toLong(), left).toInt())
                    if (n < 0) throw IOException("the archive of '${layer.id}' ends inside '$path'")
                    digest.update(buffer, 0, n)
                    out.write(buffer, 0, n)
                    left -= n
                }
            }
            val sha = digest.digest().toHex()
            if (sha != file.sha256) throw IOException("'$path' of '${layer.id}' is $sha, the index says ${file.sha256}")
            if (file.executable) target.toFile().setExecutable(true, false)
        }
        if (archive.read() >= 0) throw IOException("the archive of '${layer.id}' is longer than its files")
    }
}

internal fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it.toInt() and 0xff) }

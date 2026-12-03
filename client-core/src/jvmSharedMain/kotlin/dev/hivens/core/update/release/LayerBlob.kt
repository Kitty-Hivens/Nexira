package dev.hivens.core.update.release

import dev.hivens.core.io.resolveWithinRoot
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.SequenceInputStream
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import java.security.MessageDigest
import java.util.Enumeration
import java.util.zip.GZIPInputStream

/**
 * The archive of a [Layer]: the contents of its files one after another, in the order of their paths, with no header,
 * no name and no padding. What a file is called, how long it is and whether it is run are all in the index.
 *
 * So the archive of a layer a set already holds is made again from the set's files, byte for byte, which is what a
 * patch to the next release applies to, and unpacking is cutting the stream at the sizes the index gives.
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

    /** The archive of [layer] made from its files under [root], each opened only when the stream reaches it. The caller closes it. */
    fun read(layer: Layer, root: Path): InputStream {
        val files = order(layer).iterator()
        return SequenceInputStream(object : Enumeration<InputStream> {
            override fun hasMoreElements(): Boolean = files.hasNext()
            override fun nextElement(): InputStream = Files.newInputStream(resolveWithinRoot(root, files.next()))
        })
    }

    /** Writes the archive of [layer], made from its files under [root], to [out]. For the release build and for tests. */
    fun write(layer: Layer, root: Path, out: OutputStream) {
        read(layer, root).use { it.copyTo(out) }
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

    /** The SHA-256 of the archive of [layer] made from its files under [root]. */
    fun sha256(layer: Layer, root: Path): String {
        val digest = MessageDigest.getInstance("SHA-256")
        read(layer, root).use { input ->
            val buffer = ByteArray(1 shl 16)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
            }
        }
        return digest.digest().toHex()
    }
}

internal fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it.toInt() and 0xff) }

package dev.hivens.packaging

import java.io.File
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/**
 * The jar a release is packed as where its parts do not go apart: the AppImage and the application image.
 *
 * Compose puts the jars into one and takes the first file of each name, which is wrong for a file every jar has one of and a
 * reader wants all of. [finish] puts that right, and in the same rewrite:
 *
 * - drops the signatures. bcprov is signed by its makers, its signature does not hold under another manifest, and the JVM
 *   stops at it before `main` with "Invalid signature file digest".
 * - stores every entry as it is. The squashfs of an AppImage packs the classes better than a jar does and folds the many
 *   alike, and can do neither with what is packed already. About 22 MB of the AppImage.
 */
object MergedJar {
    private val SIGNATURE = Regex("META-INF/[^/]+\\.(SF|RSA|DSA|EC)", RegexOption.IGNORE_CASE)

    /** Rewrites [jar] in place, with what the jars of [parts] it is made of declare. */
    fun finish(jar: File, parts: Iterable<File>) {
        val declared = declarations(parts)
        val stored = File(jar.parentFile, "${jar.name}.stored")
        ZipFile(jar).use { merged ->
            ZipOutputStream(stored.outputStream().buffered()).use { out ->
                out.setMethod(ZipOutputStream.STORED)
                for (entry in merged.entries()) {
                    if (SIGNATURE.matches(entry.name)) continue
                    val data = declared[entry.name] ?: if (entry.isDirectory) ByteArray(0) else merged.getInputStream(entry).use { it.readBytes() }
                    out.putNextEntry(ZipEntry(entry.name).apply {
                        method = ZipEntry.STORED
                        size = data.size.toLong()
                        compressedSize = data.size.toLong()
                        crc = CRC32().apply { update(data) }.value
                    })
                    out.write(data)
                    out.closeEntry()
                }
            }
        }
        check(jar.delete() && stored.renameTo(jar)) { "$jar was not replaced by $stored" }
    }

    /** Every declaration of [parts] by the name of its file, the lines in the order of the parts and none of them twice. */
    internal fun declarations(parts: Iterable<File>): Map<String, ByteArray> {
        val lines = LinkedHashMap<String, LinkedHashSet<String>>()
        for (part in parts.filter { it.isFile && it.extension == "jar" }) {
            ZipFile(part).use { zip ->
                for (entry in zip.entries()) {
                    if (entry.isDirectory || !isDeclaration(entry.name)) continue
                    lines.getOrPut(entry.name, ::LinkedHashSet) += zip.getInputStream(entry).bufferedReader().use { it.readLines() }.filter(String::isNotBlank)
                }
            }
        }
        return lines.mapValues { (_, all) -> all.joinToString("\n", postfix = "\n").toByteArray() }
    }

    /** What provides a service, and the modules compiled in, each of which names itself. */
    private fun isDeclaration(name: String): Boolean = name.startsWith("META-INF/services/") || name == "META-INF/nexira/compiled-module"
}

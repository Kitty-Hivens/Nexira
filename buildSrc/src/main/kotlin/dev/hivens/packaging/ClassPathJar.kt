package dev.hivens.packaging

import java.io.File
import java.net.URI
import java.time.LocalDateTime
import java.util.jar.Attributes
import java.util.jar.JarFile
import java.util.jar.Manifest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * A jar that holds nothing but the names of others beside it, so a class path of hundreds is one entry of a command line.
 *
 * Windows takes 32767 characters of a command and refuses a longer one. The same names give the same bytes.
 */
internal object ClassPathJar {
    fun write(jar: File, beside: List<String>) {
        val manifest = Manifest().apply {
            mainAttributes[Attributes.Name.MANIFEST_VERSION] = "1.0"
            mainAttributes[Attributes.Name.CLASS_PATH] = beside.joinToString(" ") { URI(null, null, it, null).rawPath }
        }
        ZipOutputStream(jar.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry(JarFile.MANIFEST_NAME).apply { timeLocal = LocalDateTime.of(1980, 1, 1, 0, 0) })
            manifest.write(zip)
            zip.closeEntry()
        }
    }
}

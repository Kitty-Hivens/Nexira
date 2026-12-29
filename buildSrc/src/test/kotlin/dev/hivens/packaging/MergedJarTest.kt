package dev.hivens.packaging

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** One jar out of many, which has to say what each of them said. */
class MergedJarTest {
    private val dir: File = createTempDirectory("merged-jar").toFile()

    @AfterTest
    fun cleanUp() {
        dir.deleteRecursively()
    }

    private fun jar(name: String, vararg entries: Pair<String, String>): File = dir.resolve(name).apply {
        ZipOutputStream(outputStream()).use { out ->
            for ((path, text) in entries) {
                out.putNextEntry(ZipEntry(path))
                out.write(text.toByteArray())
                out.closeEntry()
            }
        }
    }

    private fun ZipFile.text(name: String): String? = getEntry(name)?.let { entry -> getInputStream(entry).bufferedReader().use { it.readText() } }

    @Test
    fun `a service two jars provide keeps both, in the order of the jars and none twice`() {
        val parts = listOf(
            jar("gl.jar", "$SERVICE" to "a.Gl", "a/Gl.class" to "gl"),
            jar("software.jar", "$SERVICE" to "a.Software\n\na.Gl\n", "a/Software.class" to "software"),
        )
        // What Compose makes of the two: the first file of each name.
        val merged = jar("merged.jar", "$SERVICE" to "a.Gl", "a/Gl.class" to "gl", "a/Software.class" to "software")
        MergedJar.finish(merged, parts + dir.resolve("a folder"))
        ZipFile(merged).use {
            assertEquals("a.Gl\na.Software\n", it.text(SERVICE))
            assertEquals("software", it.text("a/Software.class"), "what is not a declaration is left as it is")
        }
    }

    @Test
    fun `nothing in it is packed or signed`() {
        val merged = jar("merged.jar", "META-INF/BCKEY.SF" to "x", "META-INF/BCKEY.RSA" to "x", "META-INF/MANIFEST.MF" to "m", "a/A.class" to "a".repeat(100))
        MergedJar.finish(merged, emptyList())
        ZipFile(merged).use { zip ->
            assertNull(zip.getEntry("META-INF/BCKEY.SF"))
            assertNull(zip.getEntry("META-INF/BCKEY.RSA"))
            assertEquals(listOf("META-INF/MANIFEST.MF", "a/A.class"), zip.entries().asSequence().map { it.name }.toList())
            assertTrue(zip.entries().asSequence().all { it.method == ZipEntry.STORED })
        }
        assertEquals(listOf("merged.jar"), dir.list()?.toList(), "it is rewritten in place")
    }

    private companion object {
        const val SERVICE = "META-INF/services/a.Targets"
    }
}

package dev.hivens.assembly

import java.io.File
import java.nio.file.Path
import java.util.jar.JarEntry
import java.util.jar.JarFile
import java.util.jar.JarOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import org.junit.jupiter.api.io.TempDir

class BootstrapTest {
    @TempDir
    lateinit var folder: Path

    private fun jar(name: String, entry: String): File = folder.resolve(name).toFile().apply {
        parentFile.mkdirs()
        JarOutputStream(outputStream()).use { it.putNextEntry(JarEntry(entry)); it.write(1) }
    }

    @Test
    fun `the modules are named in order and from where the bootstrapper lies`() {
        val modules = listOf(jar("a launcher/modules/000-b.jar", "B.class"), jar("a launcher/modules/001-a name.jar", "A.class"))
        val into = folder.resolve("a launcher/boot.jar").toFile()
        bootstrap(jar("from.jar", "dev/hivens/boot/Boot.class"), into, modules)
        JarFile(into).use { made ->
            assertEquals("modules/000-b.jar modules/001-a%20name.jar", made.manifest.mainAttributes.getValue("Class-Path"))
            assertNotNull(made.getEntry("dev/hivens/boot/Boot.class"))
        }
    }
}

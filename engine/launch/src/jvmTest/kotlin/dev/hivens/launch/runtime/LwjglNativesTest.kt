package dev.hivens.launch.runtime

import dev.hivens.launch.api.loader.MavenCoord
import dev.hivens.launch.runtime.loader.ResolvedLibrary
import dev.hivens.launch.runtime.loader.ResolvedRuntime
import java.nio.file.Files
import java.nio.file.Path
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The loader says what LWJGL a game has and with which natives, and only what nobody brought is named as missing. */
class LwjglNativesTest {

    private fun runtime(libraries: List<String>, natives: List<String> = emptyList()) = ResolvedRuntime(
        libraries = libraries.map { MavenCoord.parse(it) }.map { ResolvedLibrary(it, Path.of(it.relativePath)) },
        clientJar = Path.of("client.jar"), mainClass = "Main", assetIndexId = "1",
        natives = natives.map { Path.of(it) },
    )

    private fun missing(libraries: List<String>, natives: List<String> = emptyList()): List<String> =
        missingLwjglNatives(runtime(libraries, natives), "natives-linux-arm64").map { it.relativePath.substringAfterLast('/') }

    /** Minecraft left GLFW for SDL in 26.3, and the natives built for a phone hold GLFW alone. */
    @Test
    fun `a game that opens its window through SDL needs it among the natives of the host`() {
        val dir = Files.createTempDirectory("nexira-natives-")
        fun jar(name: String, vararg entries: String): Path = dir.resolve(name).also { path ->
            ZipOutputStream(Files.newOutputStream(path)).use { zip -> entries.forEach { zip.putNextEntry(ZipEntry(it)) } }
        }
        try {
            val phone = listOf(jar("lwjgl.jar", "arm64/liblwjgl.so"), jar("host.jar", "arm64/libglfw.so"))
            val sdl = runtime(listOf("org.lwjgl:lwjgl:3.4.3-mojang", "org.lwjgl:lwjgl-sdl:3.4.3-mojang"))

            assertFalse(opensWindow(sdl, phone))
            assertTrue(opensWindow(sdl, phone + listOf(jar("later.jar", "arm64/libSDL3.so"))), "natives that bring it are enough")
            assertTrue(opensWindow(runtime(listOf("org.lwjgl:lwjgl:3.4.1", "org.lwjgl:lwjgl-glfw:3.4.1")), phone), "26.2 and older")
        } finally {
            dir.toFile().deleteRecursively()
        }
    }

    @Test
    fun `every module with no native is named at its own release, a variant's suffix dropped`() {
        assertEquals(
            listOf("lwjgl-3.4.1-natives-linux-arm64.jar", "lwjgl-glfw-3.4.1-natives-linux-arm64.jar"),
            missing(listOf("org.lwjgl:lwjgl:3.4.1-unsafe", "org.lwjgl:lwjgl-glfw:3.4.1", "com.google.guava:guava:33")),
        )
    }

    @Test
    fun `a native the loader brought is not brought again, whichever way it is named`() {
        val modules = listOf("org.lwjgl:lwjgl:3.4.1", "org.lwjgl:lwjgl-opengl:3.4.1")
        assertEquals(emptyList(), missing(modules, listOf("lwjgl-3.4.1-natives-linux-arm64.jar", "lwjgl-opengl-natives-linux-arm64-3.4.1.jar")))
        // The core's name starts every other module's, and one is not taken for another.
        assertEquals(listOf("lwjgl-3.4.1-natives-linux-arm64.jar"), missing(modules, listOf("lwjgl-opengl-3.4.1-natives-linux-arm64.jar")))
    }

    @Test
    fun `a game on SDL has its natives named, Mojang's variant by its release, and Vulkan has none to name`() {
        assertEquals(
            listOf("lwjgl-3.4.3-natives-linux-arm64.jar", "lwjgl-sdl-3.4.3-natives-linux-arm64.jar", "lwjgl-freetype-3.4.3-natives-linux-arm64.jar"),
            missing(listOf("org.lwjgl:lwjgl:3.4.3-mojang", "org.lwjgl:lwjgl-sdl:3.4.3-mojang", "org.lwjgl:lwjgl-freetype:3.4.3-mojang-2.15.0", "org.lwjgl:lwjgl-vulkan:3.4.3-mojang")),
        )
    }

    @Test
    fun `nothing is named where LWJGL publishes none, or where there is no LWJGL 3`() {
        assertEquals(emptyList(), missing(listOf("org.lwjgl:lwjgl:3.2.2")))
        assertEquals(emptyList(), missing(listOf("org.lwjgl.lwjgl:lwjgl:2.9.4-nightly-20150209")))
    }

    @Test
    fun `a game on LWJGL 2 gets the natives built for its system, and only where nobody brought any`() {
        val old = listOf("org.lwjgl.lwjgl:lwjgl:2.9.4-nightly-20150209")
        fun given(classifier: String, natives: List<String> = emptyList(), libraries: List<String> = old) =
            lwjgl2NativesFor(runtime(libraries, natives), classifier)?.coord?.version
        assertEquals("2.9.3-linux-arm64", given("natives-linux-arm64", natives = listOf("jinput-platform-2.0.5-natives-linux.jar")))
        assertEquals("2.9.3-rc1-osx-arm64", given("natives-macos-arm64"))
        assertEquals(null, given("natives-windows-arm64"), "there is no Java 8 to run it on")
        assertEquals(null, given("natives-linux-arm64", natives = listOf("lwjgl-platform-2.9.4+legacyfabric.8-natives-linux.jar")), "Legacy Fabric brings its own")
        assertEquals(null, given("natives-linux-arm64", libraries = listOf("org.lwjgl:lwjgl:3.4.1")))
    }
}

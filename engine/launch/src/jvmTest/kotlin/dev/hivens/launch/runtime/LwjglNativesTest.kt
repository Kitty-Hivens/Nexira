package dev.hivens.launch.runtime

import dev.hivens.launch.api.loader.MavenCoord
import dev.hivens.launch.runtime.loader.ResolvedLibrary
import dev.hivens.launch.runtime.loader.ResolvedRuntime
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals

/** The loader says what LWJGL a game has and with which natives, and only what nobody brought is named as missing. */
class LwjglNativesTest {

    private fun missing(libraries: List<String>, natives: List<String> = emptyList()): List<String> =
        missingLwjglNatives(
            ResolvedRuntime(
                libraries = libraries.map { MavenCoord.parse(it) }.map { ResolvedLibrary(it, Path.of(it.relativePath)) },
                clientJar = Path.of("client.jar"), mainClass = "Main", assetIndexId = "1",
                natives = natives.map { Path.of(it) },
            ),
            "natives-linux-arm64",
        ).map { it.relativePath.substringAfterLast('/') }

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
    fun `nothing is named where LWJGL publishes none, or where there is no LWJGL 3`() {
        assertEquals(emptyList(), missing(listOf("org.lwjgl:lwjgl:3.2.2")))
        assertEquals(emptyList(), missing(listOf("org.lwjgl.lwjgl:lwjgl:2.9.4-nightly-20150209")))
    }
}

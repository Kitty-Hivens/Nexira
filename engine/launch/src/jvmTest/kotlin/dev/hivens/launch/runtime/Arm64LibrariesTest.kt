package dev.hivens.launch.runtime

import dev.hivens.launch.api.loader.MavenCoord
import dev.hivens.launch.runtime.loader.ResolvedLibrary
import dev.hivens.launch.runtime.loader.ResolvedRuntime
import kotlinx.coroutines.test.runTest
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What Minecraft 1.13 to 1.18.2 names was never built for arm64, and another release stands in for it there alone. */
class Arm64LibrariesTest {

    private val modules = listOf("lwjgl", "lwjgl-jemalloc", "lwjgl-openal", "lwjgl-opengl", "lwjgl-glfw", "lwjgl-stb", "lwjgl-tinyfd")

    private fun runtime(libraries: List<String>, natives: List<String> = emptyList()) = ResolvedRuntime(
        libraries = libraries.map { MavenCoord.parse(it) }.map { ResolvedLibrary(it, Path.of(it.relativePath)) },
        clientJar = Path.of("client.jar"), mainClass = "Main", assetIndexId = "1",
        natives = natives.map { Path.of(it) },
    )

    /** 1.16.5 as Mojang lists it, each module once for its jar and once more for its natives. */
    private fun game(lwjgl: String, vararg others: String) =
        runtime(listOf("com.mojang:brigadier:1.0.17") + (modules + modules).map { "org.lwjgl:$it:$lwjgl" } + others)

    private suspend fun ResolvedRuntime.on(classifier: String) = fittedToArm64(classifier) { Path.of(it.coord.relativePath) }

    private val ResolvedRuntime.names get() = libraries.map { it.path.fileName.toString() }

    @Test
    fun `the whole of LWJGL comes from one release, its natives with it, on Linux and Windows`() = runTest {
        for (system in listOf("linux", "windows")) for (own in listOf("3.1.6", "3.2.1", "3.2.2")) {
            val fitted = game(own, "com.mojang:text2speech:1.10.3").on("natives-$system-arm64")
            val natives = modules.map { "$it-3.3.2-natives-$system-arm64.jar" }

            assertEquals(
                listOf("brigadier-1.0.17.jar") + modules.flatMap { listOf("$it-3.3.2.jar", "$it-3.3.2-natives-$system-arm64.jar") } + "text2speech-1.10.3.jar",
                fitted.names, "$system, $own: nothing twice, nothing of the old release and nothing else touched",
            )
            assertEquals(natives, fitted.natives.map { it.fileName.toString() }, "$system, $own")
            assertTrue(missingLwjglNatives(fitted, "natives-$system-arm64").isEmpty(), "and nothing is looked for after it")
        }
    }

    /** The GLFW jar is the one that leaves the icon of the window alone, which GLFW refuses on macOS with an error. */
    @Test
    fun `on macOS GLFW, the bridge to Objective-C and the oldest narrator are builds that run there`() = runTest {
        val fitted = game("3.2.1", "com.mojang:text2speech:1.10.3", "ca.weblite:java-objc-bridge:1.0.0").on("natives-macos-arm64")

        assertEquals(
            listOf("brigadier-1.0.17.jar") +
                modules.flatMap { listOf(if (it == "lwjgl-glfw") "lwjgl-glfw-3.3.1-mmachina.1.jar" else "$it-3.3.1.jar", "$it-3.3.1-natives-macos-arm64.jar") } +
                listOf("text2speech-1.10.4.jar", "java-objc-bridge-1.1.0-mmachina.1.jar"),
            fitted.names,
        )
        assertEquals(modules.map { "$it-3.3.1-natives-macos-arm64.jar" }, fitted.natives.map { it.fileName.toString() })
        assertEquals(listOf("text2speech-1.11.3.jar"), runtime(listOf("com.mojang:text2speech:1.11.3")).on("natives-macos-arm64").names, "a later one bears a missing JNA")
    }

    /** 1.12.2 is on LWJGL 2, which comes from elsewhere, and asks for the same narrator. */
    @Test
    fun `what a Mac needs beside LWJGL is replaced for a game on LWJGL 2 too`() = runTest {
        val old = runtime(listOf("org.lwjgl.lwjgl:lwjgl:2.9.2-nightly-20140822", "com.mojang:text2speech:1.10.3"))
        assertEquals(listOf("lwjgl-2.9.2-nightly-20140822.jar", "text2speech-1.10.4.jar"), old.on("natives-macos-arm64").names)
        assertEquals(old, old.on("natives-linux-arm64"))
    }

    @Test
    fun `a LWJGL that runs on arm64, or that somebody brought the natives of, is left as it is`() = runTest {
        for (kept in listOf(
            runtime(listOf("org.lwjgl:lwjgl:3.4.1-unsafe", "org.lwjgl:lwjgl-glfw:3.4.1")),
            runtime(listOf("org.lwjgl:lwjgl:3.3.1", "org.lwjgl:lwjgl-glfw:3.3.1")),
            runtime(listOf("org.lwjgl:lwjgl:3.2.2"), natives = listOf("lwjgl-3.2.2-natives-linux-arm64.jar")),
        )) assertEquals(kept, kept.on("natives-linux-arm64"))
    }

    /** Half of it at another release would be two of LWJGL in one game, and a game refused by name is better than that. */
    @Test
    fun `a module nothing is pinned for leaves the whole of LWJGL alone`() = runTest {
        val odd = runtime(listOf("org.lwjgl:lwjgl:3.2.2", "org.lwjgl:lwjgl-nanovg:3.2.2"))
        assertEquals(odd, odd.on("natives-linux-arm64"))
    }
}

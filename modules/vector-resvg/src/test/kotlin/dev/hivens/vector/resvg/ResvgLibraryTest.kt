package dev.hivens.vector.resvg

import java.net.URLClassLoader
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Unpacking a bundle, which is arithmetic over files and needs no library at all.
 *
 * Whether the unpacked library then draws anything is [LiveResvgProbe]'s question, and the natives workflow
 * asks it of every binary before it is uploaded.
 */
class ResvgLibraryTest {

    private fun bundle(root: Path, platform: String, fingerprint: String, body: String = "not really a library"): Path {
        val dir = root.resolve("dev/hivens/vector/natives/$platform").createDirectories()
        dir.resolve(ResvgLibrary.libraryName(platform)).writeText(body)
        dir.resolve("LICENSE-MIT").writeText("the terms")
        dir.resolve("index.txt").writeText(
            listOf(fingerprint, ResvgLibrary.libraryName(platform), "LICENSE-MIT").joinToString("\n") + "\n",
        )
        return dir
    }

    private fun loaderOver(root: Path): ClassLoader =
        URLClassLoader(arrayOf(root.toUri().toURL()), null)

    @Test
    fun `a bundle is unpacked under its fingerprint and the library is answered`() {
        val resources = Files.createTempDirectory("resvg-resources")
        val cache = Files.createTempDirectory("resvg-cache")
        bundle(resources, "linux-x64", "0.51.0-abc", body = "the library")

        val library = assertNotNull(ResvgLibrary.deploy(loaderOver(resources), cache, "linux-x64"))

        assertEquals(cache.resolve("0.51.0-abc").resolve("libresvg.so"), library)
        assertEquals("the library", library.readText())
        assertEquals("the terms", library.resolveSibling("LICENSE-MIT").readText())
    }

    @Test
    fun `an assembly carrying no bundle for this platform is not a failure`() {
        val resources = Files.createTempDirectory("resvg-resources")
        val cache = Files.createTempDirectory("resvg-cache")
        bundle(resources, "linux-x64", "0.51.0-abc")

        assertNull(ResvgLibrary.deploy(loaderOver(resources), cache, "windows-x64"))
    }

    @Test
    fun `a bundle already unpacked is used as it stands`() {
        val resources = Files.createTempDirectory("resvg-resources")
        val cache = Files.createTempDirectory("resvg-cache")
        bundle(resources, "linux-x64", "0.51.0-abc", body = "the library")
        val loader = loaderOver(resources)

        val first = assertNotNull(ResvgLibrary.deploy(loader, cache, "linux-x64"))
        // What another process mapped is what this one must get, so an unpack that happened already is not
        // repeated and the file is never written over.
        first.writeText("mapped by somebody")
        val second = assertNotNull(ResvgLibrary.deploy(loader, cache, "linux-x64"))

        assertEquals(first, second)
        assertEquals("mapped by somebody", second.readText())
        assertEquals(1, Files.list(cache).use { it.count().toInt() })
    }

    @Test
    fun `a new fingerprint unpacks beside the old one rather than over it`() {
        val resources = Files.createTempDirectory("resvg-resources")
        val cache = Files.createTempDirectory("resvg-cache")
        bundle(resources, "linux-x64", "0.51.0-abc")
        ResvgLibrary.deploy(loaderOver(resources), cache, "linux-x64")

        val upgraded = Files.createTempDirectory("resvg-resources")
        bundle(upgraded, "linux-x64", "0.52.0-def")
        val library = assertNotNull(ResvgLibrary.deploy(loaderOver(upgraded), cache, "linux-x64"))

        assertTrue(library.startsWith(cache.resolve("0.52.0-def")))
        assertTrue(Files.isRegularFile(cache.resolve("0.51.0-abc").resolve("libresvg.so")))
    }

    @Test
    fun `an index naming a path outside the bundle is refused`() {
        val resources = Files.createTempDirectory("resvg-resources")
        val cache = Files.createTempDirectory("resvg-cache")
        val dir = bundle(resources, "linux-x64", "0.51.0-abc")
        dir.resolve("index.txt").writeText("0.51.0-abc\n../../escaped.so\n")

        assertFailsWith<IllegalArgumentException> { ResvgLibrary.deploy(loaderOver(resources), cache, "linux-x64") }
        assertEquals(0, Files.list(cache).use { it.count().toInt() })
    }

    @Test
    fun `an index naming a file the bundle does not carry is refused`() {
        val resources = Files.createTempDirectory("resvg-resources")
        val cache = Files.createTempDirectory("resvg-cache")
        val dir = bundle(resources, "linux-x64", "0.51.0-abc")
        dir.resolve("index.txt").writeText("0.51.0-abc\nlibresvg.so\nnot-in-here\n")

        assertFailsWith<IllegalStateException> { ResvgLibrary.deploy(loaderOver(resources), cache, "linux-x64") }
    }

    @Test
    fun `each platform names the library the way its own loader does`() {
        assertEquals("libresvg.so", ResvgLibrary.libraryName("linux-x64"))
        assertEquals("resvg.dll", ResvgLibrary.libraryName("windows-x64"))
        assertEquals("libresvg.dylib", ResvgLibrary.libraryName("macos-arm64"))
    }

    @Test
    fun `the platform token is the one the bundles are named by`() {
        assertTrue(
            ResvgLibrary.nativesPlatform() in listOf(
                "linux-x64", "linux-arm64", "windows-x64", "windows-arm64", "macos-x64", "macos-arm64",
            ),
            "the token was ${ResvgLibrary.nativesPlatform()}",
        )
    }
}

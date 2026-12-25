package dev.hivens.core.smrt

import dev.hivens.packs.api.BuildEntry
import dev.hivens.packs.api.EntryProject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class ModIconResolverTest {

    @Test
    fun `direct iconUrl wins -- no API call`() = runBlocking {
        var apiCalls = 0
        val r = ModIconResolver { apiCalls++; "should-not-be-called" }
        val url = r.resolve(modWith(
            icon = "https://cdn/direct.png",
            modrinth = "abc",
        ))
        assertEquals("https://cdn/direct.png", url)
        assertEquals(0, apiCalls, "direct URL should short-circuit the API")
    }

    @Test
    fun `Modrinth source -- API lookup returns the icon`() = runBlocking {
        val r = ModIconResolver { pid -> if (pid == "EsAfCjCV") "https://cdn.modrinth/EsAfCjCV/icon.png" else null }
        val url = r.resolve(modWith(
            modrinth = "EsAfCjCV",
        ))
        assertEquals("https://cdn.modrinth/EsAfCjCV/icon.png", url)
    }

    @Test
    fun `Modrinth source -- second call for same project_id hits cache`() = runBlocking {
        var apiCalls = 0
        val r = ModIconResolver { _ -> apiCalls++; "https://cdn/icon.png" }
        val mod = modWith(modrinth = "abc")

        r.resolve(mod)
        r.resolve(mod)
        r.resolve(mod)

        assertEquals(1, apiCalls, "second + third call should hit the cache")
    }

    /**
     * A failure is not an answer, and the cache keeps only answers.
     *
     * It used to keep both, which is how the mod a person had just installed --
     * the one still being looked up when the list rescanned and cancelled the
     * lookup -- ended up with a letter avatar for the rest of the session while
     * every mod already sitting in the folder kept its art.
     */
    @Test
    fun `Modrinth source -- a failed lookup is reported and asked again`() = runBlocking {
        var apiCalls = 0
        val r = ModIconResolver { _ ->
            apiCalls++
            if (apiCalls == 1) throw RuntimeException("boom") else "https://cdn/icon.png"
        }
        val mod = modWith(modrinth = "abc")

        // Thrown, not answered with null: null is what "this project has no icon"
        // looks like, and the caller writes that down.
        assertFailsWith<RuntimeException> { r.resolve(mod) }
        assertEquals("https://cdn/icon.png", r.resolve(mod), "the second ask is allowed to succeed")
        assertEquals(2, apiCalls)
    }

    /**
     * The hole the first pass left: only cancellation propagated, and an ordinary
     * failure still came back as a bare null. A caller cannot tell that from "the
     * catalogue has never seen this file", so it filed it as one.
     */
    @Test
    fun `resolveByFile -- a failed lookup is reported rather than read as no icon`() = runBlocking {
        var calls = 0
        val r = ModIconResolver(
            resolveProjectIcon = { "unused" },
            resolveIconByHash = { _ ->
                calls++
                if (calls == 1) throw RuntimeException("rate limited") else "https://cdn/icon.png"
            },
        )
        val file = Files.createTempFile("mod", ".jar").also { Files.write(it, byteArrayOf(4, 2)) }
        try {
            assertFailsWith<RuntimeException> { r.resolveByFile(file) }
            assertEquals("https://cdn/icon.png", r.resolveByFile(file))
            assertEquals(2, calls)
        } finally {
            Files.deleteIfExists(file)
        }
    }

    /**
     * Cancellation is the failure this actually saw in the wild: the prefetch runs
     * on the composition, so leaving the screen or rescanning the folder kills
     * whatever is in flight. It has to come back out rather than be written down.
     */
    @Test
    fun `a cancelled lookup propagates and leaves the cache empty`() = runBlocking {
        var calls = 0
        val r = ModIconResolver(
            resolveProjectIcon = { "unused" },
            resolveIconByHash = { _ ->
                calls++
                if (calls == 1) throw CancellationException("left the composition") else "https://cdn/icon.png"
            },
        )
        val file = Files.createTempFile("mod", ".jar").also { Files.write(it, byteArrayOf(7)) }
        try {
            assertFailsWith<CancellationException> { r.resolveByFile(file) }
            assertEquals("https://cdn/icon.png", r.resolveByFile(file))
            assertEquals(2, calls)
        } finally {
            Files.deleteIfExists(file)
        }
    }

    @Test
    fun `Modrinth source -- API returns null is cached too`() = runBlocking {
        var apiCalls = 0
        val r = ModIconResolver { _ -> apiCalls++; null }
        val mod = modWith(modrinth = "noicon")

        assertNull(r.resolve(mod))
        assertNull(r.resolve(mod))
        assertEquals(1, apiCalls)
    }

    @Test
    fun `an entry of no project never asks for a project icon`() = runBlocking {
        var projectCalls = 0
        val r = ModIconResolver { _ -> projectCalls++; "x" }
        val url = r.resolve(modWith())
        assertNull(url, "nothing resolves a hash here, so there is no icon to find")
        assertEquals(0, projectCalls, "a project id is Modrinth's, and this entry has none")
    }

    @Test
    fun `an entry of no project whose bytes nobody knows has no icon`() = runBlocking {
        val r = ModIconResolver { _ -> "ignored" }
        val url = r.resolve(modWith())
        assertNull(url)
    }

    /**
     * Asking CurseForge about a project needs a CurseForge key, which this
     * launcher does not hold. The manifest already carries the file's sha1 and
     * Modrinth answers that for anyone, so a mod published in both places keeps
     * its icon and nobody has to ask CurseForge anything.
     */
    @Test
    fun `a curseforge entry resolves through the file hash`() = runBlocking {
        var asked: String? = null
        val r = ModIconResolver(
            resolveProjectIcon = { "unused-by-this-path" },
            resolveIconByHash  = { sha1 -> asked = sha1; "https://cdn.modrinth/by-hash/icon.png" },
        )
        val url = r.resolve(modWith(
            project = EntryProject(EntrySources.CURSEFORGE, "69162"),
        ))
        assertEquals("https://cdn.modrinth/by-hash/icon.png", url)
        assertEquals("0".repeat(40), asked, "the hash asked about is the one the manifest declared")
    }

    /** A file neither host knows falls through to the letter avatar, asked once. */
    @Test
    fun `an entry no host knows is asked about once`() = runBlocking {
        var calls = 0
        val r = ModIconResolver(resolveProjectIcon = { "unused" }, resolveIconByHash = { calls++; null })
        val mod = modWith(
            project = EntryProject(EntrySources.CURSEFORGE, "1"),
        )

        assertNull(r.resolve(mod))
        assertNull(r.resolve(mod))
        assertEquals(1, calls, "a null answer is cached like any other")
    }

    /**
     * One cache, because it is keyed by the thing being asked about rather than by
     * who is asking: the same jar reached through the manifest and through the
     * installed file is one lookup, not two.
     */
    @Test
    fun `the manifest path and the file path share the hash cache`() = runBlocking {
        var calls = 0
        val r = ModIconResolver(
            resolveProjectIcon = { "unused" },
            resolveIconByHash  = { calls++; "https://cdn.modrinth/shared/icon.png" },
        )
        val bytes = byteArrayOf(1, 2, 3, 4)
        val file = Files.createTempFile("mod", ".jar").also { Files.write(it, bytes) }
        try {
            val byFile = r.resolveByFile(file)
            val byManifest = r.resolve(modWith(
                project = EntryProject(EntrySources.CURSEFORGE, "1"),
                sha1    = sha1Of(bytes),
            ))
            assertEquals(byFile, byManifest)
            assertEquals(1, calls, "the same hash from two directions is one lookup")
        } finally {
            Files.deleteIfExists(file)
        }
    }

    private fun sha1Of(bytes: ByteArray): String =
        java.security.MessageDigest.getInstance("SHA-1").digest(bytes).joinToString("") { "%02x".format(it) }

    @Test
    fun `blank iconUrl falls through to Modrinth lookup`() = runBlocking {
        val r = ModIconResolver { pid -> "https://cdn.modrinth/$pid/icon.png" }
        val url = r.resolve(modWith(
            icon = "   ",
            modrinth = "abc",
        ))
        assertEquals("https://cdn.modrinth/abc/icon.png", url, "blank URL should not be treated as resolved")
    }

    @Test
    fun `resolveByFile -- hashes the file and resolves via Modrinth, cached per hash`() = runBlocking {
        var calls = 0
        val r = ModIconResolver(
            resolveProjectIcon = { "unused-by-this-path" },
            resolveIconByHash  = { sha1 -> calls++; "https://cdn.modrinth/$sha1/icon.png" },
        )
        val file = Files.createTempFile("mod", ".jar").also { Files.write(it, byteArrayOf(1, 2, 3, 4)) }
        try {
            val first = r.resolveByFile(file)
            val second = r.resolveByFile(file)
            assertNotNull(first)
            assertEquals(first, second)
            assertEquals(1, calls, "same file hashes to the same key -- one lookup")
        } finally {
            Files.deleteIfExists(file)
        }
    }

    @Test
    fun `resolveByFile -- unknown hash returns null and is cached`() = runBlocking {
        var calls = 0
        val r = ModIconResolver(resolveProjectIcon = { "unused" }, resolveIconByHash = { calls++; null })
        val file = Files.createTempFile("mod", ".jar").also { Files.write(it, byteArrayOf(9)) }
        try {
            assertNull(r.resolveByFile(file))
            assertNull(r.resolveByFile(file))
            assertEquals(1, calls, "an unknown (404) hash is cached so we don't keep hitting Modrinth")
        } finally {
            Files.deleteIfExists(file)
        }
    }

    @Test
    fun `resolveByFile -- unreadable file returns null without a lookup`() = runBlocking {
        var calls = 0
        val r = ModIconResolver(resolveProjectIcon = { "unused" }, resolveIconByHash = { calls++; "x" })
        assertNull(r.resolveByFile(Path.of("/no/such/file/here.jar")))
        assertEquals(0, calls, "a file that can't be hashed should not trigger a network lookup")
    }

    /** An entry with the picture [icon] the build names, of the Modrinth project [modrinth] or of [project]. */
    private fun modWith(
        icon: String? = null,
        modrinth: String? = null,
        project: EntryProject? = modrinth?.let { EntryProject(EntrySources.MODRINTH, it) },
        sha1: String = "0".repeat(40),
    ) = BuildEntry(path = "mods/test.jar", key = "test", sha1 = sha1, size = 1L, iconUrl = icon, project = project)
}

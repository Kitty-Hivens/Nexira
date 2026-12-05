package dev.hivens.module

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * What a module says about itself, read and written back.
 *
 * The round trip matters more than it looks: a build writes this into an artifact and a loader reads it out of one,
 * and the two are different programs. A field written in a form the reader does not take is a module that compiles,
 * ships and then does not load, with nothing in the build to say so.
 */
class ModuleManifestTest {

    private val window = ModuleManifest(
        id = "nexira.window.sdl",
        version = ApiVersion(1, 0),
        name = "SDL windows",
        provides = mapOf("nexira.window" to ApiVersion(1, 0)),
        requires = mapOf("nexira.platform" to ApiVersion(1, 0)),
        entry = "dev.hivens.window.sdl.SdlWindowsModule",
    )

    @Test
    fun `a manifest written and read again is the same manifest`() {
        val read = ModuleManifestFormat.read(ModuleManifestFormat.fields(ModuleManifestFormat.text(window)))
        assertEquals(window, assertIs<ModuleManifestFormat.Read.Manifest>(read).manifest)
    }

    @Test
    fun `a module answers to its own id as well as to what it provides`() {
        val node = window.node()
        assertEquals(ApiVersion(1, 0), node.offers["nexira.window"], "it must answer the contract it provides")
        assertEquals(ApiVersion(1, 0), node.offers["nexira.window.sdl"], "and to its own id, so it can be depended on")
    }

    /** A loader reads artifacts it has never seen, so every way of being wrong is an answer rather than a throw. */
    @Test
    fun `a malformed manifest says why instead of throwing`() {
        val cases = mapOf(
            "no id" to mapOf("version" to "1.0"),
            "no version" to mapOf("id" to "a.b"),
            "a version that is not major_minor" to mapOf("id" to "a.b", "version" to "1"),
            "a provides that is not a list" to mapOf("id" to "a.b", "version" to "1.0", "provides" to "nexira.window"),
            "an id that is not an id" to mapOf("id" to "Nexira Window", "version" to "1.0"),
        )
        cases.forEach { (what, fields) ->
            val read = ModuleManifestFormat.read(fields)
            val why = assertIs<ModuleManifestFormat.Read.Malformed>(read, "$what was taken as a manifest").why
            assertTrue(why.isNotBlank(), "$what gave no reason")
        }
    }

    /** Requiring and using one name says two things about it that cannot both hold. */
    @Test
    fun `a name cannot be both required and used`() {
        val both = assertFailsWith<IllegalArgumentException> {
            ModuleManifest(
                id = "a.b",
                version = ApiVersion(1, 0),
                requires = mapOf("nexira.platform" to ApiVersion(1, 0)),
                uses = mapOf("nexira.platform" to ApiVersion(1, 0)),
            )
        }
        assertTrue("nexira.platform" in both.message.orEmpty(), both.message.orEmpty())
    }

    @Test
    fun `comments and blank lines are not fields`() {
        val fields = ModuleManifestFormat.fields("# a note\n\nid=a.b\n! another\nversion=1.0\n")
        assertEquals(mapOf("id" to "a.b", "version" to "1.0"), fields)
    }

    /** The graph is what binds a requirement to whoever provides it, and the manifest is only what states it. */
    @Test
    fun `a provider is found through what it provides, not through its name`() {
        val platform = ModuleManifest(id = "nexira.platform.sdl", version = ApiVersion(1, 0), provides = mapOf("nexira.platform" to ApiVersion(1, 0)))
        val graph = ModuleGraph.of(listOf(platform.node(), window.node()))
        assertEquals(listOf("nexira.platform.sdl", "nexira.window.sdl"), graph.order, "a provider runs before what requires it")
        assertEquals("nexira.platform.sdl", graph.providerOf("nexira.platform"))
    }

    /** A contract nobody provides is a module that waits, named with the reason, rather than a launcher that falls over. */
    @Test
    fun `a module whose contract nothing provides waits and says so`() {
        val graph = ModuleGraph.of(listOf(window.node()))
        assertEquals(emptyList(), graph.order)
        val why = graph.waiting.getValue("nexira.window.sdl").single()
        assertEquals(ModuleWait.Missing("nexira.platform", ApiVersion(1, 0)), why)
    }
}
